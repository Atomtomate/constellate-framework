package examples.agenda

import examples.connection.stayConnected
import io.nats.client.Connection
import io.nats.client.Message
import io.nats.client.api.DeliverPolicy
import io.nats.client.api.OrderedConsumerConfiguration
import kotlinx.coroutines.runInterruptible
import kotlinx.serialization.json.Json

private const val STREAM = "APPOINTMENTS"

private val json = Json { ignoreUnknownKeys = true }

/** Makes [store] hold what the broker holds, and keeps it so for as long as it runs. */
suspend fun follow(store: AgendaStore, broker: String): Unit =
    stayConnected(broker) { readAll(store, it) }

/** Reads the newest state of everything, then each new one, until the connection is lost. */
private suspend fun readAll(store: AgendaStore, connection: Connection) {
    // Nothing is saved about how far it read: after a restored backup that could be wrong.
    val newest = OrderedConsumerConfiguration().deliverPolicy(DeliverPolicy.LastPerSubject)
    val reader = connection.getStreamContext(STREAM).createOrderedConsumer(newest)
    reader.iterate().use { messages ->
        // A reader that lived through a lost connection stays silent long after the broker is back.
        while (connection.status == Connection.Status.CONNECTED) {
            val message = runInterruptible { messages.nextMessage(1000) } ?: continue
            store.save(message.subject.substringAfter('.'), message.entry())
        }
    }
}

/** What the message says, null for a deleted appointment. */
private fun Message.entry(): Entry? =
    if (data.isEmpty()) null else json.decodeFromString<Entry>(String(data))
