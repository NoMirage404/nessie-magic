package org.inputweave.app.data

import android.content.Context
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.jsonObject
import org.inputweave.core.*

class SettingsStore(context: Context) {
    private val ownPackage = context.packageName
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    val secrets by lazy { SecretVault(context) }
    private var cachedUser: UserSettings? = null
    private var cachedProfiles: List<ModelProfile>? = null
    var loadError: Boolean = false
        private set
    var user: UserSettings
        get() = cachedUser ?: runCatching {
            val json = ResourceCodec.json
            val saved = json.parseToJsonElement(prefs.getString("user", null) ?: "{}").jsonObject
            json.decodeFromJsonElement<UserSettings>(JsonObject(saved - "previewBeforeApply"))
        }.getOrElse {
            loadError = true
            UserSettings(overlay = false, allowedPackages = setOf(ownPackage))
        }.also { cachedUser = it }
        set(value) { cachedUser = value; prefs.edit().putString("user", ResourceCodec.json.encodeToString(value)).apply() }
    var profiles: List<ModelProfile>
        get() = cachedProfiles ?: runCatching { ResourceCodec.json.decodeFromString<List<ModelProfile>>(prefs.getString("profiles", null) ?: "[]") }.getOrDefault(emptyList()).also { cachedProfiles = it }
        set(value) { cachedProfiles = value; prefs.edit().putString("profiles", ResourceCodec.json.encodeToString(value)).apply() }
    fun profileFor(styleId: String): ModelProfile? {
        val u = user
        return profiles.firstOrNull { it.id == (u.styleBindings[styleId] ?: u.selectedProfile) }
    }
    // Extension trust is user-approved component + SHA-256 certificate pin, separate from imported resources.
    fun extensionPin(component: String) = prefs.getString("extension:$component", null)
    fun approveExtension(component: String, pin: String) { prefs.edit().putString("extension:$component", pin).apply() }
    fun revokeExtension(component: String) { prefs.edit().remove("extension:$component").apply() }
}
