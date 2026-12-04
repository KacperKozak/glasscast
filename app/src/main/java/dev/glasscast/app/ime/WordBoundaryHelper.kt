package dev.glasscast.app.ime

/**
 * Pure Kotlin helper for snapped word-boundary selection and cursor stepping.
 */
object WordBoundaryHelper {
    /**
     * Given a full text buffer and a starting cursor/anchor index, steps `wordSteps` words
     * left (negative) or right (positive) and returns the snapped character index.
     */
    fun stepWords(text: String, anchor: Int, wordSteps: Int): Int {
        val clampedAnchor = anchor.coerceIn(0, text.length)
        if (wordSteps == 0) return clampedAnchor

        var idx = clampedAnchor
        if (wordSteps < 0) {
            repeat(-wordSteps) {
                idx = previousWordStart(text, idx)
            }
        } else {
            repeat(wordSteps) {
                idx = nextWordEnd(text, idx)
            }
        }
        return idx.coerceIn(0, text.length)
    }

    fun previousWordStart(text: String, from: Int): Int {
        var i = from.coerceIn(0, text.length)
        while (i > 0 && text[i - 1].isWhitespace()) i--
        if (i == 0) return 0
        val isWord = isWordChar(text[i - 1])
        while (i > 0 && !text[i - 1].isWhitespace() && isWordChar(text[i - 1]) == isWord) {
            i--
        }
        return i
    }

    fun nextWordEnd(text: String, from: Int): Int {
        var i = from.coerceIn(0, text.length)
        val n = text.length
        while (i < n && text[i].isWhitespace()) i++
        if (i >= n) return n
        val isWord = isWordChar(text[i])
        while (i < n && !text[i].isWhitespace() && isWordChar(text[i]) == isWord) {
            i++
        }
        return i
    }

    private fun isWordChar(ch: Char): Boolean = ch.isLetterOrDigit() || ch == '_'
}
