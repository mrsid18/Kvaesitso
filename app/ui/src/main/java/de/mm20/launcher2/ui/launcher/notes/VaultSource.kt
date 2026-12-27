package de.mm20.launcher2.ui.launcher.notes

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import de.mm20.launcher2.semantic.SemanticEntry
import de.mm20.launcher2.semantic.SemanticSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.IOException

/** The notes of the Obsidian vault chosen for the daily note, to be found by meaning. */
internal class VaultSource(private val context: Context) : SemanticSource {
    override val id = "notes"

    private val notes = DailyNotes(context)

    /** The document ids of the last [list] in its vault, to not walk the path to each note again. */
    @Volatile
    private var listed: Pair<Uri, Map<String, String>>? = null

    /** Reads files, like [openUri]. */
    val hasVault: Boolean get() = notes.hasVault

    /** A link that opens the note [id] in Obsidian. */
    fun openUri(id: String): Uri? = notes.linkTo(id)

    override suspend fun list(): List<SemanticEntry>? = withContext(Dispatchers.IO) {
        val tree = notes.vault ?: return@withContext null
        val entries = mutableListOf<SemanticEntry>()
        val documents = HashMap<String, String>()
        val folders = ArrayDeque(listOf(DocumentsContract.getTreeDocumentId(tree) to ""))
        while (folders.isNotEmpty()) {
            ensureActive()
            val (folder, path) = folders.removeLast()
            // Leaving out what can't be read would delete it from the index
            for (child in children(tree, folder) ?: return@withContext null) {
                val childPath = vaultPath(path, child.name)
                if (child.isFolder) {
                    if (!isHiddenInVault(child.name)) folders.add(child.id to childPath)
                } else if (isNote(child.name)) {
                    val title = noteTitle(child.name)
                    documents[childPath] = child.id
                    entries.add(SemanticEntry(childPath, title, noteVersion(child.modified, child.size, title)))
                }
            }
        }
        listed = tree to documents
        entries
    }

    override suspend fun read(entry: SemanticEntry): String? = withContext(Dispatchers.IO) {
        val tree = notes.vault ?: return@withContext null
        try {
            val document = listed?.takeIf { it.first == tree }?.second?.get(entry.id)
                ?: notes.findPath(tree, entry.id.split('/'))
                ?: return@withContext null
            val uri = DocumentsContract.buildDocumentUriUsingTree(tree, document)
            context.contentResolver.openInputStream(uri)?.reader()?.use { reader ->
                val text = StringBuilder()
                val buffer = CharArray(8192)
                while (text.length < MaxNoteLength) {
                    ensureActive()
                    val length = reader.read(buffer, 0, minOf(buffer.size, MaxNoteLength - text.length))
                    if (length < 0) break
                    text.appendRange(buffer, 0, length)
                }
                withoutFrontMatter(text.toString())
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            null
        } catch (e: RuntimeException) {
            null // Like in DailyNotes, the provider of the folder decides which exception that is
        }
    }

    private class Child(val id: String, val name: String, val isFolder: Boolean, val modified: Long, val size: Long)

    /** What is in the folder [folder], or null if that can't be told, all of it. */
    private fun children(tree: Uri, folder: String): List<Child>? = try {
        context.contentResolver.query(
            DocumentsContract.buildChildDocumentsUriUsingTree(tree, folder),
            arrayOf(
                Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_MIME_TYPE,
                Document.COLUMN_LAST_MODIFIED, Document.COLUMN_SIZE,
            ),
            null, null, null,
        )?.use { cursor ->
            // A provider that syncs may hand over only what it has so far
            val extras = cursor.extras
            if (extras.getBoolean(DocumentsContract.EXTRA_LOADING) || extras.containsKey(DocumentsContract.EXTRA_ERROR)) {
                return null
            }
            buildList {
                while (cursor.moveToNext()) add(
                    Child(
                        id = cursor.getString(0),
                        name = cursor.getString(1).orEmpty(),
                        isFolder = cursor.getString(2) == Document.MIME_TYPE_DIR,
                        modified = cursor.getLong(3),
                        size = cursor.getLong(4),
                    )
                )
            }
        }
    } catch (e: RuntimeException) {
        null
    }
}
