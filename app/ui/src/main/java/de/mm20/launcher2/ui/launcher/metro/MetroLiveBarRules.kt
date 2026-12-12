package de.mm20.launcher2.ui.launcher.metro

import java.util.Locale

internal data class MetroRunningNotification(
    val key: String,
    val postedAt: Long,
    val ongoing: Boolean,
    val groupSummary: Boolean = false,
    val media: Boolean = false,
    val redacted: Boolean = false,
    val progress: Int? = null,
    val progressMax: Int? = null,
    val indeterminate: Boolean = false,
    val chronometerAt: Long? = null,
    val countsDown: Boolean = false,
)

internal data class MetroChronometer(val base: Long, val countsDown: Boolean) {
    fun millisAt(wallMillis: Long): Long = if (countsDown) {
        (base - wallMillis).coerceAtLeast(0L)
    } else {
        (wallMillis - base).coerceAtLeast(0L)
    }
}

internal sealed interface MetroRunningItem {
    data class Notification(
        val key: String,
        val postedAt: Long,
        val fraction: Float?,
        val indeterminate: Boolean,
        val chronometer: MetroChronometer?,
    ) : MetroRunningItem {
        fun hasFinished(wallMillis: Long): Boolean = chronometer?.let { it.countsDown && wallMillis >= it.base } == true
    }

    data object Media : MetroRunningItem
}

internal fun selectMetroRunningItems(
    notifications: List<MetroRunningNotification>,
    playingMedia: Boolean,
): List<MetroRunningItem> =
    notifications.mapNotNull { item ->
        if (!item.ongoing || item.groupSummary || item.media || item.redacted) return@mapNotNull null
        val maximum = item.progressMax?.takeIf { it > 0 }
        val progress = item.progress?.takeIf { it >= 0 }
        val fraction = if (!item.indeterminate && maximum != null && progress != null) {
            if (progress >= maximum) return@mapNotNull null
            progress.toFloat() / maximum
        } else null
        val chronometer = item.chronometerAt?.takeIf { it > 0L }?.let { MetroChronometer(it, item.countsDown) }
        if (fraction == null && !item.indeterminate && chronometer == null) return@mapNotNull null
        MetroRunningItem.Notification(item.key, item.postedAt, fraction, item.indeterminate, chronometer)
    }.sortedWith(
        compareBy<MetroRunningItem.Notification> { it.chronometer?.countsDown != true }
            .thenBy { it.chronometer?.takeIf(MetroChronometer::countsDown)?.base ?: 0L }
            .thenByDescending { it.postedAt }
            .thenBy { it.key },
    ).let { if (playingMedia) it + MetroRunningItem.Media else it }

internal fun visibleMetroRunningItems(items: List<MetroRunningItem>, wallMillis: Long, mediaFinished: Boolean = false): List<MetroRunningItem> =
    items.filterNot { if (it is MetroRunningItem.Notification) it.hasFinished(wallMillis) else mediaFinished }

internal fun formatMetroRunningTime(millis: Long, locale: Locale, roundUp: Boolean = false): String {
    val positive = millis.coerceAtLeast(0L)
    val seconds = positive / 1000 + if (roundUp && positive % 1000 != 0L) 1 else 0
    val minutes = seconds / 60
    return if (minutes >= 60) String.format(locale, "%d:%02d:%02d", minutes / 60, minutes % 60, seconds % 60)
    else String.format(locale, "%d:%02d", minutes, seconds % 60)
}
