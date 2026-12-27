package examples.people

import io.nats.client.Connection
import io.nats.client.JetStreamApiException
import io.nats.client.Nats
import io.nats.client.Options
import io.nats.client.PublishOptions
import io.nats.client.api.StreamConfiguration
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.IOException
import kotlin.time.Duration.Companion.seconds

private const val STREAM = "PEOPLE"
private const val SUBJECT = "people.birthday"
private const val NOT_THE_NEXT_NUMBER = 10071

/**
 * Sends every change the broker does not have yet, and each new one, for as long as it runs. Waits
 * for a broker that is away.
 *
 * Throws [IllegalStateException] when the broker holds changes that are not in [store].
 */
suspend fun announce(store: PeopleStore, broker: String): Unit = withContext(Dispatchers.IO) {
    // By default the client gives up after a while. Publishing then fails with an
    // IllegalStateException, which the loop below does not take for a broker that is away.
    val options = Options.builder().server(broker).maxReconnects(-1).build()
    while (true) {
        sendUntilLost(store, options)
        delay(1.seconds)
    }
}

private suspend fun sendUntilLost(store: PeopleStore, options: Options) {
    try {
        Nats.connect(options).use { sendAll(store, it) }
    } catch (away: IOException) {
        System.err.println("People waits for the broker: $away")
    } catch (refused: JetStreamApiException) {
        // Another sender was faster. The next round compares what the broker has.
        if (refused.apiErrorCode != NOT_THE_NEXT_NUMBER) throw refused
    }
}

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
