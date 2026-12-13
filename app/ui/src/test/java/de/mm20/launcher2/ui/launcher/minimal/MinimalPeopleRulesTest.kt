package de.mm20.launcher2.ui.launcher.minimal

import androidx.compose.ui.text.font.FontWeight
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MinimalPeopleRulesTest {
    private val zone = ZoneId.of("UTC")
    private val now = ZonedDateTime.of(2026, 12, 13, 15, 0, 0, 0, zone)

    private object Strings : PeopleStrings {
        override fun time(time: LocalTime) = "t" + time.hour + ":" + time.minute
        override fun weekday(date: LocalDate) = "d" + date.dayOfWeek.value
        override fun date(date: LocalDate) = "$" + date
        override fun unread(count: Int) = "$count new"
        override fun number(number: String) = "#$number"
        override val waiting = "%1\$s waits."
        override val missed = "Missed %1\$s at %2\$s."
        override val missedOne = "You missed %1\$s at %2\$s."
        override val missedTwo = "You missed %1\$s at %2\$s and %3\$s at %4\$s."
        override val quietPeople = "quiet people"
        override val quietCalls = "quiet calls"
    }

    private fun at(days: Int, hour: Int, minute: Int = 0) =
        now.minusDays(days.toLong()).withHour(hour).withMinute(minute).toInstant().toEpochMilli()

    private fun call(number: String, name: String?, at: Long, kind: CallKind = CallKind.Incoming) =
        CallEntry(number, name, at, kind)

    @Test
    fun callTypesMapToKinds() {
        assertEquals(CallKind.Incoming, callKindOf(1))
        assertEquals(CallKind.Outgoing, callKindOf(2))
        assertEquals(CallKind.Missed, callKindOf(3))
        assertEquals(CallKind.Incoming, callKindOf(5))
        assertNull(callKindOf(4))
        assertNull(callKindOf(6))
    }

    @Test
    fun numbersMatchAcrossFormats() {
        assertEquals(numberKey("+49 170 1234567"), numberKey("0170 1234567"))
        assertEquals("", numberKey("-1"))
    }

    @Test
    fun callersAreDistinctNewestFirstAndLimited() {
        val calls = (1..8).map { call("0170 00000$it", null, at(0, it)) } +
                call("+49 170 000001", null, at(0, 12)) // same number as the first one, newest
        val callers = recentCallers(calls)
        assertEquals(6, callers.size)
        assertEquals("+49 170 000001", callers[0].number)
        assertEquals(6, callers.map { numberKey(it.number) }.distinct().size)
    }

    @Test
    fun hiddenNumbersAreNotListed() {
        assertEquals(emptyList<CallEntry>(), recentCallers(listOf(call("-2", null, at(0, 9)), call("", null, at(0, 8)))))
    }

    @Test
    fun missedCallsAreBoldOthersLight() {
        val list = callsList(
            listOf(call("1111111", "Priya", at(0, 14, 10), CallKind.Missed), call("2222222", null, at(1, 9))),
            now, Strings,
        )
        assertEquals(listOf("Priya", "#2222222"), list.map { it.name })
        assertEquals(listOf(FontWeight.W700, FontWeight.W300), list.map { it.weight })
        assertEquals(listOf(PersonIcon.Missed, PersonIcon.Incoming), list.map { it.icon })
        assertEquals(listOf("t14:10", "d6"), list.map { it.note })
    }

    @Test
    fun missedCountsOnlyTodayAndWithoutALaterCall() {
        val calls = listOf(
            call("1111111", "A", at(0, 9), CallKind.Missed),
            call("2222222", "B", at(0, 10), CallKind.Missed),
            call("2222222", "B", at(0, 11), CallKind.Outgoing), // called back
            call("3333333", "C", at(1, 22), CallKind.Missed), // yesterday
            call("4444444", "D", at(0, 13), CallKind.Missed),
            call("4444444", "D", at(0, 12), CallKind.Incoming), // earlier
        )
        assertEquals(listOf("D", "A"), missedToday(calls, now).map { it.name })
    }

    @Test
    fun dateLabelsFollowAge() {
        assertEquals("t8:5", whenLabel(at(0, 8, 5), now, Strings))
        assertEquals("d" + now.minusDays(6).dayOfWeek.value, whenLabel(at(6, 8), now, Strings))
        assertEquals("$" + now.minusDays(7).toLocalDate(), whenLabel(at(7, 8), now, Strings))
    }

    @Test
    fun peopleMergeCallsAndMessagesByName() {
        val people = peopleList(
            calls = listOf(call("1111111", "Sam Lee", at(2, 9), CallKind.Outgoing), call("2222222", "Priya", at(0, 8))),
            chats = listOf(Conversation("k", " sam  LEE", 3, at(0, 7), null)),
            now = now, strings = Strings,
        )
        assertEquals(listOf("Sam Lee", "Priya"), people.map { it.name })
        assertEquals("3 new", people[0].note)
        assertEquals(PersonIcon.Message, people[0].icon)
        assertEquals("1111111", people[0].number)
        assertEquals(PersonIcon.Incoming, people[1].icon)
    }

    @Test
    fun peopleNeedANameAndAreRankedByRecency() {
        val calls = listOf(
            call("1111111", null, at(0, 14)),
            call("2222222", "Old", at(3, 9)),
            call("3333333", "New", at(0, 9)),
            call("4444444", "+49 170 1", at(0, 10)), // a number is no name
        ) + (1..6).map { call("55555$it", "Person $it", at(1, it)) }
        val people = peopleList(calls, emptyList(), now, Strings)
        assertEquals(6, people.size)
        assertEquals("New", people[0].name)
        assertEquals(listOf(800, 600, 400, 300, 200, 200), people.map { it.weight.weight })
    }

    @Test
    fun unreadComesBeforeRecent() {
        val people = peopleList(
            calls = listOf(call("1111111", "Recent", at(0, 14))),
            chats = listOf(Conversation("k", "Waiting", 1, at(5, 9), "999")),
            now = now, strings = Strings,
        )
        assertEquals(listOf("Waiting", "Recent"), people.map { it.name })
        assertEquals("999", people[0].number)
        assertEquals("1 new", people[0].note)
    }

    @Test
    fun onlyWhatCameAfterTheLastReplyIsWaiting() {
        val messages = listOf(
            ChatMessage("Sam", false, 1), ChatMessage(null, true, 2), ChatMessage("Sam", false, 3), ChatMessage("Sam", false, 4),
        )
        val chat = conversationOf("k", messages, isGroup = false)!!
        assertEquals(2, chat.unread)
        assertEquals("Sam", chat.sender)
        assertEquals(4L, chat.at)
        assertNull(conversationOf("k", messages + ChatMessage(null, true, 5), isGroup = false))
    }

    @Test
    fun groupsAndOddSendersAreSkipped() {
        val one = listOf(ChatMessage("Sam", false, 1))
        assertNull(conversationOf("k", one, isGroup = true))
        assertNull(conversationOf("k", one + ChatMessage("Kim", false, 2), isGroup = false))
        assertNull(conversationOf("k", listOf(ChatMessage("12345", false, 1)), isGroup = false))
    }

    @Test
    fun peopleSentenceNamesWhoWaitsAndWhoCalled() {
        val people = peopleList(
            listOf(call("2222222", "Priya", at(0, 14, 10), CallKind.Missed)),
            listOf(Conversation("k", "Sam", 1, at(0, 14), null)), now, Strings,
        )
        val brief = peopleBrief(people, missedToday(listOf(call("2222222", "Priya", at(0, 14, 10), CallKind.Missed)), now), now, Strings)
        assertEquals("Sam waits. Missed Priya at t14:10.", brief.parts.joinToString("") { it.text })
        assertEquals(listOf("Sam", "Priya"), brief.parts.mapNotNull { it.tap }.map { brief.people[it].name })
    }

    @Test
    fun quietSentencesHaveNoNames() {
        assertEquals("quiet people", peopleBrief(emptyList(), emptyList(), now, Strings).parts.single().text)
        val calls = callsBrief(emptyList(), now, Strings)
        assertEquals("quiet calls", calls.parts.single().text)
        assertEquals(emptyList<MinimalPerson>(), calls.people)
    }

    @Test
    fun callsSentenceNamesTwoAndKeepsTranslatedOrder() {
        val missed = listOf(
            call("1111111", "Priya", at(0, 14, 10), CallKind.Missed),
            call("2222222", "Dentist", at(0, 10, 2), CallKind.Missed),
            call("3333333", "Third", at(0, 9), CallKind.Missed),
        )
        val brief = callsBrief(missed, now, Strings)
        assertEquals("You missed Priya at t14:10 and Dentist at t10:2.", brief.parts.joinToString("") { it.text })
        assertEquals(2, brief.people.size)
        val one = callsBrief(missed.take(1), now, Strings)
        assertEquals("You missed Priya at t14:10.", one.parts.joinToString("") { it.text })
        // A translation may put the time first
        val swapped = sentence("At %2\$s you missed %1\$s.", listOf(SentenceArg("Priya", 0), SentenceArg("2:10")))
        assertEquals(listOf("At ", "2:10", " you missed ", "Priya", "."), swapped.map { it.text })
        assertEquals(listOf(null, null, null, 0, null), swapped.map { it.tap })
    }
}
