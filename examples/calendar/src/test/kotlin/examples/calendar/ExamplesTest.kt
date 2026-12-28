package examples.calendar

import examples.people.PeopleStore
import examples.people.announce
import io.nats.client.Nats
import io.nats.client.api.StreamConfiguration
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.net.ServerSocket
import java.nio.file.Path
import java.time.LocalDate
import java.util.concurrent.TimeUnit
import kotlin.io.path.copyTo
import kotlin.io.path.div
import kotlin.io.path.readText
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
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
        val command = "nats-server -js -a 127.0.0.1 -p $port -sd".split(' ') + "$folder/nats"
        val started = ProcessBuilder(command).redirectErrorStream(true).start()
        server = started
        check(started.inputReader().lineSequence().any { "Server is ready" in it })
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
            for (app in apps) launch(Dispatchers.IO) { app() }
            block()
            coroutineContext.cancelChildren()
        }

    /** An app as its user starts it, in a process of its own. Its output goes to `[file].log`. */
    private fun start(app: String, file: Path): Process {
        val java = "${System.getProperty("java.home")}/bin/java"
        val classes = System.getProperty("java.class.path")
        val process = ProcessBuilder(java, "-cp", classes, "examples.$app", "$file")
        process.environment()["NATS_URL"] = broker
        return process.redirectErrorStream(true).redirectOutput(File("$file.log")).start()
    }

    private suspend fun waitForFailure(log: Path) = withTimeout(10.seconds) {
        while ("IllegalStateException" !in log.readText()) delay(100.milliseconds)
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
    fun `changes saved before a crash are sent after it, by two senders but once`() = runBlocking {
        startBroker()
        val calendar = CalendarStore(folder / "calendar.db")
        val crashed = PeopleStore(folder / "people.db")
        repeat(50) { crashed.setBirthday("Ada", MAY.plusDays(it.toLong())) }

        val people = PeopleStore(folder / "people.db")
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
    fun `a calendar goes on when the stream is made anew`() = runBlocking {
        startBroker()
        val calendar = CalendarStore(folder / "calendar.db")
        val people = PeopleStore(folder / "people.db")
        people.setBirthday("Ada", MAY)
        during({ announce(people, broker) }, { follow(calendar, broker) }) {
            calendar.waitFor("Ada" to MAY)
            Nats.connect(broker).use { it.jetStreamManagement().deleteStream("PEOPLE") }
            people.setBirthday("Ada", JUNE)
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
        restored.setBirthday("Ada", JUNE)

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

    @Test
    fun `people announces its input even when that ends at once`() = runBlocking {
        startBroker()
        val people = start("people.PeopleKt", folder / "people.db")
        try {
            people.outputWriter().use { it.write("Ada 1990-05-01\n") }
            val calendar = CalendarStore(folder / "calendar.db")
            during({ follow(calendar, broker) }) { calendar.waitFor("Ada" to MAY) }
        } finally {
            people.destroy()
        }
    }

    @Test
    fun `an app goes on when its exchange fails`() = runBlocking {
        startBroker()
        val stray = """{"number": 7, "mark": "", "name": "Ada", "birthday": "$MAY"}"""
        Nats.connect(broker).use {
            val stream = StreamConfiguration.builder().name("PEOPLE").subjects("people.birthday")
            it.jetStreamManagement().addStream(stream.build())
            it.jetStream().publish("people.birthday", stray.toByteArray())
        }
        val people = start("people.PeopleKt", folder / "people.db")
        val calendar = start("calendar.CalendarKt", folder / "calendar.db")
        try {
            waitForFailure(folder / "people.db.log")
            waitForFailure(folder / "calendar.db.log")
            people.outputWriter().use { it.write("Ben 1990-06-01\n") }
            assertTrue(people.waitFor(10, TimeUnit.SECONDS))
            assertEquals("Ben", PeopleStore(folder / "people.db").changesAfter(0).single().name)
            assertFalse(calendar.waitFor(1, TimeUnit.SECONDS))
        } finally {
            people.destroy()
            calendar.destroy()
        }
    }
}
