package de.mm20.launcher2.ui.launcher.metro

/**
 * Where typing can start in [label]: from each of its words on to its end, with only the letters a to z,
 * which are the keys of the finder. "Google Maps" can be found by "goo" and by "map".
 */
internal fun metroFinderStarts(label: String): List<String> {
    val lower = label.lowercase()
    val starts = ArrayList<String>(2)
    var inWord = false
    for (i in lower.indices) {
        val part = lower[i].isLetterOrDigit()
        if (part && !inWord) lower.substring(i).filter { it in 'a'..'z' }.takeIf { it.isNotEmpty() }?.let(starts::add)
        inWord = part
    }
    return starts
}

/** The apps that [typed] finds, by index, and the letters that can come next without finding none. */
internal data class MetroFound(val hits: List<Int>, val next: Set<Char>)

/** What [typed] finds among apps with the [starts] of [metroFinderStarts]. Nothing typed finds all of them. */
internal fun metroFind(starts: List<List<String>>, typed: String): MetroFound {
    val hits = ArrayList<Int>()
    val next = HashSet<Char>()
    starts.forEachIndexed { i, words ->
        var hit = false
        for (word in words) {
            if (!word.startsWith(typed)) continue
            hit = true
            word.getOrNull(typed.length)?.let(next::add)
        }
        if (hit || typed.isEmpty()) hits += i
    }
    return MetroFound(hits, next)
}

/** The step of the sky for the [index]th of [count] rows of the finder: spread over the sky for long lists. */
internal fun metroFinderStep(index: Int, count: Int): Int =
    if (count > MetroSheetRows) index * MetroSheetRows / count else (index + 3).coerceAtMost(MetroSheetRows - 1)
