package dev.glasscast.app.launcher.home.slots

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.adamglin.PhosphorIcons
import com.adamglin.phosphoricons.Regular
import com.adamglin.phosphoricons.regular.Folder
import dev.glasscast.app.core.LaunchableApp
import dev.glasscast.app.core.icons.GestureSlot
import dev.glasscast.app.core.icons.SlotDirection
import dev.glasscast.app.core.icons.SpecialDirectionType
import dev.glasscast.app.launcher.special.SpecialGestureItem
import dev.glasscast.app.launcher.special.specialDirectionIcon
import dev.glasscast.app.ui.theme.GlassColors
import dev.glasscast.app.ui.theme.GlassShapes
import dev.glasscast.app.ui.theme.LauncherAppIcon
import dev.glasscast.app.ui.theme.LocalGlassTint
import dev.glasscast.app.ui.theme.glassSurface
import dev.glasscast.app.ui.theme.tintWash
import kotlin.math.abs
import kotlin.math.roundToInt

private data class PreviewItem(
    val aim: SlotAim,
    val label: String,
    val icon: ImageVector,
    val bitmap: ImageBitmap?,
    val badgeText: String? = null,
    val circularBitmap: Boolean = false,
)

/**
 * Floating directional chain preview drawn over Home while a folder tile is being dragged: the center
 * (folder) pill plus app or special-module items laid out by [computeChainLayout], with the active label.
 */
@Composable
internal fun DirectionalPreview(
    slot: GestureSlot,
    drag: SlotDrag,
    centerIcon: ImageVector,
    centerBitmap: ImageBitmap?,
    appsByPackage: Map<String, LaunchableApp>,
    iconFor: (LaunchableApp) -> ImageVector,
    hasIconOverride: (LaunchableApp) -> Boolean,
    specialItemsFor: (SpecialDirectionType) -> List<SpecialGestureItem>,
    modifier: Modifier,
) {
    val lockedDirection = drag.aim?.direction
    val items = if (lockedDirection != null) {
        val specialType = slot.specialFor(lockedDirection)
        if (specialType != null) {
            specialItemsFor(specialType).mapIndexed { index, specialItem ->
                PreviewItem(
                    aim = SlotAim(lockedDirection, index),
                    label = specialItem.label,
                    icon = specialItem.icon ?: specialDirectionIcon(specialType),
                    bitmap = specialItem.bitmap,
                    badgeText = specialItem.badgeText,
                    circularBitmap = true,
                )
            }
        } else {
            slot.appsFor(lockedDirection).mapIndexed { index, pkg ->
                val app = appsByPackage[pkg]
                PreviewItem(
                    SlotAim(lockedDirection, index),
                    app?.label ?: pkg,
                    app?.let(iconFor) ?: PhosphorIcons.Regular.Folder,
                    app?.takeUnless(hasIconOverride)?.icon,
                )
            }
        }
    } else {
        emptyList()
    }
    val activeIndex = if (drag.aim != null) items.indexOfFirst { it.aim == drag.aim } else -1
    val bloom = remember(drag.slotIndex, lockedDirection) { Animatable(0f) }
    LaunchedEffect(drag.slotIndex, lockedDirection) {
        if (lockedDirection != null) {
            bloom.snapTo(0f)
            bloom.animateTo(
                1f,
                spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMedium),
            )
        }
    }
    val bloomProgress = bloom.value.coerceIn(0f, 1f)
    var origin by remember { mutableStateOf(Offset.Zero) }
    Layout(
        modifier = modifier.onGloballyPositioned { origin = it.positionInRoot() },
        content = {
            Box(
                Modifier.size(44.dp).glassSurface(GlassShapes.Pill, GlassColors.GlassBase.copy(alpha = 0.94f)),
                contentAlignment = Alignment.Center,
            ) {
                LauncherAppIcon(centerBitmap, centerIcon, Modifier.size(30.dp))
            }
            items.forEachIndexed { index, item ->
                val active = index == activeIndex
                val itemScale = (0.68f + 0.32f * bloomProgress) * (if (active) 1.15f else 1f)
                Box(
                    Modifier.size(48.dp)
                        .graphicsLayer {
                            alpha = bloomProgress
                            scaleX = itemScale
                            scaleY = itemScale
                        }
                        .glassSurface(GlassShapes.Pill, GlassColors.GlassBase.copy(alpha = 0.93f))
                        .then(if (active) Modifier.tintWash(GlassShapes.Pill) else Modifier),
                    contentAlignment = Alignment.Center,
                ) {
                    when {
                        item.bitmap != null && item.circularBitmap -> {
                            Image(
                                bitmap = item.bitmap,
                                contentDescription = item.label,
                                modifier = Modifier.size(38.dp).clip(CircleShape),
                            )
                        }
                        item.badgeText != null -> {
                            Text(
                                text = item.badgeText,
                                color = if (active) LocalGlassTint.current.color else GlassColors.TextPrimary,
                                fontSize = if (item.badgeText.length <= 2) 14.sp else 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                            )
                        }
                        else -> {
                            LauncherAppIcon(
                                item.bitmap,
                                item.icon,
                                modifier = Modifier.size(if (item.bitmap == null) 26.dp else 36.dp),
                                label = item.label,
                                tint = if (active) LocalGlassTint.current.color else GlassColors.TextPrimary,
                            )
                        }
                    }
                }
            }
            if (activeIndex >= 0) {
                Text(
                    items[activeIndex].label,
                    modifier = Modifier.widthIn(max = 170.dp)
                        .graphicsLayer { alpha = bloomProgress }
                        .glassSurface(GlassShapes.Pill, GlassColors.GlassBase.copy(alpha = 0.96f))
                        .tintWash(GlassShapes.Pill)
                        .padding(horizontal = 12.dp, vertical = 5.dp),
                    color = GlassColors.TextPrimary,
                    fontSize = 12.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        },
    ) { measurables, constraints ->
        val width = constraints.maxWidth
        val height = constraints.maxHeight
        val padding = 10.dp.roundToPx().coerceAtMost(minOf(width, height) / 2)
        val placeables = measurables.map {
            it.measure(Constraints(maxWidth = width - 2 * padding, maxHeight = height - 2 * padding))
        }
        val anchor = drag.centerInRoot - origin
        val radius = 27.dp.toPx()
        val safePad = padding + radius
        val pitch = ChainPitch.toPx()
        val chainLayout = if (lockedDirection != null && items.isNotEmpty()) {
            computeChainLayout(
                anchor = anchor,
                direction = lockedDirection,
                count = items.size,
                rootSize = IntSize(width, height),
                pitch = pitch,
                safePad = safePad,
            )
        } else {
            ChainLayout(emptyList(), false)
        }
        val centers = listOf(anchor) + chainLayout.centers

        layout(width, height) {
            centers.forEachIndexed { index, targetPoint ->
                val point = if (index == 0) targetPoint else lerp(anchor, targetPoint, bloomProgress)
                val pill = placeables[index]
                pill.place(
                    (point.x - pill.width / 2f).roundToInt().coerceIn(padding, width - padding - pill.width),
                    (point.y - pill.height / 2f).roundToInt().coerceIn(padding, height - padding - pill.height),
                    zIndex = if (index == activeIndex + 1 && activeIndex >= 0) 1f else 0f,
                )
            }
            if (activeIndex >= 0) {
                val label = placeables.last()
                val point = lerp(anchor, centers[activeIndex + 1], bloomProgress)
                val itemCenters = centers.drop(1)
                val isSingleColumn = itemCenters.all { abs(it.x - itemCenters.first().x) < 12f }
                val placeBeside = lockedDirection == SlotDirection.UP && isSingleColumn
                val labelX = if (placeBeside) {
                    val gap = 12.dp.toPx()
                    if (point.x < width / 2f) point.x + radius + gap
                    else point.x - radius - gap - label.width
                } else {
                    point.x - label.width / 2f
                }
                val labelY = if (placeBeside) {
                    point.y - label.height / 2f
                } else {
                    val highestItemY = itemCenters.minOf { lerp(anchor, it, bloomProgress).y }
                    val topRefY = if (lockedDirection == SlotDirection.DOWN && chainLayout.isWrapped) {
                        minOf(highestItemY, anchor.y)
                    } else {
                        highestItemY
                    }
                    topRefY - radius - label.height - 12.dp.toPx()
                }
                label.place(
                    labelX.roundToInt().coerceIn(padding, width - padding - label.width),
                    labelY.roundToInt().coerceIn(padding, height - padding - label.height),
                    zIndex = 2f,
                )
            }
        }
    }
}
