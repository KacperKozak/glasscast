package dev.glasscast.app.core.settings

import android.content.Context
import dev.glasscast.app.ui.theme.GlassTint
import dev.glasscast.app.ui.theme.TintPalette
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Persists appearance preferences (currently the accent tint). */
class AppearanceStore(context: Context) {
    private val preferences = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val currentTint = MutableStateFlow(TintPalette.byId(preferences.getString(KEY_TINT, null)))
    val tint: StateFlow<GlassTint> = currentTint.asStateFlow()

    fun setTint(tint: GlassTint) {
        if (currentTint.value == tint) return
        preferences.edit().putString(KEY_TINT, tint.id).apply()
        currentTint.value = tint
    }

    private companion object {
        const val PREFS = "glasscast_appearance"
        const val KEY_TINT = "tint_id"
    }
}
