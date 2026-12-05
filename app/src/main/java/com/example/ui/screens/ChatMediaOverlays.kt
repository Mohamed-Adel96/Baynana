package com.example.ui.screens

import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.CameraFront
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.VolumeUp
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import com.example.core.p2p.VoiceCallStatus
import com.example.ui.i18n.AppStrings
import com.example.ui.theme.HeartGlow
import com.example.ui.theme.SoftSageOnline
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale
import java.util.concurrent.Executors

@Composable
fun VoiceCallOverlay(
    strings: AppStrings,
    partnerName: String,
    partnerAvatarPath: String? = null,
    callStatus: VoiceCallStatus,
    isMuted: Boolean,
    isSpeakerOn: Boolean,
    onAnswer: () -> Unit,
    onEndOrReject: () -> Unit,
    onToggleMute: () -> Unit,
    onToggleSpeaker: () -> Unit
) {
    if (callStatus == VoiceCallStatus.IDLE) return

    val avatarFile = partnerAvatarPath?.let { File(it) }?.takeIf { it.exists() }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background.copy(alpha = 0.97f)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(32.dp),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(Modifier.height(24.dp))
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    modifier = Modifier
                        .size(124.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer)
                        .border(3.dp, MaterialTheme.colorScheme.primary, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    if (avatarFile != null) {
                        AsyncImage(
                            model = avatarFile,
                            contentDescription = partnerName,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Text(
                            text = partnerName.trim().take(1).uppercase(Locale.getDefault()).ifEmpty { "♡" },
                            style = MaterialTheme.typography.displayMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                Spacer(Modifier.height(20.dp))
                Text(
                    text = partnerName,
                    style = MaterialTheme.typography.displayMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = when (callStatus) {
                        VoiceCallStatus.OUTGOING_RINGING -> strings.callRingingLabel
                        VoiceCallStatus.INCOMING_RINGING -> strings.callRingingIn
                        VoiceCallStatus.ACTIVE -> strings.callActive
                        VoiceCallStatus.IDLE -> ""
                    },
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(24.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (callStatus == VoiceCallStatus.ACTIVE) {
                    IconButton(
                        onClick = onToggleMute,
                        modifier = Modifier
                            .size(60.dp)
                            .clip(CircleShape)
                            .background(
                                if (isMuted) MaterialTheme.colorScheme.primaryContainer
                                else MaterialTheme.colorScheme.surfaceVariant
                            )
                            .testTag("call_mute_button")
                    ) {
                        Icon(
                            if (isMuted) Icons.Default.MicOff else Icons.Default.Mic,
                            contentDescription = strings.muteMic
                        )
                    }
                }

                if (callStatus == VoiceCallStatus.INCOMING_RINGING) {
                    Button(
                        onClick = onAnswer,
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(containerColor = SoftSageOnline),
                        modifier = Modifier
                            .size(72.dp)
                            .testTag("call_answer_button")
                    ) {
                        Icon(Icons.Default.Call, contentDescription = strings.answerCall, tint = Color.White)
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

                if (callStatus == VoiceCallStatus.ACTIVE) {
                    IconButton(
                        onClick = onToggleSpeaker,
                        modifier = Modifier
                            .size(60.dp)
                            .clip(CircleShape)
                            .background(
                                if (isSpeakerOn) MaterialTheme.colorScheme.primaryContainer
                                else MaterialTheme.colorScheme.surfaceVariant
                            )
                            .testTag("call_speaker_button")
                    ) {
                        Icon(Icons.Default.VolumeUp, contentDescription = strings.speakerOn)
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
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
                                val provider = future.get()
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
                            cap.takePicture(
                                opts,
                                captureExecutor,
                                object : ImageCapture.OnImageSavedCallback {
                                    override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                                        if (tempFile.exists()) frames.add(tempFile.readBytes())
                                        done = true
                                    }
                                    override fun onError(exception: ImageCaptureException) {
                                        done = true
                                    }
                                }
                            )
                            while (!done) delay(40)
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
            TextButton(onClick = onDismiss) { Text(strings.cancelBtn) }
        }
    )
}
