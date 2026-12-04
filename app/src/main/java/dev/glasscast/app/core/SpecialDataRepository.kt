package dev.glasscast.app.core

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.CalendarContract
import android.provider.ContactsContract
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.content.ContextCompat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

data class FavoriteContact(
    val id: Long,
    val lookupUri: Uri,
    val name: String,
    val phoneNumber: String?,
    val photo: ImageBitmap?,
) {
    val initials: String
        get() = name.trim()
            .split(Regex("\\s+"))
            .filter { it.isNotEmpty() }
            .take(2)
            .joinToString("") { it.first().uppercase() }
            .ifEmpty { "?" }
}

data class UpcomingEvent(
    val eventId: Long,
    val title: String,
    val startMillis: Long,
    val badgeText: String,
    val detailLabel: String,
)

class SpecialDataRepository(private val context: Context) {
    private val _contacts = MutableStateFlow<List<FavoriteContact>>(emptyList())
    val contacts: StateFlow<List<FavoriteContact>> = _contacts.asStateFlow()

    private val _events = MutableStateFlow<List<UpcomingEvent>>(emptyList())
    val events: StateFlow<List<UpcomingEvent>> = _events.asStateFlow()

    private val _eventDots = MutableStateFlow<Map<LocalDate, List<Int>>>(emptyMap())
    val eventDots: StateFlow<Map<LocalDate, List<Int>>> = _eventDots.asStateFlow()

    fun hasContactsPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED

    fun hasCalendarPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED

    suspend fun refresh() = withContext(Dispatchers.IO) {
        if (hasContactsPermission()) {
            _contacts.value = runCatching { loadFavoriteContacts() }.getOrDefault(emptyList())
        }
        if (hasCalendarPermission()) {
            _events.value = runCatching { loadUpcomingEvents() }.getOrDefault(emptyList())
            val today = LocalDate.now()
            _eventDots.value = runCatching {
                loadEventDots(today.minusMonths(2).withDayOfMonth(1), today.plusMonths(4).withDayOfMonth(1))
            }.getOrDefault(emptyMap())
        }
    }

    suspend fun ensureEventDotsForRange(start: LocalDate, end: LocalDate) = withContext(Dispatchers.IO) {
        if (!hasCalendarPermission()) return@withContext
        val loaded = runCatching { loadEventDots(start, end) }.getOrDefault(emptyMap())
        if (loaded.isNotEmpty()) {
            _eventDots.value = _eventDots.value + loaded
        }
    }

    private fun loadFavoriteContacts(): List<FavoriteContact> {
        val resolver = context.contentResolver
        val result = mutableListOf<FavoriteContact>()
        val seenIds = mutableSetOf<Long>()

        fun query(selection: String?, sortOrder: String) {
            if (result.size >= 5) return
            val projection = arrayOf(
                ContactsContract.Contacts._ID,
                ContactsContract.Contacts.LOOKUP_KEY,
                ContactsContract.Contacts.DISPLAY_NAME_PRIMARY,
                ContactsContract.Contacts.HAS_PHONE_NUMBER,
            )
            resolver.query(
                ContactsContract.Contacts.CONTENT_URI,
                projection,
                selection,
                null,
                sortOrder,
            )?.use { cursor ->
                val idCol = cursor.getColumnIndex(ContactsContract.Contacts._ID)
                val keyCol = cursor.getColumnIndex(ContactsContract.Contacts.LOOKUP_KEY)
                val nameCol = cursor.getColumnIndex(ContactsContract.Contacts.DISPLAY_NAME_PRIMARY)
                val hasPhoneCol = cursor.getColumnIndex(ContactsContract.Contacts.HAS_PHONE_NUMBER)
                while (cursor.moveToNext() && result.size < 5) {
                    val id = cursor.getLong(idCol)
                    if (!seenIds.add(id)) continue
                    val name = cursor.getString(nameCol)?.takeIf { it.isNotBlank() } ?: continue
                    val lookupKey = cursor.getString(keyCol).orEmpty()
                    val lookupUri = ContactsContract.Contacts.getLookupUri(id, lookupKey)
                        ?: ContentUris.withAppendedId(ContactsContract.Contacts.CONTENT_URI, id)
                    val phone = if (cursor.getInt(hasPhoneCol) > 0) loadPrimaryPhone(id) else null
                    val photo = loadContactPhoto(id)
                    result += FavoriteContact(id, lookupUri, name, phone, photo)
                }
            }
        }

        // Starred favorites first, then fall back to contacts with phone numbers.
        query("${ContactsContract.Contacts.STARRED} = 1", "${ContactsContract.Contacts.DISPLAY_NAME_PRIMARY} ASC")
        if (result.isEmpty()) {
            query("${ContactsContract.Contacts.HAS_PHONE_NUMBER} = 1", "${ContactsContract.Contacts.DISPLAY_NAME_PRIMARY} ASC")
        }
        return result
    }

    private fun loadPrimaryPhone(contactId: Long): String? {
        return context.contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER),
            "${ContactsContract.CommonDataKinds.Phone.CONTACT_ID} = ?",
            arrayOf(contactId.toString()),
            "${ContactsContract.CommonDataKinds.Phone.IS_PRIMARY} DESC",
        )?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0)?.takeIf { it.isNotBlank() } else null
        }
    }

    private fun loadContactPhoto(contactId: Long): ImageBitmap? {
        val uri = ContentUris.withAppendedId(ContactsContract.Contacts.CONTENT_URI, contactId)
        return runCatching {
            ContactsContract.Contacts.openContactPhotoInputStream(context.contentResolver, uri, false)
                ?.use { stream -> BitmapFactory.decodeStream(stream)?.asImageBitmap() }
        }.getOrNull()
    }

    private fun loadUpcomingEvents(): List<UpcomingEvent> {
        val now = System.currentTimeMillis()
        val end = now + 14L * 24L * 60L * 60L * 1000L
        val builder = CalendarContract.Instances.CONTENT_URI.buildUpon()
        ContentUris.appendId(builder, now)
        ContentUris.appendId(builder, end)

        val zone = ZoneId.systemDefault()
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        val timeFmt = DateTimeFormatter.ofPattern("HH:mm", Locale.getDefault())
        val dayFmt = DateTimeFormatter.ofPattern("EEE", Locale.getDefault())

        val result = mutableListOf<UpcomingEvent>()
        val projection = arrayOf(
            CalendarContract.Instances.EVENT_ID,
            CalendarContract.Instances.TITLE,
            CalendarContract.Instances.BEGIN,
            CalendarContract.Instances.ALL_DAY,
        )
        context.contentResolver.query(
            builder.build(),
            projection,
            "${CalendarContract.Instances.END} >= ?",
            arrayOf(now.toString()),
            "${CalendarContract.Instances.BEGIN} ASC",
        )?.use { cursor ->
            val idCol = cursor.getColumnIndex(CalendarContract.Instances.EVENT_ID)
            val titleCol = cursor.getColumnIndex(CalendarContract.Instances.TITLE)
            val beginCol = cursor.getColumnIndex(CalendarContract.Instances.BEGIN)
            val allDayCol = cursor.getColumnIndex(CalendarContract.Instances.ALL_DAY)
            while (cursor.moveToNext() && result.size < 5) {
                val eventId = cursor.getLong(idCol)
                val title = cursor.getString(titleCol)?.takeIf { it.isNotBlank() } ?: "Untitled"
                val begin = cursor.getLong(beginCol)
                val allDay = cursor.getInt(allDayCol) == 1
                val zdt = Instant.ofEpochMilli(begin).atZone(zone)
                val isToday = zdt.toLocalDate() == today
                val badge = when {
                    allDay && isToday -> "Today"
                    allDay -> zdt.format(dayFmt)
                    isToday -> zdt.format(timeFmt)
                    else -> zdt.format(dayFmt)
                }
                val whenStr = if (allDay) badge else "$badge"
                val detail = if (isToday && !allDay) "${zdt.format(timeFmt)} · $title" else "$whenStr · $title"
                result += UpcomingEvent(eventId, title, begin, badge, detail)
            }
        }
        return result
    }

    private fun loadEventDots(startDate: LocalDate, endDate: LocalDate): Map<LocalDate, List<Int>> {
        val zone = ZoneId.systemDefault()
        val startMillis = startDate.atStartOfDay(zone).toInstant().toEpochMilli()
        val endMillis = endDate.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val builder = CalendarContract.Instances.CONTENT_URI.buildUpon()
        ContentUris.appendId(builder, startMillis)
        ContentUris.appendId(builder, endMillis)

        val dots = linkedMapOf<LocalDate, MutableList<Int>>()
        val projection = arrayOf(
            CalendarContract.Instances.BEGIN,
            CalendarContract.Instances.END,
            CalendarContract.Instances.ALL_DAY,
            CalendarContract.Instances.DISPLAY_COLOR,
        )
        context.contentResolver.query(
            builder.build(),
            projection,
            null,
            null,
            "${CalendarContract.Instances.BEGIN} ASC",
        )?.use { cursor ->
            val beginCol = cursor.getColumnIndex(CalendarContract.Instances.BEGIN)
            val endCol = cursor.getColumnIndex(CalendarContract.Instances.END)
            val allDayCol = cursor.getColumnIndex(CalendarContract.Instances.ALL_DAY)
            val colorCol = cursor.getColumnIndex(CalendarContract.Instances.DISPLAY_COLOR)
            val utc = ZoneId.of("UTC")
            while (cursor.moveToNext()) {
                val begin = cursor.getLong(beginCol)
                val end = cursor.getLong(endCol).coerceAtLeast(begin)
                val allDay = cursor.getInt(allDayCol) == 1
                val color = if (colorCol >= 0 && !cursor.isNull(colorCol)) cursor.getInt(colorCol) else 0xFF60A5FA.toInt()
                val eventZone = if (allDay) utc else zone
                val firstDay = Instant.ofEpochMilli(begin).atZone(eventZone).toLocalDate()
                val lastDay = Instant.ofEpochMilli((end - 1L).coerceAtLeast(begin)).atZone(eventZone).toLocalDate()
                var d = if (firstDay.isBefore(startDate)) startDate else firstDay
                val limit = if (lastDay.isAfter(endDate)) endDate else lastDay
                while (!d.isAfter(limit)) {
                    val list = dots.getOrPut(d) { mutableListOf() }
                    if (color !in list && list.size < 3) list += color
                    d = d.plusDays(1)
                }
            }
        }
        return dots
    }
}
