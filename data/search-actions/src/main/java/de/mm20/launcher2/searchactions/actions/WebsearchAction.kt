package de.mm20.launcher2.searchactions.actions

import android.app.SearchManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import de.mm20.launcher2.ktx.tryStartActivity

data class WebsearchAction(
    override val label: String,
    val query: String,
    /** Search with Sift; the system's web search is used if it isn't installed. */
    val withSift: Boolean = false,
): SearchAction {
    override val icon: SearchActionIcon = SearchActionIcon.WebSearch
    override val iconColor: Int = 0
    override val customIcon: String? = null

    override fun start(context: Context) {
        if (withSift) {
            // Only ever sent to Sift, not to another app that takes these links
            val sift = Intent(Intent.ACTION_VIEW, Uri.parse("sift://search?q=" + Uri.encode(query)))
                .setPackage(SIFT_PACKAGE)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (context.tryStartActivity(sift)) return
        }
        val intent = Intent(Intent.ACTION_WEB_SEARCH).apply {
            putExtra(SearchManager.QUERY, query)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        context.tryStartActivity(intent)
    }

    companion object {
        const val SIFT_PACKAGE = "dev.sift.app"
    }
}
