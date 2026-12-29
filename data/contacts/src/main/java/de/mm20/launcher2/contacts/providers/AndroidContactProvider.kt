package de.mm20.launcher2.contacts.providers

import android.content.ContentUris
import android.content.Context
import android.os.Build
import android.provider.ContactsContract
import android.telephony.PhoneNumberUtils
import androidx.core.database.getLongOrNull
import androidx.core.database.getStringOrNull
import de.mm20.launcher2.crashreporter.CrashReporter
import de.mm20.launcher2.ktx.distinctByEquality
import de.mm20.launcher2.search.Contact
import de.mm20.launcher2.search.contact.ContactInfoType
import de.mm20.launcher2.search.contact.CustomContactAction
import de.mm20.launcher2.search.contact.EmailAddress
import de.mm20.launcher2.search.contact.PhoneNumber
import de.mm20.launcher2.search.contact.PostalAddress
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * A contact provider that uses the Android ContactsContract API to search for contacts.
 */
internal class AndroidContactProvider(
    private val context: Context,
    private val index: ContactIndex,
) : ContactProvider {
    override suspend fun search(
        query: String,
        allowNetwork: Boolean
    ): List<Contact> = withContext(Dispatchers.IO) {
        try {
            index.search(query) { entry ->
                getWithRawIds(entry.id, entry.rawIds)?.let { contact ->
                    contact.copy(otherNames = entry.names.filter { it != contact.name })
                }
            }
        } catch (e: SecurityException) {
            // The permission can be revoked at any time
            CrashReporter.logException(e)
            emptyList()
        }
    }

    /**
     * Combine the given raw contact ids into a single contact.
     */
    private suspend fun getWithRawIds(id: Long, rawIds: Set<Long>): AndroidContact? =
        withContext(Dispatchers.IO) {
            val s = "${ContactsContract.Data.RAW_CONTACT_ID} IN (${rawIds.joinToString(", ")})"
            val dataCursor = context.contentResolver.query(
                ContactsContract.Data.CONTENT_URI,
                null, s, null, null
            ) ?: return@withContext null
            var firstName: String? = null
            var lastName: String? = null
            var displayName: String? = null
            val phoneNumbers = mutableListOf<PhoneNumber>()
            val emailAddresses = mutableListOf<EmailAddress>()
            val postalAddresses = mutableListOf<PostalAddress>()
            val customActions = mutableListOf<CustomContactAction>()

            val mimeTypeColumn = dataCursor.getColumnIndex(ContactsContract.Data.MIMETYPE)
            val typeColumn =
                dataCursor.getColumnIndex(ContactsContract.CommonDataKinds.Contactables.TYPE)
            val emailAddressColumn =
                dataCursor.getColumnIndex(ContactsContract.CommonDataKinds.Email.ADDRESS)
            val numberColumn =
                dataCursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
            val addressColumn =
                dataCursor.getColumnIndex(ContactsContract.CommonDataKinds.StructuredPostal.FORMATTED_ADDRESS)
            val displayNameColumn =
                dataCursor.getColumnIndex(ContactsContract.CommonDataKinds.StructuredName.DISPLAY_NAME)
            val givenNameColumn =
                dataCursor.getColumnIndex(ContactsContract.CommonDataKinds.StructuredName.GIVEN_NAME)
            val familyNameColumn =
                dataCursor.getColumnIndex(ContactsContract.CommonDataKinds.StructuredName.FAMILY_NAME)
            val accountTypeColumn =
                dataCursor.getColumnIndex(ContactsContract.Data.ACCOUNT_TYPE_AND_DATA_SET)

            val data3Column = dataCursor.getColumnIndex(ContactsContract.Data.DATA3)
            val idColumn = dataCursor.getColumnIndex(ContactsContract.Data._ID)
            loop@ while (dataCursor.moveToNext()) {
                when (dataCursor.getStringOrNull(mimeTypeColumn)) {
                    ContactsContract.CommonDataKinds.Email.CONTENT_ITEM_TYPE ->
                        dataCursor.getStringOrNull(emailAddressColumn)?.let {
                            emailAddresses += EmailAddress(
                                it,
                                when (dataCursor.getInt(typeColumn)) {
                                    ContactsContract.CommonDataKinds.Email.TYPE_HOME -> ContactInfoType.Home
                                    ContactsContract.CommonDataKinds.Email.TYPE_WORK -> ContactInfoType.Work
                                    ContactsContract.CommonDataKinds.Email.TYPE_MOBILE -> ContactInfoType.Mobile
                                    else -> ContactInfoType.Other
                                }
                            )
                        }

                    ContactsContract.CommonDataKinds.Phone.CONTENT_ITEM_TYPE ->
                        dataCursor.getStringOrNull(numberColumn)?.let { phone ->
                            phoneNumbers += PhoneNumber(
                                phone,
                                when (dataCursor.getInt(typeColumn)) {
                                    ContactsContract.CommonDataKinds.Phone.TYPE_HOME -> ContactInfoType.Home
                                    ContactsContract.CommonDataKinds.Phone.TYPE_WORK -> ContactInfoType.Work
                                    ContactsContract.CommonDataKinds.Phone.TYPE_MOBILE -> ContactInfoType.Mobile
                                    else -> ContactInfoType.Other
                                }
                            )
                        }

                    ContactsContract.CommonDataKinds.StructuredPostal.CONTENT_ITEM_TYPE ->
                        dataCursor.getStringOrNull(addressColumn)?.let {
                            postalAddresses += PostalAddress(
                                it,
                                when (dataCursor.getInt(typeColumn)) {
                                    ContactsContract.CommonDataKinds.StructuredPostal.TYPE_HOME -> ContactInfoType.Home
                                    ContactsContract.CommonDataKinds.StructuredPostal.TYPE_WORK -> ContactInfoType.Work
                                    else -> ContactInfoType.Other
                                }
                            )
                        }

                    ContactsContract.CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE -> {
                        firstName = dataCursor.getStringOrNull(givenNameColumn)
                        lastName = dataCursor.getStringOrNull(familyNameColumn)
                        displayName = dataCursor.getStringOrNull(displayNameColumn)
                    }

                    else -> {
                        customActions += CustomContactAction(
                            label = dataCursor.getStringOrNull(data3Column) ?: continue,
                            packageName = dataCursor.getStringOrNull(accountTypeColumn) ?: continue,
                            mimeType = dataCursor.getStringOrNull(mimeTypeColumn) ?: continue,
                            uri = ContentUris.withAppendedId(
                                ContactsContract.Data.CONTENT_URI,
                                dataCursor.getLongOrNull(idColumn) ?: continue
                            ),
                        )
                    }
                }
            }
            dataCursor.close()

            val lookupKeyCursor = context.contentResolver.query(
                ContactsContract.Contacts.CONTENT_URI,
                arrayOf(ContactsContract.Contacts.LOOKUP_KEY),
                "${ContactsContract.Contacts._ID} = ?",
                arrayOf(id.toString()),
                null
            ) ?: return@withContext null
            var lookUpKey = ""
            if (lookupKeyCursor.moveToNext()) {
                lookUpKey = lookupKeyCursor.getString(0)
            }
            lookupKeyCursor.close()

            val defaultCountryIso = context.resources.configuration.locales[0].country

            return@withContext AndroidContact(
                id = id,
                name = displayName
                    ?: listOfNotNull(firstName, lastName).joinToString(" ")
                        .takeIf { it.isNotBlank() }
                    ?: return@withContext null,
                phoneNumbers = phoneNumbers.sortedByDescending {
                    it.number.count { !PhoneNumberUtils.isReallyDialable(it) }
                }.map {
                    val formattedNumber =
                        PhoneNumberUtils.formatNumber(it.number, defaultCountryIso)
                            ?: return@map it
                    it.copy(number = formattedNumber)
                }.distinctByEquality { a, b ->
                    if (Build.VERSION.SDK_INT < 31) {
                        PhoneNumberUtils.compare(context, a.number, b.number)
                    } else {
                        PhoneNumberUtils.areSamePhoneNumber(a.number, b.number, defaultCountryIso)
                    }
                },
                emailAddresses = emailAddresses.distinct(),
                postalAddresses = postalAddresses.distinct(),
                customActions = customActions.distinct(),
                lookupKey = lookUpKey
            )
        }

    /**
     * Get a contact by its id, or null if it doesn't exist.
     */
    suspend fun get(id: Long): Contact? = withContext(Dispatchers.IO) {
        val rawContactsCursor = context.contentResolver.query(
            ContactsContract.RawContacts.CONTENT_URI,
            arrayOf(ContactsContract.RawContacts._ID),
            "${ContactsContract.RawContacts.CONTACT_ID} = ?",
            arrayOf(id.toString()),
            null
        )
        if (rawContactsCursor == null) {
            return@withContext null
        }
        val rawContacts = mutableSetOf<Long>()
        while (rawContactsCursor.moveToNext()) {
            rawContacts.add(rawContactsCursor.getLong(0))
        }
        rawContactsCursor.close()
        if (rawContacts.isEmpty()) {
            return@withContext null
        }
        return@withContext getWithRawIds(id, rawContacts)
    }
}