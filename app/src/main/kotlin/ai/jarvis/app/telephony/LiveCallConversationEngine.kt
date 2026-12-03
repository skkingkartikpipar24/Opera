package ai.jarvis.app.telephony

import android.content.Context
import android.media.AudioManager
import android.util.Log
import ai.jarvis.app.gemini.GeminiApiClient
import ai.jarvis.app.service.voice.JarvisVoiceManager

class LiveCallConversationEngine(
    private val context: Context,
    private val geminiClient: GeminiApiClient,
    private val voiceManager: JarvisVoiceManager,
    val incomingCallHandler: IncomingCallHandler = IncomingCallHandler(context),
    val callStateManager: CallStateManager = CallStateManager(context)
) {

    companion object {
        private const val TAG = "LiveCallConvEngine"
        private const val PREFS_NAME = "jarvis_call_prefs"
        private const val KEY_AUTO_TAKEOVER = "key_auto_call_takeover"

        @Volatile
        var instance: LiveCallConversationEngine? = null
            private set
    }

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    var isAutoTakeoverEnabled: Boolean
        get() = prefs.getBoolean(KEY_AUTO_TAKEOVER, false)
        set(value) = prefs.edit().putBoolean(KEY_AUTO_TAKEOVER, value).apply()

    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private var isLiveCallAiActive: Boolean = false
    private var currentCallerName: String = "Caller"
    private var callTurnsTaken: Int = 0

    init {
        instance = this
        callStateManager.setCallListeners(
            onRinging = { number ->
                val caller = incomingCallHandler.resolveCaller(number)
                currentCallerName = caller
                onIncomingCallRinging(caller)
            },
            onActive = {
                onCallConnected()
            },
            onDisconnected = {
                onCallEnded()
            }
        )
    }

    fun onIncomingCallRinging(caller: String) {
        val scope = incomingCallHandler.getActiveCallScope()
        if (isAutoTakeoverEnabled || (scope != null && !scope.isExpired && (scope.authorizedContact.contains(caller, ignoreCase = true) || caller.contains(scope.authorizedContact, ignoreCase = true)))) {
            Log.i(TAG, "Auto-takeover or authorized call from '$caller'. Answering call for AI conversation...")
            incomingCallHandler.answerCall()
        } else {
            Log.i(TAG, "Incoming call from '$caller'. Announcing to user...")
            voiceManager.speak("Sir, $caller ka phone aa raha hai. Call uthane ke liye kahiye 'Call uthao' ya 'Takeover karo'.")
        }
    }

    fun onCallConnected() {
        val scope = incomingCallHandler.getActiveCallScope() ?: CallScope(
            authorizedContact = currentCallerName,
            purpose = "Taking a message for the user",
            maxTurns = 5
        )
        startAiReceptionistConversation(scope)
    }

    private fun onCallEnded() {
        if (isLiveCallAiActive) {
            handoverToUser("Call has ended.")
        }
    }

    /**
     * Starts AI receptionist conversation on speakerphone.
     */
    fun startAiReceptionistConversation(scope: CallScope) {
        isLiveCallAiActive = true
        callTurnsTaken = 0

        // Enable speakerphone so caller hears assistant and assistant mic captures caller
        try {
            audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
            audioManager.isSpeakerphoneOn = true
        } catch (_: Exception) {}

        // Mandatory AI disclosure greeting
        val opening = "Hello! Main AI assistant JARVIS bol raha hoon. Abhi phone speaker par hai. Kripya bataiye, kya baat thi?"
        voiceManager.speak(opening)
    }

    /**
     * Processes spoken input received from caller during active call.
     */
    suspend fun onCallerSpoke(callerText: String) {
        if (!isLiveCallAiActive) return
        callTurnsTaken++

        val scope = incomingCallHandler.getActiveCallScope()
        val purpose = scope?.purpose ?: "General inquiry"

        // Safety Filter: Check for sensitive requests
        val lower = callerText.lowercase()
        if (lower.contains("password") || lower.contains("otp") || lower.contains("pin") || lower.contains("paisa") || lower.contains("money")) {
            val safetyReply = "Yeh jankari main share nahi kar sakta. Main phone handover kar raha hoon."
            voiceManager.speak(safetyReply) {
                handoverToUser("Sensitive information requested by caller.")
            }
            return
        }

        // Generate response using Gemini
        val systemPrompt = "You are JARVIS, speaking on a phone call. The user authorized you to discuss: '$purpose'. Be polite, natural, 1 short sentence, in Hinglish. Never make commitments or invent facts."
        val prompt = "Caller said: '$callerText'. Generate appropriate reply."
        val reply = geminiClient.generateText(prompt, systemPrompt)
        val speakText = if (reply.isNotBlank()) reply else "Theek hai, main yeh note kar leta hoon."

        voiceManager.speak(speakText)

        if (callTurnsTaken >= (scope?.maxTurns ?: 4)) {
            handoverToUser("Authorized conversation limit reached.")
        }
    }

    /**
     * Immediately halts AI speech and transfers call control to user.
     * Does NOT disconnect the telephone call.
     */
    fun handoverToUser(reason: String) {
        if (!isLiveCallAiActive) return
        isLiveCallAiActive = false
        voiceManager.stopSpeaking()
        incomingCallHandler.clearCallScope()
        Log.i(TAG, "Live call handed over to user. Reason: $reason")
        voiceManager.speak("Main baat band kar rahi hoon, aap baat kar lijiye 🌸")
    }

    fun isAiActiveOnCall(): Boolean = isLiveCallAiActive
}
