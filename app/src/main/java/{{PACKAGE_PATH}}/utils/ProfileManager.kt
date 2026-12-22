package {{PACKAGE_NAME}}.utils

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class UserProfile(
    val id: String,
    val name: String,
    val createdAt: Long = System.currentTimeMillis()
)

data class ProfileManagerState(
    val activeProfileId: String = ProfileManager.DEFAULT_PROFILE_ID,
    val profiles: List<UserProfile> = listOf(
        UserProfile(id = ProfileManager.DEFAULT_PROFILE_ID, name = "Default", createdAt = 0L)
    ),
    val switchVersion: Int = 0
) {
    val activeProfile: UserProfile
        get() = profiles.firstOrNull { it.id == activeProfileId } ?: profiles.first()
}

/**
 * Multi-Profile Local Switcher.
 * Namespaces user data keys in [LocalStore] per profile so each local user keeps
 * separate quiz scores, habits, water intake, favorites, and notes.
 */
object ProfileManager {

    const val DEFAULT_PROFILE_ID = "default"
    private const val PREFS_NAME = "app_profiles_registry"
    private const val KEY_PROFILES_JSON = "profiles_list_json"
    private const val KEY_ACTIVE_ID = "active_profile_id"

    private val _state = MutableStateFlow(ProfileManagerState())
    val stateFlow: StateFlow<ProfileManagerState> = _state.asStateFlow()

    @Volatile
    private var initialized = false

    fun init(context: Context) {
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            reloadFromPrefs(context)
            initialized = true
        }
    }

    fun getActiveProfileId(context: Context): String {
        init(context)
        return _state.value.activeProfileId
    }

    fun scopedKey(context: Context, rawKey: String): String {
        if (rawKey.startsWith("global_")) return rawKey
        val activeId = getActiveProfileId(context)
        return if (activeId == DEFAULT_PROFILE_ID || activeId.isBlank()) {
            rawKey
        } else {
            "p_${activeId}::$rawKey"
        }
    }

    fun switchProfile(context: Context, profileId: String) {
        init(context)
        val current = _state.value
        val target = current.profiles.firstOrNull { it.id == profileId } ?: return
        if (target.id == current.activeProfileId) return
        prefs(context).edit().putString(KEY_ACTIVE_ID, target.id).apply()
        _state.value = current.copy(
            activeProfileId = target.id,
            switchVersion = current.switchVersion + 1
        )
    }

    fun createProfile(context: Context, name: String, switchImmediately: Boolean = true): UserProfile? {
        init(context)
        val clean = name.trim().take(28)
        if (clean.isEmpty()) return null
        val current = _state.value
        val newProfile = UserProfile(
            id = "u_${UUID.randomUUID().toString().take(8)}",
            name = clean
        )
        val updatedList = current.profiles + newProfile
        val nextActiveId = if (switchImmediately) newProfile.id else current.activeProfileId
        saveProfiles(context, updatedList, nextActiveId)
        _state.value = current.copy(
            profiles = updatedList,
            activeProfileId = nextActiveId,
            switchVersion = current.switchVersion + 1
        )
        return newProfile
    }

    fun deleteProfile(context: Context, profileId: String): Boolean {
        init(context)
        if (profileId == DEFAULT_PROFILE_ID) return false
        val current = _state.value
        val updated = current.profiles.filterNot { it.id == profileId }
        if (updated.size == current.profiles.size) return false

        // Clean up namespaced keys belonging to the deleted profile in LocalStore
        LocalStore.clearProfileNamespace(context, "p_${profileId}::")

        val nextActive = if (current.activeProfileId == profileId) DEFAULT_PROFILE_ID else current.activeProfileId
        saveProfiles(context, updated, nextActive)
        _state.value = current.copy(
            profiles = updated,
            activeProfileId = nextActive,
            switchVersion = current.switchVersion + 1
        )
        return true
    }

    private fun reloadFromPrefs(context: Context) {
        val p = prefs(context)
        val raw = p.getString(KEY_PROFILES_JSON, null)
        val parsed = mutableListOf<UserProfile>()
        if (!raw.isNullOrBlank()) {
            val arr = runCatching { JSONArray(raw) }.getOrNull()
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val id = o.optString("id").trim()
                    val name = o.optString("name").trim()
                    if (id.isNotEmpty() && name.isNotEmpty()) {
                        parsed.add(
                            UserProfile(
                                id = id,
                                name = name,
                                createdAt = o.optLong("createdAt", 0L)
                            )
                        )
                    }
                }
            }
        }
        if (parsed.none { it.id == DEFAULT_PROFILE_ID }) {
            parsed.add(0, UserProfile(id = DEFAULT_PROFILE_ID, name = "Default", createdAt = 0L))
        }
        val savedActive = p.getString(KEY_ACTIVE_ID, DEFAULT_PROFILE_ID).orEmpty()
        val activeId = if (parsed.any { it.id == savedActive }) savedActive else DEFAULT_PROFILE_ID
        _state.value = ProfileManagerState(
            activeProfileId = activeId,
            profiles = parsed,
            switchVersion = _state.value.switchVersion
        )
    }

    private fun saveProfiles(context: Context, profiles: List<UserProfile>, activeId: String) {
        val arr = JSONArray()
        profiles.forEach { profile ->
            arr.put(
                JSONObject().apply {
                    put("id", profile.id)
                    put("name", profile.name)
                    put("createdAt", profile.createdAt)
                }
            )
        }
        prefs(context).edit()
            .putString(KEY_PROFILES_JSON, arr.toString())
            .putString(KEY_ACTIVE_ID, activeId)
            .apply()
    }

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
}
