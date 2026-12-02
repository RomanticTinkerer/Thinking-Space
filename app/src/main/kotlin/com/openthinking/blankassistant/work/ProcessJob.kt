package com.openthinking.blankassistant.work

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import com.openthinking.blankassistant.asr.Transcriber
import com.openthinking.blankassistant.widget.TodayWidget
import com.openthinking.blankassistant.storage.CaptureStore
import com.openthinking.blankassistant.storage.MemoryMeta
import timber.log.Timber
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Reads the text and transcribes the voice notes of new memories soon after they are saved, so a shared
 * image or a voice memo is searchable without opening the gallery first. Scheduled by every save
 * (see [schedule]); a burst of saves collapses into one run.
 */
class ProcessJob : JobService() {
    @Volatile private var stopped: AtomicBoolean? = null

    override fun onStartJob(params: JobParameters): Boolean {
        val stop = AtomicBoolean(false).also { stopped = it }
        Thread {
            var finished = false
            try {
                // Moves into the vault cut short leave public copies behind; finish them first.
                runCatching { CaptureStore.healVault(this) }.onFailure { Timber.e(it, "Vault heal failed") }
                val rows = MemoryMeta(this).all()
                // Vaulted ones too: a memory vaulted before it was read would otherwise never be.
                val shots = CaptureStore.listShots(this) + CaptureStore.vaultShots(this)
                val read = Processor.readText(this, shots.filter { rows[it.baseName]?.ocr == null }, wait = false, stop = stop::get)
                val heard = !Transcriber.enabled(this) ||
                    Processor.transcribe(this, shots.filter { rows[it.baseName]?.transcript == null }, wait = false, stop = stop::get)
                finished = read && heard
                TodayWidget.refresh(this) // new text can give an entry its title or a due date
            } catch (e: Throwable) {
                Timber.e(e, "Background processing failed")
                finished = true // ponytail: no retry loop on a crash; the gallery picks it up when opened
            } finally {
                // Stopped, or a lane was busy (the gallery is on it, but it may close early): try again later.
                jobFinished(params, !finished)
            }
        }.start()
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        stopped?.set(true) // the queue stops after the item it is on
        return true
    }

    companion object {
        private const val JOB_ID = 4201

        // Long enough for the capture session to store the text it already read.
        private const val DELAY_MS = 5_000L

        /** True while a backup restore runs: its files already have their text in the backup, applied at the end. */
        @Volatile var paused = false

        /** Runs the job a few seconds from now. Scheduling again replaces the pending one, so many saves make one run. */
        fun schedule(context: Context) {
            if (paused) return
            val job = JobInfo.Builder(JOB_ID, ComponentName(context, ProcessJob::class.java))
                .setMinimumLatency(DELAY_MS)
                .build()
            context.getSystemService(JobScheduler::class.java).schedule(job)
        }
    }
}
