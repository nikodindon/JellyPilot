package fr.jellypilot.app.domain.model

/** Total target bandwidth includes audio; these are limits, not guaranteed measured network speeds. */
@Suppress("MagicNumber")
enum class PlaybackQuality(
    val width: Int?,
    val height: Int?,
    val bitrate: Int?,
    val audioBitrate: Int,
) {
    Original(null, null, null, 192_000),
    FullHd(1920, 1080, 8_000_000, 192_000),
    Hd(1280, 720, 4_000_000, 192_000),
    Standard(854, 480, 1_500_000, 128_000),
    Low(640, 360, 750_000, 96_000),
    VeryLow(426, 240, 400_000, 64_000),
    ;

    val videoBitrate: Int? get() = bitrate?.minus(audioBitrate)
    val requiresTranscoding: Boolean get() = this != Original

    companion object {
        fun fromStored(value: String?): PlaybackQuality = entries.firstOrNull { it.name == value } ?: Original
    }
}

data class PlaybackRequest(
    val offlineDownloadId: String? = null,
    val quality: PlaybackQuality = PlaybackQuality.Original,
    val positionMs: Long? = null,
    val audioStreamIndex: Int? = null,
    /** null keeps the server default; -1 explicitly disables subtitles. */
    val subtitleStreamIndex: Int? = null,
    val mediaSourceId: String? = null,
)
