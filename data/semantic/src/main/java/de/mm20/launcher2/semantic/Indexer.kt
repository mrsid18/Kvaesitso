package de.mm20.launcher2.semantic

import de.mm20.launcher2.crashreporter.CrashReporter
import de.mm20.launcher2.preferences.search.SemanticSearchConfig
import kotlinx.coroutines.CancellationException

private const val BATCH = 32

/** @property removed ids to drop, @property changed entries to read and embed again */
internal data class Changes(val removed: Set<String>, val changed: List<SemanticEntry>)

/**
 * What to do to bring the [stored] versions of a source up to what it [listed]. If they are [stale], made
 * with another model, everything has changed.
 */
internal fun changes(listed: List<SemanticEntry>, stored: Map<String, String>, stale: Boolean): Changes {
    val entries = listed.distinctBy { it.id }
    return Changes(
        removed = stored.keys - entries.map { it.id }.toSet(),
        changed = entries.filter { stale || stored[it.id] != it.version },
    )
}

/**
 * One pass over the sources, with one configuration.
 *
 * @param isCurrent false once that configuration isn't wanted anymore
 * @param onChange called after the index changed
 */
internal class Indexer(
    private val index: SemanticIndex,
    private val client: EmbeddingClient,
    private val config: SemanticSearchConfig,
    private val isCurrent: suspend () -> Boolean,
    private val onChange: () -> Unit,
) {
    private val generation = index.generation

    /** False if it stopped early. Throws [EmbeddingException] if the provider fails. */
    suspend fun run(sources: List<SemanticSource>): Boolean {
        for (source in sources) {
            // A source that fails doesn't stop the others
            try {
                if (!update(source)) return false
            } catch (e: CancellationException) {
                throw e
            } catch (e: EmbeddingException) {
                throw e
            } catch (e: Exception) {
                CrashReporter.logException(e)
            }
        }
        return true
    }

    private suspend fun update(source: SemanticSource): Boolean {
        val listed = source.list() ?: return true
        if (!isCurrent()) return false

        val stale = index.madeWith() != madeWith(config.model)
        val (removed, changed) = changes(listed, index.versions(source.id), stale)
        if (removed.isNotEmpty()) {
            index.remove(source.id, removed)
            onChange()
        }

        val batch = mutableListOf<Pair<SemanticEntry, List<String>>>()
        var passages = 0
        for (entry in changed) {
            val text = try {
                source.read(entry)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                CrashReporter.logException(e)
                null
            } ?: continue
            val split = splitIntoPassages(entry.title, text)
            if (split.isEmpty()) {
                index.remove(source.id, listOf(entry.id))
                continue
            }
            batch += entry to split
            passages += split.size
            if (passages >= BATCH) {
                if (!store(source.id, batch)) return false
                batch.clear()
                passages = 0
            }
        }
        return batch.isEmpty() || store(source.id, batch)
    }

    private suspend fun store(source: String, batch: List<Pair<SemanticEntry, List<String>>>): Boolean {
        if (!isCurrent()) return false
        val prompts = batch.flatMap { (entry, passages) ->
            passages.map { documentPrompt(config.model, entry.title, it) }
        }
        val vectors = prompts.chunked(BATCH).flatMap { client.embed(config, it) }
        if (vectors.any { it.size != vectors[0].size }) throw EmbeddingException(SemanticError.BadResponse)
        if (!isCurrent()) return false

        var next = 0
        for ((entry, passages) in batch) {
            val own = vectors.subList(next, next + passages.size).map(::quantize)
            next += passages.size
            if (!index.put(generation, madeWith(config.model), source, entry, passages, own)) return false
        }
        onChange()
        return true
    }
}
