package de.mm20.launcher2.preferences

import kotlinx.serialization.Serializable

@Serializable
data class MetroTileConfig(
    val id: String,
    val key: String? = null,
    // The settings JSON coerces unknown enum values to the field default.
    val kind: MetroTileKind = MetroTileKind.Unknown,
    val size: MetroTileSize = MetroTileSize.Small,
)

@Serializable
enum class MetroTileKind { App, Weather, NextAlarm, Battery, Storage, Person, Unknown }

@Serializable
enum class MetroTileSize { Small, Medium, Wide }
