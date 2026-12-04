package dev.glasscast.app.core.ai

import dev.glasscast.app.ime.WordBoundaryHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WordDiffTest {
    @Test
    fun computeAndReconstructPreservesToggledHunks() {
        val original = "ktury rok mamy teraz"
        val revised = "który rok mamy dzisiaj"
        val segments = WordDiff.compute(original, revised)

        val changes = segments.filterIsInstance<DiffSegment.Change>()
        assertEquals(2, changes.size)
        assertEquals("który rok mamy dzisiaj", WordDiff.reconstruct(segments))

        // Reject the second change ("teraz" -> "dzisiaj"), keep the first ("ktury" -> "który")
        val toggled = WordDiff.toggleHunk(segments, changes[1].id)
        assertEquals("który rok mamy teraz", WordDiff.reconstruct(toggled))
    }

    @Test
    fun identicalStringsProduceNoChanges() {
        val segments = WordDiff.compute("cześć świat", "cześć świat")
        assertTrue(segments.none { it is DiffSegment.Change })
        assertEquals("cześć świat", WordDiff.reconstruct(segments))
    }

    @Test
    fun wordBoundaryHelperSnapsLeftAndRight() {
        val text = "który rok mamy dzisiaj"
        assertEquals(15, WordBoundaryHelper.stepWords(text, text.length, -1))
        assertEquals(10, WordBoundaryHelper.stepWords(text, text.length, -2))
        assertEquals(0, WordBoundaryHelper.stepWords(text, text.length, -10))
        assertEquals(5, WordBoundaryHelper.stepWords(text, 0, 1))
        assertEquals(9, WordBoundaryHelper.stepWords(text, 0, 2))
    }
}
