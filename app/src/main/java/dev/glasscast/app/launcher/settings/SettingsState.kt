package dev.glasscast.app.launcher.settings

import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import dev.glasscast.app.core.ai.AiConfig
import dev.glasscast.app.core.ai.AiSettingsStore
import dev.glasscast.app.core.ai.aiOriginKey
import dev.glasscast.app.core.ai.parseAiBaseUrl
import java.net.URI
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Idle time after the last AI edit before a valid draft is persisted. */
internal const val AiAutoSaveDelayMillis = 600L

internal data class AiPreset(val name: String, val config: AiConfig)

// Lazy so JVM unit tests touching this file never read the stubbed android.os.Build.
internal val AiPresets: List<AiPreset> by lazy {
    val ollamaHost = if (Build.PRODUCT?.startsWith("sdk") == true) "10.0.2.2" else "localhost"
    listOf(
        AiPreset("OpenRouter", AiConfig()),
        AiPreset("Gemini", AiConfig("https://generativelanguage.googleapis.com/v1beta/openai", "gemini-2.5-flash")),
        AiPreset("OpenAI", AiConfig("https://api.openai.com/v1", "gpt-4o-mini")),
        AiPreset("Ollama", AiConfig("http://$ollamaHost:11434/v1", "gemma3")),
    )
}

/**
 * What to persist for [draft], or null while it is invalid. The API key is dropped when the draft
 * points at a different origin than [original] and the user never touched the key, so a key is
 * never silently sent to a host it was not entered for.
 */
internal fun resolveAiConfigToSave(original: AiConfig, draft: AiConfig, keyEdited: Boolean): AiConfig? {
    val endpoint = parseAiBaseUrl(draft.baseUrl) ?: return null
    if (draft.model.isBlank()) return null
    val key = if (keyEdited || sameOrigin(parseAiBaseUrl(original.baseUrl), endpoint)) draft.apiKey.trim() else ""
    return AiConfig(draft.baseUrl.trim().trimEnd('/'), draft.model.trim(), key, draft.predictModel.trim())
}

private fun sameOrigin(a: URI?, b: URI): Boolean = a != null &&
    a.host.equals(b.host, ignoreCase = true) &&
    a.scheme.equals(b.scheme, ignoreCase = true) &&
    a.port == b.port

/**
 * Settings' AI draft. There is no Save button: valid edits persist [AiAutoSaveDelayMillis] after
 * the last keystroke, and [flush] persists whatever valid draft is left when Settings closes.
 */
@Stable
internal class SettingsState(
    initial: AiConfig,
    private val persist: (AiConfig) -> Unit,
    private val scope: CoroutineScope,
    private val apiKeyForBaseUrl: (String) -> String = { "" },
    private val modelForBaseUrl: (String) -> String? = { null },
) {
    private val original = initial
    private var saved = initial
    private var keyEdited = false
    private var pendingSave: Job? = null
    private val sessionKeys = mutableMapOf<String, String>().apply {
        aiOriginKey(initial.baseUrl)?.let { put(it, initial.apiKey) }
    }
    private val sessionModels = mutableMapOf<String, String>().apply {
        aiOriginKey(initial.baseUrl)?.let { if (initial.model.isNotBlank()) put(it, initial.model) }
    }

    var draft by mutableStateOf(initial)
        private set

    val urlInvalid: Boolean get() = draft.baseUrl.isNotBlank() && parseAiBaseUrl(draft.baseUrl) == null

    val selectedPresetIndex: Int
        get() = AiPresets.indexOfFirst { it.config.baseUrl == draft.baseUrl.trim().trimEnd('/') }

    fun selectPreset(index: Int) {
        val preset = AiPresets.getOrNull(index) ?: return
        if (index == selectedPresetIndex) return
        aiOriginKey(draft.baseUrl)?.let { origin ->
            sessionKeys[origin] = draft.apiKey
            if (draft.model.isNotBlank()) sessionModels[origin] = draft.model
        }
        val targetOrigin = aiOriginKey(preset.config.baseUrl)
        val restoredKey = targetOrigin?.let { sessionKeys[it] } ?: apiKeyForBaseUrl(preset.config.baseUrl)
        val restoredModel = targetOrigin?.let { sessionModels[it] }
            ?: modelForBaseUrl(preset.config.baseUrl)
            ?: preset.config.model
        edit(preset.config.copy(model = restoredModel, apiKey = restoredKey), keyTouched = true)
    }

    fun setBaseUrl(value: String) = edit(draft.copy(baseUrl = value))

    fun setModel(value: String) {
        aiOriginKey(draft.baseUrl)?.let { if (value.isNotBlank()) sessionModels[it] = value }
        edit(draft.copy(model = value))
    }

    fun setPredictModel(value: String) = edit(draft.copy(predictModel = value))

    fun setApiKey(value: String) {
        aiOriginKey(draft.baseUrl)?.let { sessionKeys[it] = value }
        edit(draft.copy(apiKey = value), keyTouched = true)
    }

    private fun edit(next: AiConfig, keyTouched: Boolean = false) {
        draft = next
        if (keyTouched) keyEdited = true
        pendingSave?.cancel()
        pendingSave = scope.launch {
            delay(AiAutoSaveDelayMillis)
            flush()
        }
    }

    /** Persists the current draft now if it is valid and differs from what was last saved. */
    fun flush() {
        pendingSave?.cancel()
        pendingSave = null
        val resolved = resolveAiConfigToSave(original, draft, keyEdited) ?: return
        if (resolved.apiKey.isEmpty() && draft.apiKey.isNotBlank()) draft = draft.copy(apiKey = "")
        if (resolved == saved) return
        persist(resolved)
        saved = resolved
    }
}

/** A fresh draft from [store] each time Settings opens; flushed when Settings leaves composition. */
@Composable
internal fun rememberSettingsState(store: AiSettingsStore): SettingsState {
    val scope = rememberCoroutineScope()
    val state = remember(store, scope) {
        SettingsState(
            initial = store.config.value,
            persist = store::save,
            scope = scope,
            apiKeyForBaseUrl = store::apiKeyForBaseUrl,
            modelForBaseUrl = store::modelForBaseUrl,
        )
    }
    DisposableEffect(state) { onDispose { state.flush() } }
    return state
}
