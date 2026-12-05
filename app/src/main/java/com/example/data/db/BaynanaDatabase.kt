package com.example.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        ChatMessageEntity::class,
        LoveLetterEntity::class,
        MemoryPhotoEntity::class,
        SharedNoteEntity::class,
        CalendarItemEntity::class,
        ActivityNotificationEntity::class,
        PendingSyncEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class BaynanaDatabase : RoomDatabase() {
    abstract fun chatDao(): ChatDao
    abstract fun loveLetterDao(): LoveLetterDao
    abstract fun memoryPhotoDao(): MemoryPhotoDao
    abstract fun sharedNoteDao(): SharedNoteDao
    abstract fun calendarDao(): CalendarDao
    abstract fun notificationDao(): NotificationDao
    abstract fun pendingSyncDao(): PendingSyncDao

    companion object {
        @Volatile
        private var INSTANCE: BaynanaDatabase? = null

        fun getInstance(context: Context): BaynanaDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    BaynanaDatabase::class.java,
                    "baynana_couple.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
