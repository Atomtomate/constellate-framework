package examples.calendar

import examples.people.PeopleStore
import examples.people.announce
import io.nats.client.Nats
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.io.TempDir
import java.net.ServerSocket
import java.nio.file.Path
import java.time.LocalDate
import kotlin.io.path.copyTo
import kotlin.io.path.div
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.time.Duration.Companion.seconds

private val MAY = LocalDate.of(1990, 5, 1)
private val JUNE = LocalDate.of(1990, 6, 1)

/** Both apps with a real `nats-server`, which has to be on the PATH. */
class ExamplesTest {
    @TempDir
    lateinit var folder: Path

    private val port = ServerSocket(0).use { it.localPort }
    private val broker = "nats://127.0.0.1:$port"
    private var server: Process? = null

    private fun startBroker() {
        val command = "nats-server -js -a 127.0.0.1 -p $port -sd $folder/nats"
        server = ProcessBuilder(command.split(' '))
            .redirectErrorStream(true)
            .start()
        check(server!!.inputReader().lineSequence().any { "Server is ready" in it })
    }

    @AfterEach
    fun stopBroker() {
        server?.destroy()
        server?.waitFor()
    }

    private suspend fun CalendarStore.waitFor(vararg expected: Pair<String, LocalDate>) =
        withTimeout(10.seconds) { birthdays.first { it == mapOf(*expected) } }

    /** Runs the [apps] while [block] does, then stops them as a crash would: without a goodbye. */
    private suspend fun during(vararg apps: suspend () -> Unit, block: suspend () -> Unit) =
        coroutineScope {
            val running = apps.map { launch(start = CoroutineStart.UNDISPATCHED) { it() } }
            block()
            running.forEach { it.cancelAndJoin() }
        }

    /** The message is compared too, since a timeout is an IllegalStateException as well. */
    private suspend fun assertStops(message: String, app: suspend () -> Unit) {
        val error = assertFailsWith<IllegalStateException> { withTimeout(10.seconds) { app() } }
        assertContains(error.message!!, message)
    }

    @Test
    fun `a calendar that was off catches up`() = runBlocking {
        startBroker()
        val people = PeopleStore(folder / "people.db")
        during({ announce(people, broker) }) {
            val before = CalendarStore(folder / "calendar.db")
            people.setBirthday("Ada", MAY)
            during({ follow(before, broker) }) { before.waitFor("Ada" to MAY) }

            people.setBirthday("Ben", MAY)
            people.setBirthday("Ada", JUNE)

            val after = CalendarStore(folder / "calendar.db")
            during({ follow(after, broker) }) { after.waitFor("Ada" to JUNE, "Ben" to MAY) }
            assertEquals(3, after.lastRead())
        }
    }

    @Test
    fun `a change saved before a crash is announced after the restart`() = runBlocking {
        startBroker()
        val calendar = CalendarStore(folder / "calendar.db")
        PeopleStore(folder / "people.db").setBirthday("Ada", MAY)

        val restarted = PeopleStore(folder / "people.db")

        during({ announce(restarted, broker) }, { follow(calendar, broker) }) {
            calendar.waitFor("Ada" to MAY)
        }
    }

    @Test
    fun `two senders of one list leave each change at the broker once`() = runBlocking {
        startBroker()
        val calendar = CalendarStore(folder / "calendar.db")
        val people = PeopleStore(folder / "people.db")
        repeat(50) { people.setBirthday("Ada", MAY.plusDays(it.toLong())) }

        val sender = suspend { announce(people, broker) }
        during(sender, sender, { follow(calendar, broker) }) {
            calendar.waitFor("Ada" to MAY.plusDays(49))
        }

        val stream = Nats.connect(broker).use { it.jetStreamManagement().getStreamInfo("PEOPLE") }
        assertEquals(50, stream.streamState.lastSequence)
    }

    @Test
    fun `both run without a broker, and find it when it comes or comes back`() = runBlocking {
        val calendar = CalendarStore(folder / "calendar.db")
        val people = PeopleStore(folder / "people.db")
        during({ announce(people, broker) }, { follow(calendar, broker) }) {
            people.setBirthday("Ada", MAY)
            startBroker()
            calendar.waitFor("Ada" to MAY)

            stopBroker()
            people.setBirthday("Ada", JUNE)
            startBroker()
            calendar.waitFor("Ada" to JUNE)
        }
    }

    @Test
    fun `an older copy of People's file is noticed and not announced`() = runBlocking {
        startBroker()
        val calendar = CalendarStore(folder / "calendar.db")
        val people = PeopleStore(folder / "people.db")
        people.setBirthday("Ada", MAY)
        (folder / "people.db").copyTo(folder / "copy.db")
        people.setBirthday("Ada", JUNE)
        during({ announce(people, broker) }, { follow(calendar, broker) }) {
            calendar.waitFor("Ada" to JUNE)
        }

        val restored = PeopleStore(folder / "copy.db")
        restored.setBirthday("Ben", MAY)

        assertStops("The broker's change 2 is") { announce(restored, broker) }
    }

    @Test
    fun `a message with a wrong number stops the calendar`() = runBlocking {
        startBroker()
        val calendar = CalendarStore(folder / "calendar.db")
        val people = PeopleStore(folder / "people.db")
        people.setBirthday("Ada", MAY)
        during({ announce(people, broker) }, { follow(calendar, broker) }) {
            calendar.waitFor("Ada" to MAY)
        }
        val stray = """{"number": 1, "name": "Ada", "birthday": "$JUNE"}"""
        Nats.connect(broker).use { it.jetStream().publish("people.birthday", stray.toByteArray()) }

        assertStops("Message 2 says it is change 1") { follow(calendar, broker) }
    }
}
