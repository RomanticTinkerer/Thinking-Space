package com.openthinking.blankassistant.events

import android.Manifest
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.provider.CalendarContract.Calendars
import android.provider.CalendarContract.Events
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.openthinking.blankassistant.R
import com.openthinking.blankassistant.storage.AppSettings
import com.openthinking.blankassistant.storage.MemoryMeta
import com.openthinking.blankassistant.ui.OtsTheme
import org.json.JSONArray
import org.json.JSONObject
import timber.log.Timber
import java.time.ZoneId
import kotlin.concurrent.thread

/**
 * Adds events to the chosen calendar.
 * If 3 or fewer events and a calendar is chosen, it runs invisibly.
 * If more than 3 events or no calendar is chosen, it shows a review sheet.
 * Events already in that calendar (same title, overlapping time) are skipped.
 */
class AddEventActivity : ComponentActivity() {
    private var events: List<CalendarEvent> = emptyList()

    private val ask = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { granted ->
        if (granted.values.all { it }) startFlow() else fallback()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        events = intent.getStringExtra(EXTRA_EVENTS)?.let(::fromJson).orEmpty()
        if (events.isEmpty()) return finish()
        if (PERMISSIONS.all { checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }) {
            startFlow()
        } else {
            ask.launch(PERMISSIONS)
        }
    }

    private fun startFlow() {
        val calendars = queryWritableCalendars()
        if (calendars.isEmpty()) {
            fallback()
            return
        }

        var chosenId = AppSettings.calendarId(this)
        if (chosenId != -1L && calendars.none { it.id == chosenId }) {
            chosenId = -1L
        }
        if (chosenId == -1L && calendars.size == 1) {
            chosenId = calendars.first().id
            AppSettings.setCalendarId(this, chosenId)
        }

        if (events.size > 3 || chosenId == -1L) {
            showReviewSheet(calendars, chosenId)
        } else {
            insertEvents(chosenId, events)
        }
    }

    private fun showReviewSheet(calendars: List<CalendarInfo>, chosenId: Long) {
        val initialId = if (chosenId != -1L) chosenId else calendars.first().id
        setContent {
            OtsTheme {
                ReviewSheet(
                    events = events,
                    calendars = calendars,
                    initialCalendarId = initialId,
                    onDismiss = ::finish,
                    onAdd = { pickedCalendarId, toAdd ->
                        AppSettings.setCalendarId(this, pickedCalendarId)
                        insertEvents(pickedCalendarId, toAdd)
                    },
                )
            }
        }
    }

    private fun insertEvents(calendarId: Long, toInsert: List<CalendarEvent>) {
        if (toInsert.isEmpty()) {
            finish()
            return
        }
        thread {
            val writeNotes = AppSettings.calendarNotes(this)
            val existing = runCatching { existingEvents(calendarId, toInsert) }
                .onFailure { Timber.e(it, "Could not check for duplicates") }
                .getOrDefault(emptyList())
            val newEvents = toInsert.filterNot { isDuplicate(it, existing) }
            val skipped = toInsert.size - newEvents.size
            val added = if (newEvents.isEmpty()) 0 else runCatching { insertIntoCalendar(calendarId, newEvents, writeNotes) }
                .onFailure { Timber.e(it, "Could not add events") }
                .getOrDefault(0)
            runOnUiThread {
                when {
                    added > 0 -> {
                        val message = if (skipped > 0) {
                            resources.getString(R.string.msg_events_added_skipped, added, skipped)
                        } else {
                            resources.getQuantityString(R.plurals.msg_events_added, added, added)
                        }
                        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
                        finish()
                    }
                    newEvents.isEmpty() -> {
                        Toast.makeText(this, R.string.msg_events_already_added, Toast.LENGTH_SHORT).show()
                        finish()
                    }
                    else -> fallback()
                }
            }
        }
    }

    /** Events already in [calendarId] whose start or end touches the candidates' window. */
    private fun existingEvents(calendarId: Long, candidates: List<CalendarEvent>): List<ExistingEvent> {
        val from = candidates.minOf { it.start }
        val to = candidates.maxOf { maxOf(it.end, it.start + 1) }
        val list = mutableListOf<ExistingEvent>()
        contentResolver.query(
            Events.CONTENT_URI,
            arrayOf(Events.TITLE, Events.DTSTART, Events.DTEND, Events.ALL_DAY),
            "${Events.CALENDAR_ID} = ? AND ${Events.DELETED} != 1 AND ${Events.DTEND} > ? AND ${Events.DTSTART} < ?",
            arrayOf(calendarId.toString(), from.toString(), to.toString()),
            null,
        )?.use { cursor ->
            while (cursor.moveToNext()) {
                list += ExistingEvent(
                    title = cursor.getString(0).orEmpty(),
                    start = cursor.getLong(1),
                    end = cursor.getLong(2),
                    allDay = cursor.getInt(3) == 1,
                )
            }
        }
        return list
    }

    private fun insertIntoCalendar(calendarId: Long, toInsert: List<CalendarEvent>, writeNotes: Boolean): Int {
        var count = 0
        for (e in toInsert) {
            val values = ContentValues().apply {
                put(Events.CALENDAR_ID, calendarId)
                put(Events.TITLE, e.title)
                put(Events.DTSTART, e.start)
                put(Events.DTEND, e.end)
                put(Events.ALL_DAY, if (e.allDay) 1 else 0)
                put(Events.EVENT_TIMEZONE, if (e.allDay) "UTC" else ZoneId.systemDefault().id)
                e.location?.let { put(Events.EVENT_LOCATION, it) }
                if (writeNotes && e.notes.isNotBlank()) {
                    put(Events.DESCRIPTION, e.notes)
                }
            }
            val uri = contentResolver.insert(Events.CONTENT_URI, values) ?: continue
            count++
            // Remember it, so moving this memory's reminder later moves the event too.
            intent.getStringExtra(EXTRA_BASE)?.let { MemoryMeta(this).linkEvent(it, ContentUris.parseId(uri)) }
        }
        return count
    }

    private fun queryWritableCalendars(): List<CalendarInfo> {
        val list = mutableListOf<CalendarInfo>()
        contentResolver.query(
            Calendars.CONTENT_URI,
            arrayOf(Calendars._ID, Calendars.CALENDAR_DISPLAY_NAME, Calendars.ACCOUNT_NAME),
            "${Calendars.VISIBLE} = 1 AND ${Calendars.CALENDAR_ACCESS_LEVEL} >= ?",
            arrayOf(Calendars.CAL_ACCESS_CONTRIBUTOR.toString()),
            null,
        )?.use { cursor ->
            while (cursor.moveToNext()) {
                list += CalendarInfo(
                    id = cursor.getLong(0),
                    displayName = cursor.getString(1).orEmpty(),
                    accountName = cursor.getString(2).orEmpty(),
                )
            }
        }
        return list
    }

    private fun fallback() {
        val first = events.firstOrNull()
        if (first != null) {
            try {
                startActivity(first.toIntent())
            } catch (e: Exception) {
                Timber.w(e, "No calendar app")
                Toast.makeText(this, R.string.msg_no_calendar, Toast.LENGTH_SHORT).show()
            }
        }
        finish()
    }

    companion object {
        private const val EXTRA_EVENTS = "events"
        private const val EXTRA_BASE = "base"
        private val PERMISSIONS = arrayOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR)

        /** [base] is the memory the events came from, or null when there is none. */
        fun intent(context: Context, events: List<CalendarEvent>, base: String?): Intent =
            Intent(context, AddEventActivity::class.java).putExtra(EXTRA_EVENTS, toJson(events)).putExtra(EXTRA_BASE, base)

        private fun toJson(events: List<CalendarEvent>) = JSONArray(events.map {
            JSONObject()
                .put("title", it.title).put("start", it.start).put("end", it.end).put("allDay", it.allDay)
                .put("location", it.location).put("notes", it.notes)
        }).toString()

        private fun fromJson(json: String): List<CalendarEvent> {
            val array = JSONArray(json)
            return List(array.length()) {
                val o = array.getJSONObject(it)
                CalendarEvent(
                    o.getString("title"), o.getLong("start"), o.getLong("end"), o.getBoolean("allDay"),
                    o.optString("location").takeIf { l -> l.isNotEmpty() && l != "null" }, o.optString("notes"),
                )
            }
        }
    }
}

private data class CalendarInfo(val id: Long, val displayName: String, val accountName: String)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReviewSheet(
    events: List<CalendarEvent>,
    calendars: List<CalendarInfo>,
    initialCalendarId: Long,
    onDismiss: () -> Unit,
    onAdd: (pickedCalendarId: Long, toAdd: List<CalendarEvent>) -> Unit,
) {
    val now = remember(events) { System.currentTimeMillis() }
    var checked by rememberSaveable {
        mutableStateOf(BooleanArray(events.size) { events[it].start >= now })
    }
    var selectedCalendarId by rememberSaveable { mutableStateOf(initialCalendarId) }
    var calendarMenuExpanded by remember { mutableStateOf(false) }
    var isAdding by remember { mutableStateOf(false) }

    val selectedCount = checked.count { it }
    val selectedCalendar = calendars.firstOrNull { it.id == selectedCalendarId } ?: calendars.firstOrNull()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text("Add to calendar", style = MaterialTheme.typography.titleLargeEmphasized)

            if (calendars.size > 1) {
                Box(modifier = Modifier.fillMaxWidth()) {
                    Surface(
                        onClick = { calendarMenuExpanded = true },
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "Calendar",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                Text(
                                    selectedCalendar?.let {
                                        if (it.accountName.isNotEmpty()) "${it.displayName} (${it.accountName})" else it.displayName
                                    } ?: "Pick a calendar",
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                            }
                            Icon(Icons.Rounded.ArrowDropDown, contentDescription = null)
                        }
                    }
                    DropdownMenu(
                        expanded = calendarMenuExpanded,
                        onDismissRequest = { calendarMenuExpanded = false },
                    ) {
                        calendars.forEach { cal ->
                            DropdownMenuItem(
                                text = {
                                    Column {
                                        Text(cal.displayName, style = MaterialTheme.typography.bodyMedium)
                                        if (cal.accountName.isNotEmpty()) {
                                            Text(
                                                cal.accountName,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                },
                                onClick = {
                                    selectedCalendarId = cal.id
                                    calendarMenuExpanded = false
                                },
                            )
                        }
                    }
                }
            }

            LazyColumn(
                modifier = Modifier.weight(1f, fill = false),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(events.size) { index ->
                    val event = events[index]
                    val isChecked = checked.getOrElse(index) { false }
                    Surface(
                        onClick = {
                            checked = checked.clone().also { it[index] = !it[index] }
                        },
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(
                                checked = isChecked,
                                onCheckedChange = {
                                    checked = checked.clone().also { it[index] = !it[index] }
                                },
                            )
                            Spacer(Modifier.width(8.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    event.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    event.whenText(),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End),
            ) {
                TextButton(onClick = onDismiss) {
                    Text("Cancel")
                }
                Button(
                    onClick = {
                        if (!isAdding && selectedCount > 0) {
                            isAdding = true
                            val toAdd = events.filterIndexed { i, _ -> checked.getOrElse(i) { false } }
                            val targetCalendarId = selectedCalendar?.id ?: selectedCalendarId
                            onAdd(targetCalendarId, toAdd)
                        }
                    },
                    enabled = selectedCount > 0 && !isAdding,
                ) {
                    Text("Add $selectedCount")
                }
            }
        }
    }
}
