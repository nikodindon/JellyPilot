package fr.jellypilot.app.core.util

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import fr.jellypilot.app.R
import java.time.Duration

private const val NANOS_PER_TICK = 100L
private const val MINUTES_PER_HOUR = 60L

/** Runtime split in hours + minutes, from Jellyfin ticks (100 ns units). */
data class RuntimeParts(
    val hours: Long,
    val minutes: Long,
)

fun runtimeParts(ticks: Long?): RuntimeParts? {
    if (ticks == null || ticks <= 0) return null
    val totalMinutes = Duration.ofNanos(ticks * NANOS_PER_TICK).toMinutes()
    return RuntimeParts(hours = totalMinutes / MINUTES_PER_HOUR, minutes = totalMinutes % MINUTES_PER_HOUR)
}

@Composable
fun runtimeLabel(ticks: Long?): String? {
    val parts = runtimeParts(ticks) ?: return null
    return if (parts.hours > 0) {
        stringResource(R.string.duration_hm, parts.hours, parts.minutes)
    } else {
        stringResource(R.string.duration_m, parts.minutes)
    }
}

/** Playback progress 0..1, or null when unknown. */
fun playbackProgress(
    positionTicks: Long?,
    runtimeTicks: Long?,
): Float? {
    if (positionTicks == null || runtimeTicks == null || runtimeTicks <= 0) return null
    return (positionTicks.toFloat() / runtimeTicks.toFloat()).coerceIn(0f, 1f)
}
