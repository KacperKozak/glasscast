package dev.glasscast.app.launcher.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import dev.glasscast.app.ui.theme.SettingsRow

/** Contacts and Calendar access; rows only become tappable while access is still missing. */
@Composable
internal fun PermissionsSection(
    contactsAllowed: Boolean,
    calendarAllowed: Boolean,
    onAllowContacts: () -> Unit,
    onAllowCalendar: () -> Unit,
) {
    Column(Modifier.fillMaxWidth()) {
        SettingsSectionLabel("Permissions")
        Column(Modifier.padding(horizontal = SettingsRowInset)) {
            PermissionRow("Contacts", "Favorite contacts in folders", contactsAllowed, onAllowContacts)
            PermissionRow("Calendar", "Event dots and upcoming events", calendarAllowed, onAllowCalendar)
        }
    }
}

@Composable
private fun PermissionRow(title: String, subtitle: String, allowed: Boolean, onAllow: () -> Unit) {
    SettingsRow(
        title,
        subtitle = subtitle,
        onClick = if (allowed) null else onAllow,
        trailing = { StatusTrailing(if (allowed) "Allowed" else "Allow ›", active = allowed, showDot = false) },
    )
}
