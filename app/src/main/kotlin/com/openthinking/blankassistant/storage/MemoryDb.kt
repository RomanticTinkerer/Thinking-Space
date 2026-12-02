package com.openthinking.blankassistant.storage

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

/** The SQLite file behind [MemoryMeta]. One helper per process. */
class MemoryDb private constructor(private val context: Context) : SQLiteOpenHelper(context, "memory.db", null, 4) {
    init {
        setWriteAheadLoggingEnabled(true)
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE memory(base TEXT PRIMARY KEY, caption TEXT, pinned INTEGER NOT NULL DEFAULT 0, " +
                "remind_at INTEGER NOT NULL DEFAULT 0, ocr TEXT, app TEXT, transcript TEXT, " +
                "handled_at INTEGER NOT NULL DEFAULT 0, repeat TEXT)",
        )
        db.execSQL("CREATE TABLE todo_done(base TEXT NOT NULL, item TEXT NOT NULL, PRIMARY KEY(base, item))")
        db.execSQL("CREATE TABLE todo_state(base TEXT NOT NULL, item TEXT NOT NULL, state INTEGER NOT NULL, PRIMARY KEY(base, item))")
        db.execSQL(EVENT_LINK)
        // One-time import of the old prefs. This runs inside the helper's create transaction, so a failure
        // rolls everything back and it simply runs again on the next open. The prefs file is left alone for one
        // release, but only as a frozen copy from upgrade time: later edits live here only.
        val old = context.getSharedPreferences("memory_meta", Context.MODE_PRIVATE).all
        LegacyMeta.toRows(old).values.forEach { db.putRow(it) }
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            db.execSQL("CREATE TABLE todo_state(base TEXT NOT NULL, item TEXT NOT NULL, state INTEGER NOT NULL, PRIMARY KEY(base, item))")
        }
        if (oldVersion < 3) {
            db.execSQL("ALTER TABLE memory ADD COLUMN handled_at INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE memory ADD COLUMN repeat TEXT")
        }
        if (oldVersion < 4) db.execSQL(EVENT_LINK)
    }

    companion object {
        private var helper: MemoryDb? = null

        // Calendar events a memory added. Event ids only mean something on this phone, so backups leave them out.
        private const val EVENT_LINK = "CREATE TABLE event_link(base TEXT NOT NULL, event_id INTEGER NOT NULL, PRIMARY KEY(base, event_id))"

        @Synchronized
        fun get(context: Context): SQLiteDatabase =
            (helper ?: MemoryDb(context.applicationContext).also { helper = it }).writableDatabase
    }
}

/** Writes the whole row, replacing what was there. Ticked to-dos are only added, never removed. */
internal fun SQLiteDatabase.putRow(r: MemoryRow) {
    execSQL(
        "INSERT OR REPLACE INTO memory(base, caption, pinned, remind_at, ocr, app, transcript, handled_at, repeat) VALUES(?,?,?,?,?,?,?,?,?)",
        arrayOf<Any?>(r.base, r.caption, if (r.pinned) 1 else 0, r.remindAt, r.ocr, r.app, r.transcript, r.handledAt, r.repeat),
    )
    r.done.forEach { execSQL("INSERT OR IGNORE INTO todo_done(base, item) VALUES(?,?)", arrayOf(r.base, it)) }
    r.kept.forEach { execSQL("INSERT OR REPLACE INTO todo_state(base, item, state) VALUES(?,?,1)", arrayOf(r.base, it)) }
    r.dismissed.forEach { execSQL("INSERT OR REPLACE INTO todo_state(base, item, state) VALUES(?,?,2)", arrayOf(r.base, it)) }
}
