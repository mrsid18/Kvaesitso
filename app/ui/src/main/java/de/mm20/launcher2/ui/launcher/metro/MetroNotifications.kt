package de.mm20.launcher2.ui.launcher.metro

import androidx.compose.runtime.Composable
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import de.mm20.launcher2.notifications.Notification
import de.mm20.launcher2.notifications.NotificationRepository
import kotlinx.coroutines.flow.combine
import org.koin.compose.currentKoinScope

internal data class MetroNotificationState(
    val notifications: List<Notification>,
    val connected: Boolean,
    val repository: NotificationRepository,
)

@Composable
internal fun metroNotifications(visible: Boolean): MetroNotificationState {
    val koin = currentKoinScope()
    val repository = remember(koin) { koin.get<NotificationRepository>() }
    val owner = LocalLifecycleOwner.current
    fun snapshot(items: List<Notification>, connected: Boolean) =
        MetroNotificationState(if (connected) items else emptyList(), connected, repository)
    return produceState(snapshot(repository.notifications.value, repository.isConnected.value), repository, owner, visible) {
        if (!visible) return@produceState
        owner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            combine(repository.notifications, repository.isConnected, ::snapshot).collect { value = it }
        }
    }.value
}
