package ai.jarvis.app.voice.multispeaker

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import ai.jarvis.app.voice.VoiceProfileRepository
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

class MultiVoiceProfileRepository(private val context: Context) {

    companion object {
        private const val TAG = "MultiVoiceProfileRepo"
        private const val PREFS_NAME = "jarvis_multi_speaker_prefs"
        private const val KEY_PROFILES_JSON = "speaker_profiles_json"
        private const val KEY_PRIMARY_SPEAKER_ID = "primary_speaker_id"
        private const val KEY_RESTRICT_UNKNOWN_SPEAKERS = "restrict_unknown_speakers"
    }

    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val legacyRepo = VoiceProfileRepository(context)

    init {
        migrateLegacyProfileIfNeeded()
    }

    /**
     * If legacy single-speaker profile exists, migrate it to the primary user profile in the multi-speaker registry.
     */
    private fun migrateLegacyProfileIfNeeded() {
        val existing = getAllProfiles()
        if (existing.isEmpty() && legacyRepo.isEnrolled()) {
            val legacyEmb = legacyRepo.getProfile()
            if (legacyEmb != null) {
                val primary = SpeakerProfile(
                    id = "primary-owner",
                    name = "Primary User",
                    role = SpeakerRole.PRIMARY_USER,
                    embedding = legacyEmb,
                    enrolledAt = legacyRepo.getEnrolledTimestamp().let { if (it > 0) it else System.currentTimeMillis() },
                    confidenceThreshold = 0.68f,
                    isActive = true
                )
                saveProfile(primary)
                setPrimarySpeakerId(primary.id)
                Log.i(TAG, "Migrated legacy single-voice profile to Primary User in MultiVoiceProfileRepository.")
            }
        }
    }

    fun getAllProfiles(): List<SpeakerProfile> {
        val jsonStr = prefs.getString(KEY_PROFILES_JSON, null) ?: return emptyList()
        val list = mutableListOf<SpeakerProfile>()
        try {
            val array = JSONArray(jsonStr)
            for (i in 0 until array.length()) {
                val obj = array.getJSONObject(i)
                val id = obj.getString("id")
                val name = obj.getString("name")
                val roleStr = obj.optString("role", SpeakerRole.PRIMARY_USER.name)
                val role = try { SpeakerRole.valueOf(roleStr) } catch (_: Exception) { SpeakerRole.PRIMARY_USER }
                val threshold = obj.optDouble("confidenceThreshold", 0.65).toFloat()
                val enrolledAt = obj.optLong("enrolledAt", System.currentTimeMillis())
                val isActive = obj.optBoolean("isActive", true)

                // Permissions
                val permArray = obj.optJSONArray("permissions")
                val perms = mutableSetOf<SpeakerPermission>()
                if (permArray != null) {
                    for (p in 0 until permArray.length()) {
                        try {
                            perms.add(SpeakerPermission.valueOf(permArray.getString(p)))
                        } catch (_: Exception) {}
                    }
                }

                // Embedding
                val embArray = obj.getJSONArray("embedding")
                val embedding = FloatArray(embArray.length())
                for (j in 0 until embArray.length()) {
                    embedding[j] = embArray.getDouble(j).toFloat()
                }

                list.add(
                    SpeakerProfile(
                        id = id,
                        name = name,
                        role = role,
                        embedding = embedding,
                        enrolledAt = enrolledAt,
                        confidenceThreshold = threshold,
                        isActive = isActive,
                        permissions = if (perms.isEmpty()) SpeakerProfile(id, name, role, embedding).permissions else perms
                    )
                )
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error deserializing speaker profiles", e)
        }
        return list
    }

    fun getProfileById(id: String): SpeakerProfile? {
        return getAllProfiles().firstOrNull { it.id == id }
    }

    fun getPrimaryProfile(): SpeakerProfile? {
        val primaryId = prefs.getString(KEY_PRIMARY_SPEAKER_ID, null)
        val all = getAllProfiles()
        return if (primaryId != null) {
            all.firstOrNull { it.id == primaryId } ?: all.firstOrNull { it.role == SpeakerRole.PRIMARY_USER }
        } else {
            all.firstOrNull { it.role == SpeakerRole.PRIMARY_USER }
        }
    }

    fun saveProfile(profile: SpeakerProfile) {
        val current = getAllProfiles().toMutableList()
        val index = current.indexOfFirst { it.id == profile.id }
        if (index != -1) {
            current[index] = profile
        } else {
            current.add(profile)
        }
        persistProfiles(current)
        if (profile.role == SpeakerRole.PRIMARY_USER) {
            setPrimarySpeakerId(profile.id)
            legacyRepo.saveProfile(profile.embedding)
        }
        Log.i(TAG, "Saved profile: '${profile.name}' (${profile.role}) id=${profile.id}")
    }

    fun renameProfile(id: String, newName: String): Boolean {
        val profile = getProfileById(id) ?: return false
        val updated = profile.copy(name = newName)
        saveProfile(updated)
        return true
    }

    fun setProfileStatus(id: String, isActive: Boolean): Boolean {
        val profile = getProfileById(id) ?: return false
        val updated = profile.copy(isActive = isActive)
        saveProfile(updated)
        return true
    }

    fun deleteProfile(id: String): Boolean {
        val current = getAllProfiles().toMutableList()
        val removed = current.removeAll { it.id == id }
        if (removed) {
            persistProfiles(current)
            if (getPrimarySpeakerId() == id) {
                val newPrimary = current.firstOrNull { it.role == SpeakerRole.PRIMARY_USER }
                setPrimarySpeakerId(newPrimary?.id)
                if (newPrimary != null) {
                    legacyRepo.saveProfile(newPrimary.embedding)
                } else {
                    legacyRepo.clearProfile()
                }
            }
            Log.i(TAG, "Deleted profile with id: $id")
        }
        return removed
    }

    private fun persistProfiles(profiles: List<SpeakerProfile>) {
        val array = JSONArray()
        for (p in profiles) {
            val obj = JSONObject()
            obj.put("id", p.id)
            obj.put("name", p.name)
            obj.put("role", p.role.name)
            obj.put("confidenceThreshold", p.confidenceThreshold.toDouble())
            obj.put("enrolledAt", p.enrolledAt)
            obj.put("isActive", p.isActive)

            val permArray = JSONArray()
            p.permissions.forEach { permArray.put(it.name) }
            obj.put("permissions", permArray)

            val embArray = JSONArray()
            p.embedding.forEach { embArray.put(it.toDouble()) }
            obj.put("embedding", embArray)

            array.put(obj)
        }
        prefs.edit().putString(KEY_PROFILES_JSON, array.toString()).apply()
    }

    fun getPrimarySpeakerId(): String? = prefs.getString(KEY_PRIMARY_SPEAKER_ID, null)

    fun setPrimarySpeakerId(id: String?) {
        if (id != null) prefs.edit().putString(KEY_PRIMARY_SPEAKER_ID, id).apply()
        else prefs.edit().remove(KEY_PRIMARY_SPEAKER_ID).apply()
    }

    fun isRestrictUnknownSpeakers(): Boolean = prefs.getBoolean(KEY_RESTRICT_UNKNOWN_SPEAKERS, false)

    fun setRestrictUnknownSpeakers(restrict: Boolean) {
        prefs.edit().putBoolean(KEY_RESTRICT_UNKNOWN_SPEAKERS, restrict).apply()
        legacyRepo.setRegisteredSpeakerOnly(restrict)
    }

    fun clearAllProfiles() {
        prefs.edit().clear().apply()
        legacyRepo.clearProfile()
        Log.i(TAG, "Cleared all speaker profiles.")
    }
}
