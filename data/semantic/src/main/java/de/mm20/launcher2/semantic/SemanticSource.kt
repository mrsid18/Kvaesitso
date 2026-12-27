package de.mm20.launcher2.semantic

/**
 * One kind of thing that can be found by meaning, such as apps or notes. Registered with Koin, each under
 * its own qualifier, and collected with `getAll<SemanticSource>()`.
 */
interface SemanticSource {
    /** Stored in the index. Never change it. */
    val id: String

    /**
     * Everything there is now. What is indexed but missing here is removed from the index, so return null,
     * not an empty list, when it can't be read at the moment.
     */
    suspend fun list(): List<SemanticEntry>?

    /** The text to index for [entry], or null if it can't be read. Only called for new and changed entries. */
    suspend fun read(entry: SemanticEntry): String?
}

/** @property version changes whenever the text or title does, like a modification time. */
data class SemanticEntry(val id: String, val title: String, val version: String)
