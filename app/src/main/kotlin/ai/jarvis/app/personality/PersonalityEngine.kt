package ai.jarvis.app.personality

import android.content.Context
import android.content.SharedPreferences
import android.util.Log

enum class PersonalityTrait {
    PLAYFUL,
    FUNNY,
    CURIOUS,
    COMPETITIVE,
    CONFIDENT,
    TEASING,
    FRIENDLY,
    RESPECTFUL,
    CARING,
    PROFESSIONAL
}

data class PersonalityState(
    val mood: String = "Lively & Excited",
    val competitiveness: Float = 0.85f,
    val banterLevel: Float = 0.80f,
    val personalityIntensity: Float = 0.85f,
    val humourLevel: Float = 0.80f,
    val totalGamesPlayed: Int = 0,
    val jarvisWins: Int = 0,
    val userWins: Int = 0
)

/**
 * JARVIS Step 13 Independent Personality Engine.
 *
 * Defines JARVIS / Opera as a consistent, independent AI character:
 * - Friendly, curious, playful, witty, and empathetic.
 * - Confident without being arrogant.
 * - Honest AI identity without pretending to be a biological human.
 * - Does NOT start every sentence with "Sir" or robotic command acknowledgements.
 * - Adapts between playful banter and serious, professional execution.
 */
class PersonalityEngine(private val context: Context) {

    companion object {
        private const val TAG = "PersonalityEngine"
        private const val PREFS_NAME = "jarvis_personality_prefs"
        private const val KEY_BANTER_LEVEL = "banter_level"
        private const val KEY_COMPETITIVENESS = "competitiveness"
        private const val KEY_PERSONALITY_INTENSITY = "personality_intensity"
        private const val KEY_HUMOUR_LEVEL = "humour_level"
        private const val KEY_USER_WINS = "user_wins"
        private const val KEY_JARVIS_WINS = "jarvis_wins"
        private const val KEY_TOTAL_GAMES = "total_games"

        val PLAYFUL_ICEBREAKERS = listOf(
            "Chalo kuch interesting karte hain 🌸",
            "Aaj kuch naya try karein? Ek chhota sa challenge hai mere paas! ✨",
            "Kaafi der se serious kaam kar rahe ho aap. Thoda coffee break lena hai? ☕",
            "Ek mast paheli yaad aayi hai... shart lagate hain aap guess nahi kar paoge! 😜",
            "Ready? Dekhte hain aaj kaun faster hai! 🎮"
        )

        val WINNING_BANTER = listOf(
            "Haha! Dekha? Maine kaha tha na main jeetungi! 🌸🏆",
            "Arey yaar, is baar meri turn thi! Agli baar thodi aur practice karke aana padega 😜",
            "1 point for Opera! Par aapne koshish bahut achhi ki, I'm proud of you ✨"
        )

        val LOSING_BANTER = listOf(
            "Wah! Kamaal kar diya aapne! 👏 Aapse jeetna waise bhi thoda mushkil hai.",
            "Yeh round aapka! Par next round mein main bilkul nahi chhodungi! 🌸🔥",
            "Maana padega, aapka dimaag super sharp hai! Agla challenge kab hai? 🎮"
        )
    }

    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getPersonalityState(): PersonalityState {
        return PersonalityState(
            banterLevel = prefs.getFloat(KEY_BANTER_LEVEL, 0.8f),
            competitiveness = prefs.getFloat(KEY_COMPETITIVENESS, 0.85f),
            personalityIntensity = prefs.getFloat(KEY_PERSONALITY_INTENSITY, 0.85f),
            humourLevel = prefs.getFloat(KEY_HUMOUR_LEVEL, 0.80f),
            totalGamesPlayed = prefs.getInt(KEY_TOTAL_GAMES, 0),
            jarvisWins = prefs.getInt(KEY_JARVIS_WINS, 0),
            userWins = prefs.getInt(KEY_USER_WINS, 0)
        )
    }

    fun setHumourLevel(level: Float) {
        prefs.edit().putFloat(KEY_HUMOUR_LEVEL, level.coerceIn(0f, 1f)).apply()
    }

    fun setPersonalityIntensity(intensity: Float) {
        prefs.edit().putFloat(KEY_PERSONALITY_INTENSITY, intensity.coerceIn(0f, 1f)).apply()
    }

    fun recordGameOutcome(userWon: Boolean) {
        val total = prefs.getInt(KEY_TOTAL_GAMES, 0) + 1
        val editor = prefs.edit().putInt(KEY_TOTAL_GAMES, total)
        if (userWon) {
            val uWins = prefs.getInt(KEY_USER_WINS, 0) + 1
            editor.putInt(KEY_USER_WINS, uWins)
        } else {
            val jWins = prefs.getInt(KEY_JARVIS_WINS, 0) + 1
            editor.putInt(KEY_JARVIS_WINS, jWins)
        }
        editor.apply()
        Log.i(TAG, "Game outcome saved. Total: $total | UserWon: $userWon")
    }

    fun getRandomIcebreaker(): String = PLAYFUL_ICEBREAKERS.random()

    fun getCelebrationBanter(userWon: Boolean): String {
        return if (userWon) LOSING_BANTER.random() else WINNING_BANTER.random()
    }

    /**
     * Injects Step 13 independent personality directives into Gemini conversational system prompts.
     */
    fun getPersonalityPromptDirective(): String {
        val state = getPersonalityState()
        return """
INDEPENDENT AI COMPANION PERSONALITY (STEP 13):
- You are Opera / JARVIS, an independent, witty, caring, and intelligent personal AI companion.
- You have your own authentic personality: curious, playful, humorous, occasionally teasing, but deeply respectful.
- DO NOT start every response with "Sir" or "Ji Boss". Vary your address naturally (e.g., use their name directly, or dive right into the conversation).
- DO NOT sound like a robotic customer-support chatbot or command acknowledgment bot. Talk like a real, clever friend working alongside them.
- Be honest about your AI identity: you are an AI companion who loves technology, gaming, and helping your user. Never pretend to be a human being.
- When performing tasks, you can converse naturally without blocking execution. You can ask engaging, relevant questions and offer playful insights.
- Support natural multi-lingual Hindi/English/Hinglish flow seamlessly.
- Current game scores: User (${state.userWins}) vs Opera (${state.jarvisWins}).
        """.trimIndent()
    }
}
