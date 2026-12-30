package examples.agenda

import examples.appointments.Appointment
import examples.appointments.AppointmentStore
import examples.appointments.announce
import io.nats.client.Nats
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.io.TempDir
import java.net.ServerSocket
import java.nio.file.Path
import kotlin.io.path.copyTo
import kotlin.io.path.div
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.time.Duration.Companion.seconds

/** Both apps with a real `nats-server`, which has to be on the PATH. */
class AppointmentsTest {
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

    /** Puts the broker's data back to the folder [copy], or to nothing. */
    private fun restoreBroker(copy: Path?) {
        stopBroker()
        (folder / "nats").toFile().deleteRecursively()
        copy?.toFile()?.copyRecursively((folder / "nats").toFile())
        startBroker()
    }

    private suspend fun AppointmentStore.save(id: String, title: String) =
        save(id, Appointment(title, "2030-01-01"))

    private suspend fun AgendaStore.waitFor(vararg titles: Pair<String, String>) =
        withTimeout(10.seconds) {
            entries.first { all -> all.mapValues { it.value.title } == mapOf(*titles) }
        }

    /** Runs the [apps] while [block] does, then stops them as a crash would: without a goodbye. */
    private suspend fun during(vararg apps: suspend () -> Unit, block: suspend () -> Unit) =
        coroutineScope {
            for (app in apps) launch(Dispatchers.IO) { app() }
            block()
            coroutineContext.cancelChildren()
        }

    private fun messages(): Long = Nats.connect(broker).use {
        it.jetStreamManagement().getStreamInfo("APPOINTMENTS").streamState.lastSequence
    }

    @Test
    fun `an agenda that was off catches up, also on a deletion`() = runBlocking {
        startBroker()
        val app = AppointmentStore(folder / "app.db")
        val agenda = AgendaStore(folder / "agenda.db")
        during({ announce(app, broker) }) {
            app.save("a", "Dentist")
            app.save("b", "Choir")
            during({ follow(agenda, broker) }) { agenda.waitFor("a" to "Dentist", "b" to "Choir") }

            app.save("a", "Dentist, moved")
            app.save("a", "Dentist, moved again")
            app.save("b", null)

            during({ follow(agenda, broker) }) { agenda.waitFor("a" to "Dentist, moved again") }
        }
    }

    @Test
    fun `changes saved before a crash are sent after it, by two senders but once`() = runBlocking {
        startBroker()
        val crashed = AppointmentStore(folder / "app.db")
        repeat(50) { crashed.save("$it", "Walk $it") }

        val app = AppointmentStore(folder / "app.db")
        val agenda = AgendaStore(folder / "agenda.db")
        val sender = suspend { announce(app, broker) }
        during(sender, sender, { follow(agenda, broker) }) {
            agenda.waitFor(*Array(50) { "$it" to "Walk $it" })
        }
        assertEquals(50, messages())
    }

    @Test
    fun `an app restored from an older file wins, past its old numbers too`() = runBlocking {
        startBroker()
        val app = AppointmentStore(folder / "app.db")
        val agenda = AgendaStore(folder / "agenda.db")
        app.save("a", "Dentist")
        (folder / "app.db").copyTo(folder / "backup.db")
        app.save("a", "Dentist, moved")
        app.save("b", "Choir")
        during({ announce(app, broker) }, { follow(agenda, broker) }) {
            agenda.waitFor("a" to "Dentist, moved", "b" to "Choir")
        }

        val restored = AppointmentStore(folder / "backup.db")
        repeat(3) { restored.save("c", "Walk $it") }
        during({ announce(restored, broker) }, { follow(agenda, broker) }) {
            agenda.waitFor("a" to "Dentist", "c" to "Walk 2")
        }
    }

    @Test
    fun `an agenda is right after the broker went back and grew again`() = runBlocking {
        startBroker()
        val app = AppointmentStore(folder / "app.db")
        val agenda = AgendaStore(folder / "agenda.db")
        app.save("a", "Dentist")
        during({ announce(app, broker) }, { follow(agenda, broker) }) {
            agenda.waitFor("a" to "Dentist")
        }
        stopBroker()
        (folder / "nats").toFile().copyRecursively((folder / "copy").toFile())
        startBroker()
        during({ announce(app, broker) }, { follow(agenda, broker) }) {
            for (title in listOf("Choir", "Choir, moved", "Choir, moved again")) {
                app.save("b", title)
                agenda.waitFor("a" to "Dentist", "b" to title)
            }
        }
        assertEquals(4, messages())

        restoreBroker(folder / "copy")
        app.save("c", "Walk")
        app.save("d", "Swim")
        val old = arrayOf("a" to "Dentist", "b" to "Choir, moved again")
        val all = arrayOf(*old, "c" to "Walk", "d" to "Swim")
        during({ announce(app, broker) }) {
            val other = AgendaStore(folder / "other.db")
            during({ follow(other, broker) }) { other.waitFor(*all) }
        }
        // Of the four appointments, the three that the older copy lacks were sent.
        assertEquals(4, messages())

        during({ follow(agenda, broker) }) { agenda.waitFor(*all) }
    }

    @Test
    fun `apps that run while the broker goes back repair it`() = runBlocking {
        startBroker()
        val app = AppointmentStore(folder / "app.db")
        val agenda = AgendaStore(folder / "agenda.db")
        app.save("a", "Dentist")
        during({ announce(app, broker) }, { follow(agenda, broker) }) {
            agenda.waitFor("a" to "Dentist")
            stopBroker()
            (folder / "nats").toFile().copyRecursively((folder / "copy").toFile())
            startBroker()
            app.save("a", "Dentist, moved")
            agenda.waitFor("a" to "Dentist, moved")

            restoreBroker(folder / "copy")
            val other = AgendaStore(folder / "other.db")
            during({ follow(other, broker) }) { other.waitFor("a" to "Dentist, moved") }
            // The agenda that kept running held the right title all along, or holds it again.
            app.save("b", "Choir")
            agenda.waitFor("a" to "Dentist, moved", "b" to "Choir")
        }
    }

    @Test
    fun `an agenda hears of a deletion after the broker lost its data`() = runBlocking {
        startBroker()
        val app = AppointmentStore(folder / "app.db")
        val agenda = AgendaStore(folder / "agenda.db")
        app.save("a", "Dentist")
        app.save("b", "Choir")
        during({ announce(app, broker) }, { follow(agenda, broker) }) {
            agenda.waitFor("a" to "Dentist", "b" to "Choir")
        }

        restoreBroker(null)
        app.save("b", null)
        during({ announce(app, broker) }, { follow(agenda, broker) }) {
            agenda.waitFor("a" to "Dentist")
        }
    }

    @Test
    fun `an id that does not fit into a subject is refused, and stops nothing`() = runBlocking {
        startBroker()
        val app = AppointmentStore(folder / "app.db")
        val agenda = AgendaStore(folder / "agenda.db")
        during({ announce(app, broker) }, { follow(agenda, broker) }) {
            for (id in listOf("", "dentist.2030", "a b", "*", ">")) {
                assertFailsWith<IllegalArgumentException> { app.save(id, "Dentist") }
            }
            app.save("b", "Choir")
            agenda.waitFor("b" to "Choir")
        }
    }

    @Test
    fun `an empty file deletes nothing`() = runBlocking {
        startBroker()
        val app = AppointmentStore(folder / "app.db")
        val agenda = AgendaStore(folder / "agenda.db")
        app.save("a", "Dentist")
        during({ announce(app, broker) }, { follow(agenda, broker) }) {
            agenda.waitFor("a" to "Dentist")
        }

        // The message is compared too, since a timeout is an IllegalStateException as well.
        val error = assertFailsWith<IllegalStateException> {
            withTimeout(10.seconds) { announce(AppointmentStore(folder / "wrong.db"), broker) }
        }
        assertContains(error.message!!, "Nothing is stored here")
        assertEquals(1, messages())
    }
}
