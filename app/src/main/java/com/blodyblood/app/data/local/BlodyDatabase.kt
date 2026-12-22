package com.blodyblood.app.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.blodyblood.app.data.model.FamilyMember
import com.blodyblood.app.data.model.GlucoseRecord
import com.blodyblood.app.data.model.Reminder

@Database(
    entities = [GlucoseRecord::class, Reminder::class, FamilyMember::class],
    version = 4,
    exportSchema = false,
)
abstract class BlodyDatabase : RoomDatabase() {
    abstract fun glucoseRecordDao(): GlucoseRecordDao
    abstract fun reminderDao(): ReminderDao
    abstract fun familyMemberDao(): FamilyMemberDao

    companion object {
        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE glucose_records ADD COLUMN meal_tag TEXT")
            }
        }

        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE reminders ADD COLUMN medicine_name TEXT")
                db.execSQL("ALTER TABLE reminders ADD COLUMN period TEXT")
            }
        }

        val MIGRATION_2_3: Migration = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                val now = System.currentTimeMillis()
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `family_members` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `name` TEXT NOT NULL,
                        `avatar_color_index` INTEGER NOT NULL,
                        `created_at` INTEGER NOT NULL,
                        `updated_at` INTEGER NOT NULL
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_family_members_name` ON `family_members` (`name`)",
                )
                db.execSQL(
                    "INSERT OR IGNORE INTO `family_members` (`id`, `name`, `avatar_color_index`, `created_at`, `updated_at`) VALUES (1, '我', 0, $now, $now)",
                )
                db.execSQL(
                    "ALTER TABLE `glucose_records` ADD COLUMN `member_id` INTEGER NOT NULL DEFAULT 1",
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_glucose_records_member_id_measured_at` ON `glucose_records` (`member_id`, `measured_at`)",
                )
                db.execSQL(
                    "ALTER TABLE `reminders` ADD COLUMN `member_id` INTEGER NOT NULL DEFAULT 1",
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_reminders_member_id_enabled` ON `reminders` (`member_id`, `enabled`)",
                )
            }
        }
    }
}
