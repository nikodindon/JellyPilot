package fr.jellypilot.app.core.playback

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * Builds media URLs for the Jellyfin server. Authentication is always sent with the
 * MediaBrowser authorization header by the player's HTTP data source, never in the URL.
 */
object PlaybackUrls {
    private const val DEFAULT_TRANSCODE_VIDEO_BITRATE = 8_000_000
    private const val TRANSCODE_AUDIO_BITRATE = 192_000

    /** Enforce server-side limits on a negotiated HLS URL, replacing case-variant duplicate parameters. */
    fun withQuality(
        url: String?,
        quality: fr.jellypilot.app.domain.model.PlaybackQuality,
    ): String? {
        val parsed = url?.toHttpUrlOrNull() ?: return null
        if (!quality.requiresTranscoding) return parsed.toString()
        val values =
            mapOf(
                "MaxWidth" to quality.width.toString(),
                "MaxHeight" to quality.height.toString(),
                "VideoBitrate" to quality.videoBitrate.toString(),
                "AudioBitrate" to quality.audioBitrate.toString(),
                "MaxStreamingBitrate" to quality.bitrate.toString(),
                "VideoCodec" to "h264",
                "AudioCodec" to "aac",
                "AllowVideoStreamCopy" to "false",
                "AllowAudioStreamCopy" to "false",
                "MaxAudioChannels" to "2",
            )
        val builder = parsed.newBuilder()
        parsed.queryParameterNames
            .filter { key -> values.keys.any { it.equals(key, ignoreCase = true) } }
            .forEach(builder::removeAllQueryParameters)
        values.forEach { (key, value) -> builder.addQueryParameter(key, value) }
        return builder.build().toString()
    }

    fun direct(
        serverUrl: String,
        itemId: String,
        mediaSourceId: String,
        playSessionId: String,
    ): String? =
        baseUrl(serverUrl)
            ?.addPathSegment("Videos")
            ?.addPathSegment(itemId)
            ?.addPathSegment("stream")
            ?.addQueryParameter("static", "true")
            ?.addQueryParameter("mediaSourceId", mediaSourceId)
            ?.addQueryParameter("PlaySessionId", playSessionId)
            ?.build()
            ?.toString()

    fun transcode(
        serverUrl: String,
        itemId: String,
        mediaSourceId: String,
        playSessionId: String,
        maxVideoBitrate: Int = DEFAULT_TRANSCODE_VIDEO_BITRATE,
    ): String? =
        baseUrl(serverUrl)
            ?.addPathSegment("Videos")
            ?.addPathSegment(itemId)
            ?.addPathSegment("master.m3u8")
            ?.addQueryParameter("MediaSourceId", mediaSourceId)
            ?.addQueryParameter("VideoCodec", "h264")
            ?.addQueryParameter("AudioCodec", "aac")
            ?.addQueryParameter("VideoBitrate", maxVideoBitrate.toString())
            ?.addQueryParameter("AudioBitrate", TRANSCODE_AUDIO_BITRATE.toString())
            ?.addQueryParameter("TranscodingContainer", "ts")
            ?.addQueryParameter("TranscodingProtocol", "hls")
            ?.addQueryParameter("PlaySessionId", playSessionId)
            ?.build()
            ?.toString()

    fun subtitle(
        serverUrl: String,
        itemId: String,
        mediaSourceId: String,
        streamIndex: Int,
        format: String = "srt",
    ): String? =
        baseUrl(serverUrl)
            ?.addPathSegment("Videos")
            ?.addPathSegment(itemId)
            ?.addPathSegment(mediaSourceId)
            ?.addPathSegment("Subtitles")
            ?.addPathSegment(streamIndex.toString())
            ?.addPathSegment("Stream.$format")
            ?.build()
            ?.toString()

    /** Ensures a server-provided URL (often root-relative) is absolute. */
    fun absolute(
        serverUrl: String,
        url: String?,
    ): String? {
        if (url.isNullOrBlank()) return null
        if (url.startsWith("http://") || url.startsWith("https://")) return url
        val base = serverUrl.trimEnd('/')
        return if (url.startsWith('/')) "$base$url" else "$base/$url"
    }

    private fun baseUrl(serverUrl: String) =
        serverUrl
            .trim()
            .toHttpUrlOrNull()
            ?.newBuilder()
            ?.query(null)
            ?.fragment(null)
}
