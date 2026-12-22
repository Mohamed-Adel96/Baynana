package com.example.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ChatDao {
    @Query("SELECT * FROM chat_messages WHERE msgType != 'CALL' ORDER BY createdAt ASC")
    fun observeMessages(): Flow<List<ChatMessageEntity>>

    @Query("SELECT * FROM chat_messages WHERE msgType = 'CALL' ORDER BY createdAt DESC")
    fun observeCallLogs(): Flow<List<ChatMessageEntity>>

    @Query("SELECT * FROM chat_messages ORDER BY createdAt ASC")
    suspend fun getAllMessages(): List<ChatMessageEntity>

    @Query("SELECT * FROM chat_messages WHERE msgType != 'CALL' AND text LIKE '%' || :query || '%' AND recalled = 0 ORDER BY createdAt DESC")
    suspend fun searchMessages(query: String): List<ChatMessageEntity>

    @Query("SELECT * FROM chat_messages WHERE msgType != 'CALL' AND epochDay = :epochDay ORDER BY createdAt ASC")
    suspend fun getMessagesByDate(epochDay: Long): List<ChatMessageEntity>

    @Query("SELECT * FROM chat_messages WHERE msgType != 'CALL' AND isFavorite = 1 AND recalled = 0 ORDER BY createdAt DESC LIMIT 32")
    fun observeFavoriteStickersAndSelfies(): Flow<List<ChatMessageEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(msg: ChatMessageEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAllIgnore(msgs: List<ChatMessageEntity>)

    @Query("SELECT COUNT(*) FROM chat_messages WHERE msgType != 'CALL' AND senderId = 'PARTNER' AND recalled = 0 AND status != 'READ'")
    fun observeUnreadPartnerCount(): Flow<Int>

    @Query("SELECT id FROM chat_messages WHERE senderId = 'PARTNER' AND status != 'READ'")
    suspend fun getUnreadPartnerMessageIds(): List<String>

    @Query("UPDATE chat_messages SET status = 'READ' WHERE senderId = 'PARTNER' AND status != 'READ'")
    suspend fun markAllIncomingAsRead()

    @Query("SELECT status FROM chat_messages WHERE id = :id LIMIT 1")
    suspend fun getStatusById(id: String): String?

    @Query("UPDATE chat_messages SET status = :status WHERE id = :id AND (status != 'READ' OR :status = 'READ')")
    suspend fun updateStatus(id: String, status: String)

    @Query("UPDATE chat_messages SET status = 'READ' WHERE senderId = 'ME' AND status != 'READ'")
    suspend fun markAllSentAsRead()

    @Query("UPDATE chat_messages SET recalled = 1, text = '' WHERE id = :id")
    suspend fun markRecalled(id: String)

    @Query("UPDATE chat_messages SET text = :text, isEdited = 1, editedAt = :editedAt WHERE id = :id")
    suspend fun editMessageText(id: String, text: String, editedAt: Long)

    @Query("UPDATE chat_messages SET isFavorite = :fav WHERE id = :id")
    suspend fun setFavorite(id: String, fav: Boolean)

    @Query("UPDATE chat_messages SET isFavorite = :fav WHERE id IN (:ids)")
    suspend fun setFavoriteByIds(ids: List<String>, fav: Boolean)

    @Query("SELECT * FROM chat_messages WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): ChatMessageEntity?

    @Query("UPDATE chat_messages SET msgType = :msgType, localFilePath = :localFilePath, mediaName = :mediaName, mediaItemsJson = :mediaItemsJson WHERE id = :id")
    suspend fun updateBatchMedia(
        id: String,
        msgType: String,
        localFilePath: String?,
        mediaName: String?,
        mediaItemsJson: String?
    )

    @Query("DELETE FROM chat_messages WHERE id = :id")
    suspend fun deleteLocal(id: String)

    @Query("DELETE FROM chat_messages WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<String>)

    @Query("DELETE FROM chat_messages")
    suspend fun clearAll()
}

@Dao
interface LoveLetterDao {
    @Query("SELECT * FROM love_letters ORDER BY createdAt DESC")
    fun observeLetters(): Flow<List<LoveLetterEntity>>

    @Query("SELECT * FROM love_letters ORDER BY createdAt DESC")
    suspend fun getAllLetters(): List<LoveLetterEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(letter: LoveLetterEntity)

    @Query("UPDATE love_letters SET isOpened = 1 WHERE id = :id")
    suspend fun markOpened(id: String)

    @Query("DELETE FROM love_letters WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM love_letters WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<String>)
}

@Dao
interface MemoryPhotoDao {
    @Query("SELECT * FROM memory_photos ORDER BY storyDateEpochDay DESC, createdAt DESC")
    fun observeMemories(): Flow<List<MemoryPhotoEntity>>

    @Query("SELECT * FROM memory_photos ORDER BY storyDateEpochDay DESC, createdAt DESC")
    suspend fun getAllMemories(): List<MemoryPhotoEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(photo: MemoryPhotoEntity)

    @Query("UPDATE memory_photos SET caption = :caption, albumName = :albumName, storyDateEpochDay = :epochDay, updatedAt = :updatedAt WHERE id = :id")
    suspend fun updateMeta(id: String, caption: String, albumName: String, epochDay: Long, updatedAt: Long)

    @Query("UPDATE memory_photos SET caption = :caption, albumName = :albumName, storyDateEpochDay = :epochDay, localImagePath = :localImagePath, updatedAt = :updatedAt WHERE id = :id")
    suspend fun updateMetaAndImage(id: String, caption: String, albumName: String, epochDay: Long, localImagePath: String, updatedAt: Long)

    @Query("UPDATE memory_photos SET isFavorite = :fav WHERE id = :id")
    suspend fun setFavorite(id: String, fav: Boolean)

    @Query("UPDATE memory_photos SET albumName = :newName, updatedAt = :updatedAt WHERE albumName = :oldName")
    suspend fun updateAlbumNameForMemories(oldName: String, newName: String, updatedAt: Long)

    @Query("UPDATE memory_photos SET albumName = :albumName, updatedAt = :updatedAt WHERE id IN (:ids)")
    suspend fun assignMemoriesToAlbum(ids: List<String>, albumName: String, updatedAt: Long)

    @Query("UPDATE memory_photos SET albumName = :fallbackAlbum, updatedAt = :updatedAt WHERE albumName = :oldAlbum")
    suspend fun moveAlbumMemoriesToFallback(oldAlbum: String, fallbackAlbum: String, updatedAt: Long)

    @Query("DELETE FROM memory_photos WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM memory_photos WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<String>)
}

@Dao
interface AlbumDao {
    @Query("SELECT * FROM custom_albums ORDER BY updatedAt DESC")
    fun observeAlbums(): Flow<List<AlbumEntity>>

    @Query("SELECT * FROM custom_albums ORDER BY updatedAt DESC")
    suspend fun getAllAlbums(): List<AlbumEntity>

    @Query("SELECT * FROM custom_albums WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): AlbumEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(album: AlbumEntity)

    @Query("DELETE FROM custom_albums WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM custom_albums WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<String>)
}

@Dao
interface SharedNoteDao {
    @Query("SELECT * FROM shared_notes ORDER BY isDraft DESC, isFavorite DESC, updatedAt DESC")
    fun observeNotes(): Flow<List<SharedNoteEntity>>

    @Query("SELECT * FROM shared_notes ORDER BY updatedAt DESC")
    suspend fun getAllNotes(): List<SharedNoteEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(note: SharedNoteEntity)

    @Query("UPDATE shared_notes SET isFavorite = :fav WHERE id = :id")
    suspend fun setFavorite(id: String, fav: Boolean)

    @Query("DELETE FROM shared_notes WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM shared_notes WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<String>)
}

@Dao
interface CalendarDao {
    @Query("SELECT * FROM calendar_items ORDER BY epochDay ASC, timeMinutes ASC")
    fun observeAll(): Flow<List<CalendarItemEntity>>

    @Query("SELECT * FROM calendar_items ORDER BY epochDay ASC")
    suspend fun getAllItems(): List<CalendarItemEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: CalendarItemEntity)

    @Query("UPDATE calendar_items SET showOnHome = 0 WHERE kind = 'SPECIAL_DAY'")
    suspend fun clearHomePins()

    @Query("DELETE FROM calendar_items WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface NotificationDao {
    @Query("SELECT * FROM activity_notifications ORDER BY createdAt DESC LIMIT 50")
    fun observeNotifications(): Flow<List<ActivityNotificationEntity>>

    @Query("SELECT * FROM activity_notifications ORDER BY createdAt DESC")
    suspend fun getAllNotifications(): List<ActivityNotificationEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: ActivityNotificationEntity)

    @Query("UPDATE activity_notifications SET isRead = 1")
    suspend fun markAllRead()

    @Query("DELETE FROM activity_notifications WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM activity_notifications WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<String>)

    @Query("DELETE FROM activity_notifications")
    suspend fun clearAll()
}

@Dao
interface PendingSyncDao {
    @Query("SELECT * FROM pending_sync_queue ORDER BY createdAt ASC")
    suspend fun getPending(): List<PendingSyncEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun enqueue(item: PendingSyncEntity)

    @Query("DELETE FROM pending_sync_queue WHERE id = :id")
    suspend fun remove(id: String)

    @Query("DELETE FROM pending_sync_queue")
    suspend fun clearAll()
}
