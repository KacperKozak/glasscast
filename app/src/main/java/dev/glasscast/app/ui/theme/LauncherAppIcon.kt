package dev.glasscast.app.ui.theme

import androidx.compose.foundation.Image
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector

/**
 * Shared app/folder icon renderer: draws the real app [bitmap] (rounded) when available,
 * otherwise the tinted vector [fallback].
 */
@Composable
internal fun LauncherAppIcon(
    bitmap: ImageBitmap?,
    fallback: ImageVector,
    modifier: Modifier = Modifier,
    label: String? = null,
    tint: Color = GlassColors.TextPrimary,
) {
    if (bitmap != null) {
        Image(bitmap, contentDescription = label, modifier = modifier.clip(RoundedCornerShape(28)))
    } else {
        Icon(fallback, contentDescription = label, tint = tint, modifier = modifier)
    }
}
