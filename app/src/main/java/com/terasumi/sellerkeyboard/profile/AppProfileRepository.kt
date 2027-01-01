package com.terasumi.sellerkeyboard.profile

import android.content.Context
import androidx.core.content.edit
import com.google.gson.Gson

interface AppProfileStore {
    fun profiles(): List<KeyboardProfile>
    fun bindings(): List<AppProfileBinding>
    fun saveProfile(profile: KeyboardProfile)
    fun deleteProfile(profileId: String)
    fun bind(packageName: String, profileId: String)
    fun removeBinding(packageName: String)
}

class SharedPreferencesAppProfileStore(context: Context) : AppProfileStore {
    private val preferences = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    @Volatile
    private var cachedProfiles: Pair<String?, List<KeyboardProfile>>? = null

    @Volatile
    private var cachedBindings: Pair<String?, List<AppProfileBinding>>? = null

    override fun profiles(): List<KeyboardProfile> {
        val raw = preferences.getString(KEY_PROFILES, null)
        val cached = cachedProfiles
        if (cached != null && (cached.first === raw || cached.first == raw)) {
            return cached.second
        }
        val decoded = AppProfilePersistenceCodec.decodeProfiles(raw)
        cachedProfiles = raw to decoded
        return decoded
    }

    override fun bindings(): List<AppProfileBinding> {
        val raw = preferences.getString(KEY_BINDINGS, null)
        val cached = cachedBindings
        if (cached != null && (cached.first === raw || cached.first == raw)) {
            return cached.second
        }
        val decoded = AppProfilePersistenceCodec.decodeBindings(raw)
        cachedBindings = raw to decoded
        return decoded
    }

    override fun saveProfile(profile: KeyboardProfile) {
        require(profile.id.isNotBlank() && profile.name.isNotBlank())
        val updated = (profiles().filterNot { it.id == profile.id } + profile)
        val json = GSON.toJson(updated)
        preferences.edit { putString(KEY_PROFILES, json) }
        cachedProfiles = json to updated
    }

    override fun deleteProfile(profileId: String) {
        require(profileId.isNotBlank())
        val updated = profiles().filterNot { it.id == profileId }
        val json = GSON.toJson(updated)
        preferences.edit { putString(KEY_PROFILES, json) }
        cachedProfiles = json to updated
    }

    override fun bind(packageName: String, profileId: String) {
        require(packageName.isNotBlank() && profileId.isNotBlank())
        val normalizedPackage = packageName.trim()
        val updated = bindings().filterNot { it.packageName == normalizedPackage } +
            AppProfileBinding(normalizedPackage, profileId)
        val json = GSON.toJson(updated)
        preferences.edit { putString(KEY_BINDINGS, json) }
        cachedBindings = json to updated
    }

    override fun removeBinding(packageName: String) {
        val updated = bindings().filterNot { it.packageName == packageName }
        val json = GSON.toJson(updated)
        preferences.edit { putString(KEY_BINDINGS, json) }
        cachedBindings = json to updated
    }

    companion object {
        private const val PREFS_NAME = "app_profiles"
        private const val KEY_PROFILES = "profiles"
        private const val KEY_BINDINGS = "bindings"
        private val GSON = Gson()
    }
}

object AppProfileResolver {
    fun resolve(
        packageName: String,
        profiles: List<KeyboardProfile>,
        bindings: List<AppProfileBinding>
    ): KeyboardProfile {
        val profileId = bindings.firstOrNull { packageName == it.packageName }?.profileId
        return profileId?.let { expectedId ->
            // Keep the known-non-null value on the left. Persisted data from older
            // builds can violate Kotlin's non-null declarations after Gson creates
            // the object, and R8 may otherwise optimize `profile.id == profileId`
            // into a null receiver call during IME startup.
            profiles.firstOrNull { expectedId == it.id }
        } ?: KeyboardProfile.Global
    }
}
