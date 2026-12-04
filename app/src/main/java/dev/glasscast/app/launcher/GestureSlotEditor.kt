package dev.glasscast.app.launcher

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.ViewConfiguration
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.adamglin.PhosphorIcons
import com.adamglin.phosphoricons.Regular
import com.adamglin.phosphoricons.regular.ArrowDown
import com.adamglin.phosphoricons.regular.ArrowLeft
import com.adamglin.phosphoricons.regular.ArrowRight
import com.adamglin.phosphoricons.regular.ArrowUp
import com.adamglin.phosphoricons.regular.CalendarBlank
import com.adamglin.phosphoricons.regular.ClipboardText
import com.adamglin.phosphoricons.regular.Folder
import com.adamglin.phosphoricons.regular.HandTap
import com.adamglin.phosphoricons.regular.MagnifyingGlass
import com.adamglin.phosphoricons.regular.Users
import com.adamglin.phosphoricons.regular.X
import dev.chrisbanes.haze.HazeState
import dev.glasscast.app.core.LaunchableApp
import dev.glasscast.app.core.icons.GestureSlot
import dev.glasscast.app.core.icons.PhosphorCatalog
import dev.glasscast.app.core.icons.PhosphorIcon
import dev.glasscast.app.core.icons.SlotDirection
import dev.glasscast.app.core.icons.SpecialDirectionType
import dev.glasscast.app.ui.theme.GlassChip
import dev.glasscast.app.ui.theme.GlassColors
import dev.glasscast.app.ui.theme.GlassIconButton
import dev.glasscast.app.ui.theme.GlassShapes
import dev.glasscast.app.ui.theme.glassSurface
import dev.glasscast.app.ui.theme.tintedGlass
import kotlin.math.abs
import kotlin.math.roundToInt

private data class DragPayload(
    val packageName: String,
    val label: String,
    val icon: ImageVector,
    val bitmap: ImageBitmap? = null,
    val fromDirection: SlotDirection? = null,
    val pointerRoot: Offset = Offset.Zero,
)

private enum class EditorTrayMode { APPS, SPECIAL, ICON }

internal fun specialDirectionIcon(type: SpecialDirectionType): ImageVector = when (type) {
    SpecialDirectionType.FAVORITE_CONTACTS -> PhosphorIcons.Regular.Users
    SpecialDirectionType.UPCOMING_EVENTS -> PhosphorIcons.Regular.CalendarBlank
    SpecialDirectionType.RECENT_CLIPBOARD -> PhosphorIcons.Regular.ClipboardText
}

private fun directionIcon(direction: SlotDirection): ImageVector = when (direction) {
    SlotDirection.LEFT -> PhosphorIcons.Regular.ArrowLeft
    SlotDirection.RIGHT -> PhosphorIcons.Regular.ArrowRight
    SlotDirection.UP -> PhosphorIcons.Regular.ArrowUp
    SlotDirection.DOWN -> PhosphorIcons.Regular.ArrowDown
    SlotDirection.CENTER -> PhosphorIcons.Regular.HandTap
}

@Composable
internal fun GestureSlotEditor(
    slot: GestureSlot,
    apps: List<LaunchableApp>,
    appsByPackage: Map<String, LaunchableApp>,
    iconFor: (LaunchableApp) -> ImageVector,
    slotIcon: ImageVector?,
    hazeState: HazeState,
    pendingApp: LaunchableApp? = null,
    onAssignApp: (SlotDirection, String) -> Unit,
    onAssignSpecial: (SlotDirection, SpecialDirectionType) -> Unit,
    onMoveApp: (SlotDirection, String, SlotDirection) -> Unit,
    onRemoveApp: (SlotDirection, String) -> Unit,
    onClearDirection: (SlotDirection) -> Unit,
    onSetSlotIcon: (String?) -> Unit,
    onClearSlot: () -> Unit,
    onDismiss: () -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current

    var selectedDir by remember { mutableStateOf(SlotDirection.CENTER) }
    var trayMode by remember { mutableStateOf(EditorTrayMode.APPS) }
    var searchQuery by remember { mutableStateOf("") }
    var dragging by remember { mutableStateOf<DragPayload?>(null) }
    var hoveredDir by remember { mutableStateOf<SlotDirection?>(null) }
    var modalRootOrigin by remember { mutableStateOf(Offset.Zero) }
    val dropRects = remember { mutableStateMapOf<SlotDirection, Rect>() }

    val filteredApps = remember(apps, pendingApp, searchQuery) {
        val q = searchQuery.trim()
        val tray = if (pendingApp == null) apps else listOf(pendingApp) + apps.filter {
            it.packageName != pendingApp.packageName
        }
        if (q.isEmpty()) {
            tray
        } else {
            tray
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
    }

    val filteredIcons = remember(searchQuery, trayMode) {
        if (trayMode == EditorTrayMode.ICON) PhosphorCatalog.search(searchQuery) else emptyList()
    }

    fun canPlace(direction: SlotDirection, packageName: String): Boolean {
        val chain = slot.appsFor(direction)
        return direction == SlotDirection.CENTER || packageName in chain || chain.size < direction.maxApps
    }

    fun moveDrag(rootPointer: Offset) {
        val active = dragging ?: return
        dragging = active.copy(pointerRoot = rootPointer)
        val hit = dropRects.entries.firstOrNull {
            it.key != active.fromDirection && it.value.contains(rootPointer) && canPlace(it.key, active.packageName)
        }?.key
        if (hit != hoveredDir) {
            hoveredDir = hit
            if (hit != null) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }

    fun cancelDrag() {
        dragging = null
        hoveredDir = null
    }

    fun assign(direction: SlotDirection, packageName: String) {
        if (!canPlace(direction, packageName)) return
        onAssignApp(direction, packageName)
        if (packageName == pendingApp?.packageName) onDismiss()
    }

    fun finishDrag() {
        val active = dragging
        val target = hoveredDir
        cancelDrag()
        if (active == null || target == null || !canPlace(target, active.packageName)) return

        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        if (active.fromDirection != null) {
            onMoveApp(active.fromDirection, active.packageName, target)
        } else {
            assign(target, active.packageName)
        }
    }

    @Composable
    fun DropCell(direction: SlotDirection, modifier: Modifier) {
        val chain = slot.appsFor(direction).map { pkg ->
            val app = appsByPackage[pkg]
            DragPayload(
                packageName = pkg,
                label = app?.label ?: pkg,
                icon = app?.let(iconFor) ?: PhosphorIcons.Regular.Folder,
                bitmap = app?.icon,
                fromDirection = direction,
            )
        }
        WireframeDropCell(
            direction = direction,
            chain = chain,
            special = slot.specialFor(direction),
            isSelected = selectedDir == direction,
            isHovered = hoveredDir == direction,
            modifier = modifier.onGloballyPositioned { dropRects[direction] = it.boundsInRoot() },
            onTap = {
                selectedDir = direction
                if (direction == SlotDirection.CENTER && trayMode == EditorTrayMode.SPECIAL) {
                    trayMode = EditorTrayMode.APPS
                }
                if (pendingApp != null) assign(direction, pendingApp.packageName)
            },
            onRemove = { pkg -> onRemoveApp(direction, pkg) },
            onClearSpecial = { onClearDirection(direction) },
            onDragStart = { app, root ->
                dragging = app
                moveDrag(root)
            },
            onDragMove = ::moveDrag,
            onDragEnd = ::finishDrag,
            onDragCancel = ::cancelDrag,
        )
    }

    LauncherModal(onDismiss = onDismiss) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .onGloballyPositioned { modalRootOrigin = it.positionInRoot() },
        ) {
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp)
                    .launcherModalSurface("Folder wireframe editor", GlassShapes.Sheet, hazeState)
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // Header with clickable Folder Icon on the left
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        val iconPicking = trayMode == EditorTrayMode.ICON
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .then(
                                    if (iconPicking) Modifier.tintedGlass(GlassShapes.Tile, GlassColors.AccentSecondary)
                                    else Modifier.glassSurface(GlassShapes.Tile, GlassColors.Card),
                                )
                                .clickable {
                                    trayMode = if (iconPicking) EditorTrayMode.APPS else EditorTrayMode.ICON
                                    searchQuery = ""
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = slotIcon ?: PhosphorIcons.Regular.Folder,
                                contentDescription = "Change folder icon",
                                tint = if (iconPicking) GlassColors.AccentSecondary else GlassColors.TextPrimary,
                                modifier = Modifier.size(21.dp),
                            )
                        }
                        Column {
                            Text(
                                text = "Gesture Folder",
                                color = GlassColors.TextPrimary,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = if (pendingApp != null) {
                                    "Drag ${pendingApp.label} into a direction or tap to place"
                                } else {
                                    "Tap icon to change · drag or tap apps"
                                },
                                color = if (pendingApp != null) GlassColors.Accent else GlassColors.TextMuted,
                                fontSize = 12.sp,
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (!slot.isEmpty) {
                            GlassChip(
                                label = "Clear",
                                onClick = onClearSlot,
                                compact = true,
                                labelColor = GlassColors.TextMuted,
                            )
                        }
                        GlassIconButton(
                            icon = PhosphorIcons.Regular.X,
                            contentDescription = "Close",
                            onClick = onDismiss,
                            size = 34.dp,
                            iconSize = 16.dp,
                        )
                    }
                }

                // 5-Way Wireframe Cross
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    DropCell(SlotDirection.UP, Modifier.width(132.dp).height(64.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        DropCell(SlotDirection.LEFT, Modifier.weight(1f).height(68.dp))
                        DropCell(SlotDirection.CENTER, Modifier.weight(1.08f).height(74.dp))
                        DropCell(SlotDirection.RIGHT, Modifier.weight(1f).height(68.dp))
                    }
                    DropCell(SlotDirection.DOWN, Modifier.width(132.dp).height(64.dp))
                }

                // Mode Switch: Apps vs Special Direction Takeover (Folder Icon is toggled via top-left icon)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    GlassChip(
                        label = "Apps · ${selectedDir.label}",
                        leading = directionIcon(selectedDir),
                        selected = trayMode == EditorTrayMode.APPS,
                        compact = true,
                        onClick = {
                            trayMode = EditorTrayMode.APPS
                            searchQuery = ""
                        },
                    )
                    val specialDir = if (selectedDir == SlotDirection.CENTER) SlotDirection.UP else selectedDir
                    GlassChip(
                        label = "Special · ${specialDir.label}",
                        leading = directionIcon(specialDir),
                        selected = trayMode == EditorTrayMode.SPECIAL,
                        accent = GlassColors.AccentSecondary,
                        compact = true,
                        onClick = {
                            if (selectedDir == SlotDirection.CENTER) selectedDir = SlotDirection.UP
                            trayMode = EditorTrayMode.SPECIAL
                            searchQuery = ""
                        },
                    )
                    if (trayMode == EditorTrayMode.ICON && slot.iconId != null) {
                        GlassChip(
                            label = "Auto",
                            compact = true,
                            onClick = { onSetSlotIcon(null) },
                        )
                    }
                }

                // Compact Search Input (shown for Apps and Folder Icon picker)
                if (trayMode != EditorTrayMode.SPECIAL) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .glassSurface(GlassShapes.Pill, GlassColors.Card)
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(PhosphorIcons.Regular.MagnifyingGlass, null, tint = GlassColors.TextMuted, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Box(Modifier.weight(1f)) {
                            if (searchQuery.isEmpty()) {
                                Text(
                                    text = if (trayMode == EditorTrayMode.ICON) "Search Phosphor icons…" else "Filter apps to drag or tap…",
                                    color = GlassColors.TextMuted,
                                    fontSize = 13.sp,
                                )
                            }
                            BasicTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                singleLine = true,
                                textStyle = TextStyle(color = GlassColors.TextPrimary, fontSize = 13.sp),
                                cursorBrush = SolidColor(GlassColors.Accent),
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }

                // Tray: Draggable Apps, Special Modules, OR Phosphor Icon Grid
                when (trayMode) {
                    EditorTrayMode.APPS -> {
                        LazyRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            contentPadding = PaddingValues(vertical = 2.dp),
                        ) {
                            items(filteredApps, key = { it.packageName }) { app ->
                                DraggableTrayAppTile(
                                    app = app,
                                    icon = iconFor(app),
                                    onTap = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        assign(selectedDir, app.packageName)
                                    },
                                    onDragStart = { root ->
                                        dragging = DragPayload(app.packageName, app.label, iconFor(app), app.icon)
                                        moveDrag(root)
                                    },
                                    onDragMove = ::moveDrag,
                                    onDragEnd = ::finishDrag,
                                    onDragCancel = ::cancelDrag,
                                )
                            }
                        }
                    }
                    EditorTrayMode.SPECIAL -> {
                        val targetDir = if (selectedDir == SlotDirection.CENTER) SlotDirection.UP else selectedDir
                        val activeSpecial = slot.specialFor(targetDir)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            SpecialDirectionType.entries.forEach { special ->
                                val chosen = activeSpecial == special
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .then(
                                            if (chosen) Modifier.tintedGlass(GlassShapes.Tile, GlassColors.AccentSecondary)
                                            else Modifier.glassSurface(GlassShapes.Tile, GlassColors.Card),
                                        )
                                        .clickable {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onAssignSpecial(targetDir, special)
                                        }
                                        .padding(horizontal = 8.dp, vertical = 12.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(5.dp),
                                ) {
                                    Icon(
                                        imageVector = specialDirectionIcon(special),
                                        contentDescription = special.label,
                                        tint = if (chosen) GlassColors.AccentSecondary else GlassColors.TextPrimary,
                                        modifier = Modifier.size(22.dp),
                                    )
                                    Text(
                                        text = special.label,
                                        color = GlassColors.TextPrimary,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                    )
                                    Text(
                                        text = special.subtitle,
                                        color = GlassColors.TextMuted,
                                        fontSize = 9.5.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        textAlign = TextAlign.Center,
                                    )
                                }
                            }
                        }
                    }
                    EditorTrayMode.ICON -> {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(6),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 156.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            items(filteredIcons, key = { it.id }) { icon: PhosphorIcon ->
                                val isChosen = slot.iconId == icon.id
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .then(
                                            if (isChosen) Modifier.tintedGlass(GlassShapes.Tile, GlassColors.AccentSecondary)
                                            else Modifier.glassSurface(GlassShapes.Tile, GlassColors.Card),
                                        )
                                        .clickable {
                                            onSetSlotIcon(icon.id)
                                            trayMode = EditorTrayMode.APPS
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = icon.vector,
                                        contentDescription = icon.label,
                                        tint = if (isChosen) GlassColors.AccentSecondary else GlassColors.TextPrimary,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Floating dragged ghost pill under finger
            dragging?.let { active ->
                val localOffset = active.pointerRoot - modalRootOrigin
                val halfW = with(density) { 46.dp.toPx() }
                val halfH = with(density) { 26.dp.toPx() }
                Row(
                    modifier = Modifier
                        .offset {
                            IntOffset(
                                (localOffset.x - halfW).roundToInt(),
                                (localOffset.y - halfH).roundToInt(),
                            )
                        }
                        .tintedGlass(GlassShapes.Pill, GlassColors.Accent, 1.1f)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    LauncherAppIcon(
                        bitmap = active.bitmap,
                        fallback = active.icon,
                        tint = GlassColors.Accent,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = active.label,
                        color = GlassColors.TextPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun WireframeDropCell(
    direction: SlotDirection,
    chain: List<DragPayload>,
    special: SpecialDirectionType?,
    isSelected: Boolean,
    isHovered: Boolean,
    modifier: Modifier,
    onTap: () -> Unit,
    onRemove: (String) -> Unit,
    onClearSpecial: () -> Unit,
    onDragStart: (DragPayload, Offset) -> Unit,
    onDragMove: (Offset) -> Unit,
    onDragEnd: () -> Unit,
    onDragCancel: () -> Unit,
) {
    val surface = when {
        isHovered -> Modifier.tintedGlass(GlassShapes.Tile, GlassColors.Accent, 1.15f)
        isSelected -> Modifier.tintedGlass(GlassShapes.Tile, GlassColors.AccentSecondary, 0.7f)
        else -> Modifier
            .glassSurface(GlassShapes.Tile, GlassColors.Card)
            .border(
                width = 1.dp,
                color = if (chain.isEmpty() && special == null) Color(0x24FFFFFF) else Color.Transparent,
                shape = GlassShapes.Tile,
            )
    }
    val tint = if (isHovered) GlassColors.Accent else GlassColors.TextPrimary
    val isCenter = direction == SlotDirection.CENTER
    val centerApp = chain.firstOrNull()?.takeIf { isCenter }

    Box(
        modifier = modifier
            .then(surface)
            .clickable(onClick = onTap)
            .padding(horizontal = 5.dp, vertical = 5.dp),
    ) {
        val badgeColor = if (isHovered) GlassColors.Accent else GlassColors.TextMuted
        Row(
            modifier = Modifier.align(Alignment.TopStart).padding(start = 3.dp, top = 1.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            if (isCenter) {
                Text(
                    text = "Tap",
                    color = badgeColor,
                    fontSize = 10.sp,
                )
            } else {
                Icon(
                    imageVector = directionIcon(direction),
                    contentDescription = direction.label,
                    tint = badgeColor,
                    modifier = Modifier.size(11.dp),
                )
                if (special == null && chain.isNotEmpty()) {
                    Text(
                        text = "${chain.size}/${direction.maxApps}",
                        color = badgeColor,
                        fontSize = 9.5.sp,
                    )
                }
            }
        }
        when {
            special != null -> {
                Column(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Icon(
                        imageVector = specialDirectionIcon(special),
                        contentDescription = special.label,
                        tint = GlassColors.AccentSecondary,
                        modifier = Modifier.size(19.dp),
                    )
                    Text(
                        text = special.label,
                        color = GlassColors.TextPrimary.copy(alpha = 0.92f),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                    )
                }
                RemoveAppButton(
                    label = special.label,
                    onRemove = onClearSpecial,
                    modifier = Modifier.align(Alignment.TopEnd).size(16.dp)
                        .clip(CircleShape).background(Color(0x33FFFFFF)),
                )
            }
            centerApp != null -> {
                Column(
                    modifier = Modifier.align(Alignment.Center)
                        .dragInRoot(
                            centerApp.packageName,
                            { onDragStart(centerApp, it) },
                            onDragMove,
                            onDragEnd,
                            onDragCancel,
                        ),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    LauncherAppIcon(
                        bitmap = centerApp.bitmap,
                        fallback = centerApp.icon,
                        label = centerApp.label,
                        tint = tint,
                        modifier = Modifier.size(24.dp),
                    )
                    Text(
                        text = centerApp.label,
                        color = GlassColors.TextPrimary.copy(alpha = 0.9f),
                        fontSize = 10.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                    )
                }
                RemoveAppButton(
                    label = centerApp.label,
                    onRemove = { onRemove(centerApp.packageName) },
                    modifier = Modifier.align(Alignment.TopEnd).size(16.dp)
                        .clip(CircleShape).background(Color(0x33FFFFFF)),
                )
            }
            chain.isNotEmpty() -> {
                Row(
                    modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(bottom = 1.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterHorizontally),
                ) {
                    chain.forEach { app ->
                        key(app.packageName) {
                            Column(
                                modifier = Modifier.weight(1f, fill = false).width(23.dp)
                                    .glassSurface(GlassShapes.Pill, GlassColors.Card)
                                    .dragInRoot(
                                        app.packageName,
                                        { onDragStart(app, it) },
                                        onDragMove,
                                        onDragEnd,
                                        onDragCancel,
                                    )
                                    .padding(top = 5.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                LauncherAppIcon(
                                    bitmap = app.bitmap,
                                    fallback = app.icon,
                                    label = app.label,
                                    tint = tint,
                                    modifier = Modifier.size(16.dp),
                                )
                                RemoveAppButton(
                                    label = app.label,
                                    onRemove = { onRemove(app.packageName) },
                                    modifier = Modifier.fillMaxWidth().height(16.dp),
                                )
                            }
                        }
                    }
                }
            }
            else -> Text(
                text = direction.label,
                color = GlassColors.TextMuted.copy(alpha = 0.65f),
                fontSize = 11.sp,
                modifier = Modifier.align(Alignment.Center),
            )
        }
    }
}

@Composable
private fun RemoveAppButton(label: String, modifier: Modifier, onRemove: () -> Unit) {
    val viewConfiguration = LocalViewConfiguration.current
    val compactTouchTarget = remember(viewConfiguration) {
        object : ViewConfiguration by viewConfiguration {
            // Keep each × from intercepting taps on the app icon or the drop cell.
            override val minimumTouchTargetSize = DpSize.Zero
        }
    }
    CompositionLocalProvider(LocalViewConfiguration provides compactTouchTarget) {
        Box(modifier.clickable(onClick = onRemove), contentAlignment = Alignment.Center) {
            Icon(PhosphorIcons.Regular.X, "Remove $label", tint = GlassColors.TextMuted, modifier = Modifier.size(10.dp))
        }
    }
}

@Composable
private fun DraggableTrayAppTile(
    app: LaunchableApp,
    icon: ImageVector,
    onTap: () -> Unit,
    onDragStart: (Offset) -> Unit,
    onDragMove: (Offset) -> Unit,
    onDragEnd: () -> Unit,
    onDragCancel: () -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    Column(
        modifier = Modifier
            .width(66.dp)
            .glassSurface(GlassShapes.Tile, GlassColors.Card)
            .clickable(onClick = onTap)
            .dragFromTrayInRoot(
                packageName = app.packageName,
                onStart = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onDragStart(it)
                },
                onMove = onDragMove,
                onEnd = onDragEnd,
                onCancel = onDragCancel,
            )
            .padding(horizontal = 6.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        LauncherAppIcon(
            bitmap = app.icon,
            fallback = icon,
            modifier = Modifier.size(24.dp),
            label = app.label,
        )
        Text(
            text = app.label,
            color = GlassColors.TextMuted,
            fontSize = 10.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}

/**
 * Lets horizontal swipes pass through to the parent [LazyRow] for smooth scrolling,
 * while dragging upward (toward the wireframe) or holding briefly (~220ms) starts drag-and-drop.
 */
@Composable
private fun Modifier.dragFromTrayInRoot(
    packageName: String,
    onStart: (Offset) -> Unit,
    onMove: (Offset) -> Unit,
    onEnd: () -> Unit,
    onCancel: () -> Unit,
): Modifier {
    var origin by remember { mutableStateOf(Offset.Zero) }
    val start by rememberUpdatedState(onStart)
    val move by rememberUpdatedState(onMove)
    val end by rememberUpdatedState(onEnd)
    val cancel by rememberUpdatedState(onCancel)

    return onGloballyPositioned { origin = it.positionInRoot() }
        .pointerInput(packageName) {
            val holdMs = 220L
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                val slop = viewConfiguration.touchSlop
                var dragging = false
                var remaining = holdMs
                try {
                    while (true) {
                        val event = if (!dragging) {
                            withTimeoutOrNull(remaining) { awaitPointerEvent() }
                        } else {
                            awaitPointerEvent()
                        }
                        if (event == null) {
                            // Held in place: start dragging from current tile position.
                            dragging = true
                            start(origin + down.position)
                            continue
                        }
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (change.isConsumed || event.changes.any { it.id != down.id && it.pressed }) {
                            if (dragging) cancel()
                            break
                        }
                        if (!change.pressed) {
                            if (dragging) {
                                dragging = false
                                change.consume()
                                end()
                            }
                            break
                        }
                        if (!dragging) {
                            val delta = change.position - down.position
                            remaining = (holdMs - (change.uptimeMillis - down.uptimeMillis)).coerceAtLeast(1L)
                            if (abs(delta.x) > slop && abs(delta.x) >= abs(delta.y)) {
                                // Horizontal gesture: yield cleanly to LazyRow scrolling.
                                break
                            }
                            if (delta.y < -slop && abs(delta.y) > abs(delta.x)) {
                                // Dragging upward toward the wireframe: claim and start drag-and-drop.
                                dragging = true
                                change.consume()
                                start(origin + change.position)
                            }
                        } else {
                            change.consume()
                            move(origin + change.position)
                        }
                    }
                } finally {
                    if (dragging) cancel()
                }
            }
        }
}

@Composable
private fun Modifier.dragInRoot(
    packageName: String,
    onStart: (Offset) -> Unit,
    onMove: (Offset) -> Unit,
    onEnd: () -> Unit,
    onCancel: () -> Unit,
): Modifier {
    var origin by remember { mutableStateOf(Offset.Zero) }
    val start by rememberUpdatedState(onStart)
    val move by rememberUpdatedState(onMove)
    val end by rememberUpdatedState(onEnd)
    val cancel by rememberUpdatedState(onCancel)

    return onGloballyPositioned { origin = it.positionInRoot() }
        .pointerInput(packageName) {
            detectDragGestures(
                onDragStart = { start(origin + it) },
                onDrag = { change, _ ->
                    change.consume()
                    move(origin + change.position)
                },
                onDragEnd = { end() },
                onDragCancel = { cancel() },
            )
        }
}
