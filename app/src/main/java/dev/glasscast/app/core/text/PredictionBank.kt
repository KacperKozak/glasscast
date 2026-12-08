package dev.glasscast.app.core.text

/**
 * AI continuations fetched for the text up to [anchor]. [anchor] ends where the word being typed
 * started, so every candidate's first word is a whole word that starts right at the anchor.
 * As the user keeps typing, [resolve] keeps the candidates that still fit: no new request needed.
 */
data class PredictionBank(val anchor: String, val candidates: List<List<String>>) {

    /**
     * Continuations that still fit [before] (the text up to the cursor), most likely first.
     * Each returned list starts with the word to type next (completing the half-typed one,
     * in the case it was typed). Empty when [before] left the anchor or nothing fits.
     */
    fun resolve(before: String): List<List<String>> {
        val delta = deltaSince(before) ?: return emptyList()
        val tokens = delta.split(WHITESPACE).filter { it.isNotEmpty() }
        val open = delta.isNotEmpty() && !delta.last().isWhitespace()
        val done = if (open) tokens.dropLast(1) else tokens
        val partial = if (open) tokens.last() else ""
        val out = ArrayList<List<String>>()
        for (c in candidates) {
            if (c.size <= done.size) continue
            if (done.indices.any { wordKey(done[it]) != wordKey(c[it]) }) continue
            val rest = c.drop(done.size)
            if (partial.isEmpty()) {
                out += rest
                continue
            }
            if (!looselyStartsWith(rest[0].trimEnd(*TRAILING_PUNCT), partial)) continue
            out += listOf(matchTypedCase(rest[0], partial)) + rest.drop(1)
        }
        return out.distinctBy { it.joinToString(" ") { w -> w.lowercase() } }
    }

    /**
     * What was typed after [anchor], or null when [before] left it. Long texts arrive as a window
     * of the last few hundred characters that slides as the user types, so a long anchor is
     * found by its tail instead of from the start.
     */
    private fun deltaSince(before: String): String? {
        if (before.startsWith(anchor)) return before.substring(anchor.length)
        if (anchor.length < TAIL) return null
        val i = before.lastIndexOf(anchor.takeLast(TAIL))
        return if (i < 0) null else before.substring(i + TAIL)
    }

    companion object {
        private const val TAIL = 80
        private val WHITESPACE = Regex("\\s+")
        private val TRAILING_PUNCT = charArrayOf(',', '.', '!', '?', ';', ':', '…')

        /** Where a request for [before] anchors: the start of the word being typed. */
        fun anchorOf(before: String): String = before.dropLast(trailingPartial(before).length)

        fun trailingPartial(before: String): String = before.takeLastWhile { it.isLetterOrDigit() || it == '\'' || it == '’' }

        /** Model reply, one continuation per line, into word lists (dedup, at most [max]). */
        fun parse(reply: String, max: Int = 8, maxWords: Int = 16): List<List<String>> =
            reply.lineSequence()
                .map { it.trim().trimStart('-', '•', '*', ' ').replace(Regex("""^\d+[.)]\s*"""), "").trim('"', '“', '”', '«', '»', ' ') }
                .filter { it.isNotEmpty() }
                .map { line -> line.split(WHITESPACE).filter { it.isNotEmpty() }.take(maxWords) }
                .filter { it.isNotEmpty() }
                .distinctBy { it.joinToString(" ").lowercase() }
                .take(max)
                .toList()

        private fun wordKey(w: String) = foldWord(w.trimEnd(*TRAILING_PUNCT))
    }
}

/**
 * [word] starts with [typed], where a plain letter also matches its accented forms ("zeb" fits
 * "żeby") but a typed accent must match exactly ("ż" never fits "zebra"). Case-insensitive.
 */
fun looselyStartsWith(word: String, typed: String): Boolean {
    val w = word.lowercase()
    val t = typed.lowercase()
    if (t.length > w.length) return false
    for (k in t.indices) {
        if (t[k] == w[k]) continue
        val plain = foldWord(t[k].toString()) == t[k].toString()
        if (!plain || foldWord(w[k].toString()) != t[k].toString()) return false
    }
    return true
}

/** [word] in the case the user started typing it ("Jutro" for "J", "JUTRO" for "JU"). */
fun matchTypedCase(word: String, typed: String): String = when {
    typed.length > 1 && typed.all { !it.isLetter() || it.isUpperCase() } -> word.uppercase()
    typed.firstOrNull()?.isUpperCase() == true -> word.replaceFirstChar { it.titlecase() }
    else -> word
}
