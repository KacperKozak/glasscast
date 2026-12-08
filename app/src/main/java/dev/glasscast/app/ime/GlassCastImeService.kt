package dev.glasscast.app.ime

import android.inputmethodservice.InputMethodService
import android.os.Build
import android.window.OnBackInvokedCallback
import android.window.OnBackInvokedDispatcher
import android.text.InputType
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.ExtractedTextRequest
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalView
import dev.glasscast.app.GlassCastApp
import dev.glasscast.app.core.ai.parseAiBaseUrl
import dev.glasscast.app.ui.theme.GlassCastTheme

internal data class RewriteTarget(
    val text: String,
    val isSelection: Boolean,
    val replace: (String) -> Boolean,
)

private data class SelectionSession(
    val fullText: String,
    val anchor: Int,
    /** Where word steps count from: the cursor, or the moving end of a selection being continued. */
    val from: Int = anchor,
    /** An existing selection with no known direction: the first drag picks the end that moves. */
    val undecided: Boolean = false,
)

/** The last spacebar selection: which end was fixed and which one moved. */
private data class SelectionMemory(val anchor: Int, val focus: Int)

class GlassCastImeService :
    InputMethodService(),
    LifecycleOwner,
    ViewModelStoreOwner,
    SavedStateRegistryOwner {

    private val lifecycleRegistry = LifecycleRegistry(this)
    private val store = ViewModelStore()
    private var editorRevision = 0
    private var selStart = 0
    private var selEnd = 0
    private var selectionSession: SelectionSession? = null
    private var backHandler: (() -> Boolean)? = null
    private var backConsumed = false
    private var backCallback: Any? = null
    /** Bumped each time the keyboard is shown for a new field; the UI resets to Type on change. */
    private val inputSession = mutableIntStateOf(0)
    /** Bumped on every cursor / selection move, so the keyboard can look at the word there. */
    private val cursorRevision = mutableIntStateOf(0)
    private val editor = InputConnectionEditor({ currentInputConnection }, { currentInputEditorInfo }).also {
        it.absoluteSelectionStart = { minOf(selStart, selEnd) }
    }
    private val savedStateRegistryController = SavedStateRegistryController.create(this)

    override val lifecycle: Lifecycle get() = lifecycleRegistry
    override val viewModelStore: ViewModelStore get() = store
    override val savedStateRegistry: SavedStateRegistry
        get() = savedStateRegistryController.savedStateRegistry

    override fun onCreate() {
        super.onCreate()
        savedStateRegistryController.performRestore(null)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
    }

    override fun onEvaluateInputViewShown(): Boolean = true

    override fun onEvaluateFullscreenMode(): Boolean = false

    override fun onStartInput(attribute: EditorInfo?, restarting: Boolean) {
        super.onStartInput(attribute, restarting)
        selStart = attribute?.initialSelStart?.coerceAtLeast(0) ?: 0
        selEnd = attribute?.initialSelEnd?.coerceAtLeast(0) ?: 0
        selectionSession = null
        editorRevision++
    }

    override fun onUpdateSelection(
        oldSelStart: Int,
        oldSelEnd: Int,
        newSelStart: Int,
        newSelEnd: Int,
        candidatesStart: Int,
        candidatesEnd: Int,
    ) {
        super.onUpdateSelection(oldSelStart, oldSelEnd, newSelStart, newSelEnd, candidatesStart, candidatesEnd)
        selStart = newSelStart.coerceAtLeast(0)
        selEnd = newSelEnd.coerceAtLeast(0)
        if (oldSelStart != newSelStart || oldSelEnd != newSelEnd) {
            editorRevision++
            cursorRevision.intValue++
        }
    }

    private fun readFullTextAndCursor(): Pair<String, Pair<Int, Int>>? {
        val ic = currentInputConnection ?: return null
        val extracted = runCatching {
            ic.getExtractedText(ExtractedTextRequest(), 0)
        }.getOrNull()
        if (extracted != null && extracted.text != null) {
            val text = extracted.text.toString()
            val start = extracted.selectionStart.takeIf { it >= 0 } ?: selStart.coerceIn(0, text.length)
            val end = extracted.selectionEnd.takeIf { it >= 0 } ?: selEnd.coerceIn(0, text.length)
            return text to (start.coerceIn(0, text.length) to end.coerceIn(0, text.length))
        }
        val before = ic.getTextBeforeCursor(500, 0)?.toString().orEmpty()
        val selected = ic.getSelectedText(0)?.toString().orEmpty()
        val after = ic.getTextAfterCursor(500, 0)?.toString().orEmpty()
        val full = before + selected + after
        return full to (before.length to (before.length + selected.length))
    }

    private fun moveCursorBy(deltaChars: Int) {
        if (deltaChars == 0) return
        val ic = currentInputConnection ?: return
        val snapshot = readFullTextAndCursor() ?: return
        val (fullText, range) = snapshot
        val current = range.second
        val target = (current + deltaChars).coerceIn(0, fullText.length)
        ic.setSelection(target, target)
    }

    private fun beginWordSelection(): Boolean {
        val snapshot = readFullTextAndCursor() ?: return false
        val (fullText, range) = snapshot
        val (start, end) = minOf(range.first, range.second) to maxOf(range.first, range.second)
        val memory = lastSelection
        // Something is already selected: keep it and carry on from the end that was moving, so long
        // sentences take a few drags. The editor reports selections sorted, so the direction is ours to keep.
        selectionSession = when {
            start == end -> SelectionSession(fullText = fullText, anchor = end)
            memory != null && minOf(memory.anchor, memory.focus) == start && maxOf(memory.anchor, memory.focus) == end ->
                SelectionSession(fullText = fullText, anchor = memory.anchor, from = memory.focus)
            else -> SelectionSession(fullText = fullText, anchor = start, from = end, undecided = true)
        }
        return true
    }

    private fun updateWordSelection(wordSteps: Int) {
        val ic = currentInputConnection ?: return
        var session = selectionSession ?: run {
            if (!beginWordSelection()) return
            selectionSession ?: return
        }
        if (session.undecided && wordSteps != 0) {
            // A selection made elsewhere: dragging left grows it to the left, right grows it to the right.
            val lo = minOf(session.anchor, session.from)
            val hi = maxOf(session.anchor, session.from)
            session = if (wordSteps < 0) session.copy(anchor = hi, from = lo, undecided = false) else session.copy(anchor = lo, from = hi, undecided = false)
            selectionSession = session
        }
        val focus = WordBoundaryHelper.stepWords(session.fullText, session.from, wordSteps)
        ic.setSelection(session.anchor, focus)
        lastSelection = SelectionMemory(session.anchor, focus)
    }

    private var lastSelection: SelectionMemory? = null

    private fun endWordSelection() {
        selectionSession = null
    }

    private fun readRewriteTarget(): RewriteTarget? {
        val inputType = currentInputEditorInfo?.inputType ?: return null
        val variation = inputType and (InputType.TYPE_MASK_CLASS or InputType.TYPE_MASK_VARIATION)
        if (variation == (InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD) ||
            variation == (InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD) ||
            variation == (InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD) ||
            variation == (InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD)
        ) return null

        val connection = currentInputConnection ?: return null
        val selected = connection.getSelectedText(0)?.toString()
        if (!selected.isNullOrBlank()) {
            val revision = editorRevision
            return RewriteTarget(text = selected, isSelection = true) { rewritten ->
                if (editorRevision != revision || currentInputConnection !== connection ||
                    connection.getSelectedText(0)?.toString() != selected
                ) {
                    false
                } else {
                    connection.beginBatchEdit()
                    try {
                        connection.commitText(rewritten, 1)
                    } finally {
                        connection.endBatchEdit()
                    }
                }
            }
        }

        val old = connection.getTextBeforeCursor(500, 0)?.toString() ?: return null
        if (old.isBlank()) return null
        val revision = editorRevision
        return RewriteTarget(text = old, isSelection = false) { rewritten ->
            if (editorRevision != revision || currentInputConnection !== connection ||
                !connection.getSelectedText(0).isNullOrEmpty() ||
                connection.getTextBeforeCursor(500, 0)?.toString() != old
            ) {
                false
            } else {
                connection.beginBatchEdit()
                try {
                    connection.deleteSurroundingText(old.length, 0) && connection.commitText(rewritten, 1)
                } finally {
                    connection.endBatchEdit()
                }
            }
        }
    }

    override fun onCreateInputView(): View {
        val app = GlassCastApp.instance
        window?.window?.decorView?.let { decor ->
            decor.setViewTreeLifecycleOwner(this)
            decor.setViewTreeViewModelStoreOwner(this)
            decor.setViewTreeSavedStateRegistryOwner(this)
        }

        return ComposeView(this).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setViewTreeLifecycleOwner(this@GlassCastImeService)
            setViewTreeViewModelStoreOwner(this@GlassCastImeService)
            setViewTreeSavedStateRegistryOwner(this@GlassCastImeService)
            setContent {
                val tint by app.appearanceStore.tint.collectAsState()
                val view = LocalView.current
                val feedback = remember(view) { KeyFeedback(this@GlassCastImeService, view) }
                val metrics = KeyMetrics.forScreen(LocalConfiguration.current.screenHeightDp)
                GlassCastTheme(tint = tint) {
                    CompositionLocalProvider(LocalKeyFeedback provides feedback, LocalKeyMetrics provides metrics) {
                    KeyboardScreen(
                        appRepository = app.appRepository,
                        appearanceStore = app.appearanceStore,
                        clipboardStore = app.clipboardStore,
                        snippetStore = app.snippetStore,
                        currencyRates = app.currencyRates,
                        aiActionStore = app.aiActionStore,
                        aiProvider = app.aiProvider,
                        aiVariants = app.aiVariants,
                        textEngine = app.textEngine,
                        aiConfigured = app.aiSettingsStore.config.collectAsState().value.let {
                            it.apiKey.isNotBlank() || parseAiBaseUrl(it.baseUrl)?.host in setOf("localhost", "127.0.0.1", "10.0.2.2")
                        },
                        editor = editor,
                        cursorRevision = cursorRevision.intValue,
                        readRewriteTarget = ::readRewriteTarget,
                        onCommitText = { text ->
                            currentInputConnection?.commitText(text, 1)
                        },
                        onBackspace = {
                            val ic = currentInputConnection ?: return@KeyboardScreen
                            val selected = ic.getSelectedText(0)
                            if (!selected.isNullOrEmpty()) {
                                ic.commitText("", 1)
                            } else {
                                ic.deleteSurroundingText(1, 0)
                            }
                        },
                        onMoveCursorBy = ::moveCursorBy,
                        onBeginWordSelection = ::beginWordSelection,
                        onUpdateWordSelection = ::updateWordSelection,
                        onEndWordSelection = ::endWordSelection,
                        onEnter = {
                            val ic = currentInputConnection ?: return@KeyboardScreen
                            val info = currentInputEditorInfo
                            val action = info?.imeOptions?.and(EditorInfo.IME_MASK_ACTION)
                                ?: EditorInfo.IME_ACTION_NONE
                            val isMultiline = (info?.inputType?.and(InputType.TYPE_TEXT_FLAG_MULTI_LINE) ?: 0) != 0
                            if (!isMultiline && action != EditorInfo.IME_ACTION_NONE && action != EditorInfo.IME_ACTION_UNSPECIFIED) {
                                ic.performEditorAction(action)
                            } else {
                                ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER))
                                ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER))
                            }
                        },
                        setBackHandler = ::setBackHandler,
                        inputSession = inputSession.intValue,
                    )
                    }
                }
            }
        }
    }

    /**
     * Back closes an open keyboard panel first. API 33+ routes Back to the IME through
     * OnBackInvokedDispatcher, so a callback is registered only while a panel is open.
     */
    private fun setBackHandler(handler: (() -> Boolean)?) {
        backHandler = handler
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        val dispatcher = window?.window?.onBackInvokedDispatcher ?: return
        val existing = backCallback as OnBackInvokedCallback?
        if (handler == null) {
            existing?.let { dispatcher.unregisterOnBackInvokedCallback(it) }
            backCallback = null
        } else if (existing == null) {
            val cb = OnBackInvokedCallback { backHandler?.invoke() }
            dispatcher.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_OVERLAY, cb)
            backCallback = cb
        }
    }

    /** Pre-33 path: Back arrives as a key event; only then does it hide the keyboard. */
    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (keyCode == KeyEvent.KEYCODE_BACK && isInputViewShown && backHandler?.invoke() == true) {
            backConsumed = true
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean {
        if (keyCode == KeyEvent.KEYCODE_BACK && backConsumed) {
            backConsumed = false
            return true
        }
        return super.onKeyUp(keyCode, event)
    }

    override fun onStartInputView(editorInfo: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(editorInfo, restarting)
        if (!restarting) inputSession.intValue++
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_START)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
        GlassCastApp.instance.clipboardStore.captureCurrent()
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        editorRevision++
        selectionSession = null
        super.onFinishInputView(finishingInput)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
    }

    override fun onDestroy() {
        super.onDestroy()
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
        store.clear()
    }
}
