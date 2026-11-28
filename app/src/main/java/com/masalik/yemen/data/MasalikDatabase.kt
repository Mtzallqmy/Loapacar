package com.masalik.yemen.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        PlayerProfileEntity::class,
        GarageVehicleEntity::class,
        MissionRecordEntity::class,
        SettingsHudEntity::class,
        RadioPreferenceEntity::class,
        DrivingTripLogEntity::class
    ],
    version = 4,
    exportSchema = true
)
abstract class MasalikDatabase : RoomDatabase() {
    abstract fun masalikDao(): MasalikDao

    companion object {
        const val DB_NAME = "masalik_room_db"

        @Volatile
        private var INSTANCE: MasalikDatabase? = null

        fun getInstance(context: Context): MasalikDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    MasalikDatabase::class.java,
                    DB_NAME
                ).addMigrations(object : androidx.room.migration.Migration(2, 3) {
                    override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                        db.execSQL("ALTER TABLE player_profile ADD COLUMN missionRunJson TEXT")
                    }
                }, object : androidx.room.migration.Migration(3, 4) {
                    override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                        db.execSQL("ALTER TABLE player_profile ADD COLUMN playerLateralM REAL NOT NULL DEFAULT 2.85")
                        db.execSQL("ALTER TABLE player_profile ADD COLUMN playerHeadingOffsetRad REAL NOT NULL DEFAULT 0.0")
                    }
                }).build().also { INSTANCE = it }
            }
        }
    }
}
