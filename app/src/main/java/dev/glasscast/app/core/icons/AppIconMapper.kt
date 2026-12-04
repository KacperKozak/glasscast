package dev.glasscast.app.core.icons

import android.content.Context
import dev.glasscast.app.core.LaunchableApp
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

class AppIconMapper(context: Context) {
    private val prefs = context.getSharedPreferences("glasscast_app_icons", Context.MODE_PRIVATE)
    private val _overrides = MutableStateFlow(prefs.all.mapNotNull { (key, value) ->
        (value as? String)?.let { key to it }
    }.toMap())
    val overrides = _overrides.asStateFlow()

    @Synchronized
    fun setOverride(packageName: String, iconId: String?) {
        if (iconId != null && PhosphorCatalog[iconId] == null) return

        _overrides.value = if (iconId == null) {
            prefs.edit().remove(packageName).apply()
            _overrides.value - packageName
        } else {
            prefs.edit().putString(packageName, iconId).apply()
            _overrides.value + (packageName to iconId)
        }
    }

    companion object {
        private val separators = Regex("[^a-z0-9]+")
        private val packageIcons = mapOf(
            "com.google.android.apps.docs" to "cloud",
            "com.google.android.apps.youtube.music" to "music",
            "com.google.android.apps.walletnfcrel" to "wallet",
            "com.google.android.googlequicksearchbox" to "globe",
            "com.google.android.gm" to "envelope",
            "com.android.vending" to "shopping_bag",
        )
        private val appKinds = listOf(
            "camera" to setOf("camera", "camera2", "gcam"),
            "phone" to setOf("phone", "dialer", "telephone"),
            "chat" to setOf("messages", "messaging", "whatsapp", "telegram", "slack", "discord", "signal", "messenger", "sms"),
            "globe" to setOf("browser", "chrome", "firefox", "brave", "safari", "opera", "vivaldi", "edge"),
            "calendar" to setOf("calendar", "agenda"),
            "clock" to setOf("clock", "deskclock"),
            "calculator" to setOf("calculator"),
            "image" to setOf("photos", "gallery", "gallery3d"),
            "music" to setOf("spotify", "music", "soundcloud", "tidal", "podcast", "podcasts"),
            "play" to setOf("youtube", "video", "netflix", "vlc", "vimeo"),
            "map_pin" to setOf("maps", "navigation", "waze"),
            "cloud" to setOf("drive", "cloud", "dropbox", "onedrive"),
            "folder" to setOf("files", "filemanager", "documentsui"),
            "envelope" to setOf("gmail", "mail", "email", "outlook", "protonmail", "thunderbird"),
            "gear" to setOf("settings"),
            "users" to setOf("contacts"),
            "note" to setOf("notes", "keep", "notion", "onenote", "evernote"),
            "terminal" to setOf("terminal", "termux"),
            "cloud_sun" to setOf("weather"),
            "wallet" to setOf("wallet"),
            "game_controller" to setOf("games", "gaming"),
            "shopping_bag" to setOf("store", "shopping", "amazon"),
            "heart" to setOf("health", "fitness", "fit"),
        )

        fun iconFor(app: LaunchableApp, overrideId: String?): PhosphorIcon =
            overrideId?.let(PhosphorCatalog::get)
                ?: PhosphorCatalog[defaultIconId(app)]
                ?: checkNotNull(PhosphorCatalog["squares_four"])

        fun defaultIconId(app: LaunchableApp): String {
            packageIcons[app.packageName]?.let { return it }
            val labelTokens = app.label.lowercase().split(separators).toSet()
            val packageTokens = app.packageName.lowercase().split(separators).toSet()
            return matchKind(labelTokens) ?: matchKind(packageTokens) ?: "squares_four"
        }

        private fun matchKind(tokens: Set<String>): String? =
            appKinds.firstOrNull { (_, keywords) -> tokens.any(keywords::contains) }?.first
    }
}
