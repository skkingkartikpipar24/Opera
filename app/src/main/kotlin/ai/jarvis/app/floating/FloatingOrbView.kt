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
class FloatingOrbView(context: Context) : FrameLayout(context) {

    private val density = context.resources.displayMetrics.density
    private fun dp(v: Float) = (v * density).toInt()

    private val avatarImageView: android.widget.ImageView
    private var currentState = JarvisVoiceState.IDLE

    init {
        val totalSize = dp(80f)
        layoutParams = LayoutParams(totalSize, totalSize)

        // Borderless, outline-free anime girl avatar image view (using GOJO / Gojo wallpaper or custom avatar)
        avatarImageView = android.widget.ImageView(context).apply {
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT, Gravity.CENTER)
            scaleType = android.widget.ImageView.ScaleType.CENTER_CROP
            // Load custom avatar or fallback image resource / drawable matching user's anime girl request
            setImageResource(android.R.drawable.ic_menu_gallery)
            clipToOutline = true
            outlineProvider = object : android.view.ViewOutlineProvider() {
                override fun getOutline(view: View, outline: android.graphics.Outline) {
                    outline.setOval(0, 0, view.width, view.height)
                }
            }
        }
        addView(avatarImageView)

        // Make resizable via touch/scale gesture or default sizing
        setOnTouchListener(object : OnTouchListener {
            private var lastTouchX = 0f
            private var lastTouchY = 0f
            private var initialScale = 1.0f
            override fun onTouch(v: View, event: android.view.MotionEvent): Boolean {
                when (event.action) {
                    android.view.MotionEvent.ACTION_DOWN -> {
                        lastTouchX = event.rawX
                        lastTouchY = event.rawY
                        initialScale = scaleX
                        return true
                    }
                    android.view.MotionEvent.ACTION_MOVE -> {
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
                    glowRing.scaleY = 1f

                    // Start continuous 360-degree rotation
                    spinnerRing.visibility = View.VISIBLE
                    if (spinAnimator?.isRunning != true) {
                        spinAnimator?.start()
                    }

                    iconText.text = "⚡"
                    centerCore.scaleX = 1.0f
                    centerCore.scaleY = 1.0f
                }

                JarvisVoiceState.RESPONDING -> {
                    spinAnimator?.cancel()
                    spinnerRing.visibility = View.GONE

                    // Gentle speaking glow
                    glowPulseAnimator?.cancel()
                    glowRing.visibility = View.VISIBLE
                    glowRing.alpha = 0.6f
                    glowRing.scaleX = 1.1f
                    glowRing.scaleY = 1.1f

                    iconText.text = "🌸"
                    centerCore.scaleX = 1.05f
                    centerCore.scaleY = 1.05f
                }

                JarvisVoiceState.IDLE -> {
                    spinAnimator?.cancel()
                    spinnerRing.visibility = View.GONE

                    glowPulseAnimator?.cancel()
                    glowRing.visibility = View.VISIBLE
                    glowRing.alpha = 0.25f
                    glowRing.scaleX = 1.0f
                    glowRing.scaleY = 1.0f

                    iconText.text = "🌸"
                    centerCore.scaleX = 1.0f
                    centerCore.scaleY = 1.0f
                }
            }
        }
    }

    /**
     * Custom Circular Arc Spinner Ring for full continuous 360-degree rotation.
     */
    private inner class SpinnerRingView(ctx: Context) : View(ctx) {
        private val arcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = dp(3.5f).toFloat()
            strokeCap = Paint.Cap.ROUND
        }
        private val arcBounds = RectF()

        override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
            super.onSizeChanged(w, h, oldw, oldh)
            val pad = arcPaint.strokeWidth / 2f + dp(1f)
            arcBounds.set(pad, pad, w - pad, h - pad)
            arcPaint.shader = SweepGradient(
                w / 2f,
                h / 2f,
                intArrayOf(
                    Color.parseColor("#00E5FF"),
                    Color.parseColor("#FFD700"),
                    Color.parseColor("#FF007F"),
                    Color.parseColor("#00E5FF")
                ),
                null
            )
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            // Draw dual high-energy arcs for striking 360-degree rotation
            canvas.drawArc(arcBounds, 0f, 120f, false, arcPaint)
            canvas.drawArc(arcBounds, 180f, 120f, false, arcPaint)
        }
    }
}
