package com.vistahive.calendarpoc

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

/** Persists source/output event IDs so a calendar change is handled only once. */
class ProcessedEventStore(context: Context) : SQLiteOpenHelper(
    context.applicationContext,
    DATABASE_NAME,
    null,
    DATABASE_VERSION
), EventTracker {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE tracked_events (event_id INTEGER PRIMARY KEY, tracked_at INTEGER NOT NULL)"
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // No schema upgrades are needed for this first POC version.
    }

    override fun isTracked(eventId: Long): Boolean {
        readableDatabase.rawQuery(
            "SELECT 1 FROM tracked_events WHERE event_id = ? LIMIT 1",
            arrayOf(eventId.toString())
        ).use { cursor -> return cursor.moveToFirst() }
    }

    override fun markTracked(eventId: Long) {
        val values = ContentValues().apply {
            put("event_id", eventId)
            put("tracked_at", System.currentTimeMillis())
        }
        writableDatabase.insertWithOnConflict(
            "tracked_events",
            null,
            values,
            SQLiteDatabase.CONFLICT_REPLACE
        )
    }

    fun markManyTracked(eventIds: Iterable<Long>) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            val now = System.currentTimeMillis()
            eventIds.forEach { id ->
                val values = ContentValues().apply {
                    put("event_id", id)
                    put("tracked_at", now)
                }
                db.insertWithOnConflict(
                    "tracked_events",
                    null,
                    values,
                    SQLiteDatabase.CONFLICT_IGNORE
                )
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    companion object {
        private const val DATABASE_NAME = "calendar_poc_tracker.db"
        private const val DATABASE_VERSION = 1
    }
}
