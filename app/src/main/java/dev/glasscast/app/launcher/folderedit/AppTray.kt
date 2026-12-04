package dev.glasscast.app.launcher.folderedit

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import com.adamglin.PhosphorIcons
import com.adamglin.phosphoricons.Regular
import com.adamglin.phosphoricons.regular.MagnifyingGlass
import dev.glasscast.app.core.LaunchableApp
import dev.glasscast.app.launcher.gestures.longPressDragInRoot
import dev.glasscast.app.ui.theme.GlassColors
import dev.glasscast.app.ui.theme.GlassShapes
import dev.glasscast.app.ui.theme.LauncherAppIcon
import dev.glasscast.app.ui.theme.LocalGlassTint
import dev.glasscast.app.ui.theme.Motion
import dev.glasscast.app.ui.theme.UnderlineField
import dev.glasscast.app.ui.theme.tintWash
import kotlin.math.abs

/** Shared by the Apps, Modules and pending trays so toggling between them never changes height. */
internal val TrayRowHeight = 80.dp

/** Search field plus the quiet `Apps · Modules` toggle. Typing always returns the tray to Apps. */
@Composable
internal fun TrayHeader(state: FolderEditState, showModules: Boolean, modifier: Modifier = Modifier) {
    val mode = state.effectiveTrayMode
    Row(
        modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(
            PhosphorIcons.Regular.MagnifyingGlass,
            contentDescription = null,
            tint = GlassColors.TextSubtle,
            modifier = Modifier.size(16.dp),
        )
        UnderlineField(
            value = state.query,
            onValueChange = {
                state.query = it
                state.trayMode = TrayMode.Apps
            },
            placeholder = "Search apps",
            textStyle = TextStyle(color = GlassColors.TextPrimary, fontSize = 14.sp),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            modifier = Modifier
                .weight(1f)
                .focusRequester(state.searchFocus),
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            ToggleText("Apps", mode == TrayMode.Apps) { state.trayMode = TrayMode.Apps }
            AnimatedVisibility(
                visible = showModules,
                enter = fadeIn(Motion.FadeIn) + expandHorizontally(Motion.SettleSize),
                exit = fadeOut(Motion.FadeOut) + shrinkHorizontally(Motion.SettleSize),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("·", color = GlassColors.TextSubtle, fontSize = 13.sp)
                    ToggleText("Modules", mode == TrayMode.Modules) { state.trayMode = TrayMode.Modules }
                }
            }
        }
    }
}

@Composable
private fun ToggleText(label: String, selected: Boolean, onClick: () -> Unit) {
    val tint = LocalGlassTint.current.color
    val progress by animateFloatAsState(if (selected) 1f else 0f, Motion.Snappy, label = "trayToggle")
    Text(
        label,
        color = lerp(GlassColors.TextMuted, tint, progress),
        fontSize = 13.sp,
        fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
        maxLines = 1,
        modifier = Modifier
            .clip(GlassShapes.Pill)
            .selectable(selected = selected, role = Role.Tab, onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 9.dp)
            .drawBehind {
                if (progress <= 0f) return@drawBehind
                val width = size.width * progress
                val y = size.height + 3.dp.toPx()
                drawLine(
                    color = tint.copy(alpha = progress),
                    start = Offset((size.width - width) / 2f, y),
                    end = Offset((size.width + width) / 2f, y),
                    strokeWidth = 1.5.dp.toPx(),
                )
            },
    )
}

internal fun filterTrayApps(apps: List<LaunchableApp>, query: String): List<LaunchableApp> {
    val q = query.trim()
    if (q.isEmpty()) return apps
    return apps
        .filter { it.label.contains(q, ignoreCase = true) || it.packageName.contains(q, ignoreCase = true) }
        .sortedWith(
            compareBy<LaunchableApp>(
                {
                    when {
                        it.label.equals(q, ignoreCase = true) -> 0
                        it.label.startsWith(q, ignoreCase = true) -> 1
                        it.label.contains(q, ignoreCase = true) -> 2
                        else -> 3
                    }
                },
                { it.label.lowercase() },
            ),
        )
}

/** Scrollable row of every app plus a quick A–Z letter scrubber underneath when not searching. */
@Composable
internal fun AppTray(
    apps: List<LaunchableApp>,
    query: String,
    iconFor: (LaunchableApp) -> ImageVector,
    drag: FolderDragState,
    handlers: FolderDragHandlers,
    onTap: (LaunchableApp) -> Unit,
    modifier: Modifier = Modifier,
) {
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    LaunchedEffect(query) { listState.scrollToItem(0) }
    val filtered = remember(apps, query) { filterTrayApps(apps, query) }
    val letterIndex = remember(filtered, query) {
        if (query.isNotBlank()) emptyList() else buildLetterIndex(filtered)
    }
    val visibleLetter by remember(filtered) {
        derivedStateOf {
            filtered.getOrNull(listState.firstVisibleItemIndex)?.label?.let(::appInitialLetter)
        }
    }
    var scrubbedLetter by remember { mutableStateOf<Char?>(null) }

    Column(modifier.fillMaxWidth()) {
        Box(Modifier.fillMaxWidth().height(TrayRowHeight), contentAlignment = Alignment.Center) {
            if (filtered.isEmpty()) {
                Text("No apps match", color = GlassColors.TextSubtle, fontSize = 12.sp)
            }
            LazyRow(
                state = listState,
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                contentPadding = PaddingValues(horizontal = 2.dp),
            ) {
                items(filtered, key = { it.packageName }) { app ->
                    val isDragged = (drag.payload as? FolderDragPayload.TrayApp)?.packageName == app.packageName
                    Column(
                        Modifier
                            .width(60.dp)
                            .clip(GlassShapes.Tile)
                            .clickable(onClickLabel = "Add ${app.label}") { onTap(app) }
                            .trayDrag(app.packageName, handlers)
                            .graphicsLayer { alpha = if (isDragged) 0.35f else 1f }
                            .padding(vertical = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        LauncherAppIcon(bitmap = app.icon, fallback = iconFor(app), modifier = Modifier.size(48.dp))
                        Spacer(Modifier.height(4.dp))
                        Text(
                            app.label,
                            color = GlassColors.TextMuted,
                            fontSize = 10.sp,
                            lineHeight = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
                        )
                    }
                }
            }
        }
        if (letterIndex.size > 1) {
            LetterScrubber(
                letters = letterIndex,
                activeLetter = scrubbedLetter ?: visibleLetter,
                scrubbing = scrubbedLetter != null,
                onScrub = { letter, index ->
                    scrubbedLetter = letter
                    scope.launch { listState.scrollToItem(index) }
                },
                onScrubEnd = { scrubbedLetter = null },
            )
        }
    }
}

private fun appInitialLetter(label: String): Char {
    val ch = label.trimStart().firstOrNull()?.uppercaseChar() ?: return '#'
    return if (ch in 'A'..'Z') ch else '#'
}

private fun buildLetterIndex(apps: List<LaunchableApp>): List<Pair<Char, Int>> {
    val seen = LinkedHashMap<Char, Int>()
    apps.forEachIndexed { idx, app ->
        val letter = appInitialLetter(app.label)
        if (letter !in seen) seen[letter] = idx
    }
    return seen.entries.map { it.key to it.value }
}

/** Tactile horizontal A–Z scrubber directly under the app tray for instant thumb-jumping without the keyboard. */
@Composable
private fun LetterScrubber(
    letters: List<Pair<Char, Int>>,
    activeLetter: Char?,
    scrubbing: Boolean,
    onScrub: (Char, Int) -> Unit,
    onScrubEnd: () -> Unit,
) {
    val tint = LocalGlassTint.current.color
    val haptic = LocalHapticFeedback.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(26.dp)
            .padding(horizontal = 4.dp)
            .pointerInput(letters) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    var lastIdx = -1
                    fun dispatch(x: Float) {
                        val width = size.width.coerceAtLeast(1)
                        val idx = ((x / width) * letters.size).toInt().coerceIn(0, letters.lastIndex)
                        if (idx != lastIdx) {
                            lastIdx = idx
                            val (ch, appIdx) = letters[idx]
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onScrub(ch, appIdx)
                        }
                    }
                    dispatch(down.position.x)
                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) break
                            change.consume()
                            dispatch(change.position.x)
                        }
                    } finally {
                        onScrubEnd()
                    }
                }
            },
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        letters.forEach { (ch, _) ->
            val selected = ch == activeLetter
            Text(
                text = ch.toString(),
                color = when {
                    selected && scrubbing -> tint
                    selected -> tint.copy(alpha = 0.85f)
                    else -> GlassColors.TextSubtle.copy(alpha = 0.72f)
                },
                fontSize = if (selected && scrubbing) 12.sp else 10.sp,
                lineHeight = 12.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                textAlign = TextAlign.Center,
            )
        }
    }
}

/** Sideways swipes stay with the row's scrolling; a hold or an upward pull starts a drag. */
private fun Modifier.trayDrag(packageName: String, handlers: FolderDragHandlers): Modifier =
    longPressDragInRoot(
        key = packageName,
        startEarly = { it.y < 0f && -it.y > abs(it.x) },
        onStart = { position, lifted -> handlers.onStart(FolderDragPayload.TrayApp(packageName), position, lifted) },
        onMove = handlers.onMove,
        onEnd = handlers.onEnd,
        onCancel = handlers.onCancel,
    )

/** Stand-in for the tray while an app dropped from Search waits for a direction. */
@Composable
internal fun PendingAppTray(
    app: LaunchableApp,
    iconFor: (LaunchableApp) -> ImageVector,
    drag: FolderDragState,
    handlers: FolderDragHandlers,
    modifier: Modifier = Modifier,
) {
    val lift = remember { Animatable(1f) }
    LaunchedEffect(Unit) { lift.animateTo(1.08f, Motion.Lift) }
    val isDragged = drag.payload?.packageName == app.packageName
    Row(
        modifier
            .fillMaxWidth()
            .height(TrayRowHeight),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally),
    ) {
        Box(
            Modifier
                .graphicsLayer {
                    scaleX = lift.value
                    scaleY = lift.value
                    alpha = if (isDragged) 0.35f else 1f
                }
                .tintWash(GlassShapes.Tile)
                .trayDrag(app.packageName, handlers)
                .padding(6.dp),
        ) {
            LauncherAppIcon(bitmap = app.icon, fallback = iconFor(app), modifier = Modifier.size(48.dp), label = app.label)
        }
        Column {
            Text(app.label, color = GlassColors.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1)
            Text("Tap a direction to place it", color = GlassColors.TextMuted, fontSize = 12.sp, maxLines = 1)
        }
    }
}
