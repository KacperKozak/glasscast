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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import dev.glasscast.app.core.AppRepository
import dev.glasscast.app.core.CastResult
import dev.glasscast.app.core.ClipboardStore
import dev.glasscast.app.core.CommandEngine
import dev.glasscast.app.core.SnippetStore
import dev.glasscast.app.core.ai.AiProvider
import dev.glasscast.app.core.ai.WordDiff
import dev.glasscast.app.ui.theme.GlassColors
import dev.glasscast.app.ui.theme.LocalGlassTint
import kotlinx.coroutines.launch

private val QWERTY_ROWS = listOf(
    listOf("q", "w", "e", "r", "t", "y", "u", "i", "o", "p"),
    listOf("a", "s", "d", "f", "g", "h", "j", "k", "l"),
    listOf("z", "x", "c", "v", "b", "n", "m"),
)

/** Soft translucent backdrop with a faint specular hairline along the top edge. */
private val KeyboardBackdrop = Brush.verticalGradient(listOf(GlassColors.KeyboardBgTop, GlassColors.KeyboardBg))

@Composable
internal fun KeyboardScreen(
    appRepository: AppRepository,
    clipboardStore: ClipboardStore,
    snippetStore: SnippetStore,
    aiProvider: AiProvider,
    readRewriteTarget: () -> RewriteTarget?,
    onCommitText: (String) -> Unit,
    onBackspace: () -> Unit,
    onMoveCursorBy: (Int) -> Unit,
    onBeginWordSelection: () -> Boolean,
    onUpdateWordSelection: (Int) -> Unit,
    onEndWordSelection: () -> Unit,
    onEnter: () -> Unit,
    setBackHandler: ((() -> Boolean)?) -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val apps by appRepository.apps.collectAsState()
    val clips by clipboardStore.items.collectAsState()
    val snippets by snippetStore.snippets.collectAsState()

    var shifted by remember { mutableStateOf(false) }
    var numpadMode by remember { mutableStateOf(false) }
    var panelMode by remember { mutableStateOf(ImePanelMode.NONE) }
    var castQuery by remember { mutableStateOf("") }
    var aiLoading by remember { mutableStateOf(false) }
    var aiError by remember { mutableStateOf<String?>(null) }
    var aiDiffSession by remember { mutableStateOf<AiDiffSession?>(null) }
    var keyOverlay by remember { mutableStateOf<KeyOverlayState?>(null) }
    var spaceStatusLabel by remember { mutableStateOf<String?>(null) }

    val castResults = remember(castQuery, apps, clips, snippets, panelMode) {
        if (panelMode == ImePanelMode.CAST) {
            CommandEngine.search(
                query = castQuery,
                apps = apps,
                clips = clips,
                snippets = snippets,
                includeApps = true,
                includeWeb = false,
                includeSettings = false,
            )
        } else {
            emptyList()
        }
    }

    fun isInternalTypingActive(): Boolean {
        return panelMode == ImePanelMode.CAST || (panelMode == ImePanelMode.AI && aiDiffSession?.repromptMode == true)
    }

    fun handleKeyInput(char: String) {
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        val diff = aiDiffSession
        when {
            panelMode == ImePanelMode.CAST -> castQuery += char
            panelMode == ImePanelMode.AI && diff != null && diff.repromptMode -> {
                aiDiffSession = diff.copy(repromptInput = diff.repromptInput + char)
            }
            else -> onCommitText(char)
        }
        if (shifted) shifted = false
    }

    fun handleBackspaceTap() {
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        val diff = aiDiffSession
        when {
            panelMode == ImePanelMode.CAST -> {
                if (castQuery.isNotEmpty()) castQuery = castQuery.dropLast(1)
            }
            panelMode == ImePanelMode.AI && diff != null && diff.repromptMode -> {
                if (diff.repromptInput.isNotEmpty()) {
                    aiDiffSession = diff.copy(repromptInput = diff.repromptInput.dropLast(1))
                }
            }
            else -> onBackspace()
        }
    }

    fun handleCastResult(result: CastResult) {
        when (result) {
            is CastResult.Calculation -> {
                onCommitText(result.answer)
                castQuery = ""
                panelMode = ImePanelMode.NONE
            }
            is CastResult.SnippetMatch -> {
                onCommitText(result.preview)
                castQuery = ""
                panelMode = ImePanelMode.NONE
            }
            is CastResult.ClipboardMatch -> {
                onCommitText(result.item.text)
                castQuery = ""
                panelMode = ImePanelMode.NONE
            }
            is CastResult.AppMatch -> {
                appRepository.launch(result.app)
                castQuery = ""
                panelMode = ImePanelMode.NONE
            }
            else -> Unit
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

    fun togglePanel(mode: ImePanelMode) {
        panelMode = if (panelMode == mode) ImePanelMode.NONE else mode
        when (mode) {
            ImePanelMode.CAST -> if (panelMode == ImePanelMode.NONE) castQuery = ""
            ImePanelMode.AI -> {
                aiError = null
                if (panelMode != ImePanelMode.AI) aiDiffSession = null
            }
            else -> Unit
        }
    }

    fun closePanel() {
        panelMode = ImePanelMode.NONE
        castQuery = ""
        aiDiffSession = null
        aiError = null
    }

    /** Back closes the innermost layer: re-prompt input, then any open panel. */
    fun closeTopLayer(): Boolean {
        val diff = aiDiffSession
        return when {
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

    // Only claim Back while something is open, so Back still hides the keyboard otherwise.
    val hasOpenLayer = panelMode != ImePanelMode.NONE
    DisposableEffect(hasOpenLayer) {
        setBackHandler(if (hasOpenLayer) ({ closeTopLayer() }) else null)
        onDispose { setBackHandler(null) }
    }

    fun handleEnter() {
        when {
            panelMode == ImePanelMode.CAST -> castResults.firstOrNull()?.let { handleCastResult(it) }
            panelMode == ImePanelMode.AI && aiDiffSession?.repromptMode == true -> runReprompt()
            else -> onEnter()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(KeyboardBackdrop)
            .drawBehind {
                drawLine(GlassColors.SheenTop, Offset(0f, 0f), Offset(size.width, 0f), strokeWidth = 1.dp.toPx())
            }
            // IME nav buttons (collapse / switcher) report as tappableElement, taller than navigationBars.
            .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.tappableElement))
            .padding(start = 5.dp, end = 5.dp, top = 7.dp, bottom = 6.dp),
    ) {
        // Floating key gesture / 150ms hold overlay strip
        keyOverlay?.let { KeyOverlayStrip(it) }

        // 1. Toolbar row (fixed height). Cast and the AI re-prompt take it over inline so the keys stay put.
        val reprompting = panelMode == ImePanelMode.AI && aiDiffSession?.repromptMode == true
        when {
            panelMode == ImePanelMode.CAST -> CastBar(
                query = castQuery,
                results = castResults,
                onClose = ::closePanel,
                onResult = ::handleCastResult,
            )
            reprompting -> RepromptBar(
                input = aiDiffSession?.repromptInput.orEmpty(),
                loading = aiLoading,
                onClose = { closeTopLayer() },
                onSend = ::runReprompt,
            )
            else -> KeyboardToolbar(
                panelMode = panelMode,
                statusLabel = spaceStatusLabel,
                onToggle = ::togglePanel,
                onClose = ::closePanel,
            )
        }

        Spacer(Modifier.height(6.dp))

        // 2. Clip / Snip / AI replace the keys at the same height, so the keyboard never resizes.
        val panelArea = Modifier.height(KeyHeight * 4 + KeyRowGap * 3)
        val fullPanel = panelMode == ImePanelMode.CLIPBOARD ||
            panelMode == ImePanelMode.SNIPPETS ||
            (panelMode == ImePanelMode.AI && !reprompting)
        if (fullPanel) {
            when (panelMode) {
                ImePanelMode.CLIPBOARD -> ClipboardPanel(clips, panelArea) { clip ->
                    onCommitText(clip.text)
                    closePanel()
                }
                ImePanelMode.SNIPPETS -> SnippetsPanel(snippets, panelArea) { snip ->
                    onCommitText(snip.content())
                    closePanel()
                }
                else -> AiPanelContent(
                    loading = aiLoading,
                    error = aiError,
                    diffSession = aiDiffSession,
                    modifier = panelArea,
                    onRunAction = ::runAiTransform,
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
                    bgColor = if (shifted) LocalGlassTint.current.color.copy(alpha = 0.22f) else GlassColors.KeyActionBg,
                    onClick = { shifted = !shifted },
                ) {
                    KeyIcon(
                        PhosphorIcons.Regular.ArrowFatUp,
                        "Shift",
                        tint = if (shifted) LocalGlassTint.current.color else GlassColors.TextPrimary.copy(alpha = 0.86f),
                    )
                }

                LetterKeys(QWERTY_ROWS[2], this)

                BackspaceSelectKey(
                    modifier = Modifier.weight(1.45f).height(KeyHeight),
                    enableWordSelect = !isInternalTypingActive(),
                    onTap = ::handleBackspaceTap,
                    onBeginSelect = {
                        spaceStatusLabel = "SELECT"
                        onBeginWordSelection()
                    },
                    onUpdateSelect = onUpdateWordSelection,
                    onEndSelect = {
                        spaceStatusLabel = null
                        onEndWordSelection()
                    },
                )
            }
            Spacer(Modifier.height(KeyRowGap))

            // Row 4 (123, Comma, 2-Mode Spacebar, SwiftKey Dot, Enter)
            KeyRow {
                SimpleKeyCap(
                    label = "123",
                    modifier = Modifier.weight(1.45f).height(KeyHeight),
                    bgColor = GlassColors.KeyActionBg,
                    textColor = GlassColors.TextMuted,
                    fontSize = 13,
                    onClick = { numpadMode = true },
                )
                SimpleKeyCap(
                    label = ",",
                    modifier = Modifier.weight(0.9f).height(KeyHeight),
                    bgColor = GlassColors.KeyActionBg,
                    onClick = { handleKeyInput(",") },
                )
                SpacebarGestureKey(
                    label = when {
                        spaceStatusLabel != null -> spaceStatusLabel!!
                        panelMode == ImePanelMode.CAST -> "CAST"
                        panelMode == ImePanelMode.AI && aiDiffSession?.repromptMode == true -> "RE-PROMPT"
                        else -> "GLASSCAST"
                    },
                    enableCursorGestures = !isInternalTypingActive(),
                    modifier = Modifier.weight(4.25f).height(KeyHeight),
                    onTap = { handleKeyInput(" ") },
                    onMoveCursorBy = onMoveCursorBy,
                    onBeginSelect = {
                        spaceStatusLabel = "SELECT"
                        onBeginWordSelection()
                    },
                    onUpdateSelect = onUpdateWordSelection,
                    onEndGesture = {
                        spaceStatusLabel = null
                        onEndWordSelection()
                    },
                    onCursorModeActive = { active ->
                        spaceStatusLabel = if (active) "CURSOR" else null
                    },
                )
                val dotSpec = remember { KeyGestureMap.specFor(".", false) }
                GestureKeyCap(
                    spec = dotSpec,
                    modifier = Modifier.weight(0.95f).height(KeyHeight),
                    bgColor = GlassColors.KeyActionBg,
                    onCommit = ::handleKeyInput,
                    onOverlayChange = { keyOverlay = it },
                )
                EnterKey(Modifier.weight(1.55f).height(KeyHeight), onClick = ::handleEnter)
            }
        }
    }
}
