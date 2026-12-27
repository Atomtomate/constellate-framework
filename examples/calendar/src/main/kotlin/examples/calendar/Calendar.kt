package examples.calendar

import io.nats.client.Connection
import io.nats.client.JetStreamApiException
import io.nats.client.Nats
import io.nats.client.api.DeliverPolicy
import io.nats.client.api.OrderedConsumerConfiguration
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.IOException
import java.nio.file.Path
import java.sql.DriverManager
import java.time.LocalDate
import kotlin.concurrent.thread
import kotlin.io.path.Path
import kotlin.time.Duration.Companion.seconds

private const val STREAM = "PEOPLE"
private const val NO_SUCH_STREAM = 10059

private val json = Json { ignoreUnknownKeys = true }

@Serializable
private data class Message(val number: Long, val name: String, val birthday: String)

/** Calendar's own file: the birthdays it knows, and the number of the last change it read. */
class CalendarStore(file: Path) {
    private val url = "jdbc:sqlite:$file"
    private val known: MutableStateFlow<Map<String, LocalDate>>

    /** The birthdays by name. */
    val birthdays: StateFlow<Map<String, LocalDate>> get() = known

    init {
        DriverManager.getConnection(url).use {
            it.createStatement().executeUpdate(
                "create table if not exists birthday " +
                    "(name text primary key, birthday text not null)"
            )
            it.createStatement().executeUpdate(
                "create table if not exists last_read (number integer)"
            )
        }
        known = MutableStateFlow(readBirthdays())
    }

    /** The number of the last change that was applied, or 0. */
    fun lastRead(): Long = DriverManager.getConnection(url).use {
        it.createStatement().executeQuery("select max(number) from last_read").getLong(1)
    }

    /** Applies the change with this [number] and remembers the number, together. */
    fun apply(number: Long, name: String, birthday: LocalDate) {
        DriverManager.getConnection(url).use { connection ->
            connection.autoCommit = false
            connection.prepareStatement("insert or replace into birthday values (?, ?)").run {
                setString(1, name)
                setString(2, birthday.toString())
                executeUpdate()
            }
            connection.createStatement().executeUpdate("delete from last_read")
            connection.createStatement().executeUpdate("insert into last_read values ($number)")
            connection.commit()
        }
        known.value = readBirthdays()
    }

    private fun readBirthdays(): Map<String, LocalDate> =
        DriverManager.getConnection(url).use { connection ->
            val rows = connection.createStatement()
                .executeQuery("select * from birthday order by name")
            buildMap {
                while (rows.next()) {
                    put(rows.getString("name"), LocalDate.parse(rows.getString("birthday")))
                }
            }
        }
}

/**
 * Applies every change after the last one read, and each new one, for as long as it runs. Waits for
 * a broker that is away, and for one that has heard nothing from People yet.
 *
 * Throws [IllegalStateException] at a message whose number is not its place in the stream.
 */
suspend fun follow(store: CalendarStore, broker: String): Unit = withContext(Dispatchers.IO) {
    while (true) {
        try {
            Nats.connect(broker).use { readAll(store, it) }
        } catch (away: IOException) {
            System.err.println("Calendar waits for the broker: $away")
            delay(1.seconds)
        } catch (refused: JetStreamApiException) {
            if (refused.apiErrorCode != NO_SUCH_STREAM) throw refused
            System.err.println("Calendar waits for People's stream")
            delay(1.seconds)
        }
    }
}

private suspend fun readAll(store: CalendarStore, connection: Connection) {
    val reader = connection.getStreamContext(STREAM).createOrderedConsumer(
        OrderedConsumerConfiguration()
            .deliverPolicy(DeliverPolicy.ByStartSequence)
            .startSequence(store.lastRead() + 1)
    )
    reader.iterate().use { messages ->
        // A reader that lived through a lost connection stays silent long after the broker is back.
        while (connection.status == Connection.Status.CONNECTED) {
            val message = runInterruptible { messages.nextMessage(1000) } ?: continue
            val change = json.decodeFromString<Message>(String(message.data))
            val place = message.metaData().streamSequence()
            check(change.number == place) { "Message $place says it is change ${change.number}" }
            store.apply(change.number, change.name, LocalDate.parse(change.birthday))
        }
    }
}

/** Prints the birthdays, again after each change. Follows People when NATS_URL names a broker. */
fun main(args: Array<String>) {
    val store = CalendarStore(Path(args.single()))
    System.getenv("NATS_URL")?.let { broker ->
        thread(isDaemon = true) { runBlocking { follow(store, broker) } }
    }
    runBlocking { store.birthdays.collect(::println) }
}
