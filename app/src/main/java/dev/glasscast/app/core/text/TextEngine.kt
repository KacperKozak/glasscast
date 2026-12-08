package dev.glasscast.app.core.text

/** A word in a text buffer: [start] inclusive, [end] exclusive. */
data class WordSpan(val start: Int, val end: Int, val word: String)

/** A misspelled word with its best fix and alternatives (best first). */
data class Typo(val span: WordSpan, val fixes: List<String>) {
    val fix: String get() = fixes.first()
}

/** One slot of the suggestion strip. */
data class Suggestion(val word: String, val kind: Kind) {
    enum class Kind {
        /** Exactly what was typed (kept as is). */
        TYPED,
        /** What space will autocorrect to. */
        AUTO,
        /** Completion or alternative fix. */
        OTHER,
    }
}

/** What the user taught the keyboard: kept words, rejected and accepted fixes. */
interface UserWords {
    fun isKnown(word: String): Boolean
    fun isRejected(typed: String, fix: String): Boolean
    fun acceptCount(typed: String, fix: String): Int
    fun learnWord(word: String)
    fun reject(typed: String, fix: String)
    fun accept(typed: String, fix: String)
    /** A word typed and left as is; after a few times it counts as known. */
    fun typed(word: String)
}

class InMemoryUserWords : UserWords {
    val words = HashMap<String, Int>()
    val rejected = HashSet<String>()
    val accepted = HashMap<String, Int>()
    override fun isKnown(word: String) = (words[word.lowercase()] ?: 0) >= KNOWN_AFTER
    override fun isRejected(typed: String, fix: String) = pair(typed, fix) in rejected
    override fun acceptCount(typed: String, fix: String) = accepted[pair(typed, fix)] ?: 0
    override fun learnWord(word: String) { words[word.lowercase()] = KNOWN_AFTER }
    override fun reject(typed: String, fix: String) { rejected += pair(typed, fix); learnWord(typed) }
    override fun accept(typed: String, fix: String) { accepted.merge(pair(typed, fix), 1, Int::plus) }
    override fun typed(word: String) { words.merge(word.lowercase(), 1, Int::plus) }

    companion object {
        const val KNOWN_AFTER = 3
        fun pair(typed: String, fix: String) = typed.lowercase() + "→" + fix.lowercase()
    }
}

/**
 * Spelling engine shared by the keyboard (autocorrect, fix ladder, review) and, later, the
 * system spell checker. Pure Kotlin: no Android types, so it is unit-tested directly.
 */
class TextEngine(private val lexicon: Lexicon, val user: UserWords = InMemoryUserWords()) {

    fun words(text: String): List<WordSpan> =
        WORD.findAll(text).map { WordSpan(it.range.first, it.range.last + 1, it.value) }.toList()

    /** Unknown word that we would underline. Skips acronyms, names mid-sentence, numbers. */
    fun isSuspect(word: String, sentenceStart: Boolean): Boolean {
        if (word.length < 2 || word.any { it.isDigit() } || '\'' in word) return false
        if (word.length <= 5 && word.all { it.isUpperCase() }) return false
        if (!sentenceStart && word[0].isUpperCase()) return false
        if (lexicon.isKnown(word) || user.isKnown(word)) return false
        return true
    }

    fun fixes(word: String, limit: Int = 4): List<Fix> = lexicon.fixes(
        typed = word,
        limit = limit,
        boost = { fix -> (user.acceptCount(word, fix) * 0.3f).coerceAtMost(0.9f) },
        blocked = { fix -> user.isRejected(word, fix) },
    )

    /** Typo with fixes, or null when the word is fine (or nothing sensible is close). */
    fun typo(span: WordSpan, sentenceStart: Boolean): Typo? {
        if (!isSuspect(span.word, sentenceStart)) return null
        val f = fixes(span.word)
        return if (f.isEmpty()) null else Typo(span, f.map { it.word })
    }

    /**
     * Fix that is safe to apply on space without asking: a missing-diacritic form, or a
     * single slip to a common word with no close competitor. Never touches a word the user
     * already typed with Polish letters (that is deliberate spelling).
     */
    fun confidentFix(word: String, sentenceStart: Boolean): String? {
        if (!isSuspect(word, sentenceStart)) return null
        val f = fixes(word, limit = 2)
        val best = f.firstOrNull() ?: return null
        val second = f.getOrNull(1)
        val margin = if (second == null) Float.MAX_VALUE else best.score - second.score
        val diacriticOnly = foldWord(best.word) == foldWord(word)
        // Accent fixes rank first by design; only another accent form ("sad" → sąd / sad?) competes.
        val accentRival = second?.takeIf { foldWord(it.word) == foldWord(word) }
        return when {
            diacriticOnly -> best.word.takeIf { accentRival == null || best.score - accentRival.score >= 0.25f }
            word.any { it in POLISH } -> null
            word.length < 4 -> null
            best.cost > 1.1f -> null
            (lexicon.score(best.word) ?: -99f) < -5.5f -> null
            margin < 0.8f -> null
            // Looks like the start of a common word ("dzia" → działa), not a slip ("dziś").
            (lexicon.completions(word, limit = 1).firstOrNull()?.score ?: -99f) > best.score - 0.5f -> null
            else -> best.word
        }
    }

    /**
     * Gboard-style strip for the word being typed: always 3 slots [left, center, right], null = empty. The center is what
     * space does: the autocorrection (AUTO) or the typed word when it is fine.
     */
    fun suggest(typed: String, sentenceStart: Boolean): List<Suggestion?> {
        if (typed.isEmpty()) return listOf(null, null, null)
        val auto = confidentFix(typed, sentenceStart)
        val suspect = isSuspect(typed, sentenceStart)
        val candidates = LinkedHashSet<String>()
        val pool = ArrayList<Fix>()
        pool += lexicon.completions(typed, limit = 4) { user.isRejected(typed, it) }
        if (suspect) pool += fixes(typed, limit = 3)
        pool.sortedByDescending { it.score }.forEach { if (it.word != typed && it.word != auto) candidates += it.word }
        val others = candidates.toList()
        val typedSlot = Suggestion(typed, Suggestion.Kind.TYPED)
        fun other(i: Int) = others.getOrNull(i)?.let { Suggestion(it, Suggestion.Kind.OTHER) }
        // The user just undid this fix on space: never autocorrect it again, but keep offering it.
        val undone = if (auto == null) lexicon.fixes(typed, limit = 1).firstOrNull()?.word?.takeIf { user.isRejected(typed, it) } else null
        return when {
            auto != null -> listOf(typedSlot, Suggestion(auto, Suggestion.Kind.AUTO), other(0))
            undone != null -> listOf(typedSlot, Suggestion(undone, Suggestion.Kind.OTHER), others.firstOrNull { it != undone }?.let { Suggestion(it, Suggestion.Kind.OTHER) })
            // Typed a rare "word" that is really the start of a common one ("th" → the): lead with it.
            suspect || (pool.maxOfOrNull { it.score } ?: -99f) > (lexicon.score(typed) ?: -99f) + 1.5f ->
                listOf(typedSlot, other(0), other(1))
            else -> listOf(other(0), typedSlot, other(1))
        }
    }

    /** Typos in [text], in reading order. */
    fun scan(text: String): List<Typo> = words(text).mapNotNull { span -> typo(span, isSentenceStart(text, span.start)) }

    fun isSentenceStart(text: String, index: Int): Boolean {
        var i = index - 1
        while (i >= 0 && text[i].isWhitespace()) i--
        return i < 0 || text[i] in ".!?\n"
    }

    companion object {
        private val WORD = Regex("""\p{L}+(?:'\p{L}+)*""")
        private const val POLISH = "ąćęłńóśźżĄĆĘŁŃÓŚŹŻ"
    }
}
