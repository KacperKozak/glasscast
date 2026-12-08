package dev.glasscast.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CommandEngineTest {
    @Test
    fun evaluatesBasicOperations() {
        assertEquals("10", MathEvaluator.evaluate("7 + 3"))
        assertEquals("4", MathEvaluator.evaluate("7 - 3"))
        assertEquals("100", MathEvaluator.evaluate("25*4"))
        assertEquals("2.5", MathEvaluator.evaluate("5 / 2"))
        assertEquals("1", MathEvaluator.evaluate("7 % 3"))
        assertEquals("512", MathEvaluator.evaluate("2^3^2"))
    }

    @Test
    fun respectsPrecedenceAndParentheses() {
        assertEquals("14", MathEvaluator.evaluate("2 + 3 * 4"))
        assertEquals("20", MathEvaluator.evaluate("(2 + 3) * 4"))
        assertEquals("-7", MathEvaluator.evaluate("-(2 + 3) - 2"))
    }

    @Test
    fun acceptsDecimalPointsAndCommas() {
        assertEquals("3.75", MathEvaluator.evaluate("1,5 + 2.25"))
        assertEquals("2.5", MathEvaluator.evaluate("1,25 × 2"))
        assertEquals("0.333333", MathEvaluator.evaluate("1 ÷ 3"))
    }

    @Test
    fun rejectsInvalidExpressionsAndPlainNumbers() {
        listOf("", "25", "2+", "(2+3", "2+3)", "1..2 + 3", "5 / 0", "hello").forEach {
            assertNull(it, MathEvaluator.evaluate(it))
        }
    }

    @Test
    fun fuzzyScoreRanksExactPrefixBoundaryAndSubsequence() {
        val scores = listOf("CAM", "Camera", "Open Cam", "Webcam", "Calculator Mode")
            .map { CommandEngine.fuzzyScore("cam", it) }
        assertTrue(scores.zipWithNext().all { (higher, lower) -> higher > lower })
        assertTrue(scores.last() > 0)
        assertEquals(0, CommandEngine.fuzzyScore("cam", "Contacts"))
    }

    @Test
    fun searchPlacesCalculationFirstAndWebFallbackLast() {
        val query = "25*4"
        val clip = ClipItem("Compute $query")
        val results = CommandEngine.search(" $query ", emptyList(), listOf(clip), emptyList())

        assertEquals(CastResult.Calculation(query, "100"), results.first())
        assertEquals(CastResult.ClipboardMatch(clip), results[1])
        assertEquals(
            CastResult.WebSearch(query, "Google", "https://www.google.com/search?q=25*4"),
            results.last(),
        )
    }

    @Test
    fun searchOrdersMatchingAppsByScore() {
        val labels = listOf("Calculator Mode", "Contacts", "Open Cam", "Camera", "CAM")
        val apps = labels.map { LaunchableApp(it, "test.app", it, null) }

        val results = CommandEngine.search("cam", apps, emptyList(), emptyList(), includeWeb = false)

        assertEquals(
            listOf("CAM", "Camera", "Open Cam", "Calculator Mode"),
            results.filterIsInstance<CastResult.AppMatch>().map { it.app.label },
        )
    }

    @Test
    fun searchCanExcludeAppsAndWebWhileRetainingSnippetsAndClips() {
        val app = LaunchableApp("Polish", "test.app", "Polish", null)
        val snippet = Snippet("pl", ";pl", "Polish Diacritics", "ąćęłńóśźż")
        val clip = ClipItem("Polish text")

        val results = CommandEngine.search(
            "polish", listOf(app), listOf(clip), listOf(snippet), includeApps = false, includeWeb = false,
        )

        assertEquals(listOf(CastResult.SnippetMatch(snippet, "ąćęłńóśźż"), CastResult.ClipboardMatch(clip)), results)
    }

    @Test
    fun commandQueryShowsSystemActions() {
        val results = CommandEngine.search(">", emptyList(), emptyList(), emptyList())

        assertEquals(
            listOf("ime_settings", "ime_picker", "home_settings", "glasscast_settings"),
            results.filterIsInstance<CastResult.SystemAction>().map { it.id },
        )
        assertEquals(4, results.size)
    }

    @Test
    fun settingsQueryFindsGlassCastSettings() {
        val results = CommandEngine.search("tint", emptyList(), emptyList(), emptyList(), includeWeb = false)

        assertEquals(listOf(CommandEngine.GLASSCAST_SETTINGS_ID), results.filterIsInstance<CastResult.SystemAction>().map { it.id })
    }

    @Test
    fun emptyQueryShowsNothing() {
        val results = CommandEngine.search("", emptyList(), listOf(ClipItem("copied")), emptyList())

        assertTrue(results.isEmpty())
    }

    @Test
    fun settingsQueryFindsAndroidSettingsPages() {
        fun ids(q: String) = CommandEngine.search(q, emptyList(), emptyList(), emptyList(), includeWeb = false)
            .filterIsInstance<CastResult.SystemAction>().map { it.id }

        assertEquals("android:android.settings.NOTIFICATION_SETTINGS", ids("notification").first())
        assertEquals("android:android.settings.WIFI_SETTINGS", ids("wifi").first())
        assertTrue("android:android.intent.action.POWER_USAGE_SUMMARY" in ids("battery"))
        assertTrue(CommandEngine.GLASSCAST_SETTINGS_ID in ids("settings"))
        assertTrue("android:android.settings.SETTINGS" in ids("settings"))
    }

    @Test
    fun settingsCanBeExcluded() {
        val results = CommandEngine.search("wifi", emptyList(), emptyList(), emptyList(), includeWeb = false, includeSettings = false)

        assertTrue(results.none { it is CastResult.SystemAction && it.id.startsWith("android:") })
    }
}
