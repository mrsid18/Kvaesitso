package de.mm20.launcher2.ui.launcher.pages

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.telecom.TelecomManager
import android.telecom.VideoProfile
import android.telephony.PhoneNumberUtils
import android.telephony.TelephonyManager
import androidx.compose.ui.unit.IntRect
import androidx.core.content.edit
import androidx.core.content.getSystemService
import de.mm20.launcher2.appshortcuts.AppShortcutRepository
import de.mm20.launcher2.search.AppShortcut
import de.mm20.launcher2.search.Application
import de.mm20.launcher2.search.Contact
import de.mm20.launcher2.search.SavableSearchable
import de.mm20.launcher2.services.favorites.FavoritesService
import de.mm20.launcher2.ui.launcher.open
import de.mm20.launcher2.ui.launcher.openOptions
import de.mm20.launcher2.ui.launcher.pages.search.SearchPrefix
import de.mm20.launcher2.ui.launcher.pages.search.mostUsedKeys
import de.mm20.launcher2.ui.launcher.today.DayPart
import java.time.LocalTime
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

/** Launches things from the launcher screens and remembers at which time of day they were used. */
class PageLauncher : KoinComponent {
    private val favoritesService: FavoritesService by inject()
    private val appShortcutRepository: AppShortcutRepository by inject()

    /** At most [limit] shortcuts for [app]; empty if this isn't the default launcher. */
    suspend fun shortcuts(app: Application, limit: Int = 4): List<AppShortcut> = try {
        withTimeoutOrNull(1000) {
            appShortcutRepository.findMany(
                componentName = app.componentName,
                user = app.user,
                manifest = true,
                dynamic = true,
                limit = limit,
            ).first().toList()
        } ?: emptyList()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        emptyList()
    }

    fun launch(context: Context, searchable: SavableSearchable, bounds: IntRect? = null): Boolean {
        if (!searchable.launch(context, openOptions(context))) return false
        reportLaunch(context, searchable, SearchPrefix.Contact.takeIf { searchable is Contact })
        return true
    }

    /** Calls [number] right away if [direct] and permitted, else opens the dialer with it. False if nothing opened. */
    fun call(context: Context, contact: Contact, number: String, direct: Boolean): Boolean {
        val uri = Uri.fromParts("tel", number, null)
        val started = direct && context.open(Intent(Intent.ACTION_CALL, uri)) ||
                context.open(Intent(Intent.ACTION_DIAL, uri))
        if (started) reportLaunch(context, contact, SearchPrefix.Phone)
        return started
    }

    /** Like the above for a number from the call log. [video] asks for a video call. False if nothing opened. */
    fun call(context: Context, number: String, direct: Boolean, video: Boolean = false): Boolean {
        val uri = Uri.fromParts("tel", number, null)
        val call = Intent(Intent.ACTION_CALL, uri).apply {
            if (video) putExtra(TelecomManager.EXTRA_START_CALL_WITH_VIDEO_STATE, VideoProfile.STATE_BIDIRECTIONAL)
        }
        return direct && context.open(call) || context.open(Intent(Intent.ACTION_DIAL, uri))
    }

    fun message(context: Context, contact: Contact, number: String): Boolean {
        val intent = Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", number, null))
        if (!context.open(intent)) return false
        reportLaunch(context, contact, SearchPrefix.Message)
        return true
    }

    /** WhatsApp needs the country code. Numbers saved without one are taken to be from the SIM's country. */
    fun whatsApp(context: Context, contact: Contact, number: String): Boolean {
        val country = context.getSystemService<TelephonyManager>()?.simCountryIso?.ifEmpty { null }
            ?: Locale.getDefault().country
        val international = PhoneNumberUtils.formatNumberToE164(number, country.uppercase(Locale.ROOT)) ?: number
        val uri = Uri.parse("whatsapp://send?phone=" + international.filter { it.isDigit() })
        if (!context.open(Intent(Intent.ACTION_VIEW, uri))) return false
        reportLaunch(context, contact, SearchPrefix.WhatsApp)
        return true
    }

    fun openMaps(context: Context, query: String) {
        context.open(Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode(query))))
    }

    private fun reportLaunch(context: Context, searchable: SavableSearchable, reachedBy: SearchPrefix?) {
        favoritesService.reportLaunch(searchable)
        LaunchUsage.record(context, searchable.key, DayPart.at(LocalTime.now()))
        if (reachedBy != null) LaunchUsage.record(context, searchable.key, reachedBy)
    }
}

/** Launch counts per app and [DayPart], and per contact and the [SearchPrefix] for it. Stays on the device. */
internal object LaunchUsage {
    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences("minimal_usage", Context.MODE_PRIVATE)

    private fun id(key: String, group: Enum<*>) = "${group.name}|$key"

    /** [group] is a [DayPart] or a [SearchPrefix]; their names don't overlap. */
    fun record(context: Context, key: String, group: Enum<*>) {
        val prefs = prefs(context)
        prefs.edit { putInt(id(key, group), prefs.getInt(id(key, group), 0) + 1) }
    }

    /** Keys of the contacts reached most with [prefix], most used first. */
    fun mostUsed(context: Context, prefix: SearchPrefix, limit: Int): List<String> =
        mostUsedKeys(prefs(context).all, prefix, limit)

    fun count(context: Context, key: String, part: DayPart): Int =
        prefs(context).getInt(id(key, part), 0)
}
