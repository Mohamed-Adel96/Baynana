package com.example.ui.screens

import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ScreenShare
import androidx.compose.material.icons.automirrored.filled.StopScreenShare
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.CameraFront
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.VideocamOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.graphics.scale
import coil.compose.AsyncImage
import com.example.core.p2p.VoiceCallStatus
import com.example.ui.components.CircularCancelButton
import com.example.ui.components.CircularConfirmButton
import com.example.ui.i18n.AppStrings
import com.example.ui.theme.HeartGlow
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicLong

@Composable
fun VoiceCallOverlay(
    strings: AppStrings,
    partnerName: String,
    partnerAvatarPath: String? = null,
    isPartnerOnline: Boolean = true,
    callStatus: VoiceCallStatus,
    callStartedAtMs: Long = 0L,
    isCallRingbackActive: Boolean = false,
    isVideoCall: Boolean,
    isLocalVideoEnabled: Boolean,
    isRemoteVideoEnabled: Boolean,
    isScreenSharing: Boolean = false,
    isFrontCamera: Boolean,
    remoteVideoFrame: ByteArray?,
    isMuted: Boolean,
    isSpeakerOn: Boolean,
    onAnswer: () -> Unit,
    onEndOrReject: () -> Unit,
    onToggleMute: () -> Unit,
    onToggleSpeaker: () -> Unit,
    onToggleVideo: () -> Unit,
    onSwitchCamera: () -> Unit,
    onStartScreenShare: () -> Unit = {},
    onStopScreenShare: () -> Unit = {},
    onLocalVideoFrame: (ByteArray, Long) -> Unit
) {
    if (callStatus == VoiceCallStatus.IDLE) return

    var elapsedSeconds by remember(callStatus, callStartedAtMs) { mutableLongStateOf(0L) }
    LaunchedEffect(callStatus, callStartedAtMs) {
        if (callStatus != VoiceCallStatus.ACTIVE) {
            elapsedSeconds = 0L
            return@LaunchedEffect
        }
        val baseStart = if (callStartedAtMs > 0L) callStartedAtMs else System.currentTimeMillis()
        while (true) {
            elapsedSeconds = ((System.currentTimeMillis() - baseStart).coerceAtLeast(0L)) / 1000L
            delay(1000L)
        }
    }
    val formattedDuration = remember(elapsedSeconds) {
        val mins = elapsedSeconds / 60L
        val secs = elapsedSeconds % 60L
        String.format(Locale.US, "%02d:%02d", mins, secs)
    }
    val remoteBitmap = remember(remoteVideoFrame) {
        remoteVideoFrame?.let { bytes ->
            runCatching {
                val opts = android.graphics.BitmapFactory.Options().apply {
                    inPreferredConfig = android.graphics.Bitmap.Config.ARGB_8888
                }
                android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
            }
                .getOrNull()
                ?.asImageBitmap()
        }
    }
    val isVideoActive = isLocalVideoEnabled || isRemoteVideoEnabled || isScreenSharing
    val showAudioTimer = callStatus == VoiceCallStatus.ACTIVE && !isVideoActive
    val activeRemoteBitmap = if (callStatus == VoiceCallStatus.ACTIVE && isRemoteVideoEnabled) remoteBitmap else null
    val isRemoteVideoShowing = activeRemoteBitmap != null
    var showVideoHud by remember(callStatus, isVideoActive) { mutableStateOf(true) }
    var hudInteractionTick by remember { mutableLongStateOf(0L) }
    var autoHideDoneForCurrentVideo by remember(callStatus, isRemoteVideoShowing) { mutableStateOf(false) }

    LaunchedEffect(isVideoActive, isRemoteVideoShowing, callStatus) {
        if (!isVideoActive || !isRemoteVideoShowing || callStatus != VoiceCallStatus.ACTIVE) {
            showVideoHud = true
        } else if (!autoHideDoneForCurrentVideo) {
            // Partner's video is now visible — hide controls after 1 second
            delay(1000L)
            autoHideDoneForCurrentVideo = true
            showVideoHud = false
        }
    }
    LaunchedEffect(showVideoHud, isRemoteVideoShowing, isVideoActive, callStatus, hudInteractionTick) {
        if (callStatus == VoiceCallStatus.ACTIVE && isVideoActive && isRemoteVideoShowing && showVideoHud && autoHideDoneForCurrentVideo) {
            // After user taps screen or any button, hide again after 5 seconds of inactivity
            delay(5000L)
            showVideoHud = false
        }
    }
    var showScreenShareConfirmDialog by remember { mutableStateOf(false) }

    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val avatarFile = partnerAvatarPath?.let { File(it) }?.takeIf { it.exists() }

    DisposableEffect(context) {
        val window = (context as? android.app.Activity)?.window
        window?.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose {
            window?.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }
    val videoFrameSeq = remember(callStatus == VoiceCallStatus.ACTIVE) { AtomicLong(0L) }
    var previewViewRef by remember { mutableStateOf<PreviewView?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            runCatching { analysisExecutor.shutdown() }
        }
    }

    LaunchedEffect(callStatus, isLocalVideoEnabled, isScreenSharing, isFrontCamera, previewViewRef) {
        val pv = previewViewRef ?: return@LaunchedEffect
        if (callStatus != VoiceCallStatus.ACTIVE || !isLocalVideoEnabled || isScreenSharing) {
            runCatching { ProcessCameraProvider.getInstance(context).get().unbindAll() }
            return@LaunchedEffect
        }
        val hasCam = ContextCompat.checkSelfPermission(
            context, android.Manifest.permission.CAMERA
        ) == android.content.pm.PackageManager.PERMISSION_GRANTED
        if (!hasCam) return@LaunchedEffect

        val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
        cameraProviderFuture.addListener({
            val provider = runCatching { cameraProviderFuture.get() }.getOrNull() ?: return@addListener
            val preview = Preview.Builder().build().also {
                it.surfaceProvider = pv.surfaceProvider
            }
            val resolutionSelector = androidx.camera.core.resolutionselector.ResolutionSelector.Builder()
                .setResolutionStrategy(
                    androidx.camera.core.resolutionselector.ResolutionStrategy(
                        android.util.Size(640, 480),
                        androidx.camera.core.resolutionselector.ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER
                    )
                )
                .build()
            val analysis = androidx.camera.core.ImageAnalysis.Builder()
                .setResolutionSelector(resolutionSelector)
                .setBackpressureStrategy(androidx.camera.core.ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .build()
            analysis.setAnalyzer(analysisExecutor) { imageProxy ->
                try {
                    val bmp = imageProxy.toBitmap()
                    val rot = imageProxy.imageInfo.rotationDegrees.toFloat()
                    val transformed = if (rot != 0f) {
                        val matrix = android.graphics.Matrix().apply { postRotate(rot) }
                        android.graphics.Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, matrix, true)
                    } else bmp
                    val maxDim = 480f
                    val scale = minOf(maxDim / transformed.width.coerceAtLeast(1), maxDim / transformed.height.coerceAtLeast(1), 1f)
                    val scaled = if (scale < 1f) {
                        transformed.scale(
                            (transformed.width * scale).toInt().coerceAtLeast(1),
                            (transformed.height * scale).toInt().coerceAtLeast(1)
                        )
                    } else transformed
                    val baos = java.io.ByteArrayOutputStream()
                    scaled.compress(android.graphics.Bitmap.CompressFormat.JPEG, 76, baos)
                    if (scaled !== transformed) scaled.recycle()
                    if (transformed !== bmp) transformed.recycle()
                    bmp.recycle()
                    onLocalVideoFrame(baos.toByteArray(), videoFrameSeq.getAndIncrement())
                } catch (_: Throwable) {
                } finally {
                    imageProxy.close()
                }
            }
            val primarySelector = if (isFrontCamera) {
                CameraSelector.DEFAULT_FRONT_CAMERA
            } else {
                CameraSelector.DEFAULT_BACK_CAMERA
            }
            val fallbackSelector = if (isFrontCamera) {
                CameraSelector.DEFAULT_BACK_CAMERA
            } else {
                CameraSelector.DEFAULT_FRONT_CAMERA
            }
            runCatching {
                provider.unbindAll()
                provider.bindToLifecycle(lifecycleOwner, primarySelector, preview, analysis)
            }.onFailure {
                runCatching {
                    provider.unbindAll()
                    provider.bindToLifecycle(lifecycleOwner, fallbackSelector, preview, analysis)
                }
            }
        }, ContextCompat.getMainExecutor(context))
    }

    val isVideoMode = if (callStatus == VoiceCallStatus.ACTIVE) isVideoActive else isVideoCall
    val statusText = when (callStatus) {
        VoiceCallStatus.OUTGOING_RINGING -> if (isCallRingbackActive) strings.callRingingLabel else strings.callConnectingLabel
        VoiceCallStatus.INCOMING_RINGING -> if (isVideoCall) strings.callRingingVideoIn else strings.callRingingIn
        VoiceCallStatus.ACTIVE -> if (isVideoMode) "" else strings.callActive
        VoiceCallStatus.IDLE -> ""
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background.copy(alpha = 0.98f)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (isVideoActive && callStatus == VoiceCallStatus.ACTIVE) {
                        Modifier.clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) {
                            showVideoHud = !showVideoHud
                            if (showVideoHud) {
                                autoHideDoneForCurrentVideo = true
                                hudInteractionTick++
                            }
                        }
                    } else {
                        Modifier
                    }
                )
        ) {
            // Remote live video feed when partner's camera or screen is active
            if (activeRemoteBitmap != null) {
                Image(
                    bitmap = activeRemoteBitmap,
                    contentDescription = partnerName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.18f))
                )
            }

            // Local CameraX Picture-in-Picture preview kept mounted while camera is enabled;
            // fades via graphicsLayer so HUD hide/show never tears down PreviewView or interrupts frame streaming.
            if (callStatus == VoiceCallStatus.ACTIVE && isLocalVideoEnabled && !isScreenSharing) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .windowInsetsPadding(WindowInsets.statusBars.union(WindowInsets.displayCutout).only(WindowInsetsSides.Top + WindowInsetsSides.End))
                        .padding(top = 14.dp, end = 18.dp)
                        .size(width = 112.dp, height = 152.dp)
                        .graphicsLayer { alpha = if (showVideoHud) 1f else 0f }
                        .clip(RoundedCornerShape(18.dp))
                        .border(2.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(18.dp))
                        .background(Color.Black)
                ) {
                    AndroidView(
                        factory = { ctx ->
                            PreviewView(ctx).apply {
                                implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                            }.also { previewViewRef = it }
                        },
                        update = { pv -> previewViewRef = pv },
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(horizontal = 24.dp, vertical = 20.dp),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Spacer(Modifier.height(12.dp))

                if (!isRemoteVideoShowing) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            modifier = Modifier
                                .size(128.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primaryContainer)
                                .border(
                                    width = 3.5.dp,
                                    color = if (isPartnerOnline) Color(0xFF22C55E) else HeartGlow,
                                    shape = CircleShape
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            if (avatarFile != null) {
                                AsyncImage(
                                    model = avatarFile,
                                    contentDescription = if (isVideoMode) strings.videoCallBtn else partnerName,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Text(
                                    text = if (isVideoMode) "♡" else partnerName.trim().take(1).uppercase(Locale.getDefault()).ifEmpty { "♡" },
                                    style = MaterialTheme.typography.displayMedium.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                        if (!isVideoMode) {
                            Spacer(Modifier.height(20.dp))
                            Text(
                                text = partnerName,
                                style = MaterialTheme.typography.displayMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.primary
                            )
                        } else {
                            Spacer(Modifier.height(14.dp))
                        }
                        if (statusText.isNotEmpty()) {
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = statusText,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        if (showAudioTimer) {
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = formattedDuration,
                                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onBackground,
                                modifier = Modifier.testTag("voice_call_duration_timer")
                            )
                        }
                        if (isScreenSharing && callStatus == VoiceCallStatus.ACTIVE) {
                            Spacer(Modifier.height(14.dp))
                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier.testTag("screen_share_active_pill")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        Icons.AutoMirrored.Filled.ScreenShare,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = strings.screenShareActiveLabel,
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    TextButton(onClick = onStopScreenShare) {
                                        Text(strings.stopScreenShareBtn)
                                    }
                                }
                            }
                        }
                    }
                } else {
                    AnimatedVisibility(
                        visible = showVideoHud,
                        enter = fadeIn(),
                        exit = fadeOut(),
                        modifier = Modifier.align(Alignment.Start)
                    ) {
                        Column(
                            horizontalAlignment = Alignment.Start,
                            modifier = Modifier.padding(top = 12.dp)
                        ) {
                            if (!isVideoMode) {
                                Surface(
                                    color = Color.Black.copy(alpha = 0.48f),
                                    shape = RoundedCornerShape(16.dp)
                                ) {
                                    Text(
                                        text = partnerName,
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                        color = Color.White,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                                    )
                                }
                            }
                            if (isScreenSharing) {
                                Spacer(Modifier.height(8.dp))
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = Color.Black.copy(alpha = 0.65f)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = strings.screenShareActiveLabel,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = Color.White
                                        )
                                        TextButton(onClick = onStopScreenShare) {
                                            Text(strings.stopScreenShareBtn, color = HeartGlow)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Complete Call Control Bar
                AnimatedVisibility(
                    visible = !isVideoActive || callStatus != VoiceCallStatus.ACTIVE || showVideoHud,
                    enter = fadeIn(),
                    exit = fadeOut()
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        if (callStatus == VoiceCallStatus.ACTIVE || callStatus == VoiceCallStatus.OUTGOING_RINGING) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconButton(
                                    onClick = {
                                        hudInteractionTick++
                                        onToggleMute()
                                    },
                                    modifier = Modifier
                                        .size(54.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (isMuted) MaterialTheme.colorScheme.primaryContainer
                                            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.92f)
                                        )
                                        .testTag("call_mute_button")
                                ) {
                                    Icon(
                                        if (isMuted) Icons.Default.MicOff else Icons.Default.Mic,
                                        contentDescription = strings.muteMic,
                                        tint = MaterialTheme.colorScheme.onSurface
                                    )
                                }

                                IconButton(
                                    onClick = {
                                        hudInteractionTick++
                                        onToggleSpeaker()
                                    },
                                    modifier = Modifier
                                        .size(54.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (isSpeakerOn) MaterialTheme.colorScheme.primaryContainer
                                            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.92f)
                                        )
                                        .testTag("call_speaker_button")
                                ) {
                                    Icon(
                                        Icons.AutoMirrored.Filled.VolumeUp,
                                        contentDescription = strings.speakerOn,
                                        tint = MaterialTheme.colorScheme.onSurface
                                    )
                                }

                                if (callStatus == VoiceCallStatus.ACTIVE) {
                                    IconButton(
                                        onClick = {
                                            hudInteractionTick++
                                            onToggleVideo()
                                        },
                                        modifier = Modifier
                                            .size(54.dp)
                                            .clip(CircleShape)
                                            .background(
                                                if (isLocalVideoEnabled) MaterialTheme.colorScheme.primaryContainer
                                                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.92f)
                                            )
                                            .testTag("call_video_toggle_button")
                                    ) {
                                        Icon(
                                            if (isLocalVideoEnabled) Icons.Default.Videocam else Icons.Default.VideocamOff,
                                            contentDescription = strings.toggleVideoLabel,
                                            tint = MaterialTheme.colorScheme.onSurface
                                        )
                                    }

                                    IconButton(
                                        onClick = {
                                            hudInteractionTick++
                                            if (isScreenSharing) onStopScreenShare()
                                            else showScreenShareConfirmDialog = true
                                        },
                                        modifier = Modifier
                                            .size(54.dp)
                                            .clip(CircleShape)
                                            .background(
                                                if (isScreenSharing) MaterialTheme.colorScheme.primaryContainer
                                                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.92f)
                                            )
                                            .testTag("call_screen_share_button")
                                    ) {
                                        Icon(
                                            if (isScreenSharing) Icons.AutoMirrored.Filled.StopScreenShare
                                            else Icons.AutoMirrored.Filled.ScreenShare,
                                            contentDescription = strings.screenShareBtn,
                                            tint = if (isScreenSharing) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }

                                if (callStatus == VoiceCallStatus.ACTIVE && isLocalVideoEnabled && !isScreenSharing) {
                                    IconButton(
                                        onClick = {
                                            hudInteractionTick++
                                            onSwitchCamera()
                                        },
                                        modifier = Modifier
                                            .size(54.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.92f))
                                            .testTag("call_switch_camera_button")
                                    ) {
                                        Icon(
                                            Icons.Default.Cameraswitch,
                                            contentDescription = strings.switchCameraLabel,
                                            tint = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(28.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (callStatus == VoiceCallStatus.INCOMING_RINGING) {
                                Button(
                                    onClick = onAnswer,
                                    shape = CircleShape,
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF22C55E)),
                                    modifier = Modifier
                                        .size(72.dp)
                                        .testTag("call_answer_button")
                                ) {
                                    Icon(
                                        if (isVideoCall) Icons.Default.Videocam else Icons.Default.Call,
                                        contentDescription = strings.answerCall,
                                        tint = Color.White
                                    )
                                }
                            }

                            Button(
                                onClick = onEndOrReject,
                                shape = CircleShape,
                                colors = ButtonDefaults.buttonColors(containerColor = HeartGlow),
                                modifier = Modifier
                                    .size(72.dp)
                                    .testTag("call_end_button")
                            ) {
                                Icon(Icons.Default.CallEnd, contentDescription = strings.endCall, tint = Color.White)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showScreenShareConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showScreenShareConfirmDialog = false },
            title = { Text(strings.screenShareConfirmTitle) },
            text = { Text(strings.screenShareConfirmBody) },
            confirmButton = {
                CircularConfirmButton(
                    text = strings.screenShareBtn,
                    onClick = {
                        showScreenShareConfirmDialog = false
                        onStartScreenShare()
                    },
                    modifier = Modifier.testTag("confirm_screen_share_btn")
                )
            },
            dismissButton = {
                CircularCancelButton(
                    text = strings.cancelBtn,
                    onClick = { showScreenShareConfirmDialog = false }
                )
            }
        )
    }
}

@Composable
fun GifSelfieCaptureDialog(
    strings: AppStrings,
    onCapturedBurst: (List<ByteArray>, String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val captureExecutor = remember { Executors.newSingleThreadExecutor() }
    var imageCapture by remember { mutableStateOf<ImageCapture?>(null) }

    val filterOptions = remember(strings) {
        listOf(
            "WARM_ROSE" to strings.gifFilterWarmRose,
            "GOLDEN_HOUR" to strings.gifFilterGoldenHour,
            "SOFT_CREAM" to strings.gifFilterSoftCream
        )
    }
    var selectedFilterKey by remember { mutableStateOf("WARM_ROSE") }
    var isCapturing by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        onDispose { runCatching { captureExecutor.shutdown() } }
    }

    val filterTint = when (selectedFilterKey) {
        "WARM_ROSE" -> Color(0x33E56B82)
        "GOLDEN_HOUR" -> Color(0x33D49B54)
        "SOFT_CREAM" -> Color(0x28FFF4EA)
        else -> Color(0x336C6574)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.gifSelfieBtn) },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(240.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .border(2.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(20.dp))
                ) {
                    AndroidView(
                        factory = { ctx ->
                            val previewView = PreviewView(ctx)
                            val future = ProcessCameraProvider.getInstance(ctx)
                            future.addListener({
                                val provider = runCatching { future.get() }.getOrNull() ?: return@addListener
                                val preview = Preview.Builder().build().also {
                                    it.surfaceProvider = previewView.surfaceProvider
                                }
                                val cap = ImageCapture.Builder()
                                    .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                                    .build()
                                imageCapture = cap
                                runCatching {
                                    provider.unbindAll()
                                    provider.bindToLifecycle(
                                        lifecycleOwner,
                                        CameraSelector.DEFAULT_FRONT_CAMERA,
                                        preview,
                                        cap
                                    )
                                }.onFailure {
                                    runCatching {
                                        provider.bindToLifecycle(
                                            lifecycleOwner,
                                            CameraSelector.DEFAULT_BACK_CAMERA,
                                            preview,
                                            cap
                                        )
                                    }
                                }
                            }, ContextCompat.getMainExecutor(ctx))
                            previewView
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(filterTint)
                    )
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    filterOptions.forEach { (key, label) ->
                        FilterChip(
                            selected = selectedFilterKey == key,
                            onClick = { selectedFilterKey = key },
                            label = { Text(label, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !isCapturing,
                shape = CircleShape,
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                modifier = Modifier
                    .padding(horizontal = 4.dp)
                    .defaultMinSize(minWidth = 104.dp, minHeight = 44.dp)
                    .height(44.dp),
                onClick = {
                    val cap = imageCapture ?: return@Button
                    isCapturing = true
                    val localizedFilterLabel = filterOptions.firstOrNull { it.first == selectedFilterKey }?.second ?: strings.gifFilterWarmRose
                    scope.launch {
                        val frames = mutableListOf<ByteArray>()
                        repeat(3) { idx ->
                            val tempFile = File(context.cacheDir, "gif_burst_$idx.jpg")
                            val opts = ImageCapture.OutputFileOptions.Builder(tempFile).build()
                            var done = false
                            val started = runCatching {
                                cap.takePicture(
                                    opts,
                                    captureExecutor,
                                    object : ImageCapture.OnImageSavedCallback {
                                        override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                                            runCatching {
                                                if (tempFile.exists()) frames.add(tempFile.readBytes())
                                            }
                                            done = true
                                        }
                                        override fun onError(exception: ImageCaptureException) {
                                            done = true
                                        }
                                    }
                                )
                                true
                            }.getOrDefault(false)
                            if (started) {
                                var waitedMs = 0
                                while (!done && waitedMs < 4000) {
                                    delay(40)
                                    waitedMs += 40
                                }
                            }
                            runCatching { tempFile.delete() }
                            delay(160)
                        }
                        onCapturedBurst(frames, localizedFilterLabel)
                        onDismiss()
                    }
                }
            ) {
                Icon(Icons.Default.CameraFront, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text(if (isCapturing) strings.gifCapturing else strings.gifSelfieBtn)
            }
        },
        dismissButton = {
            CircularCancelButton(
                text = strings.cancelBtn,
                onClick = onDismiss
            )
        }
    )
}
