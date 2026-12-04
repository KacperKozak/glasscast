package dev.glasscast.app.launcher.folderedit

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.adamglin.PhosphorIcons
import com.adamglin.phosphoricons.Regular
import com.adamglin.phosphoricons.regular.ArrowLeft
import com.adamglin.phosphoricons.regular.Folder
import com.adamglin.phosphoricons.regular.Trash
import com.adamglin.phosphoricons.regular.X
import dev.glasscast.app.core.LaunchableApp
import dev.glasscast.app.core.icons.GestureSlot
import dev.glasscast.app.core.icons.GestureSlotsStore
import dev.glasscast.app.core.icons.SlotDirection
import dev.glasscast.app.core.icons.SpecialDirectionType
import dev.glasscast.app.ui.theme.GhostIconButton
import dev.glasscast.app.ui.theme.GlassColors
import dev.glasscast.app.ui.theme.GlassShapes
import dev.glasscast.app.ui.theme.LocalGlassTint
import dev.glasscast.app.ui.theme.Motion
import kotlinx.coroutines.delay
import kotlin.math.sign

private const val ClearConfirmMillis = 3_000L
private const val UndoMillis = 4_000L

/**
 * Cardless inline folder editor shown above the live folder grid: direction compass, the selected
 * direction's chain strip, and an app / module tray. Tapping the folder icon swaps the body for
 * the Phosphor icon picker.
 */
@Composable
internal fun FolderEditor(
    slot: GestureSlot,
    apps: List<LaunchableApp>,
    appsByPackage: Map<String, LaunchableApp>,
    iconFor: (LaunchableApp) -> ImageVector,
    slotIcon: ImageVector?,
    pendingApp: LaunchableApp?,
    store: GestureSlotsStore,
    hasSpecialPermission: (SpecialDirectionType) -> Boolean,
    onRequestSpecialPermission: (SpecialDirectionType) -> Unit,
    onDismiss: () -> Unit,
    state: FolderEditState,
    modifier: Modifier = Modifier,
) {
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val drag = remember { FolderDragState() }
    var origin by remember { mutableStateOf(Offset.Zero) }

    // Innermost back target: leave the icon picker before leaving the editor.
    BackHandler(enabled = state.iconPickerOpen) { state.iconPickerOpen = false }

    // The store echoed our write (or we switched folders): drop the optimistic copy.
    LaunchedEffect(slot) { drag.optimistic = emptyMap() }
    LaunchedEffect(slot.index) { state.confirmingClear = false }
    LaunchedEffect(state.confirmingClear) {
        if (state.confirmingClear) {
            delay(ClearConfirmMillis)
            state.confirmingClear = false
        }
    }
    LaunchedEffect(state.undoEntry) {
        if (state.undoEntry != null) {
            delay(UndoMillis)
            state.undoEntry = null
        }
    }

    val bandPx = with(density) { 28.dp.toPx() }
    val flickVelocityPx = with(density) { 900.dp.toPx() }
    val flickTravelPx = with(density) { 24.dp.toPx() }
    val selected = state.selectedDirection

    fun chain(direction: SlotDirection) = drag.chainFor(slot, direction)

    fun canPlace(direction: SlotDirection, packageName: String): Boolean {
        val current = chain(direction)
        return direction == SlotDirection.CENTER || packageName in current || current.size < direction.maxApps
    }

    fun reject() {
        state.rejectShake()
        haptic.performHapticFeedback(HapticFeedbackType.Reject)
    }

    /** Puts [packageName] into [direction] at [index] (null = append). Rejects a full chain. */
    fun place(direction: SlotDirection, packageName: String, index: Int?) {
        if (!canPlace(direction, packageName)) {
            reject()
            return
        }
        val current = chain(direction)
        val at = index ?: current.size
        store.insertApp(slot.index, direction, packageName, at)
        drag.optimistic = drag.optimistic + (direction to GestureSlotsStore.inserted(current, direction, packageName, at))
        haptic.performHapticFeedback(HapticFeedbackType.Confirm)
        if (packageName == pendingApp?.packageName) onDismiss()
    }

    fun remove(direction: SlotDirection, packageName: String, index: Int) {
        store.removeApp(slot.index, direction, packageName)
        drag.optimistic = drag.optimistic + (direction to chain(direction).filterNot { it == packageName })
        state.undoEntry = UndoEntry(slot.index, direction, packageName, index)
        haptic.performHapticFeedback(HapticFeedbackType.GestureEnd)
    }

    fun reorder(direction: SlotDirection, from: Int, to: Int) {
        val current = chain(direction)
        if (direction == SlotDirection.CENTER || from == to || from !in current.indices || to !in current.indices) return
        store.reorderApp(slot.index, direction, from, to)
        drag.optimistic = drag.optimistic + (direction to GestureSlotsStore.reordered(current, from, to))
    }

    fun move(from: SlotDirection, packageName: String, to: SlotDirection) {
        val target = chain(to)
        store.moveApp(slot.index, from, packageName, to)
        drag.optimistic = drag.optimistic +
            (from to chain(from).filterNot { it == packageName }) +
            (to to GestureSlotsStore.inserted(target, to, packageName, target.size))
        haptic.performHapticFeedback(HapticFeedbackType.Confirm)
    }

    fun selectDirection(direction: SlotDirection) {
        if (direction != state.selectedDirection) haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
        state.selectedDirection = direction
        pendingApp?.let { place(direction, it.packageName, null) }
    }

    fun stripCount(): Int = if (slot.specialFor(selected) != null) 0 else chain(selected).size

    fun dragMove(position: Offset) {
        val payload = drag.payload ?: return
        val canInsert = payload is FolderDragPayload.TrayApp && canPlace(selected, payload.packageName)
        val changed = drag.move(position, stripCount(), bandPx, canInsert) { canPlace(it, payload.packageName) }
        if (changed && (drag.hoveredDirection != null || drag.hoveredInsertIndex != null || drag.overTrash)) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }

    fun dragEnd(velocity: Velocity, travel: Offset) {
        val payload = drag.payload ?: return
        val direction = drag.hoveredDirection
        val insertAt = drag.hoveredInsertIndex
        val overTrash = drag.overTrash
        val leftStrip = drag.leftStrip
        when (payload) {
            is FolderDragPayload.StripApp -> {
                val flicked = velocity.y > flickVelocityPx && travel.y > flickTravelPx
                when {
                    overTrash || (flicked && direction == null) ->
                        remove(payload.direction, payload.packageName, payload.index)
                    direction != null -> move(payload.direction, payload.packageName, direction)
                    !leftStrip && insertAt != null -> reorder(payload.direction, payload.index, insertAt)
                }
            }
            is FolderDragPayload.TrayApp -> when {
                direction != null -> place(direction, payload.packageName, null)
                insertAt != null -> place(selected, payload.packageName, insertAt)
            }
        }
        drag.clear()
    }

    val handlers = FolderDragHandlers(
        onStart = { payload, position, lifted ->
            if (lifted) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            drag.start(payload, position, lifted)
            dragMove(position)
        },
        onMove = ::dragMove,
        onEnd = ::dragEnd,
        onCancel = drag::clear,
    )
    val stripActions = ChainStripActions(
        onReorder = ::reorder,
        onRemove = ::remove,
        onUndo = { entry ->
            if (entry.slotIndex == slot.index) {
                val current = chain(entry.direction)
                store.insertApp(slot.index, entry.direction, entry.packageName, entry.index)
                drag.optimistic = drag.optimistic +
                    (entry.direction to GestureSlotsStore.inserted(current, entry.direction, entry.packageName, entry.index))
            }
            state.undoEntry = null
        },
        onClearDirection = { store.clearDirection(slot.index, it) },
        onRequestPermission = onRequestSpecialPermission,
        onAddApp = {
            state.trayMode = TrayMode.Apps
            state.searchFocus.requestFocus()
        },
    )

    Box(
        modifier
            .fillMaxWidth()
            .onGloballyPositioned { origin = it.positionInRoot() }
            // Swallow taps on the editor's empty space so they don't dismiss it.
            .pointerInput(Unit) { detectTapGestures(onTap = {}) }
            .semantics { paneTitle = "Folder ${slot.index + 1} editor" },
    ) {
        Column(
            Modifier.fillMaxWidth().animateContentSize(Motion.SettleSize),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FolderHeader(
                slot = slot,
                slotIcon = slotIcon,
                state = state,
                onAuto = {
                    store.setSlotIcon(slot.index, null)
                    state.iconPickerOpen = false
                },
                onClear = {
                    store.clearSlot(slot.index)
                    state.undoEntry = null
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                },
                onDismiss = onDismiss,
            )
            AnimatedContent(
                targetState = state.iconPickerOpen,
                transitionSpec = {
                    if (targetState) {
                        (fadeIn(Motion.FadeIn) + scaleIn(Motion.Settle, 0.96f, TransformOrigin(0f, 0f))) togetherWith
                            fadeOut(Motion.FadeOut)
                    } else {
                        fadeIn(Motion.FadeIn) togetherWith
                            (fadeOut(Motion.FadeOut) + scaleOut(Motion.FadeOut, 0.96f, TransformOrigin(0f, 0f)))
                    } using null
                },
                label = "folderEditorBody",
            ) { picker ->
                if (picker) {
                    FolderIconPicker(
                        selectedId = slot.iconId,
                        onPick = { id ->
                            store.setSlotIcon(slot.index, id)
                            haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                            state.iconPickerOpen = false
                        },
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SlotBody(
                            slot = slot,
                            state = state,
                            drag = drag,
                            appsByPackage = appsByPackage,
                            iconFor = iconFor,
                            hasSpecialPermission = hasSpecialPermission,
                            handlers = handlers,
                            stripActions = stripActions,
                            onSelectDirection = ::selectDirection,
                        )
                        TraySection(
                            slot = slot,
                            apps = apps,
                            pendingApp = pendingApp,
                            iconFor = iconFor,
                            state = state,
                            drag = drag,
                            handlers = handlers,
                            onTapApp = { app -> place(selected, app.packageName, null) },
                            onPickModule = { special ->
                                store.assignSpecial(slot.index, selected, special)
                                haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                                if (!hasSpecialPermission(special)) onRequestSpecialPermission(special)
                            },
                        )
                    }
                }
            }
        }
        DragGhost(drag, appsByPackage, iconFor, originInRoot = { origin })
    }
}

/** Compass + strip for the shown folder; slides sideways when another folder is picked in the grid. */
@Composable
private fun SlotBody(
    slot: GestureSlot,
    state: FolderEditState,
    drag: FolderDragState,
    appsByPackage: Map<String, LaunchableApp>,
    iconFor: (LaunchableApp) -> ImageVector,
    hasSpecialPermission: (SpecialDirectionType) -> Boolean,
    handlers: FolderDragHandlers,
    stripActions: ChainStripActions,
    onSelectDirection: (SlotDirection) -> Unit,
) {
    val slidePx = with(LocalDensity.current) { 24.dp.roundToPx() }
    AnimatedContent(
        targetState = slot,
        contentKey = { it.index },
        transitionSpec = {
            val step = (targetState.index - initialState.index).sign
            (slideInHorizontally(Motion.SettleOffset) { step * slidePx } + fadeIn(Motion.FadeIn)) togetherWith
                (slideOutHorizontally(Motion.SettleOffset) { -step * slidePx } + fadeOut(Motion.FadeOut)) using
                SizeTransform(clip = false)
        },
        label = "folderSlide",
    ) { shown ->
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            DirectionCompass(
                slot = shown,
                selected = state.selectedDirection,
                drag = drag,
                appsByPackage = appsByPackage,
                iconFor = iconFor,
                onSelect = onSelectDirection,
            )
            ChainStrip(
                slot = shown,
                direction = state.selectedDirection,
                state = state,
                drag = drag,
                appsByPackage = appsByPackage,
                iconFor = iconFor,
                hasSpecialPermission = hasSpecialPermission,
                handlers = handlers,
                actions = stripActions,
            )
        }
    }
}

/** Search + app/module tray; doubles as the trash zone while a strip app is dragged over it. */
@Composable
private fun TraySection(
    slot: GestureSlot,
    apps: List<LaunchableApp>,
    pendingApp: LaunchableApp?,
    iconFor: (LaunchableApp) -> ImageVector,
    state: FolderEditState,
    drag: FolderDragState,
    handlers: FolderDragHandlers,
    onTapApp: (LaunchableApp) -> Unit,
    onPickModule: (SpecialDirectionType) -> Unit,
) {
    val trayAlpha by animateFloatAsState(if (drag.overTrash) 0.3f else 1f, Motion.Snappy, label = "trayDim")
    Box(
        Modifier
            .fillMaxWidth()
            .onGloballyPositioned { drag.trayRect = it.boundsInRoot() },
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.graphicsLayer { alpha = trayAlpha },
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (pendingApp != null) {
                PendingAppTray(pendingApp, iconFor, drag, handlers)
            } else {
                TrayHeader(state, showModules = state.selectedDirection != SlotDirection.CENTER)
                AnimatedContent(
                    targetState = state.effectiveTrayMode,
                    transitionSpec = { fadeIn(Motion.FadeIn) togetherWith fadeOut(Motion.FadeOut) },
                    label = "trayMode",
                ) { mode ->
                    when (mode) {
                        TrayMode.Apps -> AppTray(apps, state.query, iconFor, drag, handlers, onTapApp)
                        TrayMode.Modules -> ModuleTray(slot.specialFor(state.selectedDirection), onPickModule)
                    }
                }
            }
        }
        AnimatedVisibility(
            visible = drag.overTrash,
            enter = fadeIn(Motion.FadeIn) + scaleIn(Motion.Lift, 0.8f),
            exit = fadeOut(Motion.FadeOut) + scaleOut(Motion.FadeOut, 0.8f),
        ) {
            Icon(
                PhosphorIcons.Regular.Trash,
                contentDescription = "Remove",
                tint = GlassColors.Rose,
                modifier = Modifier.size(48.dp),
            )
        }
    }
}

@Composable
private fun FolderHeader(
    slot: GestureSlot,
    slotIcon: ImageVector?,
    state: FolderEditState,
    onAuto: () -> Unit,
    onClear: () -> Unit,
    onDismiss: () -> Unit,
) {
    val tint = LocalGlassTint.current.color
    val picking = state.iconPickerOpen
    val pickerProgress by animateFloatAsState(if (picking) 1f else 0f, Motion.Snappy, label = "iconToBack")
    val clearColor by animateColorAsState(
        if (state.confirmingClear) GlassColors.Rose else GlassColors.TextMuted,
        label = "clearColor",
    )
    Row(
        Modifier.fillMaxWidth().heightIn(min = 40.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(32.dp)
                .clip(GlassShapes.Tile)
                .clickable(
                    role = Role.Button,
                    onClickLabel = if (picking) "Back to folder" else "Change folder icon",
                ) { state.iconPickerOpen = !picking },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                slotIcon ?: PhosphorIcons.Regular.Folder,
                contentDescription = if (picking) null else "Folder icon",
                tint = GlassColors.TextPrimary,
                modifier = Modifier
                    .size(22.dp)
                    .graphicsLayer {
                        alpha = 1f - pickerProgress
                        rotationZ = 90f * pickerProgress
                    },
            )
            Icon(
                PhosphorIcons.Regular.ArrowLeft,
                contentDescription = if (picking) "Back" else null,
                tint = tint,
                modifier = Modifier
                    .size(20.dp)
                    .graphicsLayer {
                        alpha = pickerProgress
                        rotationZ = -90f * (1f - pickerProgress)
                    },
            )
        }
        Spacer(Modifier.width(12.dp))
        Text(
            if (picking) "Folder icon" else "Folder ${slot.index + 1}",
            color = GlassColors.TextPrimary,
            fontSize = 16.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            modifier = Modifier.weight(1f),
        )
        when {
            picking -> if (slot.iconId != null) {
                GhostTextAction(text = "Auto", color = GlassColors.TextMuted, onClick = onAuto)
            }
            !slot.isEmpty || slot.iconId != null -> GhostTextAction(
                text = if (state.confirmingClear) "Clear folder?" else "Clear",
                color = clearColor,
                onClick = {
                    if (state.confirmingClear) {
                        state.confirmingClear = false
                        onClear()
                    } else {
                        state.confirmingClear = true
                    }
                },
                modifier = Modifier.animateContentSize(Motion.SettleSize),
            )
        }
        GhostIconButton(
            icon = PhosphorIcons.Regular.X,
            contentDescription = "Close folder editor",
            onClick = onDismiss,
            size = 36.dp,
            iconSize = 16.dp,
        )
    }
}
