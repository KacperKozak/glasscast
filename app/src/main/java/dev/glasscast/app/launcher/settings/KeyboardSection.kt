package dev.glasscast.app.launcher.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import dev.glasscast.app.ui.theme.SettingsRow

/** GlassCast IME status; tapping switches to it when enabled, or opens IME settings to enable it. */
@Composable
internal fun KeyboardSection(
    keyboardEnabled: Boolean,
    onOpenImePicker: () -> Unit,
    onOpenImeSettings: () -> Unit,
) {
    Column(Modifier.fillMaxWidth()) {
        SettingsSectionLabel("Keyboard")
        Column(Modifier.padding(horizontal = SettingsRowInset)) {
            SettingsRow(
                "GlassCast keyboard",
                subtitle = if (keyboardEnabled) "Tap to switch keyboards" else "Turn it on in system settings",
                onClick = if (keyboardEnabled) onOpenImePicker else onOpenImeSettings,
                trailing = { StatusTrailing(if (keyboardEnabled) "Enabled" else "Enable", active = keyboardEnabled) },
            )
        }
    }
}
