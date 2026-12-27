package de.mm20.launcher2.ui.launcher.minimal

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.shareIn
import java.time.LocalDateTime

/** Reached after a few launches. Apps above it come before the phone app. */
private const val STRONG_WEIGHT = 0.1

/** So that opening an app once or twice doesn't put it on home. */
private const val MIN_LAUNCHES = 3

/**
 * The apps to suggest, best first: the much used ones, then [phone], then the others that were
 * launched at least a few times.
 *
 * @param ranked apps by descending weight
 */
internal fun suggestApps(
    ranked: List<String>,
    weights: Map<String, Double>,
    launches: Map<String, Int>,
    phone: String?,
): List<String> {
    val (strong, others) = ranked.partition { (weights[it] ?: 0.0) >= STRONG_WEIGHT }
    return (strong + listOfNotNull(phone) + others.filter { (launches[it] ?: 0) >= MIN_LAUNCHES }).distinct()
}

/** Suggestions change when this does: at 6:00, 12:00 and 18:00. The night belongs to the evening before. */
internal fun refreshPeriod(now: LocalDateTime): String {
    val sinceSix = now.minusHours(6)
    return "${sinceSix.toLocalDate()}/${(sinceSix.hour / 6).coerceAtMost(2)}"
}

// Deliver ordering failures to each collector so badges can still fall back to an empty map.
internal fun <T> Flow<T>.shareHomeOrdering(scope: CoroutineScope): Flow<T> =
    map { Result.success(it) }
        .catch { emit(Result.failure(it)) }
        .shareIn(scope, SharingStarted.WhileSubscribed(replayExpirationMillis = 0), replay = 1)
        .map { it.getOrThrow() }

internal fun canSkipSuggestions(
    previous: List<String>,
    pinned: List<String>,
    eligible: Set<String>,
    size: Int,
    refresh: Boolean,
): Boolean = !refresh && (pinned + previous).filter { it in eligible }.distinct().size >= size

/**
 * Which apps are on home, and where. Pinned apps come first, in the user's order. The rest of the
 * [size] slots are filled with [suggested] apps, then [defaults]. An app that stays keeps its slot,
 * so that muscle memory works; newcomers only take slots that became free.
 *
 * @param previous the last result
 * @param refresh false to keep the apps from [previous] even if better ones are suggested
 */
internal fun arrangeSlots(
    previous: List<String>,
    pinned: List<String>,
    suggested: List<String>,
    defaults: List<String>,
    eligible: Set<String>,
    size: Int,
    refresh: Boolean,
): List<String> {
    val top = pinned.filter { it in eligible }.distinct().take(size)
    // Keep gaps left by hidden or uninstalled apps until we place the newcomers.
    val old = previous.filter { it !in top }
    val wanted = ((if (refresh) emptyList() else old) + suggested + defaults)
        .filter { it !in top && it in eligible }
        .distinct()
        .take(size - top.size)
    val kept = List(wanted.size) { i -> old.getOrNull(i)?.takeIf { it in wanted } }
    val newcomers = (wanted - kept.filterNotNull().toSet()).iterator()
    return top + kept.map { it ?: newcomers.next() }
}

/**
 * How likely each app is right now. [weights] is Kvaesitso's own usage score, between 0 and 1,
 * which favours frequent and recent use. [counts] adds what it doesn't know: the time of day.
 */
internal fun likelihood(weights: List<Double>, counts: List<Int>): List<Double> {
    // With few launches so far, the time of day says little
    val total = counts.sum().coerceAtLeast(10)
    return weights.mapIndexed { i, weight -> weight + counts[i].toDouble() / total }
}
