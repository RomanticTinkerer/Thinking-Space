package com.openthinking.blankassistant.storage

import android.content.Context
import android.content.SharedPreferences

/** The few switches that the capture screen, the gallery and the settings page all read. Same prefs file as the rest of the app. */
object AppSettings {
    const val GROUP_BY_APP = "group_by_app"
    const val HIDE_STATUS_BAR = "hide_status_bar"
    const val LAYOUT = "gallery_layout"
    const val CROP_OUTLINE = "crop_outline"
    const val CALENDAR_ID = "calendar_id"
    const val CALENDAR_NOTES = "calendar_notes"
    const val DIGEST = "digest"
    const val DIGEST_MINUTE = "digest_minute"
    const val QUIET = "quiet"
    const val QUIET_START = "quiet_start"
    const val QUIET_END = "quiet_end"
    const val POWER_VOICE = "power_voice"
    const val SMART_INTENTS = "smart_voice_intents"
    const val FEAT_TEXT = "feat_text"
    const val FEAT_BUTTONS = "feat_buttons"
    const val FEAT_DATES = "feat_dates"
    const val FEAT_MOVES = "feat_moves"
    const val FEAT_TODOS = "feat_todos"
    const val FEAT_TODAY = "feat_today"

    private const val VOICE_INTENTS_PREFS = "voice_intents"

    fun prefs(context: Context): SharedPreferences = context.getSharedPreferences("app", Context.MODE_PRIVATE)

    /** A tab per app the screenshot was taken in. */
    fun groupByApp(context: Context) = prefs(context).getBoolean(GROUP_BY_APP, true)

    /** Saved screenshots are cut below the status bar. */
    fun hideStatusBar(context: Context) = prefs(context).getBoolean(HIDE_STATUS_BAR, true)

    /** The capture screen shows crop handles on the screenshot straight away. */
    fun cropOutline(context: Context) = prefs(context).getBoolean(CROP_OUTLINE, true)

    /** The chosen calendar ID (-1 = not chosen yet). */
    fun calendarId(context: Context): Long = prefs(context).getLong(CALENDAR_ID, -1L)
    fun setCalendarId(context: Context, id: Long) = prefs(context).edit().putLong(CALENDAR_ID, id).apply()

    /** Copy screenshot text into calendar events. Off by default for privacy. */
    fun calendarNotes(context: Context): Boolean = prefs(context).getBoolean(CALENDAR_NOTES, false)
    fun setCalendarNotes(context: Context, enabled: Boolean) = prefs(context).edit().putBoolean(CALENDAR_NOTES, enabled).apply()

    /** The morning summary notification. Off by default. */
    fun digest(context: Context): Boolean = prefs(context).getBoolean(DIGEST, false)

    /** When the morning summary comes, in minutes after midnight (8:00 by default). */
    fun digestMinute(context: Context): Int = prefs(context).getInt(DIGEST_MINUTE, 8 * 60)

    /** Quiet hours: times the app picks by itself skip this window. Off by default. */
    fun quiet(context: Context): Boolean = prefs(context).getBoolean(QUIET, false)

    /** Quiet hours start and end, in minutes after midnight (22:00 to 7:00 by default). */
    fun quietStart(context: Context): Int = prefs(context).getInt(QUIET_START, 22 * 60)
    fun quietEnd(context: Context): Int = prefs(context).getInt(QUIET_END, 7 * 60)

    /** Holding power starts a voice note instead of taking a screenshot. Off by default. */
    fun powerVoice(context: Context): Boolean = prefs(context).getBoolean(POWER_VOICE, false)
    fun setPowerVoice(context: Context, voice: Boolean) = prefs(context).edit().putBoolean(POWER_VOICE, voice).apply()

    /** Uses the built-in model when rules miss a reminder in a voice note. On by default. */
    fun smartIntents(context: Context): Boolean = prefs(context).getBoolean(SMART_INTENTS, true)
    fun setSmartIntents(context: Context, enabled: Boolean) = prefs(context).edit().putBoolean(SMART_INTENTS, enabled).apply()

    // Feature switches, all on by default. Off stops the work where it starts, not just what shows.

    /** Reading the words in screenshots and PDFs. Text read before stays and stays searchable. */
    fun textInImages(context: Context) = prefs(context).getBoolean(FEAT_TEXT, true)

    /** Link, phone, email, contact, WhatsApp and UPI buttons from the text. */
    fun smartButtons(context: Context) = prefs(context).getBoolean(FEAT_BUTTONS, true)

    /** Dates and events in the text: event chips, Add to calendar, and Remind me for an event. */
    fun datesAndEvents(context: Context) = prefs(context).getBoolean(FEAT_DATES, true)

    /** The "Move X to 4:30" offer when a memory says another one's time changed. */
    fun movedTimes(context: Context) = prefs(context).getBoolean(FEAT_MOVES, true)

    /** To-do suggestions, waiting-on items and payment requests from screenshot text. */
    fun todoSuggestions(context: Context) = prefs(context).getBoolean(FEAT_TODOS, true)

    /** The Today strip at the top of the gallery. */
    fun todayStrip(context: Context) = prefs(context).getBoolean(FEAT_TODAY, true)

    /** Marks a voice note recorded via hold-power or MemoActivity so intent checks run once when transcribed. */
    fun markVoiceMemo(context: Context, base: String) {
        context.getSharedPreferences(VOICE_INTENTS_PREFS, Context.MODE_PRIVATE).edit().putBoolean(base, true).apply()
    }

    /** Returns true once for a voice note marked by [markVoiceMemo], then clears the mark. */
    fun consumeVoiceMemo(context: Context, base: String): Boolean {
        val sp = context.getSharedPreferences(VOICE_INTENTS_PREFS, Context.MODE_PRIVATE)
        if (!sp.getBoolean(base, false)) return false
        sp.edit().remove(base).apply()
        return true
    }
}
