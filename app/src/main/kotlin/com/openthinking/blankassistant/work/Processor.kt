package com.openthinking.blankassistant.work

import android.content.Context
import android.net.Uri
import com.openthinking.blankassistant.asr.Transcriber
import com.openthinking.blankassistant.llm.Action
import com.openthinking.blankassistant.llm.Brain
import com.openthinking.blankassistant.llm.Intent as BrainIntent
import com.openthinking.blankassistant.ocr.TextReader
import com.openthinking.blankassistant.reminder.Reminders
import com.openthinking.blankassistant.reminder.TodoNotices
import com.openthinking.blankassistant.storage.AppSettings
import com.openthinking.blankassistant.storage.CaptureStore
import com.openthinking.blankassistant.storage.CaptureStore.Shot
import com.openthinking.blankassistant.storage.MemoryMeta
import com.openthinking.blankassistant.text.Intents
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.concurrent.Semaphore

/**
 * The two slow background queues, shared by the gallery and [ProcessJob]: reading the text in screenshots
 * and turning voice notes into text. Each queue has one lane (a one-permit semaphore), so OCR or Whisper
 * never runs twice at once, whoever asks.
 *
 * Both calls block the calling thread. They go through [list] newest first, one item at a time, and skip
 * anything that got done meanwhile (by the capture session, or by another caller that held the lane first).
 * [step] hears about every item: its text (null if it could not be read) and how many are left.
 * They return false if they gave up early ([stop] said so, or the lane was busy and [wait] was false),
 * true when the list is done. With "Text in images" off in Settings, [readText] reads nothing and says it is done.
 */
object Processor {
    private val ocrLane = Semaphore(1)

    fun readText(
        context: Context,
        list: List<Shot>,
        wait: Boolean,
        stop: () -> Boolean,
        step: (Shot, String?, Int) -> Unit = { _, _, _ -> },
    ): Boolean {
        if (!AppSettings.textInImages(context)) return true
        val meta = MemoryMeta(context)
        return drain(ocrLane, wait, list, stop, step, { meta.ocr(it.baseName) }, { TextReader(context).takeIf { it.loaded } }) { reader, shot ->
            // A screenshot we could not decode stays unscanned and is retried next time.
            read(context, reader, shot.uri, shot.pdfUri)?.also {
                meta.setOcr(shot.baseName, it)
                TodoNotices.check(context, shot.uri, shot.baseName)
            }
        }
    }

    /**
     * The text of one memory: up to [CaptureStore.PDF_OCR_PAGES] pages of its PDF, joined by blank lines, or
     * just the image when there is no PDF (or it won't open). Null if nothing could be decoded.
     */
    fun read(context: Context, reader: TextReader, image: Uri, pdf: Uri?): String? {
        val pages = mutableListOf<String>()
        if (pdf != null && CaptureStore.renderPdf(context, pdf, CaptureStore.PDF_OCR_PAGES) { pages += reader.read(it) }) {
            return pages.filter { it.isNotBlank() }.joinToString("\n\n")
        }
        return TextReader.decode(context, image)?.let { bitmap -> reader.read(bitmap).also { bitmap.recycle() } }
    }

    /** Shots without a voice note are skipped. The Whisper model is loaded only once there is a note to do. */
    fun transcribe(
        context: Context,
        list: List<Shot>,
        wait: Boolean,
        stop: () -> Boolean,
        step: (Shot, String?, Int) -> Unit = { _, _, _ -> },
    ): Boolean {
        val meta = MemoryMeta(context)
        val notes = list.filter { it.noteUri != null }
        return drain(Transcriber.busy, wait, notes, stop, step, { meta.transcript(it.baseName) }, { Transcriber.open(context) }) { t, shot ->
            val note = shot.noteUri!!
            // A note deleted or moved to the vault while queued can't be opened: store nothing, so it is not done for good.
            val opens = runCatching { context.contentResolver.openFileDescriptor(note, "r")?.use { true } }.getOrNull() == true
            // ponytail: audio that cannot be decoded is stored as silent so it is not retried on every
            // launch (and the model reloaded each time); the viewer has a Retry button.
            if (!opens) null else runCatching { t.transcribe(context, note) }.getOrNull().orEmpty().also { transcript ->
                meta.setTranscript(shot.baseName, transcript)
                if (AppSettings.consumeVoiceMemo(context, shot.baseName) && transcript.isNotBlank()) {
                    checkVoiceIntent(context, shot, transcript, meta)
                }
            }
        }
    }

    private fun checkVoiceIntent(context: Context, shot: Shot, transcript: String, meta: MemoryMeta) {
        val now = System.currentTimeMillis()
        val zone = ZoneId.systemDefault()
        val found = Intents.find(transcript, now, zone) ?: fallbackIntentFromModel(context, transcript, now, zone) ?: return
        val at = found.at ?: return
        if (found.kind == Intents.Kind.REMINDER && at > now && meta.reminderAt(shot.baseName) <= 0L) {
            Reminders.askSet(context, shot.uri, shot.baseName, found.title, at)
        }
    }

    /** Uses the on-device model when rule-based [Intents.find] finds nothing and the setting is on. */
    private fun fallbackIntentFromModel(context: Context, transcript: String, now: Long, zone: ZoneId): Intents.Found? {
        if (!AppSettings.smartIntents(context) || !Brain.available(context)) return null
        return toFound(Brain.parse(context, transcript, ZonedDateTime.ofInstant(Instant.ofEpochMilli(now), zone)))
    }

    internal fun toFound(intent: BrainIntent?): Intents.Found? {
        val parsed = intent ?: return null
        val kind = when (parsed.action) {
            Action.REMINDER, Action.EVENT -> Intents.Kind.REMINDER
            Action.TODO -> Intents.Kind.TODO
            Action.NOTE -> return null
        }
        return Intents.Found(kind, parsed.title, parsed.at)
    }

    private fun <M : AutoCloseable> drain(
        lane: Semaphore,
        wait: Boolean,
        list: List<Shot>,
        stop: () -> Boolean,
        step: (Shot, String?, Int) -> Unit,
        known: (Shot) -> String?,
        open: () -> M?,
        work: (M, Shot) -> String?,
    ): Boolean {
        // Uninterruptible: the gallery shuts its executors down with shutdownNow, and an InterruptedException there would crash the app.
        if (wait) lane.acquireUninterruptibly() else if (!lane.tryAcquire()) return false
        var model: M? = null
        try {
            list.forEachIndexed { i, shot ->
                if (stop()) return false
                // The model is opened on the first item that needs it and closed when the run ends (it can be big).
                val text = known(shot) ?: work(model ?: open()?.also { model = it } ?: return true, shot)
                step(shot, text, list.size - i - 1)
            }
            return true
        } finally {
            model?.close()
            lane.release()
        }
    }
}
