@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.openthinking.blankassistant

import android.Manifest
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.view.WindowManager
import com.openthinking.blankassistant.storage.AppSettings
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import android.content.Intent
import android.content.pm.PackageManager
import android.widget.Toast
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.text.format.DateUtils
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FloatingToolbarDefaults
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDialog
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.coerceAtLeast
import android.text.format.DateFormat
import java.util.Calendar
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import com.openthinking.blankassistant.events.AddEventActivity
import com.openthinking.blankassistant.events.ReminderOption
import com.openthinking.blankassistant.events.reminderOptions
import com.openthinking.blankassistant.events.whenText
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberCoroutineScope
import com.openthinking.blankassistant.events.Move
import com.openthinking.blankassistant.events.Moves
import com.openthinking.blankassistant.events.MoveCandidates
import com.openthinking.blankassistant.events.title
import com.openthinking.blankassistant.events.whenText
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import kotlinx.coroutines.launch
import com.openthinking.blankassistant.text.TextAction
import com.openthinking.blankassistant.text.TextActions
import com.openthinking.blankassistant.text.Split
import com.openthinking.blankassistant.text.Todos
import androidx.compose.material3.Checkbox
import androidx.compose.ui.text.style.TextDecoration
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import com.openthinking.blankassistant.audio.NotePlayer
import com.openthinking.blankassistant.asr.Transcriber
import com.openthinking.blankassistant.events.CalendarEvent
import com.openthinking.blankassistant.events.EventParser
import com.openthinking.blankassistant.ocr.TextReader
import com.openthinking.blankassistant.work.Processor
import com.openthinking.blankassistant.reminder.Reminders
import com.openthinking.blankassistant.reminder.Rule
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import com.openthinking.blankassistant.storage.CaptureStore
import com.openthinking.blankassistant.storage.MemoryMeta
import com.openthinking.blankassistant.storage.Tag
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.InputChip
import androidx.compose.material3.InputChipDefaults
import androidx.compose.material3.SuggestionChip
import com.openthinking.blankassistant.ui.ButtonText
import com.openthinking.blankassistant.ui.OtsTheme
import com.openthinking.blankassistant.widget.TodayWidget
import kotlinx.coroutines.delay
import timber.log.Timber
import java.util.concurrent.Executors
import androidx.compose.ui.text.style.TextOverflow
import kotlin.math.max
import kotlin.math.min
import android.graphics.Bitmap
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.ui.res.pluralStringResource
import androidx.core.content.FileProvider
import com.openthinking.blankassistant.share.Blur
import com.openthinking.blankassistant.share.Redact
import java.io.File

/**
 * One memory, full size: the screenshot, a text note, a reminder, and the pinned voice note.
 * Pin, Share, Edit and Delete live in the top bar.
 */
class ViewerActivity : ComponentActivity() {

    private val io = Executors.newSingleThreadExecutor()
    // Small database writes from taps and typing, in order. Drained on destroy (never shutdownNow) so none is lost.
    private val metaIo = Executors.newSingleThreadExecutor()
    private val ocrIo = Executors.newSingleThreadExecutor() // OCR takes seconds; keep it off [io]
    private lateinit var uri: Uri
    private lateinit var player: NotePlayer
    private lateinit var meta: MemoryMeta
    private var base by mutableStateOf("")
    private var image by mutableStateOf<ImageBitmap?>(null)
    private var note by mutableStateOf<Uri?>(null)
    private var pdf by mutableStateOf<Uri?>(null)
    private var caption by mutableStateOf("")
    private var pinned by mutableStateOf(false)
    private var remindAt by mutableLongStateOf(0L)
    private var repeat by mutableStateOf<Rule?>(null)
    private var handledAt by mutableLongStateOf(0L)
    private var vaulted = false // set once in onCreate; a move finishes this screen, so it never changes
    private var unlocking = false
    private var moving by mutableStateOf(false)
    private var vaultWarning by mutableStateOf(false)

    // A new reminder, or the next repeat firing, clears the handled time, so any handled time means done.
    private val done get() = handledAt > 0L
    private var ocrText by mutableStateOf<String?>(null) // null = not scanned yet
    private var ocrBusy by mutableStateOf(false)
    private var transcript by mutableStateOf<String?>(null) // null = not written out yet
    private var transcribing by mutableStateOf(false)
    private var doneTodos by mutableStateOf(emptySet<String>())
    private var keptTodos by mutableStateOf(emptySet<String>())
    private var dismissedTodos by mutableStateOf(emptySet<String>())
    private var tags by mutableStateOf(emptyList<Tag>())
    private var tagNames by mutableStateOf(emptyList<Pair<String, Int>>()) // every tag in use, for suggestions
    private val asrIo = Executors.newSingleThreadExecutor()
    private var blurBusy by mutableStateOf(false)
    private var blurRun = 0 // bumped on cancel, so a late result is dropped
    private var blurring by mutableStateOf<Blurring?>(null)
    // The reminder is saved either way, but with notifications off it never shows, so say so.
    private val askNotifications = registerForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (!ok) Toast.makeText(this, R.string.msg_need_notifications, Toast.LENGTH_LONG).show()
    }

    /** The full-size image, every text line found in it (null when the text could not be read), and the lines picked. */
    private class Blurring(val source: Bitmap, val lines: List<Redact.Box>?, val picked: Set<Redact.Box>)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        uri = intent.data ?: return finish()
        vaulted = uri.isVault(this)
        // No screenshots and a blank Recents card for a vaulted memory. Dialogs and sheets inherit this.
        if (vaulted) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        player = NotePlayer(this)
        meta = MemoryMeta(this)
        enableEdgeToEdge()
        setContent {
            OtsTheme {
                if (vaulted && !vaultUnlocked) return@OtsTheme // nothing shows until the vault is unlocked
                ViewerScreen(
                    base = base,
                    vaulted = vaulted,
                    moving = moving,
                    onVault = ::onVault,
                    image = image,
                    hasNote = note != null,
                    onOpenPdf = pdf?.let { { openPdf(it) } },
                    player = player,
                    caption = caption,
                    pinned = pinned,
                    remindAt = remindAt,
                    repeat = repeat,
                    done = done,
                    onDone = ::toggleDone,
                    ocrText = ocrText,
                    ocrBusy = ocrBusy,
                    transcript = transcript,
                    transcribing = transcribing,
                    onTranscribe = ::transcribe,
                    doneTodos = doneTodos,
                    onTodo = { item, done ->
                        val name = base
                        metaIo.execute {
                            if (name.isNotEmpty()) meta.setTodoDone(name, item, done)
                            TodayWidget.refresh(this@ViewerActivity)
                        }
                        doneTodos = if (done) doneTodos + item else doneTodos - item
                    },
                    keptTodos = keptTodos,
                    dismissedTodos = dismissedTodos,
                    onTodoState = { item, state ->
                        if (base.isNotEmpty()) {
                            val name = base
                            metaIo.execute {
                                meta.setTodoState(name, item, state)
                                TodayWidget.refresh(this@ViewerActivity)
                                val kept = meta.keptTodos(name)
                                val dismissed = meta.dismissedTodos(name)
                                runOnUiThread {
                                    if (name != base) return@runOnUiThread
                                    keptTodos = kept
                                    dismissedTodos = dismissed
                                }
                            }
                        } else {
                            when (state) {
                                MemoryMeta.STATE_KEPT -> {
                                    keptTodos = keptTodos + item
                                    dismissedTodos = dismissedTodos - item
                                }
                                MemoryMeta.STATE_DISMISSED -> {
                                    dismissedTodos = dismissedTodos + item
                                    keptTodos = keptTodos - item
                                }
                                else -> {
                                    keptTodos = keptTodos - item
                                    dismissedTodos = dismissedTodos - item
                                }
                            }
                        }
                    },
                    tags = tags,
                    tagNames = tagNames,
                    onAddTag = { name, kind -> editTags { meta.addTag(it, name, kind) } },
                    onRemoveTag = { name -> editTags { meta.removeTag(it, name) } },
                    onReadText = ::readText,
                    onBack = ::finish,
                    // Saved on metaIo, in order: each keystroke rewrote the row and its full-text index on the main thread.
                    onCaption = {
                        caption = it
                        val name = base
                        if (name.isNotEmpty()) metaIo.execute { meta.setCaption(name, it) }
                    },
                    onPin = {
                        pinned = !pinned
                        val name = base
                        val pin = pinned
                        if (name.isNotEmpty()) metaIo.execute { meta.setPinned(name, pin) }
                    },
                    // A new note is saved to the public Recordings folder, so a vaulted memory gets none.
                    onRecordNote = if (vaulted) null else {
                        { if (base.isNotEmpty()) startActivity(Intent(this, MemoActivity::class.java).putExtra(MemoActivity.EXTRA_NOTE_FOR, base)) }
                    },
                    onDeleteNote = ::deleteNote,
                    onShare = { share() },
                    onShareBlurred = ::shareBlurred,
                    onRemind = ::remind,
                    // Normal activity here, so a plain startActivity is fine (unlike from the assistant session).
                    onEdit = { startActivity(Intent().setClassName(packageName, EDITOR_ACTIVITY).setData(uri)) },
                    onDelete = {
                        player.release()
                        // Hand the memory back to the gallery, which deletes it with an Undo snackbar.
                        deleteHandoff = uri
                        startActivity(
                            Intent(this, GalleryActivity::class.java)
                                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
                        )
                        finish()
                    },
                )
                if (blurBusy) {
                    AlertDialog(
                        onDismissRequest = {},
                        text = {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                LoadingIndicator(Modifier.size(40.dp))
                                Text(stringResource(R.string.blur_busy))
                            }
                        },
                        confirmButton = { TextButton(onClick = { blurBusy = false; blurRun++ }) { Text(stringResource(R.string.blur_cancel)) } },
                    )
                }
                blurring?.let { b ->
                    BlurPreview(b.source, b.lines, b.picked, onShare = { blurring = null; sendBlurred(it) }, onCancel = { blurring = null })
                }
                if (vaultWarning) {
                    AlertDialog(
                        onDismissRequest = { vaultWarning = false },
                        title = { Text(stringResource(R.string.vault_warn_title)) },
                        text = { Text(stringResource(R.string.vault_warn_text)) },
                        confirmButton = {
                            TextButton(onClick = {
                                vaultWarning = false
                                AppSettings.prefs(this).edit().putBoolean(PREF_VAULT_WARNED, true).apply()
                                moveVault()
                            }) { Text(stringResource(R.string.vault_warn_ok)) }
                        },
                        dismissButton = { TextButton(onClick = { vaultWarning = false }) { Text(stringResource(R.string.vault_warn_cancel)) } },
                    )
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        vaultScreenStarted()
    }

    // Reload on every resume: the editor overwrites the file in place.
    override fun onResume() {
        super.onResume()
        // Opened from a reminder, or back after the app was in the background: ask again. No means leave.
        if (vaulted && !vaultUnlocked && !unlocking) {
            unlocking = true
            unlockVault(this) { ok ->
                unlocking = false
                if (!ok) finish()
            }
        }
        io.execute {
            // A vaulted memory's note and PDF sit next to it in the vault, not in MediaStore.
            val shot = if (vaulted) CaptureStore.vaultShots(this).find { it.uri == uri } else null
            if (vaulted && shot == null) return@execute runOnUiThread(::finish) // moved out or deleted meanwhile
            val bitmap = decode()
            val found = if (shot != null) shot.noteUri else CaptureStore.findNote(this, uri)
            val name = shot?.baseName ?: CaptureStore.displayName(this, uri)?.let(CaptureStore::baseOf).orEmpty()
            val paper = if (shot != null) shot.pdfUri else name.takeIf { it.isNotEmpty() }?.let { CaptureStore.findPdf(this, it) }
            val handled = meta.handledAt(name)
            val rule = meta.repeat(name)
            val tagList = meta.tags(name)
            val names = meta.allTagNames()
            runOnUiThread {
                if (isDestroyed) return@runOnUiThread
                base = name
                image = bitmap?.asImageBitmap()
                note = found
                pdf = paper
                caption = meta.caption(name)
                pinned = meta.pinned(name)
                remindAt = meta.reminderAt(name).takeIf { it > System.currentTimeMillis() } ?: 0L
                handledAt = handled
                repeat = rule
                ocrText = meta.ocr(name)
                transcript = meta.transcript(name)
                doneTodos = meta.doneTodos(name)
                keptTodos = meta.keptTodos(name)
                dismissedTodos = meta.dismissedTodos(name)
                tags = tagList
                tagNames = names
                if (found != player.loaded) player.load(found)
            }
        }
    }

    override fun onStop() {
        player.pause()
        vaultScreenStopped(this)
        super.onStop()
    }

    /** Moves this memory into the vault, or back out. The very first move in explains the vault first. */
    private fun onVault() {
        if (!vaulted && !AppSettings.prefs(this).getBoolean(PREF_VAULT_WARNED, false)) vaultWarning = true else moveVault()
    }

    /** Runs the move on [io]. Says why on failure; on success this screen closes, since the memory's Uri changed. */
    private fun moveVault() {
        if (base.isEmpty() || moving) return
        moving = true
        val name = base
        val out = vaulted
        io.execute {
            val why = if (out) CaptureStore.fromVault(this, name) else CaptureStore.toVault(this, name)
            // Where the image is now says whether it moved: toVault can report a stuck public file after a good move.
            val inVault = CaptureStore.vaultShots(this).find { it.baseName == name }?.uri
            val moved = (inVault != null) != out
            // CaptureStore moves a pending reminder onto the new Uri itself.
            TodayWidget.refresh(this) // a vaulted memory must leave the home screen
            runOnUiThread {
                moving = false
                if (why != null) {
                    Toast.makeText(this, why, Toast.LENGTH_LONG).show()
                } else {
                    Toast.makeText(this, if (out) R.string.vault_moved_out else R.string.vault_moved_in, Toast.LENGTH_SHORT).show()
                }
                if (moved) finish()
            }
        }
    }

    override fun onDestroy() {
        if (::player.isInitialized) player.release()
        io.shutdownNow()
        metaIo.shutdown()
        ocrIo.shutdownNow()
        asrIo.shutdownNow()
        super.onDestroy()
    }

    private fun openPdf(pdf: Uri) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(pdf, "application/pdf").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(this, R.string.msg_no_pdf_app, Toast.LENGTH_SHORT).show()
        }
    }

    private fun share(stream: Uri = uri, text: String = caption) {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = contentResolver.getType(stream) ?: "image/*"
            putExtra(Intent.EXTRA_STREAM, stream)
            if (text.isNotBlank()) putExtra(Intent.EXTRA_TEXT, text)
            clipData = ClipData.newRawUri("", stream) // lets the chooser pass the read grant on
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        startActivity(Intent.createChooser(send, null))
    }

    /** Reads the text at full size, picks the lines with private details, then opens the preview to check them. */
    private fun shareBlurred() {
        if (blurBusy) return
        blurBusy = true
        val run = ++blurRun
        ocrIo.execute {
            // Same decode as the OCR path, so the boxes are in this bitmap's pixels.
            val bitmap = TextReader.decode(this, uri)
            var lines: List<Redact.Box>? = null
            var picked = emptySet<Redact.Box>()
            if (bitmap != null) TextReader(this).use { reader ->
                if (!reader.loaded) return@use
                val pieces = reader.readPieces(bitmap).map { it.text to Redact.Box(it.box.left, it.box.top, it.box.right, it.box.bottom) }
                lines = pieces.map { it.second }
                picked = Redact.pick(pieces).toSet()
            }
            runOnUiThread {
                if (run != blurRun || isDestroyed) return@runOnUiThread
                blurBusy = false
                if (bitmap == null) Toast.makeText(this, R.string.blur_open_failed, Toast.LENGTH_SHORT).show()
                else blurring = Blurring(bitmap, lines, picked)
            }
        }
    }

    /** Writes the checked image to cacheDir/shared/ (never the gallery) and shares it. Older copies are cleared first. */
    private fun sendBlurred(image: Bitmap) {
        io.execute {
            val dir = File(cacheDir, "shared")
            dir.deleteRecursively()
            dir.mkdirs()
            val file = File(dir, "shared-${System.currentTimeMillis()}.png")
            val ok = runCatching { file.outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) } }
                .onFailure { Timber.e(it, "Could not write the blurred copy") }.getOrDefault(false)
            runOnUiThread {
                if (isDestroyed) return@runOnUiThread
                // The caption is left out: it can hold the same details the blur just hid.
                if (ok) share(FileProvider.getUriForFile(this, "$packageName.files", file), text = "")
                else Toast.makeText(this, R.string.blur_save_failed, Toast.LENGTH_SHORT).show()
            }
        }
    }

    /**
     * Runs OCR on the full-size image. Skipped if the text is already known, unless [force]
     * (the editor changes the image in place, so the saved text can go stale; "Read again" fixes that).
     */
    private fun readText(force: Boolean) {
        if (ocrBusy || base.isEmpty() || (!force && ocrText != null) || !AppSettings.textInImages(this)) return
        ocrBusy = true
        val name = base
        val paper = pdf
        ocrIo.execute {
            val text = TextReader(this).use { Processor.read(this, it, uri, paper) }
            if (text != null) meta.setOcr(name, text)
            runOnUiThread {
                ocrBusy = false
                if (text != null) ocrText = text
            }
        }
    }

    /** Writes the voice note out as text now (the gallery does it in the background for new notes). */
    private fun transcribe() {
        val noteUri = note
        if (transcribing || base.isEmpty() || noteUri == null) return
        if (!Transcriber.busy.tryAcquire()) {
            Toast.makeText(this, R.string.msg_transcribe_busy, Toast.LENGTH_SHORT).show()
            return
        }
        transcribing = true
        val name = base
        asrIo.execute {
            val text = try {
                Transcriber.open(this)?.use { it.transcribe(this, noteUri) }
            } catch (e: Throwable) {
                Timber.e(e, "Transcription failed")
                null // the Retry button stays available
            } finally {
                Transcriber.busy.release()
            }
            if (text != null) meta.setTranscript(name, text)
            runOnUiThread {
                transcribing = false
                if (text != null) transcript = text else Toast.makeText(this, R.string.msg_transcribe_failed, Toast.LENGTH_SHORT).show()
            }
        }
    }

    /** Removes the voice note (and the words written from it); the screenshot stays. */
    private fun deleteNote() {
        val doomed = note ?: return
        player.release()
        io.execute {
            CaptureStore.deleteNote(this, doomed)
            if (base.isNotEmpty()) meta.clearTranscript(base)
            runOnUiThread {
                note = null
                transcript = null
                player.load(null)
            }
        }
    }

    /** Runs a tag change on [io] with this memory's base, then shows the fresh tags and suggestions. */
    private fun editTags(change: (String) -> Unit) {
        if (base.isEmpty()) return
        val name = base
        io.execute {
            change(name)
            val tagList = meta.tags(name)
            val names = meta.allTagNames()
            runOnUiThread {
                if (name != base) return@runOnUiThread
                tags = tagList
                tagNames = names
            }
        }
    }

    /** [at] = epoch millis, or 0 to clear. [rule] = how it repeats, null for once. */
    private fun remind(at: Long, rule: Rule?) {
        if (base.isEmpty()) return
        val name = base
        if (at > 0L && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        io.execute {
            if (at == 0L) {
                Reminders.cancel(this, uri, name)
            } else {
                Reminders.schedule(this, uri, name, at)
                meta.setRepeat(name, rule, at) // after schedule, so nothing in there resets it
                meta.setHandled(name, 0L) // a new reminder is not done yet
            }
        }
        if (at > 0L) handledAt = 0L
        remindAt = at
        repeat = if (at == 0L) null else rule
    }

    /** Marks the memory done, or not done again. Done drops a one-time alarm; a repeating one stays booked. */
    private fun toggleDone() {
        if (base.isEmpty()) return
        val name = base
        val at = if (done) 0L else System.currentTimeMillis()
        val dropAlarm = at > 0L && remindAt > 0L && repeat == null
        handledAt = at
        if (dropAlarm) remindAt = 0L
        io.execute {
            meta.setHandled(name, at)
            if (dropAlarm) Reminders.cancel(this, uri, name)
            TodayWidget.refresh(this)
        }
    }

    /** Decodes at most ~2048 px on the long edge; plenty for a phone screen. */
    private fun decode() = runCatching {
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(contentResolver, uri)) { decoder, info, _ ->
            val longest = max(info.size.width, info.size.height)
            if (longest > MAX_DIMENSION) decoder.setTargetSampleSize((longest + MAX_DIMENSION - 1) / MAX_DIMENSION)
        }
    }.onFailure { Timber.e(it, "Could not decode $uri") }.getOrNull()

    private companion object {
        const val PREF_VAULT_WARNED = "vault_warned"
        const val MAX_DIMENSION = 2048
        const val EDITOR_ACTIVITY = "com.openthinking.blankassistant.editor.EditorActivity"
    }
}

/** True for a vaulted memory's Uri: those come from the app's own FileProvider, public ones from MediaStore. */
internal fun Uri.isVault(context: Context) = authority == "${context.packageName}.files"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ViewerScreen(
    base: String,
    vaulted: Boolean,
    moving: Boolean,
    onVault: () -> Unit,
    image: ImageBitmap?,
    hasNote: Boolean,
    onOpenPdf: (() -> Unit)?,
    player: NotePlayer,
    caption: String,
    pinned: Boolean,
    remindAt: Long,
    repeat: Rule?,
    done: Boolean,
    onDone: () -> Unit,
    ocrText: String?,
    ocrBusy: Boolean,
    transcript: String?,
    transcribing: Boolean,
    onTranscribe: () -> Unit,
    doneTodos: Set<String>,
    onTodo: (String, Boolean) -> Unit,
    keptTodos: Set<String>,
    dismissedTodos: Set<String>,
    onTodoState: (String, Int?) -> Unit,
    tags: List<Tag>,
    tagNames: List<Pair<String, Int>>,
    onAddTag: (String, Int) -> Unit,
    onRemoveTag: (String) -> Unit,
    onReadText: (force: Boolean) -> Unit,
    onBack: () -> Unit,
    onCaption: (String) -> Unit,
    onPin: () -> Unit,
    onRecordNote: (() -> Unit)?,
    onDeleteNote: () -> Unit,
    onShare: () -> Unit,
    onShareBlurred: () -> Unit,
    onRemind: (Long, Rule?) -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    var confirmDelete by remember { mutableStateOf(false) }
    var confirmDeleteNote by remember { mutableStateOf(false) }
    var showText by remember { mutableStateOf(false) }
    var showTranscript by remember { mutableStateOf(false) }
    var zoom by remember { mutableStateOf(false) }
    var addingTag by remember { mutableStateOf(false) }
    val context = LocalContext.current
    // Feature switches from Settings, read once per screen. Off means the work is skipped, not just hidden.
    val readsText = remember { AppSettings.textInImages(context) }
    val dates = remember { AppSettings.datesAndEvents(context) }
    val buttons = remember { AppSettings.smartButtons(context) }
    val moves = remember { AppSettings.movedTimes(context) }
    val todosFromImages = remember { AppSettings.todoSuggestions(context) }
    val showRemind = remember { AppSettings.viewerRemind(context) }
    val showDone = remember { AppSettings.viewerDone(context) }
    val showTags = remember { AppSettings.viewerTags(context) }
    val showTodos = remember { AppSettings.viewerTodos(context) }
    val showVoice = remember { AppSettings.viewerVoice(context) }
    val showPin = remember { AppSettings.viewerPin(context) }
    val showShare = remember { AppSettings.viewerShare(context) }
    val showTextButton = remember { AppSettings.viewerText(context) }
    val showVault = remember { AppSettings.viewerVault(context) }
    val events by produceState(emptyList<CalendarEvent>(), ocrText) {
        value = withContext(Dispatchers.Default) { ocrText?.takeIf { dates }?.let(EventParser::parse).orEmpty() }
    }
    val actions by produceState(emptyList<TextAction>(), ocrText) {
        if (!buttons) return@produceState
        value = withContext(Dispatchers.Default) { ocrText?.let { TextActions.find(context, it) }.orEmpty() }
    }
    // "pickup moved to 4:30" here may be about another memory's reminder; offer to move it, only on a tap.
    var moved by remember(base) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val move by produceState<Move?>(null, base, caption, ocrText) {
        value = null
        if (base.isEmpty() || !moves) return@produceState
        delay(500) // the caption changes per keystroke; wait for a pause
        value = withContext(Dispatchers.IO) {
            runCatching {
                Moves.find("$caption\n${ocrText.orEmpty()}", MoveCandidates.load(context).filter { it.id != base }, LocalDate.now())
                    ?.takeIf { it.newAt != it.candidate.at && it.newAt.isAfter(LocalDateTime.now()) }
            }.onFailure { Timber.w(it, "Could not look for a moved event") }.getOrNull()
        }
    }
    var promptShown by remember { mutableStateOf(false) }
    LaunchedEffect(events.isNotEmpty()) { if (events.isNotEmpty()) promptShown = true }
    // Deleting a to-do only hides it (the dismissed state); the caption, transcript and image stay. Undo puts the old state back.
    val deleteDone = remember { AppSettings.deleteDoneTodos(context) }
    val snackbar = remember { SnackbarHostState() }
    val deletedMsg = stringResource(R.string.todo_deleted)
    fun deleteTodo(item: String) {
        val before = if (item in keptTodos) MemoryMeta.STATE_KEPT else null
        onTodoState(item, MemoryMeta.STATE_DISMISSED)
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            val result = snackbar.showSnackbar(deletedMsg, actionLabel = "Undo", duration = SnackbarDuration.Short)
            if (result == SnackbarResult.ActionPerformed) onTodoState(item, before)
        }
    }
    fun onTick(item: String, done: Boolean) = if (done && deleteDone) deleteTodo(item) else onTodo(item, done)
    fun removeTag(tag: Tag) {
        onRemoveTag(tag.name)
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            val result = snackbar.showSnackbar(context.getString(R.string.tag_removed, tag.name), actionLabel = "Undo", duration = SnackbarDuration.Short)
            if (result == SnackbarResult.ActionPerformed) onAddTag(tag.name, tag.kind)
        }
    }
    Scaffold(
        containerColor = MaterialTheme.colorScheme.surface,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = {},
                navigationIcon = {
                    FilledTonalIconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (base.isNotEmpty() && showVault) {
                        TextButton(onClick = onVault, enabled = !moving) {
                            Icon(if (vaulted) Icons.Rounded.LockOpen else Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(if (vaulted) R.string.vault_move_out else R.string.vault_move_in))
                        }
                    }
                },
            )
        },
    ) { padding ->
        var viewport by remember { mutableIntStateOf(0) }
        var below by remember { mutableIntStateOf(0) }
        // The image takes the height the rest leaves free, but keeps at least 240dp; past that the page scrolls.
        val imageHeight = with(LocalDensity.current) { (viewport - below).toDp() - 16.dp }.coerceAtLeast(240.dp)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .imePadding()
                .padding(
                    PaddingValues(
                        start = 20.dp,
                        end = 20.dp,
                        top = padding.calculateTopPadding() + 8.dp,
                        bottom = padding.calculateBottomPadding() + 20.dp,
                    ),
                ),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Column(
                Modifier.weight(1f).onSizeChanged { viewport = it.height }.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Surface(
                    modifier = Modifier
                        .height(imageHeight)
                        .fillMaxWidth()
                        .clickable(enabled = image != null) { zoom = true },
                    shape = MaterialTheme.shapes.extraLargeIncreased,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                ) {
                    val show by animateFloatAsState(if (image != null) 1f else 0f, tween(400), label = "image")
                    image?.let {
                        Image(
                            bitmap = it,
                            contentDescription = "Screenshot",
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    alpha = show
                                    scaleX = 0.94f + 0.06f * show
                                    scaleY = 0.94f + 0.06f * show
                                }
                                .padding(12.dp),
                            contentScale = ContentScale.Fit,
                        )
                    }
                }
                Column(Modifier.fillMaxWidth().onSizeChanged { below = it.height }, verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    EventPrompt(
                        events,
                        visible = promptShown,
                        onHide = { promptShown = false },
                        onAdd = { promptShown = false; context.startActivity(AddEventActivity.intent(context, events, base.ifEmpty { null })) },
                        onRemind = { e, o ->
                            promptShown = false
                            if (caption.isBlank()) onCaption(e.title) // so the alarm says what it is for
                            onRemind(o.at, null)
                        },
                    )
                    OutlinedTextField(
                        value = caption,
                        onValueChange = onCaption,
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = { Text("Add a note") },
                        maxLines = 3,
                        shape = MaterialTheme.shapes.extraLarge,
                    )
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (showRemind) ReminderChip(remindAt, repeat, onRemind)
                        if (onOpenPdf != null) {
                            AssistChip(
                                onClick = onOpenPdf,
                                leadingIcon = { Icon(Icons.Rounded.PictureAsPdf, contentDescription = null) },
                                label = { Text(stringResource(R.string.chip_open_pdf)) },
                            )
                        }
                        if (showDone) {
                            FilterChip(
                                selected = done,
                                onClick = onDone,
                                leadingIcon = if (done) ({ Icon(Icons.Rounded.Check, contentDescription = null) }) else null,
                                label = { Text(stringResource(if (done) R.string.chip_done else R.string.chip_mark_done)) },
                            )
                        }
                        if (events.isNotEmpty() && !promptShown) {
                            AssistChip(
                                onClick = { promptShown = true },
                                leadingIcon = { Icon(Icons.Rounded.Event, contentDescription = null) },
                                label = { Text("Event found") },
                            )
                        }
                        move?.takeIf { !moved }?.let { m ->
                            AssistChip(
                                onClick = {
                                    moved = true
                                    scope.launch {
                                        val at = m.newAt.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
                                        val ok = withContext(Dispatchers.IO) { MoveCandidates.move(context, m, at) }
                                        if (ok) Toast.makeText(context, context.getString(R.string.msg_moved, m.whenText()), Toast.LENGTH_SHORT).show()
                                        else Toast.makeText(context, R.string.msg_move_failed, Toast.LENGTH_SHORT).show()
                                    }
                                },
                                leadingIcon = { Icon(Icons.Rounded.Alarm, contentDescription = null) },
                                label = { Text(stringResource(R.string.chip_move, m.title(), m.whenText()), maxLines = 1) },
                            )
                        }
                        actions.forEach { action ->
                            AssistChip(
                                onClick = {
                                    val intent = action.intent()
                                    if (intent == null) {
                                        context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Code", action.value))
                                        Toast.makeText(context, R.string.msg_code_copied, Toast.LENGTH_SHORT).show()
                                    } else {
                                        try {
                                            context.startActivity(intent)
                                        } catch (e: ActivityNotFoundException) {
                                            Toast.makeText(context, R.string.msg_no_app, Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                },
                                leadingIcon = { Icon(painterResource(action.kind.icon), contentDescription = null, modifier = Modifier.size(18.dp)) },
                                label = { Text(action.label, maxLines = 1) },
                            )
                        }
                    }
                    if (base.isNotEmpty() && showTags) {
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            tags.forEach { tag ->
                                val remove = stringResource(R.string.tags_remove, tag.name)
                                InputChip(
                                    selected = false,
                                    onClick = { removeTag(tag) },
                                    label = { Text(tag.name, maxLines = 1) },
                                    avatar = if (tag.kind == Tag.PERSON) {
                                        { Icon(Icons.Rounded.Person, contentDescription = null, Modifier.size(InputChipDefaults.AvatarSize)) }
                                    } else {
                                        null
                                    },
                                    trailingIcon = { Icon(Icons.Rounded.Close, contentDescription = remove, Modifier.size(InputChipDefaults.IconSize)) },
                                )
                            }
                            AssistChip(
                                onClick = { addingTag = true },
                                leadingIcon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                                label = { Text(stringResource(R.string.tags_add)) },
                            )
                        }
                    }
                    // To-dos found in this memory's text, note and voice note; ticking them here ticks them in the To-dos dock too.
                    // Off the main thread: caption changes on every keystroke, and this scans the whole screenshot text.
                    val split by produceState(Split(emptyList(), emptyList()), caption, ocrText, transcript) {
                        if (!showTodos) return@produceState
                        value = withContext(Dispatchers.Default) {
                            Todos.split(listOf(caption, transcript.orEmpty()), if (todosFromImages) ocrText.orEmpty() else "")
                        }
                    }
                    val (checklistItems, suggestedItems) = remember(split, keptTodos, dismissedTodos) { Todos.shown(split, keptTodos, dismissedTodos) }
                    if (showTodos && (checklistItems.isNotEmpty() || suggestedItems.isNotEmpty())) {
                        Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.heightIn(max = 220.dp).verticalScroll(rememberScrollState()).padding(vertical = 4.dp, horizontal = 6.dp)) {
                                checklistItems.forEach { item ->
                                    val done = item in doneTodos
                                    Row(Modifier.fillMaxWidth().clickable { onTick(item, !done) }, verticalAlignment = Alignment.CenterVertically) {
                                        Checkbox(checked = done, onCheckedChange = { onTick(item, it) })
                                        Text(
                                            item,
                                            modifier = Modifier.weight(1f),
                                            textDecoration = if (done) TextDecoration.LineThrough else null,
                                            color = if (done) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                                        )
                                        IconButton(onClick = { deleteTodo(item) }) {
                                            Icon(
                                                Icons.Rounded.Delete,
                                                contentDescription = stringResource(R.string.todo_action_delete),
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                }
                                if (suggestedItems.isNotEmpty()) {
                                    if (checklistItems.isNotEmpty()) {
                                        Spacer(Modifier.height(8.dp))
                                    }
                                    Text(
                                        stringResource(R.string.todo_found_in_screenshot),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(start = 10.dp, top = 4.dp, bottom = 2.dp),
                                    )
                                    suggestedItems.forEach { item ->
                                        Row(
                                            Modifier.fillMaxWidth().padding(start = 10.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Text(
                                                item,
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                modifier = Modifier.weight(1f),
                                            )
                                            TextButton(
                                                onClick = { onTodoState(item, MemoryMeta.STATE_KEPT) },
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                            ) {
                                                Text(stringResource(R.string.todo_action_add))
                                            }
                                            TextButton(
                                                onClick = { onTodoState(item, MemoryMeta.STATE_DISMISSED) },
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                            ) {
                                                Text(stringResource(R.string.todo_action_dismiss))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    if (showVoice && hasNote) NoteCard(player) { confirmDeleteNote = true } else if (showVoice && onRecordNote != null) FilledTonalButton(onClick = onRecordNote, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Rounded.Mic, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Add a voice note")
                    }
                    if (hasNote && showVoice) TranscriptCard(transcript, transcribing) { showTranscript = true; if (transcript == null) onTranscribe() }
                }
            }
            // Floating toolbar: the main actions, with Edit as the lifted primary one.
            // Starting "hidden" with a "visible" target plays the entrance on the first frame and keeps the layout steady.
            val toolbarIn = remember { MutableTransitionState(false).apply { targetState = true } }
            AnimatedVisibility(toolbarIn, enter = slideInVertically(tween(450)) { it } + fadeIn(tween(450))) {
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    HorizontalFloatingToolbar(
                        expanded = true,
                        colors = FloatingToolbarDefaults.vibrantFloatingToolbarColors(),
                        floatingActionButton = {
                            FloatingToolbarDefaults.VibrantFloatingActionButton(onClick = onEdit) {
                                Icon(Icons.Rounded.Edit, contentDescription = "Edit")
                            }
                        },
                    ) {
                        if (showPin) IconButton(onClick = onPin) {
                            AnimatedContent(pinned, transitionSpec = { (scaleIn() + fadeIn()) togetherWith (scaleOut() + fadeOut()) }, label = "pin") { isPinned ->
                                Icon(
                                    if (isPinned) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                                    contentDescription = if (isPinned) "Unpin" else "Pin",
                                )
                            }
                        }
                        if (showShare) Box {
                            var shareMenu by remember { mutableStateOf(false) }
                            IconButton(onClick = { shareMenu = true }) { Icon(Icons.Rounded.Share, contentDescription = "Share") }
                            DropdownMenu(expanded = shareMenu, onDismissRequest = { shareMenu = false }) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.share_plain)) },
                                    leadingIcon = { Icon(Icons.Rounded.Share, contentDescription = null) },
                                    onClick = { shareMenu = false; onShare() },
                                )
                                DropdownMenuItem(
                                    // With "Text in images" off nothing was read ahead, so it reads the image now.
                                    text = { Text(stringResource(if (readsText) R.string.share_blurred else R.string.share_blurred_slow)) },
                                    leadingIcon = { Icon(Icons.Rounded.BlurOn, contentDescription = null) },
                                    onClick = { shareMenu = false; onShareBlurred() },
                                )
                            }
                        }
                        // Off in Settings and never read: there is nothing to show.
                        if (showTextButton && (readsText || ocrText != null)) {
                            IconButton(onClick = { showText = true; onReadText(false) }) {
                                Icon(Icons.Rounded.TextFields, contentDescription = "Show text in image")
                            }
                        }
                        IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Rounded.Delete, contentDescription = "Delete") }
                    }
                }
            }
        }
    }

    if (zoom) image?.let { ZoomView(it) { zoom = false } }
    if (addingTag) {
        TagDialog(
            suggestions = tagNames.filter { (n, _) -> tags.none { it.name.equals(n, ignoreCase = true) } },
            onAdd = { name, kind -> addingTag = false; onAddTag(name, kind) },
            onDismiss = { addingTag = false },
        )
    }
    if (showText) TextSheet(ocrText, ocrBusy, onReadAgain = if (readsText) ({ onReadText(true) }) else null, onDismiss = { showText = false })
    if (showTranscript) {
        TextSheet(
            text = transcript,
            busy = transcribing,
            title = "What the voice note says",
            busyLabel = "Writing it out\u2026",
            failedLabel = "Not written out yet.",
            emptyLabel = "No speech found.",
            copyLabel = "Voice note text",
            retryLabel = "Write out again",
            onReadAgain = onTranscribe,
            onDismiss = { showTranscript = false },
        )
    }

    if (confirmDeleteNote) {
        AlertDialog(
            onDismissRequest = { confirmDeleteNote = false },
            title = { Text("Delete voice note?") },
            text = { Text("The screenshot stays. You can record a new note later.") },
            confirmButton = { TextButton(onClick = { confirmDeleteNote = false; onDeleteNote() }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { confirmDeleteNote = false }) { Text("Cancel") } },
        )
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete this memory?") },
            text = { Text(if (hasNote) "This also deletes its voice note. You can undo this in the gallery." else "You can undo this in the gallery.") },
            confirmButton = {
                TextButton(onClick = { confirmDelete = false; onDelete() }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
}

/** Type a tag (or pick one already in use), and say whether it is a person. */
@Composable
private fun TagDialog(suggestions: List<Pair<String, Int>>, onAdd: (String, Int) -> Unit, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf("") }
    var person by remember { mutableStateOf(false) }
    val typed = text.trim()
    val shown = remember(typed, suggestions) { suggestions.filter { it.first.contains(typed, ignoreCase = true) }.take(8) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.tags_dialog_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text(stringResource(R.string.tags_hint)) },
                    singleLine = true,
                    shape = MaterialTheme.shapes.large,
                )
                FilterChip(
                    selected = person,
                    onClick = { person = !person },
                    leadingIcon = { Icon(if (person) Icons.Rounded.Check else Icons.Rounded.Person, contentDescription = null) },
                    label = { Text(stringResource(R.string.tags_person)) },
                )
                if (shown.isNotEmpty()) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        shown.forEach { (name, kind) ->
                            SuggestionChip(
                                onClick = { onAdd(name, kind) },
                                label = { ButtonText(name, maxLines = 1) },
                                icon = if (kind == Tag.PERSON) ({ Icon(Icons.Rounded.Person, contentDescription = null) }) else null,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onAdd(typed, if (person) Tag.PERSON else Tag.PLAIN) }, enabled = typed.isNotEmpty()) {
                Text(stringResource(R.string.tags_add_button))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.tags_cancel)) } },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TextSheet(
    text: String?,
    busy: Boolean,
    onReadAgain: (() -> Unit)?, // null hides "Read again"
    onDismiss: () -> Unit,
    title: String = "Text in this image",
    busyLabel: String = "Reading\u2026",
    failedLabel: String = "Couldn\u2019t read this image.",
    emptyLabel: String = "No text found.",
    copyLabel: String = "Screenshot text",
    retryLabel: String = "Read again",
) {
    val context = LocalContext.current
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh, // the default (Low) is near the viewer's own dark surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 24.dp, end = 24.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(title, style = MaterialTheme.typography.titleLargeEmphasized)
            when {
                busy -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    LoadingIndicator(Modifier.size(40.dp))
                    Text(busyLabel)
                }
                text == null -> Text(failedLabel)
                text.isBlank() -> Text(emptyLabel)
                else -> SelectionContainer {
                    Text(
                        text,
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 360.dp)
                            .verticalScroll(rememberScrollState()),
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!text.isNullOrBlank()) {
                    FilledTonalButton(onClick = {
                        context.getSystemService(ClipboardManager::class.java)
                            .setPrimaryClip(ClipData.newPlainText(copyLabel, text))
                    }) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                        Text("Copy", modifier = Modifier.padding(start = 8.dp))
                    }
                }
                if (onReadAgain != null) TextButton(onClick = onReadAgain, enabled = !busy) { Text(retryLabel) }
            }
        }
    }
}

/**
 * Opens under the image once the text holds an event, stays 7 seconds (longer if the phone's accessibility
 * timeout asks for it), then folds away. Add it to the calendars, or set an alarm for it.
 * Several events? "Add" adds them all; the alarm is for the first one still ahead.
 */
@Composable
private fun EventPrompt(
    events: List<CalendarEvent>,
    visible: Boolean,
    onHide: () -> Unit,
    onAdd: () -> Unit,
    onRemind: (CalendarEvent, ReminderOption) -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    val now = remember(events) { System.currentTimeMillis() }
    val main = remember(events) { events.firstOrNull { it.end >= now } ?: events.firstOrNull() }
    val a11y = LocalAccessibilityManager.current
    LaunchedEffect(visible, menu) {
        if (visible && !menu) {
            delay(a11y?.calculateRecommendedTimeoutMillis(7_000, containsIcons = true, containsText = true, containsControls = true) ?: 7_000)
            onHide()
        }
    }
    AnimatedVisibility(
        visible = visible && main != null,
        enter = expandVertically(tween(450)) + fadeIn(tween(450)),
        exit = shrinkVertically(tween(300)) + fadeOut(tween(300)),
    ) {
        main?.let { e ->
            Surface(
                shape = MaterialTheme.shapes.extraLarge,
                color = MaterialTheme.colorScheme.primaryContainer,
            ) {
                Column(Modifier.padding(start = 20.dp, top = 12.dp, end = 12.dp, bottom = 16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                if (events.size > 1) "${e.title} (+${events.size - 1} more)" else e.title,
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(e.whenText(), style = MaterialTheme.typography.bodyMedium)
                        }
                        IconButton(onClick = onHide) { Icon(Icons.Rounded.Close, contentDescription = "Dismiss") }
                    }
                    Column(Modifier.padding(top = 8.dp, end = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = onAdd, modifier = Modifier.fillMaxWidth()) {
                            Icon(Icons.Rounded.Event, contentDescription = null, modifier = Modifier.size(18.dp))
                            Text(if (events.size > 1) "Add ${events.size} to calendar" else "Add to calendar", Modifier.padding(start = 8.dp))
                        }
                        val options = e.reminderOptions()
                        if (!e.allDay && options.isNotEmpty()) {
                            Box {
                                FilledTonalButton(onClick = { menu = true }, modifier = Modifier.fillMaxWidth()) {
                                    Icon(Icons.Rounded.Alarm, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Text("Remind me", Modifier.padding(start = 8.dp))
                                }
                                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                    options.forEach { o ->
                                        DropdownMenuItem(text = { Text(o.label) }, onClick = { menu = false; onRemind(e, o) })
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** The screenshot full screen on black: pinch to zoom, drag to move, double tap to zoom in and out. */
@Composable
private fun ZoomView(image: ImageBitmap, onClose: () -> Unit) {
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        var scale by remember { mutableFloatStateOf(1f) }
        var offset by remember { mutableStateOf(Offset.Zero) }
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black)
                .pointerInput(Unit) {
                    detectTapGestures(onDoubleTap = { tap ->
                        val s = if (scale > 1f) 1f else 3f
                        val centre = Offset(size.width / 2f, size.height / 2f)
                        offset = if (s == 1f) Offset.Zero else (offset - (tap - centre)) * (s / scale) + (tap - centre)
                        scale = s
                    })
                }
                .pointerInput(Unit) {
                    detectTransformGestures { centroid, pan, zoom, _ ->
                        val s = (scale * zoom).coerceIn(1f, 8f)
                        val centre = Offset(size.width / 2f, size.height / 2f)
                        val moved = (offset - (centroid - centre)) * (s / scale) + (centroid - centre) + pan
                        val maxX = size.width * (s - 1f) / 2f
                        val maxY = size.height * (s - 1f) / 2f
                        offset = Offset(moved.x.coerceIn(-maxX, maxX), moved.y.coerceIn(-maxY, maxY))
                        scale = s
                    }
                },
        ) {
            Image(
                bitmap = image,
                contentDescription = "Image, pinch to zoom",
                modifier = Modifier.fillMaxSize().graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    translationX = offset.x
                    translationY = offset.y
                },
                contentScale = ContentScale.Fit,
            )
            IconButton(onClick = onClose, modifier = Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(8.dp)) {
                Icon(Icons.Rounded.Close, contentDescription = "Close", tint = Color.White)
            }
        }
    }
}

/**
 * The blurred copy, full screen, to check before it goes out: the matcher can miss things.
 * Tapping a line of text blurs or unblurs it. Share stays off until the preview shows the current picks.
 */
@Composable
private fun BlurPreview(source: Bitmap, lines: List<Redact.Box>?, start: Set<Redact.Box>, onShare: (Bitmap) -> Unit, onCancel: () -> Unit) {
    var picked by remember { mutableStateOf(start) }
    val shown by produceState<Pair<Set<Redact.Box>, Bitmap>?>(null, picked) {
        val p = picked
        value = p to withContext(Dispatchers.Default) { Blur.pixelate(source, p) }
    }
    val image = remember(shown) { shown?.second?.asImageBitmap() }
    Dialog(onDismissRequest = onCancel, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Column(Modifier.fillMaxSize().background(Color.Black).systemBarsPadding()) {
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .pointerInput(lines) {
                        val all = lines ?: return@pointerInput
                        detectTapGestures { tap ->
                            // The image is drawn with ContentScale.Fit: undo that to get image pixels.
                            val s = min(size.width / source.width.toFloat(), size.height / source.height.toFloat())
                            val x = (tap.x - (size.width - source.width * s) / 2f) / s
                            val y = (tap.y - (size.height - source.height * s) / 2f) / s
                            picked = Blur.toggle(picked, all, x.toInt(), y.toInt())
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                if (image != null) {
                    Image(image, contentDescription = stringResource(R.string.share_blurred), modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                } else {
                    LoadingIndicator(Modifier.size(48.dp))
                }
            }
            Surface(color = MaterialTheme.colorScheme.surfaceContainer, shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)) {
                Column(Modifier.fillMaxWidth().padding(start = 24.dp, top = 20.dp, end = 16.dp, bottom = 12.dp)) {
                    Text(
                        when {
                            lines == null -> stringResource(R.string.blur_unread)
                            picked.isEmpty() -> stringResource(R.string.blur_none)
                            else -> pluralStringResource(R.plurals.blur_count, picked.size, picked.size)
                        },
                        style = MaterialTheme.typography.titleMedium,
                    )
                    if (!lines.isNullOrEmpty()) {
                        Text(stringResource(R.string.blur_hint), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                        TextButton(onClick = onCancel) { Text(stringResource(R.string.blur_cancel)) }
                        Button(onClick = { shown?.second?.let(onShare) }, enabled = shown?.first == picked) {
                            Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                            Text(stringResource(R.string.blur_share), Modifier.padding(start = 8.dp))
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReminderChip(remindAt: Long, repeat: Rule?, onRemind: (Long, Rule?) -> Unit) {
    var open by remember { mutableStateOf(false) }
    var rule by remember(repeat, open) { mutableStateOf(repeat) } // starts on the saved rule each time the menu opens
    var picking by remember { mutableStateOf(false) }
    var pickRule by remember { mutableStateOf<Rule?>(null) } // [rule] resets when the menu closes, so keep the pick here
    Row {
        AssistChip(
            onClick = { open = true },
            leadingIcon = { Icon(Icons.Rounded.Alarm, contentDescription = null) },
            label = {
                Text(
                    if (remindAt > 0L) {
                        val time = "Reminder " + DateUtils.formatDateTime(
                            LocalContext.current, remindAt,
                            DateUtils.FORMAT_SHOW_TIME or DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_ABBREV_ALL,
                        )
                        repeat?.let { stringResource(R.string.chip_reminder_repeat, time, stringResource(it.label())) } ?: time
                    } else {
                        "Remind me"
                    },
                )
            },
        )
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            listOf(
                "In 1 hour" to Reminders.hoursFromNow(1),
                "This evening, 8 PM" to Reminders.nextAt(20),
                "Tomorrow, 9 AM" to Reminders.nextAt(9, daysAhead = 1),
            ).forEach { (label, at) ->
                DropdownMenuItem(text = { Text(label) }, onClick = { open = false; onRemind(at, rule) })
            }
            DropdownMenuItem(text = { Text(stringResource(R.string.remind_pick_time)) }, onClick = { pickRule = rule; open = false; picking = true })
            if (remindAt > 0L) {
                DropdownMenuItem(text = { Text("Clear reminder") }, onClick = { open = false; onRemind(0L, null) })
            }
            HorizontalDivider()
            Text(
                stringResource(R.string.repeat_title),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 12.dp, top = 8.dp, end = 12.dp),
            )
            // With a reminder already set, a new rule saves on its own; otherwise it applies to the time picked above.
            Row(
                Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                (listOf(null) + Rule.entries).forEach { r ->
                    FilterChip(
                        selected = rule == r,
                        onClick = {
                            rule = r
                            if (remindAt > 0L && r != repeat) { open = false; onRemind(remindAt, r) }
                        },
                        label = { Text(stringResource(r.label())) },
                    )
                }
            }
        }
    }
    if (picking) {
        // The next time the clock shows the picked time: later today, or tomorrow once it has passed.
        val context = LocalContext.current
        val start = remember { Calendar.getInstance().apply { if (remindAt > 0L) timeInMillis = remindAt } }
        val state = rememberTimePickerState(start.get(Calendar.HOUR_OF_DAY), start.get(Calendar.MINUTE), DateFormat.is24HourFormat(context))
        TimePickerDialog(
            onDismissRequest = { picking = false },
            title = { Text(stringResource(R.string.remind_pick_title)) },
            confirmButton = {
                TextButton(onClick = { picking = false; onRemind(Reminders.nextAt(state.hour, minute = state.minute), pickRule) }) {
                    Text(stringResource(R.string.remind_pick_set))
                }
            },
            dismissButton = { TextButton(onClick = { picking = false }) { Text(stringResource(R.string.remind_pick_cancel)) } },
        ) {
            TimePicker(state)
        }
    }
}

private fun Rule?.label() = when (this) {
    null -> R.string.repeat_never
    Rule.DAILY -> R.string.repeat_daily
    Rule.WEEKLY -> R.string.repeat_weekly
    Rule.MONTHLY -> R.string.repeat_monthly
    Rule.YEARLY -> R.string.repeat_yearly
}

@Composable
private fun NoteCard(player: NotePlayer, onDelete: () -> Unit) {
    // Keep the slider/time moving while playing.
    LaunchedEffect(player.playing) {
        while (player.playing) {
            player.refresh()
            delay(100)
        }
    }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLargeIncreased,
        color = MaterialTheme.colorScheme.secondaryContainer,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            FilledIconButton(onClick = player::toggle) {
                Icon(
                    if (player.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = if (player.playing) "Pause voice note" else "Play voice note",
                )
            }
            Column(Modifier.weight(1f)) {
                Text("Voice note", style = MaterialTheme.typography.titleSmallEmphasized)
                Slider(
                    value = player.position.toFloat(),
                    onValueChange = { player.seekTo(it.toInt()) },
                    valueRange = 0f..max(player.duration, 1).toFloat(),
                    colors = SliderDefaults.colors(inactiveTrackColor = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.24f)),
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(format(player.position), style = MaterialTheme.typography.labelMedium)
                    Text(format(player.duration), style = MaterialTheme.typography.labelMedium)
                }
            }
            IconButton(onClick = onDelete) { Icon(Icons.Rounded.Delete, contentDescription = "Delete voice note") }
        }
    }
}

/** A short preview of what the voice note says; tap for the full text, copy and retry. */
@Composable
private fun TranscriptCard(transcript: String?, busy: Boolean, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLargeIncreased,
        color = MaterialTheme.colorScheme.tertiaryContainer,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (busy) LoadingIndicator(Modifier.size(32.dp))
            else Icon(Icons.Rounded.TextFields, contentDescription = null)
            Text(
                when {
                    busy -> "Writing it out\u2026"
                    transcript == null -> "Tap to write this voice note out as text"
                    transcript.isBlank() -> "No speech found in the voice note"
                    else -> transcript
                },
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private fun format(ms: Int) = "%d:%02d".format(ms / 60000, ms / 1000 % 60)
