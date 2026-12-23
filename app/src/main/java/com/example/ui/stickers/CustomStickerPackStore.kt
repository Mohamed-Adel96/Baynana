package com.example.ui.stickers

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.util.Locale
import java.util.UUID
import java.util.zip.ZipInputStream

data class CustomStickerItem(
    val id: String,
    val filePath: String,
    val label: String,
    val isAnimated: Boolean
)

data class CustomStickerPack(
    val id: String,
    val name: String,
    val badgeEmoji: String,
    val createdAt: Long,
    val stickers: List<CustomStickerItem>
)

/**
 * Local WhatsApp-style custom sticker pack manager.
 * Supports creating packs from image/GIF/WebP files (via zero-permission Photo Picker or browser upload)
 * and importing `.zip` / `.wastickers` archives with strict ZipSlip and size limits.
 */
object CustomStickerPackStore {
    private const val DIR_NAME = "custom_stickers"
    private const val MANIFEST_NAME = "packs.json"
    private const val MAX_PACKS = 40
    private const val MAX_STICKERS_PER_PACK = 30
    private const val MAX_FILE_BYTES = 5 * 1024 * 1024 // 5 MB per sticker
    private const val MAX_ZIP_TOTAL_BYTES = 40 * 1024 * 1024 // 40 MB uncompressed total
    private val ALLOWED_EXTENSIONS = setOf("webp", "png", "jpg", "jpeg", "gif")

    private val lock = Any()
    private val _packsState = MutableStateFlow<List<CustomStickerPack>>(emptyList())
    val packsState: StateFlow<List<CustomStickerPack>> = _packsState.asStateFlow()

    @Volatile
    private var loaded = false

    private fun rootDir(context: Context): File {
        val dir = File(context.applicationContext.filesDir, DIR_NAME)
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    private fun manifestFile(context: Context): File = File(rootDir(context), MANIFEST_NAME)

    fun ensureLoaded(context: Context): List<CustomStickerPack> {
        if (loaded) return _packsState.value
        synchronized(lock) {
            if (loaded) return _packsState.value
            val parsed = loadManifestLocked(context)
            _packsState.value = parsed
            loaded = true
            return parsed
        }
    }

    fun getAllPacks(context: Context): List<CustomStickerPack> = ensureLoaded(context)

    fun createPackFromUris(
        context: Context,
        name: String,
        badgeEmoji: String,
        uris: List<Uri>
    ): CustomStickerPack? {
        if (uris.isEmpty()) return null
        val appCtx = context.applicationContext
        val cleanName = name.trim().take(40).ifBlank { "حزمة ملصقات" }
        val cleanEmoji = badgeEmoji.trim().take(4).ifBlank { "💖" }
        val cr = appCtx.contentResolver
        val items = mutableListOf<Triple<String, String, ByteArray>>()
        for (uri in uris.take(MAX_STICKERS_PER_PACK)) {
            val bytes = runCatching {
                cr.openInputStream(uri)?.use { readCapped(it, MAX_FILE_BYTES) }
            }.getOrNull() ?: continue
            if (bytes.isEmpty()) continue
            val ext = detectImageExtension(bytes, cr.getType(uri)) ?: continue
            val label = "ملصق ${items.size + 1}"
            items.add(Triple(label, ext, bytes))
        }
        if (items.isEmpty()) return null
        return persistNewPack(appCtx, cleanName, cleanEmoji, items)
    }

    fun addStickersToPack(
        context: Context,
        packId: String,
        uris: List<Uri>
    ): CustomStickerPack? {
        if (uris.isEmpty() || !isSafeId(packId)) return null
        val appCtx = context.applicationContext
        ensureLoaded(appCtx)
        val cr = appCtx.contentResolver
        val incoming = mutableListOf<Pair<String, ByteArray>>()
        for (uri in uris.take(MAX_STICKERS_PER_PACK)) {
            val bytes = runCatching {
                cr.openInputStream(uri)?.use { readCapped(it, MAX_FILE_BYTES) }
            }.getOrNull() ?: continue
            if (bytes.isEmpty()) continue
            val ext = detectImageExtension(bytes, cr.getType(uri)) ?: continue
            incoming.add(ext to bytes)
        }
        if (incoming.isEmpty()) return null
        synchronized(lock) {
            val current = _packsState.value.toMutableList()
            val idx = current.indexOfFirst { it.id == packId }
            if (idx < 0) return null
            val pack = current[idx]
            val remaining = (MAX_STICKERS_PER_PACK - pack.stickers.size).coerceAtLeast(0)
            if (remaining <= 0) return pack
            val packDir = safePackDir(appCtx, packId) ?: return null
            if (!packDir.exists()) packDir.mkdirs()
            val added = mutableListOf<CustomStickerItem>()
            for ((ext, bytes) in incoming.take(remaining)) {
                val stkId = "cs_${UUID.randomUUID().toString().replace("-", "").take(12)}"
                val file = File(packDir, "$stkId.$ext")
                if (!runCatching { file.writeBytes(bytes) }.isSuccess) continue
                added.add(
                    CustomStickerItem(
                        id = stkId,
                        filePath = file.absolutePath,
                        label = "${pack.name} ${pack.stickers.size + added.size + 1}",
                        isAnimated = isAnimatedImage(bytes, ext)
                    )
                )
            }
            if (added.isEmpty()) return pack
            val updated = pack.copy(stickers = pack.stickers + added)
            current[idx] = updated
            saveManifestLocked(appCtx, current)
            _packsState.value = current
            return updated
        }
    }

    fun createPackFromBytes(
        context: Context,
        name: String,
        badgeEmoji: String,
        files: List<Pair<String, ByteArray>>
    ): CustomStickerPack? {
        if (files.isEmpty()) return null
        val appCtx = context.applicationContext
        val cleanName = name.trim().take(40).ifBlank { "حزمة ملصقات" }
        val cleanEmoji = badgeEmoji.trim().take(4).ifBlank { "💖" }
        val items = mutableListOf<Triple<String, String, ByteArray>>()
        for ((rawName, bytes) in files.take(MAX_STICKERS_PER_PACK)) {
            if (bytes.isEmpty() || bytes.size > MAX_FILE_BYTES) continue
            val extHint = rawName.substringAfterLast('.', "").lowercase(Locale.ROOT)
                .takeIf { it in ALLOWED_EXTENSIONS }
            val ext = detectImageExtension(bytes, extHint?.let { "image/$it" }) ?: continue
            val baseLabel = rawName.substringAfterLast('/').substringAfterLast('\\')
                .substringBeforeLast('.').trim().take(28)
                .ifBlank { "ملصق ${items.size + 1}" }
            items.add(Triple(baseLabel, ext, bytes))
        }
        if (items.isEmpty()) return null
        return persistNewPack(appCtx, cleanName, cleanEmoji, items)
    }

    fun importPackFromZipUri(
        context: Context,
        uri: Uri,
        customName: String? = null,
        badgeEmoji: String = "📦"
    ): CustomStickerPack? {
        val appCtx = context.applicationContext
        val stream = runCatching { appCtx.contentResolver.openInputStream(uri) }.getOrNull() ?: return null
        return stream.use { input ->
            importPackFromZipStream(appCtx, input, customName, badgeEmoji)
        }
    }

    fun importPackFromZipStream(
        context: Context,
        inputStream: InputStream,
        customName: String? = null,
        badgeEmoji: String = "📦"
    ): CustomStickerPack? {
        val appCtx = context.applicationContext
        val items = mutableListOf<Triple<String, String, ByteArray>>()
        var detectedTitle: String? = null
        var totalBytes = 0L
        runCatching {
            ZipInputStream(inputStream.buffered()).use { zis ->
                while (true) {
                    val entry = zis.nextEntry ?: break
                    if (entry.isDirectory) {
                        zis.closeEntry()
                        continue
                    }
                    val rawEntryName = entry.name ?: ""
                    if (rawEntryName.contains("..") || rawEntryName.contains("__MACOSX")) {
                        zis.closeEntry()
                        continue
                    }
                    val baseName = rawEntryName.substringAfterLast('/').substringAfterLast('\\').trim()
                    if (baseName.isEmpty() || baseName.startsWith(".")) {
                        zis.closeEntry()
                        continue
                    }
                    val lower = baseName.lowercase(Locale.ROOT)
                    if (lower == "title.txt") {
                        val titleBytes = readCapped(zis, 1024)
                        if (titleBytes != null && titleBytes.isNotEmpty()) {
                            detectedTitle = String(titleBytes, Charsets.UTF_8).trim().take(40)
                        }
                        zis.closeEntry()
                        continue
                    }
                    val ext = lower.substringAfterLast('.', "")
                    if (ext in ALLOWED_EXTENSIONS && items.size < MAX_STICKERS_PER_PACK) {
                        val remainingBudget = (MAX_ZIP_TOTAL_BYTES - totalBytes).coerceAtLeast(0L)
                        val maxThis = minOf(MAX_FILE_BYTES.toLong(), remainingBudget).toInt()
                        if (maxThis <= 0) {
                            zis.closeEntry()
                            break
                        }
                        val bytes = readCapped(zis, maxThis)
                        if (bytes != null && bytes.isNotEmpty()) {
                            val verifiedExt = detectImageExtension(bytes, "image/$ext")
                            if (verifiedExt != null) {
                                totalBytes += bytes.size
                                val label = baseName.substringBeforeLast('.').take(28)
                                    .ifBlank { "ملصق ${items.size + 1}" }
                                items.add(Triple(label, verifiedExt, bytes))
                            }
                        }
                    }
                    zis.closeEntry()
                }
            }
        }
        if (items.isEmpty()) return null
        val finalName = customName?.trim()?.takeIf { it.isNotBlank() }?.take(40)
            ?: detectedTitle?.takeIf { it.isNotBlank() }
            ?: "حزمة مخصصة"
        val cleanEmoji = badgeEmoji.trim().take(4).ifBlank { "📦" }
        return persistNewPack(appCtx, finalName, cleanEmoji, items)
    }

    fun deletePack(context: Context, packId: String): Boolean {
        if (!isSafeId(packId)) return false
        val appCtx = context.applicationContext
        synchronized(lock) {
            ensureLoaded(appCtx)
            val current = _packsState.value
            val updated = current.filterNot { it.id == packId }
            if (updated.size == current.size) return false
            val dir = safePackDir(appCtx, packId)
            if (dir != null && dir.exists()) {
                runCatching { dir.deleteRecursively() }
            }
            saveManifestLocked(appCtx, updated)
            _packsState.value = updated
            return true
        }
    }

    fun resolveStickerFile(context: Context, packId: String, stickerId: String): File? {
        if (!isSafeId(packId) || !isSafeId(stickerId)) return null
        val appCtx = context.applicationContext
        val pack = ensureLoaded(appCtx).find { it.id == packId } ?: return null
        val item = pack.stickers.find { it.id == stickerId } ?: return null
        val file = File(item.filePath)
        val rootCanonical = runCatching { rootDir(appCtx).canonicalPath }.getOrNull() ?: return null
        val fileCanonical = runCatching { file.canonicalPath }.getOrNull() ?: return null
        if (!fileCanonical.startsWith(rootCanonical + File.separator)) return null
        return file.takeIf { it.exists() && it.isFile }
    }

    private fun persistNewPack(
        appCtx: Context,
        cleanName: String,
        cleanEmoji: String,
        items: List<Triple<String, String, ByteArray>>
    ): CustomStickerPack? {
        synchronized(lock) {
            ensureLoaded(appCtx)
            if (_packsState.value.size >= MAX_PACKS) return null
            val packId = "cp_${UUID.randomUUID().toString().replace("-", "").take(12)}"
            val packDir = safePackDir(appCtx, packId) ?: return null
            if (!packDir.exists() && !packDir.mkdirs()) return null
            val savedItems = mutableListOf<CustomStickerItem>()
            for ((label, ext, bytes) in items) {
                val stkId = "cs_${UUID.randomUUID().toString().replace("-", "").take(12)}"
                val file = File(packDir, "$stkId.$ext")
                if (!runCatching { file.writeBytes(bytes) }.isSuccess) continue
                savedItems.add(
                    CustomStickerItem(
                        id = stkId,
                        filePath = file.absolutePath,
                        label = label,
                        isAnimated = isAnimatedImage(bytes, ext)
                    )
                )
            }
            if (savedItems.isEmpty()) {
                runCatching { packDir.deleteRecursively() }
                return null
            }
            val newPack = CustomStickerPack(
                id = packId,
                name = cleanName,
                badgeEmoji = cleanEmoji,
                createdAt = System.currentTimeMillis(),
                stickers = savedItems
            )
            val updated = listOf(newPack) + _packsState.value
            saveManifestLocked(appCtx, updated)
            _packsState.value = updated
            return newPack
        }
    }

    private fun loadManifestLocked(context: Context): List<CustomStickerPack> {
        val mf = manifestFile(context)
        if (!mf.exists()) return emptyList()
        return runCatching {
            val arr = JSONArray(mf.readText(Charsets.UTF_8))
            val rootCanonical = rootDir(context).canonicalPath
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("id").trim()
                    if (!isSafeId(id)) continue
                    val name = obj.optString("name").trim().ifBlank { "حزمة ملصقات" }
                    val emoji = obj.optString("badgeEmoji", "💖").trim().ifBlank { "💖" }
                    val createdAt = obj.optLong("createdAt", 0L)
                    val sArr = obj.optJSONArray("stickers") ?: JSONArray()
                    val items = buildList {
                        for (j in 0 until sArr.length()) {
                            val sObj = sArr.optJSONObject(j) ?: continue
                            val sid = sObj.optString("id").trim()
                            val path = sObj.optString("filePath").trim()
                            if (!isSafeId(sid) || path.isEmpty()) continue
                            val f = File(path)
                            val canon = runCatching { f.canonicalPath }.getOrNull() ?: continue
                            if (!canon.startsWith(rootCanonical + File.separator) || !f.exists()) continue
                            add(
                                CustomStickerItem(
                                    id = sid,
                                    filePath = f.absolutePath,
                                    label = sObj.optString("label", "ملصق"),
                                    isAnimated = sObj.optBoolean("isAnimated", false)
                                )
                            )
                        }
                    }
                    if (items.isNotEmpty()) {
                        add(CustomStickerPack(id, name, emoji, createdAt, items))
                    }
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun saveManifestLocked(context: Context, packs: List<CustomStickerPack>) {
        val arr = JSONArray()
        for (pack in packs) {
            val sArr = JSONArray()
            for (s in pack.stickers) {
                sArr.put(
                    JSONObject()
                        .put("id", s.id)
                        .put("filePath", s.filePath)
                        .put("label", s.label)
                        .put("isAnimated", s.isAnimated)
                )
            }
            arr.put(
                JSONObject()
                    .put("id", pack.id)
                    .put("name", pack.name)
                    .put("badgeEmoji", pack.badgeEmoji)
                    .put("createdAt", pack.createdAt)
                    .put("stickers", sArr)
            )
        }
        val mf = manifestFile(context)
        val tmp = File(mf.parentFile, "$MANIFEST_NAME.tmp")
        runCatching {
            tmp.writeText(arr.toString(), Charsets.UTF_8)
            if (!tmp.renameTo(mf)) {
                mf.writeText(arr.toString(), Charsets.UTF_8)
                tmp.delete()
            }
        }
    }

    private fun safePackDir(context: Context, packId: String): File? {
        if (!isSafeId(packId)) return null
        val root = rootDir(context)
        val dir = File(root, packId)
        val rootCanon = runCatching { root.canonicalPath }.getOrNull() ?: return null
        val dirCanon = runCatching { dir.canonicalPath }.getOrNull() ?: return null
        return if (dirCanon.startsWith(rootCanon + File.separator)) dir else null
    }

    private fun isSafeId(id: String): Boolean {
        if (id.isEmpty() || id.length > 48) return false
        return id.all { it.isLetterOrDigit() || it == '_' || it == '-' }
    }

    private fun readCapped(input: InputStream, maxBytes: Int): ByteArray? {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(8192)
        var total = 0
        while (true) {
            val read = input.read(buf)
            if (read <= 0) break
            total += read
            if (total > maxBytes) return null
            out.write(buf, 0, read)
        }
        return out.toByteArray()
    }

    private fun detectImageExtension(bytes: ByteArray, mimeOrHint: String?): String? {
        if (bytes.size >= 12) {
            // WEBP: RIFF....WEBP
            if (bytes[0] == 'R'.code.toByte() &&
                bytes[1] == 'I'.code.toByte() &&
                bytes[2] == 'F'.code.toByte() &&
                bytes[3] == 'F'.code.toByte() &&
                bytes[8] == 'W'.code.toByte() &&
                bytes[9] == 'E'.code.toByte() &&
                bytes[10] == 'B'.code.toByte() &&
                bytes[11] == 'P'.code.toByte()
            ) return "webp"
        }
        if (bytes.size >= 6) {
            // GIF87a / GIF89a
            if (bytes[0] == 'G'.code.toByte() &&
                bytes[1] == 'I'.code.toByte() &&
                bytes[2] == 'F'.code.toByte() &&
                bytes[3] == '8'.code.toByte()
            ) return "gif"
        }
        if (bytes.size >= 8) {
            // PNG
            if (bytes[0] == 0x89.toByte() &&
                bytes[1] == 0x50.toByte() &&
                bytes[2] == 0x4E.toByte() &&
                bytes[3] == 0x47.toByte()
            ) return "png"
        }
        if (bytes.size >= 3) {
            // JPEG
            if (bytes[0] == 0xFF.toByte() &&
                bytes[1] == 0xD8.toByte() &&
                bytes[2] == 0xFF.toByte()
            ) return "jpg"
        }
        val hint = mimeOrHint?.lowercase(Locale.ROOT).orEmpty()
        return when {
            hint.contains("webp") -> "webp"
            hint.contains("gif") -> "gif"
            hint.contains("png") -> "png"
            hint.contains("jpeg") || hint.contains("jpg") -> "jpg"
            else -> null
        }
    }

    private fun isAnimatedImage(bytes: ByteArray, ext: String): Boolean {
        if (ext == "gif") return true
        if (ext == "webp" && bytes.size >= 21) {
            // VP8X header at bytes 12..15, flags at byte 20; bit 1 (0x02) indicates animation
            if (bytes[12] == 'V'.code.toByte() &&
                bytes[13] == 'P'.code.toByte() &&
                bytes[14] == '8'.code.toByte() &&
                bytes[15] == 'X'.code.toByte()
            ) {
                return (bytes[20].toInt() and 0x02) != 0
            }
        }
        return false
    }
}
