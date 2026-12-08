package com.liuzh.z8transfer.storage

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import androidx.core.database.sqlite.transaction
import com.liuzh.z8transfer.core.hasReliableIdentity
import com.liuzh.z8transfer.core.CameraPhoto
import com.liuzh.z8transfer.core.OutcomeStatus
import com.liuzh.z8transfer.core.TransferOutcome

/** Persist identities, never session-local handles. Rebind only against a freshly scanned list. */
internal class DownloadQueue(context: Context) : SQLiteOpenHelper(context, "download-queue.db", null, 1) {
    override fun onConfigure(db: SQLiteDatabase) { db.execSQL("PRAGMA synchronous=FULL") }
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE tasks (source_key TEXT PRIMARY KEY, name TEXT NOT NULL, queued_at INTEGER NOT NULL)")
    }
    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
    fun count(): Int = readableDatabase.rawQuery("SELECT COUNT(*) FROM tasks", null).use { it.moveToFirst(); it.getInt(0) }
    fun enqueue(photos: List<CameraPhoto>) {
        val db = writableDatabase
        db.transaction {
            photos.distinctBy { it.importKey }.forEach { photo ->
                check(db.insertWithOnConflict("tasks", null, ContentValues().apply {
                    put("source_key", photo.importKey); put("name", photo.name); put("queued_at", System.currentTimeMillis())
                }, SQLiteDatabase.CONFLICT_IGNORE) != -1L || contains(photo.importKey))
            }
        }
    }
    private fun contains(key: String): Boolean = readableDatabase.rawQuery("SELECT 1 FROM tasks WHERE source_key=?", arrayOf(key)).use { it.moveToFirst() }
    fun match(current: List<CameraPhoto>): List<CameraPhoto> {
        val keys = readableDatabase.query("tasks", arrayOf("source_key"), null, null, null, null, "queued_at, rowid").use { c ->
            buildList { while (c.moveToNext()) add(c.getString(0)) }
        }
        val byIdentity = current.filter { it.hasReliableIdentity }.associateBy { it.importKey }
        return keys.mapNotNull(byIdentity::get)
    }
    fun complete(outcomes: List<TransferOutcome>) {
        val db = writableDatabase
        db.transaction {
            outcomes.filter { it.status != OutcomeStatus.FAILED }.forEach {
                db.delete("tasks", "source_key=?", arrayOf(it.photo.importKey))
            }
        }
    }
}
