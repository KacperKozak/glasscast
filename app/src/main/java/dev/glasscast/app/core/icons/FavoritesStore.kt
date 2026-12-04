package dev.glasscast.app.core.icons

import android.content.Context
import dev.glasscast.app.core.LaunchableApp
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONException

class FavoritesStore(context: Context) {
    private val prefs = context.getSharedPreferences("glasscast_favorites", Context.MODE_PRIVATE)
    private val _favorites = MutableStateFlow(readFavorites())
    val favorites = _favorites.asStateFlow()

    fun isFavorite(packageName: String): Boolean = packageName in _favorites.value

    @Synchronized
    fun toggleFavorite(packageName: String): Boolean {
        val current = _favorites.value
        when {
            packageName in current -> save(current - packageName)
            current.size < MaxFavorites -> save(current + packageName)
            else -> return false
        }
        return true
    }

    @Synchronized
    fun seedIfNeeded(apps: List<LaunchableApp>) {
        if (apps.isEmpty() || prefs.contains(PackagesKey)) return

        val candidates = apps.distinctBy { it.packageName }
        val byIcon = candidates.groupBy(AppIconMapper::defaultIconId)
        val preferred = preferredIcons.mapNotNull { byIcon[it]?.firstOrNull() }
        save((preferred + candidates).map { it.packageName }.distinct().take(MaxFavorites))
    }

    private fun save(packages: List<String>) {
        prefs.edit().putString(PackagesKey, JSONArray(packages).toString()).apply()
        _favorites.value = packages
    }

    private fun readFavorites(): List<String> {
        val stored = prefs.getString(PackagesKey, null) ?: return emptyList()
        return try {
            val packages = JSONArray(stored)
            List(packages.length()) { packages.optString(it) }
                .filter { it.isNotBlank() }
                .distinct()
                .take(MaxFavorites)
        } catch (_: JSONException) {
            emptyList()
        }
    }

    companion object {
        const val MaxFavorites = 10
        private const val PackagesKey = "packages"
        private val preferredIcons = listOf(
            "phone", "chat", "globe", "camera", "calendar",
            "clock", "folder", "users", "gear", "cloud",
            "envelope", "map_pin", "music",
        )
    }
}
