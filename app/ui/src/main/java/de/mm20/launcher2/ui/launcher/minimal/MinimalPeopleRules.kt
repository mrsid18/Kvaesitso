package de.mm20.launcher2.ui.launcher.minimal

import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.font.FontWeight
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit

/** The small icon next to a person's note. */
enum class PersonIcon { Message, Missed, Incoming, Outgoing }

/** A row on the People page. [number] is null when only a notification knows the person. */
@Immutable
data class MinimalPerson(
    val key: String,
    val name: String,
    val number: String?,
    val note: String,
    val icon: PersonIcon?,
    val weight: FontWeight,
)

internal enum class CallKind { Incoming, Outgoing, Missed }

/** One row of the call log. [name] is null for numbers that aren't in the contacts. */
internal class CallEntry(val number: String, val name: String?, val at: Long, val kind: CallKind)

/** Someone with unread messages in a notification. [key] is the notification's, to open it later. */
internal class Conversation(val key: String, val sender: String, val unread: Int, val at: Long, val number: String? = null)

/** A message of a notification. Those the user sent are [fromMe]. */
internal class ChatMessage(val sender: String?, val fromMe: Boolean, val at: Long)

/** Words and formats, so that the rules need no resources. */
internal interface PeopleStrings {
    fun time(time: LocalTime): String
    fun weekday(date: LocalDate): String
    fun date(date: LocalDate): String
    fun unread(count: Int): String
    fun number(number: String): String
    val waiting: String
    val missed: String
    val missedOne: String
    val missedTwo: String
    val quietPeople: String
    val quietCalls: String
}

internal const val PEOPLE_ROWS = 6
private val PEOPLE_WEIGHTS = listOf(
    FontWeight.W800, FontWeight.W600, FontWeight.W400, FontWeight.W300, FontWeight.W200, FontWeight.W200,
)

/**
 * The call log's type column as a kind. Rejected calls were seen and chosen by the user, so they read as
 * incoming. Blocked ones never reached the user and voicemails are a second entry for a call that is already
 * listed as missed, so both are left out.
 */
internal fun callKindOf(type: Int): CallKind? = when (type) {
    1, 5, 7 -> CallKind.Incoming // incoming, rejected, answered on another device
    2 -> CallKind.Outgoing
    3 -> CallKind.Missed
    else -> null // 4 voicemail, 6 blocked
}

internal fun normalizeName(name: String): String =
    name.trim().lowercase().split(Regex("\\s+")).joinToString(" ")

/**
 * Numbers match by their last nine digits, so that "+49 170 1234567" and "0170 1234567" are one caller.
 * Empty for hidden callers, which the call log stores as "-1", "-2" or "-3".
 */
internal fun numberKey(number: String): String =
    if (number.startsWith("-")) "" else number.filter { it.isDigit() }.takeLast(9)

/** A name that reads as a person: has a letter, so not a phone number, and isn't a paragraph. */
internal fun isPersonName(name: String?): Boolean =
    name != null && name.isNotBlank() && name.length <= 60 && name.any { it.isLetter() }

/**
 * The conversation behind a messaging notification, or null if it isn't one to show. Only what came in after
 * the user's last reply is waiting. Groups and anything with several senders are left out.
 */
internal fun conversationOf(
    key: String,
    messages: List<ChatMessage>,
    isGroup: Boolean,
    number: (String) -> String? = { null },
): Conversation? {
    if (isGroup) return null
    val incoming = messages.filter { !it.fromMe }
    if (incoming.any { !isPersonName(it.sender) }) return null
    if (incoming.map { normalizeName(it.sender!!) }.distinct().size > 1) return null
    val waiting = messages.drop(messages.indexOfLast { it.fromMe } + 1)
    if (waiting.isEmpty()) return null
    val sender = waiting.last().sender!!.trim()
    return Conversation(key, sender, waiting.size, waiting.maxOf { it.at }, number(sender))
}

/** The latest call of each number, newest first. Calls from hidden numbers can't be called back and are left out. */
internal fun recentCallers(calls: List<CallEntry>, limit: Int = PEOPLE_ROWS): List<CallEntry> =
    calls.sortedByDescending { it.at }
        .filter { numberKey(it.number).isNotEmpty() }
        .distinctBy { numberKey(it.number) }
        .take(limit)

/**
 * Callers whose latest call is a missed one from today: a later call with that number, in either direction,
 * means it was dealt with.
 */
internal fun missedToday(calls: List<CallEntry>, now: ZonedDateTime): List<CallEntry> =
    recentCallers(calls, Int.MAX_VALUE).filter { it.kind == CallKind.Missed && daysAgo(it.at, now) == 0L }

private fun daysAgo(at: Long, now: ZonedDateTime): Long =
    ChronoUnit.DAYS.between(Instant.ofEpochMilli(at).atZone(now.zone).toLocalDate(), now.toLocalDate())

/** The time today, the weekday within the last week, else the date. */
internal fun whenLabel(at: Long, now: ZonedDateTime, strings: PeopleStrings): String {
    val local = Instant.ofEpochMilli(at).atZone(now.zone)
    val days = daysAgo(at, now)
    return when {
        days <= 0 -> strings.time(local.toLocalTime())
        days < 7 -> strings.weekday(local.toLocalDate())
        else -> strings.date(local.toLocalDate())
    }
}

private fun iconOf(kind: CallKind) = when (kind) {
    CallKind.Missed -> PersonIcon.Missed
    CallKind.Incoming -> PersonIcon.Incoming
    CallKind.Outgoing -> PersonIcon.Outgoing
}

/** A call as a row: a contact's name, else the formatted number. */
internal fun callPerson(call: CallEntry, now: ZonedDateTime, strings: PeopleStrings) = MinimalPerson(
    key = "call:" + numberKey(call.number),
    name = call.name?.takeIf { isPersonName(it) } ?: strings.number(call.number),
    number = call.number,
    note = whenLabel(call.at, now, strings),
    icon = iconOf(call.kind),
    weight = if (call.kind == CallKind.Missed) FontWeight.W700 else FontWeight.W300,
)

/** The last callers, missed ones bold. */
internal fun callsList(calls: List<CallEntry>, now: ZonedDateTime, strings: PeopleStrings): List<MinimalPerson> =
    recentCallers(calls).map { callPerson(it, now, strings) }

private class Merged(var name: String, var number: String?, var unread: Int, var at: Long, var lastCall: CallEntry?)

/**
 * Named people from the call log and from messaging notifications, one row each (names match ignoring case
 * and spacing). Those with unread messages come first, then the most recent contact. Weight falls with rank.
 */
internal fun peopleList(
    calls: List<CallEntry>,
    chats: List<Conversation>,
    now: ZonedDateTime,
    strings: PeopleStrings,
): List<MinimalPerson> {
    val merged = LinkedHashMap<String, Merged>()
    for (call in calls.sortedByDescending { it.at }) {
        val name = call.name?.takeIf { isPersonName(it) } ?: continue
        val person = merged.getOrPut(normalizeName(name)) { Merged(name.trim(), call.number, 0, call.at, call) }
        if (person.number == null) person.number = call.number
    }
    for (chat in chats) {
        val person = merged.getOrPut(normalizeName(chat.sender)) { Merged(chat.sender, chat.number, 0, chat.at, null) }
        person.unread += chat.unread
        person.at = maxOf(person.at, chat.at)
        if (person.number == null) person.number = chat.number
    }
    return merged.entries
        .sortedWith(
            compareByDescending<Map.Entry<String, Merged>> { it.value.unread > 0 }.thenByDescending { it.value.at }
        )
        .take(PEOPLE_ROWS)
        .mapIndexed { rank, (key, p) ->
            MinimalPerson(
                key = "name:$key",
                name = p.name,
                number = p.number,
                note = if (p.unread > 0) strings.unread(p.unread) else whenLabel(p.at, now, strings),
                icon = if (p.unread > 0) PersonIcon.Message else p.lastCall?.let { iconOf(it.kind) },
                weight = PEOPLE_WEIGHTS[rank],
            )
        }
}

/** A piece of a sentence. [tap] says which of the brief's people a name opens. */
internal class SentencePart(val text: String, val tap: Int? = null)

internal class SentenceArg(val text: String, val tap: Int? = null)

// Control characters can't be part of a translation or a name
private fun marker(i: Int) = "${1.toChar()}$i${2.toChar()}"

/** Fills [template] with [args], keeping the translation's word order. Args with a [SentenceArg.tap] come out as parts of their own. */
internal fun sentence(template: String, args: List<SentenceArg>): List<SentencePart> {
    val marked = args.mapIndexed { i, a -> BriefArg(if (a.tap != null) marker(i) else a.text, a.tap != null) }
    return fill(template, marked).map { segment ->
        val arg = args.indices.firstOrNull { segment.text == marker(it) }?.let { args[it] }
        if (arg != null) SentencePart(arg.text, arg.tap) else SentencePart(segment.text)
    }
}

/** A sentence and the people its names open. */
internal class PeopleBrief(val parts: List<SentencePart>, val people: List<MinimalPerson>)

private fun MutableList<MinimalPerson>.name(person: MinimalPerson): SentenceArg {
    add(person)
    return SentenceArg(person.name, lastIndex)
}

/** Who is waiting for a reply, and who called today without an answer. */
internal fun peopleBrief(
    people: List<MinimalPerson>,
    missed: List<CallEntry>,
    now: ZonedDateTime,
    strings: PeopleStrings,
): PeopleBrief {
    val waiting = people.firstOrNull { it.icon == PersonIcon.Message }
    val call = missed.firstOrNull()
    if (waiting == null && call == null) return PeopleBrief(listOf(SentencePart(strings.quietPeople)), emptyList())
    val taps = mutableListOf<MinimalPerson>()
    val parts = mutableListOf<SentencePart>()
    if (waiting != null) parts += sentence(strings.waiting, listOf(taps.name(waiting)))
    if (call != null) {
        if (parts.isNotEmpty()) parts += SentencePart(" ")
        val caller = taps.name(callPerson(call, now, strings))
        parts += sentence(strings.missed, listOf(caller, SentenceArg(whenLabel(call.at, now, strings))))
    }
    return PeopleBrief(parts, taps)
}

/** The missed calls of today, newest two. */
internal fun callsBrief(missed: List<CallEntry>, now: ZonedDateTime, strings: PeopleStrings): PeopleBrief {
    if (missed.isEmpty()) return PeopleBrief(listOf(SentencePart(strings.quietCalls)), emptyList())
    val taps = mutableListOf<MinimalPerson>()
    val args = missed.take(2).flatMap {
        listOf(taps.name(callPerson(it, now, strings)), SentenceArg(whenLabel(it.at, now, strings)))
    }
    return PeopleBrief(sentence(if (args.size > 2) strings.missedTwo else strings.missedOne, args), taps)
}
