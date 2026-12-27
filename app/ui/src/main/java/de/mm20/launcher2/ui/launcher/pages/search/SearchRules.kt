package de.mm20.launcher2.ui.launcher.pages.search

import de.mm20.launcher2.search.ResultScore

/** A letter and a space in front of the query search only one kind of thing, or do one thing with it. */
internal enum class SearchPrefix(val letter: Char) {
    Contact('c'),
    /** Contacts with a phone number; opening one calls it. */
    Phone('p'),
    /** Contacts with a phone number; opening one writes them a text message. */
    Message('m'),
    /** Contacts with a phone number; opening one opens their WhatsApp chat. */
    WhatsApp('w'),
    File('f'),
    Event('e'),
    /** Searches the web for the query, whatever else matches. */
    Web('g'),
    /** Looks the query up in the maps app, whatever else matches. */
    Maps('n');

    /** Enter uses the query itself, so there are no matches to choose from. */
    val isDirect get() = this == Web || this == Maps
}

/** Splits "c goli" into the prefix and "goli". Without a prefix, all of [typed] is the query. */
internal fun splitPrefix(typed: String): Pair<SearchPrefix?, String> {
    val prefix = SearchPrefix.entries.firstOrNull { typed.startsWith(it.letter, ignoreCase = true) }
    if (prefix == null || typed.getOrNull(1) != ' ') return null to typed
    return prefix to typed.drop(1).trimStart()
}

/** The keys counted for [prefix] in [counts] ("Phone|key" to count), highest count first. */
internal fun mostUsedKeys(counts: Map<String, *>, prefix: SearchPrefix, limit: Int): List<String> {
    val start = "${prefix.name}|"
    return counts.entries
        .filter { it.key.startsWith(start) }
        .sortedWith(compareByDescending<Map.Entry<String, *>> { it.value as? Int ?: 0 }.thenBy { it.key })
        .take(limit)
        .map { it.key.removePrefix(start) }
}

/**
 * Enter prefers apps among the results of [withoutWeakMatches], unless the user has typed
 * nearly a whole other name. Prefixes win over scores and ties keep the engine's order.
 */
internal fun bestMatchIndex(
    query: String,
    labels: List<String>,
    scores: List<Float>,
    isApp: (Int) -> Boolean = { false },
): Int? {
    val q = query.trim()
    if (q.isEmpty() || labels.isEmpty()) return null
    fun startsWithQuery(i: Int) = labels[i].startsWith(q, ignoreCase = true)

    val apps = labels.indices.filter(isApp)
    if (apps.isEmpty()) {
        return labels.indices.firstOrNull(::startsWithQuery) ?: labels.indices.maxByOrNull { scores[it] }
    }
    return apps.firstOrNull(::startsWithQuery)
        ?: labels.indices.firstOrNull { startsWithQuery(it) && q.length * 5 >= labels[it].length * 4 }
        ?: apps.maxByOrNull { scores[it] }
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
 * Indices of the matches worth showing. Once a name has a word that starts with [query], or contains
 * it if it is long enough not to be chance, only names that contain it (or each of its words, in any
 * order) or that it abbreviates are left; the engine also finds its letters scattered over
 * long titles, and scores those just as high.
 */
internal fun withoutWeakMatches(query: String, labels: List<String>): List<Int> {
    val q = query.trim()
    val words = labels.map { label -> label.split(NonWord).filter { it.isNotEmpty() } }
    val exact = q.isNotEmpty() && labels.indices.any { i ->
        labels[i].startsWith(q, ignoreCase = true) || words[i].any { it.startsWith(q, ignoreCase = true) } ||
                (q.length >= 3 && labels[i].contains(q, ignoreCase = true))
    }
    if (!exact) return labels.indices.toList()
    val typed = q.split(Regex("\\s+"))
    fun hasEveryWord(i: Int) = typed.all { word ->
        words[i].any { it.startsWith(word, ignoreCase = true) } ||
                (word.length >= 3 && labels[i].contains(word, ignoreCase = true))
    }
    return labels.indices.filter {
        labels[it].contains(q, ignoreCase = true) || hasEveryWord(it) || abbreviates(q, words[it])
    }
}

private val NonWord = Regex("[^\\p{L}\\p{N}]+")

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

/**
 * Indices of the [labels] that match [query], best first: names that start with it, then by
 * Kvaesitso's own score, then in the order given. All strings must be normalized.
 */
internal fun filterLabels(query: String, labels: List<String>): List<Int> {
    if (query.isEmpty()) return labels.indices.toList()
    val matches = labels.indices
        .map { it to ResultScore.from(query, listOf(labels[it])).score }
        .filter { (_, score) -> score >= 0.8f } // the threshold of Kvaesitso's app search
    return withoutWeakMatches(query, matches.map { labels[it.first] })
        .map { matches[it] }
        .sortedWith(
            compareByDescending<Pair<Int, Float>> { (i, _) -> labels[i].startsWith(query) }
                .thenByDescending { (_, score) -> score }
        )
        .map { (i, _) -> i }
}
