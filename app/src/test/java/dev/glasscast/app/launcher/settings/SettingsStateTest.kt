package dev.glasscast.app.launcher.settings

import dev.glasscast.app.core.ai.AiConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SettingsStateTest {
    private val original = AiConfig("https://openrouter.ai/api/v1", "model-a", "secret")

    @Test
    fun invalidDraftIsNotSaved() {
        assertNull(resolveAiConfigToSave(original, original.copy(baseUrl = "ftp://nope"), keyEdited = false))
        assertNull(resolveAiConfigToSave(original, original.copy(baseUrl = "http://example.com/v1"), keyEdited = false))
        assertNull(resolveAiConfigToSave(original, original.copy(model = "  "), keyEdited = false))
    }

    @Test
    fun sameOriginKeepsKeyAndNormalizes() {
        val draft = original.copy(baseUrl = " https://openrouter.ai/api/v1/ ", model = " model-b ", apiKey = " secret ")
        assertEquals(
            AiConfig("https://openrouter.ai/api/v1", "model-b", "secret"),
            resolveAiConfigToSave(original, draft, keyEdited = false),
        )
    }

    @Test
    fun newOriginDropsUntouchedKey() {
        val draft = original.copy(baseUrl = "https://api.openai.com/v1")
        assertEquals("", resolveAiConfigToSave(original, draft, keyEdited = false)?.apiKey)
    }

    @Test
    fun newOriginKeepsKeyTheUserEntered() {
        val draft = original.copy(baseUrl = "https://api.openai.com/v1", apiKey = "new-key")
        assertEquals("new-key", resolveAiConfigToSave(original, draft, keyEdited = true)?.apiKey)
    }

    @Test
    fun localHttpEndpointIsValid() {
        val draft = AiConfig("http://localhost:11434/v1", "gemma3", "")
        assertEquals(draft, resolveAiConfigToSave(original, draft, keyEdited = false))
    }

    @Test
    fun switchingProviderTabsPreservesApiKeyAndModelPerProvider() {
        val savedConfigs = mutableListOf<AiConfig>()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val state = SettingsState(
            initial = AiConfig("https://openrouter.ai/api/v1", "custom/model", "or-secret"),
            persist = { savedConfigs += it },
            scope = scope,
            apiKeyForBaseUrl = { url -> if (url.contains("api.openai.com")) "openai-saved" else "" },
        )

        // Switch from OpenRouter (0) to Gemini (1) -> Gemini starts empty, does not leak OpenRouter key
        state.selectPreset(1)
        assertEquals("", state.draft.apiKey)

        // Switch to OpenAI (2) -> restores previously stored OpenAI key
        state.selectPreset(2)
        assertEquals("openai-saved", state.draft.apiKey)

        // Switch back to OpenRouter (0) -> restores OpenRouter key and custom model
        state.selectPreset(0)
        assertEquals("or-secret", state.draft.apiKey)
        assertEquals("custom/model", state.draft.model)
    }
}
