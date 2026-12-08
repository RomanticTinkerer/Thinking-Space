package com.openthinking.blankassistant

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Bundle
import android.service.voice.VoiceInteractionService
import android.service.voice.VoiceInteractionSession
import androidx.core.content.ContextCompat
import com.openthinking.blankassistant.editor.EditorActivity

/**
 * Long-lived service the system keeps bound while this app is the default
 * assistant. Being a valid [VoiceInteractionService] (plus the metadata in
 * res/xml/interaction_service.xml) is what makes the app selectable under
 * Settings > Apps > Default apps > Digital assistant app.
 *
 * The power-button / gesture invocation is routed by the system straight to
 * [AssistSessionService]. The jobs here:
 * 1. When the editor is done, show the capture screen on the edited screenshot.
 * 2. Handle in-app "Try a capture" broadcast by showing the assist session with screenshot.
 * 3. On the lock screen the system calls [onLaunchVoiceAssistFromKeyguard] instead of showing
 *    a session (no screenshot there anyway), so start a voice note that shows over the lock.
 */
class AssistInteractionService : VoiceInteractionService() {

    private val editorDone = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val uri = intent.data ?: return
            // No assist data or screenshot flags: the session shows the edited image instead.
            showSession(Bundle().apply { putParcelable(AssistSession.EXTRA_EDITED, uri) }, 0)
        }
    }

    private val tryCapture = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            showSession(
                Bundle(),
                VoiceInteractionSession.SHOW_WITH_ASSIST or VoiceInteractionSession.SHOW_WITH_SCREENSHOT,
            )
        }
    }

    override fun onReady() {
        super.onReady()
        ContextCompat.registerReceiver(this, editorDone, IntentFilter(EditorActivity.ACTION_DONE), ContextCompat.RECEIVER_NOT_EXPORTED)
        ContextCompat.registerReceiver(this, tryCapture, IntentFilter(ACTION_TRY_CAPTURE), ContextCompat.RECEIVER_NOT_EXPORTED)
    }

    override fun onLaunchVoiceAssistFromKeyguard() {
        startActivity(
            Intent(this, MemoActivity::class.java)
                .putExtra(MemoActivity.EXTRA_FROM_LOCK, true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }

    override fun onShutdown() {
        runCatching { unregisterReceiver(editorDone) }
        runCatching { unregisterReceiver(tryCapture) }
        super.onShutdown()
    }

    companion object {
        const val ACTION_TRY_CAPTURE = "com.openthinking.blankassistant.TRY_CAPTURE"
    }
}
