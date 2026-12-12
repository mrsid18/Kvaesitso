package de.mm20.launcher2.notifications

import android.app.ActivityOptions
import android.app.KeyguardManager
import android.app.PendingIntent
import android.app.RemoteInput
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

class NotificationRepository {
    private val _notifications = MutableStateFlow<List<Notification>>(emptyList())
    val notifications: StateFlow<List<Notification>> = _notifications.asStateFlow()

    private val _isConnected = MutableStateFlow(false)
    val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

    internal fun setNotifications(notifications: List<Notification>) {
        _notifications.value = notifications
    }

    internal fun setConnected(connected: Boolean) {
        _isConnected.value = connected
        if (!connected) _notifications.value = emptyList()
    }

    internal fun onNotificationPosted(notification: Notification) {
        _notifications.update { items -> items.filter { it.key != notification.key } + notification }
    }

    internal fun onNotificationRemoved(key: String) {
        _notifications.update { items -> items.filter { it.key != key } }
    }

    fun cancelNotification(notification: Notification) {
        NotificationService.getInstance()?.cancelNotification(notification.key)
    }

    fun dismissNotification(notification: Notification): Boolean {
        val current = active(notification)?.takeIf { it.isClearable } ?: return false
        val service = NotificationService.getInstance() ?: return false
        return try {
            service.cancelNotification(current.key)
            true
        } catch (_: SecurityException) {
            false
        }
    }

    fun openNotification(context: Context, notification: Notification): Boolean {
        val current = actionable(context, notification) ?: return false
        val intent = current.contentIntent?.takeIf { it == notification.contentIntent } ?: return false
        return intent.trySend(context)
    }

    fun performLiveAction(context: Context, notification: Notification, action: NotificationAction): Boolean {
        if (actionable(context, notification)?.liveAction !== action) return false
        return action.intent.trySend(context)
    }

    fun replyToNotification(
        context: Context,
        notification: Notification,
        action: NotificationAction,
        text: String,
        fromChoice: Boolean = false,
    ): Boolean {
        if (text.isBlank() || actionable(context, notification)?.replyAction !== action) return false
        val input = action.remoteInput ?: return false
        if (fromChoice && text !in action.choices || !fromChoice && !action.allowsFreeForm) return false

        val fillIn = Intent()
        RemoteInput.addResultsToIntent(arrayOf(input), fillIn, Bundle().apply { putCharSequence(input.resultKey, text) })
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            RemoteInput.setResultsSource(fillIn, if (fromChoice) RemoteInput.SOURCE_CHOICE else RemoteInput.SOURCE_FREE_FORM_INPUT)
        }
        return action.intent.trySend(context, fillIn)
    }

    private fun active(notification: Notification): Notification? = if (!isConnected.value) null else
        notifications.value.firstOrNull { it.key == notification.key && it.postTime == notification.postTime }

    private fun actionable(context: Context, notification: Notification): Notification? {
        val current = active(notification)?.takeUnless { it.isRedacted } ?: return null
        val keyguard = context.getSystemService(KeyguardManager::class.java) ?: return null
        return current.takeUnless { keyguard.isDeviceLocked || keyguard.isKeyguardLocked }
    }
}

@Suppress("DEPRECATION")
private fun PendingIntent.trySend(context: Context, fillIn: Intent? = null): Boolean = try {
    // This is called only from a visible, explicit click; do not grant activity launches to background actions.
    val options = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE && isActivity) {
        ActivityOptions.makeBasic().setPendingIntentBackgroundActivityStartMode(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA) ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOW_IF_VISIBLE
            else ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED,
        ).toBundle()
    } else null
    send(context, 0, fillIn, null, null, null, options)
    true
} catch (_: PendingIntent.CanceledException) {
    false
} catch (_: SecurityException) {
    false
}
