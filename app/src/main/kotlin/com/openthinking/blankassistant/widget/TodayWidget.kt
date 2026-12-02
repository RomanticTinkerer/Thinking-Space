package com.openthinking.blankassistant.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.text.format.DateUtils
import android.view.View
import android.widget.RemoteViews
import java.text.DateFormat
import java.util.concurrent.atomic.AtomicBoolean
import timber.log.Timber
import com.openthinking.blankassistant.EXTRA_NEW_NOTE
import com.openthinking.blankassistant.GalleryActivity
import com.openthinking.blankassistant.MemoActivity
import com.openthinking.blankassistant.R
import com.openthinking.blankassistant.SnapActivity
import com.openthinking.blankassistant.ViewerActivity
import com.openthinking.blankassistant.reminder.Digest
import com.openthinking.blankassistant.storage.CaptureStore

/** Home screen widget: the next three things due today, plus New note, Memo and Snap buttons. */
class TodayWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        // Off the main thread: listing screenshots and parsing to-do dates is slow.
        val pending = goAsync()
        Thread {
            try {
                queued.set(false) // anything that changes from here on asks for a new rebuild
                manager.updateAppWidget(ids, build(context))
            } catch (t: Throwable) {
                Timber.e(t, "Today widget update failed")
            } finally {
                pending.finish()
            }
        }.start()
    }

    companion object {
        private const val ROWS = 3
        private val queued = AtomicBoolean()

        /** Rebuilds every placed widget. Cheap to call often: calls made before a rebuild starts share it. */
        fun refresh(context: Context) {
            val ids = AppWidgetManager.getInstance(context).getAppWidgetIds(ComponentName(context, TodayWidget::class.java))
            if (ids.isEmpty() || !queued.compareAndSet(false, true)) return
            context.sendBroadcast(
                Intent(context, TodayWidget::class.java)
                    .setAction(AppWidgetManager.ACTION_APPWIDGET_UPDATE)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids),
            )
        }

        private fun build(context: Context): RemoteViews {
            val shots = CaptureStore.listShots(context) // no vaulted memories in here, so none reach the home screen
            val uris = shots.associate { it.baseName to it.uri }
            val now = System.currentTimeMillis()
            val entries = Digest.today(context, shots).take(ROWS)
            val views = RemoteViews(context.packageName, R.layout.widget_today)
            views.removeAllViews(R.id.widget_rows)
            for (e in entries) {
                val uri = uris[e.base] ?: continue
                val overdue = e.at < now
                val row = RemoteViews(context.packageName, if (overdue) R.layout.widget_today_row_overdue else R.layout.widget_today_row)
                row.setTextViewText(R.id.widget_row_title, e.title.lineSequence().first().trim())
                row.setTextViewText(R.id.widget_row_time, DateUtils.formatSameDayTime(e.at, now, DateFormat.SHORT, DateFormat.SHORT))
                row.setOnClickPendingIntent(R.id.widget_row, activity(context, e.base.hashCode(), Intent(context, ViewerActivity::class.java).setData(uri)))
                views.addView(R.id.widget_rows, row)
            }
            views.setViewVisibility(R.id.widget_empty, if (entries.isEmpty()) View.VISIBLE else View.GONE)
            // Same intents as res/xml/shortcuts.xml.
            views.setOnClickPendingIntent(
                R.id.widget_note,
                activity(context, 1, Intent(context, GalleryActivity::class.java).setAction(Intent.ACTION_VIEW).putExtra(EXTRA_NEW_NOTE, true)),
            )
            views.setOnClickPendingIntent(R.id.widget_memo, activity(context, 2, Intent(context, MemoActivity::class.java).setAction(Intent.ACTION_VIEW)))
            views.setOnClickPendingIntent(R.id.widget_snap, activity(context, 3, Intent(context, SnapActivity::class.java).setAction(Intent.ACTION_VIEW)))
            return views
        }

        private fun activity(context: Context, code: Int, intent: Intent) = PendingIntent.getActivity(
            context,
            code,
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }
}
