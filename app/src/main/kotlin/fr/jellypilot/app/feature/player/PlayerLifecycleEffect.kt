package fr.jellypilot.app.feature.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

@Composable
internal fun PlayerLifecycleEffect(viewModel: PlayerViewModel) {
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner, viewModel) {
        val observer =
            LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_STOP) viewModel.onHostStop()
                if (event == Lifecycle.Event.ON_START) viewModel.onHostStart()
            }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
}

@Composable
internal fun nextPlaybackBlocked(
    inPip: Boolean,
    sheetOpen: Boolean,
): Boolean {
    val state by LocalLifecycleOwner.current.lifecycle.currentStateFlow
        .collectAsState()
    return inPip || sheetOpen || !state.isAtLeast(Lifecycle.State.STARTED)
}
