package de.mm20.launcher2.preferences

import android.content.Context
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import de.mm20.launcher2.preferences.migrations.Migration10
import de.mm20.launcher2.preferences.migrations.Migration11
import de.mm20.launcher2.preferences.migrations.Migration12
import de.mm20.launcher2.preferences.migrations.Migration4
import de.mm20.launcher2.preferences.migrations.Migration5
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
        Migration4(),
        Migration5(),
        Migration7(),
        Migration8(),
        Migration9(),
        Migration10(),
        Migration11(),
        Migration12(),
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
        File(toDir, fileName).writeText(settings.toKvaesitsoJson().toString())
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
