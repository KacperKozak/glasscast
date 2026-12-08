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

    @Test fun rejectedFixIsLearned() {
        val e = TextEngine(Lexicon.fromScores(mapOf("żeby" to -2f)))
        assertEquals("żeby", e.confidentFix("zeby", false))
        e.user.reject("zeby", "żeby")
        assertNull(e.confidentFix("zeby", false))
        assertTrue(e.user.isKnown("zeby"))
    }
}
