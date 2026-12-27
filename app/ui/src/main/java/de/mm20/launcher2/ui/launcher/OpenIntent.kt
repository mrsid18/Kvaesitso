package de.mm20.launcher2.ui.launcher

import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.provider.CalendarContract
import androidx.core.app.ActivityOptionsCompat
import de.mm20.launcher2.ktx.tryStartActivity
import de.mm20.launcher2.ui.R

/** How everything opens from the Minimal screens. */
internal fun openOptions(context: Context): Bundle? =
    ActivityOptionsCompat.makeCustomAnimation(context, R.anim.minimal_open_enter, R.anim.minimal_open_exit).toBundle()

/** Starts [intent] with the animation of the Minimal screens. False if nothing can open it. */
internal fun Context.open(intent: Intent): Boolean = tryStartActivity(intent, openOptions(this))

/** Opens the calendar at the time [millis]. */
internal fun Context.openCalendarAt(millis: Long) {
    val uri = CalendarContract.CONTENT_URI.buildUpon().appendPath("time")
        .also { ContentUris.appendId(it, millis) }.build()
    open(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}
