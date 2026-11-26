package com.openthinking.blankassistant

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Bundle
import android.service.voice.VoiceInteractionService
import com.openthinking.blankassistant.editor.EditorActivity

/**
 * Long-lived service the system keeps bound while this app is the default
 * assistant. Being a valid [VoiceInteractionService] (plus the metadata in
 * res/xml/interaction_service.xml) is what makes the app selectable under
 * Settings > Apps > Default apps > Digital assistant app.
 *
 * The power-button / gesture invocation is routed by the system straight to
 * [AssistSessionService]. The one job here: when the editor (opened from the
 * capture screen) is done, show the capture screen again on the edited
 * screenshot, so a voice or text note can still be added.
 */
class AssistInteractionService : VoiceInteractionService() {

    private val editorDone = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val uri = intent.data ?: return
            // No assist data or screenshot flags: the session shows the edited image instead.
            showSession(Bundle().apply { putParcelable(AssistSession.EXTRA_EDITED, uri) }, 0)
        }
    }

    override fun onReady() {
        super.onReady()
        registerReceiver(editorDone, IntentFilter(EditorActivity.ACTION_DONE), RECEIVER_NOT_EXPORTED)
    }

    override fun onShutdown() {
        runCatching { unregisterReceiver(editorDone) }
        super.onShutdown()
    }
}
