package com.openthinking.blankassistant.reminder

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.MediaStore
import android.text.format.DateUtils
import com.openthinking.blankassistant.R
import com.openthinking.blankassistant.ViewerActivity
import com.openthinking.blankassistant.storage.AppSettings
import com.openthinking.blankassistant.storage.MemoryMeta
import com.openthinking.blankassistant.text.Todos

/**
 * "To-do found": once a screenshot's text is read, one notification per memory lists the to-dos it suggests,
 * with Add and Hide on it. The buttons land in [Reminders.ReminderReceiver], so the app never opens for them.
 * Each item is notified once: the lowercase items already shown are kept per memory in their own prefs file.
 */
object TodoNotices {
    private const val CHANNEL_ID = "new_todos"
    private const val TAG = "todos"
    private const val PREFS = "todo_notified"
    private const val EXTRA_BASE = "base"
    private const val EXTRA_ITEMS = "items"
    private const val MAX_LISTED = 5
    const val ACTION_ADD = "com.openthinking.blankassistant.reminder.ACTION_ADD_TODOS"
    const val ACTION_HIDE = "com.openthinking.blankassistant.reminder.ACTION_HIDE_TODOS"

    /**
     * Call right after the OCR text of [base] is saved. Slow-ish (database and MediaStore), so not on the main thread.
     * ponytail: only memories saved in the last day, so "Read text again" on everything can't flood the shade;
     * a memory whose text is read more than a day late gets no notice (it still shows its suggestions in the app).
     */
    @Synchronized
    fun check(context: Context, image: Uri, base: String) {
        if (!AppSettings.todoNotify(context) || !AppSettings.todoSuggestions(context)) return
        val meta = MemoryMeta(context)
        if (meta.vaulted(base) || !savedRecently(context, image)) return
        val split = Todos.split(listOf(meta.caption(base), meta.transcript(base).orEmpty()), meta.ocr(base).orEmpty())
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val told = prefs.getStringSet(base, null).orEmpty()
        val items = Todos.toNotify(split, meta.keptTodos(base), meta.dismissedTodos(base), told)
        if (items.isEmpty()) return
        prefs.edit().putStringSet(base, told + items.map { it.lowercase() }).apply()
        post(context, image, base, items)
    }

    /** Add or Hide from the notification: marks every listed item and clears the notification. */
    internal fun answer(context: Context, intent: Intent, base: String) {
        val state = if (intent.action == ACTION_ADD) MemoryMeta.STATE_KEPT else MemoryMeta.STATE_DISMISSED
        val meta = MemoryMeta(context)
        intent.getStringArrayListExtra(EXTRA_ITEMS).orEmpty().forEach { meta.setTodoState(base, it, state) }
        context.getSystemService(NotificationManager::class.java)?.cancel(TAG, base.hashCode())
    }

    private fun savedRecently(context: Context, image: Uri): Boolean {
        val added = runCatching {
            context.contentResolver.query(image, arrayOf(MediaStore.MediaColumns.DATE_ADDED), null, null, null)
                ?.use { if (it.moveToFirst()) it.getLong(0) * 1000 else null }
        }.getOrNull() ?: return false
        return System.currentTimeMillis() - added < DateUtils.DAY_IN_MILLIS
    }

    private fun post(context: Context, image: Uri, base: String, items: List<String>) {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, context.getString(R.string.notif_channel_todos), NotificationManager.IMPORTANCE_DEFAULT),
        )
        val listed = items.take(MAX_LISTED)
        val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        fun button(action: String, code: Int, label: Int): Notification.Action {
            val intent = Intent(context, Reminders.ReminderReceiver::class.java)
                .setAction(action)
                .setData(image)
                .putExtra(EXTRA_BASE, base)
                .putStringArrayListExtra(EXTRA_ITEMS, ArrayList(listed))
            val pi = PendingIntent.getBroadcast(context, base.hashCode() * 31 + code, intent, flags)
            return Notification.Action.Builder(null, context.getString(label), pi).build()
        }
        val open = PendingIntent.getActivity(
            context,
            base.hashCode() * 31 + 6,
            Intent(context, ViewerActivity::class.java).setData(image),
            flags,
        )
        val title = context.resources.getQuantityString(R.plurals.notif_todos_title, listed.size, listed.size)
        val style = Notification.InboxStyle().also { s -> listed.forEach { s.addLine(it) } }
        if (items.size > listed.size) style.setSummaryText(context.getString(R.string.notif_todos_more, items.size - listed.size))
        val publicVersion = Notification.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_note)
            .setContentTitle(title)
            .build()
        val notification = Notification.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_note)
            .setContentTitle(title)
            .setContentText(listed.joinToString(", "))
            .setStyle(style)
            .setContentIntent(open)
            .setAutoCancel(true)
            .setVisibility(Notification.VISIBILITY_PRIVATE)
            .setPublicVersion(publicVersion)
            .addAction(button(ACTION_ADD, 7, R.string.todo_action_add))
            .addAction(button(ACTION_HIDE, 8, R.string.todo_action_hide))
            .build()
        runCatching { nm.notify(TAG, base.hashCode(), notification) }
    }
}
