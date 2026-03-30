package com.praisetechzw.meterprobe.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(entities = [PacketLogEntity::class, SessionEntity::class, FavoriteProtocolEntity::class], version = 6, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun packetLogDao(): PacketLogDao
    abstract fun sessionDao(): SessionDao
    abstract fun favoriteProtocolDao(): FavoriteProtocolDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "meter_probe_database"
                )
                    .addMigrations(MIGRATION_1_2)
                    .fallbackToDestructiveMigration()
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}

private val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(database: SupportSQLiteDatabase) {
        // packet_logs: add nullable columns required for evidence recorder.
        database.execSQL("ALTER TABLE packet_logs ADD COLUMN sessionId INTEGER")
        database.execSQL("ALTER TABLE packet_logs ADD COLUMN deviceIdentifier TEXT")
        database.execSQL("ALTER TABLE packet_logs ADD COLUMN eventType TEXT NOT NULL DEFAULT 'LEGACY'")
        database.execSQL("ALTER TABLE packet_logs ADD COLUMN descriptorUuid TEXT")
        database.execSQL("ALTER TABLE packet_logs ADD COLUMN payloadSize INTEGER")
        database.execSQL("ALTER TABLE packet_logs ADD COLUMN writeType INTEGER")
        database.execSQL("ALTER TABLE packet_logs ADD COLUMN mtuAtTime INTEGER")
        database.execSQL("ALTER TABLE packet_logs ADD COLUMN errorMessage TEXT")

        // sessions: add nullable columns required for session management.
        database.execSQL("ALTER TABLE sessions ADD COLUMN sessionName TEXT")
        database.execSQL("ALTER TABLE sessions ADD COLUMN tags TEXT")
        database.execSQL("ALTER TABLE sessions ADD COLUMN appVersion TEXT")
        database.execSQL("ALTER TABLE sessions ADD COLUMN androidVersion TEXT")
        database.execSQL("ALTER TABLE sessions ADD COLUMN mtuAtConnect INTEGER")
    }
}
