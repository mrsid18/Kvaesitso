package de.mm20.launcher2.semantic

import kotlinx.coroutines.flow.Flow

/**
 * @property source the [SemanticSource.id] it came from
 * @property id the [SemanticEntry.id]
 * @property snippet the passage that matched, on one line
 */
data class SemanticMatch(
    val source: String,
    val id: String,
    val title: String,
    val snippet: String,
    val score: Float,
)

/** @property lastError what went wrong the last time, null once it worked again */
data class SemanticIndexStatus(
    val entries: Int = 0,
    val isIndexing: Boolean = false,
    val lastIndexed: Long? = null,
    val lastError: SemanticError? = null,
)

enum class SemanticError {
    /** The computer or service can't be reached. */
    Unreachable,
    /** It answered, but wants another API key, or one at all. */
    Unauthorized,
    /** It answered, but doesn't have the model. */
    ModelNotFound,
    /** It answered with something else than vectors. */
    BadResponse,
}

interface SemanticSearchService {
    val status: Flow<SemanticIndexStatus>

    /**
     * The entries closest in meaning to [query], best first, at most one per entry. Matches words in the
     * stored text instead when the provider doesn't answer in time. Empty when turned off. Never throws.
     */
    suspend fun search(query: String, limit: Int = 3): List<SemanticMatch>

    /** Brings the index up to date in the background. Does nothing when turned off. */
    fun requestIndex()

    /** Asks the provider for one vector. Null if that worked. */
    suspend fun testConnection(): SemanticError?

    /** Deletes the index with all text in it. */
    suspend fun clear()
}
