package com.openthinking.blankassistant.storage

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteException
import android.database.sqlite.SQLiteOpenHelper

/** The SQLite file behind [MemoryMeta]. One helper per process. */
class MemoryDb private constructor(private val context: Context) : SQLiteOpenHelper(context, "memory.db", null, 7) {
    init {
        setWriteAheadLoggingEnabled(true)
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE memory(base TEXT PRIMARY KEY, caption TEXT, pinned INTEGER NOT NULL DEFAULT 0, " +
                "remind_at INTEGER NOT NULL DEFAULT 0, ocr TEXT, app TEXT, transcript TEXT, " +
                "handled_at INTEGER NOT NULL DEFAULT 0, repeat TEXT, vault INTEGER NOT NULL DEFAULT 0)",
        )
        db.execSQL("CREATE TABLE todo_done(base TEXT NOT NULL, item TEXT NOT NULL, PRIMARY KEY(base, item))")
        db.execSQL("CREATE TABLE todo_state(base TEXT NOT NULL, item TEXT NOT NULL, state INTEGER NOT NULL, PRIMARY KEY(base, item))")
        db.execSQL(EVENT_LINK)
        db.execSQL(TAG)
        // One-time import of the old prefs. This runs inside the helper's create transaction, so a failure
        // rolls everything back and it simply runs again on the next open. The prefs file is left alone for one
        // release, but only as a frozen copy from upgrade time: later edits live here only.
        val old = context.getSharedPreferences("memory_meta", Context.MODE_PRIVATE).all
        LegacyMeta.toRows(old).values.forEach { db.putRow(it) }
        createFts(db)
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
        if (oldVersion < 5) createFts(db)
        if (oldVersion < 6) db.execSQL(TAG)
        if (oldVersion < 7) db.execSQL("ALTER TABLE memory ADD COLUMN vault INTEGER NOT NULL DEFAULT 0")
    }

    /**
     * Full-text index over caption, OCR and transcript. FTS4, since FTS5 is not in every Android SQLite build.
     * It stores no text of its own (content='memory') and points at memory's implicit rowid, so that rowid must
     * never change: rows are upserted, never REPLACEd, and nothing may VACUUM this file.
     */
    private fun createFts(db: SQLiteDatabase) {
        val cols = "caption, ocr, transcript"
        // unicode61 folds case and accents beyond ASCII ("Café" finds "cafe"). Fall back to simple if this build lacks it.
        try {
            db.execSQL("CREATE VIRTUAL TABLE memory_fts USING fts4(content='memory', $cols, tokenize=unicode61)")
        } catch (e: SQLiteException) {
            db.execSQL("CREATE VIRTUAL TABLE memory_fts USING fts4(content='memory', $cols)")
        }
        // FTS4 reads the old text back from memory to unindex it, hence BEFORE for removal and AFTER for adding.
        db.execSQL("CREATE TRIGGER memory_fts_bu BEFORE UPDATE OF $cols ON memory BEGIN DELETE FROM memory_fts WHERE docid=old.rowid; END")
        db.execSQL("CREATE TRIGGER memory_fts_bd BEFORE DELETE ON memory BEGIN DELETE FROM memory_fts WHERE docid=old.rowid; END")
        db.execSQL(
            "CREATE TRIGGER memory_fts_au AFTER UPDATE OF $cols ON memory BEGIN " +
                "INSERT INTO memory_fts(docid, $cols) VALUES(new.rowid, new.caption, new.ocr, new.transcript); END",
        )
        db.execSQL(
            "CREATE TRIGGER memory_fts_ai AFTER INSERT ON memory BEGIN " +
                "INSERT INTO memory_fts(docid, $cols) VALUES(new.rowid, new.caption, new.ocr, new.transcript); END",
        )
        db.execSQL("INSERT INTO memory_fts(memory_fts) VALUES('rebuild')")
    }

    companion object {
        private var helper: MemoryDb? = null

        // Calendar events a memory added. Event ids only mean something on this phone, so backups leave them out.
        private const val EVENT_LINK = "CREATE TABLE event_link(base TEXT NOT NULL, event_id INTEGER NOT NULL, PRIMARY KEY(base, event_id))"

        // Tags on a memory; kind 0 = plain tag, 1 = person. NOCASE so "Sam" and "sam" are one tag (ASCII only; MemoryMeta.addTag covers the rest).
        private const val TAG = "CREATE TABLE tag(base TEXT NOT NULL, name TEXT NOT NULL COLLATE NOCASE, kind INTEGER NOT NULL DEFAULT 0, PRIMARY KEY(base, name))"

        @Synchronized
        fun get(context: Context): SQLiteDatabase =
            (helper ?: MemoryDb(context.applicationContext).also { helper = it }).writableDatabase
    }
}

/**
 * Writes the whole row, replacing what was there. Ticked to-dos and tags are only added, never removed.
 * An upsert rather than INSERT OR REPLACE: REPLACE deletes the row without firing the delete trigger and gives it a
 * new rowid, which would leave stale entries in memory_fts.
 */
internal fun SQLiteDatabase.putRow(r: MemoryRow) {
    execSQL(
        "INSERT INTO memory(base, caption, pinned, remind_at, ocr, app, transcript, handled_at, repeat, vault) VALUES(?,?,?,?,?,?,?,?,?,?) " +
            "ON CONFLICT(base) DO UPDATE SET caption=excluded.caption, pinned=excluded.pinned, remind_at=excluded.remind_at, " +
            "ocr=excluded.ocr, app=excluded.app, transcript=excluded.transcript, handled_at=excluded.handled_at, repeat=excluded.repeat, " +
            "vault=excluded.vault",
        arrayOf<Any?>(r.base, r.caption, if (r.pinned) 1 else 0, r.remindAt, r.ocr, r.app, r.transcript, r.handledAt, r.repeat, if (r.vault) 1 else 0),
    )
    r.done.forEach { execSQL("INSERT OR IGNORE INTO todo_done(base, item) VALUES(?,?)", arrayOf(r.base, it)) }
    r.kept.forEach { execSQL("INSERT OR REPLACE INTO todo_state(base, item, state) VALUES(?,?,1)", arrayOf(r.base, it)) }
    r.dismissed.forEach { execSQL("INSERT OR REPLACE INTO todo_state(base, item, state) VALUES(?,?,2)", arrayOf(r.base, it)) }
    r.tags.forEach { execSQL("INSERT OR IGNORE INTO tag(base, name, kind) VALUES(?,?,?)", arrayOf<Any>(r.base, it.name, it.kind)) }
}
