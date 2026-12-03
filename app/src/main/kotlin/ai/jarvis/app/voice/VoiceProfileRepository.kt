package ai.jarvis.app.voice

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import org.json.JSONArray

class VoiceProfileRepository(context: Context) {

    companion object {
        private const val TAG = "VoiceProfileRepo"
        private const val PREFS_NAME = "jarvis_voice_profile_prefs"
        private const val KEY_ENROLLED = "is_voice_enrolled"
        private const val KEY_EMBEDDING_JSON = "voice_embedding_json"
        private const val KEY_ENROLLED_AT = "voice_enrolled_timestamp"
        private const val KEY_REGISTERED_ONLY = "registered_speaker_only_mode"
    }

    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun isEnrolled(): Boolean = prefs.getBoolean(KEY_ENROLLED, false)

    fun isRegisteredSpeakerOnly(): Boolean = prefs.getBoolean(KEY_REGISTERED_ONLY, false)

    fun setRegisteredSpeakerOnly(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_REGISTERED_ONLY, enabled).apply()
    }

    fun saveProfile(embedding: FloatArray) {
        val array = JSONArray()
        for (f in embedding) {
            array.put(f.toDouble())
        }
        prefs.edit()
            .putBoolean(KEY_ENROLLED, true)
            .putString(KEY_EMBEDDING_JSON, array.toString())
            .putLong(KEY_ENROLLED_AT, System.currentTimeMillis())
            .apply()
        Log.i(TAG, "Voice profile saved successfully (${embedding.size}-dim acoustic embedding).")
    }

    fun getProfile(): FloatArray? {
        if (!isEnrolled()) return null
        val jsonStr = prefs.getString(KEY_EMBEDDING_JSON, null) ?: return null
        return try {
            val array = JSONArray(jsonStr)
            val embedding = FloatArray(array.length())
            for (i in 0 until array.length()) {
                embedding[i] = array.getDouble(i).toFloat()
            }
            embedding
        } catch (e: Exception) {
            Log.e(TAG, "Failed to read stored voice embedding", e)
            null
        }
    }

    fun clearProfile() {
        prefs.edit()
            .remove(KEY_ENROLLED)
            .remove(KEY_EMBEDDING_JSON)
            .remove(KEY_ENROLLED_AT)
            .apply()
        Log.i(TAG, "Voice profile deleted from secure storage.")
    }

    fun getEnrolledTimestamp(): Long = prefs.getLong(KEY_ENROLLED_AT, 0L)
}
