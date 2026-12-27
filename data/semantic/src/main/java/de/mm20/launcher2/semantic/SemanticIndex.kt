package de.mm20.launcher2.semantic

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import java.io.File

private const val VERSION = 1

private const val MADE_WITH = "made_with"
private const val DIMENSIONS = "dimensions"
private const val LAST_INDEXED = "last_indexed"

/** A passage with its entry. */
internal data class Passage(val source: String, val entry: String, val title: String, val text: String)

/** @property offsets see [wordScore] */
internal data class WordHit(val passage: Long, val entry: Long, val offsets: String)

/**
 * The text and vectors of everything indexed, in a database of its own that is left out of backups, because
 * it holds the text of notes. It can always be built again.
 */
internal class SemanticIndex(context: Context) {
    private val file = File(context.noBackupFilesDir, "semantic_index.db")

    private val helper = object : SQLiteOpenHelper(context, file.absolutePath, null, VERSION) {
        override fun onCreate(db: SQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE entry (id INTEGER PRIMARY KEY AUTOINCREMENT, source TEXT NOT NULL, " +
                        "entry TEXT NOT NULL, title TEXT NOT NULL, version TEXT NOT NULL, UNIQUE (source, entry))"
            )
            db.execSQL(
                "CREATE TABLE passage (id INTEGER PRIMARY KEY AUTOINCREMENT, entry_id INTEGER NOT NULL, " +
                        "text TEXT NOT NULL, vector BLOB NOT NULL)"
            )
            db.execSQL("CREATE INDEX passage_entry ON passage (entry_id)")
            // The docid of a row is the id of its passage
            db.execSQL("CREATE VIRTUAL TABLE word USING fts4(title, text, tokenize=unicode61)")
            db.execSQL("CREATE TABLE meta (key TEXT PRIMARY KEY, value TEXT NOT NULL)")
        }

        override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
            for (table in listOf("entry", "passage", "word", "meta")) db.execSQL("DROP TABLE IF EXISTS $table")
            onCreate(db)
        }

        override fun onDowngrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
            onUpgrade(db, oldVersion, newVersion)
        }
    }

    private val db: SQLiteDatabase get() = helper.writableDatabase

    private var cache: Vectors? = null

    /** Goes up when the index is deleted, so that a run from before doesn't write into the new one. */
    @Volatile
    var generation = 0
        private set

    @Synchronized
    fun madeWith(): String? = meta(MADE_WITH)

    @Synchronized
    fun lastIndexed(): Long? = meta(LAST_INDEXED)?.toLongOrNull()

    @Synchronized
    fun setLastIndexed(time: Long) = setMeta(LAST_INDEXED, time.toString())

    /** Has the next run make all vectors again. */
    @Synchronized
    fun forgetModel() {
        db.delete("meta", "key = ?", arrayOf(MADE_WITH))
        cache = null
    }

    @Synchronized
    fun entryCount(): Int = db.rawQuery("SELECT COUNT(*) FROM entry", null).use {
        it.moveToFirst()
        it.getInt(0)
    }

    /** The version of each entry of [source]. */
    @Synchronized
    fun versions(source: String): Map<String, String> {
        return db.rawQuery("SELECT entry, version FROM entry WHERE source = ?", arrayOf(source)).use {
            buildMap { while (it.moveToNext()) put(it.getString(0), it.getString(1)) }
        }
    }

    /**
     * Stores an entry with all its passages, replacing what was there. Vectors of another model or size are
     * dropped first, along with everything else. False if the index was deleted since [generation].
     */
    @Synchronized
    fun put(
        generation: Int,
        madeWith: String,
        source: String,
        entry: SemanticEntry,
        passages: List<String>,
        vectors: List<ByteArray>,
    ): Boolean {
        if (generation != this.generation) return false
        val dimensions = vectors.first().size.toString()
        transaction {
            if (meta(MADE_WITH) != madeWith || meta(DIMENSIONS) != dimensions) {
                for (table in listOf("entry", "passage", "word", "meta")) db.delete(table, null, null)
                setMeta(MADE_WITH, madeWith)
                setMeta(DIMENSIONS, dimensions)
            }
            delete(source, entry.id)
            val entryId = db.insertOrThrow("entry", null, ContentValues().apply {
                put("source", source)
                put("entry", entry.id)
                put("title", entry.title)
                put("version", entry.version)
            })
            passages.forEachIndexed { i, text ->
                val id = db.insertOrThrow("passage", null, ContentValues().apply {
                    put("entry_id", entryId)
                    put("text", text)
                    put("vector", vectors[i])
                })
                db.insertOrThrow("word", null, ContentValues().apply {
                    put("docid", id)
                    put("title", entry.title)
                    put("text", text)
                })
            }
        }
        return true
    }

    @Synchronized
    fun remove(source: String, entries: Collection<String>) {
        if (entries.isEmpty()) return
        transaction { for (entry in entries) delete(source, entry) }
    }

    private fun delete(source: String, entry: String) {
        val args = arrayOf(source, entry)
        val passages = "SELECT passage.id FROM passage JOIN entry ON entry.id = passage.entry_id " +
                "WHERE entry.source = ? AND entry.entry = ?"
        db.execSQL("DELETE FROM word WHERE docid IN ($passages)", args)
        db.execSQL("DELETE FROM passage WHERE id IN ($passages)", args)
        db.delete("entry", "source = ? AND entry = ?", args)
    }

    /** All vectors, kept in memory until the index changes. */
    @Synchronized
    fun vectors(): Vectors {
        cache?.let { return it }
        val madeWith = meta(MADE_WITH)
        val dimensions = meta(DIMENSIONS)?.toIntOrNull() ?: 0
        val count = db.rawQuery("SELECT COUNT(*) FROM passage", null).use {
            it.moveToFirst()
            it.getInt(0)
        }
        val passages = LongArray(count)
        val entries = LongArray(count)
        val bytes = ByteArray(count * dimensions)
        var size = 0
        db.rawQuery("SELECT id, entry_id, vector FROM passage ORDER BY entry_id", null).use {
            while (it.moveToNext()) {
                val vector = it.getBlob(2)
                if (vector.size != dimensions) continue
                passages[size] = it.getLong(0)
                entries[size] = it.getLong(1)
                vector.copyInto(bytes, size * dimensions)
                size++
            }
        }
        return Vectors(madeWith, dimensions, passages, entries, bytes, size).also { cache = it }
    }

    /** The passages matching the FTS4 [expression]. */
    @Synchronized
    fun matchWords(expression: String): List<WordHit> {
        return db.rawQuery(
            "SELECT word.docid, passage.entry_id, offsets(word) FROM word " +
                    "JOIN passage ON passage.id = word.docid WHERE word MATCH ?",
            arrayOf(expression),
        ).use {
            buildList { while (it.moveToNext()) add(WordHit(it.getLong(0), it.getLong(1), it.getString(2))) }
        }
    }

    /** Null if it is gone by now. */
    @Synchronized
    fun passage(id: Long): Passage? {
        return db.rawQuery(
            "SELECT entry.source, entry.entry, entry.title, passage.text FROM passage " +
                    "JOIN entry ON entry.id = passage.entry_id WHERE passage.id = ?",
            arrayOf(id.toString()),
        ).use {
            if (it.moveToFirst()) Passage(it.getString(0), it.getString(1), it.getString(2), it.getString(3))
            else null
        }
    }

    @Synchronized
    fun delete() {
        generation++
        cache = null
        helper.close()
        SQLiteDatabase.deleteDatabase(file)
    }

    private fun meta(key: String): String? {
        return db.rawQuery("SELECT value FROM meta WHERE key = ?", arrayOf(key)).use {
            if (it.moveToFirst()) it.getString(0) else null
        }
    }

    private fun setMeta(key: String, value: String) {
        db.replaceOrThrow("meta", null, ContentValues().apply {
            put("key", key)
            put("value", value)
        })
    }

    private inline fun transaction(block: () -> Unit) {
        val db = db
        db.beginTransaction()
        try {
            block()
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
            cache = null
        }
    }
}
