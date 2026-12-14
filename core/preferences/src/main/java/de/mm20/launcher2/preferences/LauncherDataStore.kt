package de.mm20.launcher2.preferences

import android.content.Context
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import de.mm20.launcher2.preferences.migrations.Migration2
import de.mm20.launcher2.preferences.migrations.Migration3
import de.mm20.launcher2.preferences.migrations.Migration4
import de.mm20.launcher2.preferences.migrations.Migration5
import de.mm20.launcher2.preferences.migrations.Migration6
import de.mm20.launcher2.preferences.migrations.Migration7
import de.mm20.launcher2.preferences.migrations.Migration8
import de.mm20.launcher2.preferences.migrations.Migration9
import de.mm20.launcher2.settings.BaseSettings
import kotlinx.coroutines.flow.first
import java.io.File

internal class LauncherDataStore(
    private val context: Context,
): BaseSettings<LauncherSettingsData>(
    context,
    fileName = "settings.json",
    serializer = LauncherSettingsDataSerializer(context),
    migrations = listOf(
        Migration2(),
        Migration3(),
        Migration4(),
        Migration5(),
        Migration6(),
        Migration7(),
        Migration8(),
        Migration9(),
    ),
    corruptionHandler = ReplaceFileCorruptionHandler { LauncherSettingsData() }
) {

    val data
        get() = context.dataStore.data

    /**
     * Writes the settings twice: in [fileName] so that Kvaesitso can restore them too, and unchanged in
     * [FULL_BACKUP_FILE] for this app.
     */
    override suspend fun backup(toDir: File) {
        val settings = data.first()
        File(toDir, FULL_BACKUP_FILE).outputStream().use { serializer.writeTo(settings, it) }
        File(toDir, fileName).outputStream().use { serializer.writeTo(settings.forKvaesitso(), it) }
    }

    override suspend fun restore(fromDir: File) {
        val full = File(fromDir, FULL_BACKUP_FILE)
        if (full.exists()) restoreFile(full) else super.restore(fromDir)
    }

    fun update(block: (LauncherSettingsData) -> LauncherSettingsData) {
        updateData(block)
    }

    private companion object {
        const val FULL_BACKUP_FILE = "settings_minimal.json"
    }
}
