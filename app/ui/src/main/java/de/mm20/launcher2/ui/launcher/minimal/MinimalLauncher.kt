package de.mm20.launcher2.ui.launcher.minimal

import android.content.Context
import android.content.Intent
import android.net.Uri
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
        reportLaunch(context, searchable)
        return true
    }

    /** Calls [number] right away if [direct] and permitted, else opens the dialer with it. */
    fun call(context: Context, contact: Contact, number: String, direct: Boolean) {
        val uri = Uri.fromParts("tel", number, null)
        val started = direct && context.tryStartActivity(Intent(Intent.ACTION_CALL, uri)) ||
                context.tryStartActivity(Intent(Intent.ACTION_DIAL, uri))
        if (started) reportLaunch(context, contact)
    }

    fun message(context: Context, contact: Contact, number: String) {
        val intent = Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", number, null))
        if (context.tryStartActivity(intent)) reportLaunch(context, contact)
    }

    /** WhatsApp needs the country code. Numbers saved without one are taken to be from the SIM's country. */
    fun whatsApp(context: Context, contact: Contact, number: String) {
        val country = context.getSystemService<TelephonyManager>()?.simCountryIso?.ifEmpty { null }
            ?: Locale.getDefault().country
        val international = PhoneNumberUtils.formatNumberToE164(number, country.uppercase(Locale.ROOT)) ?: number
        val uri = Uri.parse("whatsapp://send?phone=" + international.filter { it.isDigit() })
        if (context.tryStartActivity(Intent(Intent.ACTION_VIEW, uri))) reportLaunch(context, contact)
    }

    fun openMaps(context: Context, query: String) {
        context.tryStartActivity(Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode(query))))
    }

    private fun reportLaunch(context: Context, searchable: SavableSearchable) {
        favoritesService.reportLaunch(searchable)
        MinimalUsage.record(context, searchable.key, DayPart.at(LocalTime.now()))
    }
}

/** Launch counts per app and [DayPart]. Stays on the device. */
internal object MinimalUsage {
    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences("minimal_usage", Context.MODE_PRIVATE)

    private fun id(key: String, part: DayPart) = "${part.name}|$key"

    fun record(context: Context, key: String, part: DayPart) {
        val prefs = prefs(context)
        prefs.edit { putInt(id(key, part), prefs.getInt(id(key, part), 0) + 1) }
    }

    fun count(context: Context, key: String, part: DayPart): Int =
        prefs(context).getInt(id(key, part), 0)
}
