package com.example.util

import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.CalendarContract
import android.provider.ContactsContract
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class LocalContactEntry(
    val id: Long,
    val name: String,
    val phone: String?,
    val address: String?
)

data class LocalCalendarEvent(
    val id: Long,
    val title: String,
    val startMillis: Long,
    val location: String?
)

object LocalContactsCalendarHelper {

    suspend fun loadLocalContacts(context: Context): List<LocalContactEntry> =
        withContext(Dispatchers.IO) {
            runCatching {
                val resolver = context.contentResolver
                val namesById = linkedMapOf<Long, String>()

                resolver.query(
                    ContactsContract.Contacts.CONTENT_URI,
                    arrayOf(
                        ContactsContract.Contacts._ID,
                        ContactsContract.Contacts.DISPLAY_NAME_PRIMARY
                    ),
                    null,
                    null,
                    "${ContactsContract.Contacts.DISPLAY_NAME_PRIMARY} COLLATE NOCASE ASC"
                )?.use { cursor ->
                    val idIdx = cursor.getColumnIndex(ContactsContract.Contacts._ID)
                    val nameIdx = cursor.getColumnIndex(ContactsContract.Contacts.DISPLAY_NAME_PRIMARY)
                    while (cursor.moveToNext()) {
                        if (idIdx < 0 || nameIdx < 0) continue
                        val id = cursor.getLong(idIdx)
                        val name = cursor.getString(nameIdx)?.trim().orEmpty()
                        if (name.isNotEmpty()) {
                            namesById[id] = name
                        }
                    }
                }

                if (namesById.isEmpty()) return@withContext emptyList()

                val phonesById = HashMap<Long, String>()
                resolver.query(
                    ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                    arrayOf(
                        ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
                        ContactsContract.CommonDataKinds.Phone.NUMBER
                    ),
                    null,
                    null,
                    null
                )?.use { cursor ->
                    val idIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.CONTACT_ID)
                    val numIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                    while (cursor.moveToNext()) {
                        if (idIdx < 0 || numIdx < 0) continue
                        val id = cursor.getLong(idIdx)
                        val num = cursor.getString(numIdx)?.trim().orEmpty()
                        if (num.isNotEmpty() && !phonesById.containsKey(id)) {
                            phonesById[id] = num
                        }
                    }
                }

                val addressesById = HashMap<Long, String>()
                resolver.query(
                    ContactsContract.CommonDataKinds.StructuredPostal.CONTENT_URI,
                    arrayOf(
                        ContactsContract.CommonDataKinds.StructuredPostal.CONTACT_ID,
                        ContactsContract.CommonDataKinds.StructuredPostal.FORMATTED_ADDRESS
                    ),
                    null,
                    null,
                    null
                )?.use { cursor ->
                    val idIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.StructuredPostal.CONTACT_ID)
                    val addrIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.StructuredPostal.FORMATTED_ADDRESS)
                    while (cursor.moveToNext()) {
                        if (idIdx < 0 || addrIdx < 0) continue
                        val id = cursor.getLong(idIdx)
                        val addr = cursor.getString(addrIdx)?.replace("\n", ", ")?.trim().orEmpty()
                        if (addr.isNotEmpty() && !addressesById.containsKey(id)) {
                            addressesById[id] = addr
                        }
                    }
                }

                namesById.mapNotNull { (id, name) ->
                    val phone = phonesById[id]
                    val address = addressesById[id]
                    if (phone == null && address == null) return@mapNotNull null
                    LocalContactEntry(
                        id = id,
                        name = name,
                        phone = phone,
                        address = address
                    )
                }.sortedWith(
                    compareByDescending<LocalContactEntry> { it.address != null }
                        .thenBy { it.name.lowercase() }
                )
            }.getOrDefault(emptyList())
        }

    suspend fun loadUpcomingCalendarEvents(
        context: Context,
        daysAhead: Int = 7
    ): List<LocalCalendarEvent> = withContext(Dispatchers.IO) {
        runCatching {
            val now = System.currentTimeMillis()
            val end = now + daysAhead.toLong() * 24L * 60L * 60L * 1000L
            val builder = CalendarContract.Instances.CONTENT_URI.buildUpon()
            ContentUris.appendId(builder, now - 30L * 60L * 1000L)
            ContentUris.appendId(builder, end)

            val results = mutableListOf<LocalCalendarEvent>()
            val projection = arrayOf(
                CalendarContract.Instances.EVENT_ID,
                CalendarContract.Instances.TITLE,
                CalendarContract.Instances.BEGIN,
                CalendarContract.Instances.EVENT_LOCATION
            )
            context.contentResolver.query(
                builder.build(),
                projection,
                null,
                null,
                "${CalendarContract.Instances.BEGIN} ASC"
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndex(CalendarContract.Instances.EVENT_ID)
                val titleIdx = cursor.getColumnIndex(CalendarContract.Instances.TITLE)
                val beginIdx = cursor.getColumnIndex(CalendarContract.Instances.BEGIN)
                val locIdx = cursor.getColumnIndex(CalendarContract.Instances.EVENT_LOCATION)
                while (cursor.moveToNext() && results.size < 40) {
                    if (idIdx < 0 || beginIdx < 0) continue
                    val title = if (titleIdx >= 0) {
                        cursor.getString(titleIdx)?.trim().orEmpty().ifEmpty { "Evento" }
                    } else {
                        "Evento"
                    }
                    val location = if (locIdx >= 0) {
                        cursor.getString(locIdx)?.trim()?.takeIf { it.isNotEmpty() }
                    } else {
                        null
                    }
                    results.add(
                        LocalCalendarEvent(
                            id = cursor.getLong(idIdx),
                            title = title,
                            startMillis = cursor.getLong(beginIdx),
                            location = location
                        )
                    )
                }
            }
            results
        }.getOrDefault(emptyList())
    }

    fun openDialer(context: Context, phoneNumber: String): Boolean {
        val cleaned = phoneNumber.trim()
        if (cleaned.isEmpty()) return false
        return runCatching {
            val intent = Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", cleaned, null)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    fun openCreateCalendarEvent(context: Context): Boolean {
        return runCatching {
            val intent = Intent(Intent.ACTION_INSERT)
                .setData(CalendarContract.Events.CONTENT_URI)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }
}
