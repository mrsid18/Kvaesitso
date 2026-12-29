package de.mm20.launcher2.ui.launcher.pages.search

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

/** Whether [query] is a number alone, like "2048" or "-3.14". */
internal fun isPlainNumber(query: String): Boolean = PlainNumber.matches(query.trim())

private val PlainNumber = Regex("[+-]?(\\d+([.,]\\d+)*[.,]?|[.,]\\d+)")

/**
 * Whether [query] is part of a phone number, like "555 12" or "(0170) 12", and one of [numbers] has
 * its digits, also without the zeros in front, which a country code replaces.
 */
internal fun matchesPhoneNumber(query: String, numbers: List<String>): Boolean {
    if (!PhoneQuery.matches(query)) return false
    val digits = query.filter { it.isDigit() }
    if (digits.length < 3) return false
    // What is left must still be 3 digits, or "007" would find every number with a 7
    val wanted = listOf(digits, digits.trimStart('0')).filter { it.length >= 3 }
    return numbers.any { number ->
        val has = number.filter { it.isDigit() }
        wanted.any { it in has }
    }
}

private val PhoneQuery = Regex("[\\d\\s+().\\-/]+")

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
 * Indices of the [labels] that match [query], best first as [rank] has them, without guesses next
 * to better matches. All strings must be normalized.
 */
internal fun filterLabels(query: String, labels: List<String>): List<Int> {
    if (query.isBlank()) return labels.indices.toList()
    return strongOf(rank(query, labels.map { RankInput(it) }))
        .filter { it.kind != MatchKind.Other }
        .map { it.index }
}
