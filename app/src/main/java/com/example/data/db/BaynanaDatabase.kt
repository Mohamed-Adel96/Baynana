package com.example.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        ChatMessageEntity::class,
        LoveLetterEntity::class,
        MemoryPhotoEntity::class,
        SharedNoteEntity::class,
        AlbumEntity::class,
        CalendarItemEntity::class,
        ActivityNotificationEntity::class,
        PendingSyncEntity::class
    ],
    version = 6,
    exportSchema = false
)
abstract class BaynanaDatabase : RoomDatabase() {
    abstract fun chatDao(): ChatDao
    abstract fun loveLetterDao(): LoveLetterDao
    abstract fun memoryPhotoDao(): MemoryPhotoDao
    abstract fun sharedNoteDao(): SharedNoteDao
    abstract fun albumDao(): AlbumDao
    abstract fun calendarDao(): CalendarDao
    abstract fun notificationDao(): NotificationDao
    abstract fun pendingSyncDao(): PendingSyncDao

    companion object {
        private fun hasColumn(db: SupportSQLiteDatabase, table: String, column: String): Boolean {
            return runCatching {
                db.query("PRAGMA table_info($table)").use { cursor ->
                    val nameIdx = cursor.getColumnIndex("name")
                    while (cursor.moveToNext()) {
                        if (nameIdx >= 0 && cursor.getString(nameIdx).equals(column, ignoreCase = true)) {
                            return true
                        }
                    }
                    false
                }
            }.getOrDefault(false)
        }

        private fun ensureSchemaIntegrityColumns(db: SupportSQLiteDatabase) {
            if (!hasColumn(db, "shared_notes", "isFavorite")) {
                db.execSQL("ALTER TABLE shared_notes ADD COLUMN isFavorite INTEGER NOT NULL DEFAULT 0")
            }
            if (!hasColumn(db, "shared_notes", "isDraft")) {
                db.execSQL("ALTER TABLE shared_notes ADD COLUMN isDraft INTEGER NOT NULL DEFAULT 0")
            }
            if (!hasColumn(db, "calendar_items", "alertMinutes")) {
                db.execSQL("ALTER TABLE calendar_items ADD COLUMN alertMinutes INTEGER NOT NULL DEFAULT -1")
            }
            if (!hasColumn(db, "memory_photos", "isGifSelfie")) {
                db.execSQL("ALTER TABLE memory_photos ADD COLUMN isGifSelfie INTEGER NOT NULL DEFAULT 0")
            }
            if (!hasColumn(db, "memory_photos", "isFavorite")) {
                db.execSQL("ALTER TABLE memory_photos ADD COLUMN isFavorite INTEGER NOT NULL DEFAULT 0")
            }
            if (!hasColumn(db, "memory_photos", "addedBy")) {
                db.execSQL("ALTER TABLE memory_photos ADD COLUMN addedBy TEXT NOT NULL DEFAULT 'ME'")
            }
            if (!hasColumn(db, "chat_messages", "isEdited")) {
                db.execSQL("ALTER TABLE chat_messages ADD COLUMN isEdited INTEGER NOT NULL DEFAULT 0")
            }
            if (!hasColumn(db, "chat_messages", "editedAt")) {
                db.execSQL("ALTER TABLE chat_messages ADD COLUMN editedAt INTEGER NOT NULL DEFAULT 0")
            }
            if (!hasColumn(db, "chat_messages", "mediaItemsJson")) {
                db.execSQL("ALTER TABLE chat_messages ADD COLUMN mediaItemsJson TEXT")
            }
            if (!hasColumn(db, "calendar_items", "createdAt")) {
                db.execSQL("ALTER TABLE calendar_items ADD COLUMN createdAt INTEGER NOT NULL DEFAULT 0")
            }
            db.execSQL("CREATE TABLE IF NOT EXISTS custom_albums (id TEXT NOT NULL PRIMARY KEY, name TEXT NOT NULL, coverPath TEXT, updatedAt INTEGER NOT NULL)")
        }

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                ensureSchemaIntegrityColumns(db)
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                ensureSchemaIntegrityColumns(db)
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                ensureSchemaIntegrityColumns(db)
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                ensureSchemaIntegrityColumns(db)
            }
        }

        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                ensureSchemaIntegrityColumns(db)
            }
        }

        @Volatile
        private var INSTANCE: BaynanaDatabase? = null

        fun getInstance(context: Context): BaynanaDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    BaynanaDatabase::class.java,
                    "baynana_couple.db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6)
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
