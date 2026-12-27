package com.example.data.db

import android.content.Context
import android.os.Build
import android.util.Log
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import net.zetetic.database.sqlcipher.SQLiteDatabase as CipherSQLiteDatabase
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory
import java.io.File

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
        private const val TAG = "BaynanaDatabase"
        private const val DB_NAME = "baynana_couple.db"
        private val SQLITE_PLAINTEXT_HEADER = "SQLite format 3\u0000".toByteArray(Charsets.US_ASCII)

        @Volatile
        var isEncryptedAtRest: Boolean = false
            private set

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

        private fun isPlaintextSqliteFile(file: File): Boolean {
            if (!file.exists() || file.length() < SQLITE_PLAINTEXT_HEADER.size) return false
            return runCatching {
                val buf = ByteArray(SQLITE_PLAINTEXT_HEADER.size)
                file.inputStream().use { inp ->
                    val read = inp.read(buf)
                    read == buf.size && buf.contentEquals(SQLITE_PLAINTEXT_HEADER)
                }
            }.getOrDefault(false)
        }

        private fun loadSqlCipherNative(): Boolean {
            if (Build.FINGERPRINT.equals("robolectric", ignoreCase = true)) return false
            return runCatching {
                System.loadLibrary("sqlcipher")
                true
            }.onFailure { err ->
                Log.w(TAG, "SQLCipher native library unavailable in this runtime: ${err.message}")
            }.getOrDefault(false)
        }

        private fun migratePlaintextDbToSqlCipherIfNeeded(context: Context, dbKey: ByteArray): Boolean {
            val dbFile = context.getDatabasePath(DB_NAME)
            if (!isPlaintextSqliteFile(dbFile)) return true
            val tempEncrypted = File(dbFile.parentFile, "$DB_NAME.enc.tmp")
            if (tempEncrypted.exists()) tempEncrypted.delete()
            val hexKey = dbKey.joinToString("") { "%02x".format(it) }
            val safePath = tempEncrypted.absolutePath.replace("'", "''")
            return runCatching {
                val plainDb = CipherSQLiteDatabase.openDatabase(
                    dbFile.absolutePath,
                    ByteArray(0),
                    null,
                    CipherSQLiteDatabase.OPEN_READWRITE,
                    null,
                    null
                )
                try {
                    val userVersion = plainDb.version
                    plainDb.rawExecSQL("ATTACH DATABASE '$safePath' AS encrypted KEY \"x'$hexKey'\"")
                    plainDb.rawExecSQL("SELECT sqlcipher_export('encrypted')")
                    plainDb.rawExecSQL("PRAGMA encrypted.user_version = $userVersion")
                    plainDb.rawExecSQL("DETACH DATABASE encrypted")
                } finally {
                    plainDb.close()
                }
                if (!tempEncrypted.exists() || isPlaintextSqliteFile(tempEncrypted)) {
                    tempEncrypted.delete()
                    error("Encrypted export verification failed")
                }
                // Remove old WAL/SHM/journal sidecar files before swapping
                listOf("-wal", "-shm", "-journal").forEach { suffix ->
                    val sidecar = File(dbFile.parentFile, "$DB_NAME$suffix")
                    if (sidecar.exists()) sidecar.delete()
                }
                val backupPlain = File(dbFile.parentFile, "$DB_NAME.plain.bak")
                if (backupPlain.exists()) backupPlain.delete()
                check(dbFile.renameTo(backupPlain)) { "Failed to stage legacy plaintext DB" }
                if (!tempEncrypted.renameTo(dbFile)) {
                    backupPlain.renameTo(dbFile)
                    error("Failed to install encrypted DB")
                }
                backupPlain.delete()
                true
            }.onFailure { err ->
                tempEncrypted.delete()
                Log.e(TAG, "Plaintext -> SQLCipher migration failed: ${err.message}", err)
            }.getOrDefault(false)
        }

        @Volatile
        private var INSTANCE: BaynanaDatabase? = null

        fun getInstance(context: Context, dbKey: ByteArray? = null): BaynanaDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: run {
                    val appCtx = context.applicationContext
                    val builder = Room.databaseBuilder(
                        appCtx,
                        BaynanaDatabase::class.java,
                        DB_NAME
                    )
                        .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6)
                        .fallbackToDestructiveMigration(dropAllTables = true)

                    if (dbKey != null && dbKey.size == 32 && loadSqlCipherNative()) {
                        val ready = migratePlaintextDbToSqlCipherIfNeeded(appCtx, dbKey)
                        if (ready) {
                            builder.openHelperFactory(SupportOpenHelperFactory(dbKey.copyOf()))
                            isEncryptedAtRest = true
                        }
                    }
                    builder.build().also { INSTANCE = it }
                }
            }
        }
    }
}
