package fr.jellypilot.app.feature.player

import android.content.Context
import android.util.AttributeSet
import android.view.MotionEvent
import androidx.media3.ui.PlayerView

/**
 * The player surface lives behind a Compose control overlay. A regular PlayerView can consume
 * touches even with its controller disabled, which prevents the overlay buttons from receiving
 * taps. This view renders video but never handles touch events.
 */
class NonInteractivePlayerView
    @JvmOverloads
    constructor(
        context: Context,
        attrs: AttributeSet? = null,
        defStyleAttr: Int = 0,
    ) : PlayerView(context, attrs, defStyleAttr) {
        init {
            isClickable = false
            isFocusable = false
            isLongClickable = false
        }

        override fun onTouchEvent(event: MotionEvent?): Boolean = false
    }
