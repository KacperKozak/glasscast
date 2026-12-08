package dev.glasscast.app.ime

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import com.adamglin.phosphoricons.regular.ArrowRight
import com.adamglin.phosphoricons.Regular
import com.adamglin.PhosphorIcons
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.glasscast.app.core.ai.AiVariants
import dev.glasscast.app.core.text.Suggestion
import dev.glasscast.app.core.text.PredictionBank
import dev.glasscast.app.core.text.TextEngine
import dev.glasscast.app.core.text.foldWord
import dev.glasscast.app.core.text.Typo
import dev.glasscast.app.core.text.WordSpan
import dev.glasscast.app.ui.theme.GlassColors
import dev.glasscast.app.ui.theme.GlassShapes
import dev.glasscast.app.ui.theme.LocalGlassTint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs

/** Text before the cursor the AI sees for next-word prediction. */
private const val PREDICT_WINDOW = 300
/** Rows of endings the aim panel shows (likeliest at the bottom, by the thumb). */
internal const val AIM_ROWS = 6
/** Rows are ~26dp apart on screen; the thumb travels ~33dp per row. */
private const val AIM_GAIN_Y = 0.78f
private const val PREFETCH_PAUSE_MS = 250L
private const val AI_BACKOFF_MS = 30_000L
private const val CASE_AFTER_TYPING_MS = 1200L
private const val MIN_REQUEST_GAP_MS = 1200L
private const val SPACE_EATING_MARKS = ",.!?:;"

private val WRAP_PAIRS = mapOf("(" to ")", "[" to "]", "{" to "}", "<" to ">", "\"" to "\"", "`" to "`", "'" to "'", "„" to "”")

internal fun isSpaceEatingMark(s: String) = s.length == 1 && s[0] in SPACE_EATING_MARKS

/** lower → Title (each word) → UPPER → lower. */
internal fun nextCase(s: String): String {
    val title = s.lowercase().split(" ").joinToString(" ") { w -> w.replaceFirstChar { it.titlecase() } }
    return when {
        s == s.lowercase() && title != s -> title
        s == title && s.uppercase() != s -> s.uppercase()
        else -> s.lowercase()
    }
}

/** Vertical distance per ladder rung, and the dead zone before the first one. */
internal val RungPitch = 30.dp
internal val RungDeadZone = 16.dp
private const val MAX_RUNGS = 6

internal enum class LadderKind { FIX, VARIANT, PHRASE }

internal data class Rung(val label: String, val review: Boolean = false, val ai: Boolean = false, val pending: Boolean = false)

internal data class LadderState(
    val kind: LadderKind,
    val rungs: List<Rung>,
    val step: Int,
    /** Where the finger started, in root coordinates. */
    val anchor: Offset,
    val title: String,
    val preview: AnnotatedString?,
)

/** Cursor rests in a word: its fixes (local, instant) and AI alternatives (async). */
internal data class WordLens(
    val snapshot: EditorSnapshot,
    val span: WordSpan,
    val fixes: List<String>,
    val ai: List<String>,
    val aiLoading: Boolean,
) {
    val variants: List<String> get() = (fixes + ai).distinct().filter { it != span.word }
}

/** A selected fragment and its AI rephrasings. */
internal data class PhraseLens(val snapshot: EditorSnapshot, val ai: List<String>, val aiLoading: Boolean) {
    val text: String get() = snapshot.selected
}

internal data class ReviewItem(val typo: Typo, val on: Boolean)

internal data class ReviewState(val snapshot: EditorSnapshot, val from: Int, val items: List<ReviewItem>)

/** AI guess at the end of the text: [words] to accept by dragging right, [alts] other openings. */
internal data class Prediction(val textBefore: String, val words: List<String>, val alts: List<List<String>> = emptyList())

/**
 * Spacebar drag right taking predicted words, aimed like the folder chain on Home: the endings in
 * [rows] are laid out once and never move; the finger points at a block, and everything up to it
 * on [row] is in the field.
 */
internal data class AcceptDrag(
    /** Absolute editor offset where the half-typed word (or the insertion) starts. */
    val start: Int,
    val partial: String,
    /** Text before the cursor when the drag began (what the endings continue). */
    val before: String,
    /** Endings shown as fixed rows, likeliest first. New ones only ever fill empty slots. */
    val rows: List<List<String>>,
    val row: Int = 0,
    /** Words of [row] in the field (0 = none, the half-typed word stays as typed). */
    val accepted: Int = 0,
    /** Length of the text currently in the editor from [start] (partial or accepted words). */
    val length: Int,
    /** Asking the AI for more endings to fill empty rows. */
    val loading: Boolean = false,
) {
    val words: List<String> get() = rows[row]
}

/** Where the aim panel's blocks are, in root px: (row, n) is the block that leaves n words taken (0 = start dot). */
internal class AimLayout {
    val blocks = HashMap<Pair<Int, Int>, Rect>()
}

internal data class WordSuggestions(val snapshot: EditorSnapshot, val span: WordSpan, val slots: List<Suggestion?>)

private data class AutoFix(val typed: String, val fixed: String)

/**
 * Brains of the spacebar lens: autocorrect on space (with backspace-undo), the word / phrase
 * lens when the cursor moves, the swipe-up ladder, and the review panel. UI state lives in
 * Compose snapshot state so the keyboard recomposes on change.
 */
internal class SpaceLensController(
    private val engine: StateFlow<TextEngine?>,
    private val aiVariants: AiVariants,
    private val scope: CoroutineScope,
) {
    lateinit var editor: EditorAccess
    var aiEnabled: Boolean = false

    var lens by mutableStateOf<WordLens?>(null); private set
    var phrase by mutableStateOf<PhraseLens?>(null); private set
    var ladder by mutableStateOf<LadderState?>(null); private set
    var review by mutableStateOf<ReviewState?>(null); private set
    var typoCount by mutableIntStateOf(0); private set
    /** Suggestion strip for the word being typed (3 slots), null when not mid-word. */
    var suggestions by mutableStateOf<WordSuggestions?>(null); private set
    /** AI guess of the next words at the end of the text (first one completes a half-typed word). */
    var prediction by mutableStateOf<Prediction?>(null); private set
    /** Spacebar drag right in progress: words accepted so far. */
    var accepting by mutableStateOf<AcceptDrag?>(null); private set
    /** Where the finger aims in the panel (root px), drawn as a dot. */
    var aimPoint by mutableStateOf<Offset?>(null); private set
    val aimLayout = AimLayout()

    private var lastAuto: AutoFix? = null
    /** Why AI predictions are off right now (shown on the spacebar), null when they work. */
    var aiError by mutableStateOf<String?>(null); private set
    private var aiBackoffUntil = 0L
    @Volatile private var predictInFlight = false

    /** A prediction request is on its way (the spacebar shows a sweep). */
    var predictLoading by mutableStateOf(false); private set
    /** Recent AI answers, newest first: older ones still serve when the user steps back. */
    private var banks: List<PredictionBank> = emptyList()

    private fun addBank(b: PredictionBank) { banks = (listOf(b) + banks.filter { it.anchor != b.anchor }).take(4) }

    private fun known(before: String): List<List<String>> =
        banks.flatMap { it.resolve(before) }.distinctBy { it.joinToString(" ") { w -> foldWord(w) } }
    private var lastRequestAt = 0L
    /** Bumped per input field, so a late AI answer never lands in another one. */
    private var session = 0
    private var lastTypingAt = 0L
    private var aiJob: Job? = null
    private var ladderTypos: List<Typo> = emptyList()
    private var ladderSnapshot: EditorSnapshot? = null

    private val enabled get() = engine.value != null && editor.spellingEnabled

    /** A character key was typed: lenses step aside while the user is typing. */
    fun onTyped() {
        lastTypingAt = System.currentTimeMillis()
        lastAuto = null
        dismissLens()
    }

    /**
     * Space pressed. Applies a confident fix to the word just typed, together with the space.
     * Returns true when it already inserted the space.
     */
    fun onSpace(): Boolean {
        val added = punctSpaceAt
        punctSpaceAt = -1
        if (added >= 0) {
            val snap = editor.snapshot(before = 2, after = 0)
            if (snap != null && !snap.hasSelection && snap.base + snap.cursor == added && snap.beforeCursor.endsWith(' ')) return true
        }
        lastAuto = null
        suggestions = null
        lastTypingAt = System.currentTimeMillis()
        dismissLens()
        val e = engine.value ?: return false
        if (!editor.autocorrectEnabled) return false
        val snap = editor.snapshot(before = 64, after = 0) ?: return false
        if (snap.hasSelection) return false
        val span = e.words(snap.beforeCursor).lastOrNull()?.takeIf { it.end == snap.cursor } ?: return false
        val fix = e.confidentFix(span.word, e.isSentenceStart(snap.text, span.start))
        if (fix == null) {
            if (e.isSuspect(span.word, sentenceStart = true)) e.user.typed(span.word)
            return false
        }
        editor.apply(snap, listOf(TextEdit(span.start, span.end, "$fix ")))
        lastAuto = AutoFix(span.word, fix)
        return true
    }

    /**
     * Shift with the cursor on a word (or a selection): cycles its case lower → Title → UPPER.
     * Not right after typing it, so Shift still works for the next letter ("McD").
     */
    fun cycleCase(): Boolean {
        val e = engine.value ?: return false
        if (System.currentTimeMillis() - lastTypingAt < CASE_AFTER_TYPING_MS) return false
        val snap = editor.snapshot(before = 64, after = 64) ?: return false
        val (start, end) = if (snap.hasSelection) {
            snap.selStart to snap.selEnd
        } else {
            val span = e.words(snap.text).firstOrNull { it.start <= snap.cursor && snap.cursor <= it.end } ?: return false
            span.start to span.end
        }
        val old = snap.text.substring(start, end)
        if (old.none { it.isLetter() }) return false
        val next = nextCase(old)
        if (next == old) return false
        dismissLens()
        suggestions = null
        if (snap.hasSelection) editor.apply(snap, listOf(TextEdit(start, end, next)), cursorTo = end, selectFrom = start)
        else editor.apply(snap, listOf(TextEdit(start, end, next)), cursorTo = snap.cursor)
        return true
    }

    /**
     * Punctuation right after "word ": the space goes, so "word ," becomes "word,". Returns true
     * when it inserted [mark] itself.
     */
    fun onPunctuation(mark: String): Boolean {
        val snap = editor.snapshot(before = 2, after = 0) ?: return false
        val b = snap.beforeCursor
        if (snap.hasSelection || b.length < 2 || b.last() != ' ' || !b[b.length - 2].isLetterOrDigit()) return false
        lastAuto = null
        suggestions = null
        // "word |" + "," -> "word, |": the space moves after the mark, so typing just goes on.
        editor.apply(snap, listOf(TextEdit(snap.cursor - 1, snap.cursor, "$mark ")))
        punctSpaceAt = snap.base + snap.cursor + mark.length
        return true
    }

    /** An opening bracket or quote typed over a selection wraps it ("(word)"), keeping it selected. */
    fun wrapSelection(open: String): Boolean {
        val close = WRAP_PAIRS[open] ?: return false
        val snap = editor.snapshot(before = 0, after = 0) ?: return false
        if (!snap.hasSelection) return false
        val inner = snap.text.substring(snap.selStart, snap.selEnd)
        editor.apply(
            snap,
            listOf(TextEdit(snap.selStart, snap.selEnd, open + inner + close)),
            cursorTo = snap.selEnd + open.length,
            selectFrom = snap.selStart + open.length,
        )
        return true
    }

    /** Where a space added after a mark ends: a space typed right there is not doubled. */
    private var punctSpaceAt = -1

    /** Backspace right after an autocorrect puts the typed word back, and remembers that. */
    fun onBackspace(): Boolean {
        val auto = lastAuto ?: return false
        lastAuto = null
        val snap = editor.snapshot(before = 64, after = 0) ?: return false
        val tail = auto.fixed + " "
        if (snap.hasSelection || !snap.beforeCursor.endsWith(tail)) return false
        editor.apply(snap, listOf(TextEdit(snap.cursor - tail.length, snap.cursor, auto.typed)))
        engine.value?.user?.reject(auto.typed, auto.fixed)
        // Back at the end of the word: show its strip again.
        lastTypingAt = System.currentTimeMillis()
        return true
    }

    /** Cursor or selection moved (typing, a spacebar drag, or a tap in the app). Debounced by the caller's restarts. */
    suspend fun onCursorMoved() {
        updateSuggestions()
        delay(140)
        val e = engine.value ?: return
        if (ladder != null) return
        if (!editor.spellingEnabled) {
            typoCount = 0
            return
        }
        val snap = withContext(Dispatchers.IO) { editor.snapshot() } ?: run { typoCount = 0; return }
        typoCount = withContext(Dispatchers.Default) { e.scan(snap.beforeCursor).size }
        if (review != null) return
        if (System.currentTimeMillis() - lastTypingAt < 450) return
        val fixes = wordAt(e, snap)?.let { (span, sentenceStart) ->
            if (e.isSuspect(span.word, sentenceStart)) withContext(Dispatchers.Default) { e.fixes(span.word).map { it.word } } else emptyList()
        }
        updateLens(e, snap, fixes)
    }

    private suspend fun updateSuggestions() {
        val e = engine.value
        // Only right after a keystroke: a tap elsewhere in the text gets the lens instead.
        if (e == null || !editor.spellingEnabled || System.currentTimeMillis() - lastTypingAt > 700) {
            suggestions = null
            return
        }
        val snap = withContext(Dispatchers.IO) { editor.snapshot(before = 48, after = 1) }
        val before = snap?.beforeCursor
        if (snap == null || snap.hasSelection || before.isNullOrEmpty() || !before.last().isLetter() ||
            snap.text.getOrNull(snap.cursor)?.isLetter() == true
        ) {
            suggestions = null
            return
        }
        val span = e.words(before).lastOrNull()?.takeIf { it.end == before.length } ?: run { suggestions = null; return }
        val sentenceStart = e.isSentenceStart(before, span.start)
        val slots = withContext(Dispatchers.Default) { e.suggest(span.word, sentenceStart) }
        suggestions = if (slots.all { it == null }) null else WordSuggestions(snap, span, slots)
    }

    /** Tapped a strip slot: the word replaces what was typed, plus a space. */
    fun pickSuggestion(s: Suggestion) {
        val cur = suggestions ?: return
        suggestions = null
        val user = engine.value?.user
        val typed = cur.span.word
        editor.apply(cur.snapshot, listOf(TextEdit(cur.span.start, cur.span.end, s.word + " ")))
        when {
            s.kind == Suggestion.Kind.TYPED -> user?.learnWord(typed)
            !s.word.startsWith(typed, ignoreCase = true) -> user?.accept(typed, s.word)
        }
        lastAuto = null
        lastTypingAt = System.currentTimeMillis()
    }

    /** Word the cursor rests in, if it is mid-text (cursor after the last word = still typing). */
    private fun wordAt(e: TextEngine, snap: EditorSnapshot): Pair<WordSpan, Boolean>? {
        if (snap.hasSelection) return null
        val c = snap.cursor
        val span = e.words(snap.text).firstOrNull { it.start <= c && c <= it.end } ?: return null
        if (snap.text.substring(c).isBlank()) return null
        return span to e.isSentenceStart(snap.text, span.start)
    }

    /** Sets [lens] / [phrase] for [snap]; [fixes] are the precomputed fixes of the word at the cursor. */
    private fun updateLens(e: TextEngine, snap: EditorSnapshot, fixes: List<String>?) {
        if (snap.hasSelection) {
            if (snap.selected.isBlank() || snap.selected.length > 300) return dismissLens()
            if (phrase?.snapshot?.selected == snap.selected) return
            lens = null
            val context = snap.text.trim()
            val cached = aiVariants.cached(snap.selected, context)
            phrase = PhraseLens(snap, cached.orEmpty(), aiLoading = cached == null && aiEnabled)
            if (cached == null && aiEnabled) fetchAi(snap.selected, context, isPhrase = true)
            return
        }
        phrase = null
        val span = wordAt(e, snap)?.first ?: return dismissLens()
        if (lens?.span == span && lens?.snapshot?.base == snap.base) return
        val context = sentenceAround(snap.text, span)
        val cached = aiVariants.cached(span.word, context)
        if (fixes.isNullOrEmpty() && cached == null && !aiEnabled) return dismissLens()
        lens = WordLens(snap, span, fixes.orEmpty(), cached.orEmpty(), aiLoading = cached == null && aiEnabled)
        if (cached == null && aiEnabled) fetchAi(span.word, context, isPhrase = false)
    }

    /** The swipe can start before the debounced refresh ran: build the lens now. */
    private fun ensureLens(e: TextEngine) {
        if (lens != null || phrase != null) return
        val snap = editor.snapshot() ?: return
        val fixes = wordAt(e, snap)?.let { (span, ss) -> if (e.isSuspect(span.word, ss)) e.fixes(span.word).map { it.word } else emptyList() }
        updateLens(e, snap, fixes)
    }

    private fun fetchAi(target: String, context: String, isPhrase: Boolean) {
        aiJob?.cancel()
        aiJob = scope.launch {
            delay(250)
            val result = aiVariants.variants(target, context, isPhrase)
            if (isPhrase) {
                phrase?.takeIf { it.text == target }?.let { phrase = it.copy(ai = result, aiLoading = false) }
            } else {
                lens?.takeIf { it.span.word == target }?.let { lens = it.copy(ai = result, aiLoading = false) }
            }
        }
    }

    fun clearSuggestions() { suggestions = null }

    // ---- Next-word prediction (AI) and drag-right accept ----

    /** After a typing pause, asks the AI how the text goes on. Restarted on every cursor change. */
    suspend fun predictNext() {
        if (accepting != null) return
        if (!aiEnabled || !editor.spellingEnabled || editor.incognito) {
            prediction = null
            return
        }
        val snap = withContext(Dispatchers.IO) { editor.snapshot(before = PREDICT_WINDOW, after = 40) }
        val before = snap?.beforeCursor
        if (snap == null || snap.hasSelection || snap.text.substring(snap.cursor).isNotBlank() || before.isNullOrBlank()) {
            prediction = null
            return
        }
        // What we already have keeps up with typing locally.
        val fits = known(before)
        prediction = toPrediction(before, fits)
        val anchor = PredictionBank.anchorOf(before)
        if (fits.isNotEmpty() && fits.first().size >= 2) return // Enough runway left.
        if (banks.any { it.anchor == anchor }) return // Already asked from here.
        aiVariants.cachedNext(before)?.let { cached ->
            addBank(PredictionBank(anchor, cached))
            prediction = toPrediction(before, known(before))
            return
        }
        // Right after a space is when a guess helps most; mid-word, wait for a real pause.
        delay(if (PredictionBank.trailingPartial(before).isEmpty()) 250 else 450)
        val now = System.currentTimeMillis()
        if (now - lastTypingAt > 4000 || now < aiBackoffUntil) return
        val gap = lastRequestAt + MIN_REQUEST_GAP_MS - now
        if (gap > 0) delay(gap)
        // One request at a time, outside this (restartable) effect: a keystroke must not throw the answer away.
        if (predictInFlight) return
        predictInFlight = true
        lastRequestAt = System.currentTimeMillis()
        val askedIn = session
        predictLoading = true
        scope.launch {
            val result = try { aiVariants.nextWords(before) } finally {
                predictInFlight = false
                predictLoading = false
            }
            result
                .onSuccess { aiError = null }
                .onFailure { err ->
                    aiError = aiErrorLabel(err.message)
                    aiBackoffUntil = System.currentTimeMillis() + AI_BACKOFF_MS
                }
            val candidates = result.getOrNull() ?: return@launch
            if (askedIn != session) return@launch // Another field by now.
            val fresh = PredictionBank(anchor, candidates)
            addBank(fresh)
            if (accepting != null) return@launch
            val cur = withContext(Dispatchers.IO) { editor.snapshot(before = PREDICT_WINDOW, after = 40) }
                ?.takeIf { !it.hasSelection && it.text.substring(it.cursor).isBlank() }?.beforeCursor ?: return@launch
            // The user kept typing while waiting: the bank still fits if they typed along with it.
            val fitsNow = known(cur)
            prediction = toPrediction(cur, fitsNow)
            if (fitsNow.isEmpty() && PredictionBank.anchorOf(cur) != anchor) predictNext()
        }
    }

    private fun toPrediction(before: String, fits: List<List<String>>): Prediction? {
        val top = fits.firstOrNull() ?: return null
        val alts = fits.drop(1)
            .filter { foldWord(it.first()) != foldWord(top.first()) }
            .distinctBy { foldWord(it.first()) }
            .take(2)
        return Prediction(before, top, alts)
    }

    /** Tapped an alternative: its first word goes in; the rest of it becomes the prediction. */
    fun pickAlternative(alt: List<String>) {
        val p = prediction ?: return
        val snap = editor.snapshot(before = PREDICT_WINDOW, after = 0) ?: return
        if (snap.hasSelection || snap.beforeCursor != p.textBefore) return
        val partial = PredictionBank.trailingPartial(p.textBefore)
        editor.apply(snap, listOf(TextEdit(snap.cursor - partial.length, snap.cursor, alt.first() + " ")))
        val after = p.textBefore.dropLast(partial.length) + alt.first() + " "
        prediction = toPrediction(after, alt.drop(1).takeIf { it.isNotEmpty() }?.let { listOf(it) }.orEmpty())
        suggestions = null
        lastAuto = null
        lastTypingAt = System.currentTimeMillis()
    }

    private fun aiErrorLabel(message: String?): String = when {
        message == null -> "AI UNAVAILABLE"
        "402" in message || "credit" in message.lowercase() -> "AI · NO CREDITS"
        "401" in message || "403" in message || "API key" in message -> "AI · CHECK KEY"
        "429" in message -> "AI · RATE LIMITED"
        "timed out" in message -> "AI · TOO SLOW"
        "no text" in message -> "AI · NO ANSWER"
        "Could not reach" in message -> "AI · OFFLINE"
        else -> "AI · ERROR"
    }

    private fun trailingWord(before: String): String? =
        engine.value?.words(before)?.lastOrNull()?.takeIf { it.end == before.length }?.word

    /** Words a drag right would accept now: AI prediction, else the strip's center word. */
    private fun acceptableWords(before: String): List<String>? {
        prediction?.takeIf { it.textBefore == before }?.let { return it.words }
        val e = engine.value ?: return null
        val span = e.words(before).lastOrNull()?.takeIf { it.end == before.length } ?: return null
        // The strip may be gone (time window, a revert, a tap back into the field): work it out now.
        val slots = suggestions?.takeIf { it.span.word == span.word }?.slots
            ?: e.suggest(span.word, e.isSentenceStart(before, span.start))
        val center = slots.getOrNull(1) ?: return null
        return listOf(center.word)
    }

    /**
     * Spacebar drag right at the end of the text: lay out the known endings as fixed rows and start
     * aiming. False when there is nothing to take here (the drag moves the cursor instead).
     */
    fun beginAccept(): Boolean {
        if (accepting != null) return true
        val snap = editor.snapshot(before = PREDICT_WINDOW, after = 40) ?: return false
        if (snap.hasSelection || snap.text.substring(snap.cursor).isNotBlank()) return false
        val before = snap.beforeCursor
        val words = acceptableWords(before) ?: return false
        val partial = trailingWord(before).orEmpty()
        aimLayout.blocks.clear()
        aimPoint = null
        accepting = AcceptDrag(
            start = snap.base + snap.cursor - partial.length,
            partial = partial,
            before = before,
            rows = aimRows(words, known(before)),
            length = partial.length,
        )
        schedulePrefetch()
        return true
    }

    /**
     * Finger moved by [offset] px since aiming began. The offset is mapped 1:1 onto the panel from
     * the start dot of the bottom row: nearest row, then the last block whose left edge it passed.
     * Returns true when the aimed block changed.
     */
    fun aimAccept(offset: Offset): Boolean {
        val a = accepting ?: return false
        val origin = aimLayout.blocks[0 to 0]?.center ?: return false
        val p = Offset(origin.x + offset.x, origin.y + offset.y * AIM_GAIN_Y)
        aimPoint = p
        var row = a.row
        var best = Float.MAX_VALUE
        for (r in a.rows.indices) {
            val dot = aimLayout.blocks[r to 0] ?: continue
            val d = abs(dot.center.y - p.y)
            if (d < best) { best = d; row = r }
        }
        var n = 0
        for (i in 1..a.rows[row].size) {
            val block = aimLayout.blocks[row to i] ?: break // past what fits on the row
            if (p.x >= block.left) n = i
        }
        if (row == a.row && n == a.accepted) return false
        return setAim(a, row, n)
    }

    private fun setAim(a: AcceptDrag, row: Int, n: Int): Boolean {
        val text = if (n == 0) a.partial else a.rows[row].take(n).joinToString(" ") + " "
        val snap = editor.snapshot(before = PREDICT_WINDOW, after = 0) ?: return false
        val rel = a.start - snap.base
        if (rel < 0 || rel + a.length > snap.text.length) return false
        // Rows that share the taken words leave the field alone.
        if (snap.text.substring(rel, rel + a.length) != text) editor.apply(snap, listOf(TextEdit(rel, rel + a.length, text)))
        accepting = a.copy(row = row, accepted = n, length = text.length)
        lastTypingAt = System.currentTimeMillis()
        return true
    }

    /** Shown endings first, the rest after; endings that start alike sit next to each other. */
    private fun aimRows(current: List<String>, known: List<List<String>>): List<List<String>> {
        val all = (listOf(current) + known.filter { it.isNotEmpty() }).distinctBy(::optionKey)
        val groups = all.map { foldWord(it.first()) }.distinct()
        return all.sortedBy { groups.indexOf(foldWord(it.first())) }.take(AIM_ROWS)
    }

    private var prefetchJob: Job? = null

    /** A short pause with empty rows: quietly ask for more endings to fill them (nothing shown moves). */
    private fun schedulePrefetch() {
        prefetchJob?.cancel()
        prefetchJob = scope.launch {
            delay(PREFETCH_PAUSE_MS)
            val a = accepting ?: return@launch
            if (a.rows.size < AIM_ROWS && !a.loading) requestMoreRows()
        }
    }

    private fun optionKey(words: List<String>) = words.joinToString(" ") { foldWord(it) }

    private fun requestMoreRows() {
        val a = accepting ?: return
        if (a.loading || predictInFlight || !aiEnabled || editor.incognito) return
        if (System.currentTimeMillis() < aiBackoffUntil) return
        val avoid = a.rows.map { it.joinToString(" ") }
        predictInFlight = true
        predictLoading = true
        lastRequestAt = System.currentTimeMillis()
        accepting = a.copy(loading = true)
        val askedIn = session
        scope.launch {
            val result = try { aiVariants.nextWords(a.before, avoid) } finally {
                predictInFlight = false
                predictLoading = false
            }
            result
                .onSuccess { aiError = null }
                .onFailure { err ->
                    aiError = aiErrorLabel(err.message)
                    aiBackoffUntil = System.currentTimeMillis() + AI_BACKOFF_MS
                }
            val got = result.getOrNull().orEmpty()
            if (got.isNotEmpty()) addBank(PredictionBank(PredictionBank.anchorOf(a.before), got))
            val now = accepting ?: return@launch
            if (askedIn != session || now.start != a.start) {
                if (now.loading) accepting = now.copy(loading = false)
                return@launch
            }
            val fresh = got.filter { it.isNotEmpty() }
            accepting = now.copy(rows = (now.rows + fresh).distinctBy(::optionKey).take(AIM_ROWS), loading = false)
        }
    }

    /** Finger lifted: keep what was taken; the rest of that ending stays for the next drag. */
    fun endAccept() {
        val a = accepting ?: return
        accepting = null
        aimPoint = null
        prefetchJob?.cancel()
        if (a.accepted == 0) {
            // Aimed at another row without taking a word: that ending is the prediction now.
            if (a.row > 0) prediction = Prediction(a.before, a.words)
            return
        }
        val first = a.words.first()
        if (a.partial.isNotEmpty() && !first.startsWith(a.partial, ignoreCase = true)) engine.value?.user?.accept(a.partial, first)
        suggestions = null
        val rest = a.words.drop(a.accepted)
        val before = editor.snapshot(before = PREDICT_WINDOW, after = 0)?.beforeCursor
        prediction = if (rest.isNotEmpty() && before != null) Prediction(before, rest) else null
    }

    /** Tap on the prediction line: accept all of it. */
    fun acceptAll() {
        if (!beginAccept()) return
        val a = accepting ?: return
        setAim(a, 0, a.rows[0].size)
        endAccept()
    }

    fun dismissLens() {
        aiJob?.cancel()
        lens = null
        phrase = null
    }

    fun pickLensVariant(variant: String) {
        val l = lens ?: return
        replaceWord(l, variant)
    }

    private fun replaceWord(l: WordLens, variant: String) {
        editor.apply(l.snapshot, listOf(TextEdit(l.span.start, l.span.end, variant)), cursorTo = l.span.start + variant.length)
        if (variant in l.fixes) engine.value?.user?.accept(l.span.word, variant)
        lastTypingAt = System.currentTimeMillis()
        dismissLens()
    }

    fun pickPhrase(variant: String) {
        val p = phrase ?: return
        val s = p.snapshot
        editor.apply(s, listOf(TextEdit(s.selStart, s.selEnd, variant)), cursorTo = s.selStart + variant.length)
        lastTypingAt = System.currentTimeMillis()
        dismissLens()
    }

    // ---- Ladder (spacebar swipe up) ----

    /** Finger went up from the spacebar. Returns the number of rungs (0 = nothing to offer). */
    fun beginLadder(anchor: Offset): Int {
        val e = engine.value ?: return 0
        if (!editor.spellingEnabled) return 0
        ensureLens(e)
        val p = phrase
        val l = lens
        val state = when {
            p != null -> {
                val rungs = p.ai.map { Rung(it) }.toMutableList()
                if (p.aiLoading) rungs += Rung("Thinking…", pending = true)
                rungs += Rung("✦ Open in AI", ai = true)
                LadderState(LadderKind.PHRASE, rungs.take(MAX_RUNGS), 0, anchor, "Rephrase", null)
            }
            l != null -> {
                val rungs = l.variants.map { Rung(it) }.toMutableList()
                if (l.aiLoading) rungs += Rung("Thinking…", pending = true)
                if (rungs.isEmpty()) return 0
                LadderState(LadderKind.VARIANT, rungs.take(MAX_RUNGS), 0, anchor, "Replace “${l.span.word}”", null)
            }
            else -> {
                val snap = editor.snapshot(before = 600, after = 0) ?: return 0
                val typos = e.scan(snap.beforeCursor).asReversed()
                if (typos.isEmpty()) return 0
                ladderSnapshot = snap
                ladderTypos = typos
                val rungs = typos.take(MAX_RUNGS - 1).mapIndexed { i, t -> Rung(if (i == 0) t.fix else "+ ${t.fix}") } +
                    Rung(if (typos.size > MAX_RUNGS - 1) "Review all ${typos.size}…" else "Review…", review = true)
                LadderState(LadderKind.FIX, rungs, 0, anchor, "Fix typos", null)
            }
        }
        ladder = state
        return state.rungs.size
    }

    fun stepLadder(step: Int) {
        val l = ladder ?: return
        if (l.step == step) return
        ladder = l.copy(step = step, preview = preview(l, step))
    }

    private fun preview(l: LadderState, step: Int): AnnotatedString? {
        if (step == 0) return null
        val rung = l.rungs[step - 1]
        return when (l.kind) {
            LadderKind.FIX -> if (rung.review) null else changes(ladderTypos.take(step).asReversed().map { it.span.word to it.fix })
            LadderKind.VARIANT -> lens?.let { changes(listOf(it.span.word to rung.label)) }
            LadderKind.PHRASE -> if (rung.ai || rung.pending) null else changes(listOf((phrase?.text ?: "") to rung.label))
        }
    }

    /** Released. [onOpenAi] is called for the "Open in AI" rung. */
    fun endLadder(apply: Boolean, onOpenAi: () -> Unit) {
        val l = ladder ?: return
        ladder = null
        if (!apply || l.step == 0) return
        val rung = l.rungs[l.step - 1]
        if (rung.pending) return
        when (l.kind) {
            LadderKind.FIX -> {
                val snap = ladderSnapshot ?: return
                if (rung.review) return openReview()
                val chosen = ladderTypos.take(l.step)
                editor.apply(snap, chosen.map { TextEdit(it.span.start, it.span.end, it.fix) })
                chosen.forEach { engine.value?.user?.accept(it.span.word, it.fix) }
                typoCount = (typoCount - chosen.size).coerceAtLeast(0)
            }
            LadderKind.VARIANT -> lens?.let { replaceWord(it, rung.label) }
            LadderKind.PHRASE -> if (rung.ai) onOpenAi() else pickPhrase(rung.label)
        }
    }

    // ---- Review panel ----

    fun openReview() {
        val e = engine.value ?: return
        val snap = editor.snapshot(before = 600, after = 0) ?: return
        val typos = e.scan(snap.beforeCursor)
        if (typos.isEmpty()) return
        dismissLens()
        // Show from a little before the first typo, starting on a word boundary.
        var from = (typos.first().span.start - 60).coerceAtLeast(0)
        if (from > 0) from = snap.text.indexOf(' ', from).let { if (it in 0 until typos.first().span.start) it + 1 else typos.first().span.start }
        review = ReviewState(snap, from, typos.map { ReviewItem(it, on = true) })
    }

    fun toggleReview(index: Int) {
        val r = review ?: return
        review = r.copy(items = r.items.mapIndexed { i, it -> if (i == index) it.copy(on = !it.on) else it })
    }

    fun applyReview() {
        val r = review ?: return
        review = null
        val user = engine.value?.user
        val on = r.items.filter { it.on }
        editor.apply(r.snapshot, on.map { TextEdit(it.typo.span.start, it.typo.span.end, it.typo.fix) })
        on.forEach { user?.accept(it.typo.span.word, it.typo.fix) }
        // Unticked = "this word is right": never flag it again.
        r.items.filterNot { it.on }.forEach { user?.reject(it.typo.span.word, it.typo.fix) }
        typoCount = 0
    }

    fun closeReview() { review = null }

    fun reset() {
        session++
        banks = emptyList()
        dismissLens()
        suggestions = null
        prediction = null
        accepting = null
        typoCount = 0
        ladder = null
        review = null
        lastAuto = null
    }

    private fun sentenceAround(text: String, span: WordSpan): String {
        val start = text.lastIndexOfAny(charArrayOf('.', '!', '?', '\n'), span.start - 1).let { if (it < 0) 0 else it + 1 }
        val end = text.indexOfAny(charArrayOf('.', '!', '?', '\n'), span.end).let { if (it < 0) text.length else it + 1 }
        return text.substring(start, end).trim()
    }
}

private val Strike = SpanStyle(color = GlassColors.Rose.copy(alpha = 0.7f), textDecoration = TextDecoration.LineThrough, fontSize = 12.sp)

private fun changes(pairs: List<Pair<String, String>>): AnnotatedString = buildAnnotatedString {
    pairs.forEachIndexed { i, (old, new) ->
        if (i > 0) append("   ")
        if (old.isNotEmpty() && old.length <= 24) {
            withStyle(Strike) { append(old) }
            append(" ")
        }
        withStyle(SpanStyle(fontWeight = FontWeight.SemiBold, color = Color.Unspecified)) { append(new) }
    }
}

// ---------------------------------------------------------------- UI

/** Header while dragging the ladder: what it does + live preview of the change. */
@Composable
internal fun LadderHeader(ladder: LadderState) {
    val accent = LocalGlassTint.current.color
    Row(
        modifier = Modifier.fillMaxWidth().height(ToolbarHeight).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = if (ladder.step == 0) "${ladder.title.uppercase()} · DRAG UP" else "${ladder.step}/${ladder.rungs.size}",
            color = GlassColors.TextSubtle,
            fontSize = 11.sp,
            letterSpacing = 1.sp,
            fontWeight = FontWeight.Medium,
        )
        Spacer(Modifier.width(12.dp))
        ladder.preview?.let {
            Text(it, color = accent, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.StartEllipsis, modifier = Modifier.weight(1f))
        } ?: if (ladder.step > 0) {
            Text(ladder.rungs[ladder.step - 1].label, color = accent, fontSize = 14.sp, maxLines = 1)
        } else Unit
    }
}

/** Header when the cursor rests in a word: the word, its fixes, AI alternatives, ✕. */
@Composable
internal fun LensBar(lens: WordLens, onPick: (String) -> Unit, onClose: () -> Unit) {
    ChipBar(onClose) {
        Chip(lens.span.word, ChipKind.CURRENT) {}
        lens.fixes.filter { it != lens.span.word }.forEach { Chip(it, ChipKind.FIX) { onPick(it) } }
        lens.ai.filter { it !in lens.fixes }.forEach { Chip(it, ChipKind.NORMAL) { onPick(it) } }
        if (lens.aiLoading) Chip("✦ …", ChipKind.LOADING) {}
    }
}

/** Header while a fragment is selected: AI rephrasings to tap. */
@Composable
internal fun PhraseBar(phrase: PhraseLens, onPick: (String) -> Unit, onAi: () -> Unit, onClose: () -> Unit) {
    ChipBar(onClose) {
        phrase.ai.forEach { Chip(it, ChipKind.NORMAL) { onPick(it) } }
        if (phrase.aiLoading) Chip("✦ rephrasing…", ChipKind.LOADING) {}
        Chip("✦ AI", ChipKind.FIX, onAi)
    }
}

private enum class ChipKind { CURRENT, FIX, NORMAL, LOADING }

@Composable
private fun ChipBar(onClose: () -> Unit, chips: @Composable () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().height(ToolbarHeight).padding(horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) { chips() }
        Spacer(Modifier.width(6.dp))
        BarCloseButton(onClose, "Close")
    }
}

@Composable
private fun Chip(text: String, kind: ChipKind, onClick: () -> Unit) {
    val accent = LocalGlassTint.current.color
    val shape = GlassShapes.Pill
    val base = Modifier.height(34.dp).clip(shape)
    val styled = when (kind) {
        ChipKind.CURRENT -> base.border(1.dp, GlassColors.TextSubtle.copy(alpha = 0.3f), shape)
        ChipKind.FIX -> base.background(accent.copy(alpha = 0.16f))
        ChipKind.NORMAL -> base.background(PanelFill)
        ChipKind.LOADING -> base.background(PanelFill).alpha(0.6f)
    }
    Box(
        modifier = styled.clickable(enabled = kind == ChipKind.FIX || kind == ChipKind.NORMAL, onClick = onClick).padding(horizontal = 13.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = when (kind) {
                ChipKind.CURRENT -> GlassColors.TextMuted
                ChipKind.FIX -> accent
                ChipKind.NORMAL -> GlassColors.TextPrimary.copy(alpha = 0.9f)
                ChipKind.LOADING -> GlassColors.TextSubtle
            },
            fontSize = 14.sp,
            fontWeight = if (kind == ChipKind.FIX) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1,
        )
    }
}

/**
 * Rungs rising from the finger, beside it (on the side with more room) so the finger never
 * hides the active one. Rung k sits exactly where the finger must be to select it.
 */
@Composable
internal fun LadderOverlay(ladder: LadderState, hostOrigin: Offset, modifier: Modifier) {
    val accent = LocalGlassTint.current.color
    Layout(
        modifier = modifier,
        content = {
            ladder.rungs.forEachIndexed { i, rung ->
                val k = i + 1
                val active = k == ladder.step
                val passed = ladder.kind == LadderKind.FIX && k < ladder.step && !rung.review
                val scale by animateFloatAsState(if (active) 1f else 0.96f, label = "rung")
                Box(
                    modifier = Modifier
                        .height(RungPitch - 4.dp)
                        .clip(GlassShapes.Pill)
                        .background(
                            when {
                                active -> accent
                                passed -> accent.copy(alpha = 0.22f)
                                else -> Color(0xF21B2234)
                            },
                        )
                        .border(1.dp, if (active) accent else Color(0x1FFFFFFF), GlassShapes.Pill)
                        .padding(horizontal = 12.dp)
                        .alpha(if (rung.pending) 0.6f else scale),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = rung.label,
                        color = when {
                            active -> Color(0xFF0B0E16)
                            passed -> Color.White
                            else -> GlassColors.TextMuted
                        },
                        fontSize = 13.sp,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        },
    ) { measurables, constraints ->
        val maxRungWidth = (constraints.maxWidth * 0.62f).toInt()
        val placeables = measurables.map { it.measure(Constraints(maxWidth = maxRungWidth)) }
        layout(constraints.maxWidth, constraints.maxHeight) {
            val pitch = RungPitch.roundToPx()
            val gap = 26.dp.roundToPx()
            val x0 = ladder.anchor.x - hostOrigin.x
            val bottom = ladder.anchor.y - hostOrigin.y - RungDeadZone.roundToPx()
            val leftSide = x0 > constraints.maxWidth / 2
            placeables.forEachIndexed { i, p ->
                val y = (bottom - pitch * (i + 1) + 4.dp.roundToPx()).toInt()
                val x = if (leftSide) (x0 - gap - p.width).toInt() else (x0 + gap).toInt()
                p.place(x.coerceIn(0, (constraints.maxWidth - p.width).coerceAtLeast(0)), y)
            }
        }
    }
}

/** Every typo before the cursor, in its sentence. Tap a pill to keep the original. */
@Composable
internal fun ReviewPanel(
    review: ReviewState,
    modifier: Modifier,
    onToggle: (Int) -> Unit,
    onApply: () -> Unit,
    onDiscard: () -> Unit,
    onAi: () -> Unit,
) {
    val accent = LocalGlassTint.current.color
    val on = review.items.count { it.on }
    Column(modifier.fillMaxWidth().padding(horizontal = 2.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Review · ", color = GlassColors.TextMuted, fontSize = 12.sp)
            Text("${review.items.size} fixes", color = accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.weight(1f))
            Text("tap to keep yours · learned", color = GlassColors.TextSubtle, fontSize = 11.sp)
        }
        FlowRow(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clip(GlassShapes.Key)
                .background(PanelFill)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            val text = review.snapshot.beforeCursor
            var pos = review.from
            if (pos > 0) PlainWords("…")
            review.items.forEachIndexed { i, item ->
                val span = item.typo.span
                if (span.start < pos) return@forEachIndexed
                PlainWords(text.substring(pos, span.start))
                ReviewPill(item, accent) { onToggle(i) }
                pos = span.end
            }
            PlainWords(text.substring(pos.coerceAtMost(text.length)))
        }
        Row(Modifier.fillMaxWidth().height(40.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            PanelButton("Discard", Modifier.weight(1f), GlassColors.TextPrimary, PanelFill, onDiscard)
            PanelButton("Apply $on", Modifier.weight(2f), accent, accent.copy(alpha = 0.18f), onApply)
            PanelButton("✦ AI", Modifier.weight(1f), accent, PanelFill, onAi)
        }
    }
}

@Composable
private fun PlainWords(chunk: String) {
    // One Text per word so FlowRow can wrap between them.
    chunk.split(' ').filter { it.isNotEmpty() }.forEach {
        Text(it, color = GlassColors.TextPrimary.copy(alpha = 0.85f), fontSize = 15.sp, modifier = Modifier.padding(vertical = 3.dp))
    }
}

@Composable
private fun ReviewPill(item: ReviewItem, accent: Color, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .clip(GlassShapes.Pill)
            .background(if (item.on) accent.copy(alpha = 0.15f) else PanelFill)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        if (item.on) {
            Text(item.typo.span.word, style = androidx.compose.ui.text.TextStyle(fontSize = 11.sp, color = GlassColors.Rose.copy(alpha = 0.7f), textDecoration = TextDecoration.LineThrough))
            Text(item.typo.fix, color = accent, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        } else {
            Text(item.typo.span.word, color = GlassColors.TextPrimary, fontSize = 15.sp)
            Text("kept", color = GlassColors.TextSubtle, fontSize = 10.sp)
        }
    }
}

@Composable
private fun PanelButton(label: String, modifier: Modifier, color: Color, fill: Color, onClick: () -> Unit) {
    Box(
        modifier = modifier.fillMaxWidth().height(40.dp).clip(GlassShapes.Pill).background(fill).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = color, fontSize = 14.sp, fontWeight = FontWeight.Medium)
    }
}

/** Gboard-style strip: three equal slots with hairline dividers; the center one is what space does. */
@Composable
internal fun SuggestionStrip(suggestions: WordSuggestions, onPick: (Suggestion) -> Unit) {
    val accent = LocalGlassTint.current.color
    Row(
        modifier = Modifier.fillMaxWidth().height(ToolbarHeight),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        suggestions.slots.forEachIndexed { i, slot ->
            if (i > 0) Box(Modifier.width(1.dp).height(20.dp).background(GlassColors.TextSubtle.copy(alpha = 0.35f)))
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(ToolbarHeight)
                    .clip(GlassShapes.Key)
                    .then(if (slot != null) Modifier.clickable { onPick(slot) } else Modifier),
                contentAlignment = Alignment.Center,
            ) {
                if (slot != null) {
                    val unknownTyped = slot.kind == Suggestion.Kind.TYPED && i == 0
                    Text(
                        text = if (unknownTyped) "“${slot.word}”" else slot.word,
                        color = when (slot.kind) {
                            Suggestion.Kind.AUTO -> accent
                            Suggestion.Kind.TYPED -> if (unknownTyped) GlassColors.TextMuted else GlassColors.TextPrimary
                            Suggestion.Kind.OTHER -> GlassColors.TextPrimary.copy(alpha = 0.88f)
                        },
                        fontSize = 16.sp,
                        fontWeight = if (i == 1) FontWeight.SemiBold else FontWeight.Normal,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 6.dp),
                    )
                }
            }
        }
    }
}

/**
 * Predicted continuation: accepted words (bright) then the rest (gray). Tap accepts everything;
 * dragging right on the spacebar accepts word by word.
 */
@Composable
internal fun PredictionLine(
    accepted: List<String>,
    rest: List<String>,
    onAcceptAll: () -> Unit,
    alts: List<List<String>> = emptyList(),
    onPickAlt: (List<String>) -> Unit = {},
) {
    val accent = LocalGlassTint.current.color
    Row(
        modifier = Modifier.fillMaxWidth().height(ToolbarHeight).padding(end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .clip(GlassShapes.Key)
                .clickable(onClick = onAcceptAll)
                .padding(start = 14.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = buildAnnotatedString {
                    if (accepted.isNotEmpty()) {
                        withStyle(SpanStyle(color = accent, fontWeight = FontWeight.SemiBold)) { append(accepted.joinToString(" ")) }
                        if (rest.isNotEmpty()) append("  ")
                    }
                    withStyle(SpanStyle(color = GlassColors.TextSubtle)) { append(rest.joinToString(" ")) }
                },
                fontSize = 16.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Icon(PhosphorIcons.Regular.ArrowRight, contentDescription = "Accept all", tint = GlassColors.TextSubtle, modifier = Modifier.size(16.dp))
        }
        // Other openings: tap one to type its first word (the rest of it then becomes the line).
        alts.forEach { alt ->
            Text(
                text = alt.first(),
                color = GlassColors.TextPrimary.copy(alpha = 0.82f),
                fontSize = 14.sp,
                maxLines = 1,
                modifier = Modifier
                    .padding(start = 6.dp)
                    .clip(GlassShapes.Key)
                    .background(GlassColors.TextPrimary.copy(alpha = 0.08f))
                    .clickable { onPickAlt(alt) }
                    .padding(horizontal = 12.dp, vertical = 7.dp),
            )
        }
    }
}
