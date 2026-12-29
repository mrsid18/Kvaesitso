package de.mm20.launcher2.ui.launcher.pages.search

import de.mm20.launcher2.search.ResultScore

/** How a name matches, best first. */
internal enum class MatchKind { Exact, NamePrefix, WordPrefix, Contains, AllWords, Abbreviation, Fuzzy, Other }

/** What ranking needs to know about a result. Strings must be normalized. */
internal class RankInput(
    val label: String,
    val isApp: Boolean = false,
    /** Usage between 0 and 1 */
    val weight: Float = 0f,
    /** Found by a tag or a phone number, which isn't in the label */
    val isFoundOtherwise: Boolean = false,
    /** Such as a nickname */
    val otherNames: List<String> = emptyList(),
    /** What was opened for this query before, see [Choices] */
    val isChosen: Boolean = false,
)

/**
 * @property index into the inputs
 * @property isReal good enough to make guesses noise, see [strongOf]
 * @property isNearlyTyped the query is at least four fifths as long as the name
 */
internal class Ranked(
    val index: Int,
    val kind: MatchKind,
    val isReal: Boolean,
    val isApp: Boolean,
    val isNearlyTyped: Boolean,
    val isChosen: Boolean,
)

/**
 * Everything in [inputs], best first: what was chosen before, then by how the name matches, then
 * apps, then by Kvaesitso's own score and usage, then in the order given.
 */
internal fun rank(query: String, inputs: List<RankInput>): List<Ranked> {
    val q = query.trim()
    if (q.isEmpty()) return emptyList()
    val scores = FloatArray(inputs.size)
    val kinds = inputs.mapIndexed { i, input ->
        scores[i] = ResultScore.from(q, listOf(input.label)).score
        var kind = matchKind(q, input.label, scores[i])
        // Another name counts like the label, but doesn't pass for the name itself
        for (name in input.otherNames) {
            val score = ResultScore.from(q, listOf(name)).score
            kind = minOf(kind, maxOf(matchKind(q, name, score), MatchKind.WordPrefix))
            scores[i] = maxOf(scores[i], score)
        }
        if (input.isFoundOtherwise) minOf(kind, MatchKind.Contains) else kind
    }
    return inputs.indices
        .sortedWith(
            compareByDescending<Int> { inputs[it].isChosen }
                .thenBy { kinds[it] }
                .thenByDescending { inputs[it].isApp }
                .thenByDescending { scores[it] * 0.6f + inputs[it].weight * 0.4f }
        )
        .map {
            Ranked(
                index = it,
                kind = kinds[it],
                // A letter or two in the middle of a word is chance
                isReal = kinds[it] <= MatchKind.WordPrefix || (kinds[it] == MatchKind.Contains && q.length >= 3),
                isApp = inputs[it].isApp,
                isNearlyTyped = q.length * 5 >= inputs[it].label.length * 4,
                isChosen = inputs[it].isChosen,
            )
        }
}

/**
 * [ranked] without the guesses, if there is a real match among them. The engine also finds letters
 * scattered over long titles, which are noise next to one. What was chosen before stays.
 */
internal fun strongOf(ranked: List<Ranked>): List<Ranked> =
    if (ranked.any { it.isReal }) ranked.filter { it.isChosen || it.kind < MatchKind.Fuzzy } else ranked

/**
 * What Enter opens among [ranked] (the output of [rank], possibly filtered): what was chosen
 * before, else an exact name, else preferably an app with a word that starts with the query, unless
 * nearly a whole other name is typed, else the first. Null if there is none.
 */
internal fun bestOf(ranked: List<Ranked>): Ranked? {
    val strong = strongOf(ranked)
    return strong.firstOrNull { it.isChosen }
        ?: strong.firstOrNull { it.kind == MatchKind.Exact }
        ?: strong.firstOrNull { it.isApp && it.kind == MatchKind.NamePrefix }
        ?: strong.firstOrNull { !it.isApp && it.kind == MatchKind.NamePrefix && it.isNearlyTyped }
        ?: strong.firstOrNull { it.isApp && it.kind == MatchKind.WordPrefix }
        ?: strong.firstOrNull()
}

private fun matchKind(query: String, label: String, score: Float): MatchKind {
    val words = wordsOf(label)
    return when {
        label == query -> MatchKind.Exact
        label.startsWith(query) -> MatchKind.NamePrefix
        label.indices.any { label.startsWith(query, it) && (it == 0 || !label[it - 1].isLetterOrDigit()) } ->
            MatchKind.WordPrefix
        query in label -> MatchKind.Contains
        hasEveryWord(query, label, words) -> MatchKind.AllWords
        abbreviates(query, words) -> MatchKind.Abbreviation
        score >= 0.8f -> MatchKind.Fuzzy // the threshold of Kvaesitso's app search
        else -> MatchKind.Other
    }
}

private val NonWord = Regex("[^\\p{L}\\p{N}]+")

private fun wordsOf(label: String): List<String> = label.split(NonWord).filter { it.isNotEmpty() }

/** Whether each word of [query] starts one of the [words], or is in [label] and too long to be chance. */
private fun hasEveryWord(query: String, label: String, words: List<String>): Boolean =
    query.split(Regex("\\s+")).all { typed ->
        words.any { it.startsWith(typed, ignoreCase = true) } ||
                (typed.length >= 3 && label.contains(typed, ignoreCase = true))
    }

/** Whether [query] is made of the starts of consecutive [words], like "gm" or "goma" for Google Maps. */
private fun abbreviates(query: String, words: List<String>): Boolean {
    fun from(rest: String, word: Int): Boolean {
        if (rest.isEmpty()) return true
        if (word >= words.size) return false
        val common = words[word].commonPrefixWith(rest, ignoreCase = true).length
        return (1..common).any { from(rest.drop(it), word + 1) }
    }
    return words.indices.any { from(query, it) }
}
