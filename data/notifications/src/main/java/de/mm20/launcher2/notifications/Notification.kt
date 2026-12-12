package de.mm20.launcher2.notifications

import android.app.Notification as PlatformNotification
import android.app.PendingIntent
import android.app.RemoteInput
import android.content.Context
import android.content.res.Resources
import android.graphics.drawable.Icon
import android.media.session.MediaSession
import android.os.Build
import android.os.Bundle
import android.os.Process
import android.os.UserHandle
import android.service.notification.NotificationListenerService.Ranking
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat

data class Notification(
    val id: Int,
    val key: String,
    val packageName: String,
    val postTime: Long,
    val isClearable: Boolean,
    val canShowBadge: Boolean,
    val number: Int,
    val color: Int,
    val smallIcon: Icon?,
    val extras: Bundle,
    val flags: Int = 0,
    val contentIntent: PendingIntent?,
    val user: UserHandle? = null,
    val conversationKey: String? = null,
    val whenMillis: Long = 0L,
    private val visibility: Int = PlatformNotification.VISIBILITY_PRIVATE,
    private val lockscreenVisibility: Int = Ranking.VISIBILITY_NO_OVERRIDE,
    private val systemRedacted: Boolean = false,
    private val publishedActions: List<NotificationAction> = emptyList(),
    private val styleProgress: NotificationProgress? = null,
) {
    internal constructor(
        sbn: StatusBarNotification,
        ranking: Ranking?,
        context: Context,
    ) : this(
        id = sbn.id,
        key = sbn.key,
        packageName = sbn.packageName,
        postTime = sbn.postTime,
        isClearable = sbn.isClearable,
        canShowBadge = ranking?.canShowBadge() == true,
        number = sbn.notification.number,
        color = sbn.notification.color,
        smallIcon = sbn.notification.smallIcon,
        extras = sbn.notification.extras ?: Bundle.EMPTY,
        flags = sbn.notification.flags,
        contentIntent = sbn.notification.contentIntent,
        user = sbn.user,
        conversationKey = sbn.notification.shortcutId,
        whenMillis = sbn.notification.`when`,
        visibility = sbn.notification.visibility,
        lockscreenVisibility = ranking?.lockscreenVisibilityOverride ?: Ranking.VISIBILITY_NO_OVERRIDE,
        systemRedacted = sbn.notification.isPlatformRedacted(context),
        publishedActions = sbn.notification.actions.orEmpty().mapNotNull { NotificationAction.from(it) },
        styleProgress = sbn.notification.progressStyle(context),
    )

    internal fun withRanking(ranking: Ranking) = copy(
        canShowBadge = ranking.canShowBadge(),
        lockscreenVisibility = ranking.lockscreenVisibilityOverride,
    )

    @Suppress("DEPRECATION")
    val mediaSessionToken: MediaSession.Token?
        get() = extras.getParcelable(NotificationCompat.EXTRA_MEDIA_SESSION) as? MediaSession.Token

    val progress: Int?
        get() = styleProgress?.value ?: extras.getInt(NotificationCompat.EXTRA_PROGRESS)
            .takeIf { extras.containsKey(NotificationCompat.EXTRA_PROGRESS) }

    val progressMax: Int?
        get() = (styleProgress?.maximum ?: extras.getInt(NotificationCompat.EXTRA_PROGRESS_MAX)).takeIf { it > 0 }

    val progressIndeterminate: Boolean
        get() = styleProgress?.indeterminate ?: extras.getBoolean(PlatformNotification.EXTRA_PROGRESS_INDETERMINATE)

    val showsChronometer: Boolean
        get() = extras.getBoolean(PlatformNotification.EXTRA_SHOW_CHRONOMETER)

    val chronometerCountsDown: Boolean
        get() = extras.getBoolean(PlatformNotification.EXTRA_CHRONOMETER_COUNT_DOWN)

    val title: String?
        get() = extras.getCharSequence(NotificationCompat.EXTRA_TITLE)?.toString()?.takeIf { it.isNotBlank() }

    val text: String?
        get() = extras.getCharSequence(NotificationCompat.EXTRA_TEXT)?.toString()?.takeIf { it.isNotBlank() }

    val isGroupSummary: Boolean
        get() = flags and NotificationCompat.FLAG_GROUP_SUMMARY != 0

    val isOngoing: Boolean
        get() = flags and PlatformNotification.FLAG_ONGOING_EVENT != 0

    val isMedia: Boolean
        get() = mediaSessionToken != null || when (extras.getString(PlatformNotification.EXTRA_TEMPLATE)) {
            "android.app.Notification\$MediaStyle", "android.app.Notification\$DecoratedMediaCustomViewStyle" -> true
            else -> false
        }

    val isRedacted: Boolean
        get() = systemRedacted || (user != null && user != Process.myUserHandle()) || visibility == PlatformNotification.VISIBILITY_SECRET ||
            lockscreenVisibility == PlatformNotification.VISIBILITY_SECRET

    val replyAction: NotificationAction?
        get() = if (isRedacted) null else publishedActions.firstOrNull { it.remoteInput != null }

    val liveAction: NotificationAction?
        get() = if (isRedacted) null else publishedActions.firstOrNull { !it.requiresInput }
}

@ConsistentCopyVisibility
data class NotificationProgress internal constructor(val value: Int, val maximum: Int, val indeterminate: Boolean)

// shortcut: Android 15+ exposes no public listener redaction bit, so recognize the localized framework payload when present.
private val redactedTextId by lazy { Resources.getSystem().getIdentifier("redacted_notification_message", "string", "android") }

private fun PlatformNotification.isPlatformRedacted(context: Context): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM || redactedTextId == 0) return false
    val content = extras?.getCharSequence(PlatformNotification.EXTRA_TEXT)?.toString() ?: return false
    return try {
        content == context.getString(redactedTextId)
    } catch (_: Resources.NotFoundException) {
        false
    }
}

private fun PlatformNotification.progressStyle(context: Context): NotificationProgress? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.BAKLAVA ||
        extras?.getString(PlatformNotification.EXTRA_TEMPLATE) != PlatformNotification.ProgressStyle::class.java.name
    ) return null
    return runCatching {
        val style = PlatformNotification.Builder.recoverBuilder(context, this).style as? PlatformNotification.ProgressStyle
        style?.let { NotificationProgress(it.progress, it.progressMax, it.isProgressIndeterminate) }
    }.getOrNull()
}

class NotificationAction private constructor(
    val title: String,
    internal val intent: PendingIntent,
    internal val remoteInput: RemoteInput?,
    internal val requiresInput: Boolean,
) {
    val choices: List<String> = remoteInput?.choices.orEmpty().map { it.toString() }.filter { it.isNotBlank() }
    val allowsFreeForm: Boolean = remoteInput?.allowFreeFormInput == true

    internal companion object {
        fun from(action: PlatformNotification.Action): NotificationAction? {
            val intent = action.actionIntent ?: return null
            val title = action.title?.toString()?.takeIf { it.isNotBlank() } ?: return null
            val requiresInput = !action.remoteInputs.isNullOrEmpty() || !action.dataOnlyRemoteInputs.isNullOrEmpty()
            val input = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && intent.isImmutable) null
            else action.remoteInputs?.firstOrNull {
                it.allowFreeFormInput || it.choices.orEmpty().any { choice -> choice.isNotBlank() }
            }
            return NotificationAction(title, intent, input, requiresInput)
        }
    }
}
