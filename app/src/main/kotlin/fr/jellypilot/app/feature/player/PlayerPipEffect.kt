package fr.jellypilot.app.feature.player

import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.jellypilot.app.MainActivity
import fr.jellypilot.app.R
import fr.jellypilot.app.core.util.findActivity
import kotlinx.coroutines.flow.MutableStateFlow

internal data class PlayerPipState(
    val active: Boolean,
    val enter: (() -> Unit)?,
)

internal fun PlayerUiState.canUsePip(): Boolean =
    plan != null &&
        !isLoading &&
        !qualityChanging &&
        !isEnded &&
        error == null &&
        playerError == null

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
internal fun rememberPlayerPip(
    viewModel: PlayerViewModel,
    state: PlayerUiState,
): PlayerPipState {
    val context = LocalContext.current
    val controller = (context.findActivity() as? MainActivity)?.videoPip
    val active by (controller?.active ?: remember { MutableStateFlow(false) }).collectAsStateWithLifecycle()
    val size = viewModel.mediaPlayer.videoSize
    val ratio = pipVideoRatio(size.width, size.height, size.pixelWidthHeightRatio)
    val eligible = state.canUsePip()
    SideEffect {
        controller?.configure(eligible, viewModel.mediaPlayer.playWhenReady, ratio, viewModel::togglePlayPause)
    }
    DisposableEffect(controller) { onDispose { controller?.clear() } }
    val enter: (() -> Unit)? =
        if (controller?.supported == true && eligible) {
            {
                if (!controller.enter()) {
                    Toast
                        .makeText(
                            context,
                            R.string.player_pip_unavailable,
                            Toast.LENGTH_SHORT,
                        ).show()
                }
            }
        } else {
            null
        }
    return PlayerPipState(active, enter)
}
