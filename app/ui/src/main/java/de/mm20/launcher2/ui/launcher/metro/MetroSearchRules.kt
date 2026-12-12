package de.mm20.launcher2.ui.launcher.metro

import java.text.BreakIterator
import java.text.Normalizer
import java.util.Locale

internal fun metroSearchQueryFromFinder(letters: String) = if (letters == MetroOtherQuery) "" else letters

internal fun metroQuerySize(query: String) = when (query.codePointCount(0, query.length)) {
    in 0..9 -> 68
    in 10..18 -> 40
    else -> 28
}

private val combiningMarks = Regex("\\p{M}+")

private fun completionKey(text: String) = Normalizer.normalize(text.uppercase(Locale.ROOT), Normalizer.Form.NFD)
    .replace(combiningMarks, "")

private fun String.hasUnsafeBidi() = codePoints().anyMatch {
    Character.getType(it) == Character.FORMAT.toInt() || Character.isISOControl(it) ||
        when (Character.getDirectionality(it)) {
            Character.DIRECTIONALITY_RIGHT_TO_LEFT, Character.DIRECTIONALITY_RIGHT_TO_LEFT_ARABIC,
            Character.DIRECTIONALITY_ARABIC_NUMBER -> true
            else -> false
        }
}

internal fun metroCompletion(query: String, appName: String, rtlLayout: Boolean): String {
    if (query.isBlank() || rtlLayout || query.hasUnsafeBidi() || appName.hasUnsafeBidi()) return ""
    val prefix = completionKey(query)
    if (prefix.isEmpty() || !completionKey(appName).startsWith(prefix)) return ""

    // Match at a boundary in the original label, not an index into the normalized string.
    val boundaries = BreakIterator.getCharacterInstance(Locale.ROOT).apply { setText(appName) }
    var end = boundaries.next()
    while (end != BreakIterator.DONE) {
        val candidate = completionKey(appName.substring(0, end))
        if (candidate == prefix) return appName.substring(end)
        if (!prefix.startsWith(candidate)) break
        end = boundaries.next()
    }
    return ""
}

// Same launch priority as normal search; the tools have actions of their own, not an Enter target.
internal enum class MetroSearchGroup(val canLaunch: Boolean = true) {
    Apps, Shortcuts, Calendar, Places, Contacts, Wikipedia, Websites, Files,
    Calculator(false), UnitConverter(false), Actions,
}

internal class MetroSearchResults<T : Any>(
    val query: String,
    results: Map<MetroSearchGroup, List<T>>,
    initialResultsReady: Boolean,
    isWebSearch: (T) -> Boolean = { false },
) {
    private val topGroup = MetroSearchGroup.entries.firstOrNull { it.canLaunch && !results[it].isNullOrEmpty() }
    val bestMatch = results[topGroup]?.firstOrNull()
    val groupsFromQuery = MetroSearchGroup.entries.mapNotNull { group ->
        val items = results[group].orEmpty().let { if (group == topGroup) it.drop(1) else it }
        if (items.isEmpty()) null else group to items
    }
    val noMatches = initialResultsReady && MetroSearchGroup.entries.all {
        it == MetroSearchGroup.Actions || results[it].isNullOrEmpty()
    }
    val webSearch = if (noMatches) results[MetroSearchGroup.Actions]?.firstOrNull(isWebSearch) else null

    fun enterTarget(enabled: Boolean, displayed: MetroSearchResults<T>?, input: String): T? =
        bestMatch?.takeIf { enabled && query == input && displayed?.query == query && displayed.bestMatch === it }
}

internal fun metroAppsReady(enabled: Boolean, apps: Collection<*>?) = !enabled || apps != null
