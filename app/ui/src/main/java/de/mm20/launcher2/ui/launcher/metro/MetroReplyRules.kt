package de.mm20.launcher2.ui.launcher.metro

internal data class MetroReplyDraft(
    val text: String = "",
    val fromChoice: Boolean = false,
    val status: Status = Status.Editing,
) {
    enum class Status { Editing, Sending, Sent, Failed }

    fun change(text: String, fromChoice: Boolean = false) = when (status) {
        Status.Editing, Status.Failed -> MetroReplyDraft(text, fromChoice)
        Status.Sending, Status.Sent -> this
    }

    fun canSend(freeForm: Boolean, choices: List<String>) =
        (status == Status.Editing || status == Status.Failed) && text.isNotBlank() &&
            (if (fromChoice) text in choices else freeForm)

    fun start(freeForm: Boolean, choices: List<String>): MetroReplyDraft? =
        if (canSend(freeForm, choices)) copy(status = Status.Sending) else null

    fun finish(success: Boolean) = if (status != Status.Sending) this else if (success) {
        MetroReplyDraft(status = Status.Sent)
    } else copy(status = Status.Failed)
}

/** A reposted notification may take over a draft only if its app names the same conversation; a key alone can be reused for another chat. */
internal fun continuesReply(sameAction: Boolean, originalConversation: String?, currentConversation: String?) =
    sameAction || !originalConversation.isNullOrBlank() && originalConversation == currentConversation
