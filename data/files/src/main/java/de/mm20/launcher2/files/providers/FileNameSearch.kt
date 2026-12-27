package de.mm20.launcher2.files.providers

import de.mm20.launcher2.search.ResultScore

private val Whitespace = Regex("\\s+")
private val NonWord = Regex("[^\\p{L}\\p{N}]+")

/** With this many letters or fewer, the first word has to start the name. */
private const val ShortQueryLength = 3

internal fun queryWords(query: String): List<String> =
    query.split(Whitespace).filter { it.isNotEmpty() }

private fun isShort(words: List<String>) = words.sumOf { it.length } <= ShortQueryLength

/**
 * One LIKE pattern per word, to be used with ESCAPE '\'. [start] is what comes before a word
 * that has to start the name.
 */
internal fun likePatterns(words: List<String>, start: String = ""): List<String> {
    return words.mapIndexed { i, word ->
        val escaped = word.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")
        if (i == 0 && isShort(words)) "$start$escaped%" else "%$escaped%"
    }
}

/** What [likePatterns] asks of a name, for where only the whole path can be queried. */
internal fun nameMatches(name: String, words: List<String>): Boolean {
    if (isShort(words) && !name.startsWith(words.first(), ignoreCase = true)) return false
    return words.all { name.contains(it, ignoreCase = true) }
}

/**
 * Indices of [names] with their scores, best first: names that start with the query, then those
 * with more of its words as whole words or starts of words, then by score. Ties keep the given
 * order. All strings must be normalized.
 */
internal fun rankNames(query: String, names: List<String>): List<Pair<Int, ResultScore>> {
    val words = queryWords(query)
    val phrase = words.joinToString(" ")
    val scores = names.map { name ->
        // The words may be in any order in the name, which scoring the query as a whole misses
        val perWord = words.map { ResultScore.from(it, listOf(name)).score }.average().toFloat()
        maxOf(ResultScore.from(phrase, listOf(name)), ResultScore(perWord))
    }
    val wordPoints = names.map { name ->
        val nameWords = name.split(NonWord)
        words.sumOf { word ->
            val points: Int = when {
                word in nameWords -> 2
                nameWords.any { it.startsWith(word) } -> 1
                else -> 0
            }
            points
        }
    }
    return names.indices
        .sortedWith(
            compareByDescending<Int> { names[it].startsWith(phrase) }
                .thenByDescending { wordPoints[it] }
                .thenByDescending { scores[it] }
        )
        .map { it to scores[it] }
}
