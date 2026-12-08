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
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.lerp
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

/** Solid backdrop (keys have no fill, so nothing behind may show through) with a faint hairline on top. */
/** Key size while the Cast / re-prompt strip is showing: 4 rows + strip = normal key area. */
private val CompactRowGap = 6.dp
private val CompactKeyHeight = (KeyAreaHeight - InputStripHeight - CompactRowGap - CompactRowGap * 3) / 4

private val KeyboardBackdrop = Brush.verticalGradient(listOf(GlassColors.KeyboardBgTop.copy(alpha = 1f), GlassColors.KeyboardBg.copy(alpha = 1f)))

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

    fun selectTab(mode: ImePanelMode) {
        if (mode == panelMode) return
        if (panelMode == ImePanelMode.CAST) castQuery = ""
        if (panelMode == ImePanelMode.AI) {
            aiDiffSession = null
            aiError = null
        }
        panelMode = mode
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

    var hostOrigin by remember { mutableStateOf(Offset.Zero) }
    Box(Modifier.fillMaxWidth().onGloballyPositioned { hostOrigin = it.boundsInRoot().topLeft }) {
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

        // 1. Tabs: fixed row, Type in the middle.
        val reprompting = panelMode == ImePanelMode.AI && aiDiffSession?.repromptMode == true
        KeyboardTabs(current = panelMode, onSelect = ::selectTab)

        // Cast and the AI re-prompt need the keys: a strip slides in under the tabs and the keys
        // shrink by the same amount, so the keyboard's total height never changes.
        val stripMode = when {
            panelMode == ImePanelMode.CAST -> ImePanelMode.CAST
            reprompting -> ImePanelMode.AI
            else -> ImePanelMode.NONE
        }
        var lastStripMode by remember { mutableStateOf(ImePanelMode.NONE) }
        if (stripMode != ImePanelMode.NONE) lastStripMode = stripMode
        val stripProgress by animateFloatAsState(
            targetValue = if (stripMode != ImePanelMode.NONE) 1f else 0f,
            animationSpec = tween(220),
            label = "Input strip",
        )
        val keyMetrics = KeyMetrics(
            height = lerp(NormalKeyMetrics.height, CompactKeyHeight, stripProgress),
            rowGap = lerp(NormalKeyMetrics.rowGap, CompactRowGap, stripProgress),
        )
        Spacer(Modifier.height(6.dp))
        if (stripProgress > 0f) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height((InputStripHeight + CompactRowGap) * stripProgress)
                    .clipToBounds()
                    .graphicsLayer { alpha = stripProgress },
            ) {
                when (lastStripMode) {
                    ImePanelMode.CAST -> CastStrip(
                        query = castQuery,
                        results = castResults,
                        onResult = ::handleCastResult,
                    )
                    else -> RepromptStrip(
                        input = aiDiffSession?.repromptInput.orEmpty(),
                        loading = aiLoading,
                        onBack = { closeTopLayer() },
                        onSend = ::runReprompt,
                    )
                }
            }
        }

        CompositionLocalProvider(LocalKeyMetrics provides keyMetrics) {
        // 2. Clip / Snip / AI replace the keys at the same height, so the keyboard never resizes.
        val panelArea = Modifier.height(KeyAreaHeight)
        val fullPanel = panelMode == ImePanelMode.CLIPBOARD ||
            panelMode == ImePanelMode.SNIPPETS ||
            (panelMode == ImePanelMode.AI && !reprompting)
        AnimatedContent(
            targetState = if (fullPanel) panelMode else ImePanelMode.NONE,
            transitionSpec = { fadeIn(tween(160)) togetherWith fadeOut(tween(110)) },
            label = "Keyboard body",
        ) { body ->
        Column(Modifier.fillMaxWidth()) {
        if (body != ImePanelMode.NONE) {
            when (body) {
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
                    bgColor = KeyIdle,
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
                    bgColor = KeyIdle,
                    textColor = GlassColors.TextMuted,
                    fontSize = 13,
                    onClick = { numpadMode = true },
                )
                SimpleKeyCap(
                    label = ",",
                    modifier = Modifier.weight(0.9f).height(KeyHeight),
                    bgColor = KeyIdle,
                    onClick = { handleKeyInput(",") },
                )
                SpacebarGestureKey(
                    label = when {
                        spaceStatusLabel != null -> spaceStatusLabel!!
                        panelMode == ImePanelMode.CAST -> "CAST"
                        panelMode == ImePanelMode.AI && aiDiffSession?.repromptMode == true -> "RE-PROMPT"
                        else -> ""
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
    }
        // Hold / drag picker floats over the keys, next to the finger.
        keyOverlay?.let { KeyOverlayBubble(it, hostOrigin, Modifier.matchParentSize()) }
    }
}
