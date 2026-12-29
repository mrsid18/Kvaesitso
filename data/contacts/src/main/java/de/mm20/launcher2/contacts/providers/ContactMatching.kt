package de.mm20.launcher2.contacts.providers

import de.mm20.launcher2.search.ResultScore

/** A local contact as [ContactIndex] keeps it. */
internal class IndexedContact(
    val id: Long,
    val rawIds: Set<Long>,
    /** The display name and other names, as stored */
    val names: List<String>,
    /** [names], normalized */
    val normalizedNames: List<String>,
    /** Phone numbers, see [digitsOf] */
    val numbers: List<String>,
)

/** The digits in [text], without anything that numbers are formatted with. */
internal fun digitsOf(text: String): String = buildString {
    for (char in text) char.digitToIntOrNull()?.let { append(it) }
}

private const val MaxResults = 20
private const val MinPhoneDigits = 3
private const val PhonePunctuation = " +-()./"
private val NonWord = Regex("[^\\p{L}\\p{N}]+")

private class Hit(val contact: IndexedContact, val tier: Int, val position: Int, val score: Float)

/**
 * The [MaxResults] best matches among [contacts] for the normalized and trimmed [query]: names that
 * start with it, then names with a word that does, then names that contain it, then phone numbers,
 * the earlier in the number the better, then names with its words in another order, then whatever
 * else [ResultScore] matches.
 */
internal fun matchContacts(
    query: String,
    contacts: List<IndexedContact>,
    checkCancelled: () -> Unit = {},
): List<IndexedContact> {
    val words = query.split(NonWord).filter { it.isNotEmpty() }
    val digits =
        if (query.all { it.isDigit() || it in PhonePunctuation }) digitsOf(query) else ""

    return contacts.mapNotNull { contact ->
        checkCancelled()
        val names = contact.normalizedNames
        val score = ResultScore.from(query, primaryFields = names).score
        val position =
            if (digits.length >= MinPhoneDigits) phonePosition(digits, contact.numbers) else null
        val tier = when {
            names.any { it.startsWith(query) } -> 0
            names.any { startsWord(it, query) } -> 1
            names.any { query in it } -> 2
            position != null -> 3
            words.isNotEmpty() && names.any { name -> words.all { startsWord(name, it) } } -> 4
            score >= ResultScore.MatchThreshold -> 5
            else -> return@mapNotNull null
        }
        Hit(contact, tier, if (tier == 3) position!! else 0, score)
    }
        .sortedWith(
            compareBy<Hit> { it.tier }
                .thenBy { it.position }
                .thenByDescending { it.score }
                .thenBy { it.contact.names.firstOrNull() }
        )
        .take(MaxResults)
        .map { it.contact }
}

/** Whether a word of [name] starts with [start]. */
private fun startsWord(name: String, start: String): Boolean {
    var i = name.indexOf(start)
    while (i >= 0) {
        if (i == 0 || !name[i - 1].isLetterOrDigit()) return true
        i = name.indexOf(start, i + 1)
    }
    return false
}

/**
 * Where [digits] are first found in one of the [numbers], or null. Leading zeros are optional, so
 * that a national number finds an international one: 0171 is found in +49171.
 */
private fun phonePosition(digits: String, numbers: List<String>): Int? {
    val local = digits.trimStart('0')
    return numbers.mapNotNull { number ->
        var position = number.indexOf(digits)
        if (position < 0 && local.length >= MinPhoneDigits) position = number.indexOf(local)
        position.takeIf { it >= 0 }
    }.minOrNull()
}
