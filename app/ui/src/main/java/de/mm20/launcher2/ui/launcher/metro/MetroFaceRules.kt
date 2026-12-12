package de.mm20.launcher2.ui.launcher.metro

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

internal data class MetroFace(val number: String? = null, val first: String? = null, val second: String? = null)

internal data class MetroNotificationPreview(
    val key: String,
    val postedAt: Long,
    val title: String?,
    val text: String?,
    val redacted: Boolean,
    val canShowBadge: Boolean,
    val isGroupSummary: Boolean,
    val ongoing: Boolean,
    val media: Boolean,
    val conversationKey: String? = null,
)

internal data class MetroInbox(val count: Int, val latest: List<MetroNotificationPreview>) {
    fun face(formatCount: (Int) -> String): MetroFace {
        val newest = latest.first()
        return MetroFace(formatCount(count), newest.title.visible(!newest.redacted), newest.text.visible(!newest.redacted))
    }
}

internal fun metroInbox(notifications: List<MetroNotificationPreview>): MetroInbox? {
    val eligible = notifications.filter { it.canShowBadge && !it.isGroupSummary && !it.ongoing && !it.media }
        .sortedByDescending { it.postedAt }.distinctBy { it.key }
    if (eligible.isEmpty()) return null
    return MetroInbox(eligible.map { (it.conversationKey != null) to (it.conversationKey ?: it.key) }.distinct().size,
        eligible.take(3))
}

internal data class MetroAppointment(
    val key: String, val title: String, val start: Long, val end: Long, val allDay: Boolean, val utcAllDay: Boolean = true,
) {
    fun startDate(zone: ZoneId): LocalDate =
        Instant.ofEpochMilli(start).atZone(if (allDay && utcAllDay) ZoneOffset.UTC else zone).toLocalDate()
}

internal fun metroUpcoming(events: List<MetroAppointment>, now: Long, zone: ZoneId): List<MetroAppointment> {
    // CalendarContract stores all-day boundaries in UTC, even though the dates are local.
    val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    val utcToday = today.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    val localToday = today.atStartOfDay(zone).toInstant().toEpochMilli()
    return events.filter { if (it.allDay) it.end > (if (it.utcAllDay) utcToday else localToday) else it.start >= now }
        .sortedBy {
            if (!it.allDay) it.start else it.startDate(zone).atStartOfDay(zone).toInstant().toEpochMilli()
        }
}

internal fun metroCalendarFace(
    upcoming: List<MetroAppointment>,
    nextLabel: (String, String) -> String = { title, _ -> title },
    time: (Long) -> String,
): MetroFace? {
    if (upcoming.isEmpty()) return null
    val timed = upcoming.indexOfFirst { !it.allDay }
    val first = upcoming[if (timed < 0) 0 else timed]
    val second = if (timed < 0) upcoming.getOrNull(1) else upcoming.getOrNull(timed + 1)
    return MetroFace(first.start.takeUnless { first.allDay }?.let(time), first.title,
        second?.let { if (it.allDay) it.title else nextLabel(it.title, time(it.start)) })
}

internal data class MetroDayStrip(val startMinute: Int, val endMinute: Int, val events: List<Pair<Int, Int>>) {
    fun fraction(minute: Int) = (minute - startMinute).toFloat() / (endMinute - startMinute)
}

internal fun metroDayStrip(events: List<MetroAppointment>, today: LocalDate, zone: ZoneId): MetroDayStrip {
    val start = today.atStartOfDay(zone).toInstant().toEpochMilli()
    val end = today.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
    fun minute(timestamp: Long): Int = when {
        timestamp <= start -> 0
        timestamp >= end -> 1440
        else -> Instant.ofEpochMilli(timestamp).atZone(zone).let { it.hour * 60 + it.minute }
    }
    val blocks = events.filter { !it.allDay && it.start < end && it.end > start }.map {
        val from = minute(it.start)
        from to minute(it.end).coerceAtLeast(from)
    }
    return MetroDayStrip(minOf(8 * 60, blocks.minOfOrNull { it.first } ?: 480),
        maxOf(18 * 60, blocks.maxOfOrNull { it.second } ?: 1080), blocks)
}

internal data class MetroDueTask(val key: String, val title: String, val due: LocalDate?, val completed: Boolean, val dueAt: Long? = null)

internal fun metroTasks(tasks: List<MetroDueTask>): List<MetroDueTask> = tasks.filterNot { it.completed }
    .sortedWith(compareBy<MetroDueTask, LocalDate?>(nullsLast()) { it.due }.thenBy(nullsLast()) { it.dueAt })

internal fun metroTasksFace(tasks: List<MetroDueTask>, today: LocalDate, formatCount: (Int) -> String): MetroFace? {
    val due = tasks.filter { !it.completed && it.due?.let { date -> date <= today } == true }
    return due.firstOrNull()?.let { MetroFace(formatCount(due.size), it.title) }
}

internal fun metroWeatherFace(current: Double?, high: Double?, temperature: (Double) -> String, highLabel: (String) -> String): MetroFace? =
    current?.takeIf(::validMetroTemperature)?.let {
        MetroFace(temperature(it), high?.takeIf(::validMetroTemperature)?.let { value -> highLabel(temperature(value)) })
    }

internal fun validMetroTemperature(value: Double) = value.isFinite() && value > 0

internal fun metroHourBarFractions(temperatures: List<Double>): List<Float> {
    val low = temperatures.minOrNull() ?: return emptyList()
    val high = temperatures.max()
    return temperatures.map { if (low == high) 0.5f else ((it - low) / (high - low)).toFloat() }
}

internal fun metroMusicFace(title: String?, artist: String?, hasArt: Boolean, state: String?): MetroFace? {
    if (title.isNullOrBlank() && artist.isNullOrBlank() && !hasArt) return null
    return MetroFace(first = title.visible(), second = artist.visible()?.let { if (state == null) it else "$it, $state" } ?: state)
}

private fun String?.visible(allowed: Boolean = true) = this?.takeIf { allowed && it.isNotBlank() }

internal fun metroUnfoldedSlot(origin: TileSlot, sheetRows: Int): TileSlot {
    val height = minOf(sheetRows, 4)
    return TileSlot(0, origin.row.coerceIn(0, sheetRows - height), 4, height)
}

internal fun TileSlot.fullyCovers(other: TileSlot): Boolean =
    column <= other.column && row <= other.row && column + width >= other.column + other.width && bottom >= other.bottom

internal fun metroSheetRows(packedRows: Int) = maxOf(8, packedRows)
