package de.mm20.launcher2.ui.launcher.notes

import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import androidx.core.content.edit
import androidx.core.net.toUri
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.time.LocalDateTime
import java.util.Locale

/**
 * The daily note of an Obsidian vault, in the folder the user chose. Obsidian has no way to add to a note
 * without opening it, so this writes the file, where and as Obsidian's daily notes are set up to.
 * All functions but [hasVault] read or write files.
 */
internal class DailyNotes(private val context: Context) {
    private val resolver: ContentResolver get() = context.contentResolver
    private val prefs by lazy { context.getSharedPreferences("minimal_notes", Context.MODE_PRIVATE) }

    /** The folder of the vault, null if none was chosen or access to it was taken away. */
    val vault: Uri?
        get() {
            val uri = prefs.getString(VAULT, null)?.toUri() ?: return null
            return uri.takeIf { resolver.persistedUriPermissions.any { it.uri == uri && it.isReadPermission && it.isWritePermission } }
        }

    val hasVault: Boolean get() = vault != null

    /** Keeps [tree], as the system's folder picker returns it. False if it isn't a vault. */
    fun setVault(tree: Uri): Boolean {
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        val old = vault
        return try {
            resolver.takePersistableUriPermission(tree, flags)
            if (find(tree, rootOf(tree), CONFIG_FOLDER) == null) {
                if (tree != old) resolver.releasePersistableUriPermission(tree, flags)
                return false
            }
            prefs.edit { putString(VAULT, tree.toString()) }
            if (old != null && old != tree) resolver.releasePersistableUriPermission(old, flags)
            true
        } catch (e: RuntimeException) {
            false
        }
    }

    /** What was jotted on the day of [at]. Null if the vault can't be read. */
    fun read(at: LocalDateTime): List<Jot>? = guarded {
        val tree = vault ?: return null
        val note = findPath(tree, notePath(config(tree), at)) ?: return emptyList()
        readJots(readText(tree, note))
    }

    /** Adds [jot] at the end of the note for the day of [at], which is created if there is none. */
    fun append(at: LocalDateTime, jot: Jot): Boolean = guarded {
        val tree = vault ?: return false
        val config = config(tree)
        val path = notePath(config, at)
        val existing = findPath(tree, path)
        if (existing != null) {
            val text = readText(tree, existing)
            val separator = if (text.isEmpty() || text.endsWith("\n")) "" else "\n"
            // Appending can't lose what is there, unlike writing all of it again
            write(tree, existing, "wa", separator + jotLine(jot) + "\n")
        } else {
            val title = path.last().removeSuffix(NOTE_SUFFIX)
            val template = config.template?.let { findPath(tree, it) }?.let { readText(tree, it) }.orEmpty()
            val start = fillNoteTemplate(template, title, at, Locale.getDefault())
                .let { if (it.isEmpty() || it.endsWith("\n")) it else it + "\n" }
            var folder = rootOf(tree)
            for (name in path.dropLast(1)) {
                folder = find(tree, folder, name) ?: create(tree, folder, Document.MIME_TYPE_DIR, name) ?: return false
            }
            // With the type of Markdown, systems that don't know it add another ending to the name
            val note = create(tree, folder, "application/octet-stream", path.last()) ?: return false
            write(tree, note, "w", start + jotLine(jot) + "\n")
        }
        true
    } ?: false

    /** Opens the note for the day of [at] in Obsidian, or the vault if there is no note yet. */
    fun openUri(at: LocalDateTime): Uri? = guarded {
        val tree = vault ?: return null
        val path = notePath(config(tree), at)
        linkTo(path.joinToString("/").takeIf { findPath(tree, path) != null })
    }

    fun vaultName(): String? = guarded {
        val tree = vault ?: return null
        resolver.query(
            documentUri(tree, rootOf(tree)), arrayOf(Document.COLUMN_DISPLAY_NAME), null, null, null,
        )?.use { if (it.moveToFirst()) it.getString(0) else null }
    }

    /** Opens [file], a path in the vault, in Obsidian, or only the vault if it is null. */
    fun linkTo(file: String?): Uri? = guarded {
        val name = vaultName() ?: return null
        Uri.Builder().scheme("obsidian").authority("open")
            .appendQueryParameter("vault", name)
            .apply { if (file != null) appendQueryParameter("file", file) }
            .build()
    }

    // ---- Obsidian's settings ----

    private class Config(val folder: String, val format: String, val template: List<String>?)

    /** Obsidian only writes what differs from its defaults, so any of this may be missing. */
    private fun config(tree: Uri): Config {
        val json = findPath(tree, listOf(CONFIG_FOLDER, "daily-notes.json"))?.let {
            try {
                JSONObject(readText(tree, it))
            } catch (e: JSONException) {
                null
            }
        }
        return Config(
            folder = json?.optString("folder").orEmpty(),
            format = json?.optString("format").orEmpty().ifBlank { "YYYY-MM-DD" },
            template = json?.optString("template").orEmpty().trim('/').ifBlank { null }
                ?.let { if (it.endsWith(NOTE_SUFFIX)) it else it + NOTE_SUFFIX }?.split('/'),
        )
    }

    private fun notePath(config: Config, at: LocalDateTime): List<String> =
        (config.folder + "/" + momentFormat(config.format, at, Locale.getDefault()) + NOTE_SUFFIX)
            .split('/').map { it.trim() }.filter { it.isNotEmpty() }

    // ---- Files ----

    private inline fun <T> guarded(block: () -> T): T? = try {
        block()
    } catch (e: IOException) {
        null
    } catch (e: RuntimeException) {
        null // The folder is gone or access to it was taken away; its provider decides which exception that is
    }

    private fun rootOf(tree: Uri): String = DocumentsContract.getTreeDocumentId(tree)
    private fun documentUri(tree: Uri, id: String): Uri = DocumentsContract.buildDocumentUriUsingTree(tree, id)

    private fun find(tree: Uri, parent: String, name: String): String? = resolver.query(
        DocumentsContract.buildChildDocumentsUriUsingTree(tree, parent),
        arrayOf(Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME), null, null, null,
    )?.use { cursor ->
        while (cursor.moveToNext()) if (cursor.getString(1) == name) return cursor.getString(0)
        null
    }

    /** The document id of what is at [path] in the vault. */
    fun findPath(tree: Uri, path: List<String>): String? =
        path.fold(rootOf(tree)) { parent, name -> find(tree, parent, name) ?: return null }

    private fun create(tree: Uri, parent: String, type: String, name: String): String? =
        DocumentsContract.createDocument(resolver, documentUri(tree, parent), type, name)
            ?.let { DocumentsContract.getDocumentId(it) }

    private fun readText(tree: Uri, id: String): String =
        resolver.openInputStream(documentUri(tree, id))?.use { it.readBytes().decodeToString() }
            ?: throw IOException("Can't read")

    private fun write(tree: Uri, id: String, mode: String, text: String) {
        resolver.openOutputStream(documentUri(tree, id), mode)?.use { it.write(text.encodeToByteArray()) }
            ?: throw IOException("Can't write")
    }

    private companion object {
        const val VAULT = "vault"
        const val CONFIG_FOLDER = ".obsidian"
        const val NOTE_SUFFIX = ".md"
    }
}
