package dev.glasscast.app.core.ai

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/** One button in the keyboard's AI tab: a name and the system prompt sent with the text. */
data class AiAction(
    val id: String,
    val label: String,
    val systemPrompt: String,
)

/** AI actions persisted in SharedPreferences; seeded with defaults on first run. */
class AiActionStore(context: Context) {
    private val prefs = context.getSharedPreferences("glasscast_ai_actions", Context.MODE_PRIVATE)

    private val defaults = listOf(
        AiAction(
            "fix",
            "Fix PL/EN",
            "Fix Polish diacritics, spelling, grammar, and mixed Polish/English phrasing while preserving the original meaning and language mix. Return only the corrected text.",
        ),
        AiAction("en", "→ EN", "Translate the user's text into natural English. Return only the translated text."),
        AiAction("pl", "→ PL", "Translate the user's text into natural Polish with correct diacritics. Return only the translated text."),
        AiAction(
            "shorter",
            "Shorter",
            "Rewrite the user's text to be shorter and clearer while keeping the original language and meaning. Return only the rewritten text.",
        ),
    )

    private val _actions = MutableStateFlow(load())
    val actions: StateFlow<List<AiAction>> = _actions.asStateFlow()

    /** Adds an action ([id] == null) or updates one. */
    fun upsert(id: String?, label: String, systemPrompt: String) {
        val current = _actions.value
        val updated = if (id == null || current.none { it.id == id }) {
            current + AiAction(UUID.randomUUID().toString(), label, systemPrompt)
        } else {
            current.map { if (it.id == id) it.copy(label = label, systemPrompt = systemPrompt) else it }
        }
        save(updated)
    }

    fun delete(id: String) = save(_actions.value.filterNot { it.id == id })

    private fun load(): List<AiAction> {
        val raw = prefs.getString(KEY, null) ?: return defaults
        return runCatching {
            val array = JSONArray(raw)
            (0 until array.length()).map { i ->
                val o = array.getJSONObject(i)
                AiAction(o.getString("id"), o.getString("label"), o.getString("prompt"))
            }
        }.getOrDefault(defaults)
    }

    private fun save(items: List<AiAction>) {
        _actions.value = items
        val array = JSONArray()
        items.forEach { array.put(JSONObject().put("id", it.id).put("label", it.label).put("prompt", it.systemPrompt)) }
        prefs.edit().putString(KEY, array.toString()).apply()
    }

    private companion object {
        const val KEY = "actions"
    }
}
