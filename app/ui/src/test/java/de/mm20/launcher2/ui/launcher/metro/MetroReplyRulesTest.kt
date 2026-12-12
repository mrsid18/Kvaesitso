package de.mm20.launcher2.ui.launcher.metro

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MetroReplyRulesTest {
    @Test fun blankOrUnselectedChoiceCannotBeSent() {
        val choices = listOf("Accept", "Decline")
        assertNull(MetroReplyDraft().start(true, choices))
        assertNull(MetroReplyDraft().change("   ").start(true, choices))
        assertNull(MetroReplyDraft().change("Accept").start(false, choices))
        assertNull(MetroReplyDraft().change("Not offered", fromChoice = true).start(true, choices))
        assertTrue(MetroReplyDraft().change("Accept", fromChoice = true).canSend(false, choices))
    }

    @Test fun confirmationIsExplicitAndFailureKeepsTheText() {
        val draft = MetroReplyDraft().change("My response")
        assertEquals(MetroReplyDraft.Status.Editing, draft.finish(true).status)
        val sending = draft.start(true, emptyList())!!
        assertFalse(sending.canSend(true, emptyList()))
        assertEquals(sending, sending.change("New text"))
        val failed = sending.finish(false)
        assertEquals(MetroReplyDraft.Status.Failed, failed.status)
        assertEquals("My response", failed.text)
        val sent = failed.start(true, emptyList())!!.finish(true)
        assertEquals(MetroReplyDraft.Status.Sent, sent.status)
        assertEquals("", sent.text)
        assertNull(sent.start(true, emptyList()))
    }

    @Test fun aDraftFollowsARepostedChatButNeverAnotherConversation() {
        assertTrue(continuesReply(sameAction = true, originalConversation = null, currentConversation = null))
        assertTrue(continuesReply(sameAction = false, originalConversation = "sam", currentConversation = "sam"))
        assertFalse(continuesReply(sameAction = false, originalConversation = "sam", currentConversation = "alex"))
        assertFalse(continuesReply(sameAction = false, originalConversation = null, currentConversation = null))
        assertFalse(continuesReply(sameAction = false, originalConversation = "", currentConversation = ""))
    }
}
