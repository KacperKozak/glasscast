package dev.glasscast.app.core.ai

/**
 * Alternatives for a word or a selected fragment, in context, via the configured AI provider.
 * Results are cached, so returning to the same word is instant.
 */
class AiVariants(private val provider: AiProvider) {
    private val cache = object : LinkedHashMap<String, List<String>>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, List<String>>?) = size > 64
    }

    fun cached(target: String, context: String): List<String>? = synchronized(cache) { cache[key(target, context)] }

    suspend fun variants(target: String, context: String, isPhrase: Boolean): List<String> {
        cached(target, context)?.let { return it }
        val prompt = if (isPhrase) PHRASE_PROMPT else WORD_PROMPT
        val input = "Context: $context\n${if (isPhrase) "Fragment" else "Word"}: $target"
        val lines = provider.transform(prompt, input).getOrNull().orEmpty()
            .lineSequence()
            .map { it.trim().trimStart('-', '•', '*', ' ').replace(Regex("""^\d+[.)]\s*"""), "").trim('"', '“', '”', ' ') }
            .filter { it.isNotEmpty() && !it.equals(target, ignoreCase = true) && it.length <= target.length * 3 + 24 }
            .distinct()
            .take(4)
            .toList()
        if (lines.isNotEmpty()) synchronized(cache) { cache[key(target, context)] = lines }
        return lines
    }

    private fun key(target: String, context: String) = target + "\u0000" + context

    private val nextCache = object : LinkedHashMap<String, List<String>>(32, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, List<String>>?) = size > 32
    }

    fun cachedNext(textBefore: String): List<String>? = synchronized(nextCache) { nextCache[textBefore] }

    /**
     * Likely next words after [textBefore] (the text up to the cursor). When it ends mid-word,
     * the first returned word is that word completed. Empty when the provider has no idea.
     */
    suspend fun nextWords(textBefore: String): Result<List<String>> {
        cachedNext(textBefore)?.let { return Result.success(it) }
        val midWord = textBefore.lastOrNull()?.isLetter() == true
        val input = "Text so far: «$textBefore»\nEnds mid-word: ${if (midWord) "yes" else "no"}"
        val result = provider.transform(NEXT_PROMPT, input)
        result.exceptionOrNull()?.let { android.util.Log.w("GlassCastAI", "next words failed: ${it.message}"); return Result.failure(it) }
        val words = result.getOrNull().orEmpty()
            .lineSequence().firstOrNull { it.isNotBlank() }.orEmpty()
            .trim().trim('«', '»', '"', '“', '”')
            .split(Regex("\\s+"))
            .filter { it.isNotEmpty() }
            .take(6)
        if (words.isNotEmpty()) synchronized(nextCache) { nextCache[textBefore] = words }
        return Result.success(words)
    }

    private companion object {
        const val WORD_PROMPT = "You help a mobile keyboard user pick a better word. Given a sentence and one word from it, " +
            "reply with up to 4 alternatives that fit the sentence: synonyms, a more precise or natural word, the correct " +
            "spelling or inflection, or the translation if the sentence mixes Polish and English. Match the original's " +
            "grammatical form and capitalization. One alternative per line, no numbering, no explanations."
        const val PHRASE_PROMPT = "You help a mobile keyboard user rephrase part of a message. Given the message and a " +
            "fragment of it, reply with 3 alternative versions of only that fragment that fit in place: clearer, more " +
            "natural, or more concise. Keep the language (Polish or English) and the tone. One per line, no numbering, " +
            "no quotes, no explanations."
        const val NEXT_PROMPT = "You are a mobile keyboard's next-words predictor. Given the text typed so far, " +
            "predict how the user most likely continues it: reply with only the next 2 to 6 words, on one line. " +
            "If the text ends mid-word, the first word of your reply must be that word completed (the whole word, " +
            "not just the missing letters). Same language (Polish or English), spelling with proper diacritics, " +
            "and the user's tone. No quotes, no explanations."
    }
}
