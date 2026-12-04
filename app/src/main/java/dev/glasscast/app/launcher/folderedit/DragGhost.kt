package dev.glasscast.app.launcher.folderedit

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.adamglin.PhosphorIcons
import com.adamglin.phosphoricons.Regular
import com.adamglin.phosphoricons.regular.Question
import dev.glasscast.app.core.LaunchableApp
import dev.glasscast.app.ui.theme.GlassColors
import dev.glasscast.app.ui.theme.GlassShapes
import dev.glasscast.app.ui.theme.LauncherAppIcon
import dev.glasscast.app.ui.theme.Motion
import dev.glasscast.app.ui.theme.tintWash
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private val GhostSize = 64.dp

/**
 * Floating copy of the dragged app, placed from the root-coordinate pointer. Lifts to 1.12× on
 * pick-up, turns Rose over the trash, and fades and shrinks away on drop.
 */
@Composable
internal fun DragGhost(
    drag: FolderDragState,
    appsByPackage: Map<String, LaunchableApp>,
    iconFor: (LaunchableApp) -> ImageVector,
    originInRoot: () -> Offset,
) {
    val packageName = drag.lastPackage ?: return
    val scale = remember { Animatable(1f) }
    val alpha = remember { Animatable(0f) }
    val dragging = drag.isDragging
    LaunchedEffect(dragging) {
        coroutineScope {
            if (dragging) {
                alpha.snapTo(1f)
                scale.snapTo(1f)
                scale.animateTo(1.12f, Motion.Lift)
            } else {
                launch { alpha.animateTo(0f, Motion.FadeOut) }
                launch { scale.animateTo(0.8f, Motion.FadeOut) }
            }
        }
    }
    val app = appsByPackage[packageName]
    Box(
        Modifier
            .offset {
                val half = GhostSize.toPx() / 2f
                val local = drag.pointer - originInRoot()
                // Float a little above the finger so the icon stays visible.
                IntOffset((local.x - half).roundToInt(), (local.y - half - 28.dp.toPx()).roundToInt())
            }
            .size(GhostSize)
            .graphicsLayer {
                this.alpha = alpha.value
                scaleX = scale.value
                scaleY = scale.value
            }
            .then(
                if (drag.overTrash) Modifier.tintWash(GlassShapes.Tile, 1.2f, GlassColors.Rose)
                else Modifier.tintWash(GlassShapes.Tile, 1.2f),
            )
            .padding(4.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (app != null) {
            LauncherAppIcon(bitmap = app.icon, fallback = iconFor(app), modifier = Modifier.size(56.dp))
        } else {
            Icon(
                PhosphorIcons.Regular.Question,
                contentDescription = null,
                tint = GlassColors.TextPrimary.copy(alpha = 0.4f),
                modifier = Modifier.size(32.dp),
            )
        }
    }
}
