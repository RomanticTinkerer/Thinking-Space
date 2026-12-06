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
    const val DELETE_DONE_TODOS = "delete_done_todos"
    const val TODO_NOTIFY = "todo_notify"
    const val VOICE_SHAPE = "ui_voice_shape"
    const val SHOW_DESCRIPTIONS = "show_descriptions"

    // Parts of the screens, each with its own switch. All on by default.
    const val GAL_HERO = "ui_gallery_hero"
    const val GAL_BANNER = "ui_gallery_banner"
    const val GAL_SEARCH = "ui_gallery_search"
    const val GAL_TODO_FILTER = "ui_gallery_todo_filter"
    const val GAL_TABS = "ui_gallery_tabs"
    const val GAL_PINNED_TAB = "ui_gallery_pinned_tab"
    const val GAL_PDF_TAB = "ui_gallery_pdf_tab"
    const val GAL_VOICE_TAB = "ui_gallery_voice_tab"
    const val GAL_PEOPLE_TABS = "ui_gallery_people_tabs"
    const val GAL_TODOS = "ui_gallery_todos"
    const val GAL_NEW_BUTTONS = "ui_gallery_new_buttons"
    const val GAL_PROGRESS = "ui_gallery_progress"
    const val GAL_CARD_TITLES = "ui_gallery_card_titles"
    const val GAL_CARD_BADGES = "ui_gallery_card_badges"
    const val GAL_SWIPE_TABS = "ui_gallery_swipe_tabs"
    const val GAL_SWIPE_CARDS = "ui_gallery_swipe_cards"
    const val VIEW_REMIND = "ui_viewer_remind"
    const val VIEW_DONE = "ui_viewer_done"
    const val VIEW_TAGS = "ui_viewer_tags"
    const val VIEW_TODOS = "ui_viewer_todos"
    const val VIEW_VOICE = "ui_viewer_voice"
    const val VIEW_PIN = "ui_viewer_pin"
    const val VIEW_SHARE = "ui_viewer_share"
    const val VIEW_TEXT = "ui_viewer_text"
    const val VIEW_VAULT = "ui_viewer_vault"
    const val CAP_PIN = "ui_capture_pin"
    const val CAP_REMIND = "ui_capture_remind"
    const val CAP_NOTE = "ui_capture_note"
    const val CAP_SHARE = "ui_capture_share"
    const val CAP_COPY = "ui_capture_copy"
    const val CAP_EVENT = "ui_capture_event"
    const val CAP_EDIT = "ui_capture_edit"
    const val CAP_RECORD = "ui_capture_record"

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

    /** A notification asking to add to-dos newly found in a screenshot. */
    fun todoNotify(context: Context) = prefs(context).getBoolean(TODO_NOTIFY, true)

    /** The moving shape on the voice note screen. */
    fun voiceShape(context: Context) = prefs(context).getBoolean(VOICE_SHAPE, true)

    /** The Today strip at the top of the gallery. */
    fun todayStrip(context: Context) = prefs(context).getBoolean(FEAT_TODAY, true)

    /** Ticking a to-do deletes it instead of leaving it ticked. Off by default. */
    fun deleteDoneTodos(context: Context) = prefs(context).getBoolean(DELETE_DONE_TODOS, false)

    /** The grey line explaining each Settings row. Off by default; live status lines show either way. */
    fun showDescriptions(context: Context) = prefs(context).getBoolean(SHOW_DESCRIPTIONS, false)

    private fun on(context: Context, key: String) = prefs(context).getBoolean(key, true)

    // Gallery
    fun galleryHero(context: Context) = on(context, GAL_HERO)
    fun galleryBanner(context: Context) = on(context, GAL_BANNER)
    fun gallerySearch(context: Context) = on(context, GAL_SEARCH)
    fun galleryTodoFilter(context: Context) = on(context, GAL_TODO_FILTER)
    fun galleryTabs(context: Context) = on(context, GAL_TABS)
    fun galleryPinnedTab(context: Context) = on(context, GAL_PINNED_TAB)
    fun galleryPdfTab(context: Context) = on(context, GAL_PDF_TAB)
    fun galleryVoiceTab(context: Context) = on(context, GAL_VOICE_TAB)
    fun galleryPeopleTabs(context: Context) = on(context, GAL_PEOPLE_TABS)
    fun galleryTodos(context: Context) = on(context, GAL_TODOS)
    fun galleryNewButtons(context: Context) = on(context, GAL_NEW_BUTTONS)
    fun galleryProgress(context: Context) = on(context, GAL_PROGRESS)
    fun galleryCardTitles(context: Context) = on(context, GAL_CARD_TITLES)
    fun galleryCardBadges(context: Context) = on(context, GAL_CARD_BADGES)
    fun gallerySwipeTabs(context: Context) = on(context, GAL_SWIPE_TABS)
    fun gallerySwipeCards(context: Context) = on(context, GAL_SWIPE_CARDS)

    // Memory screen
    fun viewerRemind(context: Context) = on(context, VIEW_REMIND)
    fun viewerDone(context: Context) = on(context, VIEW_DONE)
    fun viewerTags(context: Context) = on(context, VIEW_TAGS)
    fun viewerTodos(context: Context) = on(context, VIEW_TODOS)
    fun viewerVoice(context: Context) = on(context, VIEW_VOICE)
    fun viewerPin(context: Context) = on(context, VIEW_PIN)
    fun viewerShare(context: Context) = on(context, VIEW_SHARE)
    fun viewerText(context: Context) = on(context, VIEW_TEXT)
    fun viewerVault(context: Context) = on(context, VIEW_VAULT)

    // Capture screen
    fun capturePin(context: Context) = on(context, CAP_PIN)
    fun captureRemind(context: Context) = on(context, CAP_REMIND)
    fun captureNote(context: Context) = on(context, CAP_NOTE)
    fun captureShare(context: Context) = on(context, CAP_SHARE)
    fun captureCopy(context: Context) = on(context, CAP_COPY)
    fun captureEvent(context: Context) = on(context, CAP_EVENT)
    fun captureEdit(context: Context) = on(context, CAP_EDIT)
    fun captureRecord(context: Context) = on(context, CAP_RECORD)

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
