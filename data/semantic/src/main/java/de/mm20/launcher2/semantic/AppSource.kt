package de.mm20.launcher2.semantic

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Process
import de.mm20.launcher2.search.Application
import de.mm20.launcher2.search.SearchableRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withTimeoutOrNull

/** The apps of the personal profile. Those of a work profile or private space never leave the phone. */
internal class AppSource(
    private val context: Context,
    private val apps: SearchableRepository<Application>,
    private val descriptions: AppDescriptions,
) : SemanticSource {
    override val id = "apps"

    override suspend fun list(): List<SemanticEntry>? {
        val me = Process.myUserHandle()
        // The list is empty until it has been loaded
        val own = withTimeoutOrNull(10_000) {
            apps.search("", false)
                .map { all -> all.filter { it.user == me && !it.isPrivate } }
                .first { it.isNotEmpty() }
        } ?: return null

        val described = descriptions.load()
        return own.map { app ->
            val title = app.label.replace('\n', ' ')
            val packageName = app.componentName.packageName
            val text = described[packageName] ?: category(packageName) ?: ""
            // The version is all there is, so that read() needs nothing else
            SemanticEntry(app.key, title, "$title\n$text")
        }
    }

    override suspend fun read(entry: SemanticEntry): String = entry.version.substringAfter('\n')

    private fun category(packageName: String): String? {
        val category = try {
            context.packageManager.getApplicationInfo(packageName, 0).category
        } catch (e: PackageManager.NameNotFoundException) {
            return null
        }
        return ApplicationInfo.getCategoryTitle(context, category)?.toString()
    }
}
