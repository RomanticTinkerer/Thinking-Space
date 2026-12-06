@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.openthinking.blankassistant

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.CancellationSignal
import android.view.WindowManager
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import android.util.LruCache
import android.util.Size
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.IosShare
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.toShape
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.ViewQuilt
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.ViewModule
import androidx.compose.material.icons.rounded.ViewList
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxDefaults
import androidx.compose.material3.SwipeToDismissBoxState
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.runtime.key
import androidx.compose.ui.input.pointer.pointerInput
import kotlin.math.abs
import com.openthinking.blankassistant.storage.AppSettings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.openthinking.blankassistant.asr.Transcriber
import com.openthinking.blankassistant.reminder.Reminders
import com.openthinking.blankassistant.storage.CaptureStore
import com.openthinking.blankassistant.storage.CaptureStore.Shot
import com.openthinking.blankassistant.storage.MemoryMeta
import com.openthinking.blankassistant.storage.MemoryRow
import com.openthinking.blankassistant.storage.Tag
import androidx.compose.material.icons.rounded.Person
import com.openthinking.blankassistant.ui.ButtonText
import com.openthinking.blankassistant.ui.OtsTheme
import com.openthinking.blankassistant.text.Titles
import com.openthinking.blankassistant.text.Todos
import com.openthinking.blankassistant.work.Processor
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material3.Checkbox
import androidx.compose.ui.res.stringResource
import androidx.compose.material3.Surface
import androidx.compose.ui.text.style.TextDecoration
import android.text.format.DateUtils
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.ui.platform.LocalContext
import com.openthinking.blankassistant.share.Export
import com.openthinking.blankassistant.today.Agenda
import com.openthinking.blankassistant.today.Agendas
import com.openthinking.blankassistant.today.Entry
import com.openthinking.blankassistant.today.Kind
import com.openthinking.blankassistant.ui.appPrefs
import com.openthinking.blankassistant.widget.TodayWidget
import java.text.SimpleDateFormat
import java.time.ZoneId
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Home screen: your memories (screenshots with optional voice notes and text notes) as a spacious
 * Material 3 grid in the wallpaper's colours. Search the text notes, filter by pinned / voice note,
 * long-press to select several. Tap to open [ViewerActivity]. A dock at the bottom switches to the
 * To-dos found in all of them.
 */
class GalleryActivity : ComponentActivity() {

    private val role = AssistantRoleLauncher(this)
    private val io = Executors.newSingleThreadExecutor()
    private val ocrIo = Executors.newSingleThreadExecutor()
    private val scanning = AtomicBoolean(false)
    private val asrIo = Executors.newSingleThreadExecutor() // speech to text is slow and heavy; its own lane
    private val transcribing = AtomicBoolean(false)
    private var shots by mutableStateOf<List<Shot>?>(null)
    private var vault by mutableStateOf(emptyList<Shot>()) // loaded always, shown only while unlocked
    private var tags by mutableStateOf(emptyMap<String, List<Tag>>()) // memory base name -> its tags
    private var isDefault by mutableStateOf(true)
    private var unscanned by mutableIntStateOf(0)
    private var untranscribed by mutableIntStateOf(0)
    private var noteOpen by mutableStateOf(false)
    private var groupByApp by mutableStateOf(true)
    private var todayStrip by mutableStateOf(true)
    private var ui by mutableStateOf(GalleryUi())
    private var layout by mutableStateOf(GalleryLayout.Staggered)
    private var byDeadline by mutableStateOf(false)
    // A delete waiting for its Undo snackbar to run out. Hidden from the list until it is committed.
    private var pendingDelete by mutableStateOf(emptyList<Shot>())
    private var deleteTick by mutableIntStateOf(0)

    private val createZipDoc = registerForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        runExport(uri, isPdf = false)
    }
    private val createPdfDoc = registerForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        runExport(uri, isPdf = true)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        layout = GalleryLayout.entries.firstOrNull { it.name == AppSettings.prefs(this).getString(AppSettings.LAYOUT, null) } ?: GalleryLayout.Staggered
        byDeadline = appPrefs(this).getBoolean(PREF_TODO_BY_DEADLINE, false)
        noteOpen = intent.getBooleanExtra(EXTRA_NEW_NOTE, false) || intent.getStringExtra(EXTRA_NEW_NOTE) == "true" // the "New note" launcher shortcut
        // "Notify about new to-dos" is on by default, so ask once for the right to post notifications (Android 13+).
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && AppSettings.todoNotify(this) &&
            !appPrefs(this).getBoolean(PREF_ASKED_NOTIFY, false) &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            appPrefs(this).edit().putBoolean(PREF_ASKED_NOTIFY, true).apply()
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 0)
        }
        setContent {
            OtsTheme {
                GalleryScreen(
                    shots = shots,
                    vault = vault,
                    vaultOpen = vaultUnlocked,
                    onUnlockVault = { then -> unlockVault(this) { if (it) then() } },
                    onSecure = ::secure,
                    tags = tags,
                    unscanned = unscanned,
                    untranscribed = untranscribed,
                    noteOpen = noteOpen,
                    layout = layout,
                    onLayout = {
                        layout = it
                        AppSettings.prefs(this).edit().putString(AppSettings.LAYOUT, it.name).apply()
                    },
                    groupByApp = groupByApp,
                    todayStrip = todayStrip,
                    ui = ui,
                    byDeadline = byDeadline,
                    onByDeadline = {
                        byDeadline = it
                        appPrefs(this).edit().putBoolean(PREF_TODO_BY_DEADLINE, it).apply()
                    },
                    onNoteOpen = { noteOpen = it },
                    onNote = { text ->
                        io.execute {
                            val saved = CaptureStore.saveText(this, text)
                            runOnUiThread {
                                Toast.makeText(this, if (saved != null) R.string.msg_note_saved else R.string.msg_save_failed, Toast.LENGTH_SHORT).show()
                            }
                            reload()
                        }
                    },
                    onMemo = { startActivity(Intent(this, MemoActivity::class.java)) },
                    isDefault = isDefault,
                    loadThumb = ::loadThumb,
                    onOpen = { startActivity(Intent(this, ViewerActivity::class.java).setData(it.uri)) },
                    onDelete = ::stageDelete,
                    onUndoDelete = ::undoDelete,
                    onCommitDelete = ::commitDelete,
                    pendingDeleteCount = pendingDelete.size,
                    deleteTick = deleteTick,
                    onPin = { chosen, pin ->
                        io.execute {
                            val meta = MemoryMeta(this)
                            chosen.forEach { meta.setPinned(it.baseName, pin) }
                            reload()
                        }
                    },
                    onExportZip = { startExport(it, isPdf = false) },
                    onExportPdf = { startExport(it, isPdf = true) },
                    onSetDefault = role::launch,
                    onSetup = { startActivity(Intent(this, MainActivity::class.java)) },
                    onTodo = { shot, item, done ->
                        io.execute {
                            MemoryMeta(this).setTodoDone(shot.baseName, item, done)
                            TodayWidget.refresh(this)
                        }
                        shots = shots?.map {
                            if (it.baseName == shot.baseName) it.copy(doneTodos = if (done) it.doneTodos + item else it.doneTodos - item) else it
                        }
                    },
                    onTodoState = { shot, item, state ->
                        io.execute {
                            MemoryMeta(this).setTodoState(shot.baseName, item, state)
                            TodayWidget.refresh(this)
                        }
                        shots = shots?.map {
                            if (it.baseName != shot.baseName) it
                            else it.copy(
                                keptTodos = if (state == MemoryMeta.STATE_KEPT) it.keptTodos + item else it.keptTodos - item,
                                dismissedTodos = if (state == MemoryMeta.STATE_DISMISSED) it.dismissedTodos + item else it.dismissedTodos - item,
                            ).withTodos()
                        }
                    },
                )
            }
        }

        // First launch: ask once to become the default assistant (the system shows the confirmation).
        val prefs = getSharedPreferences("app", Context.MODE_PRIVATE)
        if (!isDefaultAssistant(this) && !prefs.getBoolean("asked_default", false)) {
            prefs.edit().putBoolean("asked_default", true).apply()
            role.launch()
        }
    }

    // Reload every time: the viewer can delete or edit entries (edits overwrite in place).
    override fun onResume() {
        super.onResume()
        isDefault = isDefaultAssistant(this)
        groupByApp = AppSettings.groupByApp(this)
        todayStrip = AppSettings.todayStrip(this)
        ui = GalleryUi(
            hero = AppSettings.galleryHero(this),
            banner = AppSettings.galleryBanner(this),
            search = AppSettings.gallerySearch(this),
            todoFilter = AppSettings.galleryTodoFilter(this),
            tabs = AppSettings.galleryTabs(this),
            pinnedTab = AppSettings.galleryPinnedTab(this),
            pdfTab = AppSettings.galleryPdfTab(this),
            voiceTab = AppSettings.galleryVoiceTab(this),
            peopleTabs = AppSettings.galleryPeopleTabs(this),
            todos = AppSettings.galleryTodos(this),
            newButtons = AppSettings.galleryNewButtons(this),
            progress = AppSettings.galleryProgress(this),
            cardTitles = AppSettings.galleryCardTitles(this),
            cardBadges = AppSettings.galleryCardBadges(this),
            swipeTabs = AppSettings.gallerySwipeTabs(this),
            swipeCards = AppSettings.gallerySwipeCards(this),
        )
        todosFromImages = AppSettings.todoSuggestions(this) // before reload, which splits the to-dos
        deleteDoneTodos = AppSettings.deleteDoneTodos(this)
        thumbs.evictAll()
        io.execute(::reload)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        io.execute(::reload) // picks up a delete the viewer handed back (see reload)
    }

    override fun onStart() {
        super.onStart()
        vaultScreenStarted()
    }

    // A pending delete runs when the screen goes away, so nothing is left half done.
    override fun onStop() {
        commitDelete()
        vaultScreenStopped(this)
        super.onStop()
    }

    /** Hides the chosen memories now and keeps them for the Undo snackbar. */
    private fun stageDelete(chosen: List<Shot>) {
        if (chosen.isEmpty()) return
        commitDelete() // an earlier batch that was still waiting goes through now
        pendingDelete = chosen
        val gone = chosen.map { it.uri }.toSet()
        shots = shots?.filter { it.uri !in gone }
        vault = vault.filter { it.uri !in gone }
        deleteTick++
    }

    /** Deletes whatever is waiting for Undo, for real. Safe to call when nothing is pending. */
    private fun commitDelete() {
        val doomed = pendingDelete
        if (doomed.isEmpty()) return
        pendingDelete = emptyList()
        io.execute {
            val meta = MemoryMeta(this)
            doomed.forEach {
                Reminders.cancel(this, it.uri, it.baseName)
                meta.forget(it.baseName)
                CaptureStore.delete(this, it.uri)
            }
            TodayWidget.refresh(this)
            reload()
        }
    }

    /** Nothing was deleted yet, so a reload brings the memories back untouched. */
    private fun undoDelete() {
        if (pendingDelete.isEmpty()) return
        pendingDelete = emptyList()
        io.execute(::reload)
    }

    private fun startExport(chosen: List<Shot>, isPdf: Boolean) {
        if (chosen.isEmpty()) return
        exportHandoff = chosen
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        if (isPdf) createPdfDoc.launch("ThinkingSpace-$today.pdf")
        else createZipDoc.launch("ThinkingSpace-$today.zip")
    }

    private fun runExport(uri: Uri?, isPdf: Boolean) {
        val items = exportHandoff
        exportHandoff = emptyList()
        if (uri == null || items.isEmpty()) return
        val app = applicationContext
        io.execute {
            val result = if (isPdf) Export.pdf(app, uri, items) else Export.markdownZip(app, uri, items)
            val msg = if (result.isSuccess) {
                if (items.size == 1) "Exported 1 memory" else "Exported ${items.size} memories"
            } else {
                "Couldn't export"
            }
            runOnUiThread {
                Toast.makeText(app, msg, Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun reload() {
        if (isDestroyed) return // a reload queued before destroy must not touch the stopped executors
        val rows = MemoryMeta(this).all()
        val labels = HashMap<String, String>()
        fun label(pkg: String) = labels.getOrPut(pkg) {
            runCatching { packageManager.getApplicationInfo(pkg, 0).loadLabel(packageManager).toString() }
                .getOrDefault(pkg.substringAfterLast('.').replaceFirstChar { it.uppercase() })
        }
        fun Shot.withMeta(): Shot {
            val m = rows[baseName] ?: MemoryRow(baseName)
            val app = m.app.orEmpty()
            return copy(
                caption = m.caption.orEmpty(),
                pinned = m.pinned,
                ocrText = m.ocr.orEmpty(),
                transcript = m.transcript.orEmpty(),
                app = app,
                appLabel = if (app.isEmpty()) "" else label(app),
                doneTodos = m.done,
                keptTodos = m.kept,
                dismissedTodos = m.dismissed,
                remindAt = m.remindAt,
                handledAt = m.handledAt,
            ).withTodos()
        }
        val list = CaptureStore.listShots(this).map { it.withMeta() } // newest first; pinned ones get their own tab, they do not jump to the top
        val vaultList = CaptureStore.vaultShots(this).map { it.withMeta() }
        runOnUiThread {
            if (isDestroyed) return@runOnUiThread
            val hidden = pendingDelete.map { it.uri }.toSet()
            shots = list.filter { it.uri !in hidden }
            vault = vaultList.filter { it.uri !in hidden }
            tags = rows.mapValues { it.value.tags.toList() }
            // The viewer's Delete hands its memory back through deleteHandoff (in this process, never the intent:
            // this screen is exported, so an intent could come from any app). Read here so a recreate can't lose it.
            deleteHandoff?.let { wanted ->
                deleteHandoff = null
                (list + vaultList).firstOrNull { it.uri == wanted }?.let { stageDelete(listOf(it)) }
            }
        }
        scanText(list)
        transcribeNotes(list)
    }

    /**
     * Reads the text of every screenshot that has not been scanned yet, newest first, one at a time (see [Processor]).
     * Results land in [MemoryMeta] so search can use them. Skipped if this screen already has a scan going;
     * the next reload picks up whatever is left.
     */
    private fun scanText(list: List<Shot>) {
        val meta = MemoryMeta(this)
        val todo = list.filter { meta.ocr(it.baseName) == null }
        if (todo.isEmpty() || !AppSettings.textInImages(this) || !scanning.compareAndSet(false, true)) return
        runOnUiThread { unscanned = todo.size }
        ocrIo.execute {
            try {
                Processor.readText(this, todo, wait = false, stop = { isDestroyed }) { shot, text, left ->
                    runOnUiThread {
                        if (text != null) shots = shots?.map { if (it.baseName == shot.baseName) it.copy(ocrText = text).withTodos() else it }
                        unscanned = left
                    }
                }
            } finally {
                scanning.set(false)
                runOnUiThread { unscanned = 0 }
            }
        }
    }

    /**
     * Turns every voice note that has no transcript yet into text, newest first, one at a time, on the phone
     * (see [Processor]). Skipped if this screen already has a run going; the next reload picks up what is left.
     */
    private fun transcribeNotes(list: List<Shot>) {
        if (!Transcriber.enabled(this)) return
        val meta = MemoryMeta(this)
        val todo = list.filter { it.noteUri != null && meta.transcript(it.baseName) == null }
        if (todo.isEmpty() || !transcribing.compareAndSet(false, true)) return
        runOnUiThread { untranscribed = todo.size }
        asrIo.execute {
            try {
                Processor.transcribe(this, todo, wait = false, stop = { isDestroyed }) { shot, text, left ->
                    runOnUiThread {
                        if (text != null) shots = shots?.map { if (it.baseName == shot.baseName) it.copy(transcript = text).withTodos() else it }
                        untranscribed = left
                    }
                }
            } finally {
                transcribing.set(false)
                runOnUiThread { untranscribed = 0 }
            }
        }
    }

    override fun onDestroy() {
        io.shutdown() // queued work (a committed delete) still runs
        thumbs.evictAll()
        ocrIo.shutdownNow()
        asrIo.shutdownNow()
        super.onDestroy()
    }

    /** No screenshots and a blank Recents card while vault items are on screen. */
    private fun secure(on: Boolean) {
        if (on) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE) else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
    }

    private suspend fun loadThumb(uri: Uri): ImageBitmap? = thumbs.get(uri) ?: withContext(Dispatchers.IO) {
        runCatching { contentResolver.loadThumbnail(uri, Size(540, 720), null).asImageBitmap() }
            .getOrNull()?.also { thumbs.put(uri, it) }
    }
}

/**
 * Decoded thumbnails, shared by the cards so one scrolled back into view starts with its picture instead of
 * a blank frame and a fade. Emptied on resume (the editor overwrites files in place) and on destroy.
 */
private val thumbs = LruCache<Uri, ImageBitmap>(80)

internal const val EXTRA_NEW_NOTE = "new_note"
private const val PREF_TODO_BY_DEADLINE = "todo_by_deadline"
private const val PREF_ASKED_NOTIFY = "asked_todo_notify"
private const val VAULT = "vault"

/** True from a vault unlock until the app leaves the screen. The gallery and the viewer both read it. */
internal var vaultUnlocked by mutableStateOf(false)

private var vaultScreens = 0 // gallery and viewer screens started; 0 means the app is in the background

internal fun vaultScreenStarted() {
    vaultScreens++
}

/** Locks the vault once no gallery or viewer screen is visible. A rotation does not count. */
internal fun vaultScreenStopped(activity: Activity) {
    if (--vaultScreens <= 0 && !activity.isChangingConfigurations) {
        vaultScreens = 0
        vaultUnlocked = false
    }
}

/** Asks for a fingerprint, face or the screen lock. A phone with only a PIN works too. Reports whether it worked. */
internal fun unlockVault(activity: Activity, done: (Boolean) -> Unit) {
    if (vaultUnlocked) return done(true)
    val callback = object : BiometricPrompt.AuthenticationCallback() {
        override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
            vaultUnlocked = true
            done(true)
        }

        override fun onAuthenticationError(code: Int, message: CharSequence) {
            // Cancelling needs no message; anything else (no screen lock set, too many tries) says why.
            if (code != BiometricPrompt.BIOMETRIC_ERROR_USER_CANCELED && code != BiometricPrompt.BIOMETRIC_ERROR_CANCELED) {
                Toast.makeText(activity, message, Toast.LENGTH_SHORT).show()
            }
            done(false)
        }
    }
    BiometricPrompt.Builder(activity)
        .setTitle(activity.getString(R.string.vault_unlock_title))
        .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.DEVICE_CREDENTIAL)
        .build()
        .authenticate(CancellationSignal(), activity.mainExecutor, callback)
}

/** Set by the viewer's Delete just before it opens the gallery, which then deletes it with Undo. */
internal var deleteHandoff: Uri? = null

/** Selected memories waiting for the system document picker to return a destination Uri. */
private var exportHandoff: List<Shot> = emptyList()

/** Off in Settings: screenshot text gives no to-do suggestions, waiting-on items or payment requests. Set on resume. */
private var todosFromImages = true

/** On in Settings: ticking a to-do deletes it. Set on resume. */
private var deleteDoneTodos = false

/** Same split as the viewer: the user's own words are to-dos, screenshot-only ones wait as suggestions until added or hidden. */
private fun Shot.withTodos(): Shot {
    val split = Todos.split(listOf(caption, transcript), if (todosFromImages) ocrText else "")
    val (checklist, open) = Todos.shown(split, keptTodos, dismissedTodos)
    return copy(
        todos = checklist,
        suggested = open,
        waiting = split.waiting.map { it.label },
    )
}

/** The gallery parts that each have a switch in Settings, read on resume. All on by default. */
private data class GalleryUi(
    val hero: Boolean = true,
    val banner: Boolean = true,
    val search: Boolean = true,
    val todoFilter: Boolean = true,
    val tabs: Boolean = true,
    val pinnedTab: Boolean = true,
    val pdfTab: Boolean = true,
    val voiceTab: Boolean = true,
    val peopleTabs: Boolean = true,
    val todos: Boolean = true,
    val newButtons: Boolean = true,
    val progress: Boolean = true,
    val cardTitles: Boolean = true,
    val cardBadges: Boolean = true,
    val swipeTabs: Boolean = true,
    val swipeCards: Boolean = true,
)

/** The two parts of the home screen, switched by the dock at the bottom. */
private enum class Section { Memories, Todos }

/**
 * One tab: All, Pinned, PDFs (if any exist), Voice notes, one per tagged person, (if switched on) one per app the
 * screenshots were taken in, and Vault, always last and always there.
 */
private class Tab(val key: String, val label: String, val icon: ImageVector)

/** Six ways to lay the memories out. */
private enum class GalleryLayout(val label: String, val icon: ImageVector) {
    Staggered("Staggered", Icons.Rounded.ViewQuilt),
    Grid("Grid", Icons.Rounded.GridView),
    Compact("Compact", Icons.Rounded.ViewModule),
    List("List", Icons.Rounded.ViewList),
    Large("Large", Icons.Rounded.ViewAgenda),
    Magazine("Magazine", Icons.Rounded.Dashboard),
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun GalleryScreen(
    shots: List<Shot>?,
    vault: List<Shot>,
    vaultOpen: Boolean,
    onUnlockVault: (then: () -> Unit) -> Unit,
    onSecure: (Boolean) -> Unit,
    tags: Map<String, List<Tag>>,
    unscanned: Int,
    untranscribed: Int,
    noteOpen: Boolean,
    layout: GalleryLayout,
    onLayout: (GalleryLayout) -> Unit,
    groupByApp: Boolean,
    todayStrip: Boolean,
    ui: GalleryUi,
    byDeadline: Boolean,
    onByDeadline: (Boolean) -> Unit,
    onNoteOpen: (Boolean) -> Unit,
    onNote: (String) -> Unit,
    onMemo: () -> Unit,
    isDefault: Boolean,
    loadThumb: suspend (Uri) -> ImageBitmap?,
    onOpen: (Shot) -> Unit,
    onDelete: (List<Shot>) -> Unit,
    onUndoDelete: () -> Unit,
    onCommitDelete: () -> Unit,
    pendingDeleteCount: Int,
    deleteTick: Int,
    onPin: (List<Shot>, Boolean) -> Unit,
    onExportZip: (List<Shot>) -> Unit,
    onExportPdf: (List<Shot>) -> Unit,
    onSetDefault: () -> Unit,
    onSetup: () -> Unit,
    onTodo: (Shot, String, Boolean) -> Unit,
    onTodoState: (Shot, String, Int?) -> Unit,
) {
    var pickedSection by rememberSaveable { mutableStateOf(Section.Memories) }
    val section = if (ui.todos) pickedSection else Section.Memories
    val openTodos = shots.orEmpty().sumOf { s -> s.todos.count { it !in s.doneTodos } }
    // When each to-do is due by its own words (base to item) and the Today strip, worked out once per list change.
    // Off the main thread: shots changes once per scanned screenshot, and running the date parser over every to-do
    // each time stuttered the grid. The grid waits for the first result so the strip never pops in and shoves it down.
    val now = remember(shots) { System.currentTimeMillis() }
    val fallbackTitle = stringResource(R.string.today_fallback_title)
    val today by produceState<Pair<Map<Pair<String, String>, Long>, Agenda?>?>(null, shots, todayStrip) {
        val all = shots ?: return@produceState
        value = withContext(Dispatchers.Default) {
            val zone = ZoneId.systemDefault()
            val dues = buildMap { all.forEach { s -> s.todos.forEach { item -> Todos.due(item, now, zone)?.let { put(s.baseName to item, it) } } } }
            dues to if (!todayStrip) null else Agendas.build(
                reminders = all.filter { it.remindAt > 0 }.map { s ->
                    val title = Titles.of(s.caption, s.ocrText) ?: s.todos.firstOrNull() ?: fallbackTitle
                    Entry(s.baseName, title, s.remindAt, Kind.REMINDER)
                },
                dueTodos = all.flatMap { s ->
                    s.todos.filter { it !in s.doneTodos }.mapNotNull { item -> dues[s.baseName to item]?.let { Entry(s.baseName, item, it, Kind.TODO) } }
                },
                handled = all.filter { it.remindAt > 0 && it.handledAt >= it.remindAt }.map { it.baseName }.toSet(),
                now = now,
                zone = zone,
            )
        }
    }
    val dues = today?.first.orEmpty()
    val agenda = today?.second
    // Long-press a card to start selecting; while anything is selected, taps toggle cards.
    var selected by remember { mutableStateOf(emptySet<Uri>()) }
    var query by remember { mutableStateOf("") }
    var searchFocused by remember { mutableStateOf(false) }
    var todosOnly by remember { mutableStateOf(false) }
    // A search or filter that is switched off must not keep filtering out of sight.
    LaunchedEffect(ui) {
        if (!ui.search) query = ""
        if (!ui.todoFilter) todosOnly = false
    }
    val context = LocalContext.current
    // Full-text hits find words in any order and ignore accents. Waits a beat so typing never queues a query per key.
    val ftsHits by produceState(emptySet<String>(), query, shots) {
        if (query.isBlank()) {
            value = emptySet()
            return@produceState
        }
        delay(150)
        value = withContext(Dispatchers.IO) { MemoryMeta(context).search(query) }
    }
    var tabKey by rememberSaveable { mutableStateOf("all") }
    var layoutMenu by remember { mutableStateOf(false) }
    var exportMenu by remember { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var todoJob by remember { mutableStateOf<Job?>(null) }
    // The delete snackbar is the only thing that commits the delete, so the list stays reversible.
    LaunchedEffect(deleteTick, pendingDeleteCount) {
        if (deleteTick == 0 || pendingDeleteCount == 0) return@LaunchedEffect
        val result = snackbar.showSnackbar(
            message = if (pendingDeleteCount == 1) "Deleted 1 memory" else "Deleted $pendingDeleteCount memories",
            actionLabel = "Undo",
            duration = SnackbarDuration.Short,
        )
        if (result == SnackbarResult.ActionPerformed) onUndoDelete() else onCommitDelete()
    }
    // A ticked to-do sinks to the bottom and a suggestion leaves its list, so offer a way back right away.
    fun offerUndo(message: String, undo: () -> Unit) {
        todoJob?.cancel()
        todoJob = scope.launch {
            val result = snackbar.showSnackbar(message = message, actionLabel = "Undo", duration = SnackbarDuration.Short)
            if (result == SnackbarResult.ActionPerformed) undo()
        }
    }
    // Deleting only hides the item (the dismissed state), so the memory's own text never changes. Undo puts the old state back.
    val deletedMsg = stringResource(R.string.todo_deleted)
    val onDeleteTodo: (Shot, String) -> Unit = { shot, item ->
        val before = if (item in shot.keptTodos) MemoryMeta.STATE_KEPT else null
        onTodoState(shot, item, MemoryMeta.STATE_DISMISSED)
        offerUndo(deletedMsg) { onTodoState(shot, item, before) }
    }
    val onTickTodo: (Shot, String, Boolean) -> Unit = { shot, item, done ->
        if (done && deleteDoneTodos && item in shot.todos) {
            onDeleteTodo(shot, item)
        } else {
            onTodo(shot, item, done)
            offerUndo(if (done) "Marked done" else "Marked not done") { onTodo(shot, item, !done) }
        }
    }
    val addedMsg = stringResource(R.string.dock_todo_added)
    val hiddenMsg = stringResource(R.string.dock_todo_hidden)
    val onSuggestion: (Shot, String, Int) -> Unit = { shot, item, state ->
        onTodoState(shot, item, state)
        offerUndo(if (state == MemoryMeta.STATE_KEPT) addedMsg else hiddenMsg) { onTodoState(shot, item, null) }
    }
    val vaultLabel = stringResource(R.string.vault_tab)
    val tabs = remember(shots, groupByApp, tags, vaultLabel, ui) {
        buildList {
            add(Tab("all", "All", Icons.Rounded.PhotoLibrary))
            if (!ui.tabs) return@buildList // no tab row: everything shows, and the vault stays out of reach
            if (ui.pinnedTab) add(Tab("pinned", "Pinned", Icons.Rounded.Star))
            if (ui.pdfTab && shots.orEmpty().any { it.pdfUri != null }) add(Tab("pdf", "PDFs", Icons.Rounded.PictureAsPdf))
            if (ui.voiceTab) add(Tab("voice", "Voice notes", Icons.Rounded.Mic))
            // One per person tagged on a memory, the most tagged first. Names match in any case.
            if (ui.peopleTabs) shots.orEmpty().flatMap { s -> tags[s.baseName].orEmpty().filter { it.kind == Tag.PERSON } }
                .groupBy { it.name.lowercase() }.values
                .sortedByDescending { it.size }
                .forEach { add(Tab("person:${it.first().name}", it.first().name, Icons.Rounded.Person)) }
            if (groupByApp) {
                shots.orEmpty().filter { it.app.isNotEmpty() }.groupBy { it.app }.entries
                    .sortedByDescending { it.value.size }
                    .forEach { add(Tab("app:${it.key}", it.value.first().appLabel, Icons.Rounded.Apps)) }
            }
            add(Tab(VAULT, vaultLabel, Icons.Rounded.Lock))
        }
    }
    // A tab that is gone falls back to All, and so does the vault once it locks.
    val tab = tabs.firstOrNull { it.key == tabKey && (it.key != VAULT || vaultOpen) } ?: tabs.first()
    val inVault = tab.key == VAULT
    LaunchedEffect(inVault && section == Section.Memories) { onSecure(inVault && section == Section.Memories) }
    val selecting = selected.isNotEmpty()
    val chosen = (shots.orEmpty() + vault).filter { it.uri in selected }
    BackHandler(enabled = selecting) { selected = emptySet() }

    // Remembered: it scans every memory's OCR text, and this screen recomposes on each selection tap and keystroke.
    val visible = remember(shots, vault, inVault, tab.key, todosOnly, query, ftsHits, tags) {
        val q = query.trim()
        (if (inVault) vault else shots.orEmpty()).filter {
            (tab.key == "all" || inVault || (tab.key == "pinned" && it.pinned) || (tab.key == "pdf" && it.pdfUri != null) ||
                (tab.key == "voice" && it.noteUri != null) || tab.key == "app:${it.app}" ||
                tags[it.baseName].orEmpty().any { t -> t.kind == Tag.PERSON && tab.key.equals("person:${t.name}", ignoreCase = true) }) &&
                (!todosOnly || it.todos.isNotEmpty()) &&
                (q.isEmpty() || it.baseName in ftsHits ||
                    it.caption.contains(q, ignoreCase = true) ||
                    it.ocrText.contains(q, ignoreCase = true) ||
                    it.transcript.contains(q, ignoreCase = true) ||
                    tags[it.baseName].orEmpty().any { t -> t.name.contains(q, ignoreCase = true) })
        }
    }

    // A soft wash of the theme's colour at the top that settles into the plain surface lower down.
    val scheme = MaterialTheme.colorScheme
    val wash = Brush.verticalGradient(0f to scheme.primaryContainer.copy(alpha = 0.65f), 0.5f to scheme.surface, 1f to scheme.surface)
    Scaffold(
        modifier = Modifier.background(wash),
        containerColor = Color.Transparent,
        contentColor = scheme.onSurface, // a transparent container gives no content colour, so text came out black
        snackbarHost = { SnackbarHost(snackbar) },
        floatingActionButton = {
            AnimatedVisibility(visible = !selecting && ui.newButtons, enter = scaleIn() + fadeIn(), exit = scaleOut() + fadeOut()) {
                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (section == Section.Memories) {
                        SmallFloatingActionButton(onClick = onMemo) {
                            Icon(Icons.Rounded.Mic, contentDescription = "Record a voice note")
                        }
                    }
                    ExtendedFloatingActionButton(onClick = { onNoteOpen(true) }) {
                        Icon(if (section == Section.Todos) Icons.Rounded.Checklist else Icons.Rounded.Edit, contentDescription = null)
                        Spacer(Modifier.width(12.dp))
                        Text(if (section == Section.Todos) "New to-do" else "New note")
                    }
                }
            }
        },
        bottomBar = {
            AnimatedVisibility(visible = !selecting && ui.todos, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
                Box(
                    Modifier.fillMaxWidth().navigationBarsPadding().padding(top = 4.dp, bottom = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Dock(section, openTodos) { pickedSection = it; selected = emptySet() }
                }
            }
        },
        topBar = {
            TopAppBar(
                title = {
                    Crossfade(if (selecting) "${chosen.size} selected" else "Thinking Space", label = "title") {
                        Text(it, style = MaterialTheme.typography.titleLargeEmphasized)
                    }
                },
                navigationIcon = {
                    if (selecting) {
                        IconButton(onClick = { selected = emptySet() }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Cancel selection")
                        }
                    }
                },
                actions = {
                    if (selecting) {
                        val allPinned = chosen.all { it.pinned }
                        IconButton(onClick = { onPin(chosen, !allPinned); selected = emptySet() }) {
                            Icon(
                                if (allPinned) Icons.Rounded.StarBorder else Icons.Rounded.Star,
                                contentDescription = if (allPinned) "Unpin selected" else "Pin selected",
                            )
                        }
                        Box {
                            IconButton(onClick = { exportMenu = true }) {
                                Icon(Icons.Rounded.IosShare, contentDescription = "Export")
                            }
                            DropdownMenu(expanded = exportMenu, onDismissRequest = { exportMenu = false }) {
                                DropdownMenuItem(
                                    text = { Text("Markdown (zip)") },
                                    leadingIcon = { Icon(Icons.Rounded.Description, contentDescription = null) },
                                    onClick = {
                                        exportMenu = false
                                        val picked = chosen
                                        selected = emptySet()
                                        onExportZip(picked)
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("PDF") },
                                    leadingIcon = { Icon(Icons.Rounded.PictureAsPdf, contentDescription = null) },
                                    onClick = {
                                        exportMenu = false
                                        val picked = chosen
                                        selected = emptySet()
                                        onExportPdf(picked)
                                    },
                                )
                            }
                        }
                        IconButton(onClick = { selected = emptySet(); onDelete(chosen) }) {
                            Icon(Icons.Rounded.Delete, contentDescription = "Delete selected")
                        }
                    } else {
                        Box {
                            IconButton(onClick = { layoutMenu = true }) {
                                Icon(layout.icon, contentDescription = "Change layout")
                            }
                            DropdownMenu(expanded = layoutMenu, onDismissRequest = { layoutMenu = false }) {
                                GalleryLayout.entries.forEach { option ->
                                    DropdownMenuItem(
                                        text = { Text(option.label) },
                                        leadingIcon = { Icon(option.icon, contentDescription = null) },
                                        trailingIcon = { if (option == layout) Icon(Icons.Rounded.CheckCircle, contentDescription = "Current layout") },
                                        onClick = { layoutMenu = false; onLayout(option) },
                                    )
                                }
                            }
                        }
                        FilledTonalIconButton(onClick = onSetup) {
                            Icon(Icons.Rounded.Settings, contentDescription = "Settings")
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Transparent,
                    scrolledContainerColor = Color.Transparent,
                ),
            )
        },
    ) { padding ->
        when {
            shots == null || today == null -> Unit
            section == Section.Todos -> TodoList(shots, tags, dues, now, byDeadline, onByDeadline, loadThumb, padding, onOpen, onTickTodo, onDeleteTodo, onSuggestion)
            shots.isEmpty() && vault.isEmpty() -> EmptyState(isDefault, onSetDefault, onSetup, Modifier.padding(padding))
            else -> {
            // Swipe sideways for the next or previous tab, never into a locked vault. A swipe that starts on a card
            // belongs to the card (see SwipeCard): it takes the drag first, so this one only sees drags elsewhere.
            val swipeTabs = tabs.filter { it.key != VAULT || vaultOpen }
            val swipe = if (!ui.swipeTabs || tabs.size < 2) Modifier else Modifier.pointerInput(swipeTabs, tab.key) {
                var dx = 0f
                detectHorizontalDragGestures(
                    onDragStart = { dx = 0f },
                    onDragEnd = {
                        val next = swipeTabs.indexOfFirst { it.key == tab.key } + if (dx < 0) 1 else -1
                        if (abs(dx) > 56.dp.toPx() && next in swipeTabs.indices) tabKey = swipeTabs[next].key
                    },
                ) { change, amount -> change.consume(); dx += amount }
            }
            Column(Modifier.fillMaxSize().padding(top = padding.calculateTopPadding()).then(swipe)) {
            // The tabs sit right under the title bar and stay put while the cards scroll.
            if (tabs.size > 1) Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                tabs.forEach { option ->
                    key(option.key) {
                        // Keeps the chosen tab in view, also when a swipe picked it.
                        val bring = remember { BringIntoViewRequester() }
                        if (tab.key == option.key) LaunchedEffect(Unit) { bring.bringIntoView() }
                        ToggleButton(
                            checked = tab.key == option.key,
                            onCheckedChange = {
                                if (option.key == VAULT && !vaultOpen) onUnlockVault { tabKey = VAULT } else tabKey = option.key
                            },
                            modifier = Modifier.bringIntoViewRequester(bring),
                        ) {
                            Icon(option.icon, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(option.label, maxLines = 1)
                        }
                    }
                }
            }
            LazyVerticalStaggeredGrid(
                columns = StaggeredGridCells.Fixed(
                    when (layout) {
                        GalleryLayout.Compact -> 3
                        GalleryLayout.List, GalleryLayout.Large -> 1
                        else -> 2
                    },
                ),
                modifier = Modifier.fillMaxWidth().weight(1f),
                contentPadding = PaddingValues(
                    start = 20.dp,
                    end = 20.dp,
                    top = 4.dp,
                    bottom = padding.calculateBottomPadding() + 96.dp,
                ),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalItemSpacing = 14.dp,
            ) {
                item(span = StaggeredGridItemSpan.FullLine) {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        if (!selecting && ui.hero) {
                            Hero(
                                total = shots.size,
                                pinned = shots.count { it.pinned },
                                voice = shots.count { it.noteUri != null },
                            )
                        }
                        if (!isDefault && ui.banner) DefaultBanner(onSetDefault)
                        agenda?.let { a -> TodayStrip(a) { e -> shots.firstOrNull { it.baseName == e.base }?.let(onOpen) } }
                        if (ui.search) TextField(
                            value = query,
                            onValueChange = { query = it },
                            modifier = Modifier.fillMaxWidth().onFocusChanged { searchFocused = it.isFocused },
                            placeholder = { Text("Search notes, text in images and voice notes") },
                            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                            trailingIcon = {
                                if (query.isNotEmpty()) {
                                    IconButton(onClick = { query = "" }) {
                                        Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                                    }
                                }
                            },
                            singleLine = true,
                            shape = CircleShape,
                            colors = TextFieldDefaults.colors(
                                focusedContainerColor = scheme.surfaceContainerHigh,
                                unfocusedContainerColor = scheme.surfaceContainerHigh,
                                focusedIndicatorColor = Color.Transparent,
                                unfocusedIndicatorColor = Color.Transparent,
                            ),
                        )
                        AnimatedVisibility(
                            ui.todoFilter && (searchFocused || query.isNotEmpty() || todosOnly),
                            enter = expandVertically() + fadeIn(),
                            exit = shrinkVertically() + fadeOut(),
                        ) {
                            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilterChip(
                                    selected = todosOnly,
                                    onClick = { todosOnly = !todosOnly },
                                    label = { Text("Has to-dos") },
                                    leadingIcon = { Icon(Icons.Rounded.Checklist, contentDescription = null, Modifier.size(18.dp)) },
                                )
                            }
                        }
                        if (ui.progress && untranscribed > 0) {
                            Row(
                                modifier = Modifier.padding(horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                LoadingIndicator(Modifier.size(36.dp))
                                Text(
                                    "Writing out $untranscribed voice note${if (untranscribed == 1) "" else "s"}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        // Keeps the last count while the row slides away, so it never says "0 screenshots".
                        var lastCount by remember { mutableIntStateOf(1) }
                        LaunchedEffect(unscanned) { if (unscanned > 0) lastCount = unscanned }
                        AnimatedVisibility(ui.progress && unscanned > 0, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                            Row(
                                modifier = Modifier.padding(horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                LoadingIndicator(Modifier.size(36.dp))
                                Text(
                                    "Reading text in $lastCount screenshot${if (lastCount == 1) "" else "s"}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
                if (visible.isEmpty()) {
                    item(span = StaggeredGridItemSpan.FullLine) {
                        Text(
                            if (inVault && vault.isEmpty()) stringResource(R.string.vault_empty) else "Nothing matches.",
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 48.dp),
                            textAlign = TextAlign.Center,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                itemsIndexed(
                    visible,
                    key = { _, shot -> shot.uri.toString() },
                    span = { index, _ -> if (layout == GalleryLayout.Magazine && index == 0) StaggeredGridItemSpan.FullLine else StaggeredGridItemSpan.SingleLane },
                ) { index, shot ->
                    val isSelected = shot.uri in selected
                    fun toggle() { selected = if (isSelected) selected - shot.uri else selected + shot.uri }
                    val open = { if (selecting) toggle() else onOpen(shot) }
                    SwipeCard(
                        enabled = ui.swipeCards && !selecting,
                        pinned = shot.pinned,
                        onPin = { onPin(listOf(shot), !shot.pinned) },
                        onDelete = { onDelete(listOf(shot)) },
                        modifier = Modifier.animateItem(), // cards glide when one is deleted, pinned or filtered out
                    ) {
                    if (layout == GalleryLayout.List) {
                        ShotRow(shot, loadThumb, selecting, isSelected, open, ::toggle, ui.cardTitles, ui.cardBadges)
                    } else {
                        ShotCard(
                            shot, loadThumb,
                            index = index,
                            selecting = selecting,
                            selected = isSelected,
                            onClick = open,
                            onLongClick = ::toggle,
                            ratio = when (layout) {
                                GalleryLayout.Grid -> 0.75f
                                GalleryLayout.Compact -> 0.7f
                                GalleryLayout.Large -> 0.8f
                                GalleryLayout.Magazine -> if (index == 0) 1.4f else null
                                else -> null
                            },
                            compact = layout == GalleryLayout.Compact,
                            titles = ui.cardTitles,
                            badges = ui.cardBadges,
                        )
                    }
                    }
                }
            }
            }
            }
        }
    }

    if (noteOpen) {
        var text by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { onNoteOpen(false) },
            title = { Text(if (section == Section.Todos) "New to-do" else "New note") },
            text = {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text(if (section == Section.Todos) "One to-do per line" else "Write or paste anything") },
                    minLines = 4,
                    maxLines = 10,
                )
            },
            confirmButton = {
                TextButton(enabled = text.isNotBlank(), onClick = {
                    // Saved as a note card under a "To do" heading, so every line turns into a to-do.
                    onNote(if (section == Section.Todos) "To do\n${text.trim()}" else text)
                    onNoteOpen(false)
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { onNoteOpen(false) }) { Text("Cancel") } },
        )
    }
}

/** Floating pill at the bottom: Memories | To-dos (with how many are still open). */
@Composable
private fun Dock(section: Section, openTodos: Int, onSection: (Section) -> Unit) {
    Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerHighest, shadowElevation = 6.dp, tonalElevation = 3.dp) {
        Row(Modifier.padding(6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            ToggleButton(checked = section == Section.Memories, onCheckedChange = { onSection(Section.Memories) }) {
                Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                ButtonText("Memories", maxLines = 1)
            }
            ToggleButton(checked = section == Section.Todos, onCheckedChange = { onSection(Section.Todos) }) {
                Icon(Icons.Rounded.Checklist, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                ButtonText(if (openTodos > 0) "To-dos \u00b7 $openTodos" else "To-dos", maxLines = 1)
            }
        }
    }
}

/**
 * Every to-do found in the memories, grouped by the memory it came from (tap the header to open it).
 * Memories with open items come first; ticked items sink to the bottom of their group.
 */
@Composable
private fun TodoList(
    shots: List<Shot>,
    tags: Map<String, List<Tag>>,
    dues: Map<Pair<String, String>, Long>,
    now: Long,
    byDeadline: Boolean,
    onByDeadline: (Boolean) -> Unit,
    loadThumb: suspend (Uri) -> ImageBitmap?,
    padding: PaddingValues,
    onOpen: (Shot) -> Unit,
    onTodo: (Shot, String, Boolean) -> Unit,
    onDelete: (Shot, String) -> Unit,
    onSuggestion: (Shot, String, Int) -> Unit,
) {
    // A to-do's own date wins, else the memory's reminder.
    fun due(s: Shot, item: String): Long? = dues[s.baseName to item] ?: s.remindAt.takeIf { it > 0 }
    fun soonest(s: Shot): Long = s.todos.filter { it !in s.doneTodos }.minOfOrNull { due(s, it) ?: Long.MAX_VALUE } ?: Long.MAX_VALUE
    // Sorts are stable, so ties (and everything with no due date) stay newest first.
    val groups = shots.filter { it.todos.isNotEmpty() }.sortedWith(
        if (byDeadline) compareBy<Shot>({ s -> s.todos.all { it in s.doneTodos } }, { soonest(it) })
        else compareBy<Shot> { s -> s.todos.all { it in s.doneTodos } },
    )
    val open = groups.sumOf { s -> s.todos.count { it !in s.doneTodos } }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 20.dp,
            end = 20.dp,
            top = padding.calculateTopPadding() + 8.dp,
            bottom = padding.calculateBottomPadding() + 96.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Column(Modifier.padding(horizontal = 4.dp, vertical = 4.dp)) {
                Text("To-dos", style = MaterialTheme.typography.displaySmall)
                Text(
                    when {
                        groups.isEmpty() -> "Nothing yet"
                        open == 0 -> "All done"
                        else -> "$open open"
                    },
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
                    ToggleButton(
                        checked = !byDeadline,
                        onCheckedChange = { onByDeadline(false) },
                        shapes = ButtonGroupDefaults.connectedLeadingButtonShapes(),
                    ) { ButtonText(stringResource(R.string.todo_order_newest)) }
                    ToggleButton(
                        checked = byDeadline,
                        onCheckedChange = { onByDeadline(true) },
                        shapes = ButtonGroupDefaults.connectedTrailingButtonShapes(),
                    ) { ButtonText(stringResource(R.string.todo_order_deadline)) }
                }
            }
        }
        if (groups.isEmpty() && shots.none { it.waiting.isNotEmpty() || it.suggested.isNotEmpty() }) {
            item {
                Text(
                    "Checklists, \u201cbuy\u2026\u201d, \u201cremember to\u2026\u201d and lines under a \u201cTo do\u201d heading in your screenshots, notes and voice notes show up here.",
                    modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp, horizontal = 12.dp),
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        items(groups, key = { it.uri.toString() }) { shot ->
            Card(
                modifier = Modifier.fillMaxWidth().animateItem(),
                shape = MaterialTheme.shapes.extraLarge,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().clickable { onOpen(shot) }.padding(start = 14.dp, end = 14.dp, top = 14.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    val thumb by produceState(thumbs.get(shot.uri), shot.uri) { value = loadThumb(shot.uri) }
                    Box(Modifier.size(44.dp).clip(MaterialTheme.shapes.medium).background(MaterialTheme.colorScheme.surfaceContainerHighest)) {
                        thumb?.let { Image(it, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
                    }
                    val title = remember(shot.caption, shot.ocrText) { Titles.of(shot.caption, shot.ocrText) }
                    Text(
                        title ?: shot.appLabel.ifEmpty { "Screenshot" },
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                }
                Column(Modifier.padding(bottom = 8.dp)) {
                    shot.todos.sortedWith(
                        if (byDeadline) compareBy<String>({ it in shot.doneTodos }, { due(shot, it) ?: Long.MAX_VALUE })
                        else compareBy<String> { it in shot.doneTodos },
                    ).forEach { item ->
                        val done = item in shot.doneTodos
                        val at = if (done) null else due(shot, item)
                        Row(
                            modifier = Modifier.fillMaxWidth().clickable { onTodo(shot, item, !done) }.padding(horizontal = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(checked = done, onCheckedChange = { onTodo(shot, item, it) })
                            Column(Modifier.weight(1f)) {
                                Text(
                                    item,
                                    style = MaterialTheme.typography.bodyLarge,
                                    textDecoration = if (done) TextDecoration.LineThrough else null,
                                    color = if (done) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                                )
                                if (at != null) {
                                    val late = at < now
                                    Text(
                                        stringResource(if (late) R.string.todo_overdue else R.string.todo_due, whenText(at)),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (late) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            IconButton(onClick = { onDelete(shot, item) }) {
                                Icon(
                                    Icons.Rounded.Delete,
                                    contentDescription = stringResource(R.string.todo_action_delete),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
        // Other people's promises: tick them off like to-dos, but they never count as open.
        val waiting = shots.flatMap { s -> s.waiting.map { s to it } }.sortedBy { (s, item) -> item in s.doneTodos }
        if (waiting.isNotEmpty()) {
            item(key = "waiting") {
                TodoGroup(stringResource(R.string.dock_waiting_on), Modifier.animateItem()) {
                    waiting.forEach { (shot, item) ->
                        val done = item in shot.doneTodos
                        Row(
                            modifier = Modifier.fillMaxWidth().clickable { onTodo(shot, item, !done) }.padding(horizontal = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(checked = done, onCheckedChange = { onTodo(shot, item, it) })
                            Text(
                                item,
                                modifier = Modifier.weight(1f),
                                style = MaterialTheme.typography.bodyLarge,
                                textDecoration = if (done) TextDecoration.LineThrough else null,
                                color = if (done) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                            )
                            // The people tagged on the memory this came from.
                            tags[shot.baseName].orEmpty().filter { it.kind == Tag.PERSON }.forEach { person ->
                                Surface(
                                    modifier = Modifier.padding(start = 6.dp),
                                    shape = MaterialTheme.shapes.small,
                                    color = MaterialTheme.colorScheme.secondaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                ) {
                                    Text(person.name, Modifier.padding(horizontal = 8.dp, vertical = 2.dp), style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
            }
        }
        // Found only in screenshots: the same Add / Not a to-do choice as the viewer. Tap the text to open the memory.
        val suggested = shots.flatMap { s -> s.suggested.map { s to it } }
        if (suggested.isNotEmpty()) {
            item(key = "suggested") {
                TodoGroup(stringResource(R.string.dock_found_in_screenshots), Modifier.animateItem()) {
                    suggested.forEach { (shot, item) ->
                        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                item,
                                style = MaterialTheme.typography.bodyLarge,
                                modifier = Modifier.weight(1f).clickable { onOpen(shot) }.padding(vertical = 10.dp),
                            )
                            TextButton(onClick = { onSuggestion(shot, item, MemoryMeta.STATE_KEPT) }) {
                                Text(stringResource(R.string.todo_action_add))
                            }
                            TextButton(onClick = { onSuggestion(shot, item, MemoryMeta.STATE_DISMISSED) }) {
                                Text(stringResource(R.string.todo_action_dismiss))
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Same date and time format as the viewer's reminder chip. */
@Composable
private fun whenText(at: Long): String = DateUtils.formatDateTime(
    LocalContext.current, at,
    DateUtils.FORMAT_SHOW_TIME or DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_ABBREV_ALL,
)

/** Overdue (in error colours) then what is coming up, as small tappable cards. Not shown when there is nothing. */
@Composable
private fun TodayStrip(agenda: Agenda, onOpen: (Entry) -> Unit) {
    if (agenda.overdue.isEmpty() && agenda.next.isEmpty()) return
    val scheme = MaterialTheme.colorScheme
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        (agenda.overdue.map { it to true } + agenda.next.map { it to false }).forEach { (e, late) ->
            Surface(
                onClick = { onOpen(e) },
                shape = MaterialTheme.shapes.large,
                color = if (late) scheme.errorContainer else scheme.secondaryContainer,
                contentColor = if (late) scheme.onErrorContainer else scheme.onSecondaryContainer,
            ) {
                Row(
                    Modifier.widthIn(max = 240.dp).padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(if (e.kind == Kind.REMINDER) Icons.Rounded.Alarm else Icons.Rounded.Checklist, contentDescription = null, modifier = Modifier.size(18.dp))
                    Column {
                        Text(e.title, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(whenText(e.at), style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
    }
}

/** A titled card for the to-do list's extra groups. */
@Composable
private fun TodoGroup(title: String, modifier: Modifier, content: @Composable () -> Unit) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
    ) {
        Text(
            title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 4.dp),
        )
        Column(Modifier.padding(bottom = 8.dp)) { content() }
    }
}

/**
 * The big colourful header: the memory count as a huge number on a primary-to-tertiary wash, with two
 * soft expressive shapes behind it and small stat pills. Both colours sit at the same tone, so the
 * "on primary" text is readable across the whole gradient.
 */
@Composable
private fun Hero(total: Int, pinned: Int, voice: Int) {
    // Counts up from 0 on first show, and ticks to the new number when it changes. Saveable, so scrolling the
    // header away and back (the grid disposes it) does not replay the count from 0.
    var target by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(total) { target = total }
    val shown by animateIntAsState(target, tween(800, easing = FastOutSlowInEasing), label = "count")
    val scheme = MaterialTheme.colorScheme
    Box(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(40.dp))
            .background(Brush.linearGradient(listOf(scheme.primary, scheme.tertiary))),
    ) {
        Box(
            Modifier
                .align(Alignment.TopEnd)
                .offset(x = 70.dp, y = (-70).dp)
                .size(240.dp)
                .clip(MaterialShapes.Cookie12Sided.toShape())
                .background(scheme.onPrimary.copy(alpha = 0.12f)),
        )
        Box(
            Modifier
                .align(Alignment.BottomEnd)
                .offset(x = (-28).dp, y = 44.dp)
                .size(130.dp)
                .clip(MaterialShapes.Flower.toShape())
                .background(scheme.onTertiary.copy(alpha = 0.16f)),
        )
        Column(Modifier.padding(horizontal = 26.dp, vertical = 24.dp)) {
            Text(
                if (total == 1) "Memory" else "Memories",
                style = MaterialTheme.typography.titleMediumEmphasized,
                color = scheme.onPrimary.copy(alpha = 0.85f),
            )
            Text(
                "$shown",
                style = MaterialTheme.typography.displayLargeEmphasized,
                color = scheme.onPrimary,
            )
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatPill(Icons.Rounded.Star, "$pinned pinned")
                StatPill(Icons.Rounded.Mic, "$voice with a voice note")
            }
        }
    }
}

@Composable
private fun StatPill(icon: ImageVector, label: String) {
    val on = MaterialTheme.colorScheme.onPrimary
    Row(
        Modifier
            .clip(CircleShape)
            .background(on.copy(alpha = 0.18f))
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(icon, contentDescription = null, tint = on, modifier = Modifier.size(18.dp))
        Text(label, style = MaterialTheme.typography.labelLarge, color = on)
    }
}

@Composable
private fun DefaultBanner(onSetDefault: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Box(
        Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.extraLargeIncreased)
            .background(Brush.linearGradient(listOf(scheme.tertiaryContainer, scheme.secondaryContainer))),
    ) {
        Box(
            Modifier
                .align(Alignment.TopEnd)
                .offset(x = 36.dp, y = (-36).dp)
                .size(120.dp)
                .clip(MaterialShapes.Burst.toShape())
                .background(scheme.onTertiaryContainer.copy(alpha = 0.10f)),
        )
        Column(Modifier.padding(22.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                "Make this your default assistant",
                style = MaterialTheme.typography.titleMediumEmphasized,
                color = scheme.onTertiaryContainer,
            )
            Text(
                "Then hold the power button on any screen to save it here.",
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onTertiaryContainer,
            )
            Button(onClick = onSetDefault, shapes = ButtonDefaults.shapes()) { Text("Set as default assistant") }
        }
    }
}

// Cards cycle through three colour families, three heights and a few corner shapes, so the wall of
// screenshots reads as a lively mosaic instead of a spreadsheet.
private val cardRatios = floatArrayOf(0.72f, 0.92f, 0.82f, 0.66f)
private val cardShapes = listOf(
    RoundedCornerShape(36.dp),
    RoundedCornerShape(topStart = 44.dp, topEnd = 14.dp, bottomEnd = 44.dp, bottomStart = 14.dp),
    RoundedCornerShape(topStart = 14.dp, topEnd = 44.dp, bottomEnd = 14.dp, bottomStart = 44.dp),
    RoundedCornerShape(28.dp),
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ShotCard(
    shot: Shot,
    loadThumb: suspend (Uri) -> ImageBitmap?,
    index: Int,
    selecting: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
    ratio: Float? = null,
    compact: Boolean = false,
    titles: Boolean = true,
    badges: Boolean = true,
) {
    val thumb by produceState(thumbs.get(shot.uri), shot.uri) { value = loadThumb(shot.uri) }
    // The first cards rise in one after another. Later ones (scrolled into view) just appear. Saveable, so a
    // card scrolled away and back (the grid keeps its saved state by key) does not hide and rise again.
    var risen by rememberSaveable { mutableStateOf(index >= 10) }
    val appear = remember { Animatable(if (risen) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (appear.value < 1f) {
            delay(index * 50L)
            appear.animateTo(1f, spring(dampingRatio = 0.75f, stiffness = Spring.StiffnessLow))
            risen = true
        }
    }
    val thumbAlpha by animateFloatAsState(if (thumb != null) 1f else 0f, tween(300), label = "thumb")
    val shade by animateFloatAsState(if (selected) 0.25f else 0f, label = "shade")
    val scale by animateFloatAsState(if (selected) 0.92f else 1f, label = "select")
    val scheme = MaterialTheme.colorScheme
    val (frame, onFrame) = when (index % 3) {
        0 -> scheme.primaryContainer to scheme.onPrimaryContainer
        1 -> scheme.tertiaryContainer to scheme.onTertiaryContainer
        else -> scheme.secondaryContainer to scheme.onSecondaryContainer
    }
    Card(
        shape = cardShapes[index % cardShapes.size],
        colors = CardDefaults.cardColors(containerColor = frame, contentColor = onFrame),
        border = if (selected) BorderStroke(3.dp, scheme.primary) else null,
        modifier = modifier
            .graphicsLayer {
                alpha = appear.value.coerceIn(0f, 1f)
                translationY = (1f - appear.value) * 56.dp.toPx()
            }
            .scale(scale)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
    ) {
        Column(Modifier.padding(6.dp)) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(ratio ?: cardRatios[index % cardRatios.size])
                    .clip(RoundedCornerShape(28.dp))
                    .background(scheme.surfaceContainerHighest),
            ) {
                thumb?.let {
                    Image(
                        bitmap = it,
                        contentDescription = if (shot.noteUri != null) "Open memory, has a voice note" else "Open memory",
                        modifier = Modifier.fillMaxSize().graphicsLayer { alpha = thumbAlpha },
                        contentScale = ContentScale.Crop,
                        alignment = Alignment.TopCenter,
                    )
                }
                if (shade > 0f) Box(Modifier.fillMaxSize().background(scheme.primary.copy(alpha = shade)))
                androidx.compose.animation.AnimatedVisibility(
                    visible = selecting,
                    modifier = Modifier.align(Alignment.TopEnd),
                    enter = scaleIn() + fadeIn(),
                    exit = scaleOut() + fadeOut(),
                ) {
                    Icon(
                        if (selected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                        contentDescription = if (selected) "Selected" else "Not selected",
                        tint = if (selected) scheme.primary else Color.White,
                        modifier = Modifier
                            .padding(12.dp)
                            .size(26.dp)
                            .then(if (selected) Modifier.background(Color.White, CircleShape) else Modifier),
                    )
                }
                if (badges && shot.pinned) {
                    Icon(
                        Icons.Rounded.Star,
                        contentDescription = "Pinned",
                        tint = scheme.onTertiary,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(10.dp)
                            .clip(MaterialShapes.Cookie6Sided.toShape())
                            .background(scheme.tertiary)
                            .padding(7.dp)
                            .size(16.dp),
                    )
                }
                if (badges && shot.noteUri != null) {
                    Icon(
                        Icons.Rounded.Mic,
                        contentDescription = "Has a voice note",
                        tint = scheme.onPrimary,
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(10.dp)
                            .clip(MaterialShapes.Cookie9Sided.toShape())
                            .background(scheme.primary)
                            .padding(9.dp)
                            .size(18.dp),
                    )
                }
                if (badges && shot.pdfUri != null) {
                    Icon(
                        Icons.Rounded.PictureAsPdf,
                        contentDescription = "Has a PDF",
                        tint = scheme.onSecondary,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(10.dp)
                            .clip(MaterialShapes.Cookie9Sided.toShape())
                            .background(scheme.secondary)
                            .padding(9.dp)
                            .size(18.dp),
                    )
                }
            }
            if (!compact && titles) {
                // The full caption if there is one, else a short title from the screenshot's text.
                val title = remember(shot.caption, shot.ocrText) { shot.caption.ifBlank { null } ?: Titles.of(null, shot.ocrText) }
                if (title != null) {
                    Text(
                        title,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    )
                }
            }
        }
    }
}

/** The List layout: a small thumbnail, then what the memory is about. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ShotRow(
    shot: Shot,
    loadThumb: suspend (Uri) -> ImageBitmap?,
    selecting: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    titles: Boolean,
    badges: Boolean,
) {
    val thumb by produceState(thumbs.get(shot.uri), shot.uri) { value = loadThumb(shot.uri) }
    val scheme = MaterialTheme.colorScheme
    Card(
        shape = RoundedCornerShape(28.dp),
        colors = CardDefaults.cardColors(containerColor = scheme.surfaceContainerHigh),
        border = if (selected) BorderStroke(3.dp, scheme.primary) else null,
        modifier = Modifier.fillMaxWidth().combinedClickable(onClick = onClick, onLongClick = onLongClick),
    ) {
        Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Box(
                Modifier
                    .size(width = 84.dp, height = 112.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(scheme.surfaceContainerHighest),
            ) {
                thumb?.let {
                    Image(
                        bitmap = it,
                        contentDescription = "Screenshot",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop,
                        alignment = Alignment.TopCenter,
                    )
                }
                if (selecting) {
                    Icon(
                        if (selected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                        contentDescription = if (selected) "Selected" else "Not selected",
                        tint = if (selected) scheme.primary else Color.White,
                        modifier = Modifier.align(Alignment.TopEnd).padding(6.dp).size(22.dp),
                    )
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (titles) {
                    Text(
                        shot.caption.ifBlank { shot.ocrText.lineSequence().firstOrNull { it.isNotBlank() } ?: "Screenshot" },
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (shot.appLabel.isNotEmpty()) {
                        Text(shot.appLabel, style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
                    }
                }
                if (badges) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (shot.pinned) Icon(Icons.Rounded.Star, contentDescription = "Pinned", tint = scheme.tertiary, modifier = Modifier.size(18.dp))
                    if (shot.noteUri != null) Icon(Icons.Rounded.Mic, contentDescription = "Has a voice note", tint = scheme.primary, modifier = Modifier.size(18.dp))
                    if (shot.pdfUri != null) Icon(Icons.Rounded.PictureAsPdf, contentDescription = "Has a PDF", tint = scheme.secondary, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

/**
 * Swipe a card right to pin or unpin it (it springs back), or left to delete it with the usual Undo.
 * Not swipeable while selecting, or when switched off, so a sideways drag then moves between tabs.
 */
@Composable
private fun SwipeCard(
    enabled: Boolean,
    pinned: Boolean,
    onPin: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier,
    content: @Composable () -> Unit,
) {
    // Plain remember, not saveable: a card that comes back through Undo must not come back still swiped away.
    val threshold = SwipeToDismissBoxDefaults.positionalThreshold
    val state = remember { SwipeToDismissBoxState(SwipeToDismissBoxValue.Settled, threshold) }
    val scope = rememberCoroutineScope()
    val scheme = MaterialTheme.colorScheme
    SwipeToDismissBox(
        state = state,
        modifier = modifier,
        gesturesEnabled = enabled,
        onDismiss = { value ->
            if (value == SwipeToDismissBoxValue.StartToEnd) {
                onPin()
                scope.launch { state.reset() }
            } else {
                onDelete()
            }
        },
        backgroundContent = {
            val direction = state.dismissDirection
            // Nothing behind a card at rest, or its rounded corners would show the colour.
            if (direction != SwipeToDismissBoxValue.Settled) {
                val pin = direction == SwipeToDismissBoxValue.StartToEnd
                Box(
                    Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(28.dp))
                        .background(if (pin) scheme.tertiaryContainer else scheme.errorContainer)
                        .padding(horizontal = 24.dp),
                    contentAlignment = if (pin) Alignment.CenterStart else Alignment.CenterEnd,
                ) {
                    Icon(
                        if (!pin) Icons.Rounded.Delete else if (pinned) Icons.Rounded.StarBorder else Icons.Rounded.Star,
                        contentDescription = null,
                        tint = if (pin) scheme.onTertiaryContainer else scheme.onErrorContainer,
                    )
                }
            }
        },
    ) { content() }
}

@Composable
private fun EmptyState(isDefault: Boolean, onSetDefault: () -> Unit, onSetup: () -> Unit, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(40.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Box(
                Modifier
                    .size(190.dp)
                    .clip(MaterialShapes.Cookie12Sided.toShape())
                    .background(Brush.linearGradient(listOf(scheme.primary, scheme.tertiary))),
            )
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = 18.dp, y = (-6).dp)
                    .size(64.dp)
                    .clip(MaterialShapes.Flower.toShape())
                    .background(scheme.secondaryContainer),
            )
            Icon(
                Icons.Rounded.PhotoLibrary,
                contentDescription = null,
                tint = scheme.onPrimary,
                modifier = Modifier.size(72.dp),
            )
        }
        Spacer(Modifier.height(28.dp))
        Text("No memories yet", style = MaterialTheme.typography.headlineMediumEmphasized)
        Spacer(Modifier.height(8.dp))
        Text(
            "Hold the power button on any screen, add a voice note if you like, then tap Save.",
            style = MaterialTheme.typography.bodyLarge,
            color = scheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(24.dp))
        if (isDefault) {
            FilledTonalButton(onClick = onSetup, shapes = ButtonDefaults.shapes()) { Text("Open settings") }
        } else {
            Button(onClick = onSetDefault, shapes = ButtonDefaults.shapes()) { Text("Set as default assistant") }
        }
    }
}
