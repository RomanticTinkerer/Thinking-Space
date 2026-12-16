@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.openthinking.blankassistant

import android.Manifest
import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.CalendarContract
import android.provider.DocumentsContract
import android.provider.Settings
import android.text.format.DateFormat
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Crop
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.EventNote
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.Today
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Update
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.automirrored.rounded.Label
import androidx.compose.material.icons.automirrored.rounded.Notes
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Done
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Sell
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Swipe
import androidx.compose.material.icons.rounded.SwipeLeft
import androidx.compose.material.icons.rounded.Tab
import androidx.compose.material.icons.rounded.Title
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDialog
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import com.openthinking.blankassistant.asr.Transcriber
import com.openthinking.blankassistant.llm.Brain
import com.openthinking.blankassistant.reminder.Digest
import com.openthinking.blankassistant.storage.AppSettings
import com.openthinking.blankassistant.storage.Backup
import com.openthinking.blankassistant.storage.MemoryMeta
import com.openthinking.blankassistant.ui.AppearanceSettings
import com.openthinking.blankassistant.ui.ChoiceRow
import com.openthinking.blankassistant.ui.LocalDesign
import com.openthinking.blankassistant.ui.OtsTheme
import com.openthinking.blankassistant.ui.appPrefs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * Settings, opened from the corner of the gallery. It is also the assistant's "settings" page and
 * declares ACTION_ASSIST (see the manifest), which the Android ASSISTANT role requires.
 */
class MainActivity : ComponentActivity() {

    private var isDefault by mutableStateOf(false)
    private var hasMic by mutableStateOf(false)
    private var hasNotification by mutableStateOf(false)
    private var canExactAlarms by mutableStateOf(false)
    private var assistScreenshot by mutableStateOf(true)
    private var lastBackup by mutableStateOf(0L)
    private var backupSubtitle by mutableStateOf("")
    private var restoreSubtitle by mutableStateOf("")
    private var isBackingUp by mutableStateOf(false)
    private var isRestoring by mutableStateOf(false)

    private var showBackupDialog by mutableStateOf(false)
    private var showRestoreDialog by mutableStateOf(false)
    private var pendingBackupUri: Uri? = null
    private var pendingRestoreUri: Uri? = null

    private val role = AssistantRoleLauncher(this)
    private val askMic = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasMic = granted
        if (!granted && !shouldShowRequestPermissionRationale(Manifest.permission.RECORD_AUDIO)) {
            openAppSettings()
        }
    }
    private val askNotification = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasNotification = granted
        if (!granted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS)
        ) {
            openNotificationSettings()
        }
    }

    private val createBackupDoc = registerForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        // File first, password second, like restore, so a recreate can't strand a file with no password.
        if (uri != null) {
            pendingBackupUri = uri
            showBackupDialog = true
        }
    }

    private val openBackupDoc = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            pendingRestoreUri = uri
            showRestoreDialog = true
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            OtsTheme {
                SettingsScreen(
                    isDefault = isDefault,
                    hasMic = hasMic,
                    hasNotification = hasNotification,
                    canExactAlarms = canExactAlarms,
                    assistScreenshot = assistScreenshot,
                    lastBackup = lastBackup,
                    backupSubtitle = backupSubtitle,
                    restoreSubtitle = restoreSubtitle,
                    isBackingUp = isBackingUp,
                    isRestoring = isRestoring,
                    version = packageManager.getPackageInfo(packageName, 0).versionName.orEmpty(),
                    onBack = ::finish,
                    onDefaultAssistant = role::launch,
                    onMic = { askMic.launch(Manifest.permission.RECORD_AUDIO) },
                    onNotification = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            askNotification.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    },
                    onExactAlarms = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                                data = Uri.parse("package:$packageName")
                            }
                            runCatching { startActivity(intent) }
                        }
                    },
                    onAssistScreenshot = { openAssistantSettings(this) },
                    onTryCapture = {
                        sendBroadcast(Intent(AssistInteractionService.ACTION_TRY_CAPTURE).setPackage(packageName))
                    },
                    onStartBackup = {
                        val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
                        createBackupDoc.launch("ThinkingSpace-$today.tsbackup")
                    },
                    onStartRestore = { openBackupDoc.launch(arrayOf("*/*", "application/octet-stream")) },
                    // Clearing every row's OCR also rewrites the full-text index for each one, so not on the main thread.
                    onRescan = { lifecycleScope.launch(Dispatchers.IO) { MemoryMeta(this@MainActivity).clearOcr() } },
                    onOpen = { runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(it))) } },
                )

                if (showBackupDialog) {
                    PasswordDialog(
                        title = "Back up everything",
                        confirmLabel = "Back up",
                        isBackup = true,
                        onDismiss = {
                            showBackupDialog = false
                            // Cancelled: remove the empty file the picker just created.
                            pendingBackupUri?.let { runCatching { DocumentsContract.deleteDocument(contentResolver, it) } }
                            pendingBackupUri = null
                        },
                        onConfirm = { password ->
                            val uri = pendingBackupUri
                            showBackupDialog = false
                            pendingBackupUri = null
                            if (uri != null) {
                                runBackup(uri, password.toCharArray())
                            }
                        },
                    )
                }

                if (showRestoreDialog) {
                    PasswordDialog(
                        title = "Restore from a backup",
                        confirmLabel = "Restore",
                        isBackup = false,
                        onDismiss = {
                            showRestoreDialog = false
                            pendingRestoreUri = null
                        },
                        onConfirm = { password ->
                            val uri = pendingRestoreUri
                            showRestoreDialog = false
                            pendingRestoreUri = null
                            if (uri != null) {
                                runRestore(uri, password.toCharArray())
                            }
                        },
                    )
                }
            }
        }
        refresh()
        if (intent.getBooleanExtra(EXTRA_REQUEST_MIC, false) && !hasMic) askMic.launch(Manifest.permission.RECORD_AUDIO)
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    private fun refresh() {
        isDefault = isDefaultAssistant(this)
        hasMic = checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        hasNotification = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
        canExactAlarms = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            getSystemService(AlarmManager::class.java).canScheduleExactAlarms()
        } else {
            true
        }
        assistScreenshot = runCatching { Settings.Secure.getInt(contentResolver, "assist_screenshot", 1) == 1 }.getOrDefault(true)
        lastBackup = AppSettings.prefs(this).getLong(Backup.KEY_LAST_BACKUP, 0L)
    }

    private fun runBackup(uri: Uri, password: CharArray) {
        isBackingUp = true
        backupSubtitle = "Starting the backup…"
        lifecycleScope.launch(Dispatchers.IO) {
            val result = Backup.backup(applicationContext, uri, password) { progress ->
                runOnUiThread { backupSubtitle = progress }
            }
            withContext(Dispatchers.Main) {
                isBackingUp = false
                result.fold(
                    onSuccess = { count ->
                        refresh()
                        backupSubtitle = "Done. $count memories saved."
                    },
                    onFailure = { error ->
                        backupSubtitle = "Couldn't back up: ${error.message ?: "something went wrong"}"
                    },
                )
            }
        }
    }

    private fun runRestore(uri: Uri, password: CharArray) {
        isRestoring = true
        restoreSubtitle = "Starting the restore…"
        lifecycleScope.launch(Dispatchers.IO) {
            val result = Backup.restore(applicationContext, uri, password) { progress ->
                runOnUiThread { restoreSubtitle = progress }
            }
            withContext(Dispatchers.Main) {
                isRestoring = false
                result.fold(
                    onSuccess = { report ->
                        refresh()
                        restoreSubtitle = "Done. Restored ${report.restored} memories. ${report.skipped} were already here."
                    },
                    onFailure = { error ->
                        restoreSubtitle = error.message ?: "Couldn't restore"
                    },
                )
            }
        }
    }

    private fun openAppSettings() {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null))
        runCatching { startActivity(intent) }
    }

    private fun openNotificationSettings() {
        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
        runCatching { startActivity(intent) }.onFailure { openAppSettings() }
    }

    companion object {
        const val EXTRA_REQUEST_MIC = "request_mic"
    }
}

private const val REPO = "https://github.com/RomanticTinkerer/Thinking-Space"

/** The submenus of Settings, in menu order. [group] is the heading they sit under on the main menu. */
private enum class Page(val group: String, val title: String, val icon: ImageVector, val summary: String) {
    Assistant("General", "Assistant", Icons.Rounded.AutoAwesome, "Default assistant, the power button and permissions."),
    Features("General", "Features", Icons.Rounded.Tune, "Text in images, smart buttons, dates, to-dos and voice notes."),
    Appearance("General", "Appearance", Icons.Rounded.Palette, "Theme, colours and descriptions."),
    Reminders("General", "Reminders and calendar", Icons.Rounded.Alarm, "Morning summary, quiet hours and calendar events."),
    Gallery("Screens", "Gallery", Icons.Rounded.PhotoLibrary, "What the gallery shows, its tabs and swipes."),
    Memory("Screens", "Memory screen", Icons.Rounded.Image, "The chips and buttons on an open memory."),
    Capture("Screens", "Capture and screenshots", Icons.Rounded.Crop, "The capture screen, how screenshots are saved and read."),
    Backup("More", "Backup", Icons.Rounded.Backup, "Back up and restore everything."),
    About("More", "About", Icons.Rounded.Info, "Version, source code and licences."),
}

@Composable
private fun SettingsScreen(
    isDefault: Boolean,
    hasMic: Boolean,
    hasNotification: Boolean,
    canExactAlarms: Boolean,
    assistScreenshot: Boolean,
    lastBackup: Long,
    backupSubtitle: String,
    restoreSubtitle: String,
    isBackingUp: Boolean,
    isRestoring: Boolean,
    version: String,
    onBack: () -> Unit,
    onDefaultAssistant: () -> Unit,
    onMic: () -> Unit,
    onNotification: () -> Unit,
    onExactAlarms: () -> Unit,
    onAssistScreenshot: () -> Unit,
    onTryCapture: () -> Unit,
    onStartBackup: () -> Unit,
    onStartRestore: () -> Unit,
    onRescan: () -> Unit,
    onOpen: (String) -> Unit,
) {
    val context = LocalContext.current
    val prefs = remember { appPrefs(context) }
    var rescanNote by remember { mutableStateOf<String?>(null) }
    var groupByApp by remember { mutableStateOf(AppSettings.groupByApp(context)) }
    var hideStatusBar by remember { mutableStateOf(AppSettings.hideStatusBar(context)) }
    var cropOutline by remember { mutableStateOf(AppSettings.cropOutline(context)) }
    var calendarNotes by remember { mutableStateOf(AppSettings.calendarNotes(context)) }
    var rememberedCalendarId by remember { mutableStateOf(AppSettings.calendarId(context)) }
    var transcribe by remember { mutableStateOf(prefs.getBoolean(Transcriber.PREF_KEY, true)) }
    var smartIntents by remember { mutableStateOf(AppSettings.smartIntents(context)) }
    val hasBrain = remember { Brain.available(context) }
    var digest by remember { mutableStateOf(AppSettings.digest(context)) }
    var todoNotify by remember { mutableStateOf(AppSettings.todoNotify(context)) }
    var digestMinute by remember { mutableStateOf(AppSettings.digestMinute(context)) }
    var pickDigestTime by remember { mutableStateOf(false) }
    var quiet by remember { mutableStateOf(AppSettings.quiet(context)) }
    var quietStart by remember { mutableStateOf(AppSettings.quietStart(context)) }
    var quietEnd by remember { mutableStateOf(AppSettings.quietEnd(context)) }
    var pickQuiet by remember { mutableStateOf<String?>(null) } // the pref key being picked
    var powerVoice by remember { mutableStateOf(AppSettings.powerVoice(context)) }
    var showDescriptions by remember { mutableStateOf(AppSettings.showDescriptions(context)) }
    var page by rememberSaveable { mutableStateOf<Page?>(null) }
    BackHandler(enabled = page != null) { page = null }

    val calendarSummary = if (context.checkSelfPermission(Manifest.permission.READ_CALENDAR) != PackageManager.PERMISSION_GRANTED) {
        "Not chosen yet"
    } else if (rememberedCalendarId == -1L) {
        "Ask next time"
    } else {
        // A query into the calendar provider (another process), so off the main thread.
        val info by produceState<String?>(null, rememberedCalendarId) {
            value = withContext(Dispatchers.IO) { runCatching {
                context.contentResolver.query(
                    CalendarContract.Calendars.CONTENT_URI,
                    arrayOf(CalendarContract.Calendars.CALENDAR_DISPLAY_NAME, CalendarContract.Calendars.ACCOUNT_NAME),
                    "${CalendarContract.Calendars._ID} = ?",
                    arrayOf(rememberedCalendarId.toString()),
                    null,
                )?.use { c ->
                    if (c.moveToFirst()) {
                        val name = c.getString(0).orEmpty()
                        val account = c.getString(1).orEmpty()
                        if (account.isNotEmpty()) "$name ($account)" else name
                    } else null
                }
            }.getOrNull() }
        }
        info ?: "Ask next time"
    }

    val scroll = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val mainListState = rememberLazyListState()
    LaunchedEffect(page) {
        scroll.state.heightOffset = 0f
        scroll.state.contentOffset = 0f
    }
    Scaffold(
        modifier = Modifier.nestedScroll(scroll.nestedScrollConnection),
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = {
            LargeFlexibleTopAppBar(
                title = { Text(page?.title ?: "Settings", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                subtitle = { Text(if (page == null) "Thinking Space" else "Settings") },
                navigationIcon = {
                    FilledTonalIconButton(onClick = { if (page != null) page = null else onBack() }) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                scrollBehavior = scroll,
            )
        },
    ) { padding ->
        CompositionLocalProvider(LocalShowDescriptions provides showDescriptions) {
        AnimatedContent(page, label = "settings page") { p ->
        val listState = if (p == null) mainListState else rememberLazyListState()
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 20.dp,
                end = 20.dp,
                top = padding.calculateTopPadding() + 8.dp,
                bottom = padding.calculateBottomPadding() + 32.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            if (p == null) {
                Page.entries.groupBy { it.group }.forEach { (group, entries) ->
                    item {
                        Section(
                            group,
                            *entries.map { entry ->
                                @Composable {
                                    SettingRow(
                                        entry.icon, entry.title, entry.summary,
                                        onClick = { page = entry },
                                    )
                                }
                            }.toTypedArray(),
                        )
                    }
                }
            }
            if (p == Page.Assistant) item {
                Section(
                    null,
                    {
                        SettingRow(
                            Icons.Rounded.AutoAwesome, "Default assistant",
                            status = if (isDefault) {
                                if (powerVoice) "On. Hold the power button to record a voice note."
                                else "On. Hold the power button to capture the screen."
                            } else {
                                "Off. Tap to choose Thinking Space."
                            },
                            onClick = onDefaultAssistant,
                        )
                    },
                    {
                        ChoiceRow(
                            "When you hold power",
                            listOf(false to "Take a screenshot", true to "Record a voice note"),
                            powerVoice,
                        ) {
                            powerVoice = it
                            AppSettings.setPowerVoice(context, it)
                            if (it && !hasMic) onMic()
                        }
                    },
                    {
                        SettingRow(
                            Icons.Rounded.Mic, "Microphone",
                            status = if (hasMic) "Allowed for voice notes." else "Needed for voice notes. Tap to allow.",
                            onClick = if (hasMic) null else onMic,
                        )
                    },
                    {
                        SettingRow(
                            Icons.Rounded.Notifications, "Notifications",
                            status = if (hasNotification) "Allowed for reminders." else "Needed for reminders. Tap to allow.",
                            onClick = if (hasNotification) null else onNotification,
                        )
                    },
                    {
                        SettingRow(
                            Icons.Rounded.Alarm, "Alarms and reminders",
                            status = if (canExactAlarms) "Allowed, so reminders ring on time." else "Needed so reminders ring on time. Tap to allow.",
                            onClick = if (canExactAlarms) null else onExactAlarms,
                        )
                    },
                    {
                        SettingRow(
                            Icons.Rounded.Info, "Use screenshot",
                            status = if (assistScreenshot) "On. The assistant can capture your screen." else "Off. Turn on \u201cUse screenshot\u201d in your phone\u2019s digital assistant settings so the assistant can capture your screen.",
                            onClick = if (assistScreenshot) null else onAssistScreenshot,
                        )
                    },
                    {
                        SettingRow(
                            Icons.Rounded.PlayArrow, "Try a capture",
                            "Take a test capture without holding the power button.",
                            onClick = if (isDefault) onTryCapture else null,
                            status = if (isDefault) null else "Set Thinking Space as the default assistant first.",
                        )
                    },
                )
            }
            if (p == Page.Features) item {
                Section(
                    null,
                    {
                        FeatureRow(
                            Icons.Rounded.TextFields, "Text in images", AppSettings.FEAT_TEXT,
                            "Reads the words in your screenshots and PDFs so you can search them. Off: faster saves, nothing new is read.",
                        )
                    },
                    {
                        FeatureRow(
                            Icons.Rounded.Link, "Smart buttons", AppSettings.FEAT_BUTTONS,
                            "Buttons for links, phone numbers, emails, contacts, WhatsApp and UPI found in the text. Off: no buttons.",
                        )
                    },
                    {
                        FeatureRow(
                            Icons.Rounded.Event, "Dates and events", AppSettings.FEAT_DATES,
                            "Spots dates and times in the text so you can add them to your calendar or set a reminder. Off: no event prompts.",
                        )
                    },
                    {
                        FeatureRow(
                            Icons.Rounded.Update, "Moved times", AppSettings.FEAT_MOVES,
                            "Offers to move a reminder when a new memory says its time changed. Off: no offers.",
                        )
                    },
                    {
                        FeatureRow(
                            Icons.Rounded.Checklist, "To-do suggestions from screenshots", AppSettings.FEAT_TODOS,
                            "Suggests to-dos, waiting-on items and payments found in screenshot text. Off: only to-dos from your own notes.",
                        )
                    },
                    {
                        SettingRow(
                            Icons.Rounded.NotificationsActive, "Notify about new to-dos",
                            "A notification when a new screenshot has a to-do in it, with Add and Hide right there.",
                            onClick = {
                                todoNotify = !todoNotify
                                prefs.edit().putBoolean(AppSettings.TODO_NOTIFY, todoNotify).apply()
                                if (todoNotify && !hasNotification) onNotification()
                            },
                            checked = todoNotify,
                        )
                    },
                    {
                        FeatureRow(
                            Icons.Rounded.DeleteSweep, "Delete to-dos once done", AppSettings.DELETE_DONE_TODOS,
                            "Ticking a to-do deletes it instead of keeping it crossed out. Your note and screenshot stay as they are.",
                            default = false,
                        )
                    },
                    {
                        FeatureRow(
                            Icons.Rounded.Today, "Today strip", AppSettings.FEAT_TODAY,
                            "Shows what is due today at the top of the gallery. Off: hidden, and nothing is worked out for it.",
                        )
                    },
                    {
                        SettingRow(
                            Icons.Rounded.Mic, "Write voice notes out as text",
                            "Runs on your phone, English only, so voice notes are searchable. Off: notes stay audio only.",
                            onClick = { transcribe = !transcribe; prefs.edit().putBoolean(Transcriber.PREF_KEY, transcribe).apply() },
                            checked = transcribe,
                        )
                    },
                    {
                        FeatureRow(
                            Icons.Rounded.GraphicEq, "Moving shape on voice notes", AppSettings.VOICE_SHAPE,
                            "The shape that moves with your voice while you record a voice note. Off: a still screen.",
                        )
                    },
                    {
                        val canModel = transcribe && hasBrain
                        SettingRow(
                            Icons.Rounded.AutoAwesome, "Suggest reminders from voice notes",
                            "Uses a small built-in model when plain rules miss a reminder. Runs on your phone.",
                            status = when {
                                !hasBrain -> "Built-in model is missing from this build."
                                !transcribe -> "Turn on writing voice notes out as text first."
                                else -> null
                            },
                            enabled = canModel,
                            checked = smartIntents && canModel,
                            onClick = {
                                smartIntents = !smartIntents
                                AppSettings.setSmartIntents(context, smartIntents)
                            },
                        )
                    },
                )
            }
            if (p == Page.Gallery) item {
                Section(
                    null,
                    { FeatureRow(Icons.Rounded.Insights, "Memory count", AppSettings.GAL_HERO, "The card at the top with how many memories, pins and voice notes you have.") },
                    { FeatureRow(Icons.Rounded.Campaign, "Default assistant banner", AppSettings.GAL_BANNER, "The reminder to set Thinking Space as the default assistant.") },
                    { FeatureRow(Icons.Rounded.Search, "Search bar", AppSettings.GAL_SEARCH) },
                    { FeatureRow(Icons.Rounded.Checklist, "Has to-dos filter", AppSettings.GAL_TODO_FILTER, "The chip under the search bar that shows only memories with to-dos.") },
                    { FeatureRow(Icons.Rounded.Tab, "Tabs", AppSettings.GAL_TABS, "Off: every tab is hidden, the vault tab too, and the gallery shows everything.") },
                    { FeatureRow(Icons.Rounded.Star, "Pinned tab", AppSettings.GAL_PINNED_TAB) },
                    { FeatureRow(Icons.Rounded.PictureAsPdf, "PDFs tab", AppSettings.GAL_PDF_TAB) },
                    { FeatureRow(Icons.Rounded.Mic, "Voice notes tab", AppSettings.GAL_VOICE_TAB) },
                    { FeatureRow(Icons.Rounded.Person, "Tab for each person", AppSettings.GAL_PEOPLE_TABS) },
                    {
                        SettingRow(
                            Icons.Rounded.Apps, "Tab for each app",
                            "Adds a tab in the gallery for every app you took a screenshot in.",
                            onClick = { groupByApp = !groupByApp; prefs.edit().putBoolean(AppSettings.GROUP_BY_APP, groupByApp).apply() },
                            checked = groupByApp,
                        )
                    },
                    { FeatureRow(Icons.Rounded.Checklist, "To-dos", AppSettings.GAL_TODOS, "The dock at the bottom that switches to the list of to-dos.") },
                    { FeatureRow(Icons.Rounded.Add, "New note buttons", AppSettings.GAL_NEW_BUTTONS, "The buttons for a new note, to-do or voice note.") },
                    { FeatureRow(Icons.Rounded.HourglassTop, "Reading progress", AppSettings.GAL_PROGRESS, "Shows how many screenshots and voice notes are still being read.") },
                    { FeatureRow(Icons.Rounded.Title, "Card titles", AppSettings.GAL_CARD_TITLES) },
                    { FeatureRow(Icons.AutoMirrored.Rounded.Label, "Card badges", AppSettings.GAL_CARD_BADGES, "The pin, voice note and PDF marks on each card.") },
                    { FeatureRow(Icons.Rounded.Swipe, "Swipe between tabs", AppSettings.GAL_SWIPE_TABS) },
                    { FeatureRow(Icons.Rounded.SwipeLeft, "Swipe cards", AppSettings.GAL_SWIPE_CARDS, "Swipe a card right to pin or unpin it, or left to delete it (with Undo).") },
                )
            }
            if (p == Page.Memory) item {
                Section(
                    null,
                    { FeatureRow(Icons.Rounded.Alarm, "Reminder chip", AppSettings.VIEW_REMIND) },
                    { FeatureRow(Icons.Rounded.Done, "Done chip", AppSettings.VIEW_DONE) },
                    { FeatureRow(Icons.Rounded.Sell, "Tags", AppSettings.VIEW_TAGS) },
                    { FeatureRow(Icons.Rounded.Checklist, "To-do list", AppSettings.VIEW_TODOS, "To-dos and suggestions found in the memory.") },
                    { FeatureRow(Icons.Rounded.Mic, "Voice note", AppSettings.VIEW_VOICE, "Play, add and write out a voice note.") },
                    { FeatureRow(Icons.Rounded.Star, "Pin button", AppSettings.VIEW_PIN) },
                    { FeatureRow(Icons.Rounded.Share, "Share button", AppSettings.VIEW_SHARE) },
                    { FeatureRow(Icons.Rounded.TextFields, "Text in image button", AppSettings.VIEW_TEXT) },
                    { FeatureRow(Icons.Rounded.Lock, "Vault button", AppSettings.VIEW_VAULT) },
                )
            }
            if (p == Page.Capture) item {
                Section(
                    "Capture screen",
                    { FeatureRow(Icons.Rounded.Star, "Pin chip", AppSettings.CAP_PIN) },
                    { FeatureRow(Icons.Rounded.Alarm, "Remind chip", AppSettings.CAP_REMIND) },
                    { FeatureRow(Icons.Rounded.EditNote, "Note chip", AppSettings.CAP_NOTE) },
                    { FeatureRow(Icons.Rounded.Share, "Share chip", AppSettings.CAP_SHARE) },
                    { FeatureRow(Icons.Rounded.ContentCopy, "Copy text chip", AppSettings.CAP_COPY) },
                    { FeatureRow(Icons.Rounded.Event, "Event card", AppSettings.CAP_EVENT, "The card that slides in when a date is found.") },
                    { FeatureRow(Icons.Rounded.Edit, "Edit button", AppSettings.CAP_EDIT) },
                    { FeatureRow(Icons.Rounded.Mic, "Voice note button", AppSettings.CAP_RECORD) },
                )
            }
            if (p == Page.Reminders) item {
                Section(
                    "Morning summary",
                    {
                        SettingRow(
                            Icons.Rounded.WbSunny, "Morning summary",
                            "One quiet notification each morning with today's reminders and to-dos.",
                            onClick = {
                                digest = !digest
                                prefs.edit().putBoolean(AppSettings.DIGEST, digest).apply()
                                Digest.arm(context)
                                if (digest && !hasNotification) onNotification()
                            },
                            checked = digest,
                        )
                    },
                    {
                        SettingRow(
                            Icons.Rounded.Schedule, "Time",
                            status = timeText(context, digestMinute),
                            onClick = { pickDigestTime = true },
                            enabled = digest,
                        )
                    },
                )
            }
            if (p == Page.Reminders) item {
                Section(
                    "Quiet hours",
                    {
                        SettingRow(
                            Icons.Rounded.Bedtime, "Quiet hours",
                            "Snoozed reminders, and the ones Remind me sets for an event, wait until quiet hours end. Times you pick yourself don't move.",
                            onClick = { quiet = !quiet; prefs.edit().putBoolean(AppSettings.QUIET, quiet).apply() },
                            checked = quiet,
                        )
                    },
                    {
                        SettingRow(
                            Icons.Rounded.Schedule, "From",
                            status = timeText(context, quietStart),
                            onClick = { pickQuiet = AppSettings.QUIET_START },
                            enabled = quiet,
                        )
                    },
                    {
                        SettingRow(
                            Icons.Rounded.Schedule, "To",
                            status = timeText(context, quietEnd),
                            onClick = { pickQuiet = AppSettings.QUIET_END },
                            enabled = quiet,
                        )
                    },
                )
            }
            if (p == Page.Appearance) item { AppearanceSettings() }
            if (p == Page.Appearance) item {
                Section(
                    "Settings",
                    {
                        SettingRow(
                            Icons.AutoMirrored.Rounded.Notes, "Show descriptions",
                            "A line under each setting that says what it does.",
                            onClick = { showDescriptions = !showDescriptions; prefs.edit().putBoolean(AppSettings.SHOW_DESCRIPTIONS, showDescriptions).apply() },
                            checked = showDescriptions,
                        )
                    },
                )
            }
            if (p == Page.Capture) item {
                Section(
                    "Screenshots",
                    {
                        SettingRow(
                            Icons.Rounded.Info, "Hide the status bar",
                            "Saved screenshots are cut below the clock and battery.",
                            onClick = { hideStatusBar = !hideStatusBar; prefs.edit().putBoolean(AppSettings.HIDE_STATUS_BAR, hideStatusBar).apply() },
                            checked = hideStatusBar,
                        )
                    },
                    {
                        SettingRow(
                            Icons.Rounded.Crop, "Crop outline",
                            "Crop handles show on the screenshot as soon as you take it. The delete button moves to the top-right corner of the screen.",
                            onClick = { cropOutline = !cropOutline; prefs.edit().putBoolean(AppSettings.CROP_OUTLINE, cropOutline).apply() },
                            checked = cropOutline,
                        )
                    },
                )
            }
            if (p == Page.Capture) item {
                Section(
                    "Text in screenshots",
                    {
                        SettingRow(
                            Icons.Rounded.TextFields, "Read all screenshots again",
                            "Clears the saved text. Every screenshot is read again when you open the gallery.",
                            status = rescanNote,
                            onClick = {
                                // With "Text in images" off nothing would read it back, so the saved text would just be lost.
                                rescanNote = if (AppSettings.textInImages(context)) {
                                    onRescan()
                                    "Done. Open the gallery and it starts reading."
                                } else "Turn on Text in images first, or the saved text would be lost."
                            },
                            trailing = { Icon(Icons.Rounded.Refresh, contentDescription = null) },
                        )
                    },
                )
            }
            if (p == Page.Reminders) item {
                Section(
                    "Calendar",
                    {
                        SettingRow(
                            Icons.Rounded.EventNote, "Calendar notes",
                            "Adds the screenshot's text to the event's notes.",
                            onClick = {
                                calendarNotes = !calendarNotes
                                AppSettings.setCalendarNotes(context, calendarNotes)
                            },
                            checked = calendarNotes,
                        )
                    },
                    {
                        SettingRow(
                            Icons.Rounded.Event, "Calendar for new events",
                            status = calendarSummary,
                            onClick = if (rememberedCalendarId != -1L) {
                                {
                                    rememberedCalendarId = -1L
                                    AppSettings.setCalendarId(context, -1L)
                                }
                            } else null,
                        )
                    },
                )
            }
            if (p == Page.Backup) item {
                val lastBackupText = if (lastBackup > 0L) {
                    SimpleDateFormat("d MMM yyyy, HH:mm", Locale.getDefault()).format(Date(lastBackup))
                } else {
                    "Never"
                }
                Section(
                    null,
                    {
                        SettingRow(
                            Icons.Rounded.Backup, "Back up everything",
                            "Saves every memory (vault too), voice note, PDF, note and setting.",
                            status = backupSubtitle.ifEmpty { "Last backup: $lastBackupText." },
                            onClick = if (isBackingUp || isRestoring) null else onStartBackup,
                            trailing = if (isBackingUp) {
                                { CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp) }
                            } else null,
                        )
                    },
                    {
                        SettingRow(
                            Icons.Rounded.Restore, "Restore from a backup",
                            "Brings memories back from a backup file. Ones already here are skipped.",
                            status = restoreSubtitle.ifEmpty { null },
                            onClick = if (isBackingUp || isRestoring) null else onStartRestore,
                            trailing = if (isRestoring) {
                                { CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp) }
                            } else null,
                        )
                    },
                )
            }
            if (p == Page.About) item {
                Section(
                    null,
                    { SettingRow(Icons.Rounded.Info, "Version", status = version) },
                    { SettingRow(Icons.Rounded.Code, "Source code", status = "github.com/RomanticTinkerer/Thinking-Space", onClick = { onOpen(REPO) }) },
                    {
                        SettingRow(
                            Icons.Rounded.Description, "Open source licences",
                            "PaddleOCR, ReFra, Dimowner recorder, sherpa-onnx, Whisper, ONNX models and Google Sans Flex.",
                            onClick = { onOpen("$REPO/blob/main/THIRD_PARTY_NOTICES.md") },
                        )
                    },
                )
            }
        }
        }
        }
    }
    if (pickDigestTime) {
        TimeDialog("Morning summary time", digestMinute, onDismiss = { pickDigestTime = false }) {
            pickDigestTime = false
            digestMinute = it
            prefs.edit().putInt(AppSettings.DIGEST_MINUTE, it).apply()
            Digest.arm(context)
        }
    }
    pickQuiet?.let { key ->
        val isStart = key == AppSettings.QUIET_START
        TimeDialog(if (isStart) "Quiet hours start" else "Quiet hours end", if (isStart) quietStart else quietEnd, onDismiss = { pickQuiet = null }) {
            pickQuiet = null
            if (isStart) quietStart = it else quietEnd = it
            prefs.edit().putInt(key, it).apply()
        }
    }
}

/** Minutes after midnight as the phone shows a time, like 7:00 AM or 07:00. */
private fun timeText(context: Context, minute: Int): String {
    val c = Calendar.getInstance().apply { set(Calendar.HOUR_OF_DAY, minute / 60); set(Calendar.MINUTE, minute % 60) }
    return DateFormat.getTimeFormat(context).format(c.time)
}

/** Picks a time of day; hands back minutes after midnight. Follows the phone's 12 or 24 hour setting. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimeDialog(title: String, minute: Int, onDismiss: () -> Unit, onConfirm: (Int) -> Unit) {
    val context = LocalContext.current
    val state = rememberTimePickerState(minute / 60, minute % 60, DateFormat.is24HourFormat(context))
    TimePickerDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        confirmButton = { TextButton(onClick = { onConfirm(state.hour * 60 + state.minute) }) { Text("Set") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    ) {
        TimePicker(state)
    }
}

@Composable
private fun PasswordDialog(
    title: String,
    confirmLabel: String,
    isBackup: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    val mismatch = isBackup && confirmPassword.isNotEmpty() && password != confirmPassword
    val canSubmit = password.isNotEmpty() && (!isBackup || (confirmPassword.isNotEmpty() && password == confirmPassword))

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    if (isBackup) "Pick a password to lock this backup. You'll need it to restore."
                    else "Enter the password you set for this backup.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("Password") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth(),
                )
                if (isBackup) {
                    OutlinedTextField(
                        value = confirmPassword,
                        onValueChange = { confirmPassword = it },
                        label = { Text("Confirm password") },
                        singleLine = true,
                        isError = mismatch,
                        supportingText = if (mismatch) { { Text("Passwords don't match") } } else null,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(password) },
                enabled = canSubmit,
            ) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )
}

/** A titled group of rows. Outer corners are big, the corners between rows are small, so they read as one list. */
@Composable
private fun Section(title: String?, vararg rows: @Composable () -> Unit) {
    val design = LocalDesign.current
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        if (title != null) {
            Text(
                title,
                style = MaterialTheme.typography.labelLargeEmphasized,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(start = 16.dp, bottom = 8.dp),
            )
        }
        rows.forEachIndexed { i, row ->
            val top = if (i == 0) design.heroCorner else design.joinCorner
            val bottom = if (i == rows.lastIndex) design.heroCorner else design.joinCorner
            Surface(
                shape = RoundedCornerShape(topStart = top, topEnd = top, bottomStart = bottom, bottomEnd = bottom),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
            ) { row() }
        }
    }
}

/** A feature switch from [AppSettings], on by default unless [default] says otherwise. */
@Composable
private fun FeatureRow(icon: ImageVector, title: String, key: String, subtitle: String? = null, default: Boolean = true) {
    val prefs = appPrefs(LocalContext.current)
    var on by remember { mutableStateOf(prefs.getBoolean(key, default)) }
    SettingRow(
        icon, title, subtitle,
        onClick = { on = !on; prefs.edit().putBoolean(key, on).apply() },
        checked = on,
    )
}

internal val LocalShowDescriptions = compositionLocalOf { false }

/** [subtitle] explains the row and shows only with "Show descriptions" on. [status] is live info and always shows. */
@Composable
private fun SettingRow(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    status: String? = null,
    enabled: Boolean = true,
    checked: Boolean? = null,
) {
    val line = listOfNotNull(status, subtitle.takeIf { LocalShowDescriptions.current }).joinToString(" ")
    val contentAlpha = if (enabled) 1f else 0.38f
    val rowModifier = when {
        checked != null -> Modifier.toggleable(
            value = checked,
            enabled = enabled && onClick != null,
            role = Role.Switch,
            onValueChange = { onClick?.invoke() },
        )
        onClick != null -> Modifier.clickable(enabled = enabled, onClick = onClick)
        else -> Modifier
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(rowModifier)
            .padding(horizontal = 20.dp, vertical = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .alpha(contentAlpha)
                .clip(MaterialShapes.Cookie6Sided.toShape())
                .background(MaterialTheme.colorScheme.secondaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSecondaryContainer)
        }
        Column(Modifier.weight(1f).alpha(contentAlpha), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.titleMediumEmphasized)
            if (line.isNotEmpty()) Text(line, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        when {
            checked != null -> Switch(checked = checked, onCheckedChange = null, enabled = enabled)
            trailing != null -> trailing()
            onClick != null -> Icon(
                Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.alpha(contentAlpha),
            )
        }
    }
}
