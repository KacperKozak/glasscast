package dev.glasscast.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SnippetMatchTest {
    private val phone = Snippet("1", "513", "513", "513992996")
    private val shrug = Snippet("2", ";shrug", "Shrug", "x")
    private val all = listOf(phone, shrug)

    @Test fun keywordAtStartMatches() = assertEquals(phone to 0, SnippetStore.match("513", all))
    @Test fun keywordAfterSpaceMatches() = assertEquals(phone to 5, SnippetStore.match("call 513", all))
    @Test fun keywordInsideWordDoesNot() = assertNull(SnippetStore.match("1513", all))
    @Test fun punctuationKeywordMatches() = assertEquals(shrug to 3, SnippetStore.match("ok ;shrug", all))
    @Test fun partialDoesNot() = assertNull(SnippetStore.match("51", all))
}

class SnippetRankTest {
    private val a = Snippet("a", "a", "A", "1")
    private val b = Snippet("b", "b", "B", "2")
    private val c = Snippet("c", "c", "C", "3")
    private val day = 24 * 60 * 60 * 1000L

    @Test fun usedFirstUnusedKeepOrder() {
        val usage = mapOf("c" to SnippetStore.Usage(1.0, 0L))
        assertEquals(listOf(c, a, b), SnippetStore.ranked(listOf(a, b, c), usage, now = 0L))
    }

    @Test fun oldUseFadesBehindRecent() {
        val usage = mapOf("a" to SnippetStore.Usage(3.0, 0L), "b" to SnippetStore.Usage(1.0, 60 * day))
        // a: 3 halved ~4 times ≈ 0.19 < b: 1
        assertEquals(listOf(b, a, c), SnippetStore.ranked(listOf(a, b, c), usage, now = 60 * day))
    }
}
