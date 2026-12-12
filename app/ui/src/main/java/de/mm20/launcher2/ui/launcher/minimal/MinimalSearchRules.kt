package de.mm20.launcher2.ui.launcher.minimal

import de.mm20.launcher2.search.ResultScore

/**
 * Index of the match Enter opens: the first whose name starts with [query] (case-insensitive),
 * else the one with the best [scores]. The scores are Kvaesitso's own (`ResultScore`), which
 * already rewards word starts and usage-independent fuzziness; ties keep the engine's order.
 * Null for a blank query or no matches.
 */
internal fun bestMatchIndex(query: String, labels: List<String>, scores: List<Float>): Int? {
    val q = query.trim()
    if (q.isEmpty() || labels.isEmpty()) return null
    val prefix = labels.indexOfFirst { it.startsWith(q, ignoreCase = true) }
    if (prefix >= 0) return prefix
    var best = 0
    for (i in 1 until labels.size) if (scores[i] > scores[best]) best = i
    return best
}

/**
 * The rest of [label] to draw after the typed [query], or "" if it does not start with it.
 * startsWith(ignoreCase) compares char by char, so the query length is a valid index into
 * [label] even where case mapping changes lengths ('İ').
 */
internal fun ghostFor(query: String, label: String?): String {
    if (label == null || query.isEmpty() || label.length <= query.length) return ""
    return if (label.startsWith(query, ignoreCase = true)) label.substring(query.length) else ""
}

/** Font size in sp of the big field, so that typed text and ghost fit on one line. */
internal fun fieldTextSizeSp(typedLength: Int, ghostLength: Int): Int = when (typedLength + ghostLength) {
    in 0..9 -> 68
    in 10..18 -> 40
    else -> 28
}

internal enum class EnterTarget { Match, Action, None }

internal fun enterTarget(
    query: String,
    hasMatch: Boolean,
    hasAction: Boolean,
    hasResult: Boolean,
    launchOnEnter: Boolean,
): EnterTarget = when {
    query.isBlank() || hasResult || !launchOnEnter -> EnterTarget.None
    hasMatch -> EnterTarget.Match
    hasAction -> EnterTarget.Action
    else -> EnterTarget.None
}

/** What the line above the field says. The UI maps it to strings. */
internal sealed interface SearchNote {
    data object Hint : SearchNote
    data object NoMatches : SearchNote
    data object NoMatchesWeb : SearchNote
    /** Matches exist but Enter does not launch them (setting off). */
    data object Silent : SearchNote
    data class Opens(val name: String) : SearchNote
    data class NoMatchesAction(val label: String) : SearchNote
    data class Result(val text: String) : SearchNote
}

internal fun searchNote(
    query: String,
    bestLabel: String?,
    actionLabel: String?,
    actionIsWeb: Boolean,
    result: String?,
    launchOnEnter: Boolean,
): SearchNote {
    if (query.isBlank()) return SearchNote.Hint
    if (result != null) return SearchNote.Result(result)
    return when (enterTarget(query, bestLabel != null, actionLabel != null, false, launchOnEnter)) {
        EnterTarget.Match -> SearchNote.Opens(bestLabel!!)
        EnterTarget.Action -> if (actionIsWeb) SearchNote.NoMatchesWeb else SearchNote.NoMatchesAction(actionLabel!!)
        EnterTarget.None -> if (bestLabel != null) SearchNote.Silent else SearchNote.NoMatches
    }
}

/**
 * Indices of the [labels] that match [query], best first: names that start with it, then by
 * Kvaesitso's own score, then in the order given. All strings must be normalized.
 */
internal fun filterLabels(query: String, labels: List<String>): List<Int> {
    if (query.isEmpty()) return labels.indices.toList()
    return labels.indices
        .map { it to ResultScore.from(query, listOf(labels[it])).score }
        .filter { (_, score) -> score >= 0.8f } // the threshold of Kvaesitso's app search
        .sortedWith(
            compareByDescending<Pair<Int, Float>> { (i, _) -> labels[i].startsWith(query) }
                .thenByDescending { (_, score) -> score }
        )
        .map { (i, _) -> i }
}
