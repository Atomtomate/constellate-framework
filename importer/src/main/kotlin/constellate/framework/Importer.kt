package constellate.framework

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** What came of asking a source for one thing. */
sealed interface Reading<out Item> {
    /** Everything the source has. Only here does something absent from [item] count as gone. */
    data class Complete<out Item>(val item: Item) : Reading<Item>

    /** A part of what the source has. [missing] says, for a person, what was not read. */
    data class Partial<out Item>(val item: Item, val missing: String) : Reading<Item>

    /** Nothing can be read until a person has answered [question]. */
    data class Undecided(val question: String) : Reading<Nothing>

    /** The source gave no answer that could be used. Asking again later may help. */
    data class Failed(val error: Exception) : Reading<Nothing>
}

/** The thing that was asked for, and what came of it. */
data class Imported<out Key, out Item>(val key: Key, val reading: Reading<Item>)

/**
 * Brings things of one kind in from a source, one at a time.
 *
 * An importer of a larger thing can call [read] of the importers of its parts.
 */
abstract class Importer<Key, Item> {
    private val running = Mutex()

    /** Asks the source for one thing with all its parts, and stores nothing. May throw. */
    abstract suspend fun read(key: Key): Reading<Item>

    /**
     * Reads each of [keys] and hands it to the collector, which stores it. The next one is read
     * once the collector is done, so nothing is stored while the source is asked.
     *
     * A read that throws is [Reading.Failed] and the run goes on; a collector that throws ends it.
     * To resume, run again with the keys that were not stored. A second run of the same importer
     * waits for the first.
     */
    fun run(keys: Set<Key>): Flow<Imported<Key, Item>> = flow {
        running.withLock {
            for (key in keys) emit(Imported(key, readOrFailure(key)))
        }
    }

    private suspend fun readOrFailure(key: Key): Reading<Item> =
        try {
            read(key)
        } catch (error: Exception) {
            // A timeout inside `read` counts too. A run that was itself cancelled ends at `emit`.
            Reading.Failed(error)
        }
}
