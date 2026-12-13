package de.mm20.launcher2.ui.launcher.minimal

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.database.ContentObserver
import android.hardware.camera2.CameraAccessException
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.os.Build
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
import de.mm20.launcher2.ktx.tryStartActivity

/**
 * State and actions of the four quick toggles on the People page. Nothing here needs more than the
 * manifest's normal permissions: the torch needs none, the ringer switches between normal and
 * vibrate only, and Wi-Fi and Bluetooth are read from the global settings and changed in the
 * system's own panels.
 */
@Stable
internal class MinimalToggles(context: Context) {
    private val context = context.applicationContext
    private val main = Handler(Looper.getMainLooper())
    private val camera = this.context.getSystemService<CameraManager>()
    private val audio = this.context.getSystemService<AudioManager>()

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
    var soundOn by mutableStateOf(true)
        private set
    var wifiOn by mutableStateOf(false)
        private set
    var bluetoothOn by mutableStateOf(false)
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

    private val ringerReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = readRinger()
    }

    private val settingsObserver = object : ContentObserver(main) {
        override fun onChange(selfChange: Boolean) = readRadios()
    }

    private fun readRinger() {
        soundOn = audio?.ringerMode == AudioManager.RINGER_MODE_NORMAL
    }

    // Both keys are readable by any app. "wifi_on" is 2 or 3 while it is switching.
    private fun readRadios() {
        val resolver = context.contentResolver
        wifiOn = Settings.Global.getInt(resolver, "wifi_on", 0) != 0
        bluetoothOn = Settings.Global.getInt(resolver, "bluetooth_on", 0) != 0
    }

    /** Reads what the system says now, so the first frame is right even before [start]. */
    fun refresh() {
        readRinger()
        readRadios()
    }

    /** Listens until the returned block is called. */
    fun start(): () -> Unit {
        refresh()
        if (torchId != null) try {
            camera?.registerTorchCallback(torchCallback, main)
        } catch (e: IllegalArgumentException) {
            // Without a callback the toggle just doesn't follow outside changes
        }
        ContextCompat.registerReceiver(
            context, ringerReceiver, IntentFilter(AudioManager.RINGER_MODE_CHANGED_ACTION),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        val resolver = context.contentResolver
        resolver.registerContentObserver(Settings.Global.getUriFor("wifi_on"), false, settingsObserver)
        resolver.registerContentObserver(Settings.Global.getUriFor("bluetooth_on"), false, settingsObserver)
        return {
            if (torchId != null) camera?.unregisterTorchCallback(torchCallback)
            context.unregisterReceiver(ringerReceiver)
            resolver.unregisterContentObserver(settingsObserver)
        }
    }

    /** The state the torch is going to, or null if it can't be switched. */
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

    /**
     * Normal to vibrate and back. Silent needs Do Not Disturb access, so it is never set, but a phone
     * that is on silent already goes to normal. Returns whether sound is on now, null if refused.
     */
    fun toggleSound(): Boolean? {
        val manager = audio ?: return null
        val target = if (manager.ringerMode == AudioManager.RINGER_MODE_NORMAL) AudioManager.RINGER_MODE_VIBRATE
        else AudioManager.RINGER_MODE_NORMAL
        return try {
            manager.ringerMode = target
            readRinger()
            target == AudioManager.RINGER_MODE_NORMAL
        } catch (e: SecurityException) {
            null
        }
    }

    fun openWifi(context: Context) {
        val panel = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) Settings.Panel.ACTION_WIFI
        else Settings.ACTION_WIFI_SETTINGS
        context.tryStartActivity(Intent(panel))
    }

    fun openBluetooth(context: Context) {
        context.tryStartActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
    }
}

/** The toggles, listening to the system only while [active]. */
@Composable
internal fun rememberMinimalToggles(active: Boolean): MinimalToggles {
    val context = LocalContext.current
    val toggles = remember { MinimalToggles(context).also { it.refresh() } }
    DisposableEffect(toggles, active) {
        val stop = if (active) toggles.start() else null
        onDispose { stop?.invoke() }
    }
    return toggles
}
