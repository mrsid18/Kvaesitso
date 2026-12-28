package de.mm20.launcher2.baselineprofile

import android.content.Intent
import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Records which code runs at startup and on the main screens, so that it is compiled at install.
 *
 * Run it with app/baselineprofile/generate.sh, not with Gradle's connected tests: those use every
 * attached device and uninstall the launcher from it afterwards.
 */
@RunWith(AndroidJUnit4::class)
class BaselineProfileGenerator {

    @get:Rule
    val rule = BaselineProfileRule()

    private val appId = InstrumentationRegistry.getArguments().getString("targetAppId")
        ?: error("targetAppId is missing")

    @Test
    fun startup() = rule.collect(
        packageName = appId,
        maxIterations = MAX_ITERATIONS,
        stableIterations = 2,
        includeInStartupProfile = true,
    ) {
        pressHome()
        startActivityAndWait()
        device.waitForIdle()
    }

    @Test
    fun screens() = rule.collect(
        packageName = appId,
        maxIterations = MAX_ITERATIONS,
        stableIterations = 2,
    ) {
        pressHome()
        startActivityAndWait()
        device.waitForIdle()

        val x = device.displayWidth / 2
        val low = device.displayHeight * 3 / 4
        val high = device.displayHeight / 4

        // Open the app list and scroll it both ways
        device.swipe(x, low, x, high, 20)
        device.waitForIdle()
        repeat(2) {
            device.swipe(x, low, x, high, 10)
            device.waitForIdle()
        }
        device.swipe(x, high, x, low, 10)
        device.waitForIdle()

        // Search
        startActivityAndWait(screen("assistant.AssistantActivity"))
        device.waitForIdle()
        device.executeShellCommand("input text ca")
        device.waitForIdle()

        // Settings
        startActivityAndWait(screen("settings.SettingsActivity"))
        device.waitForIdle()
        device.swipe(x, low, x, high, 10)
        device.waitForIdle()
    }

    private fun screen(name: String) = Intent(Intent.ACTION_MAIN)
        .setClassName(appId, "de.mm20.launcher2.ui.$name")

    private companion object {
        /** Every pass adds to the profile; later ones only add a few stray methods. */
        const val MAX_ITERATIONS = 6
    }
}
