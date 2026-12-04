package dev.glasscast.app.launcher.home

import android.graphics.Rect
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect as ComposeRect
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.unit.dp
import com.adamglin.PhosphorIcons
import com.adamglin.phosphoricons.Regular
import com.adamglin.phosphoricons.regular.Folder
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
import dev.glasscast.app.ui.theme.Motion
import dev.glasscast.app.ui.theme.SegmentedTextRow
import java.time.LocalDate

// Fractions of Settings / Folder Edit progress over which each piece of Home chrome leaves.
private const val SearchHintExit = 0.30f
private const val ClockExit = 0.45f
private const val GridExit = 0.45f

private fun exitFraction(progress: Float, over: Float): Float = (progress / over).coerceIn(0f, 1f)

/**
 * Home screen layout: clock + calendar at the top; folder grid, inline editor and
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
    editVisible: Boolean,
    inlineEditorContent: @Composable () -> Unit,
    onLaunch: (LaunchableApp, Rect?) -> Unit,
    onEditSlot: (Int) -> Unit,
    onReportSlotBounds: (Int, GestureSlot, Rect) -> Unit,
    onOpenSearch: () -> Unit,
    settingsProgress: () -> Float,
    editProgress: () -> Float,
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
    // Once Folder Edit has faded the clock out, drop it so the calendar cannot catch the dismiss tap.
    val currentEditProgress by rememberUpdatedState(editProgress)
    val editHidTopChrome by remember { derivedStateOf { currentEditProgress() >= ClockExit } }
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
        if (!(isEditing && editHidTopChrome)) {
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
                    .graphicsLayer {
                        val exit = exitFraction(maxOf(settingsProgress(), editProgress()), ClockExit)
                        alpha = 1f - exit
                        scaleX = 1f - 0.04f * exit
                        scaleY = scaleX
                        translationY = -12.dp.toPx() * exit
                    },
            )
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                // While Folder Edit is shown the editor takes all the room above the grid as its stage.
                .then(if (editVisible) Modifier.fillMaxHeight() else Modifier)
                .then(if (isEditing) Modifier.imePadding() else Modifier)
                .padding(bottom = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Stays composed through its exit so it can settle down and out with editProgress.
            if (editVisible) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp)
                        .padding(bottom = 14.dp)
                        .graphicsLayer {
                            val p = editProgress().coerceIn(0f, 1f)
                            alpha = p
                            scaleY = 0.94f + 0.06f * p
                            translationY = 16.dp.toPx() * (1f - p)
                            transformOrigin = TransformOrigin(0.5f, 1f)
                        }
                        .then(if (isEditing) Modifier else Modifier.clearAndSetSemantics { hideFromAccessibility() }),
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
                modifier = Modifier.graphicsLayer {
                    // Settings only: Folder Edit keeps the grid in place as its slot picker.
                    val exit = exitFraction(settingsProgress(), GridExit)
                    alpha = clusterAlpha * (1f - exit)
                    translationY = 24.dp.toPx() * exit
                },
            )
            val bottomGap by animateDpAsState(if (isEditing) 18.dp else 42.dp, Motion.SettleDp, label = "gridGap")
            Spacer(Modifier.height(bottomGap))
            AnimatedContent(
                targetState = isEditing,
                contentAlignment = Alignment.Center,
                transitionSpec = { fadeIn(Motion.FadeIn) togetherWith fadeOut(Motion.FadeOut) },
                label = "hintOrPresets",
            ) { editing ->
                if (editing) {
                    SegmentedTextRow(
                        options = GridPreset.entries.map { it.label },
                        selectedIndex = GridPreset.entries.indexOf(gridPreset),
                        onSelect = { onSelectGridPreset(GridPreset.entries[it]) },
                        compact = true,
                    )
                } else {
                    HomeSearchHint(
                        onOpenSearch,
                        modifier = Modifier
                            .occupies(occupiedRegions, "searchHint")
                            .graphicsLayer {
                                alpha = searchPillAlpha * (1f - exitFraction(settingsProgress(), SearchHintExit))
                            },
                    )
                }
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
