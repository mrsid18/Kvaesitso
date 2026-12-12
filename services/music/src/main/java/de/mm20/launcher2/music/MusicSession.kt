package de.mm20.launcher2.music

import android.graphics.Bitmap
import android.media.session.MediaSession
import kotlin.math.roundToLong

data class MusicSession internal constructor(
    internal val token: MediaSession.Token,
    val packageName: String,
    val title: String?,
    val artist: String?,
    val art: Bitmap?,
    val state: PlaybackState,
    val actions: SupportedActions,
    val duration: Long?,
    val position: PlaybackPosition?,
)

data class PlaybackPosition(val position: Long, val updatedAt: Long, val speed: Float, val duration: Long?) {
    fun at(elapsedRealtime: Long): Long {
        val offset = if (updatedAt > 0L && speed.isFinite()) (elapsedRealtime - updatedAt).coerceAtLeast(0L) * speed.toDouble() else 0.0
        return (position + offset).roundToLong().coerceIn(0L, duration ?: Long.MAX_VALUE)
    }
}

enum class PlaybackCommand { Play, Pause, Previous, Next }
