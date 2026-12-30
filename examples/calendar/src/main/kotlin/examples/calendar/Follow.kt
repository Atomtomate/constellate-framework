package examples.calendar

import examples.connection.next
import examples.connection.stayConnected
import io.nats.client.Connection
import io.nats.client.api.DeliverPolicy
import io.nats.client.api.OrderedConsumerConfiguration
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.time.LocalDate
import kotlin.time.Duration.Companion.seconds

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

/** Ends only by an exception. */
private suspend fun readAll(store: CalendarStore, connection: Connection) {
    val reader = connection.getStreamContext(STREAM).createOrderedConsumer(
        OrderedConsumerConfiguration()
            .deliverPolicy(DeliverPolicy.ByStartSequence)
            .startSequence(store.lastRead() + 1),
    )
    reader.iterate().use { messages ->
        while (true) {
            val message = messages.next(1.seconds) ?: continue
            val change = json.decodeFromString<Message>(String(message.data))
            val place = message.metaData().streamSequence()
            check(change.number == place) { "Message $place says it is change ${change.number}" }
            store.applyChange(change.number, change.name, LocalDate.parse(change.birthday))
        }
    }
}
