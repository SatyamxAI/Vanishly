package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        VaultEntity::class,
        DocFolderEntity::class,
        OrganizedDocEntity::class
    ],
    version = 3,
    exportSchema = false
)
abstract class WACleanDatabase : RoomDatabase() {
    abstract fun vaultDao(): VaultDao
    abstract fun docOrganizerDao(): DocOrganizerDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `doc_folders` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `name` TEXT NOT NULL,
                        `parentId` INTEGER,
                        `createdAtMillis` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_doc_folders_parentId` ON `doc_folders` (`parentId`)"
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `organized_docs` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `displayName` TEXT NOT NULL,
                        `storedFileName` TEXT NOT NULL,
                        `mimeType` TEXT NOT NULL,
                        `docType` TEXT NOT NULL,
                        `sizeBytes` INTEGER NOT NULL,
                        `folderId` INTEGER,
                        `isFavourite` INTEGER NOT NULL,
                        `importedAtMillis` INTEGER NOT NULL,
                        `updatedAtMillis` INTEGER NOT NULL,
                        `sourceLabel` TEXT NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_organized_docs_folderId` ON `organized_docs` (`folderId`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_organized_docs_importedAtMillis` ON `organized_docs` (`importedAtMillis`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_organized_docs_displayName` ON `organized_docs` (`displayName`)"
                )
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `organized_docs` ADD COLUMN `storageUri` TEXT")
                db.execSQL("ALTER TABLE `organized_docs` ADD COLUMN `relativePath` TEXT NOT NULL DEFAULT ''")
            }
        }

        @Volatile
        private var instance: WACleanDatabase? = null

        fun getInstance(context: Context): WACleanDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    WACleanDatabase::class.java,
                    "waclean_vault.db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                    .build()
                    .also { instance = it }
            }
        }
    }
}
