package fr.jellypilot.app.core.playback

/** Jellyfin expresses positions in 100 ns ticks; ExoPlayer uses milliseconds. */
object PlaybackMath {
    const val TICKS_PER_MS = 10_000L
    private const val MIN_RESUME_MS = 5_000L
    private const val WATCHED_FRACTION = 0.9f

    fun ticksToMs(ticks: Long?): Long = ((ticks ?: 0L) / TICKS_PER_MS).coerceAtLeast(0L)

    fun msToTicks(ms: Long): Long = ms.coerceAtLeast(0L) * TICKS_PER_MS

    /**
     * Resume only meaningful positions: not the first seconds and not the end of the file.
     * Positions near the end restart from the beginning instead of showing the credits.
     */
    fun resumePositionMs(
        positionTicks: Long?,
        runtimeTicks: Long?,
    ): Long {
        val positionMs = ticksToMs(positionTicks)
        if (positionMs < MIN_RESUME_MS) return 0L
        val runtimeMs = ticksToMs(runtimeTicks)
        if (runtimeMs > 0L && positionMs.toFloat() / runtimeMs.toFloat() >= WATCHED_FRACTION) return 0L
        return positionMs
    }

    fun shouldMarkWatched(
        positionMs: Long,
        durationMs: Long,
    ): Boolean {
        if (durationMs <= 0L) return false
        return positionMs >= (durationMs * WATCHED_FRACTION).toLong()
    }
}
