package examples.appointments

import examples.connection.next
import examples.connection.stayConnected
import io.nats.client.Connection
import io.nats.client.Message
import io.nats.client.PublishOptions
import io.nats.client.api.DeliverPolicy
import io.nats.client.api.OrderedConsumerConfiguration
import io.nats.client.api.StreamConfiguration
import kotlinx.serialization.json.Json
import java.io.IOException
import kotlin.time.Duration.Companion.seconds

private const val STREAM = "APPOINTMENTS"
private const val SUBJECT = "appointment."

private val json = Json { ignoreUnknownKeys = true }

/**
 * Makes the broker hold the newest state of everything in [store], and keeps it so for as long as
 * it runs. It ends only by an exception.
 *
 * Throws [IllegalStateException] when [store] is empty and the broker is not.
 */
suspend fun announce(store: AppointmentStore, broker: String): Unit =
    stayConnected(broker) { sendAll(store, it) }

/** Sends what differs, then each new change. Ends only by an exception. */
private suspend fun sendAll(store: AppointmentStore, connection: Connection) {
    // Without limits the stream keeps every message, and so the newest of each appointment.
    val stream = connection.jetStreamManagement().addStream(
        StreamConfiguration.builder().name(STREAM).subjects("$SUBJECT*").build(),
    )
    // Read before the rows: if another sender comes between, the first message here is refused.
    var last = stream.streamState.lastSequence
    val theirs = if (stream.streamState.msgCount > 0) newestMessages(connection) else emptyMap()
    val ours = store.changesAfter(0)

    val differing = difference(ours, theirs)
    System.err.println("${differing.size} of ${ours.size} appointments differ from the broker's")
    for ((id, appointment) in differing) last = connection.send(id, appointment, last)

    var sent = ours.lastOrNull()?.number ?: 0
    store.lastNumber.collect {
        for (change in store.changesAfter(sent)) {
            last = connection.send(change.id, change.appointment, last)
            sent = change.number
        }
    }
}

/** Sends one state, a deletion as a message without content. Returns its place in the stream. */
private fun Connection.send(id: String, appointment: Appointment?, last: Long): Long {
    val content = appointment?.let { Json.encodeToString(it).toByteArray() }
    val expected = PublishOptions.builder().expectedLastSequence(last).build()
    return jetStream().publish(SUBJECT + id, content, expected).seqno
}

/** The newest state of each appointment the broker knows, null for a deleted one. */
private suspend fun newestMessages(connection: Connection): Map<String, Appointment?> {
    val newest = OrderedConsumerConfiguration().deliverPolicy(DeliverPolicy.LastPerSubject)
    val reader = connection.getStreamContext(STREAM).createOrderedConsumer(newest)
    val found = mutableMapOf<String, Appointment?>()
    reader.iterate().use { messages ->
        do {
            val message = messages.next(5.seconds)
                ?: throw IOException("The broker stopped sending")
            found[message.subject.removePrefix(SUBJECT)] = message.appointment()
        } while (message.metaData().pendingCount() > 0)
    }
    return found
}

private fun Message.appointment(): Appointment? =
    if (data.isEmpty()) null else json.decodeFromString<Appointment>(String(data))
