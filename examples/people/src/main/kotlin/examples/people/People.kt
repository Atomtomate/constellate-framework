package examples.people

import io.nats.client.Connection
import io.nats.client.JetStreamApiException
import io.nats.client.Nats
import io.nats.client.Options
import io.nats.client.PublishOptions
import io.nats.client.api.StreamConfiguration
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.runBlocking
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
private const val SUBJECT = "people.birthday"
private const val NOT_THE_NEXT_NUMBER = 10071

/**
 * A birthday that was set, with its place in the list of all changes. The [mark] is random, so a
 * list that went on from an older copy differs from the first even where the birthdays are alike.
 */
@Serializable
data class Change(val number: Long, val mark: String, val name: String, val birthday: String)

/** People's own file: the birthdays, and the numbered list of every change to them. */
class PeopleStore(file: Path) {
    private val url = "jdbc:sqlite:$file"
    private val last: MutableStateFlow<Long>

    /** The number of the newest change, or 0. */
    val lastChange: StateFlow<Long> get() = last

    init {
        DriverManager.getConnection(url).use {
            it.createStatement().executeUpdate(
                "create table if not exists person (name text primary key, birthday text not null)"
            )
            // SQLite numbers the rows 1, 2, 3 without gaps, as long as none is deleted.
            it.createStatement().executeUpdate(
                "create table if not exists change " +
                    "(number integer primary key, " +
                    "mark text not null default (hex(randomblob(16))), " +
                    "name text not null, birthday text not null)"
            )
        }
        last = MutableStateFlow(changesAfter(0).lastOrNull()?.number ?: 0)
    }

    /** Saves the birthday and its change together: neither is ever there alone. */
    fun setBirthday(name: String, birthday: LocalDate) {
        DriverManager.getConnection(url).use { connection ->
            connection.autoCommit = false
            for (sql in listOf(
                "insert or replace into person (name, birthday) values (?, ?)",
                "insert into change (name, birthday) values (?, ?)",
            )) {
                connection.prepareStatement(sql).run {
                    setString(1, name)
                    setString(2, birthday.toString())
                    executeUpdate()
                }
            }
            connection.commit()
        }
        last.value = changesAfter(last.value).last().number
    }

    /** The changes after [number], oldest first. */
    fun changesAfter(number: Long): List<Change> =
        DriverManager.getConnection(url).use { connection ->
            val rows = connection
                .prepareStatement(
                    "select number, mark, name, birthday from change " +
                        "where number > ? order by number"
                )
                .apply { setLong(1, number) }
                .executeQuery()
            buildList {
                while (rows.next()) {
                    val (mark, name, birthday) = (2..4).map(rows::getString)
                    add(Change(rows.getLong(1), mark, name, birthday))
                }
            }
        }
}

/**
 * Sends every change the broker does not have yet, and each new one, for as long as it runs. Waits
 * for a broker that is away.
 *
 * Throws [IllegalStateException] when the broker holds changes that are not in [store].
 */
suspend fun announce(store: PeopleStore, broker: String): Unit = withContext(Dispatchers.IO) {
    // By default the client gives up for good after a while.
    val options = Options.builder().server(broker).maxReconnects(-1).build()
    while (true) {
        try {
            Nats.connect(options).use { sendAll(store, it) }
        } catch (away: IOException) {
            System.err.println("People waits for the broker: $away")
            delay(1.seconds)
        } catch (refused: JetStreamApiException) {
            // Another sender was faster. The next round compares what the broker has.
            if (refused.apiErrorCode != NOT_THE_NEXT_NUMBER) throw refused
            delay(1.seconds)
        }
    }
}

private suspend fun sendAll(store: PeopleStore, connection: Connection) {
    val streams = connection.jetStreamManagement()
    val stream = streams.addStream(
        StreamConfiguration.builder().name(STREAM).subjects(SUBJECT).build()
    )
    var sent = stream.streamState.lastSequence
    if (sent > 0) {
        val theirs = Json.decodeFromString<Change>(String(streams.getMessage(STREAM, sent).data!!))
        val ours = store.changesAfter(sent - 1).firstOrNull()
        check(theirs == ours) { "The broker's change $sent is $theirs, and here it is $ours" }
    }
    store.lastChange.collect {
        for (change in store.changesAfter(sent)) {
            // The broker takes change n only as message n, so it can hold none twice.
            connection.jetStream().publish(
                SUBJECT,
                Json.encodeToString(change).toByteArray(),
                PublishOptions.builder().expectedLastSequence(sent).build(),
            )
            sent = change.number
        }
    }
}

/** Reads lines such as `Ada 1990-05-01`. Announces them when NATS_URL names a broker. */
fun main(args: Array<String>) {
    val store = PeopleStore(Path(args.single()))
    System.getenv("NATS_URL")?.let { broker ->
        thread(isDaemon = true) { runBlocking { announce(store, broker) } }
    }
    for (line in generateSequence(::readlnOrNull)) {
        val (name, birthday) = line.split(' ')
        store.setBirthday(name, LocalDate.parse(birthday))
    }
}
