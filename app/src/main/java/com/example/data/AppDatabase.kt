package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        RemoteDeviceEntity::class,
        RemoteButtonEntity::class,
        IrdbEntryEntity::class,
        MacroEntity::class,
        MacroStepEntity::class
    ],
    version = 4,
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

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `irdb_entries` ADD COLUMN `source` TEXT NOT NULL DEFAULT 'FLIPPER'")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_irdb_entries_source` ON `irdb_entries` (`source`)")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `macros` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `name` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `macro_steps` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `macroId` INTEGER NOT NULL,
                        `buttonId` INTEGER NOT NULL,
                        `remoteName` TEXT NOT NULL,
                        `buttonLabel` TEXT NOT NULL,
                        `delayAfterMs` INTEGER NOT NULL,
                        `stepOrder` INTEGER NOT NULL,
                        FOREIGN KEY(`macroId`) REFERENCES `macros`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE,
                        FOREIGN KEY(`buttonId`) REFERENCES `remote_buttons`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_macro_steps_macroId` ON `macro_steps` (`macroId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_macro_steps_buttonId` ON `macro_steps` (`buttonId`)")
            }
        }

        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `remotes` ADD COLUMN `connectionType` TEXT NOT NULL DEFAULT 'IR'")
                db.execSQL("ALTER TABLE `remotes` ADD COLUMN `hostAddress` TEXT")
                db.execSQL("ALTER TABLE `remotes` ADD COLUMN `port` INTEGER")
                db.execSQL("ALTER TABLE `remotes` ADD COLUMN `wifiBrand` TEXT")
                db.execSQL("ALTER TABLE `remotes` ADD COLUMN `pairingToken` TEXT")
                db.execSQL("ALTER TABLE `remotes` ADD COLUMN `bluetoothAddress` TEXT")
                db.execSQL("ALTER TABLE `remotes` ADD COLUMN `macAddress` TEXT")
                db.execSQL("ALTER TABLE `remotes` ADD COLUMN `roomTag` TEXT NOT NULL DEFAULT 'Living Room'")
                db.execSQL("ALTER TABLE `remote_buttons` ADD COLUMN `connectionType` TEXT NOT NULL DEFAULT 'IR'")
                db.execSQL("ALTER TABLE `remote_buttons` ADD COLUMN `commandKey` TEXT")
                db.execSQL("ALTER TABLE `remote_buttons` ADD COLUMN `isPinned` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `remote_buttons` ADD COLUMN `customColorHex` TEXT")
            }
        }

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "pulse_ir_database.db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
