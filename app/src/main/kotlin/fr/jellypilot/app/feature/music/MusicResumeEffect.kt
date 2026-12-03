package fr.jellypilot.app.feature.music

import android.content.ComponentName
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalContext
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken

/** Bind only on authenticated destinations, so a saved queue can populate the mini-player. */
@Composable
internal fun MusicResumeEffect(sessionKey: String?) {
    val context = LocalContext.current
    DisposableEffect(context, sessionKey) {
        val future =
            MediaController
                .Builder(context, SessionToken(context, ComponentName(context, MusicService::class.java)))
                .buildAsync()
        onDispose { MediaController.releaseFuture(future) }
    }
}
