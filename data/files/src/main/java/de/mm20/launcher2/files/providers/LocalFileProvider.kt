package de.mm20.launcher2.files.providers

import android.content.ContentResolver
import android.content.Context
import android.os.Bundle
import android.provider.MediaStore
import androidx.core.database.getStringOrNull
import de.mm20.launcher2.crashreporter.CrashReporter
import de.mm20.launcher2.ktx.isAtLeastApiLevel
import de.mm20.launcher2.permissions.PermissionGroup
import de.mm20.launcher2.permissions.PermissionsManager
import de.mm20.launcher2.search.File
import de.mm20.launcher2.search.StringNormalizer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** How many of the newest matches are ranked. */
private const val MaxCandidates = 200
private const val MaxResults = 10

private class Candidate(val id: Long, val path: String, val size: Long, val mimeType: String?)

internal class LocalFileProvider(
    private val context: Context,
    private val permissionsManager: PermissionsManager,
    private val stringNormalizer: StringNormalizer,
): FileProvider {
    override suspend fun search(query: String, allowNetwork: Boolean): List<File> = withContext(Dispatchers.IO) {
        if (!permissionsManager.checkPermissionOnce(PermissionGroup.ExternalStorage)) {
            return@withContext emptyList()
        }
        val words = queryWords(query)
        if (words.sumOf { it.length } < 2) return@withContext emptyList()
        val results = mutableListOf<LocalFile>()
        val uri = MediaStore.Files.getContentUri("external")
        val projection = arrayOf(
            MediaStore.Files.FileColumns._ID,
            MediaStore.Files.FileColumns.SIZE,
            MediaStore.Files.FileColumns.DATA,
            MediaStore.Files.FileColumns.MIME_TYPE
        )
        // Before Android 10, only media files are sure to have a DISPLAY_NAME
        val hasNames = isAtLeastApiLevel(29)
        val column = if (hasNames) {
            MediaStore.Files.FileColumns.DISPLAY_NAME
        } else {
            MediaStore.Files.FileColumns.DATA
        }
        val selection = words.joinToString(" AND ") { "$column LIKE ? ESCAPE '\\'" }
        val selArgs = likePatterns(words, start = if (hasNames) "" else "%/").toTypedArray()
        val sort = "${MediaStore.Files.FileColumns.DATE_MODIFIED} DESC"

        val cursor = try {
            if (isAtLeastApiLevel(30)) {
                val args = Bundle().apply {
                    putString(ContentResolver.QUERY_ARG_SQL_SELECTION, selection)
                    putStringArray(ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS, selArgs)
                    putString(ContentResolver.QUERY_ARG_SQL_SORT_ORDER, sort)
                    putInt(ContentResolver.QUERY_ARG_LIMIT, MaxCandidates)
                }
                context.contentResolver.query(uri, projection, args, null)
            } else {
                val limited = uri.buildUpon()
                    .appendQueryParameter("limit", MaxCandidates.toString()).build()
                context.contentResolver.query(limited, projection, selection, selArgs, sort)
            }
        } catch (e: IllegalArgumentException) {
            CrashReporter.logException(e)
            null
        } ?: return@withContext results

        val candidates = cursor.use {
            buildList {
                while (it.position < MaxCandidates - 1 && it.moveToNext()) {
                    val path = it.getStringOrNull(2) ?: continue
                    if (!hasNames && !nameMatches(path.substringAfterLast('/'), words)) continue
                    add(Candidate(it.getLong(0), path, it.getLong(1), it.getStringOrNull(3)))
                }
            }
        }

        val names = candidates.map { stringNormalizer.normalize(it.path.substringAfterLast('/')) }
        for ((index, score) in rankNames(stringNormalizer.normalize(query), names)) {
            if (results.size >= MaxResults) break
            val candidate = candidates[index]
            val path = candidate.path
            if (!java.io.File(path).exists()) continue
            val directory = java.io.File(path).isDirectory
            val mimeType = (candidate.mimeType.takeIf { it != "application/octet-stream" }
                ?: if (directory) "resource/folder" else LocalFile.getMimetypeByFileExtension(
                    path.substringAfterLast(
                        '.'
                    )
                ))
            val file = LocalFile(
                path = path,
                mimeType = mimeType,
                size = candidate.size,
                isDirectory = directory,
                id = candidate.id,
                metaData = LocalFile.getMetaData(context, mimeType, path),
                score = score,
            )
            results.add(file)
        }
        return@withContext results
    }
}
