package de.mm20.launcher2.ui.launcher.metro

import android.app.PendingIntent
import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.produceState
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import de.mm20.launcher2.ktx.sendWithBackgroundPermission
import de.mm20.launcher2.music.MusicService
import de.mm20.launcher2.music.MusicSession
import de.mm20.launcher2.music.PlaybackCommand
import de.mm20.launcher2.music.PlaybackState
import de.mm20.launcher2.music.SupportedActions
import de.mm20.launcher2.permissions.PermissionGroup
import de.mm20.launcher2.permissions.PermissionsManager
import de.mm20.launcher2.preferences.media.MediaSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.compose.currentKoinScope

@Immutable
internal data class MetroMusic(
    private val service: MusicService? = null,
    private val session: MusicSession? = null,
    val permissionAllowed: Boolean = false,
    val playerPackages: Set<String> = emptySet(),
) {
    val packageName = session?.packageName
    val title = session?.title
    val artist = session?.artist
    val art = session?.art
    val state = session?.state ?: PlaybackState.Stopped
    val actions = session?.actions ?: SupportedActions(null, null, null)
    val duration = session?.duration
    val position = session?.position

    fun previous() = control(PlaybackCommand.Previous, actions.skipToPrevious)
    fun next() = control(PlaybackCommand.Next, actions.skipToNext)
    fun play() = control(PlaybackCommand.Play, actions.play)
    fun pause() = control(PlaybackCommand.Pause, actions.pause)

    private fun control(command: PlaybackCommand, supported: Boolean) {
        if (supported && session != null) service?.controlSession(session, command)
    }

    fun open(context: Context): Boolean {
        val intent = session?.let { service?.openPlayer(it) } ?: return false
        return try {
            intent.sendWithBackgroundPermission(context)
            true
        } catch (_: PendingIntent.CanceledException) {
            false
        } catch (_: SecurityException) {
            false
        }
    }
}

@Composable
internal fun metroMusic(visible: Boolean): MetroMusic {
    val owner = LocalLifecycleOwner.current
    val koin = currentKoinScope()
    return produceState(MetroMusic(), visible, owner, koin) {
        if (!visible) return@produceState
        owner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            val service = koin.get<MusicService>()
            launch {
                val installed = service.getInstalledPlayerPackages()
                koin.get<MediaSettings>().collect { settings ->
                    value = value.copy(playerPackages = (installed + settings.allowList) - settings.denyList)
                }
            }
            val permissions = koin.get<PermissionsManager>()
            permissions.hasPermission(PermissionGroup.Notifications).collectLatest {
                val allowed = withContext(Dispatchers.IO) { permissions.checkPermissionOnce(PermissionGroup.Notifications) }
                value = if (allowed) value.copy(permissionAllowed = true) else value.copy(permissionAllowed = false, session = null)
                if (allowed) service.currentSession.collect { value = value.copy(service = service, session = it) }
            }
        }
    }.value
}
