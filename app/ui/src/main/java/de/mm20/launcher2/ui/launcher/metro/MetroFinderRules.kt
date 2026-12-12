package de.mm20.launcher2.ui.launcher.metro

import java.text.Collator

internal data class FinderName(val key: String, val name: String, val normalized: String) {
    val words = Word.findAll(normalized).map { it.value }.toList()
    val nameStart = normalized.firstOrNull()
    val isOther = nameStart == null || nameStart !in 'a'..'z'

    private companion object {
        val Word = Regex("[\\p{L}\\p{M}\\p{N}]+")
    }
}

internal data class FinderResults(val matches: List<FinderName>, val nextLetters: Set<Char>)

internal const val MetroOtherQuery = "#"

internal val finderAlphabeticalOrder: Comparator<FinderName>
    get() {
        val collator = Collator.getInstance().apply { strength = Collator.SECONDARY }
        return Comparator<FinderName> { a, b -> collator.compare(a.name, b.name) }.thenBy { it.key }
    }

internal fun findMetroApps(
    names: List<FinderName>,
    query: String,
    weights: Map<String, Double> = emptyMap(),
): FinderResults {
    val alphabetical = finderAlphabeticalOrder
    if (query == MetroOtherQuery) {
        return FinderResults(names.filter { it.isOther }.sortedWith(alphabetical), emptySet())
    }
    val nextLetters = mutableSetOf<Char>()
    val matches = names.filter { app ->
        val matchedWords = app.words.filter { it.startsWith(query) }
        matchedWords.forEach { word ->
            word.getOrNull(query.length)?.takeIf { it in 'a'..'z' }?.let(nextLetters::add)
        }
        query.isEmpty() || matchedWords.isNotEmpty()
    }
    val order = if (query.isEmpty()) alphabetical else {
        compareByDescending<FinderName> { it.normalized.startsWith(query) }
            .thenByDescending { weights[it.key] ?: 0.0 }
            .then(alphabetical)
    }
    return FinderResults(matches.sortedWith(order), nextLetters)
}
