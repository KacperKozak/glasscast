package dev.glasscast.app.launcher.folderedit

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.adamglin.PhosphorIcons
import com.adamglin.phosphoricons.Regular
import com.adamglin.phosphoricons.regular.Plus
import com.adamglin.phosphoricons.regular.Question
import com.adamglin.phosphoricons.regular.Trash
import dev.glasscast.app.core.LaunchableApp
import dev.glasscast.app.core.icons.SpecialDirectionType
import dev.glasscast.app.launcher.special.specialDirectionIcon
import dev.glasscast.app.ui.theme.GhostIconButton
import dev.glasscast.app.ui.theme.GlassColors
import dev.glasscast.app.ui.theme.GlassShapes
import dev.glasscast.app.ui.theme.LauncherAppIcon
import dev.glasscast.app.ui.theme.LocalGlassTint
import dev.glasscast.app.ui.theme.hairline
import dev.glasscast.app.ui.theme.quietFill
import dev.glasscast.app.ui.theme.tintWash
import kotlin.math.roundToInt

/** Rounded wash behind the focused arm / centre: near-capsule on a 62dp arm, soft square on the centre. */
internal val ArmShape: Shape = RoundedCornerShape(22.dp)

/**
 * Places a square of [size] dp centred on [center] (stage dp), plus a pixel [nudge]. All three are
 * read during layout, so springs driving them never recompose the caller.
 */
internal fun Modifier.placeCentered(
    size: () -> Float,
    center: () -> Offset,
    nudge: () -> IntOffset = { IntOffset.Zero },
): Modifier = layout { measurable, _ ->
    val px = size().dp.roundToPx().coerceAtLeast(0)
    val placeable = measurable.measure(Constraints.fixed(px, px))
    layout(px, px) {
        val c = center()
        val n = nudge()
        placeable.place(
            (c.x.dp.toPx() - px / 2f).roundToInt() + n.x,
            (c.y.dp.toPx() - px / 2f).roundToInt() + n.y,
        )
    }
}

/** Places a box over [rect] (stage dp), read during layout. */
internal fun Modifier.placeRect(rect: () -> Rect, nudge: () -> IntOffset = { IntOffset.Zero }): Modifier =
    layout { measurable, _ ->
        val r = rect()
        val w = r.width.dp.roundToPx().coerceAtLeast(0)
        val h = r.height.dp.roundToPx().coerceAtLeast(0)
        val placeable = measurable.measure(Constraints.fixed(w, h))
        layout(w, h) {
            val n = nudge()
            placeable.place(r.left.dp.roundToPx() + n.x, r.top.dp.roundToPx() + n.y)
        }
    }

internal operator fun Rect.plus(offset: Offset): Rect = translate(offset)

/** App icon, or a muted question mark for an uninstalled package. Fills its box. */
@Composable
internal fun AppGlyph(app: LaunchableApp?, iconFor: (LaunchableApp) -> ImageVector) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        if (app != null) {
            LauncherAppIcon(bitmap = app.icon, fallback = iconFor(app), modifier = Modifier.fillMaxSize())
        } else {
            Icon(
                PhosphorIcons.Regular.Question,
                contentDescription = null,
                tint = GlassColors.TextPrimary.copy(alpha = 0.4f),
                modifier = Modifier.fillMaxSize(0.6f),
            )
        }
    }
}

/** Direction glyph. Empty sides get a hairline ring with a faint fill so they read as tappable slots. */
@Composable
internal fun DirectionMarker(glyph: ImageVector, ring: Boolean, focused: Boolean, hovered: Boolean) {
    val tint = LocalGlassTint.current.color
    Box(
        Modifier
            .fillMaxSize()
            .then(
                when {
                    !ring -> Modifier
                    hovered -> Modifier.tintWash(CircleShape, 1.2f)
                    else -> Modifier.quietFill(CircleShape, 0.05f).hairline(CircleShape, 0.16f)
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            glyph,
            contentDescription = null,
            tint = when {
                focused || hovered -> tint
                ring -> GlassColors.TextPrimary.copy(alpha = 0.42f)
                else -> GlassColors.TextPrimary.copy(alpha = 0.38f)
            },
            modifier = Modifier.fillMaxSize(if (ring) 0.45f else 1f),
        )
    }
}

/** The `+` slot at the tip of the focused arm (or an empty focused centre). */
@Composable
internal fun AddTip(highlighted: Boolean, onClick: () -> Unit) {
    val tint = LocalGlassTint.current.color
    Box(
        Modifier
            .fillMaxSize()
            .clip(GlassShapes.Tile)
            .then(
                if (highlighted) Modifier.tintWash(GlassShapes.Tile, 1.3f)
                else Modifier.quietFill(GlassShapes.Tile, 0.05f).hairline(GlassShapes.Tile, 0.16f),
            )
            .clickable(onClickLabel = "Search apps to add", onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            PhosphorIcons.Regular.Plus,
            contentDescription = "Add app",
            tint = tint,
            modifier = Modifier.fillMaxSize(0.42f),
        )
    }
}

/** 2dp tint line marking where a tray app will be inserted. */
@Composable
internal fun InsertLine() {
    Box(Modifier.fillMaxSize().background(LocalGlassTint.current.color, CircleShape))
}

/** Unfocused side holding a module: just its tinted icon. */
@Composable
internal fun CompactSpecial(special: SpecialDirectionType) {
    Box(Modifier.fillMaxSize().quietFill(CircleShape, 0.05f), contentAlignment = Alignment.Center) {
        Icon(
            specialDirectionIcon(special),
            contentDescription = null,
            tint = LocalGlassTint.current.color,
            modifier = Modifier.fillMaxSize(0.62f),
        )
    }
}

/**
 * Focused side holding a module: icon, title, optional `Allow ›` and a ghost trash. A wide row on
 * vertical arms, a small stacked card on horizontal ones.
 */
@Composable
internal fun SpecialBadge(
    special: SpecialDirectionType,
    wide: Boolean,
    hasPermission: Boolean,
    onAllow: () -> Unit,
    onClear: () -> Unit,
) {
    val tint = LocalGlassTint.current.color
    val trash = @Composable {
        GhostIconButton(
            icon = PhosphorIcons.Regular.Trash,
            contentDescription = "Remove ${special.label}",
            onClick = onClear,
            size = 36.dp,
            iconSize = 16.dp,
        )
    }
    if (wide) {
        Row(
            Modifier.fillMaxSize().padding(start = 14.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(specialDirectionIcon(special), contentDescription = null, tint = tint, modifier = Modifier.size(24.dp))
            Column(Modifier.weight(1f)) {
                Text(special.label, color = GlassColors.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(special.subtitle, color = GlassColors.TextMuted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (!hasPermission) GhostTextAction(text = "Allow ›", color = tint, onClick = onAllow)
            trash()
        }
    } else {
        Column(
            Modifier.fillMaxSize().padding(top = 10.dp, start = 6.dp, end = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(specialDirectionIcon(special), contentDescription = null, tint = tint, modifier = Modifier.size(24.dp))
            Text(
                special.label,
                color = GlassColors.TextPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (!hasPermission) GhostTextAction(text = "Allow ›", color = tint, onClick = onAllow)
                trash()
            }
        }
    }
}

/** App label under the focused centre icon. */
@Composable
internal fun CenterLabel(text: String) {
    Text(
        text,
        color = GlassColors.TextPrimary,
        fontSize = 11.sp,
        fontWeight = FontWeight.Medium,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth(),
    )
}
