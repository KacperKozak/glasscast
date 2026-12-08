package dev.glasscast.app.ime

import androidx.compose.ui.geometry.Offset
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.rememberUpdatedState
import android.os.SystemClock
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.adamglin.PhosphorIcons
import com.adamglin.phosphoricons.Regular
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Spacer
import com.adamglin.phosphoricons.regular.ArrowDown
import com.adamglin.phosphoricons.regular.ArrowUp
import com.adamglin.phosphoricons.regular.ArrowLeft
import com.adamglin.phosphoricons.regular.ArrowRight
import com.adamglin.phosphoricons.regular.ArrowElbowDownLeft
import com.adamglin.phosphoricons.regular.Backspace
import dev.glasscast.app.ui.theme.GlassColors
import dev.glasscast.app.ui.theme.LocalGlassTint
import dev.glasscast.app.ui.theme.GlassShapes
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

internal val KeyGap: Dp = 5.dp

internal data class KeyOverlayState(
    val title: String,
    val options: List<String>,
    val selectedIndex: Int,
    /** Pressed key bounds in root coordinates; the bubble floats right above it. */
    val anchor: Rect = Rect.Zero,
    /** Gboard-style letter preview shown while a key is pressed (no options to pick). */
    val preview: Boolean = false,
)

/** Idle key fill: none. Keys are bare labels; only the spacebar keeps a faint bar. */
internal val KeyIdle: Color = Color.Transparent
internal val SpaceIdle: Color = Color(0x0FFFFFFF)

/** Hold before a key's popup opens. Fast typists rest a finger ~100-180ms; shorter turns letters into symbols. */
private const val HOLD_POPUP_MS = 220L

/**
 * Minimal keycap: no fill, rim or gloss at rest, just a soft rounded highlight while pressed.
 * Draw-only, so pointer coordinates (and swipe thresholds) are never affected.
 */
@Composable
internal fun Modifier.keyCap(pressed: Boolean, fill: Color): Modifier {
    val press by animateFloatAsState(
        targetValue = if (pressed) 1f else 0f,
        animationSpec = tween(if (pressed) 40 else 180),
        label = "Key press",
    )
    val feedback = LocalKeyFeedback.current
    LaunchedEffect(pressed) { if (pressed) feedback?.key() }
    return this
        .clip(GlassShapes.Key)
        .background(lerp(fill, GlassColors.KeyPressed, press))
}

@Composable
private fun KeyHint(text: String, modifier: Modifier) {
    Text(
        text = text,
        color = GlassColors.TextSubtle,
        fontSize = 10.sp,
        lineHeight = 11.sp,
        maxLines = 1,
        modifier = modifier,
    )
}

@Composable
internal fun KeyLabel(text: String, fontSize: TextUnit = 22.sp, color: Color = GlassColors.TextPrimary) {
    Text(
        text = text,
        color = color,
        fontSize = fontSize,
        fontWeight = FontWeight.Light,
        maxLines = 1,
    )
}

@Composable
internal fun KeyIcon(
    icon: ImageVector,
    contentDescription: String?,
    tint: Color = GlassColors.TextPrimary.copy(alpha = 0.86f),
) {
    Icon(icon, contentDescription, tint = tint, modifier = Modifier.size(20.dp))
}

/** Plain tap key with the shared floating keycap press feedback. */
@Composable
internal fun SimpleKeyCap(
    label: String,
    modifier: Modifier = Modifier,
    bgColor: Color = KeyIdle,
    textColor: Color = GlassColors.TextPrimary,
    fontSize: Int = 22,
    onClick: () -> Unit,
) {
    ActionKey(modifier = modifier, bgColor = bgColor, onClick = onClick) {
        KeyLabel(label, fontSize.sp, textColor)
    }
}

@Composable
internal fun ActionKey(
    modifier: Modifier = Modifier,
    bgColor: Color = KeyIdle,
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    Box(
        modifier = modifier
            .keyCap(pressed, bgColor)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

/** Accent-tinted glass Enter key. */
@Composable
internal fun EnterKey(modifier: Modifier = Modifier, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    Box(
        modifier = modifier
            .keyCap(pressed, KeyIdle)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        KeyIcon(PhosphorIcons.Regular.ArrowElbowDownLeft, "Enter", tint = LocalGlassTint.current.color)
    }
}

@Composable
internal fun KeyRow(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(KeyGap), content = content)
}

/**
 * 3x3 Numpad layout flanked by quick math & punctuation symbols.
 */
@Composable
internal fun NumpadSection(
    onKey: (String) -> Unit,
    onBackspaceTap: () -> Unit,
    onEnter: () -> Unit,
    onSwitchToAbc: () -> Unit,
) {
    @Composable
    fun RowScope.Symbol(label: String, weight: Float = 0.95f) = SimpleKeyCap(
        label,
        Modifier.weight(weight).height(KeyHeight),
        bgColor = KeyIdle,
        textColor = GlassColors.TextPrimary.copy(alpha = 0.8f),
        onClick = { onKey(label) },
    )

    @Composable
    fun RowScope.Digit(label: String, weight: Float = 1.2f) =
        SimpleKeyCap(label, Modifier.weight(weight).height(KeyHeight), fontSize = 22, onClick = { onKey(label) })

    Column(verticalArrangement = Arrangement.spacedBy(KeyRowGap)) {
        // Row 1: @  #  |  1 2 3  |  +
        KeyRow { Symbol("@"); Symbol("#"); Digit("1"); Digit("2"); Digit("3"); Symbol("+", 1.0f) }
        // Row 2: (  )  |  4 5 6  |  -
        KeyRow { Symbol("("); Symbol(")"); Digit("4"); Digit("5"); Digit("6"); Symbol("-", 1.0f) }
        // Row 3: !  ?  |  7 8 9  |  *
        KeyRow { Symbol("!"); Symbol("?"); Digit("7"); Digit("8"); Digit("9"); Symbol("*", 1.0f) }
        // Row 4: ABC  /  |  .  0  ⌫  |  Enter
        KeyRow {
            SimpleKeyCap(
                "ABC",
                Modifier.weight(1.1f).height(KeyHeight),
                bgColor = KeyIdle,
                textColor = GlassColors.TextMuted,
                fontSize = 13,
                onClick = onSwitchToAbc,
            )
            Symbol("/", 0.8f)
            Symbol(".", 1.0f)
            Digit("0", 1.4f)
            ActionKey(modifier = Modifier.weight(1.1f).height(KeyHeight), onClick = onBackspaceTap) {
                KeyIcon(PhosphorIcons.Regular.Backspace, "Backspace")
            }
            EnterKey(Modifier.weight(1.1f).height(KeyHeight), onClick = onEnter)
        }
    }
}

/**
 * Multi-direction gesture key with:
 * - Instant tap -> base
 * - Quick flick Up -> uppercase, Left/Right -> Polish diacritic (or !/? on '.'), Down -> primary symbol
 * - 150ms Hold OR deep drag (>56dp) -> floating overlay strip where sliding left/right selects extra symbols
 */
@Composable
internal fun GestureKeyCap(
    spec: KeyGestureSpec,
    modifier: Modifier = Modifier,
    bgColor: Color = KeyIdle,
    onCommit: (String) -> Unit,
    onOverlayChange: (KeyOverlayState?) -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val keyFeedback = LocalKeyFeedback.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    var pressed by remember { mutableStateOf(false) }
    var bounds by remember { mutableStateOf(Rect.Zero) }

    val quickThresholdPx = with(density) { 22.dp.toPx() }
    val deepThresholdPx = with(density) { 56.dp.toPx() }
    val optionStepPx = with(density) { 30.dp.toPx() }

    Box(
        modifier = modifier
            .keyCap(pressed, bgColor)
            .onGloballyPositioned { bounds = it.boundsInRoot() }
            .pointerInput(spec) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    pressed = true
                    onOverlayChange(KeyOverlayState(spec.base, listOf(spec.base), 0, bounds, preview = true))
                    var totalDx = 0f
                    var totalDy = 0f
                    var overlayOptions: List<String>? = null
                    var selectedIdx = 0
                    var holdTriggered = false
                    // What a quick flick would type right now (same rule as on release).
                    fun flickOutput(): String = when {
                        abs(totalDy) >= quickThresholdPx && abs(totalDy) >= abs(totalDx) ->
                            if (totalDy < 0) spec.up ?: spec.base else spec.down ?: spec.base
                        abs(totalDx) >= quickThresholdPx ->
                            if (totalDx < 0) spec.left ?: spec.base else spec.right ?: spec.base
                        else -> spec.base
                    }
                    var previewShown = spec.base

                    val holdJob = scope.launch {
                        delay(HOLD_POPUP_MS)
                        if (pressed && overlayOptions == null && abs(totalDx) < quickThresholdPx && abs(totalDy) < quickThresholdPx) {
                            val opts = spec.holdPopup.ifEmpty {
                                listOfNotNull(spec.left, spec.right, spec.down, spec.up).distinct()
                            }
                            if (opts.isNotEmpty()) {
                                holdTriggered = true
                                overlayOptions = opts
                                selectedIdx = 0
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onOverlayChange(KeyOverlayState(spec.base, opts, 0, bounds))
                            }
                        }
                    }

                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) break

                        val delta = change.position - change.previousPosition
                        totalDx += delta.x
                        totalDy += delta.y

                        // Deep drag down unlocks extendedDown symbol strip
                        if (overlayOptions == null && totalDy >= deepThresholdPx && spec.extendedDown.isNotEmpty()) {
                            holdJob.cancel()
                            overlayOptions = spec.extendedDown
                            selectedIdx = 0
                            keyFeedback?.step()
                            onOverlayChange(KeyOverlayState(spec.base, spec.extendedDown, 0, bounds))
                        }

                        val opts = overlayOptions
                        if (opts == null) {
                            // The bubble shows what the flick will type (". ← !  → ?"), not just the key.
                            val flick = flickOutput()
                            if (flick != previewShown) {
                                previewShown = flick
                                onOverlayChange(KeyOverlayState(flick, listOf(flick), 0, bounds, preview = true))
                            }
                        }
                        if (opts != null && opts.isNotEmpty()) {
                            val offsetSteps = (totalDx / optionStepPx).toInt()
                            val newIdx = offsetSteps.coerceIn(0, opts.lastIndex)
                            if (newIdx != selectedIdx) {
                                selectedIdx = newIdx
                                keyFeedback?.step()
                                onOverlayChange(
                                    KeyOverlayState(
                                        spec.base,
                                        opts,
                                        newIdx,
                                        bounds,
                                    ),
                                )
                            }
                        }
                    }

                    holdJob.cancel()
                    pressed = false
                    onOverlayChange(null)

                    val opts = overlayOptions
                    val output = when {
                        opts != null && opts.isNotEmpty() -> opts[selectedIdx.coerceIn(0, opts.lastIndex)]
                        else -> flickOutput()
                    }
                    onCommit(output)
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        // Swipe-down symbol top-right, Polish letter (left/right swipe) top-left. '.' shows its !? flicks.
        val symbolHint = if (spec.base == ".") spec.hint else spec.down
        val letterHint = if (spec.base == ".") null else spec.hint
        if (symbolHint != null) KeyHint(symbolHint, Modifier.align(Alignment.TopEnd).padding(end = 5.dp, top = 3.dp))
        if (letterHint != null) KeyHint(letterHint, Modifier.align(Alignment.TopStart).padding(start = 5.dp, top = 3.dp))
        KeyLabel(spec.base)
    }
}

/**
 * Backspace key:
 * - Tap -> normal delete (1 char or active selection)
 * - Drag left -> highlights word by word; release deletes the highlighted words.
 *   Drag back to the start before releasing to cancel.
 */
@Composable
internal fun BackspaceSelectKey(
    modifier: Modifier = Modifier,
    enableWordSelect: Boolean,
    onTap: () -> Unit,
    onBeginSelect: () -> Boolean,
    onUpdateSelect: (Int) -> Unit,
    onEndSelect: (delete: Boolean) -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val keyFeedback = LocalKeyFeedback.current
    val density = LocalDensity.current
    var pressed by remember { mutableStateOf(false) }

    val dragThresholdPx = with(density) { 18.dp.toPx() }
    val wordStepPx = with(density) { 28.dp.toPx() }

    Box(
        modifier = modifier
            .keyCap(pressed, KeyIdle)
            .pointerInput(enableWordSelect) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    pressed = true
                    var totalDx = 0f
                    var selecting = false
                    var lastWordSteps = 0

                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) break
                        totalDx += (change.position.x - change.previousPosition.x)

                        if (enableWordSelect && !selecting && totalDx <= -dragThresholdPx) {
                            selecting = onBeginSelect()
                        }
                        if (selecting) {
                            val words = (totalDx / wordStepPx).toInt().coerceAtMost(0)
                            if (words != lastWordSteps) {
                                lastWordSteps = words
                                keyFeedback?.step()
                                onUpdateSelect(words)
                            }
                        }
                    }

                    pressed = false
                    if (selecting) {
                        onEndSelect(lastWordSteps != 0)
                    } else {
                        onTap()
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        KeyIcon(PhosphorIcons.Regular.Backspace, "Backspace")
    }
}

/**
 * 2-mode Spacebar:
 * - Tap -> inserts space
 * - Immediate horizontal swipe -> moves cursor smoothly
 * - Hold 250ms then swipe -> snapped word-by-word selection
 */
internal fun arrowIcon(c: Char): ImageVector? = when (c) {
    '→' -> PhosphorIcons.Regular.ArrowRight
    '←' -> PhosphorIcons.Regular.ArrowLeft
    '↑' -> PhosphorIcons.Regular.ArrowUp
    '↓' -> PhosphorIcons.Regular.ArrowDown
    else -> null
}

@Composable
internal fun SpacebarGestureKey(
    label: String,
    enableCursorGestures: Boolean,
    modifier: Modifier = Modifier,
    loading: Boolean = false,
    onTap: () -> Unit,
    onMoveCursorBy: (Int) -> Unit,
    onBeginSelect: () -> Boolean,
    onUpdateSelect: (Int) -> Unit,
    onEndGesture: () -> Unit,
    onCursorModeActive: (Boolean) -> Unit,
    onUndoTapForSelect: () -> Unit = {},
    onLadderStart: (anchorInRoot: Offset) -> Int = { 0 },
    /** Returns the rung actually reached (the list may be shorter than the finger travel). */
    onLadderStep: (Int) -> Int = { it },
    onLadderEnd: (apply: Boolean) -> Unit = {},
    /** A drag right is starting at the end of the text: true when predicted words can be taken (aim mode). */
    onAcceptBegin: () -> Boolean = { false },
    /** Aim mode: finger offset since it began; true when the aimed block changed. */
    onAim: (offset: Offset) -> Boolean = { false },
) {
    val haptic = LocalHapticFeedback.current
    val keyFeedback = LocalKeyFeedback.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    var pressed by remember { mutableStateOf(false) }
    var keyOrigin by remember { mutableStateOf(Offset.Zero) }
    var lastTapUp by remember { mutableLongStateOf(-1_000_000L) }
    val ladderStart by rememberUpdatedState(onLadderStart)
    val ladderStep by rememberUpdatedState(onLadderStep)
    val ladderEnd by rememberUpdatedState(onLadderEnd)
    val undoTap by rememberUpdatedState(onUndoTapForSelect)
    val acceptBegin by rememberUpdatedState(onAcceptBegin)
    val aim by rememberUpdatedState(onAim)

    val dragThresholdPx = with(density) { 14.dp.toPx() }
    val charStepPx = with(density) { 12.dp.toPx() }
    val wordStepPx = with(density) { 28.dp.toPx() }
    val deadPx = with(density) { RungDeadZone.toPx() }
    val pitchPx = with(density) { RungPitch.toPx() }
    // Leaving a horizontal cursor / select drag for the ladder needs a clearer upward move.
    val upFromDragPx = with(density) { 30.dp.toPx() }

    Box(
        modifier = modifier
            .onGloballyPositioned { keyOrigin = it.boundsInRoot().topLeft }
            .keyCap(pressed, SpaceIdle)
            .pointerInput(enableCursorGestures) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    pressed = true
                    // Tap, then tap-and-drag: select words from the cursor (the first tap's space is undone).
                    val secondTap = enableCursorGestures && down.uptimeMillis - lastTapUp < 300
                    var totalDx = 0f
                    var totalDy = 0f
                    var cursorMode = false
                    var selectionMode = false
                    var ladderMode = false
                    var ladderRefused = false
                    var ladderRungs = 0
                    var ladderAnchorY = 0f
                    var ladderStepNow = 0
                    var cursorAccum = 0f
                    var aimMode = false
                    var aimAnchor = Offset.Zero
                    var lastWordSteps = 0

                    val holdJob = scope.launch {
                        delay(250)
                        if (enableCursorGestures && pressed && !cursorMode && !ladderMode && abs(totalDx) < dragThresholdPx) {
                            if (secondTap) undoTap()
                            if (onBeginSelect()) {
                                selectionMode = true
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            }
                        }
                    }

                    fun tryLadder(pos: Offset, anchorShift: Float): Boolean {
                        if (ladderRefused) return false
                        val anchor = keyOrigin + Offset(pos.x, pos.y + anchorShift)
                        val rungs = ladderStart(anchor)
                        if (rungs <= 0) {
                            ladderRefused = true
                            return false
                        }
                        holdJob.cancel()
                        ladderMode = true
                        ladderRungs = rungs
                        ladderAnchorY = pos.y + anchorShift
                        return true
                    }

                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) break
                        val dx = change.position.x - change.previousPosition.x
                        totalDx += dx
                        totalDy += change.position.y - change.previousPosition.y

                        if (aimMode) {
                            // Taking predicted words: the finger points at a block in the panel.
                            if (aim(change.position - aimAnchor)) keyFeedback?.step()
                            continue
                        }
                        if (enableCursorGestures && !ladderMode) {
                            val idle = !selectionMode && !cursorMode
                            if (idle && -totalDy >= deadPx && -totalDy > abs(totalDx)) {
                                // Flick up from rest: the anchor is the touch-down point.
                                tryLadder(change.position, down.position.y - change.position.y)
                            } else if (!idle && -totalDy >= upFromDragPx) {
                                if (selectionMode) onEndGesture() else onCursorModeActive(false)
                                if (tryLadder(change.position, deadPx)) {
                                    selectionMode = false
                                    cursorMode = false
                                } else if (cursorMode) {
                                    onCursorModeActive(true)
                                }
                            }
                        }

                        if (ladderMode) {
                            val rise = ladderAnchorY - change.position.y
                            val step = if (rise < deadPx) 0 else (((rise - deadPx) / pitchPx).toInt() + 1).coerceAtMost(MAX_RUNGS)
                            // Rows can still arrive (AI) while the finger is up there; the controller says how far it got.
                            val reached = ladderStep(step)
                            if (reached != ladderStepNow) {
                                ladderStepNow = reached
                                keyFeedback?.step()
                            }
                            continue
                        }

                        if (enableCursorGestures && !selectionMode && !cursorMode && abs(totalDx) >= dragThresholdPx) {
                            holdJob.cancel()
                            if (secondTap) {
                                undoTap()
                                if (onBeginSelect()) {
                                    selectionMode = true
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                }
                            }
                            if (!selectionMode) {
                                cursorMode = true
                                onCursorModeActive(true)
                                if (totalDx > 0 && acceptBegin()) {
                                    aimMode = true
                                    aimAnchor = change.position
                                    keyFeedback?.step()
                                    continue
                                }
                            }
                        }

                        if (cursorMode) {
                            cursorAccum += dx
                            val steps = (cursorAccum / charStepPx).toInt()
                            if (steps != 0) {
                                cursorAccum -= steps * charStepPx
                                onMoveCursorBy(steps)
                            }
                        } else if (selectionMode) {
                            val words = (totalDx / wordStepPx).toInt()
                            if (words != lastWordSteps) {
                                lastWordSteps = words
                                keyFeedback?.step()
                                onUpdateSelect(words)
                            }
                        }
                    }

                    holdJob.cancel()
                    pressed = false
                    when {
                        ladderMode -> {
                            if (ladderStepNow > 0) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            ladderEnd(ladderStepNow > 0)
                        }
                        selectionMode -> onEndGesture()
                        cursorMode -> onCursorModeActive(false)
                        else -> {
                            onTap()
                            lastTapUp = if (secondTap) -1_000_000L else SystemClock.uptimeMillis()
                        }
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        // A leading arrow glyph ("→ jak to") is drawn as a Phosphor icon.
        val glyph = label.firstOrNull()?.let(::arrowIcon)?.takeIf { label.getOrNull(1) == ' ' }
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (glyph != null) {
                Icon(glyph, contentDescription = null, tint = GlassColors.TextSubtle, modifier = Modifier.size(13.dp))
                Spacer(Modifier.width(5.dp))
            }
            Text(
                text = if (glyph != null) label.drop(2) else label,
                color = GlassColors.TextSubtle,
                fontSize = 11.sp,
                letterSpacing = 1.2.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (loading) LoadingSweep(Modifier.align(Alignment.BottomCenter))
    }
}

/** Thin glow sliding along the bottom of the spacebar while AI is thinking. */
@Composable
internal fun LoadingSweep(modifier: Modifier) {
    val tint = LocalGlassTint.current.color
    val t by rememberInfiniteTransition(label = "sweep").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing)),
        label = "sweep",
    )
    Canvas(modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 5.dp).height(2.dp)) {
        val seg = size.width * 0.3f
        val x = -seg + (size.width + seg) * t
        drawRect(
            brush = Brush.horizontalGradient(
                listOf(Color.Transparent, tint.copy(alpha = 0.9f), Color.Transparent),
                startX = x,
                endX = x + seg,
            ),
            topLeft = Offset(x.coerceAtLeast(0f), 0f),
            size = Size((x + seg).coerceAtMost(size.width) - x.coerceAtLeast(0f), size.height),
        )
    }
}
