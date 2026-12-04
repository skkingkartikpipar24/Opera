package ai.jarvis.app.floating

import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.SweepGradient
import android.view.Gravity
import android.view.View
import android.view.animation.LinearInterpolator
import android.widget.FrameLayout
import android.widget.TextView
import ai.jarvis.app.model.JarvisVoiceState

/**
 * Animated Floating Orb View for JARVIS / Opera.
 *
 * Requirements:
 * 1. LISTENING ("meri baat sune"):
 *    - Glows and shines vibrantly ("chamakne lage") with pulsating radiant neon aura.
 * 2. PROCESSING ("process kare"):
 *    - Spins continuously in full 360-degree rotation ("full gol ghumne lag jayega").
 * 3. RESPONDING:
 *    - Speaking breathing pulse.
 * 4. IDLE:
 *    - Resting clean obsidian-cyan badge.
 */
package ai.jarvis.app.floating

import android.content.Context
import android.graphics.Outline
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewOutlineProvider
import android.widget.FrameLayout
import android.widget.ImageView
import ai.jarvis.app.model.JarvisVoiceState

class FloatingOrbView(context: Context) : FrameLayout(context) {

    private val density = context.resources.displayMetrics.density
    private fun dp(v: Float) = (v * density).toInt()

    private val avatarImageView: ImageView
    private var currentState = JarvisVoiceState.IDLE

    init {
        val totalSize = dp(80f)
        layoutParams = LayoutParams(totalSize, totalSize)

        avatarImageView = ImageView(context).apply {
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT, Gravity.CENTER)
            scaleType = ImageView.ScaleType.CENTER_CROP
            setImageResource(android.R.drawable.ic_menu_gallery)
            clipToOutline = true
            outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(view: View, outline: Outline) {
                    outline.setOval(0, 0, view.width, view.height)
                }
            }
        }
        addView(avatarImageView)

        setOnTouchListener(object : OnTouchListener {
            private var lastTouchX = 0f
            private var lastTouchY = 0f
            private var initialScale = 1.0f
            override fun onTouch(v: View, event: MotionEvent): Boolean {
                when (event.action) {
                    MotionEvent.ACTION_DOWN -> {
                        lastTouchX = event.rawX
                        lastTouchY = event.rawY
                        initialScale = scaleX
                        return true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val dx = event.rawX - lastTouchX
                        val dy = event.rawY - lastTouchY
                        val newScale = (initialScale + dx * 0.005f).coerceIn(0.6f, 2.5f)
                        scaleX = newScale
                        scaleY = newScale
                        return true
                    }
                }
                return false
            }
        })
    }

    fun setState(state: JarvisVoiceState) {
        currentState = state
    }
}

