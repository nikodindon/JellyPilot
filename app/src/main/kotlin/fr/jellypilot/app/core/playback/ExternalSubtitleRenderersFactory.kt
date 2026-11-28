package fr.jellypilot.app.core.playback

import android.content.Context
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.Renderer
import androidx.media3.exoplayer.text.TextOutput
import androidx.media3.exoplayer.text.TextRenderer

/**
 * Media3 1.8 disables the legacy text renderer by default, but Jellyfin still serves
 * side-loaded subtitles as SubRip/ASS. Keep the legacy decoder for those external tracks.
 */
@OptIn(UnstableApi::class)
class ExternalSubtitleRenderersFactory(
    context: Context,
) : DefaultRenderersFactory(context) {
    override fun buildTextRenderers(
        context: Context,
        output: TextOutput,
        outputLooper: Looper,
        extensionRendererMode: Int,
        out: ArrayList<Renderer>,
    ) {
        val renderer = TextRenderer(output, outputLooper)
        renderer.experimentalSetLegacyDecodingEnabled(true)
        out.add(renderer)
    }
}
