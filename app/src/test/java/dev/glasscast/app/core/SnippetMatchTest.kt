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
