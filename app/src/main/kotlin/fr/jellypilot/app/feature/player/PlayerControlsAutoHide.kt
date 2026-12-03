package fr.jellypilot.app.feature.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import kotlinx.coroutines.delay

@Composable
internal fun PlayerControlsAutoHide(
    playing: Boolean,
    visible: Boolean,
    sheetOpen: Boolean,
    onHide: () -> Unit,
) {
    val hide by rememberUpdatedState(onHide)
    LaunchedEffect(playing, visible, sheetOpen) {
        if (playing && visible && !sheetOpen) {
            delay(CONTROLS_AUTO_HIDE_MS)
            hide()
        }
    }
}

private const val CONTROLS_AUTO_HIDE_MS = 4_000L
