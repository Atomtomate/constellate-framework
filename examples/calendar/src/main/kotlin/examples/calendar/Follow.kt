package examples.calendar

import examples.connection.stayConnected
import io.nats.client.Connection
import io.nats.client.api.DeliverPolicy
import io.nats.client.api.OrderedConsumerConfiguration
import kotlinx.coroutines.runInterruptible
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.time.LocalDate

private const val STREAM = "PEOPLE"

private val json = Json { ignoreUnknownKeys = true }

/** What Calendar reads of People's message. */
@Serializable
private data class Message(val number: Long, val name: String, val birthday: String)

/**
 * Applies every change after the last one read, and each new one, for as long as it runs.
 *
 * Throws [IllegalStateException] at a message whose number is not its place in the stream.
 */
suspend fun follow(store: CalendarStore, broker: String): Unit =
    stayConnected(broker) { readAll(store, it) }

/** Reads until the connection is lost. */
private suspend fun readAll(store: CalendarStore, connection: Connection) {
    val reader = connection.getStreamContext(STREAM).createOrderedConsumer(
        OrderedConsumerConfiguration()
            .deliverPolicy(DeliverPolicy.ByStartSequence)
            .startSequence(store.lastRead() + 1),
    )
    reader.iterate().use { messages ->
        // A reader that lived through a lost connection stays silent long after the broker is back.
        while (connection.status == Connection.Status.CONNECTED) {
            val message = runInterruptible { messages.nextMessage(1000) } ?: continue
            val change = json.decodeFromString<Message>(String(message.data))
            val place = message.metaData().streamSequence()
            check(change.number == place) { "Message $place says it is change ${change.number}" }
            store.applyChange(change.number, change.name, LocalDate.parse(change.birthday))
        }
    }
}
