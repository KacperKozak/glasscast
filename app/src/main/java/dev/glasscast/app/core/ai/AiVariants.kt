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
        val lines = provider.transform(prompt, input, VARIANT_OPTIONS).getOrNull().orEmpty()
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

    private val nextCache = object : LinkedHashMap<String, List<List<String>>>(32, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, List<List<String>>>?) = size > 32
    }

    fun cachedNext(textBefore: String): List<List<String>>? = synchronized(nextCache) { nextCache[textBefore] }

    /**
     * Several likely continuations of [textBefore] (the text up to the cursor), most likely first,
     * each starting with a different word. When it ends mid-word, every first word completes it.
     */
    suspend fun nextWords(textBefore: String, avoid: List<String> = emptyList()): Result<List<List<String>>> {
        if (avoid.isEmpty()) cachedNext(textBefore)?.let { return Result.success(it) }
        val midWord = textBefore.lastOrNull()?.isLetter() == true
        val input = "Text before the cursor: «$textBefore»\nEnds mid-word: ${if (midWord) "yes" else "no"}" +
            (if (avoid.isEmpty()) "" else "\nAlready offered, give different ones: " + avoid.joinToString(" | "))
        val result = provider.transform(NEXT_PROMPT, input, NEXT_OPTIONS)
        result.exceptionOrNull()?.let { android.util.Log.w("GlassCastAI", "next words failed: ${it.message}"); return Result.failure(it) }
        val candidates = dev.glasscast.app.core.text.PredictionBank.parse(result.getOrNull().orEmpty())
        if (candidates.isNotEmpty() && avoid.isEmpty()) synchronized(nextCache) { nextCache[textBefore] = candidates }
        return Result.success(candidates)
    }

    internal companion object {
        const val WORD_PROMPT = "You help a mobile keyboard user pick a better word. Given a sentence and one word from it, " +
            "reply with up to 4 alternatives that fit the sentence: synonyms, a more precise or natural word, the correct " +
            "spelling or inflection, or the translation if the sentence mixes Polish and English. Match the original's " +
            "grammatical form and capitalization. One alternative per line, no numbering, no explanations."
        const val PHRASE_PROMPT = "You help a mobile keyboard user rephrase part of a message. Given the message and a " +
            "fragment of it, reply with 3 alternative versions of only that fragment that fit in place: clearer, more " +
            "natural, or more concise. Keep the language (Polish or English) and the tone. One per line, no numbering, " +
            "no quotes, no explanations."
        // Static (cacheable by the provider); the text goes in the user message.
        const val NEXT_PROMPT = "You are a mobile keyboard's next-words predictor. Given the text before the cursor, " +
            "output 8 continuations, one per line, each running to the natural end of the current sentence (usually " +
            "3 to 12 words, with its closing punctuation). Line 1: the most likely continuation. Lines 2-3: begin with " +
            "the same first 1-2 words as line 1, then go a different way. Lines 4-5: begin with the same first 3-5 " +
            "words as line 1, then end differently. Lines 6-8: each begins with a first word different from line 1 " +
            "and from each other. If the text ends mid-word, the first word of every line must be that word completed " +
            "(the whole word, not just the missing letters). Same language as the text (Polish or English), proper " +
            "diacritics, the user's tone. No numbering, quotes, or explanations."
        val VARIANT_OPTIONS = AiRequestOptions(maxTokens = 240, temperature = 0.7, noReasoning = true, readTimeoutMs = 15_000)
        // Room for ~100 tokens of answer plus a thinking model's minimal reasoning (some ignore "off").
        val NEXT_OPTIONS = AiRequestOptions(
            maxTokens = 400, temperature = 0.5, noReasoning = true, readTimeoutMs = 6_000, dropCutLine = true, typingModel = true,
        )
    }
}
