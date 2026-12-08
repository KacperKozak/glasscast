package dev.glasscast.app.core.ai

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class AiConfig(
    val baseUrl: String = "https://openrouter.ai/api/v1",
    val model: String = "google/gemini-3.5-flash-lite",
    val apiKey: String = "",
    /** Model for next-word predictions while typing; blank = [model]. A fast, non-thinking one is best. */
    val predictModel: String = "",
)

class AiSettingsStore(context: Context) {
    private companion object {
        const val FLASH_LITE_MOVED = "flashLiteMoved"
    }

    private val preferences = context.getSharedPreferences("ai_settings", Context.MODE_PRIVATE)
    private val defaults = AiConfig()
    private val currentConfig = MutableStateFlow(loadConfig())
    val config: StateFlow<AiConfig> = currentConfig.asStateFlow()

    private fun loadConfig(): AiConfig {
        val baseUrl = preferences.getString("baseUrl", defaults.baseUrl) ?: defaults.baseUrl
        var model = preferences.getString("model", defaults.model) ?: defaults.model
        // Old OpenRouter defaults move once to the fast non-thinking one; a model picked later stays.
        val oldDefault = model == "google/gemini-2.5-flash" || model == "google/gemini-3.8-flash"
        if (baseUrl.contains("openrouter.ai", ignoreCase = true) && oldDefault && !preferences.getBoolean(FLASH_LITE_MOVED, false)) {
            model = defaults.model
            preferences.edit().apply {
                putString("model", model)
                aiOriginKey(baseUrl)?.let { putString("model_$it", model) }
                putBoolean(FLASH_LITE_MOVED, true)
            }.apply()
        }
        val legacyKey = preferences.getString("apiKey", defaults.apiKey) ?: defaults.apiKey
        val origin = aiOriginKey(baseUrl)
        val perOriginKey = origin?.let { preferences.getString("apiKey_$it", null) }
        val apiKey = perOriginKey ?: legacyKey
        if (origin != null && perOriginKey == null && legacyKey.isNotBlank()) {
            preferences.edit().putString("apiKey_$origin", legacyKey).apply()
        }
        return AiConfig(
            baseUrl = baseUrl,
            model = model,
            apiKey = apiKey,
            predictModel = preferences.getString("predictModel", "") ?: "",
        )
    }

    fun apiKeyForBaseUrl(baseUrl: String): String {
        val origin = aiOriginKey(baseUrl) ?: return ""
        return preferences.getString("apiKey_$origin", "") ?: ""
    }

    fun modelForBaseUrl(baseUrl: String): String? {
        val origin = aiOriginKey(baseUrl) ?: return null
        return preferences.getString("model_$origin", null)?.takeIf { it.isNotBlank() }
    }

    fun save(config: AiConfig) {
        val origin = aiOriginKey(config.baseUrl)
        preferences.edit().apply {
            putString("baseUrl", config.baseUrl)
            putString("model", config.model)
            putString("apiKey", config.apiKey)
            putString("predictModel", config.predictModel)
            if (origin != null) {
                putString("apiKey_$origin", config.apiKey)
                putString("model_$origin", config.model)
            }
        }.apply()
        currentConfig.value = config
    }
}

internal fun aiOriginKey(baseUrl: String): String? {
    val uri = parseAiBaseUrl(baseUrl) ?: return null
    return "${uri.scheme.lowercase()}://${uri.host.lowercase()}:${uri.port}"
}
