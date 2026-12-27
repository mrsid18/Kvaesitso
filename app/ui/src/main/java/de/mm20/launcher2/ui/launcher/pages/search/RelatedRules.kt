package de.mm20.launcher2.ui.launcher.pages.search

import de.mm20.launcher2.semantic.SemanticMatch

/** How long typing has to stop before asking what is related. */
internal const val RelatedDelayMs = 300L

/** More are asked for than shown, as some are left out. */
internal const val RelatedAsked = 10
private const val RelatedShown = 3
private const val RelatedMinLength = 3

/** What to search by meaning for [typed], or null to not ask. */
internal fun relatedQuery(typed: String): String? {
    val (prefix, query) = splitPrefix(typed)
    return query.trim().takeIf { prefix == null && it.length >= RelatedMinLength }
}

/**
 * What [matches] stand for, best first. [app] and [note] return null for what is hidden, gone or
 * can't be opened; that and unknown sources are left out. So are notes with nothing in them, which are
 * close to anything.
 */
internal fun <T : Any> resolveRelated(
    matches: List<SemanticMatch>,
    app: (id: String) -> T?,
    note: (SemanticMatch) -> T?,
): List<T> = matches.mapNotNull {
    when (it.source) {
        "apps" -> app(it.id)
        "notes" -> if (it.snippet.isBlank()) null else note(it)
        else -> null
    }
}

/** The few of [related] to show: those that aren't among the normal matches, [onScreen], already. */
internal fun <T> shownRelated(related: List<T>, onScreen: Set<String>, nameOnScreen: (T) -> String): List<T> =
    related.filterNot { nameOnScreen(it) in onScreen }.take(RelatedShown)
