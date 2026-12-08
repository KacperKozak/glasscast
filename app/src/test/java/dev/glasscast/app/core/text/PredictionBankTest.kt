package dev.glasscast.app.core.text

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PredictionBankTest {
    private val bank = PredictionBank(
        anchor = "Jak ",
        candidates = listOf(
            listOf("tam", "u", "Ciebie?"),
            listOf("się", "masz?"),
            listOf("to", "zrobić"),
            listOf("żeby", "nie"),
        ),
    )

    @Test
    fun allCandidatesAtTheAnchor() {
        assertEquals(4, bank.resolve("Jak ").size)
        assertEquals(listOf("tam", "u", "Ciebie?"), bank.resolve("Jak ").first())
    }

    @Test
    fun typingFiltersWithoutNewRequest() {
        assertEquals(listOf(listOf("tam", "u", "Ciebie?"), listOf("to", "zrobić")), bank.resolve("Jak t"))
        assertEquals(listOf(listOf("się", "masz?")), bank.resolve("Jak sie"))
        assertEquals(listOf(listOf("żeby", "nie")), bank.resolve("Jak zeb"))
        assertTrue(bank.resolve("Jak x").isEmpty())
    }

    @Test
    fun acceptedWordsAdvanceTheCandidate() {
        assertEquals(listOf(listOf("u", "Ciebie?")), bank.resolve("Jak tam "))
        assertEquals(listOf(listOf("Ciebie?")), bank.resolve("Jak tam u C"))
        assertTrue(bank.resolve("Jak tam u Ciebie? ").isEmpty())
    }

    @Test
    fun leavingTheAnchorDropsEverything() {
        assertTrue(bank.resolve("Ja").isEmpty())
        assertTrue(bank.resolve("Kiedy ").isEmpty())
    }

    @Test
    fun typedCaseIsKept() {
        assertEquals("Tam", bank.resolve("Jak T").first().first())
    }

    @Test
    fun accentTypedMustMatch() {
        assertTrue(looselyStartsWith("żeby", "zeb"))
        assertTrue(!looselyStartsWith("zebra", "ż"))
    }

    @Test
    fun anchorAndParse() {
        assertEquals("Jak ", PredictionBank.anchorOf("Jak ta"))
        assertEquals("Jak ", PredictionBank.anchorOf("Jak "))
        assertEquals(
            listOf(listOf("tam", "u", "Ciebie?"), listOf("się", "masz?")),
            PredictionBank.parse("1. tam u Ciebie?\n- się masz?\n\n\"tam u Ciebie?\""),
        )
    }

    @Test
    fun slidingWindowStillMatches() {
        val head = "x".repeat(200) + " Napisałem już wszystko, co trzeba, i teraz tylko czekam na odpowiedź od nich. Jak "
        val long = PredictionBank(head, listOf(listOf("tam", "u", "Ciebie?")))
        // Window slid by 5 characters while the user typed "tam u".
        assertEquals(listOf(listOf("Ciebie?")), long.resolve(head.drop(5) + "tam u C"))
        assertTrue(long.resolve("Jak ").isEmpty())
    }
}
