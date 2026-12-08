package dev.glasscast.app.ime

import android.text.InputType
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.ExtractedTextRequest
import android.view.inputmethod.InputConnection

/**
 * A window of the editor's text around the cursor. Offsets are relative to [text];
 * [base] is the absolute editor offset of text[0].
 */
internal data class EditorSnapshot(val text: String, val base: Int, val selStart: Int, val selEnd: Int) {
    val cursor: Int get() = selEnd
    val hasSelection: Boolean get() = selStart != selEnd
    val beforeCursor: String get() = text.substring(0, selStart)
    val selected: String get() = text.substring(selStart, selEnd)
}

/** Replace text[start, end) of a snapshot with [text]. */
internal data class TextEdit(val start: Int, val end: Int, val text: String)

/** What the keyboard UI may do to the focused editor beyond plain typing. */
internal interface EditorAccess {
    /** Spelling help makes sense here (not a password, URL, email, or number field). */
    val spellingEnabled: Boolean
    /** The app did not ask for "no suggestions", so silent fixes on space are OK. */
    val autocorrectEnabled: Boolean
    /** The app asked for no personalized learning (incognito): nothing goes to the AI. */
    val incognito: Boolean

    fun snapshot(before: Int = 600, after: Int = 200): EditorSnapshot?
    /**
     * Applies [edits] in one batch. The cursor ends at [cursorTo] (snapshot-relative) or
     * where it was, shifted by the edits before it.
     */
    /** [selectFrom] (snapshot-relative) keeps a selection from there to the cursor. */
    fun apply(snapshot: EditorSnapshot, edits: List<TextEdit>, cursorTo: Int? = null, selectFrom: Int? = null): Boolean

    /** Selects the whole field. */
    fun selectAll()

    /**
     * Shift should be on at the cursor: start of a sentence (or word / always, when the field asks
     * for that). Never in emails, passwords, URLs or non-text fields.
     */
    fun autoCaps(): Boolean = false
}

internal class InputConnectionEditor(
    private val connection: () -> InputConnection?,
    private val editorInfo: () -> EditorInfo?,
) : EditorAccess {

    override fun selectAll() {
        connection()?.performContextMenuAction(android.R.id.selectAll)
    }

    override val spellingEnabled: Boolean
        get() {
            val type = editorInfo()?.inputType ?: return false
            if (type and InputType.TYPE_MASK_CLASS != InputType.TYPE_CLASS_TEXT) return false
            return when (type and InputType.TYPE_MASK_VARIATION) {
                InputType.TYPE_TEXT_VARIATION_PASSWORD,
                InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD,
                InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD,
                InputType.TYPE_TEXT_VARIATION_URI,
                InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS,
                InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS,
                -> false
                else -> true
            }
        }

    override fun autoCaps(): Boolean {
        // Same fields spelling skips: emails, passwords, URLs, numbers.
        if (!spellingEnabled) return false
        val type = editorInfo()?.inputType ?: return false
        val ic = connection() ?: return false
        // Many apps (Compose fields especially) never set CAP_SENTENCES, so sentences always count.
        val modes = InputType.TYPE_TEXT_FLAG_CAP_SENTENCES or
            (type and (InputType.TYPE_TEXT_FLAG_CAP_WORDS or InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS))
        return runCatching { ic.getCursorCapsMode(modes) != 0 }.getOrDefault(false)
    }

    override val incognito: Boolean
        get() = (editorInfo()?.imeOptions ?: 0) and EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING != 0

    override val autocorrectEnabled: Boolean
        get() = spellingEnabled &&
            (editorInfo()?.inputType ?: 0) and InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS == 0

    override fun snapshot(before: Int, after: Int): EditorSnapshot? {
        val ic = connection() ?: return null
        // Extracted text gives absolute offsets in one call; fall back to around-cursor reads.
        val extracted = runCatching { ic.getExtractedText(ExtractedTextRequest(), 0) }.getOrNull()
        val full = extracted?.text?.toString()
        if (full != null && extracted.selectionStart >= 0 && extracted.selectionEnd >= 0) {
            val s = minOf(extracted.selectionStart, extracted.selectionEnd).coerceIn(0, full.length)
            val e = maxOf(extracted.selectionStart, extracted.selectionEnd).coerceIn(0, full.length)
            val from = (s - before).coerceAtLeast(0)
            val to = (e + after).coerceAtMost(full.length)
            return EditorSnapshot(full.substring(from, to), extracted.startOffset + from, s - from, e - from)
        }
        val b = ic.getTextBeforeCursor(before, 0)?.toString() ?: return null
        val sel = ic.getSelectedText(0)?.toString().orEmpty()
        val a = ic.getTextAfterCursor(after, 0)?.toString().orEmpty()
        val absStart = absoluteSelectionStart?.invoke() ?: return null
        return EditorSnapshot(b + sel + a, absStart - b.length, b.length, b.length + sel.length)
    }

    /** Tracked selection start (from onUpdateSelection), only used by the fallback path. */
    var absoluteSelectionStart: (() -> Int)? = null

    override fun apply(snapshot: EditorSnapshot, edits: List<TextEdit>, cursorTo: Int?, selectFrom: Int?): Boolean {
        val ic = connection() ?: return false
        if (edits.isEmpty()) return true
        val sorted = edits.sortedByDescending { it.start }
        var cursor = snapshot.cursor
        for (e in edits) if (e.end <= snapshot.cursor) cursor += e.text.length - (e.end - e.start)
        val target = snapshot.base + (cursorTo ?: cursor)
        ic.beginBatchEdit()
        try {
            ic.finishComposingText()
            for (e in sorted) {
                ic.setSelection(snapshot.base + e.start, snapshot.base + e.end)
                ic.commitText(e.text, 1)
            }
            ic.setSelection(selectFrom?.let { snapshot.base + it } ?: target, target)
        } finally {
            ic.endBatchEdit()
        }
        return true
    }
}
