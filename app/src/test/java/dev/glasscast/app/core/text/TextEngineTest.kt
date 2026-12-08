package dev.glasscast.app.core.text

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TextEngineTest {
    private val engine: TextEngine by lazy {
        val dir = listOf(File("src/main/assets/dict"), File("app/src/main/assets/dict")).first { it.exists() }
        TextEngine(Lexicon.load(listOf("pl", "en").map { File(dir, "$it.tsv").bufferedReader() }))
    }

    @Test fun restoresPolishDiacritics() {
        assertEquals("żeby", engine.confidentFix("zeby", false))
        assertEquals("wysłałem", engine.confidentFix("wyslalem", false))
        assertEquals("sprawdzić", engine.confidentFix("sprawdzic", false))
        assertEquals("dziękuję", engine.confidentFix("dziekuje", false))
        assertEquals("Żeby", engine.confidentFix("Zeby", true))
        // Missing accent beats a more frequent different word ("ale").
        assertEquals("źle", engine.confidentFix("zle", false))
        assertEquals("źle", engine.typo(WordSpan(0, 3, "zle"), false)?.fix)
    }

    @Test fun fixesEnglishSlips() {
        assertEquals("definitely", engine.typo(WordSpan(0, 9, "definitly"), false)?.fix)
        assertEquals("the", engine.typo(WordSpan(0, 3, "teh"), false)?.fix)
        assertEquals("receive", engine.confidentFix("recieve", false))
    }

    @Test fun leavesKnownWordsNamesAndAcronymsAlone() {
        for (w in listOf("nie", "to", "jest", "deploy", "the", "spotkanie", "jutro")) assertNull(w, engine.typo(WordSpan(0, w.length, w), false))
        assertNull(engine.typo(WordSpan(0, 2, "PR"), false))
        assertNull(engine.typo(WordSpan(0, 6, "Kacper"), false))
    }

    @Test fun scanFindsTyposInOrder() {
        val typos = engine.scan("Hej, wyslalem PR zeby sprawdzic ten deploy — definitly")
        assertEquals(listOf("wysłałem", "żeby", "sprawdzić", "definitely"), typos.map { it.fix })
    }

    @Test fun suggestionStrip() {
        // Unknown word: typed stays on the left, best guess in the center.
        val dzial = engine.suggest("dzial", false)
        assertEquals(Suggestion("dzial", Suggestion.Kind.TYPED), dzial[0])
        assertTrue(dzial[1]?.word in setOf("dział", "działa"))
        // Confident fix: the center is what space will autocorrect to.
        assertEquals(Suggestion("żeby", Suggestion.Kind.AUTO), engine.suggest("zeby", false)[1])
        // Prefix: completions around the (known) typed word, diacritics optional.
        val dzia = engine.suggest("dzia", false)
        println("dzia -> $dzia")
        assertTrue(dzia.filterNotNull().any { it.word.startsWith("dział") })
        assertNull(engine.confidentFix("dzia", false))
        val the = engine.suggest("th", false)
        println("th -> $the")
        assertTrue(the.filterNotNull().any { it.word == "the" || it.word == "that" })
        // "ż" typed never completes to a plain "z" word.
        assertTrue(engine.suggest("ż", false).filterNotNull().filter { it.kind == Suggestion.Kind.OTHER }.all { it.word.startsWith("ż") })
    }

    @Test fun rejectedFixIsLearned() {
        val e = TextEngine(Lexicon.fromScores(mapOf("żeby" to -2f)))
        assertEquals("żeby", e.confidentFix("zeby", false))
        e.user.reject("zeby", "żeby")
        assertNull(e.confidentFix("zeby", false))
        assertTrue(e.user.isKnown("zeby"))
    }

    @Test
    fun undoneFixStaysOfferedButNotAuto() {
        val e = TextEngine(Lexicon.fromScores(mapOf("była" to -3f, "byłam" to -4f)))
        e.user.reject("byla", "była")
        assertEquals(null, e.confidentFix("byla", sentenceStart = false))
        val strip = e.suggest("byla", sentenceStart = false)
        assertEquals("była", strip[1]?.word)
        assertEquals(Suggestion.Kind.OTHER, strip[1]?.kind)
    }
}
