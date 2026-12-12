package de.mm20.launcher2.ui.launcher.metro

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import de.mm20.launcher2.notifications.NotificationAction
import de.mm20.launcher2.ui.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun MetroInboxPanel(inbox: MetroDetails.Inbox?, ink: Color, background: Color, context: Context, onClose: () -> Unit) {
    var target by remember { mutableStateOf<Pair<MetroInboxRow, NotificationAction>?>(null) }
    var draft by remember { mutableStateOf(MetroReplyDraft()) }
    var issue by remember { mutableStateOf<Int?>(null) }
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val interactive = LocalMetroPanelInteractive.current
    val scope = rememberCoroutineScope()
    val scroll = rememberScrollState()
    val reply = target
    val newest = inbox?.rows?.firstOrNull()
    val action = newest?.takeUnless { it.preview.redacted }?.notification?.replyAction

    LaunchedEffect(interactive) {
        if (!interactive && reply != null) {
            focusManager.clearFocus()
            keyboard?.hide()
        }
    }
    Column(Modifier.fillMaxWidth().verticalScroll(scroll, enabled = interactive)) {
        if (reply == null || draft.status == MetroReplyDraft.Status.Sent) {
            val rows = inbox?.rows.orEmpty()
            val hidden = rows.count { it.preview.redacted }
            if (hidden > 0) {
                val count = if (hidden == rows.size) inbox?.count ?: hidden else hidden
                MetroActionRow(pluralStringResource(R.plurals.metro_notifications_count, count, count), null, ink)
            }
            rows.filterNot { it.preview.redacted }.forEach { row ->
                key(row.preview.key) {
                    val note = row.notification
                    val title = row.preview.title ?: stringResource(R.string.metro_running_notification)
                    val open = if (note.contentIntent == null) null else fun() {
                        if (inbox?.repository?.openNotification(context, note) == true) onClose()
                        else issue = R.string.metro_action_failed
                    }
                    if (!note.isClearable) MetroActionRow(title, row.preview.text, ink, onClick = open)
                    else MetroDismissibleRow(title, row.preview.text, ink, background, open) {
                        (inbox?.repository?.dismissNotification(note) == true).also { success ->
                            if (!success) issue = R.string.metro_dismiss_failed
                        }
                    }
                }
            }
            if (draft.status == MetroReplyDraft.Status.Sent) {
                MetroReplyStatus(stringResource(R.string.metro_sent), ink)
            } else if (action != null) {
                MetroActionButton(stringResource(R.string.metro_reply), ink, background, Modifier.fillMaxWidth()) {
                    issue = null
                    draft = MetroReplyDraft()
                    target = newest to action
                    scope.launch { scroll.scrollTo(0) }
                }
            } else if (rows.isEmpty()) MetroEmptyDetails(ink)
        } else {
            val (original, originalAction) = reply
            val current = inbox?.rows?.firstOrNull {
                !it.preview.redacted && it.preview.key == original.preview.key && it.notification.replyAction != null &&
                    continuesReply(it.notification.replyAction === originalAction,
                        original.notification.conversationKey, it.notification.conversationKey)
            }
            val stillAvailable = current != null
            val row = current ?: original
            val replyAction = current?.notification?.replyAction ?: originalAction
            val editing = draft.status != MetroReplyDraft.Status.Sending
            MetroActionRow(row.preview.title ?: stringResource(R.string.metro_running_notification), row.preview.text, ink)
            if (replyAction.allowsFreeForm) {
                val focus = remember { FocusRequester() }
                val label = stringResource(R.string.metro_reply_text)
                OutlinedTextField(draft.text, { draft = draft.change(it) },
                    modifier = Modifier.fillMaxWidth().focusRequester(focus),
                    enabled = editing && interactive, minLines = 1, maxLines = 3,
                    label = { MetroText(label, 15, ink) }, keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    colors = OutlinedTextFieldDefaults.colors(focusedTextColor = ink, unfocusedTextColor = ink,
                        disabledTextColor = ink, focusedBorderColor = ink, unfocusedBorderColor = ink.copy(alpha = 0.7f), cursorColor = ink))
                LaunchedEffect(interactive) { if (interactive) focus.requestFocus() }
            }
            replyAction.choices.forEach { choice ->
                val chosen = draft.fromChoice && draft.text == choice
                MetroActionButton(choice, if (chosen) ink else background, if (chosen) background else ink,
                    Modifier.fillMaxWidth().semantics { selected = chosen }, enabled = editing) {
                    draft = draft.change(choice, fromChoice = true)
                    keyboard?.hide()
                }
            }
            when {
                !editing -> MetroReplyStatus(stringResource(R.string.metro_sending), ink)
                draft.status == MetroReplyDraft.Status.Failed -> MetroReplyStatus(stringResource(R.string.metro_send_failed), ink)
                !stillAvailable -> MetroReplyStatus(stringResource(R.string.metro_reply_unavailable), ink)
            }
            Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(MetroGap)) {
                MetroActionButton(stringResource(R.string.metro_send), ink, background, Modifier.weight(1f),
                    enabled = stillAvailable && draft.canSend(replyAction.allowsFreeForm, replyAction.choices)) {
                    // The draft stays bound to its conversation, even if a newer notification arrives.
                    val sending = draft.start(replyAction.allowsFreeForm, replyAction.choices) ?: return@MetroActionButton
                    draft = sending
                    keyboard?.hide()
                    scope.launch {
                        val ok = withContext(Dispatchers.IO) {
                            inbox?.repository?.replyToNotification(context, row.notification, replyAction, sending.text,
                                fromChoice = sending.fromChoice) == true
                        }
                        draft = sending.finish(ok)
                    }
                }
                MetroActionButton(stringResource(R.string.metro_cancel), ink, background, Modifier.weight(1f), enabled = editing) {
                    keyboard?.hide()
                    target = null
                    draft = MetroReplyDraft()
                }
            }
        }
        issue?.let { MetroReplyStatus(stringResource(it), ink) }
    }
}

@Composable
private fun MetroReplyStatus(text: String, ink: Color) {
    MetroText(text, 15, ink, Modifier.padding(vertical = 6.dp).semantics { liveRegion = LiveRegionMode.Polite }, lines = 2)
}

@Composable
private fun MetroDismissibleRow(title: String, text: String?, ink: Color, background: Color, open: (() -> Unit)?, dismiss: () -> Boolean) {
    val state = rememberSwipeToDismissBoxState()
    val label = stringResource(R.string.metro_dismiss_notification)
    val scope = rememberCoroutineScope()
    SwipeToDismissBox(state, gesturesEnabled = LocalMetroPanelInteractive.current,
        modifier = Modifier.clip(RoundedCornerShape(6.dp)), backgroundContent = {
        Box(Modifier.fillMaxSize().background(ink.copy(alpha = 0.14f)).padding(horizontal = 12.dp)) {
            Icon(painterResource(R.drawable.close_24px), null, Modifier.align(Alignment.CenterStart), tint = ink)
            Icon(painterResource(R.drawable.close_24px), null, Modifier.align(Alignment.CenterEnd), tint = ink)
        }
    }, onDismiss = {
        if (!dismiss()) scope.launch { state.reset() }
    }) {
        MetroActionRow(title, text, ink, Modifier.background(background).semantics(mergeDescendants = true) {
            customActions = listOf(CustomAccessibilityAction(label, dismiss))
        }, onClick = open)
    }
}
