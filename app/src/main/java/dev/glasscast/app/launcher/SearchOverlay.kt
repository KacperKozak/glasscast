package dev.glasscast.app.launcher

import android.graphics.Rect
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect as ComposeRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.adamglin.PhosphorIcons
import com.adamglin.phosphoricons.Regular
import com.adamglin.phosphoricons.regular.ArrowRight
import com.adamglin.phosphoricons.regular.Calculator
import com.adamglin.phosphoricons.regular.ClipboardText
import com.adamglin.phosphoricons.regular.Folder
import com.adamglin.phosphoricons.regular.Gear
import com.adamglin.phosphoricons.regular.Globe
import com.adamglin.phosphoricons.regular.Keyboard
import com.adamglin.phosphoricons.regular.Lightning
import com.adamglin.phosphoricons.regular.MagnifyingGlass
import com.adamglin.phosphoricons.regular.SquaresFour
import com.adamglin.phosphoricons.regular.X
import dev.chrisbanes.haze.HazeState
import dev.glasscast.app.core.CastResult
import dev.glasscast.app.core.LaunchableApp
import dev.glasscast.app.core.icons.GestureSlot
import dev.glasscast.app.core.icons.GridPreset
import dev.glasscast.app.ui.theme.GlassChip
import dev.glasscast.app.ui.theme.GlassColors
import dev.glasscast.app.ui.theme.hairline
import dev.glasscast.app.ui.theme.quietFill
import dev.glasscast.app.ui.theme.GlassIconBadge
import dev.glasscast.app.ui.theme.GlassIconButton
import dev.glasscast.app.ui.theme.GlassShapes
import dev.glasscast.app.ui.theme.LauncherAppIcon
import dev.glasscast.app.ui.theme.LocalGlassTint
import dev.glasscast.app.ui.theme.searchGlass
import dev.glasscast.app.ui.theme.tintWash
import dev.glasscast.app.ui.toAndroidRect
import kotlin.math.roundToInt

@Composable
internal fun SearchOverlay(
    query: String,
    onQueryChange: (String) -> Unit,
    results: List<CastResult>,
    onExecute: (CastResult, Rect?) -> Unit,
    iconFor: (LaunchableApp) -> ImageVector,
    hasIconOverride: (LaunchableApp) -> Boolean,
    listState: LazyListState,
    onResultListBounds: (ComposeRect) -> Unit,
    gridPreset: GridPreset,
    slots: List<GestureSlot>,
    appsByPackage: Map<String, LaunchableApp>,
    slotIconFor: (GestureSlot) -> ImageVector?,
    onAppOptions: (LaunchableApp) -> Unit,
    onStartAppDrag: () -> Unit,
    onAppDragChanged: (Boolean) -> Unit,
    onDropApp: (LaunchableApp, Int) -> Unit,
    onClose: () -> Unit,
    active: Boolean,
    hazeState: HazeState,
    apps: List<LaunchableApp>,
    allAppsOpen: Boolean,
    onAllAppsOpenChange: (Boolean) -> Unit,
    allAppsListState: LazyListState,
    onScrubberBounds: (ComposeRect?) -> Unit,
    contentTranslationY: Dp = 0.dp,
    modifier: Modifier = Modifier,
) {
    val showAllApps = allAppsOpen && query.isEmpty()
    val showHint = query.isEmpty() && results.isEmpty() && !showAllApps
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(active, showAllApps) {
        if (active && !showAllApps) {
            focusRequester.requestFocus()
            keyboard?.show()
        }
    }

    val dismiss = rememberUpdatedState(onClose)
    val haptic = LocalHapticFeedback.current
    var draggedApp by remember { mutableStateOf<LaunchableApp?>(null) }
    var ghostRoot by remember { mutableStateOf(Offset.Zero) }
    var overlayOrigin by remember { mutableStateOf(Offset.Zero) }
    val dropBounds = remember { mutableMapOf<Int, ComposeRect>() }
    var hovered by remember { mutableStateOf<Int?>(null) }

    fun hitTest(): Int? = dropBounds.entries.firstOrNull { ghostRoot in it.value }?.key
    fun finishDrag(commit: Boolean) {
        val app = draggedApp
        val target = hitTest()
        draggedApp = null
        onAppDragChanged(false)
        hovered = null
        dropBounds.clear()
        if (commit && app != null && target != null) onDropApp(app, target)
    }

    val appRow: @Composable (CastResult, Boolean) -> Unit = { result, highlighted ->
        val app = (result as? CastResult.AppMatch)?.app
        ResultRow(
            result = result,
            appIcon = app?.let(iconFor),
            appBitmap = app?.takeUnless(hasIconOverride)?.icon,
            highlighted = highlighted,
            onClick = { bounds -> onExecute(result, bounds) },
            onLongClick = app?.let { { onAppOptions(it) } },
            onDrag = app?.let { matchedApp ->
                { pointer ->
                    if (draggedApp == null) {
                        onStartAppDrag()
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        draggedApp = matchedApp
                        onAppDragChanged(true)
                    }
                    ghostRoot = pointer
                }
            },
            onDragFinished = ::finishDrag,
        )
    }

    Box(
        modifier.fillMaxSize().searchGlass(hazeState)
            .onGloballyPositioned { overlayOrigin = it.positionInRoot() },
    ) {
        Column(
            Modifier.fillMaxSize()
                .graphicsLayer { translationY = contentTranslationY.toPx() }
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 18.dp),
        ) {
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                Box(
                    Modifier
                        .matchParentSize()
                        .pointerInput(Unit) { detectTapGestures(onTap = { dismiss.value() }) },
                )
                if (showAllApps) {
                    AllAppsList(
                        apps = apps,
                        listState = allAppsListState,
                        appRow = { app -> appRow(CastResult.AppMatch(app, 0), false) },
                        onScrubberBounds = onScrubberBounds,
                        modifier = Modifier
                            .padding(top = 12.dp)
                            .onGloballyPositioned { onResultListBounds(it.boundsInRoot()) },
                    )
                } else LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = maxHeight * 0.79f)
                        .align(Alignment.BottomCenter)
                        .onGloballyPositioned { onResultListBounds(it.boundsInRoot()) }
                        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                        .drawWithContent {
                            drawContent()
                            if (listState.canScrollForward) {
                                val fadeHeight = 24.dp.toPx().coerceAtMost(size.height)
                                drawRect(
                                    brush = Brush.verticalGradient(
                                        listOf(Color.Transparent, Color.Black),
                                        endY = fadeHeight,
                                    ),
                                    size = Size(size.width, fadeHeight),
                                    blendMode = BlendMode.DstIn,
                                )
                            }
                        },
                    state = listState,
                    reverseLayout = true,
                    contentPadding = PaddingValues(vertical = 6.dp),
                ) {
                    if (showHint) {
                        item {
                            Text(
                                "Apps, settings, math (25*4), clips",
                                color = GlassColors.TextSubtle,
                                fontSize = 12.sp,
                                modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                    itemsIndexed(results) { index, result ->
                        appRow(result, index == 0 && query.isNotBlank())
                    }
                }
            }

            Spacer(Modifier.height(8.dp))
            GlassChip(
                label = "All apps",
                onClick = { onAllAppsOpenChange(!showAllApps) },
                selected = showAllApps,
                leading = PhosphorIcons.Regular.SquaresFour,
                compact = true,
                modifier = Modifier.padding(bottom = 8.dp),
            )
            GlassSearchField(
                query = query,
                onQueryChange = {
                    if (it.isNotEmpty() && allAppsOpen) onAllAppsOpenChange(false)
                    onQueryChange(it)
                },
                placeholder = "Search apps, settings, >commands…",
                label = "Search apps and commands",
                modifier = Modifier.padding(bottom = 10.dp),
                textModifier = Modifier.focusRequester(focusRequester),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                keyboardActions = KeyboardActions(onGo = { results.firstOrNull()?.let { onExecute(it, null) } }),
                onClose = onClose,
            )
        }

        draggedApp?.let { app ->
            fun updateHover() {
                val target = hitTest()
                if (target != hovered) {
                    hovered = target
                    if (target != null) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                }
            }
            LaunchedEffect(ghostRoot) { updateHover() }
            FolderDropDock(
                gridPreset = gridPreset,
                slots = slots,
                appsByPackage = appsByPackage,
                slotIconFor = slotIconFor,
                iconFor = iconFor,
                hovered = hovered,
                onBounds = { index, bounds ->
                    dropBounds[index] = bounds
                    updateHover()
                },
                modifier = Modifier.align(Alignment.BottomCenter)
                    .navigationBarsPadding().imePadding()
                    .padding(horizontal = 18.dp, vertical = 10.dp),
            )
            Row(
                Modifier.offset {
                    val local = ghostRoot - overlayOrigin
                    IntOffset((local.x - 26.dp.toPx()).roundToInt(), (local.y - 22.dp.toPx()).roundToInt())
                }.background(GlassColors.GlassBase, GlassShapes.Pill)
                    .tintWash(GlassShapes.Pill)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                LauncherAppIcon(
                    app.takeUnless(hasIconOverride)?.icon,
                    iconFor(app),
                    Modifier.size(16.dp),
                    tint = LocalGlassTint.current.color,
                )
                Text(
                    app.label, color = GlassColors.TextPrimary, fontSize = 12.sp,
                    modifier = Modifier.widthIn(max = 160.dp), maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun FolderDropDock(
    gridPreset: GridPreset,
    slots: List<GestureSlot>,
    appsByPackage: Map<String, LaunchableApp>,
    slotIconFor: (GestureSlot) -> ImageVector?,
    iconFor: (LaunchableApp) -> ImageVector,
    hovered: Int?,
    onBounds: (Int, ComposeRect) -> Unit,
    modifier: Modifier,
) {
    Column(
        modifier.fillMaxWidth()
            .background(GlassColors.GlassBase.copy(alpha = 0.96f), GlassShapes.Card)
            .hairline(GlassShapes.Card, 0.09f)
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text("Drop into a folder", color = GlassColors.TextMuted, fontSize = 12.sp, modifier = Modifier.padding(start = 4.dp))
        repeat(gridPreset.rows) { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                repeat(gridPreset.columns) { column ->
                    val index = row * gridPreset.columns + column
                    val slot = slots.getOrNull(index) ?: GestureSlot(index)
                    val icon = if (slot.isEmpty) null else slotIconFor(slot)
                        ?: slot.primaryPackage?.let(appsByPackage::get)?.let(iconFor)
                        ?: PhosphorIcons.Regular.Folder
                    Box(
                        Modifier.weight(1f).height(42.dp)
                            .onGloballyPositioned { onBounds(index, it.boundsInRoot()) }
                            .then(
                                if (hovered == index) Modifier.tintWash(GlassShapes.Tile)
                                else Modifier.quietFill(GlassShapes.Tile, 0.05f).hairline(GlassShapes.Tile, 0.10f),
                            )
                            .semantics { contentDescription = "Folder #${index + 1}" },
                        contentAlignment = Alignment.Center,
                    ) {
                        val color = if (hovered == index) LocalGlassTint.current.color else GlassColors.TextMuted
                        if (icon == null) Text("·", color = color, fontSize = 20.sp)
                        else Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(19.dp))
                    }
                }
            }
        }
    }
}

@Composable
internal fun GlassSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    placeholder: String,
    label: String,
    modifier: Modifier = Modifier,
    textModifier: Modifier = Modifier,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    onClose: (() -> Unit)? = null,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(GlassShapes.Pill)
            .quietFill(GlassShapes.Pill, 0.05f)
            .hairline(GlassShapes.Pill, 0.12f)
            .heightIn(min = 52.dp)
            .padding(start = 18.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            PhosphorIcons.Regular.MagnifyingGlass,
            contentDescription = null,
            tint = LocalGlassTint.current.color,
            modifier = Modifier.size(19.dp),
        )
        Spacer(Modifier.width(12.dp))
        BasicTextField(
            value = query,
            onValueChange = onQueryChange,
            singleLine = true,
            textStyle = TextStyle(color = GlassColors.TextPrimary, fontSize = 15.sp),
            cursorBrush = SolidColor(LocalGlassTint.current.color),
            keyboardOptions = keyboardOptions,
            keyboardActions = keyboardActions,
            modifier = textModifier.weight(1f).semantics { contentDescription = label },
            decorationBox = { innerField ->
                Box(Modifier.fillMaxWidth().padding(vertical = 13.dp)) {
                    if (query.isEmpty()) {
                        Text(
                            placeholder,
                            color = GlassColors.TextSubtle,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Light,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    innerField()
                }
            },
        )
        if (query.isNotEmpty() || onClose != null) {
            val clearing = query.isNotEmpty()
            GlassIconButton(
                icon = PhosphorIcons.Regular.X,
                contentDescription = if (clearing) "Clear search" else "Close search",
                onClick = { if (clearing) onQueryChange("") else onClose?.invoke() },
                size = 38.dp,
                iconSize = 15.dp,
            )
        } else {
            Spacer(Modifier.width(12.dp))
        }
    }
}

@Composable
private fun ResultRow(
    result: CastResult,
    appIcon: ImageVector?,
    appBitmap: ImageBitmap?,
    highlighted: Boolean,
    onClick: (Rect?) -> Unit,
    onLongClick: (() -> Unit)?,
    onDrag: ((Offset) -> Unit)?,
    onDragFinished: (Boolean) -> Unit,
) {
    var coordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val longClick by rememberUpdatedState(onLongClick)
    val drag by rememberUpdatedState(onDrag)
    val dragFinished by rememberUpdatedState(onDragFinished)
    val app = (result as? CastResult.AppMatch)?.app
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 1.dp)
            .then(
                if (highlighted) Modifier.tintWash(GlassShapes.Card, 0.7f)
                else Modifier.clip(GlassShapes.Card),
            )
            .onGloballyPositioned { coordinates = it }
            .clickable {
                val bounds = coordinates?.takeIf { it.isAttached }?.boundsInWindow()?.toAndroidRect()
                onClick(bounds)
            }
            .then(
                if (app == null) Modifier else Modifier
                    .semantics {
                        onLongClick(label = "App options") {
                            longClick?.invoke()
                            true
                        }
                    }
                    .pointerInput(app.packageName, app.activityName) {
                        var moved = false
                        try {
                            detectDragGesturesAfterLongPress(
                                onDrag = { change, amount ->
                                    if (amount != Offset.Zero) moved = true
                                    if (moved) coordinates?.takeIf { it.isAttached }?.let {
                                        drag?.invoke(it.localToRoot(change.position))
                                    }
                                },
                                onDragEnd = {
                                    if (moved) dragFinished(true) else longClick?.invoke()
                                    moved = false
                                },
                                onDragCancel = {
                                    if (moved) dragFinished(false)
                                    moved = false
                                },
                            )
                        } finally {
                            if (moved) dragFinished(false)
                        }
                    },
            )
            .heightIn(min = 54.dp)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val (icon, tint) = when (result) {
            is CastResult.Calculation -> PhosphorIcons.Regular.Calculator to LocalGlassTint.current.color
            is CastResult.AppMatch -> checkNotNull(appIcon) to GlassColors.TextPrimary
            is CastResult.SnippetMatch -> PhosphorIcons.Regular.Lightning to LocalGlassTint.current.color
            is CastResult.ClipboardMatch -> PhosphorIcons.Regular.ClipboardText to LocalGlassTint.current.color
            is CastResult.SystemAction ->
                (if (result.id.startsWith("ime")) PhosphorIcons.Regular.Keyboard else PhosphorIcons.Regular.Gear) to LocalGlassTint.current.color
            is CastResult.WebSearch -> PhosphorIcons.Regular.Globe to GlassColors.TextMuted
        }
        if (appBitmap != null) {
            LauncherAppIcon(appBitmap, icon, Modifier.size(36.dp))
        } else {
            GlassIconBadge(icon, tint)
        }
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            when (result) {
                is CastResult.Calculation -> {
                    Text(
                        text = "= ${result.answer}",
                        color = LocalGlassTint.current.color,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Medium,
                        fontFamily = FontFamily.Monospace,
                    )
                    ResultSubtitle("${result.expression}  ·  Tap to copy")
                }
                is CastResult.AppMatch -> ResultTitle(result.app.label)
                is CastResult.SnippetMatch -> {
                    ResultTitle(result.snippet.title)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        ResultSubtitle(result.snippet.keyword)
                        Icon(
                            imageVector = PhosphorIcons.Regular.ArrowRight,
                            contentDescription = null,
                            tint = GlassColors.TextMuted,
                            modifier = Modifier.size(11.dp),
                        )
                        ResultSubtitle(result.preview)
                    }
                }
                is CastResult.ClipboardMatch -> {
                    ResultTitle(result.item.text, maxLines = 2)
                    ResultSubtitle("Clipboard")
                }
                is CastResult.SystemAction -> {
                    ResultTitle(result.title)
                    ResultSubtitle(result.subtitle)
                }
                is CastResult.WebSearch -> ResultTitle("Search ${result.engine} for \"${result.query}\"")
            }
        }
    }
}

@Composable
private fun ResultTitle(text: String, maxLines: Int = 1) {
    Text(
        text = text,
        color = GlassColors.TextPrimary,
        fontSize = 15.sp,
        fontWeight = FontWeight.Normal,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
private fun ResultSubtitle(text: String) {
    Text(
        text = text,
        color = GlassColors.TextMuted,
        fontSize = 12.sp,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}
