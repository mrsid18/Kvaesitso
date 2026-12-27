package de.mm20.launcher2.ui.launcher

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.core.app.ActivityOptionsCompat
import de.mm20.launcher2.ktx.tryStartActivity
import de.mm20.launcher2.ui.R

/** How everything opens from the Minimal screens. */
internal fun openOptions(context: Context): Bundle? =
    ActivityOptionsCompat.makeCustomAnimation(context, R.anim.minimal_open_enter, R.anim.minimal_open_exit).toBundle()

/** Starts [intent] with the animation of the Minimal screens. False if nothing can open it. */
internal fun Context.open(intent: Intent): Boolean = tryStartActivity(intent, openOptions(this))
