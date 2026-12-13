package de.mm20.launcher2.ui.launcher.minimal

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.telecom.TelecomManager
import android.telecom.VideoProfile
import android.telephony.PhoneNumberUtils
import android.telephony.TelephonyManager
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.ui.unit.IntRect
import androidx.core.app.ActivityOptionsCompat
import androidx.core.content.edit
import androidx.core.content.getSystemService
import de.mm20.launcher2.ktx.tryStartActivity
import de.mm20.launcher2.search.Contact
import de.mm20.launcher2.search.SavableSearchable
import de.mm20.launcher2.services.favorites.FavoritesService
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import java.time.LocalTime
import java.util.Locale

/** Launches things from the Minimal screens and remembers at which time of day they were used. */
class MinimalLauncher : KoinComponent {
    private val favoritesService: FavoritesService by inject()

    fun launch(context: Context, searchable: SavableSearchable, bounds: IntRect? = null): Boolean {
        val view = (context as? AppCompatActivity)?.window?.decorView
        val options = if (bounds != null && view != null) {
            ActivityOptionsCompat.makeScaleUpAnimation(
                view, bounds.left, bounds.top, bounds.width, bounds.height,
            )
        } else {
            ActivityOptionsCompat.makeBasic()
        }
        if (!searchable.launch(context, options.toBundle())) return false
        reportLaunch(context, searchable, SearchPrefix.Contact.takeIf { searchable is Contact })
        return true
    }

    /** Calls [number] right away if [direct] and permitted, else opens the dialer with it. */
    fun call(context: Context, contact: Contact, number: String, direct: Boolean) {
        val uri = Uri.fromParts("tel", number, null)
        val started = direct && context.tryStartActivity(Intent(Intent.ACTION_CALL, uri)) ||
                context.tryStartActivity(Intent(Intent.ACTION_DIAL, uri))
        if (started) reportLaunch(context, contact, SearchPrefix.Phone)
    }

    /** Like the above for a number from the call log. [video] asks for a video call. False if nothing opened. */
    fun call(context: Context, number: String, direct: Boolean, video: Boolean = false): Boolean {
        val uri = Uri.fromParts("tel", number, null)
        val call = Intent(Intent.ACTION_CALL, uri).apply {
            if (video) putExtra(TelecomManager.EXTRA_START_CALL_WITH_VIDEO_STATE, VideoProfile.STATE_BIDIRECTIONAL)
        }
        return direct && context.tryStartActivity(call) || context.tryStartActivity(Intent(Intent.ACTION_DIAL, uri))
    }

    fun message(context: Context, contact: Contact, number: String) {
        val intent = Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", number, null))
        if (context.tryStartActivity(intent)) reportLaunch(context, contact, SearchPrefix.Message)
    }

    /** WhatsApp needs the country code. Numbers saved without one are taken to be from the SIM's country. */
    fun whatsApp(context: Context, contact: Contact, number: String) {
        val country = context.getSystemService<TelephonyManager>()?.simCountryIso?.ifEmpty { null }
            ?: Locale.getDefault().country
        val international = PhoneNumberUtils.formatNumberToE164(number, country.uppercase(Locale.ROOT)) ?: number
        val uri = Uri.parse("whatsapp://send?phone=" + international.filter { it.isDigit() })
        if (context.tryStartActivity(Intent(Intent.ACTION_VIEW, uri))) reportLaunch(context, contact, SearchPrefix.WhatsApp)
    }

    fun openMaps(context: Context, query: String) {
        context.tryStartActivity(Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode(query))))
    }

    private fun reportLaunch(context: Context, searchable: SavableSearchable, reachedBy: SearchPrefix?) {
        favoritesService.reportLaunch(searchable)
        MinimalUsage.record(context, searchable.key, DayPart.at(LocalTime.now()))
        if (reachedBy != null) MinimalUsage.record(context, searchable.key, reachedBy)
    }
}

/** Launch counts per app and [DayPart], and per contact and the [SearchPrefix] for it. Stays on the device. */
internal object MinimalUsage {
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
