package com.example.ui.components

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.view.Gravity
import android.view.Surface as AndroidSurface
import android.view.TextureView
import android.view.View
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.core.net.toUri
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Size
import com.example.core.audio.AppSoundEffect
import com.example.core.audio.LocalSoundEffects
import com.example.data.prefs.HomeCoverEntry
import com.example.ui.screens.HeartCurtainTransitionOverlay
import com.example.ui.theme.HeartGlow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import kotlin.math.abs

val LocalSetFullscreenOverlay = compositionLocalOf<(Boolean) -> Unit> { {} }

class FullscreenOverlayEntry(
    val id: String,
    val content: @Composable () -> Unit
)

class FullscreenOverlayHost {
    val entries = mutableStateListOf<FullscreenOverlayEntry>()

    fun put(id: String, content: @Composable () -> Unit) {
        val idx = entries.indexOfFirst { it.id == id }
        val entry = FullscreenOverlayEntry(id, content)
        if (idx >= 0) {
            entries[idx] = entry
        } else {
            entries.add(entry)
        }
    }

    fun remove(id: String) {
        entries.removeAll { it.id == id }
    }
}

val LocalFullscreenOverlayHost = compositionLocalOf<FullscreenOverlayHost?> { null }

/**
 * Renders a true edge-to-edge fullscreen overlay directly inside the hosting Activity's
 * root Box when [LocalFullscreenOverlayHost] is provided, eliminating OEM/HyperOS Dialog
 * window height clamping that leaves strips of the underlying screen visible at the bottom/top.
 * Falls back to a fullscreen [Dialog] when no host is present.
 */
@Composable
fun FullscreenOverlaySurface(
    onDismissRequest: () -> Unit,
    dismissOnBackPress: Boolean = true,
    opaqueBlackBackground: Boolean = false,
    content: @Composable () -> Unit
) {
    val host = LocalFullscreenOverlayHost.current
    val setFullscreenOverlay = LocalSetFullscreenOverlay.current
    if (host != null) {
        val entryId = remember { java.util.UUID.randomUUID().toString() }
        val latestContent by rememberUpdatedState(content)
        val latestOnDismiss by rememberUpdatedState(onDismissRequest)
        val latestDismissOnBack by rememberUpdatedState(dismissOnBackPress)

        DisposableEffect(host, entryId) {
            setFullscreenOverlay(true)
            host.put(entryId) {
                BackHandler(enabled = latestDismissOnBack) {
                    latestOnDismiss()
                }
                latestContent()
            }
            onDispose {
                host.remove(entryId)
                setFullscreenOverlay(false)
            }
        }
    } else {
        Dialog(
            onDismissRequest = onDismissRequest,
            properties = DialogProperties(
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false,
                dismissOnBackPress = dismissOnBackPress,
                dismissOnClickOutside = false
            )
        ) {
            ImmersiveDialogWindowEffect(opaqueBlackBackground = opaqueBlackBackground)
            content()
        }
    }
}

private fun clampZoomOffset(offset: Offset, scale: Float, containerSize: IntSize): Offset {
    if (scale <= 1.01f || containerSize.width <= 0 || containerSize.height <= 0) return Offset.Zero
    val maxX = containerSize.width * (scale - 1f) * 0.5f
    val maxY = containerSize.height * (scale - 1f) * 0.5f
    return Offset(
        x = offset.x.coerceIn(-maxX, maxX),
        y = offset.y.coerceIn(-maxY, maxY)
    )
}

/**
 * Full-screen Original Quality Image Viewer supporting pinch-to-zoom & smooth double-tap zoom
 * centered on the tapped point, with heart-styled controls and a Save Photo action button.
 */
@Composable
fun ZoomableImageDialog(
    imageModel: Any,
    contentDescription: String,
    closeText: String,
    ownerName: String? = null,
    onOwnerClick: (() -> Unit)? = null,
    saveText: String = "Save Photo",
    confirmSaveTitle: String = saveText,
    confirmSaveBody: String = "Do you want to save this photo to your gallery?",
    confirmSaveYesText: String = "Save",
    confirmSaveCancelText: String = "Cancel",
    savedSuccessText: String = "Photo saved to Gallery ✓",
    saveFailedText: String = "Could not save photo",
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val playSound = LocalSoundEffects.current
    val scaleAnim = remember { Animatable(1f) }
    val offsetAnim = remember { Animatable(Offset.Zero, Offset.VectorConverter) }
    var containerSize by remember { mutableStateOf(IntSize.Zero) }
    var isSaving by remember { mutableStateOf(false) }
    var showSaveConfirmDialog by remember { mutableStateOf(false) }
    var showControls by remember { mutableStateOf(true) }
    var curtainDirection by remember { mutableStateOf<String?>("ENTER") }
    var isContentRevealed by remember { mutableStateOf(false) }

    val triggerCloseCurtain: () -> Unit = {
        if (curtainDirection != "EXIT") {
            curtainDirection = "EXIT"
        }
    }

    val executeSavePhoto: () -> Unit = {
        if (!isSaving) {
            isSaving = true
            scope.launch {
                val ok = withContext(Dispatchers.IO) {
                    saveImageModelToGallery(context, imageModel)
                }
                isSaving = false
                if (ok) {
                    playSound(AppSoundEffect.PHOTO_SAVED)
                }
                Toast.makeText(
                    context,
                    if (ok) savedSuccessText else saveFailedText,
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    FullscreenOverlaySurface(
        onDismissRequest = triggerCloseCurtain,
        opaqueBlackBackground = isContentRevealed
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .onSizeChanged { containerSize = it }
                .background(if (isContentRevealed) Color.Black else Color.Transparent)
                .then(
                    if (isContentRevealed) {
                        Modifier
                            .pointerInput(Unit) {
                                detectTransformGestures { _, pan, zoom, _ ->
                                    val nextScale = (scaleAnim.value * zoom).coerceIn(1f, 8f)
                                    val rawOffset = if (nextScale > 1f) {
                                        Offset(offsetAnim.value.x + pan.x, offsetAnim.value.y + pan.y)
                                    } else {
                                        Offset.Zero
                                    }
                                    val nextOffset = clampZoomOffset(rawOffset, nextScale, containerSize)
                                    scope.launch {
                                        scaleAnim.snapTo(nextScale)
                                        offsetAnim.snapTo(nextOffset)
                                    }
                                }
                            }
                            .pointerInput(Unit) {
                                detectTapGestures(
                                    onTap = {
                                        showControls = !showControls
                                    },
                                    onDoubleTap = { tapOffset ->
                                        scope.launch {
                                            if (scaleAnim.value > 1.25f) {
                                                val zoomJob = launch {
                                                    scaleAnim.animateTo(
                                                        1f,
                                                        tween(280, easing = FastOutSlowInEasing)
                                                    )
                                                }
                                                val panJob = launch {
                                                    offsetAnim.animateTo(
                                                        Offset.Zero,
                                                        tween(280, easing = FastOutSlowInEasing)
                                                    )
                                                }
                                                zoomJob.join()
                                                panJob.join()
                                            } else {
                                                val targetScale = 3.2f
                                                val sz = if (containerSize.width > 0 && containerSize.height > 0) containerSize else size
                                                val dx = tapOffset.x - sz.width / 2f
                                                val dy = tapOffset.y - sz.height / 2f
                                                val targetOffset = clampZoomOffset(
                                                    Offset(-dx * (targetScale - 1f), -dy * (targetScale - 1f)),
                                                    targetScale,
                                                    sz
                                                )
                                                val zoomJob = launch {
                                                    scaleAnim.animateTo(
                                                        targetScale,
                                                        tween(300, easing = FastOutSlowInEasing)
                                                    )
                                                }
                                                val panJob = launch {
                                                    offsetAnim.animateTo(
                                                        targetOffset,
                                                        tween(300, easing = FastOutSlowInEasing)
                                                    )
                                                }
                                                zoomJob.join()
                                                panJob.join()
                                            }
                                        }
                                    },
                                    onLongPress = {
                                        if (!isSaving) {
                                            showSaveConfirmDialog = true
                                        }
                                    }
                                )
                            }
                    } else {
                        Modifier
                    }
                )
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
                        alpha = if (isContentRevealed) 1f else 0f,
                        scaleX = scaleAnim.value,
                        scaleY = scaleAnim.value,
                        translationX = offsetAnim.value.x,
                        translationY = offsetAnim.value.y
                    )
            )

            AnimatedVisibility(
                visible = isContentRevealed && showControls && scaleAnim.value <= 1.05f,
                enter = fadeIn(tween(180)),
                exit = fadeOut(tween(180)),
                modifier = Modifier.fillMaxSize()
            ) {
                HeartViewerOverlayControls(
                    ownerName = ownerName,
                    onOwnerClick = onOwnerClick?.let { cb ->
                        {
                            playSound(AppSoundEffect.TAP)
                            cb()
                        }
                    },
                    closeText = closeText,
                    saveText = saveText,
                    isSaving = isSaving,
                    onSavePhoto = {
                        if (!isSaving) {
                            playSound(AppSoundEffect.TAP)
                            showSaveConfirmDialog = true
                        }
                    },
                    onDismiss = {
                        playSound(AppSoundEffect.TAP)
                        triggerCloseCurtain()
                    }
                )
            }

            HeartCurtainTransitionOverlay(
                direction = curtainDirection,
                onHalfway = {
                    isContentRevealed = curtainDirection == "ENTER"
                },
                onFinished = {
                    val finishedDir = curtainDirection
                    curtainDirection = null
                    if (finishedDir == "EXIT") {
                        onDismiss()
                    }
                },
                testTag = "photo_viewer_heart_curtain_overlay"
            )
        }
    }

    if (showSaveConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showSaveConfirmDialog = false },
            title = { Text(confirmSaveTitle) },
            text = { Text(confirmSaveBody) },
            confirmButton = {
                CircularConfirmButton(
                    text = confirmSaveYesText,
                    onClick = {
                        showSaveConfirmDialog = false
                        executeSavePhoto()
                    }
                )
            },
            dismissButton = {
                CircularCancelButton(
                    text = confirmSaveCancelText,
                    onClick = { showSaveConfirmDialog = false }
                )
            }
        )
    }
}

/**
 * Full-screen immersive showcase viewer for Home cover photos, unified with ZoomableImageDialog
 * and VideoPlayerDialog: hides system bars & app chrome completely and uses the full opaque
 * HeartCurtainTransitionOverlay for entering and exiting.
 */
@Composable
fun HomeCoverShowcaseDialog(
    covers: List<HomeCoverEntry>,
    initialPage: Int,
    myDisplayName: String,
    partnerDisplayName: String,
    contentDescription: String,
    closeText: String,
    saveText: String,
    confirmSaveTitle: String,
    confirmSaveBody: String,
    confirmSaveYesText: String,
    confirmSaveCancelText: String,
    savedSuccessText: String,
    saveFailedText: String,
    onPageChanged: (Int) -> Unit,
    onOwnerClick: (isPartner: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    if (covers.isEmpty()) {
        LaunchedEffect(Unit) { onDismiss() }
        return
    }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val playSound = LocalSoundEffects.current
    val safeInitialPage = initialPage.coerceIn(0, (covers.size - 1).coerceAtLeast(0))
    val pagerState = rememberPagerState(initialPage = safeInitialPage, pageCount = { covers.size })

    val scaleAnim = remember { Animatable(1f) }
    val offsetAnim = remember { Animatable(Offset.Zero, Offset.VectorConverter) }
    var showcaseContainerSize by remember { mutableStateOf(IntSize.Zero) }
    var isSaving by remember { mutableStateOf(false) }
    var showSaveConfirmDialog by remember { mutableStateOf(false) }
    var showControls by remember { mutableStateOf(true) }
    var curtainDirection by remember { mutableStateOf<String?>("ENTER") }
    var isContentRevealed by remember { mutableStateOf(false) }

    LaunchedEffect(pagerState.currentPage) {
        scaleAnim.snapTo(1f)
        offsetAnim.snapTo(Offset.Zero)
        onPageChanged(pagerState.currentPage)
    }

    val currentCover = covers.getOrNull(pagerState.currentPage)
    val currentOwnerIsPartner = currentCover?.addedBy?.equals("PARTNER", ignoreCase = true) == true
    val currentOwnerName = if (currentCover != null) {
        if (currentOwnerIsPartner) partnerDisplayName else myDisplayName
    } else null

    val triggerCloseCurtain: () -> Unit = {
        if (curtainDirection != "EXIT") {
            curtainDirection = "EXIT"
        }
    }

    val executeSavePhoto: () -> Unit = {
        val coverToSave = currentCover
        if (!isSaving && coverToSave != null) {
            isSaving = true
            scope.launch {
                val ok = withContext(Dispatchers.IO) {
                    saveImageModelToGallery(context, File(coverToSave.path))
                }
                isSaving = false
                if (ok) {
                    playSound(AppSoundEffect.PHOTO_SAVED)
                }
                Toast.makeText(
                    context,
                    if (ok) savedSuccessText else saveFailedText,
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    FullscreenOverlaySurface(
        onDismissRequest = triggerCloseCurtain,
        opaqueBlackBackground = isContentRevealed
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .onSizeChanged { showcaseContainerSize = it }
                .background(if (isContentRevealed) Color.Black else Color.Transparent)
                .then(
                    if (isContentRevealed) {
                        Modifier
                            .pointerInput(pagerState.currentPage) {
                                detectTapGestures(
                                    onTap = { showControls = !showControls },
                                    onDoubleTap = { tapOffset ->
                                        scope.launch {
                                            if (scaleAnim.value > 1.25f) {
                                                val zoomJob = launch {
                                                    scaleAnim.animateTo(
                                                        1f,
                                                        tween(280, easing = FastOutSlowInEasing)
                                                    )
                                                }
                                                val panJob = launch {
                                                    offsetAnim.animateTo(
                                                        Offset.Zero,
                                                        tween(280, easing = FastOutSlowInEasing)
                                                    )
                                                }
                                                zoomJob.join()
                                                panJob.join()
                                            } else {
                                                val targetScale = 3.2f
                                                val sz = if (showcaseContainerSize.width > 0 && showcaseContainerSize.height > 0) showcaseContainerSize else size
                                                val dx = tapOffset.x - sz.width / 2f
                                                val dy = tapOffset.y - sz.height / 2f
                                                val targetOffset = clampZoomOffset(
                                                    Offset(-dx * (targetScale - 1f), -dy * (targetScale - 1f)),
                                                    targetScale,
                                                    sz
                                                )
                                                val zoomJob = launch {
                                                    scaleAnim.animateTo(
                                                        targetScale,
                                                        tween(300, easing = FastOutSlowInEasing)
                                                    )
                                                }
                                                val panJob = launch {
                                                    offsetAnim.animateTo(
                                                        targetOffset,
                                                        tween(300, easing = FastOutSlowInEasing)
                                                    )
                                                }
                                                zoomJob.join()
                                                panJob.join()
                                            }
                                        }
                                    },
                                    onLongPress = {
                                        if (!isSaving && currentCover != null) {
                                            showSaveConfirmDialog = true
                                        }
                                    }
                                )
                            }
                            .pointerInput(pagerState.currentPage) {
                                awaitEachGesture {
                                    awaitFirstDown(requireUnconsumed = false)
                                    do {
                                        val event = awaitPointerEvent()
                                        val pressedCount = event.changes.count { it.pressed }
                                        val zoomChange = event.calculateZoom()
                                        val panChange = event.calculatePan()
                                        if (pressedCount > 1 || scaleAnim.value > 1.02f) {
                                            val nextScale = (scaleAnim.value * zoomChange).coerceIn(1f, 8f)
                                            val sz = if (showcaseContainerSize.width > 0 && showcaseContainerSize.height > 0) showcaseContainerSize else size
                                            val nextOffset = if (nextScale <= 1.01f) {
                                                Offset.Zero
                                            } else {
                                                clampZoomOffset(
                                                    Offset(offsetAnim.value.x + panChange.x, offsetAnim.value.y + panChange.y),
                                                    nextScale,
                                                    sz
                                                )
                                            }
                                            scope.launch {
                                                scaleAnim.snapTo(nextScale)
                                                offsetAnim.snapTo(nextOffset)
                                            }
                                            if (pressedCount > 1 || abs(panChange.x) > 0.5f || abs(panChange.y) > 0.5f) {
                                                event.changes.forEach { it.consume() }
                                            }
                                        }
                                    } while (event.changes.any { it.pressed })
                                }
                            }
                    } else {
                        Modifier
                    }
                )
        ) {
            HorizontalPager(
                state = pagerState,
                userScrollEnabled = isContentRevealed && covers.size > 1 && scaleAnim.value <= 1.02f,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer(alpha = if (isContentRevealed) 1f else 0f)
            ) { page ->
                val entry = covers.getOrNull(page)
                if (entry != null) {
                    val isCurrent = page == pagerState.currentPage
                    AsyncImage(
                        model = ImageRequest.Builder(context)
                            .data(File(entry.path))
                            .size(Size.ORIGINAL)
                            .build(),
                        contentDescription = contentDescription,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .then(
                                if (isCurrent) {
                                    Modifier.graphicsLayer(
                                        scaleX = scaleAnim.value,
                                        scaleY = scaleAnim.value,
                                        translationX = offsetAnim.value.x,
                                        translationY = offsetAnim.value.y
                                    )
                                } else {
                                    Modifier
                                }
                            )
                    )
                }
            }

            AnimatedVisibility(
                visible = isContentRevealed && showControls && scaleAnim.value <= 1.05f,
                enter = fadeIn(tween(180)),
                exit = fadeOut(tween(180)),
                modifier = Modifier.fillMaxSize()
            ) {
                HeartViewerOverlayControls(
                    ownerName = currentOwnerName,
                    onOwnerClick = currentOwnerName?.let {
                        {
                            playSound(AppSoundEffect.TAP)
                            onOwnerClick(currentOwnerIsPartner)
                        }
                    },
                    closeText = closeText,
                    saveText = saveText,
                    isSaving = isSaving,
                    onSavePhoto = {
                        if (!isSaving && currentCover != null) {
                            playSound(AppSoundEffect.TAP)
                            showSaveConfirmDialog = true
                        }
                    },
                    onDismiss = {
                        playSound(AppSoundEffect.TAP)
                        triggerCloseCurtain()
                    },
                    closeTestTag = "home_showcase_exit_button",
                    ownerTestTag = "home_showcase_owner_pill",
                    saveTestTag = "home_showcase_download_button"
                )
            }

            HeartCurtainTransitionOverlay(
                direction = curtainDirection,
                onHalfway = {
                    isContentRevealed = curtainDirection == "ENTER"
                },
                onFinished = {
                    val finishedDir = curtainDirection
                    curtainDirection = null
                    if (finishedDir == "EXIT") {
                        onDismiss()
                    }
                },
                testTag = "home_heart_curtain_overlay"
            )
        }
    }

    if (showSaveConfirmDialog && currentCover != null) {
        AlertDialog(
            onDismissRequest = { if (!isSaving) showSaveConfirmDialog = false },
            title = { Text(confirmSaveTitle) },
            text = { Text(confirmSaveBody) },
            confirmButton = {
                CircularConfirmButton(
                    text = confirmSaveYesText,
                    enabled = !isSaving,
                    onClick = {
                        showSaveConfirmDialog = false
                        executeSavePhoto()
                    }
                )
            },
            dismissButton = {
                CircularCancelButton(
                    text = confirmSaveCancelText,
                    onClick = { if (!isSaving) showSaveConfirmDialog = false }
                )
            }
        )
    }
}

@Composable
fun VideoPlayerDialog(
    videoModel: Any,
    ownerName: String? = null,
    onOwnerClick: (() -> Unit)? = null,
    closeText: String = "Close",
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val playSound = LocalSoundEffects.current
    var mediaPlayer by remember { mutableStateOf<MediaPlayer?>(null) }
    var attachedSurface by remember { mutableStateOf<AndroidSurface?>(null) }
    var isPlaying by remember { mutableStateOf(true) }
    var isPrepared by remember { mutableStateOf(false) }
    var isMuted by remember { mutableStateOf(false) }
    var isLooping by remember { mutableStateOf(true) }
    var playbackSpeed by remember { mutableFloatStateOf(1.0f) }
    var showSpeedMenu by remember { mutableStateOf(false) }
    val speedOptions = remember {
        listOf(0.25f, 0.50f, 0.75f, 1.0f, 1.25f, 1.50f, 1.75f, 2.0f, 2.25f, 2.50f, 2.75f, 3.0f)
    }
    var currentMs by remember { mutableIntStateOf(0) }
    var durationMs by remember { mutableIntStateOf(1) }
    var isSeeking by remember { mutableStateOf(false) }
    var videoAspectRatio by remember { mutableFloatStateOf(16f / 9f) }
    var showHud by remember { mutableStateOf(true) }

    val scope = rememberCoroutineScope()
    val scaleAnim = remember { Animatable(1f) }
    val offsetAnim = remember { Animatable(Offset.Zero, Offset.VectorConverter) }
    var containerSize by remember { mutableStateOf(IntSize.Zero) }
    var curtainDirection by remember { mutableStateOf<String?>("ENTER") }
    var isContentRevealed by remember { mutableStateOf(false) }

    fun formatSpeedLabel(s: Float): String = when (s) {
        1.0f -> "1"
        2.0f -> "2"
        3.0f -> "3"
        else -> String.format(Locale.US, "%.2f", s)
    }

    fun applyPlaybackSpeed(mp: MediaPlayer?, speed: Float) {
        if (mp != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            runCatching {
                val wasPlaying = mp.isPlaying
                mp.playbackParams = mp.playbackParams.setSpeed(speed)
                if (!wasPlaying && mp.isPlaying) {
                    mp.pause()
                    isPlaying = false
                }
            }
        }
    }

    val triggerCloseCurtain: () -> Unit = {
        if (curtainDirection != "EXIT") {
            runCatching {
                if (mediaPlayer?.isPlaying == true) mediaPlayer?.pause()
            }
            isPlaying = false
            curtainDirection = "EXIT"
        }
    }

    var isDisposed by remember(videoModel) { mutableStateOf(false) }

    fun releasePlayer() {
        val mp = mediaPlayer
        val surf = attachedSurface
        val wasPrepared = isPrepared
        mediaPlayer = null
        attachedSurface = null
        isPrepared = false
        if (mp != null) {
            runCatching {
                if (wasPrepared && mp.isPlaying) mp.stop()
            }
            runCatching { mp.setSurface(null) }
            runCatching { mp.reset() }
            runCatching { mp.release() }
        }
        runCatching { surf?.release() }
    }

    DisposableEffect(videoModel) {
        onDispose {
            isDisposed = true
            releasePlayer()
        }
    }

    LaunchedEffect(mediaPlayer, isPlaying, isPrepared, isSeeking) {
        while (isActive && isPrepared && !isSeeking) {
            runCatching {
                val mp = mediaPlayer ?: return@runCatching
                currentMs = mp.currentPosition.coerceIn(0, durationMs.coerceAtLeast(1))
                isPlaying = mp.isPlaying
            }
            delay(250L)
        }
    }

    fun formatDurationMs(ms: Int): String {
        val totalSec = (ms / 1000).coerceAtLeast(0)
        val mins = totalSec / 60
        val secs = totalSec % 60
        return String.format(Locale.US, "%d:%02d", mins, secs)
    }

    FullscreenOverlaySurface(
        onDismissRequest = triggerCloseCurtain,
        opaqueBlackBackground = isContentRevealed
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .onSizeChanged { containerSize = it }
                .background(if (isContentRevealed) Color.Black else Color.Transparent)
                .clipToBounds()
                .then(
                    if (isContentRevealed) {
                        Modifier
                            .pointerInput(Unit) {
                                detectTransformGestures { _, pan, zoom, _ ->
                                    val nextScale = (scaleAnim.value * zoom).coerceIn(1f, 8f)
                                    val rawOffset = if (nextScale > 1f) {
                                        Offset(offsetAnim.value.x + pan.x, offsetAnim.value.y + pan.y)
                                    } else {
                                        Offset.Zero
                                    }
                                    val sz = if (containerSize.width > 0 && containerSize.height > 0) containerSize else size
                                    val nextOffset = clampZoomOffset(rawOffset, nextScale, sz)
                                    scope.launch {
                                        scaleAnim.snapTo(nextScale)
                                        offsetAnim.snapTo(nextOffset)
                                    }
                                }
                            }
                            .pointerInput(Unit) {
                                detectTapGestures(
                                    onTap = { showHud = !showHud },
                                    onDoubleTap = { tapOffset ->
                                        scope.launch {
                                            if (scaleAnim.value > 1.25f) {
                                                val zoomJob = launch {
                                                    scaleAnim.animateTo(
                                                        1f,
                                                        tween(280, easing = FastOutSlowInEasing)
                                                    )
                                                }
                                                val panJob = launch {
                                                    offsetAnim.animateTo(
                                                        Offset.Zero,
                                                        tween(280, easing = FastOutSlowInEasing)
                                                    )
                                                }
                                                zoomJob.join()
                                                panJob.join()
                                            } else {
                                                val targetScale = 3.2f
                                                val sz = if (containerSize.width > 0 && containerSize.height > 0) containerSize else size
                                                val dx = tapOffset.x - sz.width / 2f
                                                val dy = tapOffset.y - sz.height / 2f
                                                val targetOffset = clampZoomOffset(
                                                    Offset(-dx * (targetScale - 1f), -dy * (targetScale - 1f)),
                                                    targetScale,
                                                    sz
                                                )
                                                val zoomJob = launch {
                                                    scaleAnim.animateTo(
                                                        targetScale,
                                                        tween(280, easing = FastOutSlowInEasing)
                                                    )
                                                }
                                                val panJob = launch {
                                                    offsetAnim.animateTo(
                                                        targetOffset,
                                                        tween(280, easing = FastOutSlowInEasing)
                                                    )
                                                }
                                                zoomJob.join()
                                                panJob.join()
                                            }
                                        }
                                    }
                                )
                            }
                    } else {
                        Modifier
                    }
                ),
            contentAlignment = Alignment.Center
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer(
                        alpha = if (isContentRevealed) 1f else 0f,
                        scaleX = scaleAnim.value,
                        scaleY = scaleAnim.value,
                        translationX = offsetAnim.value.x,
                        translationY = offsetAnim.value.y
                    ),
                contentAlignment = Alignment.Center
            ) {
                val aspect = videoAspectRatio.coerceIn(0.3f, 3.0f)
                val availW = maxWidth
                val availH = maxHeight
                val targetW: androidx.compose.ui.unit.Dp
                val targetH: androidx.compose.ui.unit.Dp
                if (availW / aspect <= availH) {
                    targetW = availW
                    targetH = availW / aspect
                } else {
                    targetH = availH
                    targetW = availH * aspect
                }
                Box(
                    modifier = Modifier
                        .width(targetW)
                        .height(targetH),
                    contentAlignment = Alignment.Center
                ) {
                AndroidView(
                    factory = { ctx ->
                        TextureView(ctx).apply {
                            surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                                override fun onSurfaceTextureAvailable(
                                    surfaceTexture: android.graphics.SurfaceTexture,
                                    width: Int,
                                    height: Int
                                ) {
                                    if (isDisposed || curtainDirection == "EXIT") return
                                    releasePlayer()
                                    val surf = AndroidSurface(surfaceTexture)
                                    attachedSurface = surf
                                    val mp = MediaPlayer().apply {
                                        this.isLooping = isLooping
                                        setSurface(surf)
                                        setOnVideoSizeChangedListener { _, vw, vh ->
                                            if (vw > 0 && vh > 0) {
                                                videoAspectRatio = vw.toFloat() / vh.toFloat()
                                            }
                                        }
                                        setOnCompletionListener {
                                            if (!isLooping) {
                                                isPlaying = false
                                                currentMs = 0
                                            }
                                        }
                                        setOnPreparedListener { player ->
                                            if (isDisposed || mediaPlayer !== player) {
                                                runCatching { player.setSurface(null) }
                                                runCatching { player.reset() }
                                                runCatching { player.release() }
                                                return@setOnPreparedListener
                                            }
                                            isPrepared = true
                                            durationMs = player.duration.coerceAtLeast(1)
                                            player.isLooping = isLooping
                                            player.setVolume(
                                                if (isMuted) 0f else 1f,
                                                if (isMuted) 0f else 1f
                                            )
                                            applyPlaybackSpeed(player, playbackSpeed)
                                            if (curtainDirection != "EXIT") {
                                                player.start()
                                                isPlaying = true
                                            }
                                        }
                                    }
                                    val sourceSet = runCatching {
                                        when (videoModel) {
                                            is File -> mp.setDataSource(videoModel.absolutePath)
                                            is Uri -> mp.setDataSource(ctx, videoModel)
                                            is String -> {
                                                val f = File(videoModel)
                                                if (f.exists()) mp.setDataSource(f.absolutePath)
                                                else mp.setDataSource(ctx, videoModel.toUri())
                                            }
                                            else -> error("Unsupported video model")
                                        }
                                        mp.prepareAsync()
                                    }.isSuccess
                                    if (sourceSet) {
                                        mediaPlayer = mp
                                    } else {
                                        runCatching { mp.setSurface(null) }
                                        runCatching { mp.reset() }
                                        runCatching { mp.release() }
                                        if (attachedSurface === surf) {
                                            attachedSurface = null
                                        }
                                        runCatching { surf.release() }
                                    }
                                }

                                override fun onSurfaceTextureSizeChanged(
                                    surface: android.graphics.SurfaceTexture,
                                    width: Int,
                                    height: Int
                                ) {}

                                override fun onSurfaceTextureDestroyed(
                                    surface: android.graphics.SurfaceTexture
                                ): Boolean {
                                    isDisposed = true
                                    releasePlayer()
                                    return true
                                }

                                override fun onSurfaceTextureUpdated(
                                    surface: android.graphics.SurfaceTexture
                                ) {}
                            }
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )
                }
            }

            if (isContentRevealed && !isPrepared) {
                CircularProgressIndicator(color = Color.White)
            }

            AnimatedVisibility(
                visible = isContentRevealed && showHud && scaleAnim.value <= 1.05f,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.fillMaxSize()
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    // Enforce physical Top-Right (TopEnd under Ltr) for the circular Close button
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
                                .padding(horizontal = 16.dp, vertical = 14.dp)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = Color.Black.copy(alpha = 0.60f),
                                border = BorderStroke(1.5.dp, Color.White.copy(alpha = 0.85f)),
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .minimumInteractiveComponentSize()
                                    .size(46.dp)
                                    .clickable(role = Role.Button) {
                                        playSound(AppSoundEffect.TAP)
                                        triggerCloseCurtain()
                                    }
                                    .semantics { this.contentDescription = closeText }
                                    .testTag("video_player_close_btn")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = closeText,
                                        tint = Color.White,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }
                        }
                    }

                    // Bottom Playback Controls + Owner pill
                    Surface(
                        color = Color.Black.copy(alpha = 0.72f),
                        shape = RoundedCornerShape(24.dp),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .navigationBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 20.dp)
                            .fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = formatDurationMs(currentMs),
                                        color = Color.White,
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                    Slider(
                                        value = currentMs.toFloat(),
                                        onValueChange = { next ->
                                            isSeeking = true
                                            currentMs = next.toInt()
                                        },
                                        onValueChangeFinished = {
                                            runCatching { mediaPlayer?.seekTo(currentMs) }
                                            isSeeking = false
                                        },
                                        valueRange = 0f..durationMs.toFloat().coerceAtLeast(1f),
                                        colors = SliderDefaults.colors(
                                            thumbColor = Color.White,
                                            activeTrackColor = MaterialTheme.colorScheme.primary,
                                            inactiveTrackColor = Color.White.copy(alpha = 0.30f)
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("video_player_seekbar")
                                    )
                                    Text(
                                        text = formatDurationMs(durationMs),
                                        color = Color.White.copy(alpha = 0.85f),
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                            }

                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Surface(
                                        shape = CircleShape,
                                        color = Color.White.copy(alpha = 0.08f),
                                        border = BorderStroke(1.25.dp, Color.White.copy(alpha = 0.45f)),
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .size(42.dp)
                                            .clickable(role = Role.Button) {
                                                val target = (currentMs - 10_000).coerceAtLeast(0)
                                                currentMs = target
                                                runCatching { mediaPlayer?.seekTo(target) }
                                            }
                                            .testTag("video_player_replay10_btn")
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Default.Replay10,
                                                contentDescription = "Replay 10s",
                                                tint = Color.White,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }
                                    Surface(
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.primary,
                                        border = BorderStroke(1.25.dp, Color.White.copy(alpha = 0.85f)),
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .size(42.dp)
                                            .clickable(enabled = isPrepared, role = Role.Button) {
                                                playSound(AppSoundEffect.TAP)
                                                val mp = mediaPlayer ?: return@clickable
                                                if (mp.isPlaying) {
                                                    mp.pause()
                                                    isPlaying = false
                                                } else {
                                                    mp.start()
                                                    applyPlaybackSpeed(mp, playbackSpeed)
                                                    isPlaying = true
                                                }
                                            }
                                            .testTag("video_player_play_pause_btn")
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                                contentDescription = if (isPlaying) "Pause" else "Play",
                                                tint = Color.White,
                                                modifier = Modifier.size(22.dp)
                                            )
                                        }
                                    }
                                    Surface(
                                        shape = CircleShape,
                                        color = Color.White.copy(alpha = 0.08f),
                                        border = BorderStroke(1.25.dp, Color.White.copy(alpha = 0.45f)),
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .size(42.dp)
                                            .clickable(role = Role.Button) {
                                                val target = (currentMs + 10_000).coerceAtMost(durationMs)
                                                currentMs = target
                                                runCatching { mediaPlayer?.seekTo(target) }
                                            }
                                            .testTag("video_player_forward10_btn")
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Default.Forward10,
                                                contentDescription = "Forward 10s",
                                                tint = Color.White,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }
                                    Surface(
                                        shape = CircleShape,
                                        color = if (isMuted) Color(0xFFFFB3C1).copy(alpha = 0.22f) else Color.White.copy(alpha = 0.08f),
                                        border = BorderStroke(
                                            1.25.dp,
                                            if (isMuted) Color(0xFFFFB3C1) else Color.White.copy(alpha = 0.45f)
                                        ),
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .size(42.dp)
                                            .clickable(role = Role.Switch) {
                                                val nextMuted = !isMuted
                                                isMuted = nextMuted
                                                val vol = if (nextMuted) 0f else 1f
                                                runCatching { mediaPlayer?.setVolume(vol, vol) }
                                            }
                                            .testTag("video_player_mute_btn")
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = if (isMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                                                contentDescription = "Mute",
                                                tint = Color.White,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }
                                    Surface(
                                        shape = CircleShape,
                                        color = if (isLooping) Color(0xFFFFB3C1).copy(alpha = 0.22f) else Color.White.copy(alpha = 0.08f),
                                        border = BorderStroke(
                                            1.25.dp,
                                            if (isLooping) Color(0xFFFFB3C1) else Color.White.copy(alpha = 0.45f)
                                        ),
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .size(42.dp)
                                            .clickable(role = Role.Switch) {
                                                val nextLoop = !isLooping
                                                isLooping = nextLoop
                                                runCatching { mediaPlayer?.isLooping = nextLoop }
                                            }
                                            .testTag("video_player_loop_btn")
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Default.Repeat,
                                                contentDescription = "Loop",
                                                tint = Color.White,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }
                                    Box {
                                        Surface(
                                            shape = CircleShape,
                                            color = if (playbackSpeed != 1.0f) Color(0xFFFFB3C1).copy(alpha = 0.22f) else Color.White.copy(alpha = 0.08f),
                                            border = BorderStroke(
                                                1.25.dp,
                                                if (playbackSpeed != 1.0f) Color(0xFFFFB3C1) else Color.White.copy(alpha = 0.45f)
                                            ),
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .size(width = 52.dp, height = 42.dp)
                                                .clickable(role = Role.Button) { showSpeedMenu = true }
                                                .testTag("video_player_speed_btn")
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Text(
                                                    text = "${formatSpeedLabel(playbackSpeed)}x",
                                                    color = Color.White,
                                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                                    maxLines = 1
                                                )
                                            }
                                        }
                                        DropdownMenu(
                                            expanded = showSpeedMenu,
                                            onDismissRequest = { showSpeedMenu = false }
                                        ) {
                                            speedOptions.forEach { spd ->
                                                DropdownMenuItem(
                                                    text = {
                                                        Text(
                                                            text = "${formatSpeedLabel(spd)}x",
                                                            fontWeight = if (spd == playbackSpeed) FontWeight.Bold else FontWeight.Normal,
                                                            color = if (spd == playbackSpeed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                                        )
                                                    },
                                                    onClick = {
                                                        playbackSpeed = spd
                                                        applyPlaybackSpeed(mediaPlayer, spd)
                                                        showSpeedMenu = false
                                                    }
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            if (!ownerName.isNullOrBlank()) {
                                Surface(
                                    color = Color.White.copy(alpha = 0.14f),
                                    shape = CircleShape,
                                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.55f)),
                                    modifier = Modifier
                                        .then(
                                            if (onOwnerClick != null) {
                                                Modifier
                                                    .minimumInteractiveComponentSize()
                                                    .clickable(role = Role.Button) {
                                                        playSound(AppSoundEffect.TAP)
                                                        onOwnerClick()
                                                    }
                                            } else Modifier
                                        )
                                        .testTag("video_player_owner_badge")
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Person,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Text(
                                            text = ownerName,
                                            color = Color.White,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            HeartCurtainTransitionOverlay(
                direction = curtainDirection,
                onHalfway = {
                    isContentRevealed = curtainDirection == "ENTER"
                },
                onFinished = {
                    val finishedDir = curtainDirection
                    curtainDirection = null
                    if (finishedDir == "EXIT") {
                        onDismiss()
                    }
                },
                testTag = "video_player_heart_curtain_overlay"
            )
        }
    }
}

@Composable
fun HeartViewerOverlayControls(
    ownerName: String?,
    onOwnerClick: (() -> Unit)?,
    closeText: String,
    saveText: String,
    isSaving: Boolean,
    onSavePhoto: () -> Unit,
    onDismiss: () -> Unit,
    closeTestTag: String = "viewer_close_heart_button",
    ownerTestTag: String = "viewer_owner_badge",
    saveTestTag: String = "viewer_save_photo_button"
) {
    val primaryColor = MaterialTheme.colorScheme.primary

    Box(modifier = Modifier.fillMaxSize()) {
        // Enforce physical Right (TopEnd) for clean circular X Close Button
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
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
                        .testTag(closeTestTag)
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
                    color = Color.Black.copy(alpha = 0.62f),
                    shape = CircleShape,
                    border = androidx.compose.foundation.BorderStroke(1.2.dp, Color.White.copy(alpha = 0.78f)),
                    shadowElevation = 4.dp,
                    modifier = Modifier
                        .then(
                            if (onOwnerClick != null) {
                                Modifier
                                    .minimumInteractiveComponentSize()
                                    .clickable(role = Role.Button, onClick = onOwnerClick)
                            } else {
                                Modifier
                            }
                        )
                        .testTag(ownerTestTag)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Person,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = ownerName,
                            color = Color.White,
                            maxLines = 1,
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                        )
                    }
                }
            }

            Surface(
                color = primaryColor.copy(alpha = 0.92f),
                shape = CircleShape,
                shadowElevation = 6.dp,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clickable(enabled = !isSaving, role = Role.Button, onClick = onSavePhoto)
                    .testTag(saveTestTag)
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

@Composable
fun ImmersiveDialogWindowEffect(opaqueBlackBackground: Boolean = false) {
    val view = LocalView.current
    val dialogWindow = (view.parent as? DialogWindowProvider)?.window
    val setFullscreenOverlay = LocalSetFullscreenOverlay.current

    fun clearHierarchyPadding(startView: View, decor: View) {
        var cur: View? = startView
        while (cur != null) {
            cur.setPadding(0, 0, 0, 0)
            cur.fitsSystemWindows = false
            if (cur === decor) break
            cur = cur.parent as? View
        }
        decor.findViewById<View>(android.R.id.content)?.let { content ->
            content.setPadding(0, 0, 0, 0)
            content.fitsSystemWindows = false
            val lp = content.layoutParams
            if (lp != null &&
                (lp.width != WindowManager.LayoutParams.MATCH_PARENT ||
                    lp.height != WindowManager.LayoutParams.MATCH_PARENT)
            ) {
                lp.width = WindowManager.LayoutParams.MATCH_PARENT
                lp.height = WindowManager.LayoutParams.MATCH_PARENT
                content.layoutParams = lp
            }
        }
    }

    fun applyTrueFullscreen(win: android.view.Window) {
        val bgColor = if (opaqueBlackBackground) {
            android.graphics.Color.BLACK
        } else {
            android.graphics.Color.TRANSPARENT
        }
        win.setDimAmount(0f)
        win.clearFlags(
            WindowManager.LayoutParams.FLAG_DIM_BEHIND or
                WindowManager.LayoutParams.FLAG_LAYOUT_INSET_DECOR or
                WindowManager.LayoutParams.FLAG_FORCE_NOT_FULLSCREEN
        )
        win.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(bgColor))
        win.setGravity(Gravity.FILL)
        win.setLayout(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT
        )
        @Suppress("DEPRECATION")
        win.addFlags(
            WindowManager.LayoutParams.FLAG_FULLSCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS
        )
        val decor = win.decorView
        clearHierarchyPadding(view, decor)
        WindowCompat.setDecorFitsSystemWindows(win, false)
        ViewCompat.setOnApplyWindowInsetsListener(decor) { v, _ ->
            v.setPadding(0, 0, 0, 0)
            clearHierarchyPadding(view, decor)
            WindowInsetsCompat.CONSUMED
        }
        win.attributes = win.attributes.apply {
            gravity = Gravity.FILL
            x = 0
            y = 0
            horizontalMargin = 0f
            verticalMargin = 0f
            width = WindowManager.LayoutParams.MATCH_PARENT
            height = WindowManager.LayoutParams.MATCH_PARENT
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                } else {
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                fitInsetsTypes = 0
                fitInsetsSides = 0
                isFitInsetsIgnoringVisibility = true
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            win.isStatusBarContrastEnforced = false
            win.isNavigationBarContrastEnforced = false
        }
        @Suppress("DEPRECATION")
        if (Build.VERSION.SDK_INT < 35) {
            win.statusBarColor = bgColor
            win.navigationBarColor = bgColor
        }
        val ctrl = WindowCompat.getInsetsController(win, decor)
        ctrl.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        ctrl.hide(WindowInsetsCompat.Type.systemBars())
        ViewCompat.requestApplyInsets(decor)
    }

    SideEffect {
        val win = dialogWindow ?: return@SideEffect
        applyTrueFullscreen(win)
    }

    DisposableEffect(Unit) {
        setFullscreenOverlay(true)
        onDispose {
            setFullscreenOverlay(false)
        }
    }

    DisposableEffect(dialogWindow, view, opaqueBlackBackground) {
        val win = dialogWindow
        if (win != null) {
            view.post { applyTrueFullscreen(win) }
        }
        val listener = android.view.ViewTreeObserver.OnWindowFocusChangeListener { hasFocus ->
            if (hasFocus && win != null) {
                applyTrueFullscreen(win)
            }
        }
        view.viewTreeObserver.addOnWindowFocusChangeListener(listener)
        onDispose {
            view.viewTreeObserver.removeOnWindowFocusChangeListener(listener)
            if (win != null) {
                ViewCompat.setOnApplyWindowInsetsListener(win.decorView, null)
            }
        }
    }
}
