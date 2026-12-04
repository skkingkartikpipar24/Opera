package ai.jarvis.app.floating

import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Color
import android.graphics.Outline
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewOutlineProvider
import android.view.animation.LinearInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import ai.jarvis.app.model.JarvisVoiceState

/**
 * Transparent, Movable Live Closed-Caption (CC) HUD View.
 *
 * Requirements:
 * 1. Replaces large intrusive floating button.
 * 2. Translucent / Transparent obsidian glass styling.
 * 3. Shows live subtitles when user speaks ("me jab kuch bolu to system ke kisi kone me likha hua aana chahiye ese jese cc").
 * 4. Shows live subtitles when AI speaks ("aur jo ai bole vo bhi likha hua aana chahiye").
 * 5. Fully movable / draggable across the screen.
 * 6. Placed in screen corner, compact and non-obstructive.
 */
class FloatingCaptionView(context: Context) : FrameLayout(context) {

    private val density = context.resources.displayMetrics.density
    private fun dp(v: Float) = (v * density).toInt()

    private val mainHandler = Handler(Looper.getMainLooper())

    private val containerCard: LinearLayout
    private val headerRow: LinearLayout
    private val ccBadge: TextView
    private val statusIndicator: View
    private val statusLabel: TextView
    private val progressBadge: TextView
    private val subtitleText: TextView
    private val progressTrack: FrameLayout
    private val progressFill: View

    private var customTitle: String = "Opera AI"
    private var currentAccentColor: Int = Color.parseColor("#00E5FF")
    private var lastAppliedOpacity: Float = 0.65f
    private var lastAppliedAccentHex: String = "#00E5FF"
    private var isOnlineMonitorActive: Boolean = false
    private var isTaskGreenGlowActive: Boolean = false

    private var pulseAnimator: ValueAnimator? = null
    private var spinAnimator: ObjectAnimator? = null
    private var onlineGlowAnimator: ValueAnimator? = null
    private var taskGreenGlowAnimator: ValueAnimator? = null
    private var autoCollapseRunnable: Runnable? = null

    init {
        // Outer layout parameters
        layoutParams = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT)

        // 1. Semi-transparent Obsidian HUD Card
        containerCard = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            val cardBg = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(14f).toFloat()
                // Translucent Glass: 55% transparent Obsidian (#8C0B0F19)
                setColor(Color.parseColor("#990B0F19"))
                // Fine cyan border
                setStroke(dp(1f), Color.parseColor("#4D80D8FF"))
            }
            background = cardBg
            val padH = dp(10f)
            val padV = dp(7f)
            setPadding(padH, padV, padH, padV)
            layoutParams = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT)
        }

        // 2. Header Row: [CC] Badge + Status Indicator + Status Label
        headerRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }

        // Anime Girl Avatar (Borderless circular face-cropped avatar on the floating bar)
        val avatarView = ImageView(context).apply {
            val avSize = dp(28f)
            layoutParams = LinearLayout.LayoutParams(avSize, avSize).apply {
                rightMargin = dp(6f)
            }
            scaleType = ImageView.ScaleType.MATRIX
            setImageResource(ai.jarvis.app.R.drawable.opera_avatar)
            clipToOutline = true
            outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(view: View, outline: Outline) {
                    outline.setOval(0, 0, view.width, view.height)
                }
            }
            addOnLayoutChangeListener { v, _, _, _, _, _, _, _, _ ->
                val d = drawable ?: return@addOnLayoutChangeListener
                val vw = v.width.toFloat()
                val vh = v.height.toFloat()
                if (vw <= 0f || vh <= 0f || d.intrinsicWidth <= 0 || d.intrinsicHeight <= 0) return@addOnLayoutChangeListener
                val scale = maxOf(vw / d.intrinsicWidth, vh / d.intrinsicHeight) * 1.45f
                val tx = (vw - d.intrinsicWidth * scale) / 2f
                val ty = -(d.intrinsicHeight * scale * 0.05f)
                imageMatrix = android.graphics.Matrix().apply {
                    setScale(scale, scale)
                    postTranslate(tx, ty)
                }
            }
        }
        headerRow.addView(avatarView)

        // Sleek CC Pill Badge
        ccBadge = TextView(context).apply {
            text = "CC"
            textSize = 10f
            typeface = Typeface.MONOSPACE
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(Color.parseColor("#00E5FF"))
            val badgeBg = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(5f).toFloat()
                setColor(Color.parseColor("#2600E5FF"))
                setStroke(dp(1f), Color.parseColor("#6600E5FF"))
            }
            background = badgeBg
            val bPadH = dp(5f)
            val bPadV = dp(2f)
            setPadding(bPadH, bPadV, bPadH, bPadV)
        }
        headerRow.addView(ccBadge)

        // Status Indicator Dot
        statusIndicator = View(context).apply {
            val dotSize = dp(6f)
            val lp = LinearLayout.LayoutParams(dotSize, dotSize).apply {
                leftMargin = dp(6f)
                rightMargin = dp(5f)
            }
            layoutParams = lp
            val dotBg = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#00E5FF"))
            }
            background = dotBg
        }
        headerRow.addView(statusIndicator)

        // Status Label (e.g. "Listening...", "Thinking...", "Opera AI")
        statusLabel = TextView(context).apply {
            text = "Opera AI"
            textSize = 10f
            typeface = Typeface.SANS_SERIF
            setTextColor(Color.parseColor("#94A3B8"))
        }
        headerRow.addView(statusLabel)

        // Real-time Task / Self-Edit % Badge
        progressBadge = TextView(context).apply {
            text = ""
            textSize = 10f
            typeface = Typeface.MONOSPACE
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(Color.parseColor("#00E5FF"))
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                leftMargin = dp(6f)
            }
            layoutParams = lp
            visibility = View.GONE
        }
        headerRow.addView(progressBadge)

        containerCard.addView(headerRow)

        // 3. Subtitle Text View (Shows live user speech & AI responses)
        subtitleText = TextView(context).apply {
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(4f)
            }
            layoutParams = lp
            maxWidth = dp(240f)
            textSize = 12f
            maxLines = 4
            ellipsize = TextUtils.TruncateAt.END
            setTextColor(Color.parseColor("#F1F5F9"))
            visibility = View.GONE
        }
        containerCard.addView(subtitleText)

        // 4. Real-Time Sleek Progress Bar (visible whenever Opera is running tasks or self-editing)
        progressTrack = FrameLayout(context).apply {
            val lp = LinearLayout.LayoutParams(
                dp(150f),
                dp(3f)
            ).apply {
                topMargin = dp(5f)
            }
            layoutParams = lp
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(2f).toFloat()
                setColor(Color.parseColor("#33FFFFFF"))
            }
            visibility = View.GONE
        }
        progressFill = View(context).apply {
            layoutParams = LayoutParams(0, LayoutParams.MATCH_PARENT)
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(2f).toFloat()
                setColor(Color.parseColor("#00E5FF"))
            }
        }
        progressTrack.addView(progressFill)
        containerCard.addView(progressTrack)

        addView(containerCard)
        setupAnimators()

        // Apply saved custom design immediately
        try {
            val profile = ai.jarvis.app.data.profile.UserProfileManager(context).getProfile()
            applyCustomDesign(profile.transparentBoxOpacity, profile.transparentBoxColor)
            val uiCfg = ai.jarvis.app.selfmod.LiveUiConfigManager.getInstance(context).config.value
            applyLiveUiConfig(uiCfg)
        } catch (_: Exception) {}
    }

    /**
     * Dynamically updates the transparent box styling from Settings:
     * Opacity (transparency) and Accent Color Glow.
     */
    fun applyCustomDesign(opacity: Float = 0.65f, colorTheme: String = "Cyan Glow") {
        val accentHex = when (colorTheme) {
            "Emerald Green" -> "#10B981"
            "Neon Violet" -> "#A855F7"
            "Rose Gold" -> "#EC4899"
            "Obsidian Dark" -> "#64748B"
            else -> "#00E5FF"
        }
        applyRawColors(opacity, accentHex)
    }

    fun applyLiveUiConfig(config: ai.jarvis.app.selfmod.LiveUiConfig) {
        val profile = try { ai.jarvis.app.data.profile.UserProfileManager(context).getProfile() } catch (_: Exception) { null }
        val opacity = if (config.floatingOpacity in 0.15f..0.95f) config.floatingOpacity else (profile?.transparentBoxOpacity ?: 0.65f)
        val hex = config.floatingAccentHex.ifBlank { config.accentColorHex }
        customTitle = if (config.appTitle.isNotBlank()) "${config.appTitle} AI" else "Opera AI"
        if (hex.isNotBlank()) {
            applyRawColors(opacity, hex)
        } else {
            applyCustomDesign(opacity, profile?.transparentBoxColor ?: "Cyan Glow")
        }
    }

    private fun applyRawColors(opacity: Float, accentHexInput: String) {
        lastAppliedOpacity = opacity
        lastAppliedAccentHex = accentHexInput
        post {
            try {
                val normalized = if (accentHexInput.startsWith("#")) accentHexInput else "#$accentHexInput"
                val parsedAccent = Color.parseColor(normalized)
                currentAccentColor = parsedAccent
                val r = Color.red(parsedAccent)
                val g = Color.green(parsedAccent)
                val b = Color.blue(parsedAccent)

                val alphaInt = (opacity.coerceIn(0.15f, 0.95f) * 255).toInt()
                val cardBg = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(14f).toFloat()
                    setColor(Color.argb(alphaInt, 11, 15, 25))
                    setStroke(dp(1.2f), Color.argb(90, r, g, b))
                }
                containerCard.background = cardBg
                ccBadge.setTextColor(parsedAccent)
                val badgeBg = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(5f).toFloat()
                    setColor(Color.argb(38, r, g, b))
                    setStroke(dp(1f), Color.argb(102, r, g, b))
                }
                ccBadge.background = badgeBg
                progressBadge.setTextColor(parsedAccent)
                (progressFill.background as? GradientDrawable)?.setColor(parsedAccent)
                if (progressBadge.visibility != View.VISIBLE && statusLabel.text.toString().endsWith("AI")) {
                    statusLabel.text = customTitle
                }
            } catch (_: Exception) {}
        }
    }

    fun updateProgress(percent: Int?, label: String = "") {
        post {
            if (percent == null) {
                progressBadge.visibility = View.GONE
                progressTrack.visibility = View.GONE
                if (isOnlineMonitorActive) {
                    applyOnlineGlowVisual()
                } else {
                    stopTaskGreenGlow()
                }
                return@post
            }
            cancelAutoCollapse()
            val clamped = percent.coerceIn(0, 100)
            progressBadge.text = "$clamped%"
            progressBadge.setTextColor(if (clamped >= 100) Color.parseColor("#10B981") else currentAccentColor)
            progressBadge.visibility = View.VISIBLE
            progressTrack.visibility = View.VISIBLE

            val fillLp = progressFill.layoutParams
            fillLp.width = ((dp(150f) * clamped) / 100f).toInt().coerceAtLeast(dp(4f))
            progressFill.layoutParams = fillLp
            (progressFill.background as? GradientDrawable)?.setColor(
                if (clamped >= 100) Color.parseColor("#10B981") else currentAccentColor
            )

            if (label.isNotBlank()) {
                subtitleText.visibility = View.VISIBLE
                subtitleText.text = label
                subtitleText.setTextColor(Color.parseColor("#E2E8F0"))
            }

            if (clamped < 100) {
                pulseAnimator?.cancel()
                statusIndicator.alpha = 1.0f
                (statusIndicator.background as? GradientDrawable)?.setColor(Color.parseColor("#10EB81"))
                (progressFill.background as? GradientDrawable)?.setColor(Color.parseColor("#10EB81"))
                progressBadge.setTextColor(Color.parseColor("#34D399"))
                if (spinAnimator?.isRunning != true) spinAnimator?.start()
                statusLabel.text = "Working"
                statusLabel.setTextColor(Color.parseColor("#34D399"))
                startTaskGreenGlow()
            } else {
                spinAnimator?.cancel()
                (statusIndicator.background as? GradientDrawable)?.setColor(Color.parseColor("#10B981"))
                statusLabel.text = "Done"
                statusLabel.setTextColor(Color.parseColor("#10B981"))
                if (!isOnlineMonitorActive) {
                    stopTaskGreenGlow()
                }
                scheduleAutoCollapse(delayMs = 2500L)
            }
        }
    }

    private fun setupAnimators() {
        pulseAnimator = ValueAnimator.ofFloat(0.4f, 1.0f).apply {
            duration = 600L
            repeatMode = ValueAnimator.REVERSE
            repeatCount = ValueAnimator.INFINITE
            addUpdateListener { anim ->
                val v = anim.animatedValue as Float
                statusIndicator.alpha = v
            }
        }

        spinAnimator = ObjectAnimator.ofFloat(statusIndicator, View.ROTATION, 0f, 360f).apply {
            duration = 800L
            interpolator = LinearInterpolator()
            repeatCount = ValueAnimator.INFINITE
        }

        onlineGlowAnimator = ValueAnimator.ofFloat(0.25f, 1.0f).apply {
            duration = 900L
            repeatMode = ValueAnimator.REVERSE
            repeatCount = ValueAnimator.INFINITE
            addUpdateListener { anim ->
                val v = anim.animatedValue as Float
                statusIndicator.alpha = v
                val dotScale = 0.90f + v * 0.45f
                statusIndicator.scaleX = dotScale
                statusIndicator.scaleY = dotScale
                containerCard.alpha = 0.85f + v * 0.15f
            }
        }

        taskGreenGlowAnimator = ValueAnimator.ofFloat(0.0f, 1.0f).apply {
            duration = 850L
            repeatMode = ValueAnimator.REVERSE
            repeatCount = ValueAnimator.INFINITE
            addUpdateListener { anim ->
                val v = anim.animatedValue as Float
                val bgAlpha = (lastAppliedOpacity.coerceIn(0.35f, 0.95f) * 255).toInt()
                val cardBg = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(14f).toFloat()
                    setColor(Color.argb(bgAlpha, 8, (22 + (v * 30)).toInt(), (18 + (v * 18)).toInt()))
                    setStroke(dp(1.8f + v * 0.9f), Color.argb((150 + (v * 105)).toInt(), 16, 235, 129))
                }
                containerCard.background = cardBg
                containerCard.elevation = dp(6f + v * 8f).toFloat()
            }
        }
    }

    private fun startTaskGreenGlow() {
        isTaskGreenGlowActive = true
        if (taskGreenGlowAnimator?.isRunning != true) {
            taskGreenGlowAnimator?.start()
        }
    }

    private fun stopTaskGreenGlow() {
        if (!isTaskGreenGlowActive) return
        isTaskGreenGlowActive = false
        taskGreenGlowAnimator?.cancel()
        containerCard.elevation = dp(4f).toFloat()
        applyRawColors(lastAppliedOpacity, lastAppliedAccentHex)
    }

    fun setMonitorOnline(online: Boolean, summary: String = "") {
        post {
            isOnlineMonitorActive = online
            if (online) {
                if (progressBadge.visibility != View.VISIBLE) {
                    applyOnlineGlowVisual(summary)
                }
            } else {
                onlineGlowAnimator?.cancel()
                statusIndicator.scaleX = 1f
                statusIndicator.scaleY = 1f
                containerCard.alpha = 1f
                if (progressBadge.visibility != View.VISIBLE) {
                    stopTaskGreenGlow()
                    setVoiceState(JarvisVoiceState.IDLE)
                }
            }
        }
    }

    private fun applyOnlineGlowVisual(summary: String = "") {
        spinAnimator?.cancel()
        pulseAnimator?.cancel()
        statusIndicator.visibility = View.VISIBLE
        (statusIndicator.background as? GradientDrawable)?.setColor(Color.parseColor("#10B981"))
        if (onlineGlowAnimator?.isRunning != true) onlineGlowAnimator?.start()
        startTaskGreenGlow()
        statusLabel.text = "Online"
        statusLabel.setTextColor(Color.parseColor("#34D399"))
        if (summary.isNotBlank() && subtitleText.visibility != View.VISIBLE) {
            subtitleText.visibility = View.VISIBLE
            subtitleText.text = summary
            subtitleText.setTextColor(Color.parseColor("#A7F3D0"))
        }
    }

    /**
     * Updates subtitle text when user is speaking.
     */
    fun showUserSpeech(text: String) {
        post {
            cancelAutoCollapse()
            setVoiceState(JarvisVoiceState.LISTENING)
            statusLabel.text = "You"
            statusLabel.setTextColor(Color.parseColor("#38BDF8"))
            subtitleText.visibility = View.VISIBLE
            subtitleText.setTextColor(Color.parseColor("#F8FAFC"))
            subtitleText.text = text
            scheduleAutoCollapse(delayMs = 6000L)
        }
    }

    /**
     * Updates subtitle text when AI assistant is speaking.
     */
    fun showAssistantSpeech(text: String) {
        post {
            cancelAutoCollapse()
            setVoiceState(JarvisVoiceState.RESPONDING)
            statusLabel.text = "Opera"
            statusLabel.setTextColor(Color.parseColor("#F472B6"))
            subtitleText.visibility = View.VISIBLE
            subtitleText.setTextColor(Color.parseColor("#FFF1B8"))
            subtitleText.text = text
            scheduleAutoCollapse(delayMs = 7000L)
        }
    }

    /**
     * Updates indicator and animations based on voice state.
     */
    fun setVoiceState(state: JarvisVoiceState) {
        post {
            when (state) {
                JarvisVoiceState.LISTENING -> {
                    spinAnimator?.cancel()
                    statusIndicator.visibility = View.VISIBLE
                    (statusIndicator.background as? GradientDrawable)?.setColor(Color.parseColor("#00E5FF"))
                    if (pulseAnimator?.isRunning != true) pulseAnimator?.start()
                    statusLabel.text = "Listening..."
                    statusLabel.setTextColor(Color.parseColor("#38BDF8"))
                }
                JarvisVoiceState.PROCESSING -> {
                    pulseAnimator?.cancel()
                    statusIndicator.alpha = 1.0f
                    (statusIndicator.background as? GradientDrawable)?.setColor(Color.parseColor("#F59E0B"))
                    statusIndicator.visibility = View.VISIBLE
                    if (spinAnimator?.isRunning != true) spinAnimator?.start()
                    statusLabel.text = "Thinking..."
                    statusLabel.setTextColor(Color.parseColor("#FCD34D"))
                }
                JarvisVoiceState.RESPONDING -> {
                    spinAnimator?.cancel()
                    pulseAnimator?.cancel()
                    statusIndicator.alpha = 1.0f
                    (statusIndicator.background as? GradientDrawable)?.setColor(Color.parseColor("#EC4899"))
                    statusIndicator.visibility = View.VISIBLE
                    statusLabel.text = "Speaking..."
                    statusLabel.setTextColor(Color.parseColor("#F472B6"))
                }
                JarvisVoiceState.IDLE -> {
                    spinAnimator?.cancel()
                    pulseAnimator?.cancel()
                    if (isOnlineMonitorActive && progressBadge.visibility != View.VISIBLE) {
                        applyOnlineGlowVisual()
                    } else {
                        onlineGlowAnimator?.cancel()
                        statusIndicator.scaleX = 1f
                        statusIndicator.scaleY = 1f
                        containerCard.alpha = 1f
                        statusIndicator.alpha = 0.5f
                        (statusIndicator.background as? GradientDrawable)?.setColor(Color.parseColor("#64748B"))
                        statusIndicator.visibility = View.VISIBLE
                        if (progressBadge.visibility != View.VISIBLE) {
                            statusLabel.text = customTitle
                            statusLabel.setTextColor(Color.parseColor("#94A3B8"))
                        }
                    }
                }
            }
        }
    }

    private fun scheduleAutoCollapse(delayMs: Long) {
        cancelAutoCollapse()
        autoCollapseRunnable = Runnable {
            subtitleText.visibility = View.GONE
            progressBadge.visibility = View.GONE
            progressTrack.visibility = View.GONE
            setVoiceState(JarvisVoiceState.IDLE)
        }
        mainHandler.postDelayed(autoCollapseRunnable!!, delayMs)
    }

    private fun cancelAutoCollapse() {
        autoCollapseRunnable?.let { mainHandler.removeCallbacks(it) }
        autoCollapseRunnable = null
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        cancelAutoCollapse()
        pulseAnimator?.cancel()
        spinAnimator?.cancel()
        onlineGlowAnimator?.cancel()
        taskGreenGlowAnimator?.cancel()
    }
}
