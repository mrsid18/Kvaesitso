package de.mm20.launcher2.ui.launcher.minimal

import de.mm20.launcher2.ui.launcher.today.BriefArg
import de.mm20.launcher2.ui.launcher.today.fill
import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.font.FontWeight
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit

/** The small icon next to a person's note. */
enum class PersonIcon { Message, Missed, Incoming, Outgoing }

/**
 * A row on the People page. [first] is drawn large and [rest] small after it. [number] is null when only a
 * notification knows the person. [due] means they wait for the user: unread messages or a call not returned.
 */
@Immutable
data class MinimalPerson(
    val key: String,
    val name: String,
    val first: String,
    val rest: String,
    val number: String?,
    val note: String,
    val icon: PersonIcon?,
    val due: Boolean,
    val weight: FontWeight = FontWeight.W300,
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
    fun minutesAgo(minutes: Int): String
    val justNow: String
    val yesterday: String

    /** The same within a sentence: "at 10:02", "yesterday", "Thursday". */
    fun calledAt(time: LocalTime): String
    fun calledOn(date: LocalDate): String
    val calledYesterday: String

    fun unread(count: Int): String
    fun missed(label: String): String
    fun calls(count: Int): String
    fun number(number: String): String
    val notSaved: String
    val waiting: String
    val calledOne: String
    val calledTwo: String
    val quietPeople: String
    val quietCalls: String
}

internal const val PEOPLE_ROWS = 6

/** For how long a missed call asks to be returned. Shorter than a week, so that a weekday says which day it was. */
private const val MISSED_DAYS = 7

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

/** Who a call was with: the contact, whichever of their numbers it was, else the number. Empty for hidden ones. */
internal fun callerKey(call: CallEntry): String {
    val number = numberKey(call.number)
    return when {
        number.isEmpty() -> ""
        isPersonName(call.name) -> nameKey(call.name!!)
        else -> "number:$number"
    }
}

internal fun nameKey(name: String) = "name:" + normalizeName(name)

/** The latest call of each caller, newest first. Calls from hidden numbers can't be returned and are left out. */
internal fun recentCallers(calls: List<CallEntry>, limit: Int = PEOPLE_ROWS): List<CallEntry> =
    calls.sortedByDescending { it.at }
        .filter { callerKey(it).isNotEmpty() }
        .distinctBy { callerKey(it) }
        .take(limit)

/** Missed calls of the last week that nobody followed up on: a later call, in either direction, settles one. */
internal fun missedCalls(calls: List<CallEntry>, now: ZonedDateTime): List<CallEntry> =
    recentCallers(calls, Int.MAX_VALUE).filter { isWaiting(it, now) }

private fun isWaiting(latest: CallEntry, now: ZonedDateTime) =
    latest.kind == CallKind.Missed && daysAgo(latest.at, now) < MISSED_DAYS

private fun dateOf(at: Long, now: ZonedDateTime) = Instant.ofEpochMilli(at).atZone(now.zone)

private fun daysAgo(at: Long, now: ZonedDateTime): Long =
    ChronoUnit.DAYS.between(dateOf(at, now).toLocalDate(), now.toLocalDate())

/** "6 min ago", then the time today, yesterday, the weekday within the last week, else the date. */
internal fun whenLabel(at: Long, now: ZonedDateTime, strings: PeopleStrings): String {
    val local = dateOf(at, now)
    val days = daysAgo(at, now)
    val minutes = ChronoUnit.MINUTES.between(local, now)
    return when {
        minutes < 1 -> strings.justNow
        minutes < 60 -> strings.minutesAgo(minutes.toInt())
        days <= 0 -> strings.time(local.toLocalTime())
        days == 1L -> strings.yesterday
        days < 7 -> strings.weekday(local.toLocalDate())
        else -> strings.date(local.toLocalDate())
    }
}

/** When a missed call was, for a sentence. Never relative to the minute, so that the sentence keeps still. */
private fun calledLabel(at: Long, now: ZonedDateTime, strings: PeopleStrings): String {
    val local = dateOf(at, now)
    return when (daysAgo(at, now)) {
        0L -> strings.calledAt(local.toLocalTime())
        1L -> strings.calledYesterday
        else -> strings.calledOn(local.toLocalDate())
    }
}

private fun iconOf(kind: CallKind) = when (kind) {
    CallKind.Missed -> PersonIcon.Missed
    CallKind.Incoming -> PersonIcon.Incoming
    CallKind.Outgoing -> PersonIcon.Outgoing
}

/** The first word of a name, and what follows it. */
internal fun splitName(name: String): Pair<String, String> {
    val words = name.trim().split(Regex("\\s+"), limit = 2)
    return words[0] to words.getOrElse(1) { "" }
}

/** A caller as a row: a contact's name, else the formatted number. [times] is how often they called that day. */
internal fun callPerson(call: CallEntry, times: Int, now: ZonedDateTime, strings: PeopleStrings): MinimalPerson {
    val saved = call.name?.takeIf { isPersonName(it) }?.trim()
    val (first, rest) = saved?.let { splitName(it) } ?: (strings.number(call.number) to strings.notSaved)
    return MinimalPerson(
        key = callerKey(call),
        name = saved ?: first,
        first = first,
        rest = listOfNotNull(rest.ifEmpty { null }, if (times > 1) strings.calls(times) else null).joinToString(", "),
        number = call.number,
        note = whenLabel(call.at, now, strings),
        icon = iconOf(call.kind),
        due = call.kind == CallKind.Missed,
        weight = if (call.kind == CallKind.Missed) FontWeight.W700 else FontWeight.W300,
    )
}

/** The last callers. Missed ones are due until there is a later call, however old they are. */
internal fun callsList(calls: List<CallEntry>, now: ZonedDateTime, strings: PeopleStrings): List<MinimalPerson> =
    recentCallers(calls).map { latest ->
        val key = callerKey(latest)
        val day = dateOf(latest.at, now).toLocalDate()
        val times = calls.count { callerKey(it) == key && dateOf(it.at, now).toLocalDate() == day }
        callPerson(latest, times, now, strings)
    }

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
            val (first, rest) = splitName(p.name)
            val missed = p.lastCall?.takeIf { isWaiting(it, now) }
            MinimalPerson(
                key = "name:$key",
                name = p.name,
                first = first,
                rest = rest,
                number = p.number,
                note = when {
                    p.unread > 0 -> strings.unread(p.unread)
                    missed == null -> whenLabel(p.at, now, strings)
                    daysAgo(missed.at, now) == 1L -> strings.missed(strings.calledYesterday)
                    else -> strings.missed(whenLabel(missed.at, now, strings))
                },
                icon = if (p.unread > 0) PersonIcon.Message else p.lastCall?.let { iconOf(it.kind) },
                due = p.unread > 0 || missed != null,
                weight = PEOPLE_WEIGHTS[rank],
            )
        }
}

/** A piece of a sentence. [tap] says which of the brief's people a name opens. */
internal data class SentencePart(val text: String, val tap: Int? = null)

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

/** A sentence and the people its names stand for. */
internal class PeopleBrief(val parts: List<SentencePart>, val people: List<MinimalPerson>) {
    /** Whether it reads the same and is about the same people. Notes of people change every minute. */
    fun sameAs(other: PeopleBrief) = parts == other.parts && people.map { it.key } == other.people.map { it.key }
}

private fun MutableList<MinimalPerson>.name(person: MinimalPerson): SentenceArg {
    add(person)
    return SentenceArg(person.name, lastIndex)
}

private fun MutableList<MinimalPerson>.caller(call: CallEntry, now: ZonedDateTime, strings: PeopleStrings) =
    listOf(name(callPerson(call, 1, now, strings)), SentenceArg(calledLabel(call.at, now, strings)))

/** Who is waiting for a reply, and whose call was missed and not returned. Also names those without a place. */
internal fun peopleBrief(
    chats: List<Conversation>,
    missed: List<CallEntry>,
    now: ZonedDateTime,
    strings: PeopleStrings,
): PeopleBrief {
    val chat = chats.maxByOrNull { it.at }
    val call = missed.firstOrNull()
    if (chat == null && call == null) return PeopleBrief(listOf(SentencePart(strings.quietPeople)), emptyList())
    val taps = mutableListOf<MinimalPerson>()
    val parts = mutableListOf<SentencePart>()
    if (chat != null) {
        val (first, rest) = splitName(chat.sender)
        val sender = MinimalPerson(
            nameKey(chat.sender), chat.sender, first, rest, chat.number, strings.unread(chat.unread), PersonIcon.Message, due = true,
        )
        parts += sentence(strings.waiting, listOf(taps.name(sender)))
    }
    if (call != null) {
        if (parts.isNotEmpty()) parts += SentencePart(" ")
        parts += sentence(strings.calledOne, taps.caller(call, now, strings))
    }
    return PeopleBrief(parts, taps)
}

/** The newest two of the calls that were missed and not returned. */
internal fun callsBrief(missed: List<CallEntry>, now: ZonedDateTime, strings: PeopleStrings): PeopleBrief {
    if (missed.isEmpty()) return PeopleBrief(listOf(SentencePart(strings.quietCalls)), emptyList())
    val taps = mutableListOf<MinimalPerson>()
    val args = missed.take(2).flatMap { taps.caller(it, now, strings) }
    return PeopleBrief(sentence(if (missed.size > 1) strings.calledTwo else strings.calledOne, args), taps)
}
