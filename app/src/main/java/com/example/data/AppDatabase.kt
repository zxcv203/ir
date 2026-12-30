package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [RemoteDeviceEntity::class, RemoteButtonEntity::class, IrdbEntryEntity::class],
    version = 2,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun remoteDao(): RemoteDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `irdb_entries` (
                        `path` TEXT NOT NULL,
                        `category` TEXT NOT NULL,
                        `brand` TEXT NOT NULL,
                        `modelName` TEXT NOT NULL,
                        `deviceType` TEXT NOT NULL,
                        `isDownloaded` INTEGER NOT NULL DEFAULT 0,
                        `savedRemoteId` INTEGER,
                        `buttonCount` INTEGER NOT NULL DEFAULT 0,
                        PRIMARY KEY(`path`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_irdb_entries_category` ON `irdb_entries` (`category`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_irdb_entries_brand` ON `irdb_entries` (`brand`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_irdb_entries_isDownloaded` ON `irdb_entries` (`isDownloaded`)")
            }
        }

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "pulse_ir_database.db"
                )
                    .addMigrations(MIGRATION_1_2)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
