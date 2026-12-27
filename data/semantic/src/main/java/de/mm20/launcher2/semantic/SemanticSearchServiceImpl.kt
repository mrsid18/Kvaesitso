package de.mm20.launcher2.semantic

import android.content.Context
import android.os.SystemClock
import android.util.Log
import de.mm20.launcher2.preferences.search.SemanticSearchConfig
import de.mm20.launcher2.preferences.search.SemanticSearchSettings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** How long a search waits for the query's vector before it looks for words instead. */
private const val QUERY_TIMEOUT = 1_500L

/** How long searches leave a provider alone that couldn't be reached. */
private const val OFFLINE_PAUSE = 30_000L

/** How long [SemanticSearchService.testConnection] waits, with time to load the model. */
private const val TEST_TIMEOUT = 30_000L

internal class SemanticSearchServiceImpl(
    private val context: Context,
    private val settings: SemanticSearchSettings,
    private val sources: () -> List<SemanticSource>,
) : SemanticSearchService {
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val index = SemanticIndex(context)
    private val client = EmbeddingClient()
    private val state = MutableStateFlow(SemanticIndexStatus())

    private val runMutex = Mutex()

    /** Guards [isRunning] and [runAgain]. */
    private val lock = Any()
    private var isRunning = false
    private var runAgain = false

    /** Searches don't try the network before this [SystemClock.elapsedRealtime]. */
    @Volatile
    private var offlineUntil = 0L
    private var warmUp: Job? = null

    init {
        // Periodic work outlives the process, so it is enough that this starts with the first use
        scope.launch {
            var previous: SemanticSearchConfig? = null
            settings.config.collect { config ->
                if (previous != null) {
                    offlineUntil = 0
                    state.update { it.copy(lastError = null) }
                }
                if (config.isUsable) {
                    SemanticIndexWorker.schedule(context)
                    // Only for a change, not each time the app starts
                    if (previous != null) SemanticIndexWorker.runNow(context)
                } else {
                    SemanticIndexWorker.cancel(context)
                }
                previous = config
            }
        }
    }

    override val status: Flow<SemanticIndexStatus> = state.onStart { withContext(Dispatchers.IO) { refresh() } }

    private fun refresh() {
        state.update { it.copy(entries = index.entryCount(), lastIndexed = index.lastIndexed()) }
    }

    override fun requestIndex() {
        scope.launch {
            if (!settings.config.first().isUsable) return@launch
            synchronized(lock) {
                // A run that is going on does another pass, instead of being replaced
                runAgain = true
                if (!isRunning) SemanticIndexWorker.runNow(context)
            }
        }
    }

    /** Brings the index up to date. Returns what the provider did wrong, if it did. */
    suspend fun index(): SemanticError? = runMutex.withLock {
        withContext(Dispatchers.IO) {
            synchronized(lock) { isRunning = true }
            state.update { it.copy(isIndexing = true) }
            try {
                var error: SemanticError?
                do {
                    synchronized(lock) { runAgain = false }
                    error = pass()
                } while (synchronized(lock) { runAgain.also { isRunning = it } })
                error
            } finally {
                synchronized(lock) { isRunning = false }
                state.update { it.copy(isIndexing = false) }
            }
        }
    }

    private suspend fun pass(): SemanticError? {
        val config = settings.config.first()
        if (!config.isUsable) return null
        val indexer = Indexer(
            index, client, config.url, config.model,
            isCurrent = { settings.config.first() == config },
            onChange = ::refresh,
        )
        return try {
            if (indexer.run(sources())) {
                index.setLastIndexed(System.currentTimeMillis())
                refresh()
                state.update { it.copy(lastError = null) }
            }
            null
        } catch (e: EmbeddingException) {
            state.update { it.copy(lastError = e.error) }
            e.error
        }
    }

    override suspend fun search(query: String, limit: Int): List<SemanticMatch> = withContext(Dispatchers.Default) {
        try {
            val config = settings.config.first()
            val text = query.trim()
            if (!config.isUsable || text.isEmpty() || limit <= 0) emptyList()
            else byMeaning(config, text, limit) ?: byWords(text, limit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Only the type: messages of SQLite can contain the query
            Log.e("MM20", "Semantic search failed: ${e.javaClass.name}")
            emptyList()
        }
    }

    /** Null if the query can't be compared by meaning now. */
    private suspend fun byMeaning(config: SemanticSearchConfig, query: String, limit: Int): List<SemanticMatch>? {
        val vectors = index.vectors()
        if (vectors.size == 0 || vectors.madeWith != madeWith(config.model)) return null
        if (SystemClock.elapsedRealtime() < offlineUntil) return null

        val answer = try {
            withTimeoutOrNull(QUERY_TIMEOUT) {
                client.embed(config.url, config.model, listOf(queryPrompt(config.model, query))).first()
            }
        } catch (e: EmbeddingException) {
            if (e.error == SemanticError.Unreachable) pause()
            return null
        }
        if (answer == null) {
            pause()
            loadModel(config)
            return null
        }

        if (answer.size != vectors.dimensions) {
            // The same name, but another model
            index.forgetModel()
            requestIndex()
            return null
        }
        val coroutine = currentCoroutineContext()
        return vectors.closest(quantize(answer), limit, minimumScore(config.model)) { coroutine.ensureActive() }
            .mapNotNull { match(it.passage, it.score) }
    }

    private fun pause() {
        offlineUntil = SystemClock.elapsedRealtime() + OFFLINE_PAUSE
    }

    /**
     * A provider that is slow to answer may still be loading the model, which it gives up on when the request
     * is cancelled. So ask once more and wait, and search by meaning again as soon as that works.
     */
    @Synchronized
    private fun loadModel(config: SemanticSearchConfig) {
        if (warmUp?.isActive == true) return
        warmUp = scope.launch {
            try {
                client.embed(config.url, config.model, listOf(queryPrompt(config.model, "hello")))
                offlineUntil = 0
            } catch (e: EmbeddingException) {
                pause()
            }
        }
    }

    private suspend fun byWords(query: String, limit: Int): List<SemanticMatch> {
        val words = queryWords(query)
        if (words.isEmpty()) return emptyList()
        var hits = index.matchWords(matchExpression(words, any = false))
        if (hits.isEmpty() && words.size > 1) hits = index.matchWords(matchExpression(words, any = true))
        currentCoroutineContext().ensureActive()

        return hits.map { it to wordScore(it.offsets, words.size) }
            .sortedByDescending { (_, score) -> score }
            .distinctBy { (hit, _) -> hit.entry }
            .take(limit)
            .mapNotNull { (hit, score) -> match(hit.passage, score) }
    }

    private fun match(passage: Long, score: Float): SemanticMatch? {
        val (source, entry, title, text) = index.passage(passage) ?: return null
        return SemanticMatch(source, entry, title, snippet(title, text), score)
    }

    override suspend fun testConnection(): SemanticError? {
        val config = settings.config.first()
        if (config.url.isBlank()) return SemanticError.Unreachable
        if (config.model.isBlank()) return SemanticError.ModelNotFound
        return try {
            val answer = withTimeoutOrNull(TEST_TIMEOUT) {
                client.embed(config.url, config.model, listOf(queryPrompt(config.model, "hello")))
            }
            if (answer == null) return SemanticError.Unreachable
            offlineUntil = 0
            state.update { it.copy(lastError = null) }
            null
        } catch (e: EmbeddingException) {
            e.error
        }
    }

    override suspend fun clear() {
        withContext(Dispatchers.IO) {
            synchronized(lock) { runAgain = false }
            index.delete()
            state.update { SemanticIndexStatus(isIndexing = it.isIndexing) }
        }
    }
}
