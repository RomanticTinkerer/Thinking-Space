@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.openthinking.blankassistant

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.toPath
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.Morph
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import com.openthinking.blankassistant.asr.Transcriber
import com.openthinking.blankassistant.audio.RecordingService
import com.openthinking.blankassistant.audio.VoiceNoteRecorder
import com.openthinking.blankassistant.storage.AppSettings
import com.openthinking.blankassistant.storage.CaptureStore
import com.openthinking.blankassistant.storage.MemoryMeta
import com.openthinking.blankassistant.ui.OtsTheme
import com.openthinking.blankassistant.work.ProcessJob
import java.io.File
import java.util.Locale
import kotlin.concurrent.thread
import kotlin.math.sqrt

/**
 * Records a voice memo with no screenshot: opened from the launcher shortcut or the Quick Settings tile.
 * Starts at once, shows the time over a shape that breathes and reacts to the mic level,
 * and saves a memo card with the recording on Save.
 */
class MemoActivity : ComponentActivity(), VoiceNoteRecorder.Callbacks {

    private var recorder: VoiceNoteRecorder? = null
    // Whole seconds, so the screen recomposes once a second rather than on every mic tick.
    private var seconds by mutableLongStateOf(0L)
    // Latest mic level, 0 to 1. Only read in the draw phase.
    private var level by mutableFloatStateOf(0f)
    private var saving by mutableStateOf(false)
    private var cancelled = false
    private var backPressedAt = 0L
    // Set when recording a note for an existing screenshot instead of a standalone memo.
    private val noteFor by lazy { intent.getStringExtra(EXTRA_NOTE_FOR) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val fromLock = intent.getBooleanExtra(EXTRA_FROM_LOCK, false)
        // Opened by the side key on the lock screen: show over the lock. It only records and saves.
        if (fromLock) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        }
        enableEdgeToEdge()
        setContent {
            BackHandler(enabled = !saving) {
                if (recorder != null) {
                    val now = SystemClock.elapsedRealtime()
                    if (backPressedAt == 0L || now - backPressedAt > BACK_DISCARD_MS) {
                        backPressedAt = now
                        Toast.makeText(this@MemoActivity, R.string.msg_back_to_discard, Toast.LENGTH_SHORT).show()
                        return@BackHandler
                    }
                }
                cancel()
            }
            OtsTheme(forceDark = true) {
                MemoScreen(
                    seconds = seconds,
                    level = { level },
                    saving = saving,
                    forNote = noteFor != null,
                    onSave = { recorder?.stop() },
                    onCancel = ::cancel,
                )
            }
        }
        val askMic = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) begin() else {
                Toast.makeText(this, R.string.msg_need_mic, Toast.LENGTH_LONG).show()
                finish()
            }
        }
        if (intent.getBooleanExtra(EXTRA_AUTOSTART, true)) {
            if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                begin()
            } else if (fromLock) {
                Toast.makeText(this, R.string.msg_need_mic, Toast.LENGTH_LONG).show()
                finish()
            } else {
                askMic.launch(Manifest.permission.RECORD_AUDIO)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (recorder != null || saving) return
        setIntent(intent)
    }

    private fun begin() {
        val r = VoiceNoteRecorder(this, this)
        recorder = r
        // The mic needs the foreground service up first; it calls back when ready.
        RecordingService.start(this) { if (recorder === r) r.start() else RecordingService.stop(this) }
    }

    private fun cancel() {
        cancelled = true
        recorder?.discard()
        finish()
    }

    override fun onProgress(durationMs: Long, amplitude: Int) {
        seconds = durationMs / 1000
        level = sqrt((amplitude / MAX_AMPLITUDE).coerceIn(0f, 1f)) // sqrt: speech sits low on a linear scale
    }

    override fun onFinished(file: File, durationMs: Long) {
        RecordingService.stop(this)
        if (cancelled) {
            file.delete()
            return
        }
        saving = true
        thread {
            val target = noteFor
            val saved = if (target != null) CaptureStore.saveVoiceNote(this, file, target) else CaptureStore.saveMemo(this, file, durationMs)
            file.delete()
            if (saved != null && Transcriber.enabled(this)) {
                val base = target ?: CaptureStore.displayName(this, saved)?.let(CaptureStore::baseOf)
                if (base != null) {
                    if (target != null) MemoryMeta(this).clearTranscript(base)
                    AppSettings.markVoiceMemo(this, base)
                }
                ProcessJob.schedule(this)
            }
            runOnUiThread {
                Toast.makeText(this, if (saved != null) if (noteFor != null) R.string.msg_voice_note_added else R.string.msg_memo_saved else R.string.msg_save_failed, Toast.LENGTH_SHORT).show()
                finish()
            }
        }
    }

    override fun onFailed() {
        Toast.makeText(this, R.string.msg_record_failed, Toast.LENGTH_SHORT).show()
        finish()
    }

    override fun onDestroy() {
        if (!saving) recorder?.discard()
        RecordingService.stop(this)
        super.onDestroy()
    }

    companion object {
        const val EXTRA_NOTE_FOR = "note_for"
        const val EXTRA_AUTOSTART = "autostart"
        const val EXTRA_FROM_LOCK = "from_lock"
        private const val MAX_AMPLITUDE = 32767f
        private const val BACK_DISCARD_MS = 2_000L
    }
}

@Composable
private fun MemoScreen(
    seconds: Long,
    level: () -> Float,
    saving: Boolean,
    forNote: Boolean,
    onSave: () -> Unit,
    onCancel: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier = Modifier.fillMaxSize().background(Color.Black).padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text("Voice note", style = MaterialTheme.typography.labelLarge, color = scheme.primary)
        Spacer(Modifier.height(24.dp))
        Box(Modifier.size(280.dp), contentAlignment = Alignment.Center) {
            VoiceShape(level, scheme.primaryContainer, Modifier.matchParentSize())
            Text(
                String.format(Locale.US, "%d:%02d", seconds / 60, seconds % 60),
                style = MaterialTheme.typography.displayLargeEmphasized,
                color = scheme.onPrimaryContainer,
            )
        }
        Spacer(Modifier.height(40.dp))
        if (saving) {
            LoadingIndicator(Modifier.size(48.dp))
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onCancel) { Text("Cancel") }
                Button(onClick = onSave) {
                    Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Save")
                }
            }
        }
    }
}

/**
 * Decorative shape behind the timer. It breathes slowly and turns, and louder sound makes it
 * grow a little and morph from a soft cookie toward a spiky burst. All motion is read in the
 * draw phase, so nothing recomposes per frame. With system animations off it stays still.
 */
@Composable
private fun VoiceShape(level: () -> Float, color: Color, modifier: Modifier) {
    val context = LocalContext.current
    // Still when "Moving shape on voice notes" is off in Settings, or system animations are off.
    val still = remember {
        !AppSettings.voiceShape(context) ||
            Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }
    val morph = remember { Morph(MaterialShapes.Cookie12Sided, MaterialShapes.Burst) }
    val breath = remember { Animatable(0f) }
    val spin = remember { Animatable(0f) }
    val loud = remember { Animatable(0f) }
    if (!still) {
        LaunchedEffect(Unit) {
            launch { breath.animateTo(1f, infiniteRepeatable(tween(2800), RepeatMode.Reverse)) }
            launch { spin.animateTo(360f, infiniteRepeatable(tween(30_000, easing = LinearEasing))) }
            // A soft spring smooths the raw mic level so the shape never jitters.
            snapshotFlow(level).collectLatest {
                loud.animateTo(it, spring(Spring.DampingRatioNoBouncy, Spring.StiffnessLow))
            }
        }
    }
    Spacer(
        modifier.graphicsLayer {}.drawWithCache {
            val path = Path()
            val side = size.minDimension
            onDrawBehind {
                val l = loud.value
                path.rewind()
                morph.toPath(l * 0.7f, path) // never fully spiky, keeps it mild
                val grow = 0.86f + 0.04f * breath.value + 0.1f * l
                withTransform({
                    rotate(spin.value)
                    scale(grow, grow)
                    translate((size.width - side) / 2f, (size.height - side) / 2f)
                    scale(side, side, Offset.Zero) // shape is in a 0..1 box
                }) { drawPath(path, color) }
            }
        },
    )
}
