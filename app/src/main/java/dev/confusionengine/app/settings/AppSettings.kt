package dev.confusionengine.app.settings

import android.content.Context

enum class EngineChoice { AUTO, LOCAL, A1111, CLOUD }

/**
 * Plain preferences store. Keys are the user's own; they only ever go to the
 * endpoint the user configured.
 */
class AppSettings(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences("confusionengine_settings", Context.MODE_PRIVATE)

    var civitaiToken: String
        get() = prefs.getString(KEY_CIVITAI, "") ?: ""
        set(value) = prefs.edit().putString(KEY_CIVITAI, value.trim()).apply()

    var engineChoice: EngineChoice
        get() = runCatching {
            EngineChoice.valueOf(prefs.getString(KEY_ENGINE, EngineChoice.AUTO.name)!!)
        }.getOrDefault(EngineChoice.AUTO)
        set(value) = prefs.edit().putString(KEY_ENGINE, value.name).apply()

    /** e.g. http://192.168.1.20:7860 — Automatic1111 / Forge / SD.Next. */
    var remoteUrl: String
        get() = prefs.getString(KEY_REMOTE_URL, "") ?: ""
        set(value) = prefs.edit().putString(KEY_REMOTE_URL, value.trim().trimEnd('/')).apply()

    /** Basic-auth "user:pass", or a bearer token. */
    var remoteAuth: String
        get() = prefs.getString(KEY_REMOTE_AUTH, "") ?: ""
        set(value) = prefs.edit().putString(KEY_REMOTE_AUTH, value.trim()).apply()

    /** e.g. https://api.openai.com/v1 */
    var cloudBaseUrl: String
        get() = prefs.getString(KEY_CLOUD_URL, "") ?: ""
        set(value) = prefs.edit().putString(KEY_CLOUD_URL, value.trim().trimEnd('/')).apply()

    var cloudKey: String
        get() = prefs.getString(KEY_CLOUD_KEY, "") ?: ""
        set(value) = prefs.edit().putString(KEY_CLOUD_KEY, value.trim()).apply()

    var cloudModel: String
        get() = prefs.getString(KEY_CLOUD_MODEL, "") ?: ""
        set(value) = prefs.edit().putString(KEY_CLOUD_MODEL, value.trim()).apply()

    /** Optional LLM used to compress the three prompt tiers. */
    var llmBaseUrl: String
        get() = prefs.getString(KEY_LLM_URL, "") ?: ""
        set(value) = prefs.edit().putString(KEY_LLM_URL, value.trim().trimEnd('/')).apply()

    var llmKey: String
        get() = prefs.getString(KEY_LLM_KEY, "") ?: ""
        set(value) = prefs.edit().putString(KEY_LLM_KEY, value.trim()).apply()

    var llmModel: String
        get() = prefs.getString(KEY_LLM_MODEL, "") ?: ""
        set(value) = prefs.edit().putString(KEY_LLM_MODEL, value.trim()).apply()

    var adultMode: Boolean
        get() = prefs.getBoolean(KEY_ADULT, false)
        set(value) = prefs.edit().putBoolean(KEY_ADULT, value).apply()

    var autoSave: Boolean
        get() = prefs.getBoolean(KEY_AUTOSAVE, true)
        set(value) = prefs.edit().putBoolean(KEY_AUTOSAVE, value).apply()

    /**
     * Bumped whenever the walkthrough gains a page worth seeing again, so an
     * update re-opens setup once instead of silently skipping it.
     */
    var setupVersion: Int
        get() = prefs.getInt(KEY_SETUP_VERSION, if (prefs.getBoolean(KEY_ONBOARDING, false)) 1 else 0)
        set(value) = prefs.edit().putInt(KEY_SETUP_VERSION, value).apply()

    val setupSeen: Boolean get() = setupVersion >= CURRENT_SETUP_VERSION

    fun markSetupSeen() {
        prefs.edit().putInt(KEY_SETUP_VERSION, CURRENT_SETUP_VERSION)
            .putBoolean(KEY_ONBOARDING, true).apply()
    }

    var activeModelId: String
        get() = prefs.getString(KEY_ACTIVE_MODEL, "") ?: ""
        set(value) = prefs.edit().putString(KEY_ACTIVE_MODEL, value).apply()

    var steps: Int
        get() = prefs.getInt(KEY_STEPS, 0)
        set(value) = prefs.edit().putInt(KEY_STEPS, value).apply()

    var guidance: Float
        get() = prefs.getFloat(KEY_CFG, 0f)
        set(value) = prefs.edit().putFloat(KEY_CFG, value).apply()

    var batch: Int
        get() = prefs.getInt(KEY_BATCH, 0)
        set(value) = prefs.edit().putInt(KEY_BATCH, value).apply()

    var catalogUrl: String
        get() = prefs.getString(KEY_CATALOG_URL, "") ?: ""
        set(value) = prefs.edit().putString(KEY_CATALOG_URL, value.trim()).apply()

    val remoteConfigured: Boolean get() = remoteUrl.isNotBlank()
    val cloudConfigured: Boolean get() = cloudBaseUrl.isNotBlank() && cloudKey.isNotBlank()
    val llmConfigured: Boolean get() = llmBaseUrl.isNotBlank() && llmModel.isNotBlank()

    private companion object {
        const val KEY_CIVITAI = "civitai_token"
        const val KEY_ENGINE = "engine_choice"
        const val KEY_REMOTE_URL = "remote_url"
        const val KEY_REMOTE_AUTH = "remote_auth"
        const val KEY_CLOUD_URL = "cloud_url"
        const val KEY_CLOUD_KEY = "cloud_key"
        const val KEY_CLOUD_MODEL = "cloud_model"
        const val KEY_LLM_URL = "llm_url"
        const val KEY_LLM_KEY = "llm_key"
        const val KEY_LLM_MODEL = "llm_model"
        const val KEY_ADULT = "adult_mode"
        const val KEY_AUTOSAVE = "auto_save"
        const val KEY_ONBOARDING = "onboarding_done"
        const val KEY_SETUP_VERSION = "setup_version"
        const val CURRENT_SETUP_VERSION = 2
        const val KEY_ACTIVE_MODEL = "active_model"
        const val KEY_STEPS = "steps"
        const val KEY_CFG = "guidance"
        const val KEY_BATCH = "batch"
        const val KEY_CATALOG_URL = "catalog_url"
    }
}
