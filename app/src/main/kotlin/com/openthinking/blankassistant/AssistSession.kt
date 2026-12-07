package com.openthinking.blankassistant

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.app.assist.AssistContent
import android.app.assist.AssistStructure
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.RectF
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.service.voice.VoiceInteractionSession
import android.text.format.DateFormat
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.Toast
import com.openthinking.blankassistant.asr.Transcriber
import com.openthinking.blankassistant.audio.RecordingService
import com.openthinking.blankassistant.audio.VoiceNoteRecorder
import com.openthinking.blankassistant.editor.EditorActivity
import com.openthinking.blankassistant.events.CalendarEvent
import com.openthinking.blankassistant.events.EventParser
import com.openthinking.blankassistant.events.AddEventActivity
import com.openthinking.blankassistant.events.Move
import com.openthinking.blankassistant.events.MoveCandidates
import com.openthinking.blankassistant.events.Moves
import com.openthinking.blankassistant.events.title
import com.openthinking.blankassistant.events.default
import com.openthinking.blankassistant.events.reminderOptions
import com.openthinking.blankassistant.events.whenText
import com.openthinking.blankassistant.ocr.TextReader
import com.openthinking.blankassistant.reminder.Reminders
import com.openthinking.blankassistant.reminder.TodoNotices
import com.openthinking.blankassistant.storage.CaptureStore
import com.openthinking.blankassistant.storage.AppSettings
import com.openthinking.blankassistant.storage.MemoryMeta
import com.openthinking.blankassistant.text.TextAction
import com.openthinking.blankassistant.text.TextActions
import com.openthinking.blankassistant.widget.TodayWidget
import com.openthinking.blankassistant.ui.CaptureOverlayView
import com.openthinking.blankassistant.ui.CaptureOverlayView.NoteState
import com.openthinking.blankassistant.ui.CaptureOverlayView.TextState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.Date

/**
 * One assistant invocation (hold power button, etc.).
 *
 * The system hands us a screenshot of whatever was on screen via [onHandleScreenshot]; we show it in
 * [CaptureOverlayView] and let the user Edit it, attach a voice note, or just Save it. Small options
 * next to those: pin, remind later, share, copy the text in it, or add an event it mentions to the calendar.
 *
 * Nothing is written to shared storage until the user chooses Edit or Save; dismissing discards
 * everything, including any in-progress recording.
 *
 * After the editor, the capture screen comes back on the edited screenshot ([EXTRA_EDITED], shown by
 * [AssistInteractionService]), so a voice or text note can still be added. That screenshot is already
 * saved: Save just adds the notes, and the delete button deletes it.
 */
class AssistSession(sessionContext: Context) :
    VoiceInteractionSession(sessionContext),
    CaptureOverlayView.Listener,
    VoiceNoteRecorder.Callbacks {

    private enum class Pending { SAVE, EDIT, SHARE, CALENDAR, ACTION }

    private val uiScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val overlay by lazy { CaptureOverlayView(context, this) }

    private var screenshot: Bitmap? = null
    // Set once the screenshot has been written; the voice note is named after it.
    private var savedImageUri: Uri? = null
    private var savedBaseName: String? = null

    private var recorder: VoiceNoteRecorder? = null
    private var noteFile: File? = null
    private var noteDurationMs = 0L
    private var dictating = false // this take is words for the text note, not the voice note
    private var dictation: Job? = null

    /** What to do as soon as an in-flight recording has been finalised (the user tapped Save/Edit mid-recording). */
    private var pending: Pending? = null
    private var busy = false
    private var screenshotTimeout: Job? = null

    // The option chips. All of it is applied to the saved screenshot, so nothing is stored if the user discards.
    private var pinned = false
    private var ocrJob: Job? = null
    private var ocrText: String? = null // null while still being read
    private var events: List<CalendarEvent> = emptyList()
    private var event: CalendarEvent? = null // the one "Remind me" is about: the first that is still ahead
    private var eventRemindAt = 0L
    private var sourceApp: String? = null // package of the app the screenshot was taken in
    private var textAction: TextAction? = null // the chip tapped: opened once the screenshot is saved
    private var edited = false // back from the editor: the screenshot is already saved
    private var voiceMode = false // hold power configured to record a voice note directly
    private var move: Move? = null // "pickup moved to 4:30" matched to an older memory's reminder, moved only on a tap

    override fun onCreateContentView(): View = overlay

    /** Which app is on screen: the assist data names the foreground activity. */
    @Suppress("OVERRIDE_DEPRECATION")
    override fun onHandleAssist(data: Bundle?, structure: AssistStructure?, content: AssistContent?) {
        if (!edited) sourceApp = structure?.activityComponent?.packageName
    }

    override fun onShow(args: Bundle?, showFlags: Int) {
        super.onShow(args, showFlags)

        // The default session window is a wrap_content bottom panel; the zoom-out animation needs the
        // whole screen, drawn edge to edge over a transparent window.
        window.window?.apply {
            setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            setDecorFitsSystemWindows(false)
            // Keyboard for the text note; the overlay moves its controls above it itself.
            clearFlags(WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM)
            setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING)
        }

        resetState()
        @Suppress("DEPRECATION")
        val editedUri = args?.getParcelable<Uri>(EXTRA_EDITED)
        if (editedUri != null) {
            overlay.prepare()
            screenshotTimeout?.cancel()
            reopen(editedUri)
            return
        }
        if (AppSettings.powerVoice(context)) {
            voiceMode = true
            startActivityFromSession(
                Intent(context, MemoActivity::class.java)
                    .putExtra(MemoActivity.EXTRA_AUTOSTART, true),
            )
            finish()
            return
        }
        overlay.prepare()
        if (showFlags and SHOW_WITH_SCREENSHOT == 0) {
            // The system will not send a screenshot; don't wait for one.
            overlay.showUnavailable()
        }

        // With "Use screenshot" switched off the system may never call onHandleScreenshot at all,
        // so don't leave the user looking at a dimmed screen: explain after a short wait. A late
        // screenshot still replaces the message.
        screenshotTimeout?.cancel()
        screenshotTimeout = uiScope.launch {
            delay(SCREENSHOT_TIMEOUT_MS)
            if (screenshot == null) overlay.showUnavailable()
        }
    }

    /** Null when "Use screenshot" is off, or the foreground window is FLAG_SECURE. */
    override fun onHandleScreenshot(screenshot: Bitmap?) {
        if (edited || voiceMode) return // showing the edited screenshot or jumping straight to a voice note
        if (screenshot == null) {
            overlay.showUnavailable()
            return
        }
        // The status bar goes at once, from the preview too (unless kept in settings). The text reader gets the
        // full capture: it skips the status bar itself.
        val cut = statusBarCut(screenshot)
        val shot = withoutStatusBar(screenshot)
        this.screenshot = shot
        val crop = if (AppSettings.cropOutline(context)) RectF(0f, 0f, 1f, 1f) else null
        // Starts lined up with the real screen (the image now begins below the status bar), then morphs.
        overlay.showScreenshot(shot, crop, fromTop = cut * context.resources.displayMetrics.widthPixels / screenshot.width)
        readText(screenshot)
    }

    /** Back from the editor: show the saved, edited screenshot with its pin and note, ready for more notes. */
    private fun reopen(uri: Uri) {
        edited = true
        uiScope.launch {
            val loaded = withContext(Dispatchers.IO) {
                val base = CaptureStore.displayName(context, uri)?.let(CaptureStore::baseOf)
                val shot = runCatching {
                    ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, _, _ ->
                        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    }
                }.onFailure { Timber.w(it, "Could not load the edited screenshot") }.getOrNull()
                if (base != null && shot != null) base to shot else null
            }
            if (loaded == null) { // deleted meanwhile, or unreadable: nothing to come back to
                finish()
                return@launch
            }
            val (base, shot) = loaded
            savedImageUri = uri
            savedBaseName = base
            val meta = MemoryMeta(context)
            pinned = meta.pinned(base)
            overlay.setPinned(pinned)
            overlay.setTextNote(meta.caption(base))
            screenshot = shot
            overlay.showScreenshot(shot, crop = null) // the editor has its own crop
            readText(shot) // the edit may have changed the text (cropped, drawn over)
        }
    }

    /** Reads the text in the capture in the background, once the opening animation is done (it would make it stutter). */
    private fun readText(shot: Bitmap) {
        ocrJob?.cancel()
        if (!AppSettings.textInImages(context)) return overlay.setTextState(TextState.OFF)
        val buttons = AppSettings.smartButtons(context)
        val dates = AppSettings.datesAndEvents(context)
        val moves = AppSettings.movedTimes(context)
        ocrJob = uiScope.launch {
            delay(OCR_DELAY_MS)
            var actions = emptyList<TextAction>()
            var found: Move? = null
            val self = savedBaseName // after the editor this screenshot has its own reminder: not a match for itself
            val text = withContext(Dispatchers.Default) {
                // The system may hand over a hardware bitmap, whose pixels cannot be read.
                val readable = if (shot.config == Bitmap.Config.HARDWARE) shot.copy(Bitmap.Config.ARGB_8888, false) else shot
                readable?.let { TextReader(context).use { reader -> reader.read(it) } }
                    ?.also {
                        if (buttons) actions = TextActions.find(context, it)
                        if (moves) found = findMove(it, self)
                    }
            }
            if (text == null) { // could not even read the pixels; stays unknown, so the gallery scans it later
                overlay.setTextState(TextState.NONE)
                return@launch
            }
            overlay.setActions(actions)
            move = found
            found?.let { overlay.setMove(context.getString(R.string.chip_move, it.title(), it.whenText())) }
            ocrText = text
            events = if (dates) EventParser.parse(text) else emptyList()
            event = events.firstOrNull { it.end >= System.currentTimeMillis() } ?: events.firstOrNull()
            overlay.setTextState(if (text.isBlank()) TextState.NONE else TextState.READY)
            event?.let {
                val more = events.size - 1
                overlay.setEvent(
                    if (more > 0) "${it.title} (+$more more)" else it.title,
                    it.whenText(),
                    canRemind = !it.allDay && it.reminderOptions().isNotEmpty(), // an alarm needs a time
                )
            }
        }
    }

    override fun onHide() {
        super.onHide()
        releaseCapture()
    }

    override fun onDestroy() {
        releaseCapture()
        uiScope.cancel()
        super.onDestroy()
    }

    override fun onBackPressed() {
        finish()
    }

    // --- CaptureOverlayView.Listener ---------------------------------------------------------

    override fun onDismiss() = finish()

    override fun onDiscard() {
        val uri = savedImageUri
        val base = savedBaseName
        if (!edited || uri == null || base == null || busy) {
            finish()
            return
        }
        // Saved before the editor opened, so throwing it away means deleting it, the same way the gallery does.
        busy = true
        overlay.setBusy(true)
        uiScope.launch {
            withContext(Dispatchers.IO) {
                Reminders.cancel(context, uri, base)
                MemoryMeta(context).forget(base)
                CaptureStore.delete(context, uri)
                TodayWidget.refresh(context) // after the file is gone, so the widget can't link to it
            }
            finish()
        }
    }

    override fun onRecordToggle() {
        val active = recorder
        if (active != null) {
            // Tap while recording = stop. Taps during the brief startup (service coming up) are ignored.
            if (active.isActive) active.stop()
            return
        }
        startRecording()
    }

    /** The note field's mic: the same recorder, but the words end up in the text note. */
    override fun onDictate() {
        if (recorder == null) dictating = true
        onRecordToggle()
    }

    /** Reset: throw this take away and start a fresh one. */
    override fun onRecordReset() {
        recorder?.discard()
        recorder = null
        RecordingService.stop(context)
        startRecording()
    }

    override fun onSave() = completeWith(Pending.SAVE)

    override fun onPin(pinned: Boolean) {
        this.pinned = pinned
    }

    // An assistant overlay can't ask for permissions, so say so instead of setting a reminder that never shows.
    private fun warnIfNoNotifications() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            toast(R.string.msg_need_notifications)
        }
    }

    override fun onShare() = completeWith(Pending.SHARE)

    override fun onCalendar() = completeWith(Pending.CALENDAR)

    override fun onEventRemind(on: Boolean) {
        val e = if (on) event else null
        val alarm = e?.reminderOptions()?.default()
        // The app picked this time, so it moves out of quiet hours, but never past the event itself.
        eventRemindAt = if (e != null && alarm != null) Reminders.quiet(context, alarm.at, before = e.start) else 0L
        if (alarm != null) {
            val label = if (eventRemindAt == alarm.at) alarm.label.lowercase() else DateFormat.getTimeFormat(context).format(Date(eventRemindAt))
            toast(context.getString(R.string.msg_alarm_set, label))
            warnIfNoNotifications()
        }
    }

    override fun onCopyText() {
        val text = ocrText?.takeIf { it.isNotBlank() } ?: return
        context.getSystemService(ClipboardManager::class.java)
            .setPrimaryClip(ClipData.newPlainText("Screenshot text", text))
        toast(R.string.msg_text_copied)
    }

    override fun onEdit() = completeWith(Pending.EDIT)

    /** A one-time code is just copied; anything else saves the screenshot, then opens the app that handles it. */
    override fun onTextAction(action: TextAction) {
        if (action.copies) {
            context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Code", action.value))
            toast(R.string.msg_code_copied)
            return
        }
        textAction = action
        completeWith(Pending.ACTION)
    }

    /** Moves the older memory's reminder to the new time: alarm, meta, the notification it posts and its calendar events all follow. */
    override fun onMoveReminder() {
        val m = move ?: return
        move = null
        val at = m.newAt.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        uiScope.launch {
            val moved = withContext(Dispatchers.IO) { MoveCandidates.move(context, m, at) }
            if (moved) toast(context.getString(R.string.msg_moved, m.whenText())) else toast(R.string.msg_move_failed)
        }
    }

    private fun findMove(text: String, self: String?): Move? = runCatching {
        Moves.find(text, MoveCandidates.load(context).filter { it.id != self }, LocalDate.now())
            ?.takeIf { it.newAt != it.candidate.at && it.newAt.isAfter(LocalDateTime.now()) }
    }.onFailure { Timber.w(it, "Could not look for a moved event") }.getOrNull()

    // --- VoiceNoteRecorder.Callbacks ---------------------------------------------------------

    override fun onProgress(durationMs: Long, amplitude: Int) {
        overlay.setRecordingProgress(durationMs, amplitude)
    }

    override fun onFinished(file: File, durationMs: Long) {
        recorder = null
        RecordingService.stop(context)
        if (dictating) return dictate(file)
        noteFile = file
        noteDurationMs = durationMs
        overlay.setNoteState(NoteState.RECORDED, durationMs)
        runPending()
    }

    override fun onFailed() {
        recorder = null
        RecordingService.stop(context)
        dictating = false
        showVoiceNote()
        toast(R.string.msg_record_failed)
        // If the user had already asked to save, still save the screenshot without a note.
        runPending()
    }

    // --- Recording ---------------------------------------------------------------------------

    private fun startRecording() {
        if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            // An assistant overlay can't show a permission dialog; send the user to the setup screen.
            toast(R.string.msg_need_mic)
            startActivityFromSession(
                Intent(context, MainActivity::class.java)
                    .putExtra(MainActivity.EXTRA_REQUEST_MIC, true),
            )
            finish()
            return
        }
        // Re-recording replaces the previous note. Dictating leaves it alone.
        if (!dictating) {
            noteFile?.delete()
            noteFile = null
        }

        val newRecorder = VoiceNoteRecorder(context, this)
        recorder = newRecorder
        overlay.setNoteState(if (dictating) NoteState.DICTATING else NoteState.RECORDING, 0L)
        // Mic access needs the microphone foreground service up first; it calls back when ready.
        // Success or failure of the recording itself is reported through the callbacks.
        RecordingService.start(context) {
            if (recorder === newRecorder) newRecorder.start() else RecordingService.stop(context)
        }
    }

    /** The voice note the screenshot has now, if any (a dictation never changes it). */
    private fun showVoiceNote() =
        overlay.setNoteState(if (noteFile != null) NoteState.RECORDED else NoteState.NONE, noteDurationMs)

    /** Writes the dictated take out on the phone, puts the words in the text note and deletes the audio. */
    private fun dictate(file: File) {
        dictating = false
        showVoiceNote()
        overlay.showWriting()
        dictation = uiScope.launch {
            // Releasing the model and deleting the file sit in finally blocks, so closing mid-run can't skip them.
            // problem is the message to show when no words came back.
            val (problem, words) = withContext<Pair<Int, String?>>(Dispatchers.IO) {
                try {
                    if (!Transcriber.busy.tryAcquire()) return@withContext R.string.msg_transcribe_busy to null
                    try {
                        val t = Transcriber.open(context) ?: return@withContext R.string.msg_dictation_unavailable to null
                        val text = t.use { it.transcribe(context, Uri.fromFile(file)) }?.trim()
                        if (text.isNullOrEmpty()) R.string.msg_dictation_failed to null else 0 to text
                    } finally {
                        Transcriber.busy.release()
                    }
                } catch (e: Throwable) {
                    Timber.e(e, "Dictation failed")
                    R.string.msg_dictation_failed to null
                } finally {
                    file.delete()
                }
            }
            overlay.setBusy(busy) // still held if Save (or the like) was tapped while recording
            showVoiceNote()
            if (problem == R.string.msg_dictation_unavailable) overlay.dropDictation()
            if (words != null) overlay.addToNote(words) else toast(problem)
            runPending()
        }
    }

    // --- Save / Edit -------------------------------------------------------------------------

    private fun completeWith(action: Pending) {
        if (busy || screenshot == null) return
        busy = true
        overlay.setBusy(true)
        pending = action

        val active = recorder
        if (active != null && active.isActive) {
            // Finish the note first; onFinished/onFailed resumes via runPending().
            active.stop()
        } else {
            runPending()
        }
    }

    private fun runPending() {
        val action = pending ?: return
        pending = null
        val bitmap = screenshot ?: return
        val note = noteFile
        val crop = overlay.cropRect()
        val textNote = overlay.textNote()

        uiScope.launch {
            val (imageUri, noteSaved) = withContext(Dispatchers.IO) {
                if (savedImageUri == null) {
                    CaptureStore.saveScreenshot(context, crop?.let { cropped(bitmap, it) } ?: bitmap)?.let { (uri, base) ->
                        savedImageUri = uri
                        savedBaseName = base
                    }
                }
                val base = savedBaseName
                if (savedImageUri != null && base != null) applyOptions(savedImageUri!!, base, textNote)
                val noteUri = if (savedImageUri != null && base != null && note != null) {
                    // A new take replaces a voice note the screenshot already has (recorded before Edit).
                    CaptureStore.findNote(context, savedImageUri!!)?.let { CaptureStore.deleteNote(context, it) }
                    CaptureStore.saveVoiceNote(context, note, base)
                } else {
                    null
                }
                savedImageUri to (noteUri != null)
            }

            if (imageUri == null) {
                toast(R.string.msg_save_failed)
                busy = false
                overlay.setBusy(false)
                return@launch
            }
            when (action) {
                Pending.SAVE -> toast(if (noteSaved) R.string.msg_saved_with_note else R.string.msg_saved)
                Pending.EDIT -> openInEditor(imageUri)
                Pending.SHARE -> share(imageUri)
                Pending.CALENDAR -> openCalendar(events)
                Pending.ACTION -> textAction?.intent()?.let { intent ->
                    runCatching { startActivityFromSession(intent) }.onFailure { toast(R.string.msg_no_app) }
                }
            }
            finish()
        }
    }

    /** Pin, text note, reminder and the text that was already read go onto the saved screenshot. */
    private fun applyOptions(uri: Uri, base: String, textNote: String) {
        val meta = MemoryMeta(context)
        meta.setPinned(base, pinned) // after an edit it can also be unpinned again
        meta.setCaption(base, textNote) // after an edit the field starts with the caption, so this keeps or changes it
        // Saves the gallery from reading the same screenshot again. Still null if the user was quicker than the reader.
        ocrText?.let {
            meta.setOcr(base, it)
            TodoNotices.check(context, uri, base)
        }
        sourceApp?.let { meta.setApp(base, it) }
        if (eventRemindAt > 0L) {
            event?.let { if (meta.caption(base).isBlank()) meta.setCaption(base, it.title) }
            Reminders.schedule(context, uri, base, eventRemindAt)
        }
    }

    /** The saved copy has no status bar (clock, battery, notifications), unless that is switched off in settings. */
    private fun withoutStatusBar(shot: Bitmap): Bitmap = cropped(shot, RectF(0f, statusBarCut(shot) / shot.height.toFloat(), 1f, 1f))

    /** Status bar height in the screenshot's pixels, or 0 when it is kept (setting off) or looks wrong. */
    private fun statusBarCut(shot: Bitmap): Int {
        if (!AppSettings.hideStatusBar(context)) return 0
        val id = context.resources.getIdentifier("status_bar_height", "dimen", "android")
        val bar = if (id > 0) context.resources.getDimensionPixelSize(id) else 0
        // The screenshot can be scaled compared with the screen.
        val cut = (bar * shot.width / context.resources.displayMetrics.widthPixels.toFloat()).toInt()
        return if (cut <= 0 || cut >= shot.height / 4) 0 else cut
    }

    /** [shot] cut to [box] (fractions of it); the same bitmap when the box is the whole thing. */
    private fun cropped(shot: Bitmap, box: RectF): Bitmap {
        val l = (box.left * shot.width).toInt().coerceIn(0, shot.width - 1)
        val t = (box.top * shot.height).toInt().coerceIn(0, shot.height - 1)
        val r = (box.right * shot.width).toInt().coerceIn(l + 1, shot.width)
        val b = (box.bottom * shot.height).toInt().coerceIn(t + 1, shot.height)
        if (l == 0 && t == 0 && r == shot.width && b == shot.height) return shot
        val readable = if (shot.config == Bitmap.Config.HARDWARE) shot.copy(Bitmap.Config.ARGB_8888, false) ?: return shot else shot
        return Bitmap.createBitmap(readable, l, t, r - l, b - t)
    }

    private fun share(uri: Uri) {
        val send = Intent(Intent.ACTION_SEND)
            .setType(context.contentResolver.getType(uri) ?: "image/*")
            .putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        startActivityFromSession(Intent.createChooser(send, null))
    }

    private fun openCalendar(events: List<CalendarEvent>) {
        try {
            startAssistantActivity(AddEventActivity.intent(context, events, savedBaseName))
        } catch (e: Exception) {
            Timber.w(e, "No calendar app")
            toast(R.string.msg_no_calendar)
        }
    }

    /**
     * Opens the built-in editor (vendored ReFra markup + crop, module `:editor`) on the saved
     * screenshot. It overwrites the same MediaStore entry when the user saves.
     */
    private fun openInEditor(uri: Uri) {
        val intent = Intent()
            .setClassName(context.packageName, EDITOR_ACTIVITY)
            .setData(uri)
            .putExtra(EditorActivity.EXTRA_BACK_TO_CAPTURE, true)
        try {
            startActivityFromSession(intent)
        } catch (e: Exception) {
            Timber.e(e, "Could not open the editor")
            toast(R.string.msg_no_editor)
        }
    }

    // --- Helpers -----------------------------------------------------------------------------

    /**
     * Sessions must start activities through [startAssistantActivity]: it launches into the
     * assistant task on the system's behalf. A plain startActivity() from a session context is
     * treated as a background launch and can be silently dropped.
     */
    private fun startActivityFromSession(intent: Intent) {
        try {
            startAssistantActivity(intent)
        } catch (e: Exception) {
            Timber.w(e, "startAssistantActivity failed; falling back to startActivity")
            context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    private fun resetState() {
        releaseCapture()
        screenshot = null
        savedImageUri = null
        savedBaseName = null
        pending = null
        busy = false
        ocrText = null
        events = emptyList()
        event = null
        eventRemindAt = 0L
        sourceApp = null
        pinned = false
        edited = false
        voiceMode = false
        textAction = null
        move = null
    }

    /** Stops any recording and deletes the temporary note; safe to call repeatedly. */
    private fun releaseCapture() {
        ocrJob?.cancel()
        ocrJob = null
        recorder?.discard()
        recorder = null
        dictation?.cancel()
        dictation = null
        dictating = false
        RecordingService.stop(context)
        noteFile?.delete()
        noteFile = null
        noteDurationMs = 0L
    }

    private fun toast(text: String) {
        Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
    }

    private fun toast(resId: Int) {
        Toast.makeText(context, resId, Toast.LENGTH_SHORT).show()
    }

    companion object {
        /** Uri of an edited screenshot to show instead of a new capture. */
        const val EXTRA_EDITED = "com.openthinking.blankassistant.EDITED"
        private const val SCREENSHOT_TIMEOUT_MS = 1_500L
        private const val OCR_DELAY_MS = 1_200L
        private const val EDITOR_ACTIVITY = "com.openthinking.blankassistant.editor.EditorActivity"
    }
}
