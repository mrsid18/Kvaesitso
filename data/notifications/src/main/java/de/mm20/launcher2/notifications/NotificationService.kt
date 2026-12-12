package de.mm20.launcher2.notifications

import android.app.Service
import android.content.Intent
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import de.mm20.launcher2.permissions.PermissionsManager
import org.koin.android.ext.android.inject
import java.lang.ref.WeakReference

class NotificationService : NotificationListenerService() {

    private val notificationRepository: NotificationRepository by inject()

    private val permissionsManager: PermissionsManager by inject()

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        return Service.START_STICKY
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        Log.d("MM20", "Notification listener connected")
        instance = WeakReference(this)

        // Listener callbacks are serialized on the main thread (API 24+); keep the initial snapshot
        // ordered with posts and removals so it cannot overwrite a newer callback.
        val rankingMap = currentRanking
        val notifications = getNotifications().sortedBy { it.postTime }.map {
            Notification(it, rankingMap?.rankingFor(it.key), this)
        }
        notificationRepository.setNotifications(notifications)
        notificationRepository.setConnected(true)
        permissionsManager.reportNotificationListenerState(true)
    }

    override fun onNotificationRankingUpdate(rankingMap: RankingMap?) {
        super.onNotificationRankingUpdate(rankingMap)
        if (rankingMap == null || getInstance() !== this) return
        notificationRepository.setNotifications(notificationRepository.notifications.value.map {
            rankingMap.rankingFor(it.key)?.let(it::withRanking) ?: it
        })
    }

    private fun getNotifications(): Array<out StatusBarNotification> {
        return try {
            activeNotifications.orEmpty()
        } catch (e: SecurityException) {
            emptyArray()
        }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        super.onNotificationRemoved(sbn)
        if (getInstance() === this) notificationRepository.onNotificationRemoved(sbn.key)
    }

    override fun onNotificationPosted(sbn: StatusBarNotification, rankingMap: RankingMap) {
        super.onNotificationPosted(sbn, rankingMap)

        if (getInstance() === this) {
            notificationRepository.onNotificationPosted(Notification(sbn, rankingMap.rankingFor(sbn.key), this))
        }
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        disconnect()
    }

    override fun onDestroy() {
        disconnect()
        super.onDestroy()
    }

    private fun disconnect() {
        if (getInstance() !== this) return
        instance = null
        notificationRepository.setConnected(false)
        permissionsManager.reportNotificationListenerState(false)
        Log.d("MM20", "Notification listener disconnected")
    }

    private fun RankingMap.rankingFor(key: String): Ranking? = Ranking().takeIf { getRanking(key, it) }

    companion object {
        @Volatile
        private var instance: WeakReference<NotificationService>? = null
        internal fun getInstance(): NotificationService? {
            return instance?.get()
        }
    }
}
