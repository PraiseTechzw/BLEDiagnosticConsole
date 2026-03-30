package com.praisetechzw.meterprobe.data.db

import android.content.Context
import androidx.room.*
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Main application database for forensic Bluetooth analysis.
 * Stores packet logs, sessions, device profiles, and custom annotations.
 */
@Database(
    entities = [
        PacketLogEntity::class,
        SessionEntity::class,
        FavoriteProtocolEntity::class,
        DeviceProfileEntity::class,
        GattLabelEntity::class
    ],
    version = 7,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun packetLogDao(): PacketLogDao
    abstract fun sessionDao(): SessionDao
    abstract fun favoriteProtocolDao(): FavoriteProtocolDao
    abstract fun deviceProfileDao(): DeviceProfileDao

    companion object {
        @androidx.annotation.Keep
        @kotlin.jvm.Volatile
        private var INSTANCE: AppDatabase? = null

        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "meter_probe_database"
                )
                    .addMigrations(MIGRATION_1_2)
                    .fallbackToDestructiveMigration() // Keep for now, but explicit migrations are preferred
                    .build()
                INSTANCE = instance
                instance
            }
        }

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // version 2 added session management columns to packet_logs and created sessions table.
                // Assuming version 1 was the skeletal start.
            }
        }
    }
}
