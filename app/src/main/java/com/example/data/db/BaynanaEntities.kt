package com.example.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "chat_messages")
data class ChatMessageEntity(
    @PrimaryKey val id: String,
    val senderId: String,
    val msgType: String,
    val text: String,
    val stickerId: String? = null,
    val localFilePath: String? = null,
    val mediaName: String? = null,
    val mediaItemsJson: String? = null,
    val replyToId: String? = null,
    val status: String = "PENDING",
    val recalled: Boolean = false,
    val isFavorite: Boolean = false,
    val isEdited: Boolean = false,
    val editedAt: Long = 0L,
    val epochDay: Long,
    val createdAt: Long
)

@Entity(tableName = "love_letters")
data class LoveLetterEntity(
    @PrimaryKey val id: String,
    val senderId: String,
    val senderName: String,
    val title: String,
    val body: String,
    val stationeryId: String,
    val musicTrackId: String,
    val deliverAt: Long,
    val isOpened: Boolean = false,
    val createdAt: Long
)

@Entity(tableName = "memory_photos")
data class MemoryPhotoEntity(
    @PrimaryKey val id: String,
    val storyDateEpochDay: Long,
    val albumName: String,
    val caption: String,
    val localImagePath: String,
    val isGifSelfie: Boolean = false,
    val isFavorite: Boolean = false,
    val addedBy: String = "ME",
    val createdAt: Long,
    val updatedAt: Long
)

@Entity(tableName = "shared_notes")
data class SharedNoteEntity(
    @PrimaryKey val id: String,
    val title: String,
    val content: String,
    val mode: String,
    val authorId: String,
    val displayEpochDay: Long,
    val isDraft: Boolean = false,
    val isFavorite: Boolean = false,
    val updatedAt: Long
)

@Entity(tableName = "custom_albums")
data class AlbumEntity(
    @PrimaryKey val id: String,
    val name: String,
    val coverPath: String? = null,
    val updatedAt: Long
)

@Entity(tableName = "calendar_items")
data class CalendarItemEntity(
    @PrimaryKey val id: String,
    val kind: String,
    val title: String,
    val notes: String,
    val epochDay: Long,
    val timeMinutes: Int = 540,
    val countFromDayOne: Boolean = true,
    val repeatAnnually: Boolean = false,
    val showOnHome: Boolean = false,
    val colorTag: String = "rose",
    val alertMinutes: Int = -1,
    val createdAt: Long = 0L,
    val updatedAt: Long
)

@Entity(tableName = "activity_notifications")
data class ActivityNotificationEntity(
    @PrimaryKey val id: String,
    val kind: String,
    val titleAr: String,
    val titleEn: String,
    val bodyAr: String,
    val bodyEn: String,
    val isRead: Boolean = false,
    val createdAt: Long
)

@Entity(tableName = "pending_sync_queue")
data class PendingSyncEntity(
    @PrimaryKey val id: String,
    val action: String,
    val itemId: String,
    val jsonBody: String,
    val createdAt: Long
)
