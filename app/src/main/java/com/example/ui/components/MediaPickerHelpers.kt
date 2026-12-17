package com.example.ui.components

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext

private fun takePersistableReadPermissionBestEffort(context: Context, uri: Uri) {
    runCatching {
        context.contentResolver.takePersistableUriPermission(
            uri,
            Intent.FLAG_GRANT_READ_URI_PERMISSION
        )
    }
}

/**
 * Reliable multi-item image or image+video picker that uses Android Photo Picker when available
 * and falls back gracefully to ACTION_GET_CONTENT / ACTION_OPEN_DOCUMENT on devices/emulators
 * where Photo Picker is unavailable or fails to resolve.
 */
@Composable
fun rememberSafeMultiMediaPicker(
    allowVideo: Boolean,
    maxItems: Int = 20,
    noPickerAppMessage: String = "لا يوجد تطبيق معرض لاختيار الصور",
    onPicked: (List<Uri>) -> Unit
): () -> Unit {
    val context = LocalContext.current
    val currentOnPicked by rememberUpdatedState(onPicked)
    val currentNoPickerMsg by rememberUpdatedState(noPickerAppMessage)

    val photoPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(maxItems = maxItems.coerceAtLeast(2))
    ) { uris ->
        if (uris.isNotEmpty()) {
            uris.forEach { takePersistableReadPermissionBestEffort(context, it) }
            currentOnPicked(uris)
        }
    }

    val getContentsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetMultipleContents()
    ) { uris ->
        if (uris.isNotEmpty()) {
            uris.forEach { takePersistableReadPermissionBestEffort(context, it) }
            currentOnPicked(uris)
        }
    }

    val openDocumentsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            uris.forEach { takePersistableReadPermissionBestEffort(context, it) }
            currentOnPicked(uris)
        }
    }

    return {
        val mediaType = if (allowVideo) {
            ActivityResultContracts.PickVisualMedia.ImageAndVideo
        } else {
            ActivityResultContracts.PickVisualMedia.ImageOnly
        }
        val contentMime = if (allowVideo) "*/*" else "image/*"
        val docMimes = if (allowVideo) arrayOf("image/*", "video/*") else arrayOf("image/*")

        val launchedPhotoPicker = if (ActivityResultContracts.PickVisualMedia.isPhotoPickerAvailable(context)) {
            runCatching {
                photoPickerLauncher.launch(PickVisualMediaRequest(mediaType))
                true
            }.getOrDefault(false)
        } else {
            false
        }

        if (!launchedPhotoPicker) {
            val launchedGetContent = runCatching {
                getContentsLauncher.launch(contentMime)
                true
            }.getOrDefault(false)
            if (!launchedGetContent) {
                val launchedOpenDoc = runCatching {
                    openDocumentsLauncher.launch(docMimes)
                    true
                }.getOrDefault(false)
                if (!launchedOpenDoc) {
                    Toast.makeText(context, currentNoPickerMsg, Toast.LENGTH_SHORT).show()
                }
            }
        }
    }
}

/**
 * Reliable single-image picker with automatic fallback to GetContent / OpenDocument when Photo Picker
 * is unavailable or fails on emulators/ROMs.
 */
@Composable
fun rememberSafeSingleImagePicker(
    noPickerAppMessage: String = "لا يوجد تطبيق معرض لاختيار الصورة",
    onPicked: (Uri) -> Unit
): () -> Unit {
    val context = LocalContext.current
    val currentOnPicked by rememberUpdatedState(onPicked)
    val currentNoPickerMsg by rememberUpdatedState(noPickerAppMessage)

    val photoPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            takePersistableReadPermissionBestEffort(context, uri)
            currentOnPicked(uri)
        }
    }

    val getContentLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            takePersistableReadPermissionBestEffort(context, uri)
            currentOnPicked(uri)
        }
    }

    val openDocumentLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            takePersistableReadPermissionBestEffort(context, uri)
            currentOnPicked(uri)
        }
    }

    return {
        val launchedPhotoPicker = if (ActivityResultContracts.PickVisualMedia.isPhotoPickerAvailable(context)) {
            runCatching {
                photoPickerLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
                true
            }.getOrDefault(false)
        } else {
            false
        }

        if (!launchedPhotoPicker) {
            val launchedGetContent = runCatching {
                getContentLauncher.launch("image/*")
                true
            }.getOrDefault(false)
            if (!launchedGetContent) {
                val launchedOpenDoc = runCatching {
                    openDocumentLauncher.launch(arrayOf("image/*"))
                    true
                }.getOrDefault(false)
                if (!launchedOpenDoc) {
                    Toast.makeText(context, currentNoPickerMsg, Toast.LENGTH_SHORT).show()
                }
            }
        }
    }
}
