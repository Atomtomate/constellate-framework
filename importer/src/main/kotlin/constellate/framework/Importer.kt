package constellate.framework

import kotlinx.coroutines.flow.Flow

/** Brings things in from one source, in its own way. */
@Suppress("AbstractClassCanBeInterface") // The owner accepted this shape.
public abstract class Importer<out T : Item> {
    /** Whether [uri] looks like one of this importer's. Asks no one. */
    public abstract fun accepts(uri: String): Boolean

    /**
     * What [uri] names, then everything the source has that belongs to it.
     *
     * Throws [NotFound] when the source has no such thing, and anything else when not all of it
     * could be read. A timeout inside it is such a failure too, never a cancellation. What came
     * before a failure is good to keep.
     */
    public abstract fun import(uri: String): Flow<T>
}

/** One imported thing. Equal to another when the source says the same of both. */
public interface Item {
    /** Its one lasting address, unique across all sources, whichever address led to it. */
    public val uri: String

    override fun equals(other: Any?): Boolean

    override fun hashCode(): Int
}

/** The source has nothing at [uri]. */
public class NotFound(public val uri: String) : Exception("Nothing at $uri")
