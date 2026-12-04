package dev.glasscast.app.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/** A user-selectable accent tint that drives every highlight in the launcher and keyboard. */
@Immutable
data class GlassTint(val id: String, val name: String, val color: Color)

object TintPalette {
    val Glacier = GlassTint("glacier", "Glacier", Color(0xFF7CE8FF))
    val Lilac = GlassTint("lilac", "Lilac", Color(0xFFB8A4FF))
    val Rose = GlassTint("rose", "Rose", Color(0xFFFF9EB1))
    val Amber = GlassTint("amber", "Amber", Color(0xFFFFCF8A))
    val Sage = GlassTint("sage", "Sage", Color(0xFF9FE3B4))
    val Mist = GlassTint("mist", "Mist", Color(0xFFE3E7EF))

    val all = listOf(Glacier, Lilac, Rose, Amber, Sage, Mist)

    fun byId(id: String?): GlassTint = all.firstOrNull { it.id == id } ?: Glacier
}

/** Current (animated) tint. Read `LocalGlassTint.current.color` for accent-coloured UI. */
val LocalGlassTint = staticCompositionLocalOf { TintPalette.Glacier }
