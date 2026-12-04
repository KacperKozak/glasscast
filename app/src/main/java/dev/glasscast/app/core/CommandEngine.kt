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
    fun search(
        query: String,
        apps: List<LaunchableApp>,
        clips: List<ClipItem>,
        snippets: List<Snippet>,
        includeApps: Boolean = true,
        includeWeb: Boolean = true,
    ): List<CastResult> {
        val q = query.trim()
        val results = mutableListOf<CastResult>()

        // 1. Instant Calculator
        MathEvaluator.evaluate(q)?.let { answer ->
            results.add(CastResult.Calculation(expression = q, answer = answer))
        }

        // 2. Empty query: show recent apps / clips / snippets
        if (q.isEmpty()) {
            if (includeApps) {
                results.addAll(apps.take(8).map { CastResult.AppMatch(it, 0) })
            }
            results.addAll(snippets.take(3).map { CastResult.SnippetMatch(it, it.content()) })
            results.addAll(clips.take(4).map { CastResult.ClipboardMatch(it) })
            return results
        }

        // 3. Matching Apps (fuzzy scored)
        if (includeApps) {
            val matchedApps = apps.mapNotNull { app ->
                val score = fuzzyScore(q, app.label)
                if (score > 0) CastResult.AppMatch(app, score) else null
            }.sortedByDescending { it.score }.take(6)
            results.addAll(matchedApps)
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
        )
        actions.filter {
            it.title.contains(q, ignoreCase = true) ||
                it.subtitle.contains(q, ignoreCase = true) ||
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
