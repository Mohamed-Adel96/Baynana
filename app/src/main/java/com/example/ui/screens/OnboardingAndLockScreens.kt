package com.example.ui.screens

import android.Manifest
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.util.Size
import android.view.Surface
import android.view.TextureView
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Cake
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.MenuAnchorType
import androidx.core.net.toUri
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.fragment.app.FragmentActivity
import coil.compose.AsyncImage
import com.example.R
import com.example.core.crypto.QrCodeUtils
import com.example.core.p2p.DiscoveredWifiPeer
import com.example.core.p2p.P2pUiState
import com.example.core.p2p.SasPromptState
import com.example.core.time.EpochDayUtils
import com.example.core.weather.EgyptLocationsCatalog
import com.example.ui.components.CircularCancelButton
import com.example.ui.components.CircularConfirmButton
import com.example.ui.components.ZodiacThemeIcon
import com.example.ui.components.ZoomableImageDialog
import com.example.ui.i18n.AppStrings
import com.example.ui.theme.HeartGlow
import com.example.ui.theme.SoftSageOnline
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.Executors

internal const val INTRO_PLAYBACK_SPEED = 1.50f

internal fun computeScaledVideoDurationMs(rawDurationMs: Int, speed: Float = INTRO_PLAYBACK_SPEED): Int {
    val safeRaw = rawDurationMs.coerceIn(1_000, 60_000)
    val safeSpeed = speed.coerceIn(0.5f, 4.0f)
    return (safeRaw / safeSpeed).toInt().coerceAtLeast(800)
}

internal fun computeCenterCropMatrix(
    viewWidth: Int,
    viewHeight: Int,
    videoWidth: Int,
    videoHeight: Int
): Matrix {
    val matrix = Matrix()
    if (viewWidth <= 0 || viewHeight <= 0 || videoWidth <= 0 || videoHeight <= 0) {
        return matrix
    }
    val viewAspect = viewWidth.toFloat() / viewHeight.toFloat()
    val videoAspect = videoWidth.toFloat() / videoHeight.toFloat()
    val (scaleX, scaleY) = if (viewAspect < videoAspect) {
        (videoAspect / viewAspect) to 1f
    } else {
        1f to (viewAspect / videoAspect)
    }
    matrix.setScale(scaleX, scaleY, viewWidth / 2f, viewHeight / 2f)
    return matrix
}

@Composable
fun BaynanaIntroVideoSplash(onFinished: () -> Unit) {
    val context = LocalContext.current
    val view = LocalView.current
    var finished by remember { mutableStateOf(false) }
    var preparedDurationMs by remember { mutableIntStateOf(-1) }
    var isPrepared by remember { mutableStateOf(false) }
    var isDisposed by remember { mutableStateOf(false) }
    var mediaPlayerRef by remember { mutableStateOf<MediaPlayer?>(null) }
    var surfaceRef by remember { mutableStateOf<Surface?>(null) }

    val releasePlayerSafely: () -> Unit = remember {
        {
            isDisposed = true
            val mp = mediaPlayerRef
            mediaPlayerRef = null
            if (mp != null) {
                runCatching {
                    if (isPrepared && mp.isPlaying) {
                        mp.stop()
                    }
                }
                runCatching { mp.setSurface(null) }
                runCatching { mp.release() }
            }
            isPrepared = false
            val s = surfaceRef
            surfaceRef = null
            runCatching { s?.release() }
        }
    }

    val finishOnce: () -> Unit = remember(onFinished) {
        {
            if (!finished) {
                finished = true
                runCatching {
                    val mp = mediaPlayerRef
                    if (mp != null && isPrepared && mp.isPlaying) {
                        mp.pause()
                    }
                }
                onFinished()
            }
        }
    }

    // Hide status & navigation bars cleanly without mutating WindowManager attributes mid-compose
    DisposableEffect(view, context) {
        val window = (context as? Activity)?.window
        val insetsController = window?.let { WindowCompat.getInsetsController(it, view) }
        view.post {
            runCatching {
                insetsController?.systemBarsBehavior =
                    WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                insetsController?.hide(WindowInsetsCompat.Type.systemBars())
            }
        }
        onDispose {
            view.post {
                runCatching {
                    insetsController?.show(WindowInsetsCompat.Type.systemBars())
                }
            }
        }
    }

    // Cold-start guard if the device decoder stalls or video fails to prepare quickly
    LaunchedEffect(Unit) {
        delay(3_500L)
        if (preparedDurationMs <= 0) finishOnce()
    }

    // Precision guard matching 1.50x scaled duration once video starts
    LaunchedEffect(preparedDurationMs) {
        if (preparedDurationMs > 0) {
            delay((preparedDurationMs + 900L).coerceAtMost(18_000L))
            finishOnce()
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            releasePlayerSafely()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .testTag("intro_video_splash"),
        contentAlignment = Alignment.Center
    ) {
        AndroidView(
            factory = { ctx ->
                TextureView(ctx).apply {
                    val tv = this
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                    isOpaque = true

                    var latestVideoW = 0
                    var latestVideoH = 0
                    fun updateCropTransform(w: Int, h: Int) {
                        if (!isDisposed && w > 0 && h > 0 && latestVideoW > 0 && latestVideoH > 0) {
                            tv.setTransform(computeCenterCropMatrix(w, h, latestVideoW, latestVideoH))
                        }
                    }

                    addOnLayoutChangeListener { _, left, top, right, bottom, _, _, _, _ ->
                        updateCropTransform(right - left, bottom - top)
                    }

                    surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                        override fun onSurfaceTextureAvailable(
                            st: SurfaceTexture,
                            width: Int,
                            height: Int
                        ) {
                            if (isDisposed || finished) return
                            runCatching {
                                val s = Surface(st)
                                surfaceRef = s
                                val mp = MediaPlayer().apply {
                                    setAudioAttributes(
                                        AudioAttributes.Builder()
                                            .setUsage(AudioAttributes.USAGE_MEDIA)
                                            .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE)
                                            .build()
                                    )
                                    val afdLoaded = runCatching {
                                        ctx.resources.openRawResourceFd(R.raw.baynana_intro).use { fd ->
                                            setDataSource(fd.fileDescriptor, fd.startOffset, fd.length)
                                            true
                                        }
                                    }.getOrDefault(false)
                                    if (!afdLoaded) {
                                        val rawUri = "android.resource://${ctx.packageName}/${R.raw.baynana_intro}".toUri()
                                        setDataSource(ctx, rawUri)
                                    }
                                    setSurface(s)
                                    isLooping = false
                                    setOnVideoSizeChangedListener { _, vw, vh ->
                                        if (isDisposed) return@setOnVideoSizeChangedListener
                                        latestVideoW = vw
                                        latestVideoH = vh
                                        tv.post { updateCropTransform(tv.width, tv.height) }
                                    }
                                    setOnPreparedListener { player ->
                                        if (isDisposed || finished) {
                                            runCatching { player.release() }
                                            return@setOnPreparedListener
                                        }
                                        runCatching {
                                            isPrepared = true
                                            latestVideoW = player.videoWidth
                                            latestVideoH = player.videoHeight
                                            tv.post { updateCropTransform(tv.width, tv.height) }
                                            player.start()
                                            val ok = runCatching {
                                                val params = player.playbackParams
                                                params.speed = INTRO_PLAYBACK_SPEED
                                                player.playbackParams = params
                                                true
                                            }.getOrDefault(false)
                                            val appliedSpeed = if (ok) INTRO_PLAYBACK_SPEED else 1.0f
                                            preparedDurationMs = computeScaledVideoDurationMs(
                                                rawDurationMs = player.duration,
                                                speed = appliedSpeed
                                            )
                                        }.onFailure { finishOnce() }
                                    }
                                    setOnCompletionListener { finishOnce() }
                                    setOnErrorListener { _, _, _ ->
                                        finishOnce()
                                        true
                                    }
                                    prepareAsync()
                                }
                                mediaPlayerRef = mp
                            }.onFailure {
                                post { finishOnce() }
                            }
                        }

                        override fun onSurfaceTextureSizeChanged(
                            st: SurfaceTexture,
                            width: Int,
                            height: Int
                        ) {
                            updateCropTransform(width, height)
                        }

                        override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean {
                            releasePlayerSafely()
                            return true
                        }

                        override fun onSurfaceTextureUpdated(st: SurfaceTexture) = Unit
                    }
                }
            },
            modifier = Modifier.fillMaxSize()
        )
    }
}

@Composable
fun SplashLaunchScreen(strings: AppStrings) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(
                        MaterialTheme.colorScheme.background,
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                        MaterialTheme.colorScheme.background
                    )
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(32.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(116.dp)
                    .clip(RoundedCornerShape(32.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    painter = painterResource(id = R.drawable.ic_launcher_foreground),
                    contentDescription = strings.appName,
                    modifier = Modifier.size(96.dp)
                )
            }
            Spacer(Modifier.height(18.dp))
            Text(
                text = strings.appName,
                style = MaterialTheme.typography.displayMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.primary,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = strings.tagline,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}

private enum class WalkthroughArt {
    CHAT_CALLS,
    LETTERS_MEMORIES,
    CALENDAR_NOTES,
    SECURITY_WEB
}

private data class WalkthroughSlide(
    val art: WalkthroughArt,
    val titleAr: String,
    val titleEn: String,
    val descAr: String,
    val descEn: String
)

internal fun buildBaynanaLogoHeartPath(width: Float, height: Float): Path {
    val path = Path()
    if (width <= 0f || height <= 0f) return path
    // Matches the exact normalized bezier silhouette of ic_launcher_foreground.xml
    path.moveTo(0.500f * width, 1.000f * height)
    path.cubicTo(
        0.464f * width, 1.000f * height,
        0.000f * width, 0.662f * height,
        0.000f * width, 0.311f * height
    )
    path.cubicTo(
        0.000f * width, 0.130f * height,
        0.134f * width, 0.000f * height,
        0.289f * width, 0.000f * height
    )
    path.cubicTo(
        0.381f * width, 0.000f * height,
        0.456f * width, 0.051f * height,
        0.500f * width, 0.122f * height
    )
    path.cubicTo(
        0.544f * width, 0.051f * height,
        0.619f * width, 0.000f * height,
        0.711f * width, 0.000f * height
    )
    path.cubicTo(
        0.866f * width, 0.000f * height,
        1.000f * width, 0.130f * height,
        1.000f * width, 0.311f * height
    )
    path.cubicTo(
        1.000f * width, 0.662f * height,
        0.536f * width, 1.000f * height,
        0.500f * width, 1.000f * height
    )
    path.close()
    return path
}

@Composable
private fun WalkthroughHeartLogoIllustration(art: WalkthroughArt) {
    val colors = MaterialTheme.colorScheme
    val (mainIcon, badgeIcon) = when (art) {
        WalkthroughArt.CHAT_CALLS -> Icons.AutoMirrored.Filled.Chat to Icons.Default.Wifi
        WalkthroughArt.LETTERS_MEMORIES -> Icons.Default.PhotoLibrary to Icons.Default.Favorite
        WalkthroughArt.CALENDAR_NOTES -> Icons.Default.CalendarMonth to Icons.Default.Cake
        WalkthroughArt.SECURITY_WEB -> Icons.Default.Shield to Icons.Default.Computer
    }

    Box(
        modifier = Modifier
            .size(width = 166.dp, height = 156.dp)
            .testTag("walkthrough_logo_heart_${art.name.lowercase()}"),
        contentAlignment = Alignment.Center
    ) {
        // Outer signature Baynana heart matching ic_launcher_foreground.xml
        Box(
            modifier = Modifier.size(width = 154.dp, height = 146.dp),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val outerHeart = buildBaynanaLogoHeartPath(size.width, size.height)
                drawPath(
                    path = outerHeart,
                    brush = Brush.radialGradient(
                        listOf(
                            colors.primary.copy(alpha = 0.22f),
                            colors.primaryContainer
                        )
                    )
                )
                drawPath(
                    path = outerHeart,
                    color = colors.primary.copy(alpha = 0.48f),
                    style = Stroke(
                        width = 2.2.dp.toPx(),
                        join = StrokeJoin.Round,
                        cap = StrokeCap.Round
                    )
                )
            }

            // Inner themed heart chamber holding the feature icon
            Box(
                modifier = Modifier
                    .offset(y = (-4).dp)
                    .size(width = 104.dp, height = 98.dp),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val innerHeart = buildBaynanaLogoHeartPath(size.width, size.height)
                    drawPath(
                        path = innerHeart,
                        color = colors.surface.copy(alpha = 0.90f)
                    )
                    drawPath(
                        path = innerHeart,
                        color = colors.secondaryContainer,
                        style = Stroke(
                            width = 1.6.dp.toPx(),
                            join = StrokeJoin.Round,
                            cap = StrokeCap.Round
                        )
                    )
                }
                Icon(
                    imageVector = mainIcon,
                    contentDescription = null,
                    tint = colors.primary,
                    modifier = Modifier
                        .offset(y = (-4).dp)
                        .size(38.dp)
                )
            }
        }

        // Intertwined second logo heart badge (matching the overlapping right heart in Baynana's logo)
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 2.dp, bottom = 4.dp)
                .size(width = 56.dp, height = 52.dp),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val badgeHeart = buildBaynanaLogoHeartPath(size.width, size.height)
                drawPath(
                    path = badgeHeart,
                    color = colors.secondary.copy(alpha = 0.24f),
                    style = Stroke(
                        width = 5.dp.toPx(),
                        join = StrokeJoin.Round,
                        cap = StrokeCap.Round
                    )
                )
                drawPath(
                    path = badgeHeart,
                    color = colors.secondary
                )
                drawPath(
                    path = badgeHeart,
                    color = colors.surface,
                    style = Stroke(
                        width = 2.dp.toPx(),
                        join = StrokeJoin.Round,
                        cap = StrokeCap.Round
                    )
                )
            }
            Icon(
                imageVector = badgeIcon,
                contentDescription = null,
                tint = colors.onSecondary,
                modifier = Modifier
                    .offset(y = (-2).dp)
                    .size(19.dp)
            )
        }
    }
}

@Composable
fun OnboardingWalkthroughScreen(
    strings: AppStrings,
    isArabic: Boolean,
    onContinueToProfileSetup: () -> Unit
) {
    val slides = remember {
        listOf(
            WalkthroughSlide(
                art = WalkthroughArt.CHAT_CALLS,
                titleAr = "شات ومكالمات مجانية بدون نت",
                titleEn = "Offline Chat & Voice Calls",
                descAr = "اتكلموا سوا على نفس الواي فاي أو عن بُعد عبر ZeroTier، وابعتوا فويس نوت، صور، فيديوهات، وسيلفي متحرك GIF من غير أي اشتراكات.",
                descEn = "Chat and talk over local Wi-Fi or ZeroTier with voice notes, photos, videos, and GIF selfies—zero fees."
            ),
            WalkthroughSlide(
                art = WalkthroughArt.LETTERS_MEMORIES,
                titleAr = "ذكرياتكم وجوابات الحب",
                titleEn = "Stories, Albums & Love Letters",
                descAr = "احفظوا صوركم وفيديوهاتكم في القصة والألبومات، وابعتوا جوابات حب مع موسيقى هادية وميعاد فتح متأجل.",
                descEn = "Organize photos and videos in Story & Albums, and send scheduled love letters with ambient music."
            ),
            CalendarSlide(),
            WalkthroughSlide(
                art = WalkthroughArt.SECURITY_WEB,
                titleAr = "تشفير تام ومتصفح للكمبيوتر",
                titleEn = "Paranoia C4 E2EE & Desktop Access",
                descAr = "تشفير 2048-bit مع كود تحقق 15 رقم وقفل بالبصمة ونسخ احتياطي مشفر — وكمان فتح التطبيق من متصفح الكمبيوتر بكود 5 أرقام.",
                descEn = "2048-bit end-to-end encryption, 15-digit verification, biometrics, encrypted backups, plus PIN-approved Computer Browser Mode."
            )
        )
    }

    val pagerState = rememberPagerState(pageCount = { slides.size })
    val scope = rememberCoroutineScope()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(
                        MaterialTheme.colorScheme.background,
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.32f),
                        MaterialTheme.colorScheme.background
                    )
                )
            )
            .displayCutoutPadding()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Spacer(Modifier.height(12.dp))

        HorizontalPager(
            state = pagerState,
            modifier = Modifier
                .weight(1f)
                .widthIn(max = 520.dp)
                .fillMaxWidth()
        ) { page ->
            val slide = slides[page]
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                WalkthroughHeartLogoIllustration(art = slide.art)
                Spacer(Modifier.height(28.dp))
                Text(
                    text = if (isArabic) slide.titleAr else slide.titleEn,
                    style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.primary,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(14.dp))
                Text(
                    text = if (isArabic) slide.descAr else slide.descEn,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
        }

        Column(
            modifier = Modifier
                .widthIn(max = 520.dp)
                .fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val primaryColor = MaterialTheme.colorScheme.primary
                val inactiveColor = MaterialTheme.colorScheme.outlineVariant
                repeat(slides.size) { index ->
                    val active = pagerState.currentPage == index
                    val heartW by animateDpAsState(
                        targetValue = if (active) 24.dp else 15.dp,
                        label = "walkthrough_heart_w_$index"
                    )
                    val heartH by animateDpAsState(
                        targetValue = if (active) 22.dp else 14.dp,
                        label = "walkthrough_heart_h_$index"
                    )
                    Canvas(
                        modifier = Modifier
                            .size(width = heartW, height = heartH)
                            .testTag("walkthrough_heart_indicator_$index")
                    ) {
                        val path = buildBaynanaLogoHeartPath(size.width, size.height)
                        if (active) {
                            drawPath(path = path, color = primaryColor)
                        } else {
                            drawPath(
                                path = path,
                                color = inactiveColor,
                                style = Stroke(
                                    width = 1.8.dp.toPx(),
                                    join = StrokeJoin.Round,
                                    cap = StrokeCap.Round
                                )
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(20.dp))
            val isLast = pagerState.currentPage == slides.lastIndex
            Button(
                onClick = {
                    if (isLast) {
                        onContinueToProfileSetup()
                    } else {
                        scope.launch { pagerState.animateScrollToPage(pagerState.currentPage + 1) }
                    }
                },
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("onboarding_next_or_start_button")
            ) {
                Text(
                    text = if (isLast) strings.startSpaceBtn else strings.nextBtn,
                    style = MaterialTheme.typography.titleMedium
                )
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

private fun CalendarSlide() = WalkthroughSlide(
    art = WalkthroughArt.CALENDAR_NOTES,
    titleAr = "تقويمكم والأيام المميزة",
    titleEn = "Shared Calendar & Milestones",
    descAr = "احسبوا أيامكم سوا من أول يوم، والعد التنازلي للمناسبات وأعياد الميلاد مع ملاحظاتكم المشتركة.",
    descEn = "Track Day 1 milestones, anniversaries, birthdays, countdowns, and shared notes together."
)

@Composable
fun OnboardingChoiceScreen(
    strings: AppStrings,
    isArabic: Boolean,
    onChooseProfileSetup: () -> Unit,
    onImportBackup: (uri: Uri, password: String, onResult: (Boolean) -> Unit) -> Unit,
    onImportSuccessNavigateToPairing: () -> Unit
) {
    val context = LocalContext.current
    var pendingImportUri by remember { mutableStateOf<Uri?>(null) }
    var importPassword by remember { mutableStateOf("") }
    var isImporting by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val importPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            var displayName: String? = null
            runCatching {
                context.contentResolver.query(
                    uri,
                    arrayOf(OpenableColumns.DISPLAY_NAME),
                    null,
                    null,
                    null
                )?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0) displayName = cursor.getString(idx)
                    }
                }
            }
            val pickedName = displayName
            if (pickedName != null && !pickedName.endsWith(".baynana", ignoreCase = true)) {
                errorMessage = strings.importInvalidExtMsg
                pendingImportUri = null
            } else {
                errorMessage = null
                importPassword = ""
                pendingImportUri = uri
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(
                        MaterialTheme.colorScheme.background,
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                        MaterialTheme.colorScheme.background
                    )
                )
            )
            .displayCutoutPadding()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 520.dp)
                .fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            val choiceColors = MaterialTheme.colorScheme
            Box(
                modifier = Modifier
                    .size(width = 118.dp, height = 112.dp)
                    .testTag("onboarding_choice_heart_logo"),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val outerHeart = buildBaynanaLogoHeartPath(size.width, size.height)
                    drawPath(
                        path = outerHeart,
                        brush = Brush.radialGradient(
                            listOf(
                                choiceColors.primary.copy(alpha = 0.22f),
                                choiceColors.primaryContainer
                            )
                        )
                    )
                    drawPath(
                        path = outerHeart,
                        color = choiceColors.primary.copy(alpha = 0.45f),
                        style = Stroke(
                            width = 2.dp.toPx(),
                            join = StrokeJoin.Round,
                            cap = StrokeCap.Round
                        )
                    )
                }
                Box(
                    modifier = Modifier
                        .offset(y = (-3).dp)
                        .size(width = 80.dp, height = 74.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val innerHeart = buildBaynanaLogoHeartPath(size.width, size.height)
                        drawPath(
                            path = innerHeart,
                            color = choiceColors.surface.copy(alpha = 0.88f)
                        )
                    }
                    Icon(
                        imageVector = Icons.Default.Favorite,
                        contentDescription = null,
                        tint = choiceColors.primary,
                        modifier = Modifier
                            .offset(y = (-3).dp)
                            .size(34.dp)
                    )
                }
            }

            Text(
                text = strings.startChoiceTitle,
                style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.primary,
                textAlign = TextAlign.Center
            )

            Text(
                text = strings.startChoiceSubtitle,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )

            errorMessage?.let { err ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = err,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        style = MaterialTheme.typography.bodyMedium,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            Spacer(Modifier.height(6.dp))

            Button(
                onClick = onChooseProfileSetup,
                enabled = !isImporting,
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .testTag("choice_setup_profile_button")
            ) {
                Icon(Icons.Default.Person, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(strings.setupProfileOptionBtn, style = MaterialTheme.typography.titleMedium)
            }

            OutlinedButton(
                onClick = {
                    errorMessage = null
                    importPicker.launch(arrayOf("*/*"))
                },
                enabled = !isImporting,
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .testTag("choice_import_backup_button")
            ) {
                if (isImporting) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                } else {
                    Icon(Icons.Default.Restore, contentDescription = null, modifier = Modifier.size(20.dp))
                }
                Spacer(Modifier.width(8.dp))
                Text(strings.importAppDataBtn, style = MaterialTheme.typography.titleMedium)
            }
        }
    }

    pendingImportUri?.let { uri ->
        AlertDialog(
            onDismissRequest = { if (!isImporting) pendingImportUri = null },
            title = { Text(strings.importAppDataBtn) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = importPassword,
                        onValueChange = { importPassword = it },
                        label = { Text(strings.backupPasswordHint) },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        enabled = !isImporting,
                        modifier = Modifier.fillMaxWidth()
                    )
                    errorMessage?.let { err ->
                        Text(
                            text = err,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = importPassword.isNotEmpty() && !isImporting,
                    shape = CircleShape,
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
                    modifier = Modifier
                        .padding(horizontal = 4.dp)
                        .defaultMinSize(minWidth = 104.dp, minHeight = 44.dp)
                        .height(44.dp),
                    onClick = {
                        errorMessage = null
                        isImporting = true
                        onImportBackup(uri, importPassword) { ok ->
                            isImporting = false
                            if (ok) {
                                pendingImportUri = null
                                onImportSuccessNavigateToPairing()
                            } else {
                                errorMessage = if (isArabic) {
                                    "كلمة السر أو ملف البيانات مش صح"
                                } else {
                                    "Invalid password or .baynana backup file"
                                }
                            }
                        }
                    }
                ) {
                    if (isImporting) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    } else {
                        Text(strings.doneBtn)
                    }
                }
            },
            dismissButton = {
                CircularCancelButton(
                    text = strings.cancelBtn,
                    enabled = !isImporting,
                    onClick = { pendingImportUri = null }
                )
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileSetupScreen(
    strings: AppStrings,
    isArabic: Boolean,
    onDone: (
        myName: String,
        gender: String,
        age: Int?,
        birthdayEpochDay: Long?,
        governorate: String,
        city: String,
        avatarUri: Uri?
    ) -> Unit
) {
    var myName by remember { mutableStateOf("") }
    var selectedGender by remember { mutableStateOf("") }
    var birthdayEpochDay by remember { mutableStateOf<Long?>(null) }
    val calculatedAge = remember(birthdayEpochDay) { calculateAgeFromEpochDay(birthdayEpochDay) }
    var showDatePicker by remember { mutableStateOf(false) }

    var selectedGov by remember { mutableStateOf(EgyptLocationsCatalog.governorates.first()) }
    var selectedCity by remember { mutableStateOf(selectedGov.cities.first()) }
    var govExpanded by remember { mutableStateOf(false) }
    var cityExpanded by remember { mutableStateOf(false) }

    var avatarUri by remember { mutableStateOf<Uri?>(null) }

    val photoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) avatarUri = uri
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .displayCutoutPadding(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 560.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = strings.setupProfileTitle,
                style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.primary
            )

            // Only the large circle is clickable; small bottom-end '+' badge is strictly visual
            Box(
                modifier = Modifier.size(134.dp),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(124.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer)
                        .border(2.dp, MaterialTheme.colorScheme.primary, CircleShape)
                        .clickable {
                            photoPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        }
                        .testTag("setup_avatar_circle"),
                    contentAlignment = Alignment.Center
                ) {
                    if (avatarUri != null) {
                        AsyncImage(
                            model = avatarUri,
                            contentDescription = strings.uploadPhotoOriginalBtn,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Icon(
                            Icons.Default.Person,
                            contentDescription = strings.uploadPhotoOriginalBtn,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(46.dp)
                        )
                    }
                }
                Surface(
                    color = MaterialTheme.colorScheme.primary,
                    shape = CircleShape,
                    shadowElevation = 3.dp,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(4.dp)
                        .size(34.dp)
                        .border(2.dp, MaterialTheme.colorScheme.background, CircleShape)
                        .testTag("setup_avatar_plus_badge")
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                        Icon(
                            Icons.Default.Add,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            OutlinedTextField(
                value = myName,
                onValueChange = { myName = it },
                label = { Text(strings.yourNameLabel) },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("setup_name_input")
            )

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = strings.genderLabel,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    val maleSelected = selectedGender == "MALE"
                    val femaleSelected = selectedGender == "FEMALE"
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = if (maleSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f),
                        border = androidx.compose.foundation.BorderStroke(
                            width = if (maleSelected) 2.dp else 1.dp,
                            color = if (maleSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(52.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .clickable(role = Role.RadioButton) {
                                selectedGender = if (maleSelected) "" else "MALE"
                            }
                            .testTag("setup_gender_male")
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                            Text(
                                text = "♂  ${strings.genderMale}",
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontWeight = if (maleSelected) FontWeight.Bold else FontWeight.Medium
                                ),
                                color = if (maleSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = if (femaleSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f),
                        border = androidx.compose.foundation.BorderStroke(
                            width = if (femaleSelected) 2.dp else 1.dp,
                            color = if (femaleSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(52.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .clickable(role = Role.RadioButton) {
                                selectedGender = if (femaleSelected) "" else "FEMALE"
                            }
                            .testTag("setup_gender_female")
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                            Text(
                                text = "♀  ${strings.genderFemale}",
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontWeight = if (femaleSelected) FontWeight.Bold else FontWeight.Medium
                                ),
                                color = if (femaleSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(modifier = Modifier.weight(1.45f)) {
                    OutlinedTextField(
                        value = birthdayEpochDay?.let { EpochDayUtils.formatEpochDayUtc(it) } ?: "",
                        onValueChange = {},
                        readOnly = true,
                        label = {
                            Text(
                                strings.birthdayLabel,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        placeholder = { Text("YYYY-MM-DD", maxLines = 1) },
                        leadingIcon = {
                            Icon(
                                Icons.Default.Cake,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .clip(RoundedCornerShape(16.dp))
                            .clickable(role = Role.Button) { showDatePicker = true }
                            .testTag("setup_birthday_button")
                    )
                }

                OutlinedTextField(
                    value = calculatedAge?.toString() ?: "",
                    onValueChange = {},
                    readOnly = true,
                    enabled = false,
                    label = {
                        Text(
                            strings.ageLabel,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    placeholder = { Text("—") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        disabledTextColor = MaterialTheme.colorScheme.onSurface,
                        disabledBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.65f),
                        disabledLabelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        disabledPlaceholderColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                        disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.28f)
                    ),
                    modifier = Modifier
                        .weight(0.95f)
                        .testTag("setup_age_input")
                )
            }

            val zodiacInfo = remember(birthdayEpochDay) {
                birthdayEpochDay?.let { EpochDayUtils.getZodiacSign(it) }
            }
            if (zodiacInfo != null) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    border = androidx.compose.foundation.BorderStroke(
                        1.dp,
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("setup_zodiac_badge")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                    ) {
                        ZodiacThemeIcon(
                            zodiacId = zodiacInfo.id,
                            contentDescription = if (isArabic) zodiacInfo.nameAr else zodiacInfo.nameEn,
                            size = 34.dp
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = strings.zodiacSignLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = if (isArabic) zodiacInfo.nameAr else zodiacInfo.nameEn,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }

            // Governorate dropdown
            ExposedDropdownMenuBox(
                expanded = govExpanded,
                onExpandedChange = { govExpanded = !govExpanded },
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedTextField(
                    value = if (isArabic) selectedGov.nameAr else selectedGov.nameEn,
                    onValueChange = {},
                    readOnly = true,
                    label = { Text(strings.governorateLabel) },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = govExpanded) },
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .menuAnchor(MenuAnchorType.PrimaryNotEditable, enabled = true)
                        .fillMaxWidth()
                )
                ExposedDropdownMenu(
                    expanded = govExpanded,
                    onDismissRequest = { govExpanded = false },
                    modifier = Modifier.heightIn(max = 320.dp)
                ) {
                    EgyptLocationsCatalog.governorates.forEach { gov ->
                        DropdownMenuItem(
                            text = { Text(if (isArabic) gov.nameAr else gov.nameEn) },
                            onClick = {
                                selectedGov = gov
                                selectedCity = gov.cities.first()
                                govExpanded = false
                            }
                        )
                    }
                }
            }

            // City dropdown
            ExposedDropdownMenuBox(
                expanded = cityExpanded,
                onExpandedChange = { cityExpanded = !cityExpanded },
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedTextField(
                    value = if (isArabic) selectedCity.nameAr else selectedCity.nameEn,
                    onValueChange = {},
                    readOnly = true,
                    label = { Text(strings.cityLabel) },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = cityExpanded) },
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .menuAnchor(MenuAnchorType.PrimaryNotEditable, enabled = true)
                        .fillMaxWidth()
                )
                ExposedDropdownMenu(
                    expanded = cityExpanded,
                    onDismissRequest = { cityExpanded = false },
                    modifier = Modifier.heightIn(max = 320.dp)
                ) {
                    selectedGov.cities.forEach { city ->
                        DropdownMenuItem(
                            text = { Text(if (isArabic) city.nameAr else city.nameEn) },
                            onClick = {
                                selectedCity = city
                                cityExpanded = false
                            }
                        )
                    }
                }
            }

            val isFormComplete = myName.isNotBlank() && selectedGender.isNotBlank() && birthdayEpochDay != null && avatarUri != null
            if (!isFormComplete) {
                Text(
                    text = strings.profileSetupRequiredHint,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    textAlign = TextAlign.Center
                )
            }
            Spacer(Modifier.height(4.dp))
            Button(
                onClick = {
                    onDone(
                        myName.trim(),
                        selectedGender,
                        calculatedAge,
                        birthdayEpochDay,
                        if (isArabic) selectedGov.nameAr else selectedGov.nameEn,
                        if (isArabic) selectedCity.nameAr else selectedCity.nameEn,
                        avatarUri
                    )
                },
                enabled = isFormComplete,
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("setup_done_button")
            ) {
                Text(strings.doneBtn, style = MaterialTheme.typography.titleMedium)
            }
        }
    }

    if (showDatePicker) {
        val nowMillis = remember { System.currentTimeMillis() }
        val dpState = rememberDatePickerState(
            initialSelectedDateMillis = EpochDayUtils.epochDayToUtcMillis(
                birthdayEpochDay ?: (946684800L / 86400L)
            ),
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long): Boolean = utcTimeMillis <= nowMillis
            }
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                CircularConfirmButton(
                    text = strings.saveBtn,
                    onClick = {
                        dpState.selectedDateMillis?.let {
                            birthdayEpochDay = EpochDayUtils.datePickerMillisToEpochDay(it)
                        }
                        showDatePicker = false
                    }
                )
            },
            dismissButton = {
                CircularCancelButton(
                    text = strings.cancelBtn,
                    onClick = { showDatePicker = false }
                )
            }
        ) { DatePicker(state = dpState) }
    }
}

@Composable
fun PairingFullScreen(
    strings: AppStrings,
    p2pState: P2pUiState,
    wifiPeers: List<DiscoveredWifiPeer>,
    isPaired: Boolean = false,
    myQrPayloadProvider: suspend () -> String,
    shareableCodeProvider: (suspend () -> String)? = null,
    onRefreshDiscovery: () -> Unit,
    onConnectWifiPeer: (DiscoveredWifiPeer) -> Unit,
    onConnectManualWifi: (String, Int) -> Unit,
    onQrScanned: (String) -> Unit,
    onConnectByCode: ((String) -> Boolean)? = null,
    onDisconnect: () -> Unit,
    onUnpairPartner: (() -> Unit)? = null
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .displayCutoutPadding()
            .padding(20.dp)
            .verticalScroll(rememberScrollState())
    ) {
        Text(
            strings.connectPartner,
            style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.primary
        )
        Spacer(Modifier.height(10.dp))
        PairingContentBody(
            strings = strings,
            p2pState = p2pState,
            wifiPeers = wifiPeers,
            isPaired = isPaired,
            myQrPayloadProvider = myQrPayloadProvider,
            shareableCodeProvider = shareableCodeProvider,
            onRefreshDiscovery = onRefreshDiscovery,
            onConnectWifiPeer = onConnectWifiPeer,
            onConnectManualWifi = onConnectManualWifi,
            onQrScanned = onQrScanned,
            onConnectByCode = onConnectByCode,
            onDisconnect = onDisconnect,
            onUnpairPartner = onUnpairPartner
        )
    }
}

@Composable
fun PairingSuccessHeartsScreen(
    strings: AppStrings,
    myName: String? = null,
    myAvatarPath: String? = null,
    partnerName: String?,
    partnerAvatarPath: String? = null,
    onFinished: () -> Unit
) {
    val scaleAnim = remember { Animatable(0.45f) }
    val alphaAnim = remember { Animatable(0f) }
    val latestOnFinished by rememberUpdatedState(onFinished)

    val pulseTransition = rememberInfiniteTransition(label = "paired_pulse")
    val heartBeat by pulseTransition.animateFloat(
        initialValue = 0.90f,
        targetValue = 1.14f,
        animationSpec = infiniteRepeatable(
            animation = tween(720, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "paired_heartbeat"
    )

    val myAvatarFile = remember(myAvatarPath) {
        myAvatarPath?.takeIf { it.isNotBlank() }?.let { File(it) }?.takeIf { it.exists() }
    }
    val partnerAvatarFile = remember(partnerAvatarPath) {
        partnerAvatarPath?.takeIf { it.isNotBlank() }?.let { File(it) }?.takeIf { it.exists() }
    }

    LaunchedEffect(Unit) {
        launch {
            alphaAnim.animateTo(1f, tween(340))
        }
        launch {
            scaleAnim.animateTo(1f, spring(dampingRatio = 0.58f, stiffness = 280f))
        }
        delay(2100)
        latestOnFinished()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(
                        MaterialTheme.colorScheme.background,
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.52f),
                        MaterialTheme.colorScheme.background
                    )
                )
            )
            .testTag("pairing_success_hearts_screen")
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier
                .align(Alignment.Center)
                .padding(28.dp)
                .scale(scaleAnim.value)
                .alpha(alphaAnim.value)
        ) {
            // Forced physical LTR order: Partner photo on the Left, Heart in Center, My photo on the Right
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier.testTag("pairing_success_couple_row")
                ) {
                    PairingSuccessAvatarBadge(
                        name = partnerName,
                        avatarFile = partnerAvatarFile,
                        contentDesc = partnerName ?: strings.pairedSuccessTitle,
                        modifier = Modifier.testTag("pairing_success_partner_avatar")
                    )

                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(56.dp)
                            .scale(heartBeat)
                            .shadow(6.dp, CircleShape)
                            .clip(CircleShape)
                            .background(
                                Brush.radialGradient(
                                    listOf(
                                        HeartGlow.copy(alpha = 0.28f),
                                        MaterialTheme.colorScheme.primaryContainer
                                    )
                                )
                            )
                            .border(2.dp, HeartGlow, CircleShape)
                            .testTag("pairing_success_center_heart")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Favorite,
                            contentDescription = strings.pairedSuccessTitle,
                            tint = HeartGlow,
                            modifier = Modifier.size(30.dp)
                        )
                    }

                    PairingSuccessAvatarBadge(
                        name = myName,
                        avatarFile = myAvatarFile,
                        contentDesc = myName ?: strings.pairedSuccessTitle,
                        modifier = Modifier.testTag("pairing_success_my_avatar")
                    )
                }
            }
            Spacer(Modifier.height(26.dp))
            Text(
                text = strings.pairedSuccessTitle,
                style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.primary,
                textAlign = TextAlign.Center
            )
            if (!partnerName.isNullOrBlank()) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = partnerName,
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = HeartGlow,
                    textAlign = TextAlign.Center
                )
            }
            Spacer(Modifier.height(10.dp))
            Text(
                text = strings.pairedSuccessSubtitle,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun PairingSuccessAvatarBadge(
    name: String?,
    avatarFile: File?,
    contentDesc: String,
    modifier: Modifier = Modifier
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(96.dp)
            .shadow(8.dp, CircleShape)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primaryContainer)
            .border(3.dp, HeartGlow, CircleShape)
    ) {
        if (avatarFile != null) {
            AsyncImage(
                model = avatarFile,
                contentDescription = contentDesc,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            val initial = name?.trim()?.take(1)?.uppercase().orEmpty()
            if (initial.isNotEmpty()) {
                Text(
                    text = initial,
                    style = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            } else {
                Icon(
                    imageVector = Icons.Default.Person,
                    contentDescription = contentDesc,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(44.dp)
                )
            }
        }
    }
}

@Composable
fun AppLockScreen(
    strings: AppStrings,
    pinEnabled: Boolean,
    biometricEnabled: Boolean,
    pinLockoutRemainingMsProvider: () -> Long = { 0L },
    onVerifyPin: (String) -> Boolean,
    onBiometricSuccess: () -> Unit
) {
    val context = LocalContext.current
    var pinInput by remember { mutableStateOf("") }
    var showError by remember { mutableStateOf(false) }
    var lockoutSeconds by remember { mutableLongStateOf((pinLockoutRemainingMsProvider() + 999L) / 1000L) }

    LaunchedEffect(lockoutSeconds) {
        if (lockoutSeconds > 0L) {
            delay(1_000L)
            lockoutSeconds = (pinLockoutRemainingMsProvider() + 999L) / 1000L
        }
    }

    val triggerBiometric = remember(context) {
        {
            val activity = context as? FragmentActivity
            if (activity != null) {
                val bm = BiometricManager.from(activity)
                val canAuth = bm.canAuthenticate(
                    BiometricManager.Authenticators.BIOMETRIC_WEAK or
                        BiometricManager.Authenticators.DEVICE_CREDENTIAL
                )
                if (canAuth == BiometricManager.BIOMETRIC_SUCCESS) {
                    val executor = ContextCompat.getMainExecutor(activity)
                    val prompt = BiometricPrompt(
                        activity,
                        executor,
                        object : BiometricPrompt.AuthenticationCallback() {
                            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                                onBiometricSuccess()
                            }
                        }
                    )
                    val info = BiometricPrompt.PromptInfo.Builder()
                        .setTitle(strings.appName)
                        .setSubtitle(strings.unlockTitle)
                        .setAllowedAuthenticators(
                            BiometricManager.Authenticators.BIOMETRIC_WEAK or
                                BiometricManager.Authenticators.DEVICE_CREDENTIAL
                        )
                        .build()
                    prompt.authenticate(info)
                }
            }
        }
    }

    LaunchedEffect(biometricEnabled) {
        if (biometricEnabled) triggerBiometric()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.Center
    ) {
        Card(
            modifier = Modifier
                .widthIn(max = 420.dp)
                .padding(24.dp),
            shape = RoundedCornerShape(28.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    imageVector = Icons.Default.Lock,
                    contentDescription = strings.unlockTitle,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(48.dp)
                )
                Spacer(Modifier.height(12.dp))
                Text(strings.unlockTitle, style = MaterialTheme.typography.headlineMedium)
                Spacer(Modifier.height(16.dp))

                if (pinEnabled) {
                    OutlinedTextField(
                        value = pinInput,
                        onValueChange = {
                            if (it.length <= 6 && it.all(Char::isDigit)) {
                                pinInput = it
                                showError = false
                            }
                        },
                        enabled = lockoutSeconds <= 0L,
                        label = { Text(strings.enterPinHint) },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("lock_pin_input")
                    )
                    if (lockoutSeconds > 0L) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "${strings.wrongPinLockedPrefix} ${lockoutSeconds}s",
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    } else if (showError) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            strings.wrongPinMsg,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    Button(
                        enabled = lockoutSeconds <= 0L && pinInput.isNotEmpty(),
                        onClick = {
                            if (!onVerifyPin(pinInput)) {
                                showError = true
                                lockoutSeconds = (pinLockoutRemainingMsProvider() + 999L) / 1000L
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("lock_unlock_button")
                    ) {
                        Text(strings.unlockBtn)
                    }
                }

                if (biometricEnabled) {
                    Spacer(Modifier.height(12.dp))
                    OutlinedButton(
                        onClick = { triggerBiometric() },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("lock_biometric_button")
                    ) {
                        Icon(Icons.Default.Fingerprint, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(strings.useBiometricBtn)
                    }
                }
            }
        }
    }
}

@Composable
fun SasVerificationDialog(
    strings: AppStrings,
    prompt: SasPromptState,
    onVerifyPartnerCode: (String) -> Boolean,
    onReject: () -> Unit
) {
    val context = LocalContext.current
    var partnerCodeInput by remember { mutableStateOf("") }
    var showMismatchErr by remember { mutableStateOf(false) }
    var copiedNotice by remember { mutableStateOf(false) }
    val themeColor = MaterialTheme.colorScheme.primary

    AlertDialog(
        onDismissRequest = onReject,
        icon = {
            Icon(
                Icons.Default.Security,
                contentDescription = null,
                tint = themeColor,
                modifier = Modifier.size(36.dp)
            )
        },
        title = {
            Text(
                strings.sasVerifyTitle,
                color = themeColor,
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold)
            )
        },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                Text(
                    "${prompt.partnerName} (${strings.wifiLanTab} / ${strings.zeroTierTab})",
                    style = MaterialTheme.typography.titleMedium,
                    color = themeColor
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    strings.sasVerifyBody,
                    style = MaterialTheme.typography.bodySmall,
                    color = themeColor.copy(alpha = 0.88f),
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    strings.my15CodeLabel,
                    style = MaterialTheme.typography.labelLarge,
                    color = themeColor
                )
                Spacer(Modifier.height(6.dp))
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .clickable {
                            copyTextToClipboard(context, prompt.myCode15)
                            copiedNotice = true
                            Toast.makeText(context, strings.copiedToClipboardMsg, Toast.LENGTH_SHORT).show()
                        }
                        .testTag("sas_my_15_code_box")
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                    ) {
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            Text(
                                text = prompt.myCode15.chunked(3).joinToString(" "),
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                color = themeColor,
                                textAlign = TextAlign.Center
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                Icons.Default.ContentCopy,
                                contentDescription = strings.tapCodeToCopyHint,
                                tint = themeColor,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = if (copiedNotice) strings.copiedToClipboardMsg else strings.tapCodeToCopyHint,
                                style = MaterialTheme.typography.labelSmall,
                                color = themeColor
                            )
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
                OutlinedTextField(
                    value = partnerCodeInput,
                    onValueChange = { raw ->
                        val digits = normalizeToAsciiDigits(raw).take(15)
                        partnerCodeInput = digits
                        showMismatchErr = false
                    },
                    label = { Text(strings.enterPartner15CodeLabel, color = themeColor) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = themeColor,
                        unfocusedTextColor = themeColor,
                        focusedLabelColor = themeColor,
                        unfocusedLabelColor = themeColor.copy(alpha = 0.85f),
                        focusedBorderColor = themeColor,
                        unfocusedBorderColor = themeColor.copy(alpha = 0.6f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("sas_15_digit_input")
                )
                if (showMismatchErr) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        strings.wrong15CodeMsg,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        },
        confirmButton = {
            CircularConfirmButton(
                text = strings.verifyPairBtn,
                enabled = partnerCodeInput.length == 15,
                onClick = {
                    if (!onVerifyPartnerCode(partnerCodeInput)) {
                        showMismatchErr = true
                    }
                },
                modifier = Modifier.testTag("sas_confirm_button")
            )
        },
        dismissButton = {
            CircularCancelButton(
                text = strings.sasReject,
                borderColor = themeColor.copy(alpha = 0.72f),
                contentColor = themeColor,
                onClick = onReject,
                modifier = Modifier.testTag("sas_reject_button")
            )
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PairingBottomSheet(
    strings: AppStrings,
    p2pState: P2pUiState,
    wifiPeers: List<DiscoveredWifiPeer>,
    isPaired: Boolean = false,
    myQrPayloadProvider: suspend () -> String,
    shareableCodeProvider: (suspend () -> String)? = null,
    onRefreshDiscovery: () -> Unit,
    onConnectWifiPeer: (DiscoveredWifiPeer) -> Unit,
    onConnectManualWifi: (String, Int) -> Unit,
    onQrScanned: (String) -> Unit,
    onConnectByCode: ((String) -> Boolean)? = null,
    onDisconnect: () -> Unit,
    onUnpairPartner: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
        ) {
            Text(
                strings.connectPartner,
                style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(Modifier.height(10.dp))
            PairingContentBody(
                strings = strings,
                p2pState = p2pState,
                wifiPeers = wifiPeers,
                isPaired = isPaired,
                myQrPayloadProvider = myQrPayloadProvider,
                shareableCodeProvider = shareableCodeProvider,
                onRefreshDiscovery = onRefreshDiscovery,
                onConnectWifiPeer = onConnectWifiPeer,
                onConnectManualWifi = onConnectManualWifi,
                onQrScanned = onQrScanned,
                onConnectByCode = onConnectByCode,
                onDisconnect = onDisconnect,
                onUnpairPartner = onUnpairPartner
            )
        }
    }
}

@Composable
private fun PairingContentBody(
    strings: AppStrings,
    p2pState: P2pUiState,
    wifiPeers: List<DiscoveredWifiPeer>,
    isPaired: Boolean,
    myQrPayloadProvider: suspend () -> String,
    shareableCodeProvider: (suspend () -> String)?,
    onRefreshDiscovery: () -> Unit,
    onConnectWifiPeer: (DiscoveredWifiPeer) -> Unit,
    onConnectManualWifi: (String, Int) -> Unit,
    onQrScanned: (String) -> Unit,
    onConnectByCode: ((String) -> Boolean)?,
    onDisconnect: () -> Unit,
    onUnpairPartner: (() -> Unit)?
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val themeColor = MaterialTheme.colorScheme.primary
    var selectedTab by remember { mutableIntStateOf(0) }
    var manualIp by remember { mutableStateOf("") }
    var manualPort by remember { mutableStateOf("") }
    var qrPayload by remember { mutableStateOf("") }
    var shareableCode by remember { mutableStateOf("") }
    var partnerCodeInput by remember { mutableStateOf("") }
    var showQrScanner by remember { mutableStateOf(false) }

    val cameraPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) showQrScanner = true
    }

    val qrImagePickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val decoded = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openInputStream(uri)?.use { stream ->
                            BitmapFactory.decodeStream(stream)?.let { bmp ->
                                QrCodeUtils.decodeQrFromBitmap(bmp)
                            }
                        }
                    }.getOrNull()
                }
                if (!decoded.isNullOrBlank()) {
                    if (onConnectByCode != null) onConnectByCode(decoded)
                    else onQrScanned(decoded)
                } else {
                    Toast.makeText(context, strings.qrNotFoundInImageMsg, Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        onRefreshDiscovery()
    }

    LaunchedEffect(p2pState.localIp, p2pState.zeroTierIp, p2pState.localPort) {
        qrPayload = myQrPayloadProvider()
        shareableCode = shareableCodeProvider?.invoke() ?: qrPayload
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(strings.e2eeVerifiedBadge, style = MaterialTheme.typography.labelLarge, color = themeColor)
        IconButtonWithBadge(
            connected = p2pState.isConnected,
            onRefresh = onRefreshDiscovery
        )
    }
    Spacer(Modifier.height(8.dp))

    p2pState.connectionError?.let { err ->
        Surface(
            color = MaterialTheme.colorScheme.errorContainer,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(12.dp)
            ) {
                Icon(
                    Icons.Default.ErrorOutline,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = err,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
        Spacer(Modifier.height(10.dp))
    }

    if (p2pState.isConnected || isPaired) {
        Card(
            colors = CardDefaults.cardColors(containerColor = SoftSageOnline.copy(alpha = 0.16f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.CheckCircle, contentDescription = null, tint = SoftSageOnline)
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (p2pState.isConnected) strings.connectedViaWifi else strings.connectPartner,
                            style = MaterialTheme.typography.titleMedium,
                            color = themeColor
                        )
                        if (!p2pState.connectedPeerLabel.isNullOrBlank()) {
                            Text(
                                text = p2pState.connectedPeerLabel,
                                style = MaterialTheme.typography.bodyMedium,
                                color = themeColor.copy(alpha = 0.85f)
                            )
                        }
                    }
                    if (p2pState.isConnected) {
                        TextButton(onClick = onDisconnect) {
                            Text(strings.disconnectSessionBtn, color = themeColor)
                        }
                    }
                }
                if (onUnpairPartner != null) {
                    OutlinedButton(
                        onClick = onUnpairPartner,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = HeartGlow),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("pairing_disconnect_partner_button")
                    ) {
                        Icon(Icons.Default.LinkOff, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(strings.disconnectPartnerBtn)
                    }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
    }

    // RTL-safe custom 3-tab bar with animated underline bar tracking the selected tab
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val tabWidth = maxWidth / 3f
            val indicatorOffset by animateDpAsState(
                targetValue = tabWidth * selectedTab,
                animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing),
                label = "pairing_tab_indicator"
            )
            Column {
                Row(modifier = Modifier.fillMaxWidth()) {
                    val tabs = listOf(
                        Triple(0, Icons.Default.Wifi, strings.wifiLanTab),
                        Triple(1, Icons.Default.Public, strings.zeroTierTab),
                        Triple(2, Icons.Default.QrCode2, strings.qrTab)
                    )
                    tabs.forEach { (idx, icon, label) ->
                        val active = selectedTab == idx
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                            modifier = Modifier
                                .weight(1f)
                                .height(62.dp)
                                .clickable { selectedTab = idx }
                                .padding(horizontal = 4.dp)
                                .testTag("pairing_tab_$idx")
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = label,
                                tint = if (active) themeColor else themeColor.copy(alpha = 0.6f),
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                                ),
                                color = if (active) themeColor else themeColor.copy(alpha = 0.65f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                Box(modifier = Modifier.fillMaxWidth()) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                    Box(
                        modifier = Modifier
                            .offset(x = indicatorOffset)
                            .width(tabWidth)
                            .height(3.dp)
                            .padding(horizontal = 16.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(themeColor)
                    )
                }
            }
        }
    }

    Spacer(Modifier.height(14.dp))

    val themedFieldColors = OutlinedTextFieldDefaults.colors(
        focusedTextColor = themeColor,
        unfocusedTextColor = themeColor,
        focusedLabelColor = themeColor,
        unfocusedLabelColor = themeColor.copy(alpha = 0.85f),
        focusedBorderColor = themeColor,
        unfocusedBorderColor = themeColor.copy(alpha = 0.55f)
    )

    when (selectedTab) {
        0 -> {
            // Wi-Fi Tab: Local IP + Nearby peers + Direct Pairing Code (moved from QR tab)
            if (!p2pState.localIp.isNullOrBlank() && p2pState.localPort > 0) {
                val localEndpoint = "${p2pState.localIp}:${p2pState.localPort}"
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            copyTextToClipboard(context, localEndpoint)
                            Toast.makeText(context, strings.copiedToClipboardMsg, Toast.LENGTH_SHORT).show()
                        }
                        .testTag("pairing_copy_wifi_ip")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                    ) {
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            Text(
                                "Wi-Fi IP: $localEndpoint",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = themeColor
                            )
                        }
                        Icon(
                            Icons.Default.ContentCopy,
                            contentDescription = strings.tapCodeToCopyHint,
                            tint = themeColor,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
            }

            if (wifiPeers.isEmpty()) {
                Text(
                    strings.noPeersFound,
                    style = MaterialTheme.typography.bodyMedium,
                    color = themeColor.copy(alpha = 0.85f)
                )
            } else {
                wifiPeers.forEach { peer ->
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                            .clickable { onConnectWifiPeer(peer) }
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.Wifi, contentDescription = null, tint = themeColor)
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(peer.displayName, style = MaterialTheme.typography.titleMedium, color = themeColor)
                                Text("${peer.host}:${peer.port}", style = MaterialTheme.typography.bodyMedium, color = themeColor.copy(alpha = 0.8f))
                            }
                            Text(strings.connectBtn, color = themeColor, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            if (shareableCode.isNotBlank()) {
                Spacer(Modifier.height(12.dp))
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable {
                            copyTextToClipboard(context, shareableCode)
                            Toast.makeText(context, strings.copiedToClipboardMsg, Toast.LENGTH_SHORT).show()
                        }
                        .testTag("pairing_copy_code_box")
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                Icons.Default.ContentCopy,
                                contentDescription = strings.tapCodeToCopyHint,
                                tint = themeColor,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = strings.pairingCodeTitle,
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = themeColor
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            Text(
                                text = shareableCode,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.bodySmall,
                                color = themeColor,
                                textAlign = TextAlign.Center
                            )
                        }
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = strings.tapCodeToCopyHint,
                            style = MaterialTheme.typography.labelSmall,
                            color = themeColor.copy(alpha = 0.85f)
                        )
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = partnerCodeInput,
                onValueChange = { partnerCodeInput = it },
                label = { Text(strings.pairingCodeInputHint) },
                singleLine = true,
                colors = themedFieldColors,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("pairing_paste_code_input")
            )
            Spacer(Modifier.height(8.dp))
            Button(
                enabled = partnerCodeInput.isNotBlank(),
                onClick = {
                    if (onConnectByCode != null) {
                        onConnectByCode(partnerCodeInput)
                    } else {
                        onQrScanned(partnerCodeInput)
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("pairing_connect_by_code_button")
            ) {
                Text(strings.connectByCodeBtn)
            }
        }

        1 -> {
            // ZeroTier Tab
            if (!p2pState.zeroTierIp.isNullOrBlank() && p2pState.localPort > 0) {
                val ztEndpoint = "${p2pState.zeroTierIp}:${p2pState.localPort}"
                Surface(
                    color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.72f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            copyTextToClipboard(context, ztEndpoint)
                            Toast.makeText(context, strings.copiedToClipboardMsg, Toast.LENGTH_SHORT).show()
                        }
                        .testTag("pairing_copy_zerotier_ip")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                strings.zeroTierMyAddressLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = themeColor.copy(alpha = 0.85f)
                            )
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                Text(
                                    ztEndpoint,
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    color = themeColor
                                )
                            }
                        }
                        Icon(
                            Icons.Default.ContentCopy,
                            contentDescription = strings.tapCodeToCopyHint,
                            tint = themeColor,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
            }
            Text(strings.manualConnectTitle, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = themeColor)
            Spacer(Modifier.height(4.dp))
            Text(
                strings.zeroTierHintDesc,
                style = MaterialTheme.typography.bodySmall,
                color = themeColor.copy(alpha = 0.85f)
            )
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = manualIp,
                    onValueChange = { raw ->
                        val cleaned = raw.trim()
                        if (cleaned.contains(":")) {
                            val parts = cleaned.split(":")
                            manualIp = parts.getOrNull(0).orEmpty()
                            val pastedPort = normalizeToAsciiDigits(parts.getOrNull(1).orEmpty())
                            if (pastedPort.isNotBlank()) manualPort = pastedPort
                        } else {
                            manualIp = raw
                        }
                    },
                    label = { Text(strings.ipAddressHint, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    singleLine = true,
                    colors = themedFieldColors,
                    modifier = Modifier.weight(2f)
                )
                OutlinedTextField(
                    value = manualPort,
                    onValueChange = { manualPort = normalizeToAsciiDigits(it) },
                    label = { Text(strings.portHint, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    colors = themedFieldColors,
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(Modifier.height(10.dp))
            Button(
                onClick = {
                    val port = manualPort.toIntOrNull() ?: 0
                    if (manualIp.isNotBlank()) onConnectManualWifi(manualIp, port)
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(strings.connectBtn)
            }
        }

        2 -> {
            // QR Tab: QR Code + Save QR + Upload QR Image + Scan Camera
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth()
            ) {
                if (showQrScanner) {
                    QrCameraScannerBox(
                        onQrDetected = { raw ->
                            showQrScanner = false
                            onQrScanned(raw)
                        },
                        onCancel = { showQrScanner = false },
                        cancelText = strings.cancelBtn
                    )
                } else {
                    Text(strings.myQrTitle, style = MaterialTheme.typography.titleMedium, color = themeColor)
                    Spacer(Modifier.height(10.dp))
                    if (qrPayload.isNotBlank()) {
                        val qrBitmap = remember(qrPayload) { QrCodeUtils.generateQrBitmap(qrPayload, 512) }
                        Image(
                            bitmap = qrBitmap.asImageBitmap(),
                            contentDescription = strings.myQrTitle,
                            modifier = Modifier
                                .size(210.dp)
                                .clip(RoundedCornerShape(18.dp))
                        )
                        Spacer(Modifier.height(10.dp))
                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    val saved = withContext(Dispatchers.IO) {
                                        saveQrBitmapToGallery(context, qrBitmap)
                                    }
                                    Toast.makeText(
                                        context,
                                        if (saved) strings.qrSavedMsg else strings.photoSaveFailedMsg,
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("pairing_save_qr_button")
                        ) {
                            Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(strings.saveQrBtn, color = themeColor)
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        OutlinedButton(
                            onClick = {
                                qrImagePickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("pairing_upload_qr_image_button")
                        ) {
                            Icon(Icons.Default.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                strings.uploadQrImageBtn,
                                color = themeColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        OutlinedButton(
                            onClick = {
                                val granted = ContextCompat.checkSelfPermission(
                                    context, Manifest.permission.CAMERA
                                ) == PackageManager.PERMISSION_GRANTED
                                if (granted) showQrScanner = true
                                else cameraPermLauncher.launch(Manifest.permission.CAMERA)
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("pairing_scan_qr_camera_button")
                        ) {
                            Icon(Icons.Default.QrCodeScanner, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                strings.scanPartnerQrBtn,
                                color = themeColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun saveQrBitmapToGallery(context: Context, bitmap: Bitmap): Boolean {
    return runCatching {
        val fileName = "Baynana_QR_${System.currentTimeMillis()}.png"
        val resolver = context.contentResolver
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/Baynana")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            val collection = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            val uri = resolver.insert(collection, values) ?: return false
            resolver.openOutputStream(uri)?.use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            } ?: return false
            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            true
        } else {
            val dir = context.getExternalFilesDir(Environment.DIRECTORY_PICTURES)
                ?.let { File(it, "Baynana") }
                ?: File(context.filesDir, "saved_qr")
            dir.mkdirs()
            val outFile = File(dir, fileName)
            FileOutputStream(outFile).use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
            true
        }
    }.getOrDefault(false)
}

private fun normalizeToAsciiDigits(input: String): String {
    val sb = StringBuilder(input.length)
    for (ch in input) {
        val digit = Character.digit(ch, 10)
        if (digit in 0..9) {
            sb.append(('0'.code + digit).toChar())
        }
    }
    return sb.toString()
}

private fun copyTextToClipboard(context: Context, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    cm?.setPrimaryClip(ClipData.newPlainText("baynana_code", text))
}

@Composable
private fun IconButtonWithBadge(connected: Boolean, onRefresh: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(if (connected) SoftSageOnline else HeartGlow)
        )
        Spacer(Modifier.width(8.dp))
        OutlinedButton(onClick = onRefresh) {
            Icon(Icons.Default.Refresh, contentDescription = "Scan")
        }
    }
}

@Composable
fun QrCameraScannerBox(
    onQrDetected: (String) -> Unit,
    onCancel: () -> Unit,
    cancelText: String
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val executor = remember { Executors.newSingleThreadExecutor() }
    var detected by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        onDispose { executor.shutdown() }
    }

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        AndroidView(
            factory = { ctx ->
                val previewView = PreviewView(ctx)
                val cameraProviderFuture = ProcessCameraProvider.getInstance(ctx)
                cameraProviderFuture.addListener({
                    val provider = runCatching { cameraProviderFuture.get() }.getOrNull() ?: return@addListener
                    val preview = Preview.Builder().build().also {
                        it.surfaceProvider = previewView.surfaceProvider
                    }
                    @Suppress("DEPRECATION")
                    val analysis = ImageAnalysis.Builder()
                        .setTargetResolution(Size(640, 480))
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                        .build()
                    analysis.setAnalyzer(executor) { imageProxy ->
                        runCatching {
                            if (!detected && imageProxy.planes.isNotEmpty()) {
                                val plane = imageProxy.planes[0]
                                val buf = plane.buffer
                                val bytes = ByteArray(buf.remaining())
                                buf.get(bytes)
                                val decoded = QrCodeUtils.decodeQrFromYuvLuma(
                                    bytes, imageProxy.width, imageProxy.height
                                )
                                if (!decoded.isNullOrBlank()) {
                                    detected = true
                                    ContextCompat.getMainExecutor(ctx).execute {
                                        onQrDetected(decoded)
                                    }
                                }
                            }
                        }
                        imageProxy.close()
                    }
                    runCatching {
                        provider.unbindAll()
                        provider.bindToLifecycle(
                            lifecycleOwner,
                            CameraSelector.DEFAULT_BACK_CAMERA,
                            preview,
                            analysis
                        )
                    }
                }, ContextCompat.getMainExecutor(ctx))
                previewView
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(240.dp)
                .clip(RoundedCornerShape(18.dp))
        )
        Spacer(Modifier.height(10.dp))
        CircularCancelButton(
            text = cancelText,
            onClick = onCancel
        )
    }
}

internal fun calculateAgeFromEpochDay(birthdayEpochDay: Long?): Int? {
    return EpochDayUtils.calculateAgeFromEpochDay(birthdayEpochDay)
}
