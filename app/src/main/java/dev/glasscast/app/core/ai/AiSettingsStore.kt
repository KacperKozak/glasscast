package dev.glasscast.app.core.ai

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class AiConfig(
    val baseUrl: String = "https://openrouter.ai/api/v1",
    val model: String = "google/gemini-3.8-flash",
    val apiKey: String = "",
)

class AiSettingsStore(context: Context) {
    private val preferences = context.getSharedPreferences("ai_settings", Context.MODE_PRIVATE)
    private val defaults = AiConfig()
    private val currentConfig = MutableStateFlow(loadConfig())
    val config: StateFlow<AiConfig> = currentConfig.asStateFlow()

    private fun loadConfig(): AiConfig {
        val baseUrl = preferences.getString("baseUrl", defaults.baseUrl) ?: defaults.baseUrl
        var model = preferences.getString("model", defaults.model) ?: defaults.model
        if (baseUrl.contains("openrouter.ai", ignoreCase = true) && model == "google/gemini-2.5-flash") {
            model = defaults.model
            preferences.edit().putString("model", model).apply()
        }
        return AiConfig(
            baseUrl = baseUrl,
            model = model,
            apiKey = preferences.getString("apiKey", defaults.apiKey) ?: defaults.apiKey,
        )
    }

    fun save(config: AiConfig) {
        preferences.edit()
            .putString("baseUrl", config.baseUrl)
            .putString("model", config.model)
            .putString("apiKey", config.apiKey)
            .apply()
        currentConfig.value = config
    }
}
