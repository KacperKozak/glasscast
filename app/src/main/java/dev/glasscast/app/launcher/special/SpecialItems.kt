package dev.glasscast.app.launcher.special

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import com.adamglin.PhosphorIcons
import com.adamglin.phosphoricons.Regular
import com.adamglin.phosphoricons.regular.CalendarBlank
import com.adamglin.phosphoricons.regular.ClipboardText
import com.adamglin.phosphoricons.regular.Users
import dev.glasscast.app.core.ClipItem
import dev.glasscast.app.core.ClipboardStore
import dev.glasscast.app.core.SpecialDataRepository
import dev.glasscast.app.core.FavoriteContact
import dev.glasscast.app.core.UpcomingEvent
import dev.glasscast.app.core.icons.SpecialDirectionType

internal data class SpecialGestureItem(
    val label: String,
    val badgeText: String? = null,
    val bitmap: ImageBitmap? = null,
    val icon: ImageVector? = null,
    val onTrigger: () -> Unit,
)

internal fun specialDirectionIcon(type: SpecialDirectionType): ImageVector = when (type) {
    SpecialDirectionType.FAVORITE_CONTACTS -> PhosphorIcons.Regular.Users
    SpecialDirectionType.UPCOMING_EVENTS -> PhosphorIcons.Regular.CalendarBlank
    SpecialDirectionType.RECENT_CLIPBOARD -> PhosphorIcons.Regular.ClipboardText
}

/** Snapshot of the data a special direction can show, plus the actions its items trigger. */
internal class SpecialItemsSource(
    val hasContactsPermission: () -> Boolean,
    val hasCalendarPermission: () -> Boolean,
    val contacts: List<FavoriteContact>,
    val upcomingEvents: List<UpcomingEvent>,
    val clipboardItems: List<ClipItem>,
    val onRequestPermission: (SpecialDirectionType) -> Unit,
    val onOpenContact: (FavoriteContact) -> Unit,
    val onOpenEvent: (UpcomingEvent) -> Unit,
    val onCopyText: (String) -> Unit,
    val onToast: (String) -> Unit,
)

@Composable
internal fun rememberSpecialItemsSource(
    specialDataRepository: SpecialDataRepository,
    clipboardStore: ClipboardStore,
    onRequestPermission: (SpecialDirectionType) -> Unit,
    onOpenContact: (FavoriteContact) -> Unit,
    onOpenEvent: (UpcomingEvent) -> Unit,
    onToast: (String) -> Unit,
): SpecialItemsSource {
    val contacts by specialDataRepository.contacts.collectAsState()
    val upcomingEvents by specialDataRepository.events.collectAsState()
    val clipboardItems by clipboardStore.items.collectAsState()
    return SpecialItemsSource(
        hasContactsPermission = specialDataRepository::hasContactsPermission,
        hasCalendarPermission = specialDataRepository::hasCalendarPermission,
        contacts = contacts,
        upcomingEvents = upcomingEvents,
        clipboardItems = clipboardItems,
        onRequestPermission = onRequestPermission,
        onOpenContact = onOpenContact,
        onOpenEvent = onOpenEvent,
        onCopyText = clipboardStore::copyToSystem,
        onToast = onToast,
    )
}

internal fun specialItemsFor(type: SpecialDirectionType, source: SpecialItemsSource): List<SpecialGestureItem> {
    val icon = specialDirectionIcon(type)
    fun single(label: String, onTrigger: () -> Unit) = listOf(SpecialGestureItem(label = label, icon = icon, onTrigger = onTrigger))

    return when (type) {
        SpecialDirectionType.FAVORITE_CONTACTS -> when {
            !source.hasContactsPermission() -> single("Allow Contacts") { source.onRequestPermission(type) }
            source.contacts.isEmpty() -> single("No favorite contacts") {
                source.onToast("Star contacts in Phone to see them here")
            }
            else -> source.contacts.map { contact ->
                SpecialGestureItem(
                    label = contact.name,
                    badgeText = if (contact.photo == null) contact.initials else null,
                    bitmap = contact.photo,
                    icon = icon,
                    onTrigger = { source.onOpenContact(contact) },
                )
            }
        }
        SpecialDirectionType.UPCOMING_EVENTS -> when {
            !source.hasCalendarPermission() -> single("Allow Calendar") { source.onRequestPermission(type) }
            source.upcomingEvents.isEmpty() -> single("No upcoming events") {
                source.onToast("No upcoming calendar events")
            }
            else -> source.upcomingEvents.map { event ->
                SpecialGestureItem(
                    label = event.detailLabel,
                    badgeText = event.badgeText,
                    icon = icon,
                    onTrigger = { source.onOpenEvent(event) },
                )
            }
        }
        SpecialDirectionType.RECENT_CLIPBOARD -> {
            val recent = source.clipboardItems.take(5)
            if (recent.isEmpty()) {
                single("Clipboard empty") { source.onToast("Clipboard is empty") }
            } else {
                recent.mapIndexed { idx, item ->
                    val clean = item.text.trim().replace("\n", " ")
                    SpecialGestureItem(
                        label = clean.take(40),
                        badgeText = "#${idx + 1}",
                        icon = icon,
                        onTrigger = {
                            source.onCopyText(item.text)
                            source.onToast("Copied: ${clean.take(24)}")
                        },
                    )
                }
            }
        }
    }
}
