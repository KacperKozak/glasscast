package dev.glasscast.app.core.text

import java.io.BufferedReader
import java.text.Normalizer
import kotlin.math.log10

/** Lowercase, strip diacritics, ł→l: the key shared by "zeby" and "żeby". */
fun foldWord(word: String): String {
    val lower = word.lowercase().replace('ł', 'l')
    val decomposed = Normalizer.normalize(lower, Normalizer.Form.NFD)
    val out = StringBuilder(decomposed.length)
    for (ch in decomposed) if (Character.getType(ch) != Character.NON_SPACING_MARK.toInt()) out.append(ch)
    return out.toString()
}

/** A spelling fix for one word. Lower [cost] = closer to what was typed. */
data class Fix(val word: String, val cost: Float, val score: Float)

/**
 * Merged Polish + English word list with frequency scores, plus the spelling-fix search.
 * Scores are log10(relative frequency) per language (≈ -1.5 for "nie" / "the", ≈ -7 for rare).
 */
class Lexicon private constructor(
    private val scores: HashMap<String, Float>,
    private val byFold: HashMap<String, Array<String>>,
) {
    /** Fold keys in sorted order, for prefix (completion) lookups. */
    private val sortedFolds: Array<String> = byFold.keys.toTypedArray().also { it.sort() }

    /**
     * Most frequent words starting with [prefix] (diacritics optional: "dzia" → "działa"),
     * excluding the prefix itself. Longer completions pay a small penalty per extra letter.
     */
    fun completions(prefix: String, limit: Int = 3, blocked: (String) -> Boolean = { false }): List<Fix> {
        val lower = prefix.lowercase()
        val folded = foldWord(lower)
        if (folded.isEmpty()) return emptyList()
        var i = sortedFolds.binarySearch(folded).let { if (it < 0) -it - 1 else it }
        val out = ArrayList<Fix>()
        while (i < sortedFolds.size && sortedFolds[i].startsWith(folded)) {
            val key = sortedFolds[i++]
            for (w in byFold.getValue(key)) {
                if (w == lower || w.length <= lower.length || blocked(w)) continue
                // Letters the user did type with diacritics must match ("ż" never completes to "z…").
                if (!w.startsWithLoosely(lower)) continue
                val extra = w.length - lower.length
                out += Fix(w.matchCase(prefix), 0f, scores.getValue(w) - extra * COMPLETION_LETTER_COST)
            }
        }
        out.sortByDescending { it.score }
        return out.take(limit)
    }

    private fun String.startsWithLoosely(typed: String): Boolean {
        for (k in typed.indices) {
            val t = typed[k]
            if (t != this[k] && foldWord(t.toString()) == t.toString()) {
                // Plain letter typed: any accented form is fine.
                if (foldWord(this[k].toString()) != t.toString()) return false
            } else if (t != this[k]) return false
        }
        return true
    }
    val size: Int get() = scores.size

    fun score(word: String): Float? = scores[word.lowercase()]

    fun isKnown(word: String): Boolean = scores.containsKey(word.lowercase())

    /**
     * Candidate fixes for [typed] (case-insensitive), best first. Checks, in order of trust:
     * missing diacritics, then 1 edit (keyboard-aware), then 2 edits for longer words.
     * [boost] lowers the cost of fixes the user accepted before; [blocked] hides rejected ones.
     */
    fun fixes(
        typed: String,
        limit: Int = 4,
        boost: (String) -> Float = { 0f },
        blocked: (String) -> Boolean = { false },
    ): List<Fix> {
        val lower = typed.lowercase()
        val folded = foldWord(lower)
        if (folded.isEmpty()) return emptyList()
        val best = HashMap<String, Float>()
        fun offer(key: String, cost: Float) {
            val words = byFold[key] ?: return
            for (w in words) {
                if (w == lower || blocked(w)) continue
                // Same letters, only diacritics differ: nearly free.
                val c = if (key == folded) DIACRITIC_COST else cost
                val prev = best[w]
                if (prev == null || c < prev) best[w] = c
            }
        }
        offer(folded, DIACRITIC_COST)
        val edits1 = edits(folded)
        for ((e, c) in edits1) offer(e, c)
        if (best.isEmpty() && folded.length >= 5) {
            for ((e1, c1) in edits1) for ((e2, c2) in edits(e1)) offer(e2, c1 + c2)
        }
        // Same letters minus Polish marks ("zle" → "źle") is by far the most common slip, so it
        // outranks any different word ("ale"), however frequent, unless it is a rarity.
        fun accentOnly(w: String) = foldWord(w) == folded && scores.getValue(w) > ACCENT_MIN_SCORE
        return best.entries
            .map { (w, c) ->
                val cost = (c - boost(w)).coerceAtLeast(0f)
                Fix(w.matchCase(typed), cost, scores.getValue(w) - cost * COST_WEIGHT)
            }
            .sortedWith(compareByDescending<Fix> { accentOnly(it.word.lowercase()) }.thenByDescending { it.score })
            .take(limit)
    }

    /** Edits of a folded word with their cost: transpose, adjacent-key swap, drop, add. */
    private fun edits(w: String): List<Pair<String, Float>> {
        val out = ArrayList<Pair<String, Float>>(w.length * 56 + 26)
        for (i in w.indices) {
            // Extra letter typed. Doubled letters ("kooment") are the cheapest slip.
            val dropCost = if (i > 0 && w[i] == w[i - 1]) 0.6f else 1.1f
            out += w.removeRange(i, i + 1) to dropCost
            if (i < w.length - 1) {
                out += (w.substring(0, i) + w[i + 1] + w[i] + w.substring(i + 2)) to 0.9f
            }
            for (ch in ALPHABET) if (ch != w[i]) {
                val cost = if (adjacent(w[i], ch)) 0.8f else 1.4f
                out += (w.substring(0, i) + ch + w.substring(i + 1)) to cost
            }
        }
        for (i in 0..w.length) for (ch in ALPHABET) {
            out += (w.substring(0, i) + ch + w.substring(i)) to 1.1f
        }
        return out
    }

    companion object {
        const val DIACRITIC_COST = 0.2f
        const val COST_WEIGHT = 1.6f
        const val COMPLETION_LETTER_COST = 0.08f
        private const val ACCENT_MIN_SCORE = -6.5f
        private const val ALPHABET = "abcdefghijklmnopqrstuvwxyz"
        private val ROWS = listOf("qwertyuiop", "asdfghjkl", "zxcvbnm")
        private val POS: Map<Char, Pair<Int, Int>> = buildMap {
            ROWS.forEachIndexed { r, row -> row.forEachIndexed { c, ch -> put(ch, r to c) } }
        }

        private fun adjacent(a: Char, b: Char): Boolean {
            val (ra, ca) = POS[a] ?: return false
            val (rb, cb) = POS[b] ?: return false
            return kotlin.math.abs(ra - rb) <= 1 && kotlin.math.abs(ca - cb) <= 1
        }

        /** Reads "word<TAB>count" lists (one per language); a word keeps its best score. */
        fun load(readers: List<BufferedReader>): Lexicon {
            val scores = HashMap<String, Float>(90_000)
            for (reader in readers) {
                val rows = reader.useLines { lines ->
                    lines.mapNotNull { line ->
                        val tab = line.indexOf('\t')
                        if (tab <= 0) null else line.substring(0, tab) to line.substring(tab + 1).toLong()
                    }.toList()
                }
                val total = rows.sumOf { it.second }.toDouble().coerceAtLeast(1.0)
                for ((w, n) in rows) {
                    val s = log10(n / total).toFloat()
                    val prev = scores[w]
                    if (prev == null || s > prev) scores[w] = s
                }
            }
            return fromScores(scores)
        }

        fun fromScores(scores: Map<String, Float>): Lexicon {
            val map = HashMap(scores)
            val folds = HashMap<String, MutableList<String>>(map.size)
            for (w in map.keys) folds.getOrPut(foldWord(w)) { ArrayList(1) }.add(w)
            val byFold = HashMap<String, Array<String>>(folds.size)
            for ((k, v) in folds) byFold[k] = v.toTypedArray()
            return Lexicon(map, byFold)
        }
    }
}

/** "Zeby" → "Żeby", "ZEBY" → "ŻEBY", "zeby" → "żeby". */
internal fun String.matchCase(typed: String): String = when {
    typed.length > 1 && typed.all { !it.isLetter() || it.isUpperCase() } -> uppercase()
    typed.firstOrNull()?.isUpperCase() == true -> replaceFirstChar { it.uppercaseChar() }
    else -> this
}
