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
    version = 2,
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
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE shared_notes ADD COLUMN isFavorite INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE calendar_items ADD COLUMN alertMinutes INTEGER NOT NULL DEFAULT -1")
                db.execSQL("CREATE TABLE IF NOT EXISTS custom_albums (id TEXT NOT NULL PRIMARY KEY, name TEXT NOT NULL, coverPath TEXT, updatedAt INTEGER NOT NULL)")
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
                    .addMigrations(MIGRATION_1_2)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
