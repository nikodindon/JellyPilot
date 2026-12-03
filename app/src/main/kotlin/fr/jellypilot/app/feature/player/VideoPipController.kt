package fr.jellypilot.app.feature.player

import android.app.Activity
import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.drawable.Icon
import android.os.Build
import android.util.Rational
import androidx.core.content.ContextCompat
import fr.jellypilot.app.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Activity-scoped PiP configuration, with an app-private system transport action. */
class VideoPipController(
    private val activity: Activity,
) {
    private val _active = MutableStateFlow(false)
    val active = _active.asStateFlow()
    val supported: Boolean by lazy {
        activity.packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)
    }
    private var eligible = false
    private var playing = false
    private var toggle: (() -> Unit)? = null
    private var params = PictureInPictureParams.Builder().build()
    private var configuration: Triple<Boolean, Boolean, Float>? = null
    private val action get() = "${activity.packageName}.PIP_TOGGLE"
    private val receiver =
        object : BroadcastReceiver() {
            override fun onReceive(
                context: Context,
                intent: Intent,
            ) {
                if (intent.action == action && activity.isInPictureInPictureMode && eligible) toggle?.invoke()
            }
        }

    fun attach() {
        ContextCompat.registerReceiver(activity, receiver, IntentFilter(action), ContextCompat.RECEIVER_NOT_EXPORTED)
    }

    fun configure(
        eligible: Boolean,
        playing: Boolean,
        ratio: Float,
        onToggle: () -> Unit,
    ) {
        this.eligible = eligible
        this.playing = playing
        toggle = onToggle
        if (!supported) return
        val nextConfiguration = Triple(eligible, playing, ratio)
        if (configuration == nextConfiguration) return
        val label = activity.getString(if (playing) R.string.player_pause else R.string.player_play)
        val pending =
            PendingIntent.getBroadcast(
                activity,
                0,
                Intent(action).setPackage(activity.packageName),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
        val transport =
            RemoteAction(
                Icon.createWithResource(
                    activity,
                    if (playing) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play,
                ),
                label,
                label,
                pending,
            )
        val builder =
            PictureInPictureParams
                .Builder()
                .setAspectRatio(Rational((ratio * RATIO_SCALE).toInt(), RATIO_SCALE))
                .setActions(if (eligible) listOf(transport) else emptyList())
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) builder.setAutoEnterEnabled(eligible && playing)
        params = builder.build()
        try {
            activity.setPictureInPictureParams(params)
            configuration = nextConfiguration
        } catch (
            _: IllegalStateException,
        ) {
            // Activity no longer visible.
        } catch (_: SecurityException) {
            // PiP disabled by device policy.
        }
    }

    fun enter(): Boolean {
        if (!supported || !eligible || activity.isFinishing) return false
        return try {
            activity.enterPictureInPictureMode(params)
        } catch (
            _: IllegalStateException,
        ) {
            false
        } catch (_: SecurityException) {
            false
        }
    }

    fun onUserLeaveHint() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S && eligible && playing) enter()
    }

    fun onModeChanged(active: Boolean) {
        _active.value = active
    }

    fun clear() {
        configure(false, false, DEFAULT_PIP_RATIO) {}
    }

    fun close() {
        toggle = null
        activity.unregisterReceiver(receiver)
    }

    private companion object {
        const val RATIO_SCALE = 1000
    }
}

internal const val DEFAULT_PIP_RATIO = 16f / 9f
private const val MAX_PIP_RATIO = 2.39f

internal fun pipVideoRatio(
    width: Int,
    height: Int,
    pixelRatio: Float,
): Float {
    val ratio = if (width > 0 && height > 0) width.toFloat() * pixelRatio / height else DEFAULT_PIP_RATIO
    return if (ratio.isFinite() && ratio > 0f) ratio.coerceIn(1f / MAX_PIP_RATIO, MAX_PIP_RATIO) else DEFAULT_PIP_RATIO
}
