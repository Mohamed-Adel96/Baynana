package com.example.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.RotateRight
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.EmojiEmotions
import androidx.compose.material.icons.filled.Title
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

private data class DoodleStroke(
    val points: List<Offset>,
    val color: Color,
    val strokeWidthRatio: Float = 0.012f
)

private val EditorColors = listOf(
    Color(0xFFFFFFFF),
    Color(0xFF1F1B1D),
    Color(0xFFE56B82),
    Color(0xFFFF4D6D),
    Color(0xFFFFB703),
    Color(0xFF8ECAE6),
    Color(0xFF4CAF50),
    Color(0xFF9C27B0),
    Color(0xFFFF7043),
    Color(0xFFF48FB1),
    Color(0xFF26A69A),
    Color(0xFF5C6BC0)
)

private val EditorStickers = listOf("", "💖", "🥰", "🌸", "✨", "😘", "🕊️", "💍")

@Composable
fun PhotoEditorDialog(
    imageUri: Uri,
    isArabic: Boolean,
    saveText: String,
    cancelText: String,
    onSavedEditedPath: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var sourceBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var rotationDegrees by remember { mutableIntStateOf(0) }
    var drawEnabled by remember { mutableStateOf(true) }
    var selectedColor by remember { mutableStateOf(EditorColors[2]) }
    val strokes = remember { mutableStateListOf<DoodleStroke>() }
    var activePoints by remember { mutableStateOf<List<Offset>>(emptyList()) }
    var overlayText by remember { mutableStateOf("") }
    var showTextPrompt by remember { mutableStateOf(false) }
    var overlaySticker by remember { mutableStateOf("") }
    var showStickerRow by remember { mutableStateOf(false) }
    var canvasSize by remember { mutableStateOf(IntSize(1, 1)) }
    var isSaving by remember { mutableStateOf(false) }

    LaunchedEffect(imageUri) {
        sourceBitmap = withContext(Dispatchers.IO) { decodeSampledBitmap(context, imageUri, 1920) }
    }

    val displayBitmap = remember(sourceBitmap, rotationDegrees) {
        val bmp = sourceBitmap ?: return@remember null
        if (rotationDegrees % 360 == 0) bmp
        else rotateBitmap(bmp, rotationDegrees.toFloat())
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = Color(0xFF141113)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                // Top Bar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = cancelText, tint = Color.White)
                    }
                    Text(
                        text = if (isArabic) "تعديل الصورة" else "Edit Photo",
                        style = MaterialTheme.typography.titleLarge,
                        color = Color.White
                    )
                    Button(
                        enabled = displayBitmap != null && !isSaving,
                        onClick = {
                            val bmp = displayBitmap ?: return@Button
                            isSaving = true
                            scope.launch {
                                val savedPath = withContext(Dispatchers.IO) {
                                    renderAndSaveEditedBitmap(
                                        context = context,
                                        base = bmp,
                                        strokes = strokes.toList(),
                                        canvasSize = canvasSize,
                                        overlayText = overlayText,
                                        textColor = selectedColor,
                                        overlaySticker = overlaySticker
                                    )
                                }
                                isSaving = false
                                if (savedPath != null) onSavedEditedPath(savedPath)
                                onDismiss()
                            }
                        }
                    ) {
                        Text(saveText)
                    }
                }

                // Canvas Area
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    if (displayBitmap != null) {
                        val ratio = (displayBitmap.width.toFloat() / displayBitmap.height.coerceAtLeast(1)).coerceIn(0.45f, 2.2f)
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(ratio)
                                .clip(RoundedCornerShape(18.dp))
                                .onSizeChanged { canvasSize = it }
                                .pointerInput(drawEnabled, selectedColor) {
                                    if (!drawEnabled) return@pointerInput
                                    detectDragGestures(
                                        onDragStart = { start -> activePoints = listOf(start) },
                                        onDrag = { change, _ ->
                                            change.consume()
                                            activePoints = activePoints + change.position
                                        },
                                        onDragEnd = {
                                            if (activePoints.size >= 2) {
                                                strokes.add(DoodleStroke(activePoints, selectedColor))
                                            }
                                            activePoints = emptyList()
                                        },
                                        onDragCancel = { activePoints = emptyList() }
                                    )
                                }
                        ) {
                            Image(
                                bitmap = displayBitmap.asImageBitmap(),
                                contentDescription = null,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxSize()
                            )

                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val drawPathList: (DoodleStroke) -> Unit = { stroke ->
                                    if (stroke.points.size >= 2) {
                                        val path = Path().apply {
                                            moveTo(stroke.points.first().x, stroke.points.first().y)
                                            for (i in 1 until stroke.points.size) {
                                                lineTo(stroke.points[i].x, stroke.points[i].y)
                                            }
                                        }
                                        drawPath(
                                            path = path,
                                            color = stroke.color,
                                            style = Stroke(
                                                width = (size.minDimension * stroke.strokeWidthRatio).coerceAtLeast(5f),
                                                cap = StrokeCap.Round,
                                                join = StrokeJoin.Round
                                            )
                                        )
                                    }
                                }
                                strokes.forEach(drawPathList)
                                if (activePoints.size >= 2) {
                                    drawPathList(DoodleStroke(activePoints, selectedColor))
                                }
                            }

                            if (overlaySticker.isNotEmpty()) {
                                Text(
                                    text = overlaySticker,
                                    fontSize = 52.sp,
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(16.dp)
                                )
                            }

                            if (overlayText.isNotBlank()) {
                                Surface(
                                    color = Color.Black.copy(alpha = 0.45f),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .padding(bottom = 16.dp, start = 16.dp, end = 16.dp)
                                ) {
                                    Text(
                                        text = overlayText,
                                        color = selectedColor,
                                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // Tool Controls
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (showStickerRow) {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            contentPadding = PaddingValues(horizontal = 4.dp)
                        ) {
                            items(EditorStickers) { st ->
                                FilterChip(
                                    selected = overlaySticker == st,
                                    onClick = { overlaySticker = st },
                                    label = {
                                        Text(if (st.isEmpty()) (if (isArabic) "بدون" else "None") else st, fontSize = 18.sp)
                                    }
                                )
                            }
                        }
                    }

                    // 12 Color Swatches
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(horizontal = 4.dp)
                    ) {
                        items(EditorColors) { col ->
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .background(col)
                                    .border(
                                        width = if (selectedColor == col) 3.dp else 1.dp,
                                        color = if (selectedColor == col) Color.White else Color.Gray,
                                        shape = CircleShape
                                    )
                                    .clickable { selectedColor = col }
                            )
                        }
                    }

                    // Bottom Toolbar
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = { rotationDegrees = (rotationDegrees + 90) % 360 }) {
                            Icon(Icons.AutoMirrored.Filled.RotateRight, contentDescription = "Rotate", tint = Color.White)
                        }
                        IconButton(onClick = { drawEnabled = !drawEnabled }) {
                            Icon(
                                Icons.Default.Brush,
                                contentDescription = "Doodle",
                                tint = if (drawEnabled) Color(0xFFFFB3C1) else Color.White
                            )
                        }
                        IconButton(onClick = { showTextPrompt = true }) {
                            Icon(
                                Icons.Default.Title,
                                contentDescription = "Text",
                                tint = if (overlayText.isNotBlank()) Color(0xFFFFB3C1) else Color.White
                            )
                        }
                        IconButton(onClick = { showStickerRow = !showStickerRow }) {
                            Icon(
                                Icons.Default.EmojiEmotions,
                                contentDescription = "Stickers",
                                tint = if (showStickerRow || overlaySticker.isNotEmpty()) Color(0xFFFFB3C1) else Color.White
                            )
                        }
                        IconButton(
                            enabled = strokes.isNotEmpty(),
                            onClick = { if (strokes.isNotEmpty()) strokes.removeAt(strokes.lastIndex) }
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.Undo,
                                contentDescription = "Undo",
                                tint = if (strokes.isNotEmpty()) Color.White else Color.Gray
                            )
                        }
                    }
                }
            }
        }
    }

    if (showTextPrompt) {
        var tempTxt by remember { mutableStateOf(overlayText) }
        AlertDialog(
            onDismissRequest = { showTextPrompt = false },
            title = { Text(if (isArabic) "إضافة نص على الصورة" else "Add Text Overlay") },
            text = {
                OutlinedTextField(
                    value = tempTxt,
                    onValueChange = { tempTxt = it },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    overlayText = tempTxt.trim()
                    showTextPrompt = false
                }) { Text(saveText) }
            },
            dismissButton = {
                TextButton(onClick = { showTextPrompt = false }) { Text(cancelText) }
            }
        )
    }
}

private fun decodeSampledBitmap(context: Context, uri: Uri, maxDim: Int): Bitmap? {
    return runCatching {
        val optsBounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, optsBounds) }
        var sample = 1
        while (optsBounds.outWidth / sample > maxDim || optsBounds.outHeight / sample > maxDim) {
            sample *= 2
        }
        val optsDecode = BitmapFactory.Options().apply { inSampleSize = sample }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, optsDecode) }
    }.getOrNull()
}

private fun rotateBitmap(source: Bitmap, angle: Float): Bitmap {
    val matrix = android.graphics.Matrix().apply { postRotate(angle) }
    return Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
}

private fun renderAndSaveEditedBitmap(
    context: Context,
    base: Bitmap,
    strokes: List<DoodleStroke>,
    canvasSize: IntSize,
    overlayText: String,
    textColor: Color,
    overlaySticker: String
): String? {
    return runCatching {
        val outBmp = base.copy(Bitmap.Config.ARGB_8888, true)
        val canvas = Canvas(outBmp)
        val sx = outBmp.width.toFloat() / canvasSize.width.coerceAtLeast(1)
        val sy = outBmp.height.toFloat() / canvasSize.height.coerceAtLeast(1)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        strokes.forEach { stroke ->
            if (stroke.points.size >= 2) {
                paint.color = stroke.color.toArgb()
                paint.strokeWidth = (minOf(outBmp.width, outBmp.height) * stroke.strokeWidthRatio).coerceAtLeast(6f)
                val p = android.graphics.Path()
                p.moveTo(stroke.points.first().x * sx, stroke.points.first().y * sy)
                for (i in 1 until stroke.points.size) {
                    p.lineTo(stroke.points[i].x * sx, stroke.points[i].y * sy)
                }
                canvas.drawPath(p, paint)
            }
        }

        if (overlaySticker.isNotEmpty()) {
            val stPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                textSize = minOf(outBmp.width, outBmp.height) * 0.14f
                textAlign = Paint.Align.RIGHT
            }
            canvas.drawText(overlaySticker, outBmp.width * 0.94f, outBmp.height * 0.16f, stPaint)
        }

        if (overlayText.isNotBlank()) {
            val txtSize = (minOf(outBmp.width, outBmp.height) * 0.065f).coerceAtLeast(28f)
            val txtPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = textColor.toArgb()
                textSize = txtSize
                textAlign = Paint.Align.CENTER
                isFakeBoldText = true
                setShadowLayer(8f, 0f, 2f, android.graphics.Color.BLACK)
            }
            canvas.drawText(overlayText, outBmp.width / 2f, outBmp.height * 0.90f, txtPaint)
        }

        val mediaDir = File(context.filesDir, "media").apply { mkdirs() }
        val file = File(mediaDir, "edited_${System.currentTimeMillis()}.jpg")
        if (!file.canonicalPath.startsWith(mediaDir.canonicalPath + File.separator)) return null
        FileOutputStream(file).use { out ->
            outBmp.compress(Bitmap.CompressFormat.JPEG, 94, out)
        }
        file.absolutePath
    }.getOrNull()
}
