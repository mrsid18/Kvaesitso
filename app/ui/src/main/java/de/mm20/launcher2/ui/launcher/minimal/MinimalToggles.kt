package de.mm20.launcher2.ui.launcher.minimal

import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.camera2.CameraAccessException
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.core.content.getSystemService

/**
 * State and actions of the two controls on home. The flashlight needs no permission. Do Not Disturb needs
 * access to it, which Android includes in the notification access that badges and music already use.
 */
@Stable
internal class MinimalToggles(context: Context) {
    private val context = context.applicationContext
    private val main = Handler(Looper.getMainLooper())
    private val camera = this.context.getSystemService<CameraManager>()
    private val notifications = this.context.getSystemService<NotificationManager>()

    /** The camera with a flash, null on phones without one. */
    private val torchId: String? = try {
        camera?.cameraIdList?.firstOrNull { id ->
            val c = camera.getCameraCharacteristics(id)
            c.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true &&
                    c.get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK
        }
    } catch (e: CameraAccessException) {
        null
    }

    val hasTorch get() = torchId != null
    var torchOn by mutableStateOf(false)
        private set
    var quietOn by mutableStateOf(false)
        private set

    private val torchCallback = object : CameraManager.TorchCallback() {
        override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
            if (cameraId == torchId) torchOn = enabled
        }

        override fun onTorchModeUnavailable(cameraId: String) {
            // Another app is using the camera
            if (cameraId == torchId) torchOn = false
        }
    }

    private val quietReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = readQuiet()
    }

    private fun isQuiet() = when (notifications?.currentInterruptionFilter) {
        null, NotificationManager.INTERRUPTION_FILTER_ALL, NotificationManager.INTERRUPTION_FILTER_UNKNOWN -> false
        else -> true
    }

    private fun readQuiet() {
        quietOn = isQuiet()
    }

    /** Listens until the returned block is called. */
    fun start(): () -> Unit {
        readQuiet()
        if (torchId != null) camera?.registerTorchCallback(torchCallback, main)
        ContextCompat.registerReceiver(
            context, quietReceiver, IntentFilter(NotificationManager.ACTION_INTERRUPTION_FILTER_CHANGED),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        return {
            if (torchId != null) camera?.unregisterTorchCallback(torchCallback)
            context.unregisterReceiver(quietReceiver)
        }
    }

    /** The state the flashlight is going to, or null if it can't be switched. */
    fun toggleTorch(): Boolean? {
        val id = torchId ?: return null
        val target = !torchOn
        return try {
            camera?.setTorchMode(id, target)
            target
        } catch (e: CameraAccessException) {
            null
        } catch (e: IllegalArgumentException) {
            null
        }
    }

    /** The state Do Not Disturb is going to, or null if settings were opened instead, for want of access. */
    fun toggleQuiet(context: Context): Boolean? {
        val manager = notifications ?: return null
        if (!manager.isNotificationPolicyAccessGranted) {
            context.open(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
            return null
        }
        val target = !isQuiet()
        return try {
            manager.setInterruptionFilter(
                if (target) NotificationManager.INTERRUPTION_FILTER_PRIORITY else NotificationManager.INTERRUPTION_FILTER_ALL
            )
            // Android 15 lets an app end only what it started itself. The rest is up to the user.
            if (!target) main.postDelayed({ if (isQuiet()) context.open(Intent(ZEN_SETTINGS)) }, 600)
            target
        } catch (e: SecurityException) {
            null
        }
    }

    private companion object {
        /** Settings.ACTION_ZEN_MODE_SETTINGS, which is hidden. */
        const val ZEN_SETTINGS = "android.settings.ZEN_MODE_SETTINGS"
    }
}

/** The controls, listening to the system only while [active]. */
@Composable
internal fun rememberMinimalToggles(active: Boolean): MinimalToggles {
    val context = LocalContext.current
    val toggles = remember { MinimalToggles(context) }
    DisposableEffect(toggles, active) {
        val stop = if (active) toggles.start() else null
        onDispose { stop?.invoke() }
    }
    return toggles
}
