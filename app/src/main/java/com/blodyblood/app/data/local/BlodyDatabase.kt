package com.blodyblood.app.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.blodyblood.app.data.model.GlucoseRecord
import com.blodyblood.app.data.model.Reminder

@Database(
    entities = [GlucoseRecord::class, Reminder::class],
    version = 2,
    exportSchema = false,
)
abstract class BlodyDatabase : RoomDatabase() {
    abstract fun glucoseRecordDao(): GlucoseRecordDao
    abstract fun reminderDao(): ReminderDao

    companion object {
        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE reminders ADD COLUMN medicine_name TEXT")
                db.execSQL("ALTER TABLE reminders ADD COLUMN period TEXT")
            }
        }
    }
}
