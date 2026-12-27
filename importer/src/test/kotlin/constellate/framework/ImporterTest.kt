package constellate.framework

import constellate.framework.Reading.Complete
import constellate.framework.Reading.Failed
import constellate.framework.Reading.Partial
import constellate.framework.Reading.Undecided
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.single
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import java.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.time.Duration.Companion.seconds

private data class Book(val title: String)

private data class Shelf(val books: List<Book>)

/** A source with invented books. It notes what happens to it, in order. */
private class Library(private val shelves: Map<String, List<String>>) {
    val log = mutableListOf<String>()

    fun titlesOn(shelf: String): List<String> {
        log += "ask $shelf"
        return shelves[shelf] ?: throw IOException("no answer for $shelf")
    }
}

private class BookImporter : Importer<String, Book>() {
    override suspend fun read(key: String): Reading<Book> = when (key) {
        "torn" -> Failed(IOException("unreadable"))
        "two editions" -> Undecided("Which edition?")
        else -> Complete(Book(key))
    }
}

/** An importer of a larger thing, made of the importer of its parts. */
private class ShelfImporter(
    private val library: Library,
    private val books: BookImporter = BookImporter(),
) : Importer<String, Shelf>() {
    override suspend fun read(key: String): Reading<Shelf> {
        val (read, unread) = library.titlesOn(key)
            .map { title -> title to books.read(title) }
            .partition { (_, reading) -> reading is Complete }
        val shelf = Shelf(read.map { (_, reading) -> (reading as Complete).item })
        if (unread.isEmpty()) return Complete(shelf)
        return Partial(shelf, unread.joinToString { (title, _) -> title })
    }
}

class ImporterTest {
    @Test
    fun `one part is imported alone, or with the whole it belongs to`() = runTest {
        val shelves = ShelfImporter(Library(mapOf("A" to listOf("Emma", "Dune"))))

        assertEquals(
            Imported("Emma", Complete(Book("Emma"))),
            BookImporter().run(setOf("Emma")).single(),
        )
        assertEquals(
            Imported("A", Complete(Shelf(listOf(Book("Emma"), Book("Dune"))))),
            shelves.run(setOf("A")).single(),
        )
    }

    @Test
    fun `a whole that lacks a part does not pass for complete`() = runTest {
        val shelves = ShelfImporter(Library(mapOf("A" to listOf("Emma", "torn", "two editions"))))

        assertEquals(
            Partial(Shelf(listOf(Book("Emma"))), "torn, two editions"),
            shelves.run(setOf("A")).single().reading,
        )
    }

    @Test
    fun `one failure does not stop the others`() = runTest {
        val shelves = ShelfImporter(Library(mapOf("B" to emptyList())))

        val (failed, read) = shelves.run(setOf("gone", "B")).toList()

        assertEquals("no answer for gone", (failed.reading as Failed).error.message)
        assertEquals(Imported("B", Complete(Shelf(emptyList()))), read)
    }

    @Test
    fun `a read that runs out of time is one failure and not the end of the run`() = runTest {
        val slow = object : Importer<String, Book>() {
            override suspend fun read(key: String): Reading<Book> =
                withTimeout(1.seconds) { awaitCancellation() }
        }

        val readings = slow.run(setOf("Emma", "Dune")).toList().map { it.reading }

        assertEquals(listOf(true, true), readings.map { it is Failed })
    }

    @Test
    fun `each is stored before the source is asked again`() = runTest {
        val library = Library(mapOf("A" to emptyList(), "B" to emptyList()))

        ShelfImporter(library).run(setOf("A", "B")).collect { library.log += "store ${it.key}" }

        assertEquals(listOf("ask A", "store A", "ask B", "store B"), library.log)
    }

    @Test
    fun `a run that cannot store ends, and leaves the rest unasked`() = runTest {
        val library = Library(mapOf("A" to emptyList(), "B" to emptyList()))

        assertFailsWith<IllegalStateException> {
            ShelfImporter(library).run(setOf("A", "B")).collect { error("disk full") }
        }

        assertEquals(listOf("ask A"), library.log)
    }

    @Test
    fun `a second run waits for the first`() = runTest {
        val library = Library(mapOf("A" to emptyList()))
        val shelves = ShelfImporter(library)
        val stored = CompletableDeferred<Unit>()

        val first = launch { shelves.run(setOf("A")).collect { stored.await() } }
        val second = launch { shelves.run(setOf("A")).collect {} }
        runCurrent()
        assertEquals(1, library.log.size)

        stored.complete(Unit)
        first.join()
        second.join()
        assertEquals(2, library.log.size)
    }

    @Test
    fun `a stopped run stores nothing for what it was reading`() = runTest {
        val endless = object : Importer<String, Book>() {
            override suspend fun read(key: String): Reading<Book> = awaitCancellation()
        }
        val stored = mutableListOf<Any>()

        val run = launch { endless.run(setOf("Emma")).collect { stored += it } }
        runCurrent()
        run.cancel()
        run.join()

        assertEquals(emptyList(), stored)
    }
}
