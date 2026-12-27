package de.mm20.launcher2.semantic

private const val PASSAGE_LENGTH = 1000
private const val MAX_PASSAGES = 200
private const val SNIPPET_LENGTH = 160
private const val MAX_WORDS = 16

/** Where a passage may end, the best places first. */
private val BORDERS = listOf(
    Regex("\n(?=#{1,6} )"),
    Regex("\n[ \t\r]*\n"),
    Regex("\n"),
    Regex("[.!?](?=\\s)|[。！？]"),
    Regex("\\s"),
)

private val WHITESPACE = Regex("\\s+")
private val WORD = Regex("[\\p{L}\\p{M}\\p{N}]+")
private val STOP_WORDS = setOf(
    "a", "an", "and", "are", "for", "how", "i", "in", "is", "me", "my", "of", "on", "or", "the", "to",
    "what", "where", "with",
)

/**
 * [text] in pieces of about a thousand characters, each of which gets a vector. An entry that is only a
 * [title] still has one, empty.
 */
internal fun splitIntoPassages(title: String, text: String): List<String> {
    val passages = sequence {
        var start = 0
        while (text.length - start > PASSAGE_LENGTH) {
            // One more than fits, to see what follows the last character
            val window = text.substring(start, start + PASSAGE_LENGTH + 1)
            val length = BORDERS.firstNotNullOfOrNull { border ->
                border.findAll(window, PASSAGE_LENGTH / 2)
                    .lastOrNull { it.range.last < PASSAGE_LENGTH }
                    ?.let { it.range.last + 1 }
            } ?: if (window[PASSAGE_LENGTH - 1].isHighSurrogate()) PASSAGE_LENGTH - 1 else PASSAGE_LENGTH
            yield(window.substring(0, length))
            start += length
        }
        yield(text.substring(start))
    }.map { it.trim() }.filter { it.isNotEmpty() }.take(MAX_PASSAGES).toList()

    return if (passages.isEmpty() && title.isNotBlank()) listOf("") else passages
}

/** [passage] as one short line to show under [title]. */
internal fun snippet(title: String, passage: String): String {
    var line = passage.replace(WHITESPACE, " ").trim()
    val name = title.replace(WHITESPACE, " ").trim()
    val start = line.trimStart('#', ' ')
    if (name.isNotEmpty() && start.startsWith(name, ignoreCase = true) &&
        start.getOrNull(name.length)?.isLetterOrDigit() != true
    ) {
        line = start.substring(name.length).trimStart { it.isWhitespace() || it in ":-–—.,|" }
    }
    if (line.length <= SNIPPET_LENGTH) return line

    var end = line.lastIndexOf(' ', SNIPPET_LENGTH - 1).takeIf { it > SNIPPET_LENGTH / 2 } ?: (SNIPPET_LENGTH - 1)
    if (line[end - 1].isHighSurrogate()) end--
    return line.substring(0, end).trimEnd() + "…"
}

/**
 * The words of [query] to look for in the stored text, without the most common English ones. The last word
 * always stays, as it may not be typed to the end.
 */
internal fun queryWords(query: String): List<String> {
    val words = WORD.findAll(query.lowercase()).map { it.value }.take(MAX_WORDS).toList()
    return words.filterIndexed { i, word -> i == words.lastIndex || word !in STOP_WORDS }
}

/**
 * An FTS4 expression for passages with all of [words], or [any] of them. The last one also matches as the
 * start of a word. Quoted and, coming from [queryWords], lower case, so that none is taken for an operator.
 */
internal fun matchExpression(words: List<String>, any: Boolean): String {
    return words.mapIndexed { i, word -> if (i == words.lastIndex) "\"$word*\"" else "\"$word\"" }
        .joinToString(if (any) " OR " else " ")
}

/**
 * How well a row matched, from 0 to 1, by what FTS4's `offsets()` says about it: for each hit the column,
 * the number of the word, the position and the length. Words found in the title (column 0) count more.
 */
internal fun wordScore(offsets: String, words: Int): Float {
    val numbers = offsets.split(' ')
    val found = HashSet<String>()
    val inTitle = HashSet<String>()
    for (i in 0..numbers.size - 4 step 4) {
        found += numbers[i + 1]
        if (numbers[i] == "0") inTitle += numbers[i + 1]
    }
    return (found.size + 2f * inTitle.size) / (3f * words)
}
