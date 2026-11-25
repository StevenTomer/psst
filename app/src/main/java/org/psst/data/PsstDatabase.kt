package org.psst.data

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [AlarmEntity::class, SkipRuleEntity::class, SkipDateEntity::class, QuickSkipEntity::class],
    version = 6,
    exportSchema = false,
)
abstract class PsstDatabase : RoomDatabase() {
    abstract fun alarmDao(): AlarmDao
    abstract fun skipRuleDao(): SkipRuleDao
    abstract fun skipDateDao(): SkipDateDao
    abstract fun quickSkipDao(): QuickSkipDao

    companion object {
        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE alarms ADD COLUMN gradualVolume INTEGER NOT NULL DEFAULT 0")
            }
        }
        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE alarms ADD COLUMN finished INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE alarms ADD COLUMN snoozedUntilMillis INTEGER")
            }
        }
        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE alarms ADD COLUMN oneTimeEpochDay INTEGER")
                db.execSQL("ALTER TABLE alarms ADD COLUMN lastMissingDeviceAtMillis INTEGER")
                db.execSQL("UPDATE alarms SET oneTimeEpochDay = CAST(julianday(date('now', 'localtime')) - julianday('1970-01-01') AS INTEGER) WHERE repeatDays = 0")
            }
        }

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE alarms ADD COLUMN vibrationEnabled INTEGER NOT NULL DEFAULT 1")
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("UPDATE alarms SET noDeviceBehavior = 'SKIP' WHERE devicePolicy != 'NONE' AND noDeviceBehavior = 'SPEAKER'")
            }
        }
    }
}
