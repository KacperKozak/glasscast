package dev.glasscast.app.core

/**
 * Searchable Android Settings pages (Raycast-style). Each entry opens [action] as an Intent action;
 * hidden actions that a ROM lacks fall back to the main Settings screen at launch time.
 */
data class SystemSettingEntry(
    val title: String,
    val action: String,
    val keywords: List<String>,
)

object SystemSettingsCatalog {
    const val ID_PREFIX = "android:"

    val entries: List<SystemSettingEntry> = listOf(
        SystemSettingEntry("Settings", "android.settings.SETTINGS", listOf("system", "preferences", "android")),
        SystemSettingEntry("Wi-Fi", "android.settings.WIFI_SETTINGS", listOf("wifi", "wireless", "network", "internet")),
        SystemSettingEntry("Network & internet", "android.settings.WIRELESS_SETTINGS", listOf("mobile", "sim", "data", "hotspot", "tethering", "internet", "cellular")),
        SystemSettingEntry("Bluetooth", "android.settings.BLUETOOTH_SETTINGS", listOf("headphones", "pair", "devices", "earbuds")),
        SystemSettingEntry("Airplane mode", "android.settings.AIRPLANE_MODE_SETTINGS", listOf("flight", "plane")),
        SystemSettingEntry("Mobile data usage", "android.settings.DATA_USAGE_SETTINGS", listOf("data", "usage", "cellular", "limit")),
        SystemSettingEntry("VPN", "android.settings.VPN_SETTINGS", listOf("proxy", "private")),
        SystemSettingEntry("NFC", "android.settings.NFC_SETTINGS", listOf("contactless", "tap to pay", "connected")),
        SystemSettingEntry("Cast", "android.settings.CAST_SETTINGS", listOf("screen", "mirror", "chromecast", "tv")),
        SystemSettingEntry("Notifications", "android.settings.NOTIFICATION_SETTINGS", listOf("notification", "alerts", "badges", "lock screen")),
        SystemSettingEntry("Notification history", "android.settings.NOTIFICATION_HISTORY", listOf("notification", "dismissed", "history")),
        SystemSettingEntry("Do Not Disturb", "android.settings.ZEN_MODE_SETTINGS", listOf("dnd", "silence", "focus", "modes", "quiet")),
        SystemSettingEntry("Apps", "android.settings.MANAGE_APPLICATIONS_SETTINGS", listOf("applications", "installed", "uninstall", "permissions", "app info")),
        SystemSettingEntry("Default apps", "android.settings.MANAGE_DEFAULT_APPS_SETTINGS", listOf("browser", "launcher", "home", "sms", "phone")),
        SystemSettingEntry("Battery", "android.intent.action.POWER_USAGE_SUMMARY", listOf("power", "usage", "charging", "percentage")),
        SystemSettingEntry("Battery saver", "android.settings.BATTERY_SAVER_SETTINGS", listOf("power", "saver", "low power")),
        SystemSettingEntry("Display", "android.settings.DISPLAY_SETTINGS", listOf("brightness", "screen", "timeout", "font", "refresh rate", "rotate")),
        SystemSettingEntry("Dark theme", "android.settings.DARK_THEME_SETTINGS", listOf("dark mode", "night", "theme")),
        SystemSettingEntry("Night Light", "android.settings.NIGHT_DISPLAY_SETTINGS", listOf("blue light", "warm", "night")),
        SystemSettingEntry("Sound & vibration", "android.settings.SOUND_SETTINGS", listOf("volume", "ringtone", "vibration", "audio", "haptics")),
        SystemSettingEntry("Storage", "android.settings.INTERNAL_STORAGE_SETTINGS", listOf("space", "disk", "memory", "free up")),
        SystemSettingEntry("Security", "android.settings.SECURITY_SETTINGS", listOf("lock", "screen lock", "fingerprint", "face unlock", "pin", "password")),
        SystemSettingEntry("Privacy", "android.settings.PRIVACY_SETTINGS", listOf("permissions", "permission manager", "camera", "microphone")),
        SystemSettingEntry("Location", "android.settings.LOCATION_SOURCE_SETTINGS", listOf("gps", "location")),
        SystemSettingEntry("Accessibility", "android.settings.ACCESSIBILITY_SETTINGS", listOf("talkback", "a11y", "magnification", "captions")),
        SystemSettingEntry("Languages", "android.settings.LOCALE_SETTINGS", listOf("language", "locale", "region")),
        SystemSettingEntry("Keyboards", "android.settings.INPUT_METHOD_SETTINGS", listOf("keyboard", "input", "ime", "gboard")),
        SystemSettingEntry("Date & time", "android.settings.DATE_SETTINGS", listOf("clock", "time zone", "timezone")),
        SystemSettingEntry("Passwords & accounts", "android.settings.SYNC_SETTINGS", listOf("accounts", "sync", "google account", "autofill")),
        SystemSettingEntry("Developer options", "android.settings.APPLICATION_DEVELOPMENT_SETTINGS", listOf("developer", "usb debugging", "adb", "debug")),
        SystemSettingEntry("About phone", "android.settings.DEVICE_INFO_SETTINGS", listOf("about", "build number", "model", "imei", "device")),
        SystemSettingEntry("System update", "android.settings.SYSTEM_UPDATE_SETTINGS", listOf("update", "software", "upgrade")),
        SystemSettingEntry("Usage access", "android.settings.USAGE_ACCESS_SETTINGS", listOf("usage", "screen time")),
    )

    /** Best entries for [query], most relevant first. Blank queries match nothing. */
    fun search(query: String, limit: Int = 5): List<SystemSettingEntry> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return emptyList()
        return entries.mapNotNull { entry -> score(q, entry)?.let { entry to it } }
            .sortedByDescending { it.second }
            .take(limit)
            .map { it.first }
    }

    private fun score(q: String, entry: SystemSettingEntry): Int? {
        val title = entry.title.lowercase()
        val titleScore = when {
            title == q -> 1000
            title.startsWith(q) -> 800
            title.split(' ', '-', '&').any { it.startsWith(q) } -> 650
            else -> 0
        }
        val keywordScore = when {
            entry.keywords.any { it == q } -> 600
            entry.keywords.any { kw -> kw.startsWith(q) || kw.split(' ').any { it.startsWith(q) } } -> 500
            // "wifi settings", "battery usage": every word hits the title or a keyword.
            q.contains(' ') && q.split(' ').filter { it.isNotBlank() }.all { word ->
                word == "settings" || title.contains(word) || entry.keywords.any { it.contains(word) }
            } -> 450
            else -> 0
        }
        // Short queries only match on word starts to avoid noisy hits like "a" → everything.
        val best = maxOf(titleScore, keywordScore)
        return best.takeIf { it > 0 && (q.length >= 2 || titleScore >= 800) }
    }
}
