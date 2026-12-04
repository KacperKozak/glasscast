package dev.glasscast.app.launcher.home

import android.graphics.Rect
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect as ComposeRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.dp
import com.adamglin.PhosphorIcons
import com.adamglin.phosphoricons.Regular
import com.adamglin.phosphoricons.regular.Folder
import com.adamglin.phosphoricons.regular.GearSix
import dev.glasscast.app.core.LaunchableApp
import dev.glasscast.app.core.icons.GestureSlot
import dev.glasscast.app.core.icons.GridPreset
import dev.glasscast.app.core.icons.SpecialDirectionType
import dev.glasscast.app.launcher.home.slots.DirectionalPreview
import dev.glasscast.app.launcher.home.slots.GestureSlotsCluster
import dev.glasscast.app.launcher.home.slots.SlotDrag
import dev.glasscast.app.launcher.special.SpecialGestureItem
import dev.glasscast.app.launcher.state.OccupiedRegions
import dev.glasscast.app.launcher.state.occupies
import dev.glasscast.app.ui.theme.GlassIconButton
import java.time.LocalDate

/**
 * Home screen layout: clock + calendar and settings at the top; folder grid, inline editor and
 * search hint (or grid presets while editing) at the bottom; directional chain preview on top.
 */
@Composable
internal fun LauncherHome(
    gridPreset: GridPreset,
    slots: List<GestureSlot>,
    appsByPackage: Map<String, LaunchableApp>,
    iconFor: (LaunchableApp) -> ImageVector,
    hasIconOverride: (LaunchableApp) -> Boolean,
    slotIconFor: (GestureSlot) -> ImageVector?,
    specialItemsFor: (SpecialDirectionType) -> List<SpecialGestureItem>,
    eventDots: Map<LocalDate, List<Int>>,
    onRequestMonthDots: (LocalDate, LocalDate) -> Unit,
    onCalendarBlurChanged: (Float) -> Unit,
    onOpenCalendarDate: (LocalDate) -> Unit,
    editingSlotIndex: Int?,
    onSelectEditSlot: (Int) -> Unit,
    onSwapSlots: (Int, Int) -> Unit,
    onSelectGridPreset: (GridPreset) -> Unit,
    onDismissEdit: () -> Unit,
    inlineEditorContent: (@Composable () -> Unit)?,
    onLaunch: (LaunchableApp, Rect?) -> Unit,
    onEditSlot: (Int) -> Unit,
    onReportSlotBounds: (Int, GestureSlot, Rect) -> Unit,
    onOpenSearch: () -> Unit,
    onOpenSettings: () -> Unit,
    occupiedRegions: OccupiedRegions,
    modifier: Modifier = Modifier,
) {
    val isEditing = editingSlotIndex != null
    var drag by remember(gridPreset, isEditing) { mutableStateOf<SlotDrag?>(null) }
    var overlayBounds by remember { mutableStateOf(ComposeRect.Zero) }
    val clusterAlpha by animateFloatAsState(
        targetValue = if (drag == null) 1f else 0.14f,
        animationSpec = tween(durationMillis = 120),
        label = "clusterAlpha",
    )
    val searchPillAlpha by animateFloatAsState(
        targetValue = if (drag == null) 1f else 0.18f,
        animationSpec = tween(durationMillis = 120),
        label = "searchPillAlpha",
    )
    val topChromeAlpha by animateFloatAsState(
        targetValue = if (isEditing) 0f else 1f,
        animationSpec = tween(durationMillis = 180),
        label = "topChromeAlpha",
    )
    Box(
        modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .onGloballyPositioned { overlayBounds = it.boundsInRoot() }
            .then(
                if (isEditing) {
                    Modifier.clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDismissEdit,
                    )
                } else {
                    Modifier
                },
            ),
    ) {
        if (topChromeAlpha > 0.01f) {
            HomeClock(
                eventDots = eventDots,
                onRequestMonthDots = onRequestMonthDots,
                onCalendarBlurChanged = onCalendarBlurChanged,
                onOpenCalendarDate = onOpenCalendarDate,
                occupiedRegions = occupiedRegions,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .fillMaxWidth()
                    .padding(start = 22.dp, end = 22.dp, top = 64.dp)
                    .graphicsLayer { alpha = topChromeAlpha },
            )
            GlassIconButton(
                icon = PhosphorIcons.Regular.GearSix,
                contentDescription = "Settings",
                onClick = onOpenSettings,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(end = 22.dp, top = 10.dp)
                    .graphicsLayer { alpha = topChromeAlpha },
            )
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .then(if (isEditing) Modifier.imePadding() else Modifier)
                .padding(bottom = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (isEditing && inlineEditorContent != null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp)
                        .padding(bottom = 14.dp),
                ) {
                    inlineEditorContent()
                }
            }
            GestureSlotsCluster(
                gridPreset = gridPreset,
                slots = slots,
                appsByPackage = appsByPackage,
                iconFor = iconFor,
                slotIconFor = slotIconFor,
                specialItemsFor = specialItemsFor,
                overlayBounds = overlayBounds,
                editingSlotIndex = editingSlotIndex,
                onSelectEditSlot = onSelectEditSlot,
                onSwapSlots = onSwapSlots,
                onLaunch = onLaunch,
                onEditSlot = onEditSlot,
                onReportSlotBounds = onReportSlotBounds,
                onDrag = { drag = it },
                gridModifier = Modifier.occupies(occupiedRegions, "folders", inflate = 10.dp),
                modifier = Modifier.graphicsLayer { alpha = clusterAlpha },
            )
            Spacer(Modifier.height(if (isEditing) 18.dp else 42.dp))
            if (isEditing) {
                InlineGridPresetRow(
                    selected = gridPreset,
                    onSelect = onSelectGridPreset,
                )
            } else {
                HomeSearchHint(
                    onOpenSearch,
                    modifier = Modifier
                        .occupies(occupiedRegions, "searchHint")
                        .graphicsLayer { alpha = searchPillAlpha },
                )
            }
        }
        if (!isEditing) {
            drag?.let { active ->
                val slot = slots.getOrNull(active.slotIndex)
                if (slot != null) {
                    val centerApp = slot.centerPackage?.let(appsByPackage::get)
                    val centerIcon = centerApp?.let(iconFor) ?: slotIconFor(slot) ?: PhosphorIcons.Regular.Folder
                    DirectionalPreview(
                        slot, active, centerIcon,
                        centerApp?.takeUnless(hasIconOverride)?.icon,
                        appsByPackage, iconFor, hasIconOverride, specialItemsFor, Modifier.matchParentSize(),
                    )
                }
            }
        }
    }
}
