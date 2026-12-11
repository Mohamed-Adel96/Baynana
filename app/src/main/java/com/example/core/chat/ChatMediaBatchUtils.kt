package com.example.core.chat

import android.content.Context
import android.net.Uri
import android.webkit.MimeTypeMap
import org.json.JSONArray
import org.json.JSONObject

data class ChatMediaAttachment(
    val id: String,
    val localPath: String,
    val mediaName: String,
    val isVideo: Boolean
)

object ChatMediaBatchUtils {
    fun parseAttachments(json: String?): List<ChatMediaAttachment> {
        if (json.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(json)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("id").ifBlank { "item_$i" }
                    val localPath = obj.optString("localPath")
                    val mediaName = obj.optString("mediaName")
                    val isVideo = obj.optBoolean("isVideo", false)
                    if (localPath.isNotBlank()) {
                        add(
                            ChatMediaAttachment(
                                id = id,
                                localPath = localPath,
                                mediaName = mediaName,
                                isVideo = isVideo
                            )
                        )
                    }
                }
            }
        }.getOrDefault(emptyList())
    }

    fun serializeAttachments(items: List<ChatMediaAttachment>): String {
        val arr = JSONArray()
        items.forEach { item ->
            arr.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("localPath", item.localPath)
                    put("mediaName", item.mediaName)
                    put("isVideo", item.isVideo)
                }
            )
        }
        return arr.toString()
    }

    fun isVideoUri(context: Context, uri: Uri): Boolean {
        val mime = runCatching { context.contentResolver.getType(uri) }.getOrNull().orEmpty().lowercase()
        if (mime.startsWith("video/")) return true
        if (mime.startsWith("image/")) return false
        val ext = MimeTypeMap.getFileExtensionFromUrl(uri.toString()).orEmpty().lowercase()
        return ext in setOf("mp4", "mkv", "mov", "webm", "3gp", "avi", "m4v")
    }

    fun isVideoFileName(nameOrPath: String?): Boolean {
        val lower = nameOrPath.orEmpty().lowercase()
        return lower.endsWith(".mp4") ||
            lower.endsWith(".mkv") ||
            lower.endsWith(".mov") ||
            lower.endsWith(".webm") ||
            lower.endsWith(".3gp") ||
            lower.endsWith(".avi") ||
            lower.endsWith(".m4v")
    }
}
