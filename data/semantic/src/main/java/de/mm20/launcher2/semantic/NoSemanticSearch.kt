package de.mm20.launcher2.semantic

import kotlinx.coroutines.flow.flowOf

/** Stands in until the real one exists. */
internal class NoSemanticSearch : SemanticSearchService {
    override val status = flowOf(SemanticIndexStatus())
    override suspend fun search(query: String, limit: Int) = emptyList<SemanticMatch>()
    override fun requestIndex() {}
    override suspend fun testConnection(): SemanticError? = SemanticError.Unreachable
    override suspend fun clear() {}
}
