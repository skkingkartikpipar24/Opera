package ai.jarvis.app.floating

import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.SurfaceTexture
import android.graphics.Typeface
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.GradientDrawable
import android.media.MediaPlayer
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.Surface
import android.view.TextureView
import android.view.View
import android.view.animation.AccelerateDecelerateInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import ai.jarvis.app.R
import ai.jarvis.app.model.JarvisVoiceState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.io.File

/**
 * Free-Floating Full-Body AI Character Overlay.
 *
 * Zero boxes, zero cards, zero borders, zero circular/rectangular frames.
 * The character itself IS the interactive floating element:
 * - Extracted full-body transparent PNG (or custom Image / GIF / Video pose)
 * - Subtle continuous up-and-down floating animation + floating shadow beneath shoes
 * - Soft neon-purple ambient glow (switches to emerald-green glow while tasks/watcher run)
 * - Progressive word-by-word speech near her mouth as she speaks
 */
class FloatingCaptionView(context: Context) : FrameLayout(context) {

    private val density = context.resources.displayMetrics.density
    private fun dp(v: Float) = (v * density).toInt()
    private fun dpF(v: Float) = v * density

    private val mainHandler = Handler(Looper.getMainLooper())
    private val viewScope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private val charManager = FloatingCharacterManager.getInstance(context)

    private val characterContainer: FrameLayout
    private val glowView: View
    private val shadowView: View
    private val characterImageView: ImageView
    private val characterVideoView: TextureView
    private val speechText: TextView

    private var mediaPlayer: MediaPlayer? = null
    private var currentVideoPath: String? = null
    private var currentLoadedKey: String = ""

    private var floatAnimator: ObjectAnimator? = null
    private var shadowAnimator: ValueAnimator? = null
    private var glowAnimator: ValueAnimator? = null
    private var isOnlineMonitorActive: Boolean = false
    private var isTaskGreenGlowActive: Boolean = false
    private var isHoveredOrPressed: Boolean = false
    private var currentVoiceState: JarvisVoiceState = JarvisVoiceState.IDLE

    private var speechStreamRunnable: Runnable? = null
    private var autoHideSpeechRunnable: Runnable? = null
    private var blinkRunnable: Runnable? = null
    private var gifFrameRunnable: Runnable? = null
    private var gifFrames: List<Pair<android.graphics.Bitmap, Int>> = emptyList()
    private var gifFrameIdx: Int = 0

    init {
        setBackgroundColor(Color.TRANSPARENT)
        clipChildren = false
        clipToPadding = false
        layoutParams = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT)

        val rootRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.TOP
            setBackgroundColor(Color.TRANSPARENT)
            clipChildren = false
            clipToPadding = false
            layoutParams = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT)
        }

        // Character layer: Shadow + Ambient Silhouette Glow + Character Image/GIF/Video
        val charW = dp(92f)
        val charH = dp(248f)
        characterContainer = FrameLayout(context).apply {
            setBackgroundColor(Color.TRANSPARENT)
            clipChildren = false
            clipToPadding = false
            layoutParams = LinearLayout.LayoutParams(charW, charH + dp(18f))
        }

        // 1. Subtle floating shadow beneath shoes
        shadowView = View(context).apply {
            val sw = dp(62f)
            val sh = dp(12f)
            layoutParams = LayoutParams(sw, sh, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply {
                bottomMargin = dp(2f)
            }
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(Color.argb(115, 18, 6, 36), Color.TRANSPARENT)
            ).apply {
                shape = GradientDrawable.OVAL
                gradientType = GradientDrawable.RADIAL_GRADIENT
                gradientRadius = dpF(32f)
                colors = intArrayOf(Color.argb(120, 12, 4, 28), Color.TRANSPARENT)
            }
        }
        characterContainer.addView(shadowView)

        // 2. Soft neon-purple ambient glow directly behind character silhouette (no box/border)
        glowView = View(context).apply {
            layoutParams = LayoutParams(charW, charH, Gravity.TOP or Gravity.CENTER_HORIZONTAL)
            background = createRadialGlowDrawable(isGreen = false, alphaPeak = 82)
        }
        characterContainer.addView(glowView)

        // 3. Extracted transparent full-body character (or custom Image/GIF)
        characterImageView = ImageView(context).apply {
            layoutParams = LayoutParams(charW, charH, Gravity.TOP or Gravity.CENTER_HORIZONTAL)
            scaleType = ImageView.ScaleType.FIT_CENTER
            setBackgroundColor(Color.TRANSPARENT)
            setImageResource(R.drawable.opera_char_idle)
        }
        characterContainer.addView(characterImageView)

        // 4. Optional looping Video pose layer
        characterVideoView = TextureView(context).apply {
            layoutParams = LayoutParams(charW, charH, Gravity.TOP or Gravity.CENTER_HORIZONTAL)
            isOpaque = false
            visibility = View.GONE
        }
        characterContainer.addView(characterVideoView)

        // 5. Progressive streaming speech right beside her mouth/head on the LEFT (fixed width + INVISIBLE when silent so avatar NEVER moves!)
        speechText = TextView(context).apply {
            val speechW = dp(170f)
            layoutParams = LinearLayout.LayoutParams(
                speechW,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(20f)
                rightMargin = dp(4f)
            }
            gravity = Gravity.END
            textSize = 11.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            setTextColor(Color.WHITE)
            setShadowLayer(dpF(4f), 0f, dpF(1.5f), Color.argb(235, 8, 4, 18))
            setBackgroundColor(Color.TRANSPARENT)
            isClickable = false
            isFocusable = false
            visibility = View.INVISIBLE
        }
        rootRow.addView(speechText)
        rootRow.addView(characterContainer)

        addView(rootRow)

        setupAnimations()
        observeCharacterPoses()
        scheduleNextBlink()
    }

    private fun createRadialGlowDrawable(isGreen: Boolean, alphaPeak: Int): GradientDrawable {
        val centerColor = if (isGreen) {
            Color.argb(alphaPeak, 16, 235, 129) // Neon Emerald Green
        } else {
            Color.argb(alphaPeak, 168, 85, 247) // Neon Purple
        }
        val midColor = if (isGreen) {
            Color.argb((alphaPeak * 0.42f).toInt(), 16, 185, 129)
        } else {
            Color.argb((alphaPeak * 0.42f).toInt(), 124, 58, 237)
        }
        return GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            gradientType = GradientDrawable.RADIAL_GRADIENT
            gradientRadius = dpF(88f)
            colors = intArrayOf(centerColor, midColor, Color.TRANSPARENT)
        }
    }

    private fun setupAnimations() {
        // Subtle continuous up-and-down floating animation
        floatAnimator = ObjectAnimator.ofFloat(characterImageView, View.TRANSLATION_Y, dpF(-6f), dpF(6f)).apply {
            duration = 2300L
            interpolator = AccelerateDecelerateInterpolator()
            repeatMode = ValueAnimator.REVERSE
            repeatCount = ValueAnimator.INFINITE
            addUpdateListener { anim ->
                val ty = anim.animatedValue as Float
                characterVideoView.translationY = ty
                glowView.translationY = ty
                // Shadow subtly shrinks as character floats higher
                val norm = (ty + dpF(6f)) / dpF(12f) // 0 (top) .. 1 (bottom)
                val sScale = 0.86f + norm * 0.18f
                shadowView.scaleX = sScale
                shadowView.alpha = 0.65f + norm * 0.35f
            }
            start()
        }

        // Soft ambient purple / green glow breathing
        glowAnimator = ValueAnimator.ofFloat(0.65f, 1.0f).apply {
            duration = 1600L
            repeatMode = ValueAnimator.REVERSE
            repeatCount = ValueAnimator.INFINITE
            addUpdateListener { anim ->
                val v = anim.animatedValue as Float
                val boost = if (isHoveredOrPressed) 1.32f else 1.0f
                glowView.alpha = (v * (if (isTaskGreenGlowActive || isOnlineMonitorActive) 0.98f else 0.78f) * boost).coerceAtMost(1f)
            }
            start()
        }
    }

    override fun onHoverEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_HOVER_ENTER -> setHoverGlow(true)
            MotionEvent.ACTION_HOVER_EXIT -> setHoverGlow(false)
        }
        return super.onHoverEvent(event)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> setHoverGlow(true)
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> setHoverGlow(false)
        }
        return super.onTouchEvent(event)
    }

    private fun setHoverGlow(active: Boolean) {
        if (isHoveredOrPressed == active) return
        isHoveredOrPressed = active
        val targetScale = if (active) 1.05f else 1.0f
        characterContainer.animate().scaleX(targetScale).scaleY(targetScale).setDuration(140L).start()
        refreshGlowAppearance()
    }

    private fun refreshGlowAppearance() {
        val greenActive = isTaskGreenGlowActive || isOnlineMonitorActive
        val peak = when {
            greenActive -> 135
            isHoveredOrPressed -> 125
            else -> 82
        }
        glowView.background = createRadialGlowDrawable(isGreen = greenActive, alphaPeak = peak)
    }

    private fun observeCharacterPoses() {
        viewScope.launch {
            charManager.posesVersion.collect {
                applyBestPoseForCurrentState()
            }
        }
        viewScope.launch {
            charManager.characterScale.collect { s ->
                applyCharacterScale(s)
            }
        }
    }

    fun applyCharacterScale(scale: Float) {
        val s = scale.coerceIn(0.55f, 2.2f)
        val charW = dp(92f * s)
        val charH = dp(248f * s)
        characterContainer.layoutParams = (characterContainer.layoutParams as LinearLayout.LayoutParams).apply {
            width = charW
            height = charH + dp(18f * s)
        }
        glowView.layoutParams = (glowView.layoutParams as LayoutParams).apply {
            width = charW
            height = charH
        }
        characterImageView.layoutParams = (characterImageView.layoutParams as LayoutParams).apply {
            width = charW
            height = charH
        }
        characterVideoView.layoutParams = (characterVideoView.layoutParams as LayoutParams).apply {
            width = charW
            height = charH
        }
        shadowView.layoutParams = (shadowView.layoutParams as LayoutParams).apply {
            width = dp(62f * s)
            height = dp(12f * s)
        }
        requestLayout()
    }

    private fun resolveTargetFeeling(): String {
        val active = charManager.activeFeeling.value
        if (active != "idle") return active
        return when {
            isTaskGreenGlowActive -> "working"
            currentVoiceState == JarvisVoiceState.LISTENING -> "listening"
            currentVoiceState == JarvisVoiceState.RESPONDING -> "speaking"
            currentVoiceState == JarvisVoiceState.PROCESSING -> "working"
            else -> "idle"
        }
    }

    private fun applyBestPoseForCurrentState(forceFeeling: String? = null) {
        val targetFeeling = forceFeeling ?: resolveTargetFeeling()
        val entry = charManager.getPose(targetFeeling) ?: charManager.getPose("idle")
        val key = "${entry?.feeling ?: "default"}:${entry?.filePath ?: "builtin"}:${entry?.mediaType}"
        if (key == currentLoadedKey) return
        currentLoadedKey = key

        if (entry == null || !File(entry.filePath).exists()) {
            stopVideo()
            characterVideoView.visibility = View.GONE
            characterImageView.visibility = View.VISIBLE
            characterImageView.setImageResource(R.drawable.opera_char_idle)
            return
        }

        when (entry.mediaType) {
            PoseMediaType.IMAGE -> {
                stopVideo()
                stopGifPlayback()
                characterVideoView.visibility = View.GONE
                characterImageView.visibility = View.VISIBLE
                val bmp = BitmapFactory.decodeFile(entry.filePath)
                if (bmp != null) characterImageView.setImageBitmap(bmp)
                else characterImageView.setImageResource(R.drawable.opera_char_idle)
            }
            PoseMediaType.GIF -> {
                stopVideo()
                stopGifPlayback()
                characterVideoView.visibility = View.GONE
                characterImageView.visibility = View.VISIBLE
                viewScope.launch {
                    val frames = charManager.decodeGifFrames(entry.filePath, entry.removeBlackBg)
                    if (frames.isNotEmpty()) {
                        gifFrames = frames
                        gifFrameIdx = 0
                        startGifPlayback()
                    } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        try {
                            val source = ImageDecoder.createSource(File(entry.filePath))
                            val drawable = ImageDecoder.decodeDrawable(source)
                            characterImageView.setImageDrawable(drawable)
                            if (drawable is AnimatedImageDrawable) drawable.start()
                        } catch (_: Exception) {
                            val bmp = BitmapFactory.decodeFile(entry.filePath)
                            if (bmp != null) characterImageView.setImageBitmap(bmp)
                        }
                    }
                }
            }
            PoseMediaType.VIDEO -> {
                stopGifPlayback()
                characterImageView.visibility = View.GONE
                characterVideoView.visibility = View.VISIBLE
                playLoopingVideo(entry.filePath)
            }
        }
    }

    private fun playLoopingVideo(path: String) {
        if (currentVideoPath == path && mediaPlayer?.isPlaying == true) return
        stopVideo()
        currentVideoPath = path
        if (characterVideoView.isAvailable && characterVideoView.surfaceTexture != null) {
            startMediaPlayerOnSurface(Surface(characterVideoView.surfaceTexture), path)
        } else {
            characterVideoView.surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                override fun onSurfaceTextureAvailable(st: SurfaceTexture, w: Int, h: Int) {
                    startMediaPlayerOnSurface(Surface(st), path)
                }
                override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, w: Int, h: Int) {}
                override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean {
                    stopVideo()
                    return true
                }
                override fun onSurfaceTextureUpdated(st: SurfaceTexture) {}
            }
        }
    }

    private fun startMediaPlayerOnSurface(surface: Surface, path: String) {
        try {
            mediaPlayer = MediaPlayer().apply {
                setDataSource(path)
                setSurface(surface)
                isLooping = true
                setVolume(0f, 0f)
                setOnPreparedListener { it.start() }
                prepareAsync()
            }
        } catch (_: Exception) {
            stopVideo()
            characterVideoView.visibility = View.GONE
            characterImageView.visibility = View.VISIBLE
            characterImageView.setImageResource(R.drawable.opera_char_idle)
        }
    }

    private fun startGifPlayback() {
        gifFrameRunnable?.let { mainHandler.removeCallbacks(it) }
        val r = object : Runnable {
            override fun run() {
                if (gifFrames.isEmpty()) return
                val (bmp, delayMs) = gifFrames[gifFrameIdx % gifFrames.size]
                if (!bmp.isRecycled) {
                    characterImageView.setImageBitmap(bmp)
                }
                gifFrameIdx = (gifFrameIdx + 1) % gifFrames.size
                mainHandler.postDelayed(this, delayMs.toLong())
            }
        }
        gifFrameRunnable = r
        mainHandler.post(r)
    }

    private fun stopGifPlayback() {
        gifFrameRunnable?.let { mainHandler.removeCallbacks(it) }
        gifFrameRunnable = null
        gifFrames.forEach { (bmp, _) ->
            try { if (!bmp.isRecycled) bmp.recycle() } catch (_: Exception) {}
        }
        gifFrames = emptyList()
    }

    private fun stopVideo() {
        currentVideoPath = null
        try {
            mediaPlayer?.stop()
            mediaPlayer?.release()
        } catch (_: Exception) {}
        mediaPlayer = null
    }

    private fun scheduleNextBlink() {
        blinkRunnable?.let { mainHandler.removeCallbacks(it) }
        val r = Runnable {
            val isIdle = currentVoiceState == JarvisVoiceState.IDLE && !isTaskGreenGlowActive
            val blinkPose = charManager.getPose("blink")
            if (isIdle && blinkPose != null && charManager.activeFeeling.value == "idle") {
                applyBestPoseForCurrentState(forceFeeling = "blink")
                mainHandler.postDelayed({
                    applyBestPoseForCurrentState(forceFeeling = "idle")
                    scheduleNextBlink()
                }, 170L)
            } else {
                scheduleNextBlink()
            }
        }
        blinkRunnable = r
        mainHandler.postDelayed(r, 4200L)
    }

    /**
     * Progressive word-by-word speech text right beside her mouth.
     */
    private fun streamSpeechNearMouth(fullText: String, color: Int, isAssistant: Boolean) {
        speechStreamRunnable?.let { mainHandler.removeCallbacks(it) }
        autoHideSpeechRunnable?.let { mainHandler.removeCallbacks(it) }

        val words = fullText.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (words.isEmpty()) {
            speechText.visibility = View.INVISIBLE
            return
        }

        speechText.setTextColor(color)
        speechText.visibility = View.VISIBLE

        if (!isAssistant || words.size <= 3) {
            speechText.text = words.joinToString(" ")
            scheduleHideSpeech(3800L)
            return
        }

        var idx = 0
        val step = object : Runnable {
            override fun run() {
                idx = (idx + 2).coerceAtMost(words.size)
                val windowStart = (idx - 10).coerceAtLeast(0)
                speechText.text = words.subList(windowStart, idx).joinToString(" ")
                if (idx < words.size) {
                    mainHandler.postDelayed(this, 115L)
                } else {
                    scheduleHideSpeech(3500L)
                }
            }
        }
        speechStreamRunnable = step
        mainHandler.post(step)
    }

    private fun scheduleHideSpeech(delayMs: Long) {
        autoHideSpeechRunnable?.let { mainHandler.removeCallbacks(it) }
        val r = Runnable {
            speechText.visibility = View.INVISIBLE
            speechText.text = ""
        }
        autoHideSpeechRunnable = r
        mainHandler.postDelayed(r, delayMs)
    }

    fun applyLiveUiConfig(cfg: ai.jarvis.app.selfmod.LiveUiConfig) {
        post {
            applyBestPoseForCurrentState()
        }
    }

    fun applyCustomDesign(opacity: Float = 0.65f, colorTheme: String = "Purple Glow") {
        post { refreshGlowAppearance() }
    }

    fun updateProgress(percent: Int?, label: String = "") {
        post {
            if (percent == null) {
                if (isTaskGreenGlowActive) {
                    isTaskGreenGlowActive = false
                    refreshGlowAppearance()
                    applyBestPoseForCurrentState()
                }
                return@post
            }
            val clamped = percent.coerceIn(0, 100)
            if (clamped < 100) {
                if (!isTaskGreenGlowActive) {
                    isTaskGreenGlowActive = true
                    refreshGlowAppearance()
                    applyBestPoseForCurrentState()
                }
                if (label.isNotBlank()) {
                    speechText.setTextColor(Color.parseColor("#A7F3D0"))
                    speechText.text = "$label ($clamped%)"
                    speechText.visibility = View.VISIBLE
                }
            } else {
                isTaskGreenGlowActive = false
                refreshGlowAppearance()
                applyBestPoseForCurrentState()
                scheduleHideSpeech(1800L)
            }
        }
    }

    fun setMonitorOnline(online: Boolean, summary: String = "") {
        post {
            isOnlineMonitorActive = online
            refreshGlowAppearance()
            if (online && summary.isNotBlank()) {
                speechText.setTextColor(Color.parseColor("#6EE7B7"))
                speechText.text = summary
                speechText.visibility = View.VISIBLE
            } else if (!online && !isTaskGreenGlowActive) {
                scheduleHideSpeech(1200L)
            }
        }
    }

    fun showUserSpeech(text: String) {
        post {
            if (text.isNotBlank()) {
                streamSpeechNearMouth(text, Color.parseColor("#DDD6FE"), isAssistant = false)
            }
        }
    }

    fun showAssistantSpeech(text: String) {
        post {
            if (text.isNotBlank()) {
                streamSpeechNearMouth(text, Color.WHITE, isAssistant = true)
            }
        }
    }

    fun setVoiceState(state: JarvisVoiceState) {
        post {
            currentVoiceState = state
            applyBestPoseForCurrentState()
            refreshGlowAppearance()
        }
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        floatAnimator?.cancel()
        shadowAnimator?.cancel()
        glowAnimator?.cancel()
        speechStreamRunnable?.let { mainHandler.removeCallbacks(it) }
        autoHideSpeechRunnable?.let { mainHandler.removeCallbacks(it) }
        blinkRunnable?.let { mainHandler.removeCallbacks(it) }
        stopGifPlayback()
        stopVideo()
        viewScope.cancel()
    }
}
