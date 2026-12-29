package de.mm20.launcher2.ui.launcher.pages.search

import android.content.Context
import androidx.core.content.edit
import de.mm20.launcher2.ui.launcher.search.SearchCategory

private const val MaxQueries = 300

/** Counts below this are forgotten. */
private const val MinCount = 0.1f

/**
 * What was opened for one query.
 *
 * @property usedAt when the last choice was made
 * @property counts key to count, the last chosen one last
 */
internal class Choices(val usedAt: Long, val counts: Map<String, Float>) {
    /** What comes first for the query: the highest count, the latest of equal ones. */
    val learned: String?
        get() = counts.entries.toList().asReversed().maxByOrNull { it.value }?.key

    /**
     * Counts [key] once more and the others half as much. So one choice is enough for a new query,
     * but one stray tap doesn't undo a habit.
     */
    fun choose(key: String, now: Long): Choices {
        val others = (counts - key).mapValues { it.value / 2 }.filterValues { it >= MinCount }
        return Choices(now, others + (key to (counts[key] ?: 0f) + 1))
    }

    /** A line with [usedAt], then one with the count and the key of each. */
    fun encode(): String =
        (listOf("$usedAt") + counts.map { "${it.value}\t${it.key}" }).joinToString("\n")

    companion object {
        val None = Choices(0, emptyMap())

        fun decode(text: String?): Choices {
            if (text == null) return None
            val lines = text.split('\n')
            val counts = lines.drop(1).mapNotNull { line ->
                val count = line.substringBefore('\t').toFloatOrNull() ?: return@mapNotNull null
                line.substringAfter('\t') to count
            }
            return Choices(lines.first().toLongOrNull() ?: 0, counts.toMap())
        }
    }
}

/** The queries of [all] (to [Choices.encode]) over [max], the least recently used ones. */
internal fun leastRecent(all: Map<String, *>, max: Int): List<String> {
    if (all.size <= max) return emptyList()
    return all.entries
        .sortedBy { Choices.decode(it.value as? String).usedAt }
        .take(all.size - max)
        .map { it.key }
}

/**
 * The [Choices] by kind of search and normalized query. They stay on the device and out of backups.
 * The preferences are kept in memory once loaded, so only the one entry asked for is parsed.
 */
internal object SearchChoices {
    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences("search_choices", Context.MODE_PRIVATE)

    /** [category] is that of the prefix, null without one: "p sam" asks for something else than "sam". */
    private fun id(category: SearchCategory?, query: String) = "${category?.name.orEmpty()}|$query"

    fun record(context: Context, category: SearchCategory?, query: String, key: String) {
        val prefs = prefs(context)
        val id = id(category, query)
        val entry = Choices.decode(prefs.getString(id, null)).choose(key, System.currentTimeMillis()).encode()
        val dropped = leastRecent(prefs.all + (id to entry), MaxQueries)
        prefs.edit {
            putString(id, entry)
            dropped.forEach { remove(it) }
        }
    }

    /** The key that comes first for [query], if one was chosen before. Not for the main thread. */
    fun learned(context: Context, category: SearchCategory?, query: String): String? =
        Choices.decode(prefs(context).getString(id(category, query), null)).learned
}
