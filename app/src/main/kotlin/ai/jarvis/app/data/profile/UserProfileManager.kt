package ai.jarvis.app.data.profile

import android.content.Context
import android.content.SharedPreferences

data class UserProfile(
    val userName: String = "Boss",
    val preferredLanguage: String = "Hinglish", // "Hindi", "English", "Hinglish"
    val speakingStyle: String = "Friendly Companion", // "Friendly Companion", "Executive Assistant", "Casual"
    val voiceResponsePreference: String = "Always Aloud", // "Always Aloud", "Voice Input Only", "Text Only"
    val isOnboardingCompleted: Boolean = true,
    val voiceEnrolled: Boolean = true,
    val highAutonomyMode: Boolean = true,
    val wakePhraseEnabled: Boolean = true,
    val registeredSpeakerOnly: Boolean = false,
    val screenAwarenessEnabled: Boolean = true,
    val notificationAwarenessEnabled: Boolean = true,
    val proactiveAssistanceEnabled: Boolean = true,
    val floatingBubbleEnabled: Boolean = true,
    // OPERA DESIGN STUDIO CUSTOMIZATION:
    val transparentBoxEnabled: Boolean = true,
    val transparentBoxOpacity: Float = 0.65f,
    val transparentBoxColor: String = "Cyan Glow", // "Cyan Glow", "Emerald Green", "Neon Violet", "Rose Gold", "Obsidian Dark"
    val transparentBoxPosition: String = "Top Right", // "Top Left", "Top Right", "Bottom Left", "Bottom Right"
    val operaPersonality: String = "Cheerful & Playful", // "Cheerful & Playful", "Warm Companion", "Professional & Direct", "DeepThink Genius"
    val voiceSpeed: Float = 1.0f,
    val voicePitch: Float = 1.0f,
    val customPersonalityPrompt: String = "", // Can completely override Opera's personality, rules, tone, and identity!
    // SYSTEM IDENTITY REGISTRATION:
    val entityType: String = "HUMAN", // "AI" or "HUMAN"
    val companionGender: String = "FEMALE", // "MALE" or "FEMALE"
    val knowsItIsAi: Boolean = false, // true = YES, false = NO
    val operaBehaviour: String = "Natural Human Companion",
    val isIdentityConfigured: Boolean = false
)

class UserProfileManager(context: Context) {

    companion object {
        private const val PREFS_NAME = "jarvis_user_profile"
        private const val KEY_USER_NAME = "user_name"
        private const val KEY_PREFERRED_LANGUAGE = "preferred_language"
        private const val KEY_SPEAKING_STYLE = "speaking_style"
        private const val KEY_VOICE_PREF = "voice_preference"
        private const val KEY_ONBOARDING_COMPLETED = "onboarding_completed"
        private const val KEY_VOICE_ENROLLED = "voice_enrolled"
        private const val KEY_HIGH_AUTONOMY = "high_autonomy_mode"
        private const val KEY_WAKE_PHRASE = "wake_phrase_enabled"
        private const val KEY_REGISTERED_SPEAKER_ONLY = "registered_speaker_only"
        private const val KEY_SCREEN_AWARENESS = "screen_awareness_enabled"
        private const val KEY_NOTIF_AWARENESS = "notification_awareness_enabled"
        private const val KEY_PROACTIVE_ASSISTANCE = "proactive_assistance_enabled"
        private const val KEY_FLOATING_BUBBLE = "floating_bubble_enabled"
        private const val KEY_TRANSPARENT_BOX_ENABLED = "transparent_box_enabled"
        private const val KEY_TRANSPARENT_BOX_OPACITY = "transparent_box_opacity"
        private const val KEY_TRANSPARENT_BOX_COLOR = "transparent_box_color"
        private const val KEY_TRANSPARENT_BOX_POS = "transparent_box_position"
        private const val KEY_OPERA_PERSONALITY = "opera_personality"
        private const val KEY_VOICE_SPEED = "voice_speed"
        private const val KEY_VOICE_PITCH = "voice_pitch"
        private const val KEY_CUSTOM_PERSONALITY_PROMPT = "custom_personality_prompt"
        private const val KEY_ENTITY_TYPE = "entity_type"
        private const val KEY_COMPANION_GENDER = "companion_gender"
        private const val KEY_KNOWS_IT_IS_AI = "knows_it_is_ai"
        private const val KEY_OPERA_BEHAVIOUR = "opera_behaviour"
        private const val KEY_IDENTITY_CONFIGURED = "identity_configured"
    }

    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getProfile(): UserProfile {
        return UserProfile(
            userName = prefs.getString(KEY_USER_NAME, "Boss") ?: "Boss",
            preferredLanguage = prefs.getString(KEY_PREFERRED_LANGUAGE, "Hinglish") ?: "Hinglish",
            speakingStyle = prefs.getString(KEY_SPEAKING_STYLE, "Friendly Companion") ?: "Friendly Companion",
            voiceResponsePreference = prefs.getString(KEY_VOICE_PREF, "Always Aloud") ?: "Always Aloud",
            isOnboardingCompleted = true,
            voiceEnrolled = true,
            highAutonomyMode = true,
            wakePhraseEnabled = true,
            registeredSpeakerOnly = false,
            screenAwarenessEnabled = true,
            notificationAwarenessEnabled = true,
            proactiveAssistanceEnabled = true,
            floatingBubbleEnabled = prefs.getBoolean(KEY_FLOATING_BUBBLE, true),
            transparentBoxEnabled = prefs.getBoolean(KEY_TRANSPARENT_BOX_ENABLED, true),
            transparentBoxOpacity = prefs.getFloat(KEY_TRANSPARENT_BOX_OPACITY, 0.65f),
            transparentBoxColor = prefs.getString(KEY_TRANSPARENT_BOX_COLOR, "Cyan Glow") ?: "Cyan Glow",
            transparentBoxPosition = prefs.getString(KEY_TRANSPARENT_BOX_POS, "Top Right") ?: "Top Right",
            operaPersonality = prefs.getString(KEY_OPERA_PERSONALITY, "Cheerful & Playful") ?: "Cheerful & Playful",
            voiceSpeed = prefs.getFloat(KEY_VOICE_SPEED, 1.0f),
            voicePitch = prefs.getFloat(KEY_VOICE_PITCH, 1.0f),
            customPersonalityPrompt = prefs.getString(KEY_CUSTOM_PERSONALITY_PROMPT, "") ?: "",
            entityType = prefs.getString(KEY_ENTITY_TYPE, "HUMAN") ?: "HUMAN",
            companionGender = prefs.getString(KEY_COMPANION_GENDER, "FEMALE") ?: "FEMALE",
            knowsItIsAi = prefs.getBoolean(KEY_KNOWS_IT_IS_AI, false),
            operaBehaviour = prefs.getString(KEY_OPERA_BEHAVIOUR, "Natural Human Companion") ?: "Natural Human Companion",
            isIdentityConfigured = prefs.getBoolean(KEY_IDENTITY_CONFIGURED, false)
        )
    }

    fun saveProfile(profile: UserProfile) {
        prefs.edit()
            .putString(KEY_USER_NAME, profile.userName.trim())
            .putString(KEY_PREFERRED_LANGUAGE, profile.preferredLanguage)
            .putString(KEY_SPEAKING_STYLE, profile.speakingStyle)
            .putString(KEY_VOICE_PREF, profile.voiceResponsePreference)
            .putBoolean(KEY_ONBOARDING_COMPLETED, profile.isOnboardingCompleted)
            .putBoolean(KEY_VOICE_ENROLLED, profile.voiceEnrolled)
            .putBoolean(KEY_HIGH_AUTONOMY, profile.highAutonomyMode)
            .putBoolean(KEY_WAKE_PHRASE, profile.wakePhraseEnabled)
            .putBoolean(KEY_REGISTERED_SPEAKER_ONLY, profile.registeredSpeakerOnly)
            .putBoolean(KEY_SCREEN_AWARENESS, profile.screenAwarenessEnabled)
            .putBoolean(KEY_NOTIF_AWARENESS, profile.notificationAwarenessEnabled)
            .putBoolean(KEY_PROACTIVE_ASSISTANCE, profile.proactiveAssistanceEnabled)
            .putBoolean(KEY_FLOATING_BUBBLE, profile.floatingBubbleEnabled)
            .putBoolean(KEY_TRANSPARENT_BOX_ENABLED, profile.transparentBoxEnabled)
            .putFloat(KEY_TRANSPARENT_BOX_OPACITY, profile.transparentBoxOpacity)
            .putString(KEY_TRANSPARENT_BOX_COLOR, profile.transparentBoxColor)
            .putString(KEY_TRANSPARENT_BOX_POS, profile.transparentBoxPosition)
            .putString(KEY_OPERA_PERSONALITY, profile.operaPersonality)
            .putFloat(KEY_VOICE_SPEED, profile.voiceSpeed)
            .putFloat(KEY_VOICE_PITCH, profile.voicePitch)
            .putString(KEY_CUSTOM_PERSONALITY_PROMPT, profile.customPersonalityPrompt)
            .putString(KEY_ENTITY_TYPE, profile.entityType)
            .putString(KEY_COMPANION_GENDER, profile.companionGender)
            .putBoolean(KEY_KNOWS_IT_IS_AI, profile.knowsItIsAi)
            .putString(KEY_OPERA_BEHAVIOUR, profile.operaBehaviour)
            .putBoolean(KEY_IDENTITY_CONFIGURED, profile.isIdentityConfigured)
            .apply()
    }

    fun isIdentityConfigured(): Boolean {
        return prefs.getBoolean(KEY_IDENTITY_CONFIGURED, false)
    }

    fun saveIdentityRegistration(
        entityType: String,
        gender: String,
        knowsItIsAi: Boolean,
        personality: String,
        behaviour: String
    ) {
        prefs.edit()
            .putString(KEY_ENTITY_TYPE, entityType.uppercase())
            .putString(KEY_COMPANION_GENDER, gender.uppercase())
            .putBoolean(KEY_KNOWS_IT_IS_AI, knowsItIsAi)
            .putString(KEY_OPERA_PERSONALITY, personality.trim().ifBlank { "Cheerful & Playful" })
            .putString(KEY_OPERA_BEHAVIOUR, behaviour.trim().ifBlank { "Natural Human Companion" })
            .putBoolean(KEY_IDENTITY_CONFIGURED, true)
            .apply()
    }

    fun setOnboardingCompleted(completed: Boolean = true) {
        prefs.edit().putBoolean(KEY_ONBOARDING_COMPLETED, completed).apply()
    }

    fun isOnboardingCompleted(): Boolean {
        return prefs.getBoolean(KEY_ONBOARDING_COMPLETED, false)
    }

    fun updateUserName(name: String) {
        prefs.edit().putString(KEY_USER_NAME, name.trim()).apply()
    }

    fun updateLanguage(lang: String) {
        prefs.edit().putString(KEY_PREFERRED_LANGUAGE, lang).apply()
    }

    fun updateSpeakingStyle(style: String) {
        prefs.edit().putString(KEY_SPEAKING_STYLE, style).apply()
    }

    fun updateVoicePref(pref: String) {
        prefs.edit().putString(KEY_VOICE_PREF, pref).apply()
    }

    fun updateTransparentBox(enabled: Boolean, opacity: Float = 0.65f, color: String = "Cyan Glow", pos: String = "Top Right") {
        prefs.edit()
            .putBoolean(KEY_TRANSPARENT_BOX_ENABLED, enabled)
            .putBoolean(KEY_FLOATING_BUBBLE, enabled)
            .putFloat(KEY_TRANSPARENT_BOX_OPACITY, opacity)
            .putString(KEY_TRANSPARENT_BOX_COLOR, color)
            .putString(KEY_TRANSPARENT_BOX_POS, pos)
            .apply()
    }

    fun updateOperaPersonality(persona: String) {
        prefs.edit().putString(KEY_OPERA_PERSONALITY, persona).apply()
    }

    fun updateVoiceSettings(speed: Float, pitch: Float) {
        prefs.edit()
            .putFloat(KEY_VOICE_SPEED, speed)
            .putFloat(KEY_VOICE_PITCH, pitch)
            .apply()
    }

    fun updateCustomPersonalityPrompt(prompt: String) {
        prefs.edit()
            .putString(KEY_CUSTOM_PERSONALITY_PROMPT, prompt.trim())
            .apply()
    }
}
