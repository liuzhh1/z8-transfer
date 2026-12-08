package com.liuzh.z8transfer.storage

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import androidx.core.database.sqlite.transaction

internal data class ImportRecord(val key: String, val uri: String, val state: String,
    val expected: Long, val checkpoint: Long, val actual: Long)

/** WAL is not required: SQLite transactions commit the ledger and journal retirement together. */
internal class ImportJournal(context: Context) : SQLiteOpenHelper(context, "imports.db", null, 2) {
    override fun onConfigure(db: SQLiteDatabase) { db.execSQL("PRAGMA synchronous=FULL") }
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE imports (source_key TEXT PRIMARY KEY, uri TEXT NOT NULL, saved_at INTEGER NOT NULL)")
        createJournal(db)
    }
    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) { if (oldVersion < 2) createJournal(db) }
    private fun createJournal(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE import_journal (source_key TEXT PRIMARY KEY, uri TEXT NOT NULL, state TEXT NOT NULL, expected INTEGER NOT NULL, checkpoint INTEGER NOT NULL DEFAULT 0, actual INTEGER NOT NULL DEFAULT 0)")
    }
    val legacyCandidates: Set<String> by lazy {
        readableDatabase.query("imports", arrayOf("source_key"), null, null, null, null, null).use { c ->
            buildSet { while (c.moveToNext()) add(c.getString(0)) }
        }
    }
    fun find(key: String): String? = readableDatabase.query("imports", arrayOf("uri"), "source_key=?", arrayOf(key), null, null, null)
        .use { if (it.moveToFirst()) it.getString(0) else null }
    fun remove(key: String) { writableDatabase.delete("imports", "source_key=?", arrayOf(key)) }
    fun put(key: String, uri: String) {
        check(writableDatabase.insertWithOnConflict("imports", null, ContentValues().apply {
            put("source_key", key); put("uri", uri); put("saved_at", System.currentTimeMillis())
        }, SQLiteDatabase.CONFLICT_REPLACE) != -1L) { "无法保存下载记录" }
    }
    fun records(): List<ImportRecord> = readRecords(null, null)
    private fun readRecords(selection: String?, args: Array<String>?): List<ImportRecord> =
        readableDatabase.query("import_journal", null, selection, args, null, null, null).use { c ->
        fun str(name: String) = c.getString(c.getColumnIndexOrThrow(name))
        fun num(name: String) = c.getLong(c.getColumnIndexOrThrow(name))
        buildList { while (c.moveToNext()) add(ImportRecord(str("source_key"), str("uri"), str("state"), num("expected"), num("checkpoint"), num("actual"))) }
    }
    fun record(key: String): ImportRecord? = readRecords("source_key=?", arrayOf(key)).firstOrNull()
    fun start(key: String, uri: String, expected: Long) {
        check(writableDatabase.insertOrThrow("import_journal", null, ContentValues().apply {
            put("source_key", key); put("uri", uri); put("state", "COPYING"); put("expected", expected)
        }) != -1L)
    }
    fun checkpoint(key: String, bytes: Long) {
        check(writableDatabase.update("import_journal", ContentValues().apply { put("checkpoint", bytes) },
            "source_key=? AND state='COPYING' AND expected>=? AND checkpoint<=?", arrayOf(key, bytes.toString(), bytes.toString())) == 1)
    }
    fun prepare(key: String, actual: Long) {
        check(actual > 0)
        check(writableDatabase.update("import_journal", ContentValues().apply { put("state", "PREPARED"); put("actual", actual) },
            "source_key=? AND (expected<=0 OR expected=?)", arrayOf(key, actual.toString())) == 1)
    }
    fun discard(key: String) { writableDatabase.delete("import_journal", "source_key=?", arrayOf(key)) }
    fun finish(key: String, uri: String) {
        val db = writableDatabase
        db.transaction { put(key, uri); discard(key) }
    }
}
