package dev.glasscast.app.core.ai

sealed interface DiffSegment {
    data class Unchanged(val text: String) : DiffSegment
    data class Change(
        val id: Int,
        val original: String,
        val replacement: String,
        val accepted: Boolean = true,
    ) : DiffSegment
}

/**
 * Word-level LCS diff engine that preserves exact whitespace/punctuation and groups
 * contiguous edits into individually toggleable Change hunks.
 */
object WordDiff {
    // Splits into word tokens, whitespace runs, or single punctuation chars
    private val tokenRegex = Regex("""[\p{L}\p{N}_]+|\s+|[^\p{L}\p{N}_\s]""")

    fun tokenize(text: String): List<String> =
        tokenRegex.findAll(text).map { it.value }.toList()

    fun compute(original: String, revised: String): List<DiffSegment> {
        if (original == revised) {
            return if (original.isEmpty()) emptyList() else listOf(DiffSegment.Unchanged(original))
        }
        val a = tokenize(original)
        val b = tokenize(revised)
        val n = a.size
        val m = b.size

        // Standard DP table for LCS
        val dp = Array(n + 1) { IntArray(m + 1) }
        for (i in n - 1 downTo 0) {
            for (j in m - 1 downTo 0) {
                dp[i][j] = if (a[i] == b[j]) {
                    dp[i + 1][j + 1] + 1
                } else {
                    maxOf(dp[i + 1][j], dp[i][j + 1])
                }
            }
        }

        // Backtrack into raw operations
        val segments = mutableListOf<DiffSegment>()
        val unchangedBuf = StringBuilder()
        val origBuf = StringBuilder()
        val revBuf = StringBuilder()
        var nextId = 0

        fun flushUnchanged() {
            if (unchangedBuf.isNotEmpty()) {
                segments.add(DiffSegment.Unchanged(unchangedBuf.toString()))
                unchangedBuf.clear()
            }
        }

        fun flushChange() {
            if (origBuf.isNotEmpty() || revBuf.isNotEmpty()) {
                segments.add(
                    DiffSegment.Change(
                        id = nextId++,
                        original = origBuf.toString(),
                        replacement = revBuf.toString(),
                        accepted = true,
                    ),
                )
                origBuf.clear()
                revBuf.clear()
            }
        }

        var i = 0
        var j = 0
        while (i < n || j < m) {
            when {
                i < n && j < m && a[i] == b[j] -> {
                    flushChange()
                    unchangedBuf.append(a[i])
                    i++
                    j++
                }
                i < n && (j == m || dp[i + 1][j] >= dp[i][j + 1]) -> {
                    flushUnchanged()
                    origBuf.append(a[i])
                    i++
                }
                else -> {
                    flushUnchanged()
                    revBuf.append(b[j])
                    j++
                }
            }
        }
        flushChange()
        flushUnchanged()
        return segments
    }

    fun reconstruct(segments: List<DiffSegment>): String = buildString {
        for (seg in segments) {
            when (seg) {
                is DiffSegment.Unchanged -> append(seg.text)
                is DiffSegment.Change -> append(if (seg.accepted) seg.replacement else seg.original)
            }
        }
    }

    fun toggleHunk(segments: List<DiffSegment>, hunkId: Int): List<DiffSegment> =
        segments.map { seg ->
            if (seg is DiffSegment.Change && seg.id == hunkId) {
                seg.copy(accepted = !seg.accepted)
            } else {
                seg
            }
        }
}
