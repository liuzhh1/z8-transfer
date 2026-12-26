package com.liuzh.z8transfer.scoring

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

/** Open and call only from the scoring worker. No photo pixels or file paths are persisted. */
class PhotoScoreStore(context: Context, private val modelVersion: String, databaseName: String = "photo-scores.db") : AutoCloseable {
    private val helper = object : SQLiteOpenHelper(context, databaseName, null, 1) {
        override fun onCreate(db: SQLiteDatabase) {
            db.execSQL("CREATE TABLE scores (identity TEXT PRIMARY KEY, model TEXT NOT NULL, aesthetic REAL NOT NULL, deviation REAL NOT NULL, dark REAL NOT NULL, bright REAL NOT NULL, detail REAL NOT NULL, source TEXT NOT NULL, width INTEGER NOT NULL, height INTEGER NOT NULL, inference REAL NOT NULL, preparation REAL NOT NULL, evaluated INTEGER NOT NULL)")
            db.execSQL("CREATE INDEX score_age ON scores(evaluated)")
        }
        override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
    }

    fun read(identities: Collection<String>): Map<String, PhotoScore> {
        if (identities.isEmpty()) return emptyMap()
        val result = HashMap<String, PhotoScore>()
        val db = helper.readableDatabase
        identities.distinct().chunked(400).forEach { chunk ->
            val placeholders = chunk.joinToString(",") { "?" }
            db.rawQuery("SELECT * FROM scores WHERE model=? AND identity IN ($placeholders)",
                (listOf(modelVersion) + chunk).toTypedArray()).use { cursor ->
                while (cursor.moveToNext()) {
                    val value = PhotoScore(cursor.getFloat(2), cursor.getFloat(3), cursor.getFloat(4),
                        cursor.getFloat(5), cursor.getFloat(6), ScoreSource.valueOf(cursor.getString(7)),
                        cursor.getInt(8), cursor.getInt(9), cursor.getFloat(10), cursor.getFloat(11), cursor.getLong(12))
                    if (value.aesthetic.isFinite() && value.aesthetic in 1f..10f) result[cursor.getString(0)] = value
                }
            }
        }
        return result
    }

    fun write(batch: Map<String, PhotoScore>) {
        if (batch.isEmpty()) return
        val db = helper.writableDatabase
        db.beginTransaction()
        try {
            batch.forEach { (identity, score) ->
                val values = ContentValues(13).apply {
                    put("identity", identity); put("model", modelVersion)
                    put("aesthetic", score.aesthetic); put("deviation", score.deviation)
                    put("dark", score.darkFraction); put("bright", score.brightFraction)
                    put("detail", score.detailVariance); put("source", score.source.name)
                    put("width", score.width); put("height", score.height)
                    put("inference", score.inferenceMs); put("preparation", score.preparationMs)
                    put("evaluated", score.evaluatedAt)
                }
                check(db.insertWithOnConflict("scores", null, values, SQLiteDatabase.CONFLICT_REPLACE) != -1L)
            }
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
    }

    fun prune() {
        helper.writableDatabase.execSQL("DELETE FROM scores WHERE model<>? OR identity IN (SELECT identity FROM scores ORDER BY evaluated DESC LIMIT -1 OFFSET 20000)", arrayOf(modelVersion))
    }

    override fun close() = helper.close()
}
