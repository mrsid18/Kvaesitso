package de.mm20.launcher2.searchable

import de.mm20.launcher2.database.entities.SavedSearchableEntity

/**
 * The rows to write to add the app usage in [backup] to [current]. Takes the higher value of each,
 * so importing twice changes nothing. Pins and visibility stay as they are here, and apps that were
 * hidden in the backup are left out, so that their usage doesn't bring them up.
 */
internal fun mergeAppRanking(
    current: List<SavedSearchableEntity>,
    backup: List<SavedSearchableEntity>,
): List<SavedSearchableEntity> {
    val byKey = current.associateBy { it.key }
    return backup
        .filter { it.type == "app" && it.visibility == VisibilityLevel.Default.value }
        .map { theirs ->
            val ours = byKey[theirs.key] ?: return@map theirs.copy(pinPosition = 0)
            ours.copy(
                launchCount = maxOf(ours.launchCount, theirs.launchCount),
                weight = maxOf(ours.weight, theirs.weight),
            )
        }
}
