package dev.glasscast.app.launcher.settings

import dev.glasscast.app.core.ai.AiConfig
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
}
