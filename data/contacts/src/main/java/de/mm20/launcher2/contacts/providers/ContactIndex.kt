package de.mm20.launcher2.contacts.providers

import android.content.Context
import android.database.ContentObserver
import android.provider.ContactsContract
import android.provider.ContactsContract.CommonDataKinds.Nickname
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.ContactsContract.CommonDataKinds.StructuredName
import androidx.core.database.getStringOrNull
import de.mm20.launcher2.crashreporter.CrashReporter
import de.mm20.launcher2.search.Contact
import de.mm20.launcher2.search.StringNormalizer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/**
 * The names and phone numbers of all local contacts, kept in memory so that they can be searched on
 * every keystroke. Loaded on the first search, and again on the first search after the contacts or
 * the string normalizer have changed. There must only be one instance.
 */
internal class ContactIndex(
    private val context: Context,
    private val stringNormalizer: StringNormalizer,
) {
    private class Snapshot(
        val version: Int,
        val normalizerId: String,
        val contacts: Deferred<List<IndexedContact>?>,
    ) {
        /** Contacts that have been built for results already */
        val built = ConcurrentHashMap<Long, Contact>()
    }

    /** Loading must not be cancelled along with the search that started it, on the next keystroke */
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val changes = AtomicInteger()
    private var snapshot: Snapshot? = null

    @Volatile
    private var isObserving = false

    /** The best matches for [query], see [matchContacts], made into contacts by [build]. */
    suspend fun search(query: String, build: suspend (IndexedContact) -> Contact?): List<Contact> {
        val normalizedQuery = stringNormalizer.normalize(query).trim()
        if (normalizedQuery.length < 2) return emptyList()
        val snapshot = current()
        val contacts = snapshot.contacts.await() ?: return emptyList()
        val coroutine = currentCoroutineContext()
        return matchContacts(normalizedQuery, contacts) { coroutine.ensureActive() }.mapNotNull {
            coroutine.ensureActive()
            snapshot.built[it.id]
                ?: build(it)?.also { contact -> snapshot.built[it.id] = contact }
        }
    }

    @Synchronized
    private fun current(): Snapshot {
        val version = changes.get()
        val normalizerId = stringNormalizer.id
        snapshot?.let {
            // A load that is still running is waited for, even if there were changes since
            if (it.normalizerId == normalizerId && (it.version == version || !it.contacts.isCompleted)) {
                return it
            }
        }
        return Snapshot(version, normalizerId, scope.async { load() }).also { snapshot = it }
    }

    private fun load(): List<IndexedContact>? {
        val contacts = try {
            observe()
            readContacts()
        } catch (e: RuntimeException) {
            // SecurityException without the permission
            CrashReporter.logException(e)
            null
        }
        // Don't keep a failure, but try again on the next search
        if (contacts == null) changes.incrementAndGet()
        return contacts
    }

    private fun observe() {
        if (isObserving) return
        context.contentResolver.registerContentObserver(
            ContactsContract.AUTHORITY_URI,
            true,
            object : ContentObserver(null) {
                override fun onChange(selfChange: Boolean) {
                    changes.incrementAndGet()
                }
            },
        )
        isObserving = true
    }

    /** All contacts, read with two queries, or null if the provider doesn't answer. */
    private fun readContacts(): List<IndexedContact>? {
        val contactIds = mutableMapOf<Long, Long>() // by raw contact id
        val names = mutableMapOf<Long, MutableSet<String>>() // by contact id
        context.contentResolver.query(
            ContactsContract.RawContacts.CONTENT_URI,
            arrayOf(
                ContactsContract.RawContacts._ID,
                ContactsContract.RawContacts.CONTACT_ID,
                ContactsContract.RawContacts.DISPLAY_NAME_PRIMARY,
                ContactsContract.RawContacts.DISPLAY_NAME_ALTERNATIVE,
                ContactsContract.RawContacts.PHONETIC_NAME,
            ),
            "${ContactsContract.RawContacts.DELETED} = 0",
            null,
            null,
        )?.use { cursor ->
            while (cursor.moveToNext()) {
                if (cursor.isNull(1)) continue
                val id = cursor.getLong(1)
                contactIds[cursor.getLong(0)] = id
                val contactNames = names.getOrPut(id) { mutableSetOf() }
                for (column in 2..4) {
                    cursor.getStringOrNull(column)?.takeIf { it.isNotBlank() }
                        ?.let { contactNames.add(it) }
                }
            }
        } ?: return null

        val numbers = mutableMapOf<Long, MutableSet<String>>()
        // Contacts without a structured name can't be shown, so they are not searched
        val named = mutableSetOf<Long>()
        context.contentResolver.query(
            ContactsContract.Data.CONTENT_URI,
            arrayOf(
                ContactsContract.Data.RAW_CONTACT_ID,
                ContactsContract.Data.MIMETYPE,
                ContactsContract.Data.DATA1, // the name, nickname or number
            ),
            "${ContactsContract.Data.MIMETYPE} IN (?, ?, ?)",
            arrayOf(
                StructuredName.CONTENT_ITEM_TYPE,
                Nickname.CONTENT_ITEM_TYPE,
                Phone.CONTENT_ITEM_TYPE,
            ),
            null,
        )?.use { cursor ->
            while (cursor.moveToNext()) {
                val id = contactIds[cursor.getLong(0)] ?: continue
                val value = cursor.getStringOrNull(2)?.takeIf { it.isNotBlank() } ?: continue
                when (cursor.getString(1)) {
                    Phone.CONTENT_ITEM_TYPE ->
                        numbers.getOrPut(id) { mutableSetOf() }.add(digitsOf(value))

                    else -> {
                        names.getValue(id).add(value)
                        if (cursor.getString(1) == StructuredName.CONTENT_ITEM_TYPE) named.add(id)
                    }
                }
            }
        } ?: return null

        val rawIds = contactIds.keys.groupBy { contactIds.getValue(it) }
        return named.map { id ->
            val contactNames = names.getValue(id).toList()
            IndexedContact(
                id = id,
                rawIds = rawIds.getValue(id).toSet(),
                names = contactNames,
                normalizedNames = contactNames.map { stringNormalizer.normalize(it) },
                numbers = numbers[id]?.toList().orEmpty(),
            )
        }
    }
}
