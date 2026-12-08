package dev.glasscast.app.ime

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.tappableElement
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.draw.alpha
import androidx.compose.runtime.Composable
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import com.adamglin.PhosphorIcons
import com.adamglin.phosphoricons.Regular
import com.adamglin.phosphoricons.regular.ArrowFatUp
import dev.glasscast.app.core.text.Suggestion
import dev.glasscast.app.core.AppRepository
import dev.glasscast.app.core.CalcEngine
import dev.glasscast.app.core.CurrencyRates
import dev.glasscast.app.core.ClipboardStore
import dev.glasscast.app.core.SnippetStore
import dev.glasscast.app.core.settings.AppearanceStore
import dev.glasscast.app.core.ai.AiAction
import dev.glasscast.app.core.ai.AiActionStore
import dev.glasscast.app.core.ai.AiProvider
import dev.glasscast.app.core.ai.AiVariants
import dev.glasscast.app.core.text.TextEngineHost
import dev.glasscast.app.core.ai.WordDiff
import dev.glasscast.app.ui.theme.GlassColors
import dev.glasscast.app.ui.theme.LocalGlassTint
import kotlinx.coroutines.launch

private val QWERTY_ROWS = listOf(
    listOf("q", "w", "e", "r", "t", "y", "u", "i", "o", "p"),
    listOf("a", "s", "d", "f", "g", "h", "j", "k", "l"),
    listOf("z", "x", "c", "v", "b", "n", "m"),
)


private enum class HeaderMode { TABS, CALC, REPROMPT, EDIT, LADDER, ACCEPT, PHRASE, LENS, SUGGEST, PREDICT }

private const val REVIEW_BODY = "review"


private val SENTENCE_END = setOf(".", "!", "?")

@Composable
internal fun KeyboardScreen(
    appRepository: AppRepository,
    appearanceStore: AppearanceStore,
    clipboardStore: ClipboardStore,
    snippetStore: SnippetStore,
    currencyRates: CurrencyRates,
    aiActionStore: AiActionStore,
    aiProvider: AiProvider,
    aiVariants: AiVariants,
    textEngine: TextEngineHost,
    aiConfigured: Boolean,
    editor: EditorAccess,
    cursorRevision: Int,
    readRewriteTarget: () -> RewriteTarget?,
    onCommitText: (String) -> Unit,
    onBackspace: () -> Unit,
    onMoveCursorBy: (Int) -> Unit,
    onBeginWordSelection: () -> Boolean,
    onUpdateWordSelection: (Int) -> Unit,
    onEndWordSelection: () -> Unit,
    onEnter: () -> Unit,
    setBackHandler: ((() -> Boolean)?) -> Unit,
    inputSession: Int,
) {
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val apps by appRepository.apps.collectAsState()
    val clips by clipboardStore.items.collectAsState()
    val snippets by snippetStore.snippets.collectAsState()
    val snippetUsage by snippetStore.usage.collectAsState()
    val aiActions by aiActionStore.actions.collectAsState()

    var shifted by remember { mutableStateOf(false) }
    var numpadMode by remember { mutableStateOf(false) }
    var panelMode by remember { mutableStateOf(ImePanelMode.NONE) }
    var calcInput by remember { mutableStateOf("") }
    // Calc shows letters instead of its pad (to type a currency code); its spacebar row stays.
    var calcLetters by remember { mutableStateOf(false) }
    // Caret / selection of whichever internal field is active (Calc, edit bar, re-prompt).
    var fieldSel by remember { mutableStateOf(FieldSel.at(0)) }
    var fieldSelKey by remember { mutableStateOf<String?>(null) }
    var fieldDrag by remember { mutableStateOf<FieldSel?>(null) }
    var aiLoading by remember { mutableStateOf(false) }
    var aiError by remember { mutableStateOf<String?>(null) }
    var aiDiffSession by remember { mutableStateOf<AiDiffSession?>(null) }
    var keyOverlay by remember { mutableStateOf<KeyOverlayState?>(null) }
    var spaceStatusLabel by remember { mutableStateOf<String?>(null) }
    // Snippet / AI action being created or edited; the keys type into it via the header edit bar.
    var editDraft by remember { mutableStateOf<EditDraft?>(null) }
    // Spelling: autocorrect on space, word / phrase lens, swipe-up ladder, review panel.
    val lens = remember { SpaceLensController(textEngine.engine, aiVariants, scope) }
    lens.editor = editor
    lens.aiEnabled = aiConfigured
    LaunchedEffect(cursorRevision) { lens.onCursorMoved() }
    // Auto shift follows the cursor in the real field: on at a sentence start, off mid-sentence.
    LaunchedEffect(cursorRevision, inputSession) {
        if (editDraft == null && panelMode == ImePanelMode.NONE) shifted = editor.autoCaps()
    }
    LaunchedEffect(cursorRevision, aiConfigured) { lens.predictNext() }
    val keyFeedback = LocalKeyFeedback.current

    val rates by currencyRates.rates.collectAsState()
    LaunchedEffect(panelMode) { if (panelMode == ImePanelMode.CALC) currencyRates.refreshIfStale() }
    val calcResult = remember(calcInput, rates, panelMode) {
        if (panelMode == ImePanelMode.CALC) CalcEngine.evaluate(calcInput, rates) else null
    }

    fun isInternalTypingActive(): Boolean {
        return editDraft != null || panelMode == ImePanelMode.CALC || (panelMode == ImePanelMode.AI && aiDiffSession?.repromptMode == true)
    }

    fun fieldKey(): String? {
        editDraft?.let { return "edit:${it.kind}:${it.id}:${it.step}" }
        return when {
            panelMode == ImePanelMode.CALC -> "calc"
            panelMode == ImePanelMode.AI && aiDiffSession?.repromptMode == true -> "reprompt"
            else -> null
        }
    }

    fun fieldText(): String = editDraft?.current
        ?: if (panelMode == ImePanelMode.CALC) calcInput else aiDiffSession?.repromptInput.orEmpty()

    /** Where the caret is in the active field; a field just switched to starts at its end. */
    fun currentSel(): FieldSel {
        val text = fieldText()
        return if (fieldSelKey != fieldKey()) FieldSel.at(text.length) else FieldOps.clamp(text, fieldSel)
    }

    fun setSel(sel: FieldSel) {
        fieldSelKey = fieldKey()
        fieldSel = sel
    }

    fun fieldApply(edit: FieldEdit) {
        val draft = editDraft
        val diff = aiDiffSession
        when {
            draft != null -> editDraft = draft.edit { edit.text }
            panelMode == ImePanelMode.CALC -> calcInput = edit.text
            diff != null -> aiDiffSession = diff.copy(repromptInput = edit.text)
        }
        setSel(edit.sel)
    }

    fun fieldType(input: String) {
        var text = input
        // Calc chips come padded (" USD "): no double spaces, none at the start.
        if (panelMode == ImePanelMode.CALC && editDraft == null && text.length > 1) {
            val sel = currentSel()
            val before = fieldText().substring(0, sel.start)
            if (before.isEmpty() || before.endsWith(" ")) text = text.trimStart()
            if (fieldText().substring(sel.end).startsWith(" ")) text = text.trimEnd()
        }
        fieldApply(FieldOps.type(fieldText(), currentSel(), text))
    }

    fun fieldBackspace() = fieldApply(FieldOps.backspace(fieldText(), currentSel()))

    /** Spacebar / backspace drags inside an internal field. */
    fun fieldMove(delta: Int) = setSel(FieldOps.move(fieldText(), currentSel(), delta))
    fun fieldBeginSelect(): Boolean {
        fieldDrag = currentSel()
        return true
    }
    fun fieldUpdateSelect(steps: Int) {
        val drag = fieldDrag ?: currentSel().also { fieldDrag = it }
        setSel(FieldOps.select(fieldText(), drag.anchor, drag.focus, steps))
    }

    fun calcEquals() {
        val r = calcResult as? CalcEngine.Result.Value ?: return
        calcInput = r.text
        setSel(FieldSel.at(r.text.length))
    }

    /** Enter in Calc: the result goes into the text field and typing carries on. */
    fun insertCalcResult() {
        val r = calcResult as? CalcEngine.Result.Value ?: return
        onCommitText(r.text)
        calcInput = ""
        calcLetters = false
        panelMode = ImePanelMode.NONE
    }

    /** Like Raycast: the moment a snippet's keyword is typed (starting a word), it becomes the snippet. */
    fun expandSnippet(): Boolean {
        if (snippets.isEmpty()) return false
        val longest = snippets.maxOf { it.keyword.length }
        val snap = editor.snapshot(before = longest + 1, after = 0) ?: return false
        if (snap.hasSelection) return false
        val before = snap.beforeCursor
        val (snippet, start) = SnippetStore.match(before, snippets) ?: return false
        val text = snippet.content()
        editor.apply(snap, listOf(TextEdit(start, snap.cursor, text)), cursorTo = start + text.length)
        snippetStore.recordUse(snippet.id)
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        lens.onTyped()
        return true
    }

    fun handleKeyInput(char: String) {
        val diff = aiDiffSession
        val draft = editDraft
        when {
            draft != null || panelMode == ImePanelMode.CALC || panelMode == ImePanelMode.AI && diff != null && diff.repromptMode -> fieldType(char)
            else -> {
                val handled = when {
                    char == " " -> lens.onSpace()
                    lens.wrapSelection(char) -> true
                    isSpaceEatingMark(char) -> lens.onPunctuation(char)
                    else -> false
                }
                if (!handled) onCommitText(char)
                if (!handled && expandSnippet()) return
                if (char != " ") lens.onTyped()
                // A sentence ended and the space after it is in: the next letter starts capitalised.
                if (handled && char in SENTENCE_END) {
                    shifted = editor.autoCaps()
                    return
                }
            }
        }
        if (shifted) shifted = false
    }

    fun handleBackspaceTap() {
        val diff = aiDiffSession
        val draft = editDraft
        when {
            draft != null || panelMode == ImePanelMode.CALC || panelMode == ImePanelMode.AI && diff != null && diff.repromptMode -> fieldBackspace()
            else -> if (!lens.onBackspace()) {
                onBackspace()
                lens.onTyped()
            }
        }
    }

    fun runAiTransform(action: AiAction) {
        if (aiLoading) return
        val target = readRewriteTarget()
        if (target == null) {
            aiError = "Type or select text first."
            return
        }
        aiLoading = true
        aiError = null
        scope.launch {
            val result = aiProvider.transform(action.systemPrompt, target.text)
            aiLoading = false
            result.fold(
                onSuccess = { rewritten ->
                    val segments = WordDiff.compute(target.text, rewritten)
                    aiDiffSession = AiDiffSession(
                        target = target,
                        actionLabel = action.label,
                        basePrompt = action.systemPrompt,
                        segments = segments,
                    )
                },
                onFailure = { error ->
                    aiError = error.message ?: "AI request failed."
                },
            )
        }
    }

    fun runReprompt() {
        val session = aiDiffSession ?: return
        val instruction = session.repromptInput.trim()
        if (instruction.isEmpty() || aiLoading) return
        aiLoading = true
        aiError = null
        val combinedPrompt = "${session.basePrompt}\nAdditional user instruction: $instruction\nReturn only the updated text."
        scope.launch {
            val result = aiProvider.transform(combinedPrompt, session.target.text)
            aiLoading = false
            result.fold(
                onSuccess = { rewritten ->
                    val segments = WordDiff.compute(session.target.text, rewritten)
                    aiDiffSession = session.copy(
                        segments = segments,
                        repromptMode = false,
                        repromptInput = "",
                    )
                },
                onFailure = { error ->
                    aiError = error.message ?: "AI re-prompt failed."
                },
            )
        }
    }

    fun selectTab(mode: ImePanelMode) {
        // Type again while typos are flagged: open the review.
        if (mode == ImePanelMode.NONE && panelMode == ImePanelMode.NONE && lens.typoCount > 0 && lens.review == null) {
            lens.openReview()
            return
        }
        if (mode == panelMode) return
        lens.closeReview()
        lens.dismissLens()
        if (panelMode == ImePanelMode.CALC) calcInput = ""
        calcLetters = false
        if (panelMode == ImePanelMode.AI) {
            aiDiffSession = null
            aiError = null
        }
        panelMode = mode
    }

    fun startEdit(kind: EditKind, id: String?, name: String, body: String, keyword: String = "") {
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        shifted = id == null
        editDraft = EditDraft(kind, id, name, body, keyword)
    }

    /** Enter / Next: name → (keyword) → body, then save (a blank field just stays put). */
    fun advanceEdit() {
        val draft = editDraft ?: return
        when {
            draft.step == 0 && draft.name.isBlank() -> Unit
            draft.isKeyword && draft.keyword.isBlank() -> Unit
            !draft.isLast -> editDraft = draft.next()
            draft.body.isBlank() -> Unit
            else -> {
                when (draft.kind) {
                    EditKind.SNIPPET -> snippetStore.upsert(draft.id, draft.name.trim(), draft.keyword, draft.body)
                    EditKind.AI -> aiActionStore.upsert(draft.id, draft.name.trim(), draft.body.trim())
                }
                editDraft = null
            }
        }
    }

    /** Delete asks once (button turns red), the second tap removes it. */
    fun deleteEdit() {
        val draft = editDraft ?: return
        val id = draft.id ?: return
        if (!draft.confirmDelete) {
            editDraft = draft.copy(confirmDelete = true)
            return
        }
        when (draft.kind) {
            EditKind.SNIPPET -> snippetStore.delete(id)
            EditKind.AI -> aiActionStore.delete(id)
        }
        editDraft = null
    }

    fun closePanel() {
        editDraft = null
        panelMode = ImePanelMode.NONE
        calcInput = ""
        calcLetters = false
        aiDiffSession = null
        aiError = null
    }

    /** Back closes the innermost layer: re-prompt input, then any open panel. */
    fun closeTopLayer(): Boolean {
        val diff = aiDiffSession
        return when {
            lens.review != null -> {
                lens.closeReview()
                true
            }
            editDraft != null -> {
                editDraft = null
                true
            }
            panelMode == ImePanelMode.AI && diff?.repromptMode == true -> {
                aiDiffSession = diff.copy(repromptMode = false)
                true
            }
            panelMode != ImePanelMode.NONE -> {
                closePanel()
                true
            }
            else -> false
        }
    }

    // Each time the keyboard opens for a field it starts on Type, never a leftover Cast / panel.
    LaunchedEffect(inputSession) {
        closePanel()
        lens.reset()
        // Opens on a capital where a sentence starts (empty field), never in email / password fields.
        shifted = editor.autoCaps()
        // New field: count its typos now (no selection change may arrive to trigger it).
        lens.onCursorMoved()
    }

    // Only claim Back while something is open, so Back still hides the keyboard otherwise.
    val hasOpenLayer = panelMode != ImePanelMode.NONE || lens.review != null
    DisposableEffect(hasOpenLayer) {
        setBackHandler(if (hasOpenLayer) ({ closeTopLayer() }) else null)
        onDispose { setBackHandler(null) }
    }

    fun handleEnter() {
        when {
            editDraft != null -> advanceEdit()
            panelMode == ImePanelMode.CALC -> insertCalcResult()
            panelMode == ImePanelMode.AI && aiDiffSession?.repromptMode == true -> runReprompt()
            else -> onEnter()
        }
    }

    /** The review's ✦ AI: hand the text to the AI tab's fix action (the first one, else "fix"-named). */
    fun reviewWithAi() {
        lens.closeReview()
        val action = aiActions.firstOrNull { it.label.contains("fix", ignoreCase = true) } ?: aiActions.firstOrNull()
        selectTab(ImePanelMode.AI)
        action?.let(::runAiTransform)
    }

    /** Backspace: tap deletes, drag selects words to delete; inside an internal field it edits that field. */
    @Composable
    fun Backspace(modifier: Modifier) {
        BackspaceSelectKey(
            modifier = modifier,
            enableWordSelect = true,
            onTap = ::handleBackspaceTap,
            onBeginSelect = {
                spaceStatusLabel = "DELETE"
                if (isInternalTypingActive()) fieldBeginSelect() else onBeginWordSelection()
            },
            onUpdateSelect = { steps -> if (isInternalTypingActive()) fieldUpdateSelect(steps) else onUpdateWordSelection(steps) },
            onEndSelect = { delete ->
                spaceStatusLabel = null
                fieldDrag = null
                val internal = isInternalTypingActive()
                if (!internal) onEndWordSelection()
                if (delete) {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    if (internal) fieldBackspace() else onBackspace()
                }
            },
        )
    }

    /** The spacebar, same gestures everywhere; in an internal field the cursor / selection move there. */
    @Composable
    fun Spacebar(modifier: Modifier) {
        SpacebarGestureKey(
            label = when {
                lens.accepting != null -> "RELEASE TO WRITE"
                spaceStatusLabel != null -> spaceStatusLabel!!
                editDraft != null -> editDraft!!.label.uppercase()
                panelMode == ImePanelMode.CALC -> "CALC"
                panelMode == ImePanelMode.AI && aiDiffSession?.repromptMode == true -> "RE-PROMPT"
                lens.ladder != null -> if (lens.ladder?.step == 0) "↓ CANCEL" else "RELEASE · ↓ CANCEL"
                panelMode != ImePanelMode.NONE -> ""
                lens.phrase != null -> "↑ REPHRASE"
                lens.lens != null -> "↑ VARIANTS"
                lens.prediction != null -> "→ " + lens.prediction!!.words.take(3).joinToString(" ")
                lens.suggestions?.slots?.getOrNull(1) != null -> "→ " + lens.suggestions!!.slots[1]!!.word
                lens.typoCount > 0 -> "↑ FIX"
                lens.aiError != null && aiConfigured -> lens.aiError!!
                else -> ""
            },
            enableCursorGestures = true,
            loading = lens.predictLoading,
            modifier = modifier,
            onTap = { handleKeyInput(" ") },
            onMoveCursorBy = { d -> if (isInternalTypingActive()) fieldMove(d) else onMoveCursorBy(d) },
            onBeginSelect = {
                spaceStatusLabel = "SELECT"
                if (isInternalTypingActive()) fieldBeginSelect() else onBeginWordSelection()
            },
            onUpdateSelect = { steps -> if (isInternalTypingActive()) fieldUpdateSelect(steps) else onUpdateWordSelection(steps) },
            onEndGesture = {
                spaceStatusLabel = null
                fieldDrag = null
                onEndWordSelection()
            },
            onCursorModeActive = { active ->
                spaceStatusLabel = if (active) "CURSOR" else null
                if (!active) lens.endAccept()
            },
            onUndoTapForSelect = { if (isInternalTypingActive()) fieldBackspace() else onBackspace() },
            onLadderStart = { anchor -> if (panelMode == ImePanelMode.NONE && !isInternalTypingActive()) lens.beginLadder(anchor) else 0 },
            onLadderStep = lens::stepLadder,
            onLadderEnd = { apply -> lens.endLadder(apply) { selectTab(ImePanelMode.AI) } },
            onAcceptBegin = { !isInternalTypingActive() && lens.beginAccept() },
            onAim = lens::aimAccept,
        )
    }

    var hostOrigin by remember { mutableStateOf(Offset.Zero) }
    Box(Modifier.fillMaxWidth().onGloballyPositioned { hostOrigin = it.boundsInRoot().topLeft }) {
    // Blurred launcher wallpaper behind everything (keys have no fill, the scrim keeps labels readable).
    KeyboardWallpaper(appearanceStore, Modifier.matchParentSize())
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .drawBehind {
                drawLine(GlassColors.SheenTop, Offset(0f, 0f), Offset(size.width, 0f), strokeWidth = 1.dp.toPx())
            }
            // IME nav buttons (collapse / switcher) report as tappableElement, taller than navigationBars.
            .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.tappableElement))
            .padding(start = 5.dp, end = 5.dp, top = 7.dp, bottom = 6.dp),
    ) {
        // Floating key gesture / 150ms hold overlay strip

        // 1. Header row, fixed height. Tabs normally; Cast and the AI re-prompt swap in an input bar
        //    (field in the middle, ✕ on the right) so the keys below never move or shrink.
        val reprompting = panelMode == ImePanelMode.AI && aiDiffSession?.repromptMode == true
        val editing = editDraft != null
        val header = when {
            editing -> HeaderMode.EDIT
            panelMode == ImePanelMode.CALC -> HeaderMode.CALC
            reprompting -> HeaderMode.REPROMPT
            lens.ladder != null -> HeaderMode.LADDER
            lens.accepting != null -> HeaderMode.ACCEPT
            panelMode == ImePanelMode.NONE && lens.review == null && lens.lens != null -> HeaderMode.LENS
            // Mid-word the AI line wins over the strip, unless space is about to autocorrect.
            panelMode == ImePanelMode.NONE && lens.review == null && lens.prediction != null &&
                lens.suggestions?.slots?.getOrNull(1)?.kind != Suggestion.Kind.AUTO -> HeaderMode.PREDICT
            panelMode == ImePanelMode.NONE && lens.review == null && lens.suggestions != null -> HeaderMode.SUGGEST
            else -> HeaderMode.TABS
        }
        AnimatedContent(
            targetState = header,
            transitionSpec = { fadeIn(tween(160)) togetherWith fadeOut(tween(110)) },
            label = "Header",
        ) { mode ->
            when (mode) {
                HeaderMode.EDIT -> editDraft?.let { draft ->
                    EditBar(
                        draft = draft,
                        sel = currentSel(),
                        onSwitchField = { editDraft = draft.next() },
                        onNext = ::advanceEdit,
                        onDelete = ::deleteEdit,
                        onCancel = { editDraft = null },
                    )
                } ?: Spacer(Modifier.height(ToolbarHeight))
                HeaderMode.CALC -> CalcBar(
                    input = calcInput,
                    sel = currentSel(),
                    result = calcResult,
                    onInsert = ::insertCalcResult,
                    onClose = ::closePanel,
                )
                HeaderMode.REPROMPT -> RepromptBar(
                    input = aiDiffSession?.repromptInput.orEmpty(),
                    sel = currentSel(),
                    loading = aiLoading,
                    onSend = ::runReprompt,
                    onClose = { closeTopLayer() },
                )
                HeaderMode.LADDER -> lens.ladder?.let { LadderHeader(it) } ?: Spacer(Modifier.height(ToolbarHeight))
                HeaderMode.PHRASE -> lens.phrase?.let {
                    PhraseBar(it, onPick = lens::pickPhrase, onAi = { selectTab(ImePanelMode.AI) }, onClose = lens::dismissLens)
                } ?: Spacer(Modifier.height(ToolbarHeight))
                HeaderMode.LENS -> lens.lens?.let {
                    LensBar(it, onPick = lens::pickLensVariant, onClose = lens::dismissLens)
                } ?: Spacer(Modifier.height(ToolbarHeight))
                HeaderMode.SUGGEST -> lens.suggestions?.let {
                    SuggestionStrip(it, onPick = lens::pickSuggestion)
                } ?: Spacer(Modifier.height(ToolbarHeight))
                HeaderMode.ACCEPT -> lens.accepting?.let {
                    PredictionLine(it.words.take(it.accepted), it.words.drop(it.accepted), onAcceptAll = {})
                } ?: Spacer(Modifier.height(ToolbarHeight))
                HeaderMode.PREDICT -> lens.prediction?.let {
                    PredictionLine(emptyList(), it.words, onAcceptAll = lens::acceptAll, alts = it.alts, onPickAlt = lens::pickAlternative)
                } ?: Spacer(Modifier.height(ToolbarHeight))
                HeaderMode.TABS -> KeyboardTabs(
                    current = panelMode,
                    onSelect = ::selectTab,
                    typoBadge = if (panelMode == ImePanelMode.NONE && editDraft == null) lens.typoCount else 0,
                )
            }
        }
        Spacer(Modifier.height(6.dp))

        // 2. Clip / Snip / AI replace the keys at the same height, so the keyboard never resizes.
        val panelArea = Modifier.height(KeyAreaHeight)
        val fullPanel = !editing && panelMode == ImePanelMode.CALC && !calcLetters ||
            !editing && panelMode == ImePanelMode.CLIPBOARD ||
            !editing && panelMode == ImePanelMode.SNIPPETS ||
            !editing && (panelMode == ImePanelMode.AI && !reprompting)
        val review = lens.review
        AnimatedContent(
            targetState = when {
                fullPanel -> panelMode
                review != null && !editing && panelMode == ImePanelMode.NONE -> REVIEW_BODY
                else -> ImePanelMode.NONE
            },
            transitionSpec = { fadeIn(tween(160)) togetherWith fadeOut(tween(110)) },
            label = "Keyboard body",
        ) { body ->
        Column(Modifier.fillMaxWidth()) {
        if (body == REVIEW_BODY) {
            lens.review?.let {
                ReviewPanel(
                    review = it,
                    modifier = panelArea,
                    onToggle = lens::toggleReview,
                    onApply = lens::applyReview,
                    onDiscard = lens::closeReview,
                    onAi = ::reviewWithAi,
                )
            } ?: Spacer(panelArea)
        } else if (body != ImePanelMode.NONE) {
            when (body as ImePanelMode) {
                ImePanelMode.CALC -> CalcPad(
                    modifier = panelArea,
                    onKey = ::handleKeyInput,
                    onClear = { fieldApply(FieldEdit("", FieldSel.at(0))) },
                    onEquals = ::calcEquals,
                    onEnter = ::handleEnter,
                    onLetters = { calcLetters = true },
                    backspace = { m -> Backspace(m) },
                    spacebar = { m -> Spacebar(m) },
                )
                ImePanelMode.CLIPBOARD -> ClipboardPanel(clips, panelArea) { clip ->
                    onCommitText(clip.text)
                    closePanel()
                }
                ImePanelMode.SNIPPETS -> SnippetsPanel(
                    // Ranked when the panel opens, so tiles don't move under the finger.
                    snippets = remember(snippets) { SnippetStore.ranked(snippets, snippetUsage) },
                    modifier = panelArea,
                    onPick = { snip ->
                        snippetStore.recordUse(snip.id)
                        onCommitText(snip.content())
                        closePanel()
                    },
                    onEdit = { snip -> startEdit(EditKind.SNIPPET, snip.id, snip.title, snip.text, snip.keyword) },
                    onNew = { startEdit(EditKind.SNIPPET, null, "", "") },
                )
                else -> AiPanelContent(
                    loading = aiLoading,
                    error = aiError,
                    diffSession = aiDiffSession,
                    actions = aiActions,
                    modifier = panelArea,
                    onRunAction = ::runAiTransform,
                    onEditAction = { action -> startEdit(EditKind.AI, action.id, action.label, action.systemPrompt) },
                    onNewAction = { startEdit(EditKind.AI, null, "", "") },
                    onToggleHunk = { hunkId ->
                        aiDiffSession = aiDiffSession?.let { s ->
                            s.copy(segments = WordDiff.toggleHunk(s.segments, hunkId))
                        }
                    },
                    onToggleReprompt = {
                        aiDiffSession = aiDiffSession?.let { s -> s.copy(repromptMode = true) }
                    },
                    onApplyDiff = {
                        val session = aiDiffSession ?: return@AiPanelContent
                        val finalText = WordDiff.reconstruct(session.segments)
                        if (session.target.replace(finalText)) {
                            closePanel()
                        } else {
                            aiError = "Text changed before apply. Run again."
                            aiDiffSession = null
                        }
                    },
                    onCancelDiff = {
                        aiDiffSession = null
                        aiError = null
                    },
                )
            }
        } else if (numpadMode) {
            NumpadSection(
                onKey = ::handleKeyInput,
                onBackspaceTap = ::handleBackspaceTap,
                onEnter = ::handleEnter,
                onSwitchToAbc = { numpadMode = false },
            )
        } else {
            @Composable
            fun LetterKeys(row: List<String>, scope: RowScope) = with(scope) {
                row.forEach { raw ->
                    val spec = remember(raw, shifted) { KeyGestureMap.specFor(raw, shifted) }
                    GestureKeyCap(
                        spec = spec,
                        modifier = Modifier.weight(1f).height(KeyHeight),
                        onCommit = ::handleKeyInput,
                        onOverlayChange = { keyOverlay = it },
                    )
                }
            }

            // Rows 1-3. A panel can take their place (the spacebar row stays, so its gesture lives on).
            val acceptCover = lens.accepting
            val ladderCover = lens.ladder
            val phraseCover = lens.phrase?.takeIf { panelMode == ImePanelMode.NONE && lens.review == null && editDraft == null }
            Box {
                Column(Modifier.alpha(if (acceptCover != null || ladderCover != null || phraseCover != null) 0f else 1f)) {
                    // Row 1
                    KeyRow { LetterKeys(QWERTY_ROWS[0], this) }
                    Spacer(Modifier.height(KeyRowGap))

                    // Row 2 (inset half a key)
                    KeyRow(Modifier.padding(horizontal = 16.dp)) { LetterKeys(QWERTY_ROWS[1], this) }
                    Spacer(Modifier.height(KeyRowGap))

                    // Row 3 (Shift + Keys + Non-destructive Drag-Select Backspace)
                    KeyRow {
                        ActionKey(
                            modifier = Modifier.weight(1.45f).height(KeyHeight),
                            bgColor = KeyIdle,
                            onClick = { if (shifted || !lens.cycleCase()) shifted = !shifted },
                        ) {
                            KeyIcon(
                                PhosphorIcons.Regular.ArrowFatUp,
                                "Shift",
                                tint = if (shifted) LocalGlassTint.current.color else GlassColors.TextPrimary.copy(alpha = 0.86f),
                            )
                        }

                        LetterKeys(QWERTY_ROWS[2], this)

                        Backspace(Modifier.weight(1.45f).height(KeyHeight))
                    }
                }
                when {
                    ladderCover != null -> LadderPanel(ladderCover, Modifier.matchParentSize())
                    acceptCover != null -> AimPanel(acceptCover, lens.aimLayout, { lens.aimPoint }, Modifier.matchParentSize())
                    phraseCover != null -> PhrasePanel(
                        phraseCover,
                        onPick = lens::pickPhrase,
                        onDelete = ::handleBackspaceTap,
                        onAi = { selectTab(ImePanelMode.AI) },
                        onKeys = lens::dismissLens,
                        onSelectAll = editor::selectAll,
                        modifier = Modifier.matchParentSize(),
                    )
                }
            }
            Spacer(Modifier.height(KeyRowGap))

            // Row 4 (123, Comma, 2-Mode Spacebar, SwiftKey Dot, Enter)
            KeyRow {
                SimpleKeyCap(
                    label = "123",
                    modifier = Modifier.weight(1.45f).height(KeyHeight),
                    bgColor = KeyIdle,
                    textColor = GlassColors.TextMuted,
                    fontSize = 13,
                    onClick = { if (panelMode == ImePanelMode.CALC) calcLetters = false else numpadMode = true },
                )
                SimpleKeyCap(
                    label = ",",
                    modifier = Modifier.weight(0.9f).height(KeyHeight),
                    bgColor = KeyIdle,
                    onClick = { handleKeyInput(",") },
                )
                Spacebar(Modifier.weight(4.25f).height(KeyHeight))
                val dotSpec = remember { KeyGestureMap.specFor(".", false) }
                GestureKeyCap(
                    spec = dotSpec,
                    modifier = Modifier.weight(0.95f).height(KeyHeight),
                    bgColor = KeyIdle,
                    onCommit = ::handleKeyInput,
                    onOverlayChange = { keyOverlay = it },
                )
                EnterKey(Modifier.weight(1.55f).height(KeyHeight), onClick = ::handleEnter)
            }
        }
        }
        }
    }
        // Hold / drag picker floats over the keys, next to the finger.
        keyOverlay?.let { KeyOverlayBubble(it, hostOrigin, Modifier.matchParentSize()) }
    }
}
