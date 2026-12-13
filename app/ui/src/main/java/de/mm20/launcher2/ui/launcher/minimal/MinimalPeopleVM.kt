package de.mm20.launcher2.ui.launcher.minimal

import android.app.PendingIntent
import android.app.Person
import android.content.Context
import android.content.Intent
import android.database.ContentObserver
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.CallLog
import android.provider.ContactsContract
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.ContactsContract.PhoneLookup
import android.telephony.PhoneNumberUtils
import android.text.format.DateFormat
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.NotificationCompat
import androidx.core.content.edit
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.mm20.launcher2.ktx.isAtLeastApiLevel
import de.mm20.launcher2.ktx.sendWithBackgroundPermission
import de.mm20.launcher2.ktx.tryStartActivity
import de.mm20.launcher2.notifications.Notification
import de.mm20.launcher2.notifications.NotificationRepository
import de.mm20.launcher2.permissions.PermissionGroup
import de.mm20.launcher2.permissions.PermissionsManager
import de.mm20.launcher2.ui.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.flow.stateIn
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.time.Duration.Companion.milliseconds

/**
 * Data for the People page: who to call or answer, from the call log and from messaging notifications.
 * Names and numbers are never logged.
 */
@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
class MinimalPeopleVM : ViewModel(), KoinComponent {
    private val context: Context by inject()
    private val permissionsManager: PermissionsManager by inject()
    private val notificationRepository: NotificationRepository by inject()
    private val launcher = MinimalLauncher()

    private val prefs by lazy { context.getSharedPreferences("minimal_people", Context.MODE_PRIVATE) }

    /** Notifications to open for a name (see [normalizeName]), as of the latest read. */
    @Volatile
    private var chatNotifications: Map<String, Notification> = emptyMap()

    // ---- Call log ----

    /** Emits once, then whenever the call log changes. */
    private fun callLogChanges(): Flow<Unit> = callbackFlow {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                trySend(Unit)
            }
        }
        try {
            context.contentResolver.registerContentObserver(CallLog.Calls.CONTENT_URI, true, observer)
        } catch (e: SecurityException) {
            // No access: the permission flow restarts this
        }
        trySend(Unit)
        awaitClose { context.contentResolver.unregisterContentObserver(observer) }
    }.conflate()

    /** The newest rows only; older calls don't matter for six rows and today's sentence. */
    private fun readCallLog(contacts: Boolean): List<CallEntry> {
        val names = HashMap<String, String?>()
        val result = mutableListOf<CallEntry>()
        try {
            val uri = CallLog.Calls.CONTENT_URI.buildUpon().appendQueryParameter("limit", CALL_LOG_ROWS.toString()).build()
            context.contentResolver.query(
                uri,
                arrayOf(CallLog.Calls.NUMBER, CallLog.Calls.TYPE, CallLog.Calls.DATE, CallLog.Calls.CACHED_NAME),
                null, null, "${CallLog.Calls.DATE} DESC",
            )?.use { cursor ->
                while (cursor.moveToNext() && result.size < CALL_LOG_ROWS) {
                    val number = cursor.getString(0)?.takeIf { it.isNotBlank() } ?: continue
                    val kind = callKindOf(cursor.getInt(1)) ?: continue
                    val key = numberKey(number)
                    // One lookup per number, also for those without a name
                    if (key !in names) {
                        names[key] = (if (contacts) lookupName(number) else null)
                            ?: cursor.getString(3)?.takeIf { it.isNotBlank() }
                    }
                    val name = names[key]
                    result += CallEntry(number, name, cursor.getLong(2), kind)
                }
            }
        } catch (e: SecurityException) {
            return emptyList()
        } catch (e: RuntimeException) {
            // A provider that is missing or misbehaving is no reason to crash the launcher
        }
        return result
    }

    private fun lookupName(number: String): String? = try {
        context.contentResolver.query(
            Uri.withAppendedPath(PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number)),
            arrayOf(PhoneLookup.DISPLAY_NAME), null, null, null,
        )?.use { if (it.moveToFirst()) it.getString(0)?.takeIf { name -> name.isNotBlank() } else null }
    } catch (e: RuntimeException) {
        null
    }

    private val callLog: Flow<List<CallEntry>> = combine(
        permissionsManager.hasPermission(PermissionGroup.CallLog),
        permissionsManager.hasPermission(PermissionGroup.Contacts),
    ) { log, contacts -> log to contacts }.flatMapLatest { (log, contacts) ->
        if (!log) flowOf(emptyList())
        else callLogChanges().debounce(200.milliseconds).map { readCallLog(contacts) }
    }.catch { emit(emptyList()) }.flowOn(Dispatchers.IO)

    // ---- Messages ----

    /** The number of the one contact with exactly this name. Null if there is none, or more than one. */
    private fun numberOf(name: String): String? {
        try {
            context.contentResolver.query(
                Phone.CONTENT_URI,
                arrayOf(Phone.NUMBER, Phone.CONTACT_ID),
                "${Phone.DISPLAY_NAME} = ?", arrayOf(name),
                "${Phone.IS_SUPER_PRIMARY} DESC",
            )?.use { cursor ->
                if (!cursor.moveToFirst()) return null
                val id = cursor.getLong(1)
                val number = cursor.getString(0)
                // Better no number than the wrong person's
                while (cursor.moveToNext()) if (cursor.getLong(1) != id) return null
                return number?.takeIf { it.isNotBlank() }
            }
        } catch (e: RuntimeException) {
            // No access, or no provider
        }
        return null
    }

    @Suppress("DEPRECATION")
    private fun messagesOf(extras: Bundle): List<ChatMessage> {
        val selfName = extras.getCharSequence(NotificationCompat.EXTRA_SELF_DISPLAY_NAME)?.toString()?.trim()
        val selfKey = if (isAtLeastApiLevel(28)) {
            (extras.getParcelable<android.os.Parcelable>(android.app.Notification.EXTRA_MESSAGING_PERSON) as? Person)?.key
        } else null
        return extras.getParcelableArray(NotificationCompat.EXTRA_MESSAGES).orEmpty().mapNotNull { it as? Bundle }.map { b ->
            val person = if (isAtLeastApiLevel(28)) b.getParcelable<android.os.Parcelable>("sender_person") as? Person else null
            val name = (person?.name ?: b.getCharSequence("sender"))?.toString()?.trim()?.takeIf { it.isNotEmpty() }
            val key = person?.key
            // Messages without a sender are the user's own
            val mine = name == null ||
                    (key != null && key == selfKey) ||
                    (key == null && selfName != null && name.equals(selfName, ignoreCase = true))
            ChatMessage(name, mine, b.getLong("time"))
        }
    }

    /** One-to-one conversations with something unanswered. Without a category on the model, only MessagingStyle counts. */
    private val chats: Flow<List<Conversation>> = combine(
        notificationRepository.notifications,
        permissionsManager.hasPermission(PermissionGroup.Contacts),
    ) { notifications, contacts ->
        val found = notifications.filter { it.packageName != context.packageName && !it.isGroupSummary }
            .mapNotNull { n ->
                val extras = n.extras
                if (extras.getString(NotificationCompat.EXTRA_TEMPLATE)?.endsWith("MessagingStyle") != true) return@mapNotNull null
                val chat = conversationOf(
                    key = n.key,
                    messages = messagesOf(extras),
                    isGroup = extras.getBoolean(NotificationCompat.EXTRA_IS_GROUP_CONVERSATION),
                    number = { if (contacts) numberOf(it) else null },
                )
                chat?.let { it to n }
            }
        chatNotifications = found.sortedBy { it.second.postTime }.associate { (chat, n) -> normalizeName(chat.sender) to n }
        found.map { it.first }
    }.catch { emit(emptyList()) }.flowOn(Dispatchers.Default)

    // ---- Lists and sentences ----

    private class Snapshot(
        val people: List<MinimalPerson>,
        val calls: List<MinimalPerson>,
        val peopleBrief: List<BriefPart>,
        val callsBrief: List<BriefPart>,
    )

    private fun parts(brief: PeopleBrief) = brief.parts.map { part ->
        val person = part.tap?.let { brief.people.getOrNull(it) }
        BriefPart(part.text, person?.let { { c: Context -> call(c, it) } })
    }

    private val snapshot = combine(callLog, chats) { log, chats ->
        val now = ZonedDateTime.now()
        // Resolved per read, so that a language change applies without a restart
        val strings = ResourcePeopleStrings(localizedContext(), DateFormat.is24HourFormat(context))
        val people = peopleList(log, chats, now, strings)
        val missed = missedToday(log, now)
        Snapshot(
            people = people,
            calls = callsList(log, now, strings),
            peopleBrief = parts(peopleBrief(people, missed, now, strings)),
            callsBrief = parts(callsBrief(missed, now, strings)),
        )
    }.flowOn(Dispatchers.Default).shareIn(viewModelScope, SharingStarted.WhileSubscribed(5000), replay = 1)

    /** Up to six people, null while loading. */
    val people: StateFlow<List<MinimalPerson>?> = snapshot.map { it.people }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    /** The last six callers, null while loading. */
    val calls: StateFlow<List<MinimalPerson>?> = snapshot.map { it.calls }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val peopleBrief: StateFlow<List<BriefPart>> = snapshot.map { it.peopleBrief }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val callsBrief: StateFlow<List<BriefPart>> = snapshot.map { it.callsBrief }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // ---- Permissions ----

    /** What the page needs most and lacks: the call log, then contacts for names, then notifications for messages. */
    val missingPermission: StateFlow<PermissionGroup?> = combine(
        permissionsManager.hasPermission(PermissionGroup.CallLog),
        permissionsManager.hasPermission(PermissionGroup.Contacts),
        permissionsManager.hasPermission(PermissionGroup.Notifications),
    ) { log, contacts, notifications ->
        when {
            !log -> PermissionGroup.CallLog
            !contacts -> PermissionGroup.Contacts
            !notifications -> PermissionGroup.Notifications
            else -> null
        }
    }.distinctUntilChanged().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    fun requestPermission(activity: AppCompatActivity, group: PermissionGroup) {
        permissionsManager.requestPermission(activity, group)
    }

    // ---- Actions ----

    /** Services and emergency services are only ever dialled by the dialer. */
    @Suppress("DEPRECATION")
    private fun isEmergency(number: String) = try {
        PhoneNumberUtils.isEmergencyNumber(number)
    } catch (e: RuntimeException) {
        false
    }

    private fun dial(context: Context, person: MinimalPerson, video: Boolean) {
        val number = person.number ?: run {
            openChat(context, person)
            return
        }
        val emergency = isEmergency(number)
        // The first tap without the permission asks for it; a dialog over the dialer would be lost
        if (!emergency && context is AppCompatActivity && !prefs.getBoolean(ASKED_CALL, false) &&
            !permissionsManager.checkPermissionOnce(PermissionGroup.Call)
        ) {
            prefs.edit { putBoolean(ASKED_CALL, true) }
            permissionsManager.requestPermission(context, PermissionGroup.Call)
            return
        }
        launcher.call(context, number, direct = !emergency, video = video)
    }

    /** Calls right away if permitted, else opens the dialer. Without a number, opens the conversation. */
    fun call(context: Context, person: MinimalPerson) = dial(context, person, video = false)

    fun videoCall(context: Context, person: MinimalPerson) = dial(context, person, video = true)

    /** The conversation the notification belongs to; false if there is none to open. */
    private fun openChat(context: Context, person: MinimalPerson): Boolean {
        val intent = chatNotifications[normalizeName(person.name)]?.contentIntent ?: return false
        return try {
            intent.sendWithBackgroundPermission(context)
            true
        } catch (e: PendingIntent.CanceledException) {
            false // The app withdrew it
        }
    }

    /** The app's own conversation if its notification is still there, else the SMS app. */
    fun message(context: Context, person: MinimalPerson) {
        if (openChat(context, person)) return
        val number = person.number ?: return
        context.tryStartActivity(Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", number, null)))
    }

    fun openCallHistory(context: Context) {
        context.tryStartActivity(Intent(Intent.ACTION_VIEW).setType(CallLog.Calls.CONTENT_TYPE)) ||
                context.tryStartActivity(Intent(Intent.ACTION_DIAL))
    }

    fun openContacts(context: Context) {
        context.tryStartActivity(Intent(Intent.ACTION_VIEW, ContactsContract.Contacts.CONTENT_URI)) ||
                context.tryStartActivity(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CONTACTS))
    }

    fun openKeypad(context: Context) {
        context.tryStartActivity(Intent(Intent.ACTION_DIAL))
    }

    // ---- Words ----

    private fun localizedContext(): Context {
        val config = android.content.res.Configuration(context.resources.configuration).apply { setLocale(Locale.getDefault()) }
        return context.createConfigurationContext(config)
    }

    private class ResourcePeopleStrings(context: Context, private val is24Hour: Boolean) : PeopleStrings {
        private val res = context.resources
        private val locale = Locale.getDefault()
        private fun pattern(skeleton: String) = DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, skeleton), locale)

        // Like the home clock: the locale's best pattern, lowercase am/pm
        override fun time(time: LocalTime): String {
            val text = pattern(if (is24Hour) "Hm" else "hma").format(time)
            return if (is24Hour) text else text.lowercase(locale)
        }

        override fun weekday(date: LocalDate): String = pattern("EEE").format(date)
        override fun date(date: LocalDate): String = pattern("MMMd").format(date)
        override fun unread(count: Int): String = res.getQuantityString(R.plurals.minimal_person_new, count, count)
        override fun number(number: String): String =
            PhoneNumberUtils.formatNumber(number, locale.country.ifEmpty { "US" }) ?: number

        // Not formatted, so that the placeholders stay for sentence()
        override val waiting: String = res.getString(R.string.minimal_person_waiting)
        override val missed: String = res.getString(R.string.minimal_person_missed)
        override val missedOne: String = res.getString(R.string.minimal_calls_missed_one)
        override val missedTwo: String = res.getString(R.string.minimal_calls_missed_two)
        override val quietPeople: String = res.getString(R.string.minimal_people_quiet)
        override val quietCalls: String = res.getString(R.string.minimal_calls_quiet)
    }

    private companion object {
        const val CALL_LOG_ROWS = 200
        const val ASKED_CALL = "asked_call"
    }
}
