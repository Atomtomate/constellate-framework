package constellate.framework

import constellate.framework.Reading.Complete
import constellate.framework.Reading.Failed
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import java.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.time.Duration.Companion.seconds

/** Reads the invented titles on a shelf, and notes what happens, in order. */
private class ShelfImporter(private val shelves: Map<String, List<String>>) :
    Importer<String, List<String>>() {
    val log = mutableListOf<String>()

    override suspend fun read(key: String): Reading<List<String>> {
        log += "ask $key"
        return Complete(shelves[key] ?: throw IOException("no answer for $key"))
    }
}

class ImporterTest {
    @Test
    fun `one failure does not stop the others`() = runTest {
        val shelves = ShelfImporter(mapOf("B" to listOf("Emma")))

        val (failed, read) = shelves.run(setOf("A", "B")).toList()

        assertEquals("no answer for A", assertIs<Failed>(failed.reading).error.message)
        assertEquals(Imported("B", Complete(listOf("Emma"))), read)
    }

    @Test
    fun `a read that runs out of time is one failure and not the end of the run`() = runTest {
        val slow = object : Importer<String, String>() {
            override suspend fun read(key: String): Reading<String> =
                withTimeout(1.seconds) { awaitCancellation() }
        }

        val readings = slow.run(setOf("A", "B")).toList().map { it.reading }

        assertEquals(listOf(true, true), readings.map { it is Failed })
    }

    @Test
    fun `each is stored before the source is asked again`() = runTest {
        val shelves = ShelfImporter(mapOf("A" to emptyList(), "B" to emptyList()))

        shelves.run(setOf("A", "B")).collect { shelves.log += "store ${it.key}" }

        assertEquals(listOf("ask A", "store A", "ask B", "store B"), shelves.log)
    }

    @Test
    fun `a run that cannot store ends, and leaves the rest unasked`() = runTest {
        val shelves = ShelfImporter(mapOf("A" to emptyList(), "B" to emptyList()))

        assertFailsWith<IllegalStateException> {
            shelves.run(setOf("A", "B")).collect { error("disk full") }
        }

        assertEquals(listOf("ask A"), shelves.log)
    }
}
