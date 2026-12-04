package dev.glasscast.app.launcher.home.slots

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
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
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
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
import dev.glasscast.app.ui.theme.Motion
import dev.glasscast.app.ui.theme.glassSurface
import dev.glasscast.app.ui.theme.tintWash
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

private data class PreviewItem(
    val aim: SlotAim,
    val label: String,
    val icon: ImageVector,
    val bitmap: ImageBitmap?,
    val badgeText: String? = null,
    val circularBitmap: Boolean = false,
)

/** Which slot's chain, in which direction, is currently unfurled. */
private data class ChainKey(val slotIndex: Int, val direction: SlotDirection)

/** Non-snapshot memory: the last drag and label stay drawable while the preview retracts after release. */
private class PreviewMemory {
    var drag: SlotDrag? = null
    var label: String? = null
}

/** Cancel: critically damped, so items glide back into the folder without bouncing past it. */
private val RetractSpec = spring<Float>(dampingRatio = 1f, stiffness = 520f)

/** Launch: a short, clean fade-collapse that gets out of the way of the app opening. */
private val LaunchCollapseSpec = tween<Float>(durationMillis = 150, easing = FastOutLinearInEasing)

/** Folding a stale chain away before a different direction unfurls. */
private val ChainSwapSpec = tween<Float>(durationMillis = 90, easing = FastOutLinearInEasing)

private const val ItemStagger = 0.07f
private const val MaxStagger = 0.28f
private const val ItemStartScale = 0.45f
private const val ActiveScale = 1.18f

/**
 * Floating directional chain drawn over Home while a folder tile is dragged: the center (folder) pill plus
 * app or special-module items laid out by [computeChainLayout], one gliding selection ring and the active label.
 *
 * It stays composed after [drag] clears so the chain can retract back into the folder ([committed] = a launch,
 * which collapses faster). Every visual starts at progress 0 and is positioned from [overlayOrigin] (the same
 * origin the gesture aims with), so nothing can be drawn for a frame at a stale position or full opacity.
 */
@Composable
internal fun DirectionalPreview(
    drag: SlotDrag?,
    committed: Boolean,
    slots: List<GestureSlot>,
    overlayOrigin: Offset,
    slotIconFor: (GestureSlot) -> ImageVector?,
    appsByPackage: Map<String, LaunchableApp>,
    iconFor: (LaunchableApp) -> ImageVector,
    hasIconOverride: (LaunchableApp) -> Boolean,
    specialItemsFor: (SpecialDirectionType) -> List<SpecialGestureItem>,
    modifier: Modifier,
) {
    val memory = remember { PreviewMemory() }
    if (drag != null) memory.drag = drag
    val shown = memory.drag
    val visible = drag != null

    val reveal = remember { Animatable(0f) }
    val chain = remember { Animatable(0f) }
    val glide = remember { Animatable(0f) }
    val ringAlpha = remember { Animatable(0f) }
    // Slot whose reveal value is valid; any other slot renders at progress 0 until its effect catches up.
    var revealedSlot by remember { mutableIntStateOf(-1) }
    var chainKey by remember { mutableStateOf<ChainKey?>(null) }
    var parked by remember { mutableStateOf(true) }
    val currentCommitted by rememberUpdatedState(committed)

    LaunchedEffect(visible, shown?.slotIndex) {
        val slotIndex = shown?.slotIndex ?: return@LaunchedEffect
        if (visible) {
            parked = false
            if (revealedSlot != slotIndex) {
                reveal.snapTo(0f)
                revealedSlot = slotIndex
            }
            reveal.animateTo(1f, Motion.Snappy)
        } else {
            reveal.animateTo(0f, if (currentCommitted) LaunchCollapseSpec else RetractSpec)
            parked = true
            memory.drag = null
            memory.label = null
            revealedSlot = -1
            chainKey = null
            chain.snapTo(0f)
            ringAlpha.snapTo(0f)
        }
    }

    val liveKey = drag?.aim?.direction?.let { ChainKey(drag.slotIndex, it) }
    LaunchedEffect(liveKey, visible) {
        if (!visible) return@LaunchedEffect
        if (liveKey == null) {
            // Back at the folder center: fold the chain in, keeping its items for the retract.
            chain.animateTo(0f, RetractSpec)
            return@LaunchedEffect
        }
        if (chainKey != liveKey) {
            if (chainKey?.slotIndex == liveKey.slotIndex && chain.value > 0.05f) chain.animateTo(0f, ChainSwapSpec)
            chain.snapTo(0f)
            chainKey = liveKey
        }
        chain.animateTo(1f, Motion.Snappy)
    }

    if (shown == null || (!visible && parked)) return
    val slot = slots.getOrNull(shown.slotIndex) ?: return
    val centerApp = slot.centerPackage?.let(appsByPackage::get)
    val centerIcon = centerApp?.let(iconFor) ?: slotIconFor(slot) ?: PhosphorIcons.Regular.Folder
    val centerBitmap = centerApp?.takeUnless(hasIconOverride)?.icon

    val chainDirection = chainKey?.takeIf { it.slotIndex == shown.slotIndex }?.direction
    val items = previewItems(slot, chainDirection, appsByPackage, iconFor, hasIconOverride, specialItemsFor)
    val activeIndex = shown.aim?.let { aim -> items.indexOfFirst { it.aim == aim } } ?: -1
    val activeLabel = items.getOrNull(activeIndex)?.label
    if (activeLabel != null) memory.label = activeLabel
    val labelText = activeLabel ?: memory.label

    var glideKey by remember { mutableStateOf<ChainKey?>(null) }
    LaunchedEffect(activeIndex, chainKey) {
        if (activeIndex < 0) {
            ringAlpha.animateTo(0f, Motion.Snappy)
            return@LaunchedEffect
        }
        coroutineScope {
            if (ringAlpha.value < 0.05f || glideKey != chainKey) {
                glide.snapTo(activeIndex.toFloat())
            } else {
                launch { glide.animateTo(activeIndex.toFloat(), Motion.Snappy) }
            }
            glideKey = chainKey
            ringAlpha.animateTo(1f, Motion.Snappy)
        }
    }
    val labelShown by animateFloatAsState(if (activeIndex >= 0) 1f else 0f, Motion.Snappy, label = "chainLabel")

    val revealValue: () -> Float = { if (revealedSlot == shown.slotIndex) reveal.value else 0f }
    val itemProgress: (Int) -> Float = { index ->
        val base = chain.value * revealValue().coerceAtLeast(0f)
        val delay = (index * ItemStagger).coerceAtMost(MaxStagger)
        ((base - delay) / (1f - delay)).coerceAtLeast(0f)
    }
    val alphaFor: (Float) -> Float = { progress -> (progress * 1.6f).coerceIn(0f, 1f) }
    val tint = LocalGlassTint.current.color

    Layout(
        modifier = modifier,
        content = {
            Box(
                Modifier
                    .size(44.dp)
                    .graphicsLayer {
                        val p = revealValue()
                        alpha = p.coerceIn(0f, 1f)
                        scaleX = lerp(0.82f, 1f, p)
                        scaleY = scaleX
                    }
                    .glassSurface(GlassShapes.Pill, GlassColors.GlassBase.copy(alpha = 0.94f)),
                contentAlignment = Alignment.Center,
            ) {
                LauncherAppIcon(centerBitmap, centerIcon, Modifier.size(30.dp))
            }
            items.forEachIndexed { index, item ->
                key(chainDirection, index) {
                    val activeScale by animateFloatAsState(
                        if (index == activeIndex) ActiveScale else 1f,
                        Motion.Snappy,
                        label = "chainItemScale",
                    )
                    val activeFraction = ((activeScale - 1f) / (ActiveScale - 1f)).coerceIn(0f, 1f)
                    val contentColor = lerp(GlassColors.TextPrimary, tint, activeFraction)
                    Box(
                        Modifier
                            .size(48.dp)
                            .graphicsLayer {
                                val p = itemProgress(index)
                                alpha = alphaFor(p)
                                scaleX = lerp(ItemStartScale, 1f, p) * activeScale
                                scaleY = scaleX
                            }
                            .glassSurface(GlassShapes.Pill, GlassColors.GlassBase.copy(alpha = 0.93f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        PreviewItemContent(item, contentColor)
                    }
                }
            }
            // One selection ring that glides between items instead of borders snapping on and off.
            Box(
                Modifier
                    .size(48.dp)
                    .graphicsLayer {
                        val p = itemProgress(glide.value.roundToInt())
                        alpha = ringAlpha.value.coerceIn(0f, 1f) * alphaFor(p)
                        scaleX = lerp(ItemStartScale, 1f, p) * ActiveScale
                        scaleY = scaleX
                    }
                    .tintWash(GlassShapes.Pill),
            )
            if (labelText != null) {
                AnimatedContent(
                    targetState = labelText,
                    modifier = Modifier
                        .widthIn(max = 170.dp)
                        .graphicsLayer {
                            val shownFraction = labelShown.coerceIn(0f, 1f) *
                                (chain.value * revealValue()).coerceIn(0f, 1f)
                            alpha = shownFraction
                            translationY = (1f - shownFraction) * 6.dp.toPx()
                        }
                        .glassSurface(GlassShapes.Pill, GlassColors.GlassBase.copy(alpha = 0.96f))
                        .tintWash(GlassShapes.Pill)
                        .padding(horizontal = 12.dp, vertical = 5.dp),
                    contentAlignment = Alignment.Center,
                    transitionSpec = {
                        (fadeIn(tween(160, delayMillis = 40, easing = LinearOutSlowInEasing)) togetherWith
                            fadeOut(tween(90, easing = FastOutLinearInEasing))) using
                            SizeTransform(clip = true) { _, _ -> spring(dampingRatio = 0.86f, stiffness = 700f) }
                    },
                    label = "chainLabelText",
                ) { text ->
                    Text(
                        text,
                        color = GlassColors.TextPrimary,
                        fontSize = 12.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        },
    ) { measurables, constraints ->
        val width = constraints.maxWidth
        val height = constraints.maxHeight
        val padding = 10.dp.roundToPx().coerceAtMost(minOf(width, height) / 2)
        val placeables = measurables.map {
            it.measure(Constraints(maxWidth = width - 2 * padding, maxHeight = height - 2 * padding))
        }
        val anchor = shown.centerInRoot - overlayOrigin
        val radius = 27.dp.toPx()
        val safePad = padding + radius
        val pitch = ChainPitch.toPx()
        val chainLayout = if (chainDirection != null && items.isNotEmpty()) {
            computeChainLayout(
                anchor = anchor,
                direction = chainDirection,
                count = items.size,
                rootSize = IntSize(width, height),
                pitch = pitch,
                safePad = safePad,
            )
        } else {
            ChainLayout(emptyList(), false)
        }
        val itemCenters = chainLayout.centers

        layout(width, height) {
            fun placeCentered(placeable: Placeable, point: Offset, z: Float) {
                placeable.place(
                    (point.x - placeable.width / 2f).roundToInt().coerceIn(padding, width - padding - placeable.width),
                    (point.y - placeable.height / 2f).roundToInt().coerceIn(padding, height - padding - placeable.height),
                    zIndex = z,
                )
            }
            fun livePoint(index: Int): Offset = lerp(anchor, itemCenters[index], itemProgress(index))

            placeCentered(placeables[0], anchor, 0f)
            itemCenters.forEachIndexed { index, _ ->
                placeCentered(placeables[index + 1], livePoint(index), if (index == activeIndex) 1f else 0f)
            }
            if (itemCenters.isEmpty()) return@layout
            // Ring position: interpolated between the two items the glide value sits between.
            val glideValue = glide.value.coerceIn(0f, (itemCenters.size - 1).toFloat())
            val lower = floor(glideValue).toInt()
            val upper = (lower + 1).coerceAtMost(itemCenters.size - 1)
            val ringPoint = lerp(livePoint(lower), livePoint(upper), glideValue - lower)
            placeCentered(placeables[itemCenters.size + 1], ringPoint, 1.5f)

            if (labelText == null) return@layout
            val label = placeables[itemCenters.size + 2]
            val isSingleColumn = itemCenters.all { abs(it.x - itemCenters.first().x) < 12f }
            val placeBeside = chainDirection == SlotDirection.UP && isSingleColumn
            val labelX = if (placeBeside) {
                val gap = 12.dp.toPx()
                if (ringPoint.x < width / 2f) ringPoint.x + radius + gap
                else ringPoint.x - radius - gap - label.width
            } else {
                ringPoint.x - label.width / 2f
            }
            val labelY = if (placeBeside) {
                ringPoint.y - label.height / 2f
            } else {
                val highestItemY = itemCenters.indices.minOf { livePoint(it).y }
                val topRefY = if (chainDirection == SlotDirection.DOWN && chainLayout.isWrapped) {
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

@Composable
private fun PreviewItemContent(item: PreviewItem, contentColor: Color) {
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
                color = contentColor,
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
                tint = contentColor,
            )
        }
    }
}

private fun previewItems(
    slot: GestureSlot,
    direction: SlotDirection?,
    appsByPackage: Map<String, LaunchableApp>,
    iconFor: (LaunchableApp) -> ImageVector,
    hasIconOverride: (LaunchableApp) -> Boolean,
    specialItemsFor: (SpecialDirectionType) -> List<SpecialGestureItem>,
): List<PreviewItem> {
    if (direction == null) return emptyList()
    val specialType = slot.specialFor(direction)
    return if (specialType != null) {
        specialItemsFor(specialType).mapIndexed { index, specialItem ->
            PreviewItem(
                aim = SlotAim(direction, index),
                label = specialItem.label,
                icon = specialItem.icon ?: specialDirectionIcon(specialType),
                bitmap = specialItem.bitmap,
                badgeText = specialItem.badgeText,
                circularBitmap = true,
            )
        }
    } else {
        slot.appsFor(direction).mapIndexed { index, pkg ->
            val app = appsByPackage[pkg]
            PreviewItem(
                SlotAim(direction, index),
                app?.label ?: pkg,
                app?.let(iconFor) ?: PhosphorIcons.Regular.Folder,
                app?.takeUnless(hasIconOverride)?.icon,
            )
        }
    }
}
