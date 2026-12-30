package examples.people

import examples.connection.stayConnected
import io.nats.client.Connection
import io.nats.client.PublishOptions
import io.nats.client.api.StreamConfiguration
import kotlinx.serialization.json.Json

private const val STREAM = "PEOPLE"
private const val SUBJECT = "people.birthday"

/**
 * Sends every change the broker does not have yet, and each new one, for as long as it runs.
 *
 * Throws [IllegalStateException] when the broker holds changes that are not in [store].
 */
suspend fun announce(store: PeopleStore, broker: String): Unit =
    stayConnected(broker) { sendAll(store, it) }

/** Sends what is missing, then each new change. Ends only by an exception. */
private suspend fun sendAll(store: PeopleStore, connection: Connection) {
    val streams = connection.jetStreamManagement()
    // Without limits the stream keeps every message. A new reader needs them all.
    val stream = streams.addStream(
        StreamConfiguration.builder().name(STREAM).subjects(SUBJECT).build(),
    )
    var sent = stream.streamState.lastSequence
    if (sent > 0) {
        val newest = checkNotNull(streams.getMessage(STREAM, sent).data) { "Change $sent is empty" }
        val theirs = Json.decodeFromString<Change>(String(newest))
        val ours = store.changesAfter(sent - 1).firstOrNull()
        check(theirs == ours) { "The broker's change $sent is $theirs, and here it is $ours" }
    }
    store.lastChange.collect {
        for (change in store.changesAfter(sent)) {
            connection.jetStream().publish(
                SUBJECT,
                Json.encodeToString(change).toByteArray(),
                PublishOptions.builder().expectedLastSequence(sent).build(),
            )
            sent = change.number
        }
    }
}
