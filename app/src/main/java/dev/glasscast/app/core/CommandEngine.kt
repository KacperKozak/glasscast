package dev.glasscast.app.core

sealed interface CastResult {
    data class Calculation(val expression: String, val answer: String) : CastResult
    data class AppMatch(val app: LaunchableApp, val score: Int) : CastResult
    data class SnippetMatch(val snippet: Snippet, val preview: String) : CastResult
    data class ClipboardMatch(val item: ClipItem) : CastResult
    data class SystemAction(
        val id: String,
        val title: String,
        val subtitle: String,
    ) : CastResult
    data class WebSearch(val query: String, val engine: String, val url: String) : CastResult
}

object CommandEngine {
    const val GLASSCAST_SETTINGS_ID = "glasscast_settings"

    private val GlassCastSettingsKeywords = listOf(
        "settings", "preferences", "launcher", "appearance", "theme", "wallpaper", "shader", "parallax",
        "grid", "folders", "home", "ai", "provider", "glasscast",
    )

    fun search(
        query: String,
        apps: List<LaunchableApp>,
        clips: List<ClipItem>,
        snippets: List<Snippet>,
        includeApps: Boolean = true,
        includeWeb: Boolean = true,
        includeSettings: Boolean = true,
        rates: Map<String, Double>? = null,
    ): List<CastResult> {
        val q = query.trim()
        val results = mutableListOf<CastResult>()

        // 1. Instant Calculator
        // Same calculator as the keyboard's Calc tab for currencies (100 PLN in USD, 20$ + 5 EUR).
        val answer = MathEvaluator.evaluate(q)
            ?: (CalcEngine.evaluate(q, rates) as? CalcEngine.Result.Value)?.text?.takeIf { !it.equals(q, ignoreCase = true) }
        answer?.let { results.add(CastResult.Calculation(expression = q, answer = it)) }

        // 2. Empty query: nothing until the user types (All apps lives behind its own button).
        if (q.isEmpty()) return results

        // 3. Matching Apps (fuzzy scored)
        if (includeApps) {
            val matchedApps = apps.mapNotNull { app ->
                val score = fuzzyScore(q, app.label)
                if (score > 0) CastResult.AppMatch(app, score) else null
            }.sortedByDescending { it.score }.take(6)
            results.addAll(matchedApps)
        }

        // 3b. Android Settings pages ("notifications", "wifi", "battery"…)
        if (includeSettings && !q.startsWith(">")) {
            SystemSettingsCatalog.search(q).forEach { entry ->
                results.add(
                    CastResult.SystemAction(
                        id = SystemSettingsCatalog.ID_PREFIX + entry.action,
                        title = entry.title,
                        subtitle = "Android Settings",
                    ),
                )
            }
        }

        // 4. Matching Snippets
        snippets.filter {
            it.keyword.contains(q, ignoreCase = true) || it.title.contains(q, ignoreCase = true)
        }.take(4).forEach { snippet ->
            results.add(CastResult.SnippetMatch(snippet, snippet.content()))
        }

        // 5. Matching Clipboard History
        clips.filter { it.text.contains(q, ignoreCase = true) }
            .take(5)
            .forEach { results.add(CastResult.ClipboardMatch(it)) }

        // 6. System Quick Commands
        val actions = listOf(
            CastResult.SystemAction("ime_settings", "Enable GlassCast Keyboard", "Open Android Keyboard Settings"),
            CastResult.SystemAction("ime_picker", "Switch Keyboard", "Open Input Method Picker"),
            CastResult.SystemAction("home_settings", "Set Default Launcher", "Open Android Home App Settings"),
            CastResult.SystemAction(GLASSCAST_SETTINGS_ID, "GlassCast Settings", "Customize tint, grid & AI"),
        )
        actions.filter {
            it.title.contains(q, ignoreCase = true) ||
                it.subtitle.contains(q, ignoreCase = true) ||
                (it.id == GLASSCAST_SETTINGS_ID && q.length >= 2 && GlassCastSettingsKeywords.any { kw -> kw.startsWith(q.lowercase()) }) ||
                q.startsWith(">")
        }.forEach { results.add(it) }

        // 7. Web Fallback
        if (includeWeb && !q.startsWith(">")) {
            val encoded = java.net.URLEncoder.encode(q, "UTF-8")
            results.add(
                CastResult.WebSearch(
                    query = q,
                    engine = "Google",
                    url = "https://www.google.com/search?q=$encoded"
                )
            )
        }

        return results
    }

    /**
     * Fast fuzzy matcher tuned for launcher app names:
     * exact prefix > word boundary > tight subsequence.
     */
    fun fuzzyScore(query: String, target: String): Int {
        val q = query.lowercase()
        val t = target.lowercase()
        if (t == q) return 1000
        if (t.startsWith(q)) return 800 - (t.length - q.length)
        if (t.contains(" $q")) return 650
        if (t.contains(q)) return 500 - t.indexOf(q)

        // Subsequence match
        var qi = 0
        var score = 0
        var consecutive = 0
        for (ti in t.indices) {
            if (qi < q.length && t[ti] == q[qi]) {
                qi++
                consecutive++
                score += 10 + consecutive * 5
                if (ti == 0 || t[ti - 1] == ' ') score += 15
            } else {
                consecutive = 0
            }
        }
        return if (qi == q.length) score else 0
    }
}
