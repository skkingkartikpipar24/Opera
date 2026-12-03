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

    private val glowRing: View
    private val spinnerRing: SpinnerRingView
    private val centerCore: FrameLayout
    private val iconText: TextView

    private var glowPulseAnimator: ValueAnimator? = null
    private var spinAnimator: ObjectAnimator? = null

    private var currentState = JarvisVoiceState.IDLE

    init {
        val totalSize = dp(76f)
        layoutParams = LayoutParams(totalSize, totalSize)

        // 1. Glowing Radiant Aura (Pulsing halo for LISTENING)
        glowRing = View(context).apply {
            layoutParams = LayoutParams(dp(72f), dp(72f), Gravity.CENTER)
            val drawable = android.graphics.drawable.GradientDrawable().apply {
                shape = android.graphics.drawable.GradientDrawable.OVAL
                setColor(Color.parseColor("#3300E5FF"))
                setStroke(dp(3f), Color.parseColor("#CC00F2FE"))
            }
            background = drawable
            alpha = 0f
        }
        addView(glowRing)

        // 2. Rotary Spinner Ring (Continuous 360-degree rotation for PROCESSING)
        spinnerRing = SpinnerRingView(context).apply {
            layoutParams = LayoutParams(dp(62f), dp(62f), Gravity.CENTER)
            visibility = View.GONE
        }
        addView(spinnerRing)

        // 3. Central Core Orb
        centerCore = FrameLayout(context).apply {
            layoutParams = LayoutParams(dp(52f), dp(52f), Gravity.CENTER)
            val coreDrawable = android.graphics.drawable.GradientDrawable().apply {
                shape = android.graphics.drawable.GradientDrawable.OVAL
                colors = intArrayOf(
                    Color.parseColor("#152238"),
                    Color.parseColor("#090D16")
                )
                gradientType = android.graphics.drawable.GradientDrawable.RADIAL_GRADIENT
                gradientRadius = dp(26f).toFloat()
                setStroke(dp(2f), Color.parseColor("#8000E5FF"))
            }
            background = coreDrawable
        }

        iconText = TextView(context).apply {
            layoutParams = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, Gravity.CENTER)
            text = "🌸"
            textSize = 22f
            gravity = Gravity.CENTER
        }
        centerCore.addView(iconText)
        addView(centerCore)

        setupAnimators()
        setState(JarvisVoiceState.IDLE)
    }

    private fun setupAnimators() {
        // Glowing Aura pulse for LISTENING ("chamakne lage")
        glowPulseAnimator = ValueAnimator.ofFloat(0.35f, 1.0f).apply {
            duration = 700L
            repeatMode = ValueAnimator.REVERSE
            repeatCount = ValueAnimator.INFINITE
            addUpdateListener { anim ->
                val progress = anim.animatedValue as Float
                glowRing.alpha = progress
                val scale = 1.0f + progress * 0.22f
                glowRing.scaleX = scale
                glowRing.scaleY = scale
            }
        }

        // Full 360-degree continuous rotation for PROCESSING ("full gol ghumne lag jayega")
        spinAnimator = ObjectAnimator.ofFloat(spinnerRing, View.ROTATION, 0f, 360f).apply {
            duration = 900L
            interpolator = LinearInterpolator()
            repeatCount = ValueAnimator.INFINITE
        }
    }

    fun setState(state: JarvisVoiceState) {
        if (currentState == state && glowPulseAnimator?.isRunning == true) return
        currentState = state

        post {
            when (state) {
                JarvisVoiceState.LISTENING -> {
                    // "meri baat sune to floting button chamakane lage"
                    // Stop spinner
                    spinAnimator?.cancel()
                    spinnerRing.visibility = View.GONE

                    // Start vibrant glowing aura
                    glowRing.visibility = View.VISIBLE
                    if (glowPulseAnimator?.isRunning != true) {
                        glowPulseAnimator?.start()
                    }

                    iconText.text = "🎙️"
                    centerCore.scaleX = 1.08f
                    centerCore.scaleY = 1.08f
                }

                JarvisVoiceState.PROCESSING -> {
                    // "process kare to vo fulll golgumne lag jayega"
                    // Stop glow pulsing
                    glowPulseAnimator?.cancel()
                    glowRing.alpha = 0.2f
                    glowRing.scaleX = 1f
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
