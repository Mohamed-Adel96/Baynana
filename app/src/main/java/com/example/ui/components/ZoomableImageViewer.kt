package com.example.ui.components

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.widget.Toast
import androidx.core.net.toUri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Size
import com.example.ui.theme.HeartGlow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.Locale

/**
 * Full-screen Original Quality Image Viewer supporting pinch-to-zoom & double-tap zoom up to 8x,
 * with a physical-left heart-framed zoom readout, a physical-right heart-shaped X close button,
 * and a Save Photo action button.
 */
@Composable
fun ZoomableImageDialog(
    imageModel: Any,
    contentDescription: String,
    closeText: String,
    ownerName: String? = null,
    saveText: String = if (Locale.getDefault().language.equals("ar", ignoreCase = true)) "حفظ الصورة" else "Save Photo",
    confirmSaveTitle: String = saveText,
    confirmSaveBody: String = if (Locale.getDefault().language.equals("ar", ignoreCase = true)) "تحب تحفظ الصورة دي في المعرض؟" else "Do you want to save this photo to your gallery?",
    confirmSaveYesText: String = if (Locale.getDefault().language.equals("ar", ignoreCase = true)) "حفظ" else "Save",
    confirmSaveCancelText: String = if (Locale.getDefault().language.equals("ar", ignoreCase = true)) "إلغاء" else "Cancel",
    savedSuccessText: String = if (Locale.getDefault().language.equals("ar", ignoreCase = true)) "تم حفظ الصورة في المعرض ✓" else "Photo saved to Gallery ✓",
    saveFailedText: String = if (Locale.getDefault().language.equals("ar", ignoreCase = true)) "مقدرناش نحفظ الصورة" else "Could not save photo",
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var isSaving by remember { mutableStateOf(false) }
    var showSaveConfirmDialog by remember { mutableStateOf(false) }
    var showControls by remember { mutableStateOf(true) }

    val executeSavePhoto: () -> Unit = {
        if (!isSaving) {
            isSaving = true
            scope.launch {
                val ok = withContext(Dispatchers.IO) {
                    saveImageModelToGallery(context, imageModel)
                }
                isSaving = false
                Toast.makeText(
                    context,
                    if (ok) savedSuccessText else saveFailedText,
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .pointerInput(Unit) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        val nextScale = (scale * zoom).coerceIn(1f, 8f)
                        scale = nextScale
                        offset = if (nextScale > 1f) {
                            Offset(offset.x + pan.x, offset.y + pan.y)
                        } else {
                            Offset.Zero
                        }
                    }
                }
                .pointerInput(Unit) {
                    detectTapGestures(
                        onTap = {
                            showControls = !showControls
                        },
                        onDoubleTap = {
                            if (scale > 1.5f) {
                                scale = 1f
                                offset = Offset.Zero
                            } else {
                                scale = 4f
                            }
                        },
                        onLongPress = {
                            if (!isSaving) {
                                showSaveConfirmDialog = true
                            }
                        }
                    )
                }
        ) {
            AsyncImage(
                model = ImageRequest.Builder(context)
                    .data(imageModel)
                    .size(Size.ORIGINAL)
                    .build(),
                contentDescription = contentDescription,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer(
                        scaleX = scale,
                        scaleY = scale,
                        translationX = offset.x,
                        translationY = offset.y
                    )
            )

            AnimatedVisibility(
                visible = showControls && scale <= 1.05f,
                enter = fadeIn(tween(180)),
                exit = fadeOut(tween(180)),
                modifier = Modifier.fillMaxSize()
            ) {
                HeartViewerOverlayControls(
                    ownerName = ownerName,
                    closeText = closeText,
                    saveText = saveText,
                    isSaving = isSaving,
                    onSavePhoto = {
                        if (!isSaving) {
                            showSaveConfirmDialog = true
                        }
                    },
                    onDismiss = onDismiss
                )
            }
        }
    }

    if (showSaveConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showSaveConfirmDialog = false },
            title = { Text(confirmSaveTitle) },
            text = { Text(confirmSaveBody) },
            confirmButton = {
                Button(
                    onClick = {
                        showSaveConfirmDialog = false
                        executeSavePhoto()
                    }
                ) { Text(confirmSaveYesText) }
            },
            dismissButton = {
                TextButton(onClick = { showSaveConfirmDialog = false }) {
                    Text(confirmSaveCancelText)
                }
            }
        )
    }
}

@Composable
private fun HeartViewerOverlayControls(
    ownerName: String?,
    closeText: String,
    saveText: String,
    isSaving: Boolean,
    onSavePhoto: () -> Unit,
    onDismiss: () -> Unit
) {
    val primaryColor = MaterialTheme.colorScheme.primary

    Box(modifier = Modifier.fillMaxSize()) {
        // Enforce physical Right (TopEnd) for clean circular X Close Button
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 14.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.58f),
                    border = androidx.compose.foundation.BorderStroke(1.5.dp, Color.White.copy(alpha = 0.85f)),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .minimumInteractiveComponentSize()
                        .size(46.dp)
                        .clickable(role = Role.Button, onClick = onDismiss)
                        .semantics { this.contentDescription = closeText }
                        .testTag("viewer_close_heart_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }
        }

        // Bottom-center Owner Badge (if provided) beside Save Photo circular pill button
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 24.dp)
        ) {
            if (!ownerName.isNullOrBlank()) {
                Surface(
                    color = Color.Black.copy(alpha = 0.60f),
                    shape = CircleShape,
                    border = androidx.compose.foundation.BorderStroke(1.2.dp, Color.White.copy(alpha = 0.72f)),
                    shadowElevation = 4.dp,
                    modifier = Modifier.testTag("viewer_owner_badge")
                ) {
                    Text(
                        text = ownerName,
                        color = Color.White,
                        maxLines = 1,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                    )
                }
            }

            Surface(
                color = primaryColor.copy(alpha = 0.92f),
                shape = CircleShape,
                shadowElevation = 6.dp,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clickable(enabled = !isSaving, role = Role.Button, onClick = onSavePhoto)
                    .testTag("viewer_save_photo_button")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp)
                ) {
                    if (isSaving) {
                        CircularProgressIndicator(
                            color = Color.White,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(18.dp)
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Default.Download,
                            contentDescription = saveText,
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = saveText,
                        color = Color.White,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                    )
                }
            }
        }
    }
}

private fun createHeartPath(w: Float, h: Float): Path {
    return Path().apply {
        moveTo(0.50f * w, 0.25f * h)
        cubicTo(0.36f * w, 0.04f * h, 0.02f * w, 0.14f * h, 0.05f * w, 0.44f * h)
        cubicTo(0.08f * w, 0.68f * h, 0.34f * w, 0.85f * h, 0.50f * w, 0.95f * h)
        cubicTo(0.66f * w, 0.85f * h, 0.92f * w, 0.68f * h, 0.95f * w, 0.44f * h)
        cubicTo(0.98f * w, 0.14f * h, 0.64f * w, 0.04f * h, 0.50f * w, 0.25f * h)
        close()
    }
}

private fun saveImageModelToGallery(context: Context, imageModel: Any): Boolean {
    return runCatching {
        val fileName = "Baynana_${System.currentTimeMillis()}.jpg"
        val resolver = context.contentResolver

        val sourceStream = when (imageModel) {
            is File -> if (imageModel.exists()) imageModel.inputStream() else null
            is Uri -> resolver.openInputStream(imageModel)
            is String -> {
                val f = File(imageModel)
                if (f.exists()) f.inputStream()
                else runCatching { resolver.openInputStream(imageModel.toUri()) }.getOrNull()
            }
            else -> null
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/Baynana")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            val collection = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            val destUri = resolver.insert(collection, values) ?: return false
            resolver.openOutputStream(destUri)?.use { out ->
                when {
                    sourceStream != null -> sourceStream.use { it.copyTo(out) }
                    imageModel is Bitmap -> imageModel.compress(Bitmap.CompressFormat.JPEG, 98, out)
                    else -> return false
                }
            } ?: return false
            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            resolver.update(destUri, values, null, null)
            true
        } else {
            val dir = context.getExternalFilesDir(Environment.DIRECTORY_PICTURES)
                ?.let { File(it, "Baynana") }
                ?: File(context.filesDir, "saved_pictures")
            dir.mkdirs()
            val outFile = File(dir, fileName)
            FileOutputStream(outFile).use { out ->
                when {
                    sourceStream != null -> sourceStream.use { it.copyTo(out) }
                    imageModel is Bitmap -> imageModel.compress(Bitmap.CompressFormat.JPEG, 98, out)
                    else -> return false
                }
            }
            true
        }
    }.getOrDefault(false)
}
