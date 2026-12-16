package com.example.ui.screens

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.MailOutline
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import coil.compose.AsyncImage
import com.example.core.audio.AppSoundEffect
import com.example.core.audio.LocalSoundEffects
import com.example.core.p2p.P2pUiState
import com.example.core.time.EpochDayUtils
import com.example.core.weather.EgyptLocationsCatalog
import com.example.data.db.ActivityNotificationEntity
import com.example.data.db.CalendarItemEntity
import com.example.data.prefs.AppSettings
import com.example.data.prefs.HomeCoverEntry
import com.example.data.prefs.formatNameWithNickname
import com.example.ui.components.CircularCancelButton
import com.example.ui.components.CircularConfirmButton
import com.example.ui.components.EqualWidthDialogActionRow
import com.example.ui.components.HeartViewerOverlayControls
import com.example.ui.components.PhotoEditorDialog
import com.example.ui.components.ZodiacThemeIcon
import com.example.ui.components.ZoomableImageDialog
import com.example.ui.i18n.AppStrings
import com.example.ui.theme.HeartGlow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HomeScreen(
    strings: AppStrings,
    isArabic: Boolean,
    settings: AppSettings,
    p2pState: P2pUiState,
    calendarItems: List<CalendarItemEntity>,
    notifications: List<ActivityNotificationEntity>,
    unreadLettersCount: Int,
    isShowcaseMode: Boolean = false,
    onSetShowcaseMode: (Boolean) -> Unit = {},
    onSendHeartPulse: () -> Unit,
    onOpenLoveLetters: () -> Unit,
    onStartVoiceCall: () -> Unit,
    onStartVideoCall: () -> Unit = {},
    onOpenCallLog: () -> Unit = {},
    onOpenCalendarTab: () -> Unit = {},
    onPinSpecialDay: (String) -> Unit = {},
    onAddCoverPhotos: (List<Uri>) -> Unit = {},
    onSaveEditedCover: (coverId: String?, editedPath: String) -> Unit = { _, _ -> },
    onRemoveCoverPhoto: (String) -> Unit = {},
    onRemoveCoverPhotos: (Collection<String>) -> Unit = { ids -> ids.forEach(onRemoveCoverPhoto) },
    onSetCoverMode: (String) -> Unit = {},
    onSetFloatingHearts: (Boolean) -> Unit = {},
    onClearPendingHeartPulse: () -> Unit = {},
    canTriggerPendingHeartPulse: Boolean = true,
    externalHeartBurstSeq: Long = 0L,
    onPendingHeartPulseBurst: () -> Unit = {},
    onResetCover: () -> Unit,
    onRequestOpenEditProfile: () -> Unit = {},
    onClearNotifications: () -> Unit,
    onMarkNotificationsRead: () -> Unit,
    onOpenNotifications: () -> Unit = {},
    onOpenNotification: (ActivityNotificationEntity) -> Unit = {},
    onUnpairKeepLocalData: () -> Unit = {},
    onUnpairAndWipeAllData: () -> Unit = {}
) {
    val context = LocalContext.current
    val uiScope = rememberCoroutineScope()
    val playSound = LocalSoundEffects.current
    var showDecorateDialog by remember { mutableStateOf(false) }
    var editingCoverEntry by remember { mutableStateOf<HomeCoverEntry?>(null) }
    var pendingDeleteCoverId by remember { mutableStateOf<String?>(null) }
    var isCoverSelectionMode by remember { mutableStateOf(false) }
    var selectedCoverIds by remember { mutableStateOf(setOf<String>()) }
    var actionTargetCoverEntry by remember { mutableStateOf<HomeCoverEntry?>(null) }
    var pendingBatchDeleteCoverIds by remember { mutableStateOf<List<String>>(emptyList()) }
    var showConfirmResetCover by remember { mutableStateOf(false) }
    var showSpecialDayPicker by remember { mutableStateOf(false) }
    var showMyMiniProfile by remember { mutableStateOf(false) }
    var showPartnerMiniProfile by remember { mutableStateOf(false) }
    var showPartnerCallTypeDialog by remember { mutableStateOf(false) }
    var showSaveShowcaseConfirm by remember { mutableStateOf(false) }
    var isSavingShowcase by remember { mutableStateOf(false) }
    var zoomImageModel by remember { mutableStateOf<Any?>(null) }
    var zoomImageIsPartner by remember { mutableStateOf(false) }
    var heartCurtainDirection by remember { mutableStateOf<String?>(null) }
    var oneShotBurstTrigger by remember { mutableIntStateOf(0) }
    var hudManuallyHidden by remember { mutableStateOf(false) }
    var showcaseZoom by remember { mutableFloatStateOf(1f) }
    var showcaseOffset by remember { mutableStateOf(Offset.Zero) }

    val multiCoverPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia()
    ) { uris ->
        if (uris.isNotEmpty()) onAddCoverPhotos(uris)
    }

    val mainSpecial = remember(calendarItems) {
        calendarItems.firstOrNull { it.kind == "SPECIAL_DAY" && it.showOnHome }
            ?: calendarItems.firstOrNull { it.kind == "SPECIAL_DAY" }
    }

    val todayEpoch = EpochDayUtils.localTodayEpochDay()
    val counterText = remember(mainSpecial, settings.isPaired, settings.lastPairedAt, todayEpoch, strings) {
        if (mainSpecial == null) {
            val fullDays = if (settings.isPaired && settings.lastPairedAt > 0L) {
                EpochDayUtils.computeElapsedFullDays24h(settings.lastPairedAt)
            } else {
                0L
            }
            when {
                fullDays < 1L -> null
                fullDays == 1L -> strings.togetherOneDayLabel
                else -> "${strings.togetherForDays} $fullDays ${strings.dayLabel}"
            }
        } else {
            val rawAnchor = mainSpecial.createdAt.takeIf { it > 0L }
                ?: settings.lastPairedAt.takeIf { it > 0L }
                ?: mainSpecial.updatedAt
            val anchorMs = if (rawAnchor > 0L && EpochDayUtils.millisToLocalEpochDay(rawAnchor) == mainSpecial.epochDay) {
                rawAnchor
            } else {
                0L
            }
            val state = EpochDayUtils.computeSpecialDayCounter(
                epochDay = mainSpecial.epochDay,
                countFromDayOne = mainSpecial.countFromDayOne,
                repeatAnnually = mainSpecial.repeatAnnually,
                todayEpochDay = todayEpoch,
                anchorTimestampMs = anchorMs
            )
            when {
                state.isCountdown && state.isToday -> strings.todayCountdownLabel
                state.isCountdown -> "${strings.daysLeftPrefix} ${state.days} ${strings.dayLabel}"
                state.days <= 0L -> null
                state.days == 1L -> strings.togetherOneDayLabel
                else -> "${strings.togetherForDays} ${state.days} ${strings.dayLabel}"
            }
        }
    }

    val pulseScaleState = rememberInfiniteTransition(label = "heart_pulse").animateFloat(
        initialValue = 0.92f,
        targetValue = 1.12f,
        animationSpec = infiniteRepeatable(
            animation = tween(1800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse"
    )

    val myDisplay = formatNameWithNickname(
        settings.myDisplayName,
        settings.myNickname,
        if (isArabic) "أنا" else "Me"
    )
    val partnerDisplay = formatNameWithNickname(
        settings.partnerName,
        settings.partnerCustomNickname.ifBlank { settings.partnerNickname },
        if (isArabic) "شريك حياتي" else "Partner"
    )

    val isDaytime = EpochDayUtils.isDaytimeLocalHour()
    val tempText = formatHeaderWeatherRange(
        tempC = settings.myWeatherTempC,
        maxC = settings.myWeatherMaxC,
        minC = settings.myWeatherMinC,
        unit = settings.temperatureUnit,
        isDaytime = isDaytime
    )
    val partnerTempText = formatHeaderWeatherRange(
        tempC = settings.partnerWeatherTempC,
        maxC = settings.partnerWeatherMaxC,
        minC = settings.partnerWeatherMinC,
        unit = settings.temperatureUnit,
        isDaytime = isDaytime
    )
    val myDetailedTempText = formatDetailedWeatherTemp(
        tempC = settings.myWeatherTempC,
        maxC = settings.myWeatherMaxC,
        minC = settings.myWeatherMinC,
        unit = settings.temperatureUnit,
        isDaytime = isDaytime,
        isArabic = isArabic
    )
    val partnerDetailedTempText = formatDetailedWeatherTemp(
        tempC = settings.partnerWeatherTempC,
        maxC = settings.partnerWeatherMaxC,
        minC = settings.partnerWeatherMinC,
        unit = settings.temperatureUnit,
        isDaytime = isDaytime,
        isArabic = isArabic
    )

    val presetPalettes = listOf(
        listOf(Color(0xFFF6ECE8), Color(0xFFE7B8C1), Color(0xFFC98B98)),
        listOf(Color(0xFFF5ECE3), Color(0xFFE5BEAA), Color(0xFFB57C75)),
        listOf(Color(0xFFEDE8F0), Color(0xFFC8ADC0), Color(0xFF8C6B7E)),
        listOf(Color(0xFF281D21), Color(0xFF53333D), Color(0xFF8B515F))
    )
    val chosenGradient = presetPalettes[settings.homeCoverPreset.coerceIn(0, presetPalettes.lastIndex)]
    val validCovers = remember(settings.homeCoverGallery, settings.homeCoverUri) {
        val list = settings.homeCoverGallery.filter { File(it.path).exists() }
        if (list.isNotEmpty()) {
            list
        } else {
            settings.homeCoverUri?.takeIf { File(it).exists() }?.let {
                listOf(HomeCoverEntry(id = "legacy_cover", path = it))
            } ?: emptyList()
        }
    }
    val pagerState = rememberPagerState(initialPage = 0, pageCount = { validCovers.size.coerceAtLeast(1) })

    LaunchedEffect(validCovers.size, settings.homeCoverMode) {
        if (validCovers.size > 1 && settings.homeCoverMode == "AUTO_25S") {
            while (isActive) {
                delay(25_000L)
                val count = validCovers.size
                if (count > 1) {
                    val nextPage = (pagerState.currentPage + 1) % count
                    pagerState.animateScrollToPage(nextPage)
                }
            }
        }
    }

    BackHandler(enabled = isShowcaseMode && heartCurtainDirection == null) {
        heartCurtainDirection = "EXIT"
    }

    LaunchedEffect(isShowcaseMode) {
        if (!isShowcaseMode) {
            hudManuallyHidden = false
            showcaseZoom = 1f
            showcaseOffset = Offset.Zero
        }
    }

    LaunchedEffect(validCovers.isEmpty(), isShowcaseMode) {
        if (isShowcaseMode && validCovers.isEmpty()) {
            heartCurtainDirection = null
            onSetShowcaseMode(false)
        }
    }

    LaunchedEffect(pagerState.currentPage) {
        showcaseZoom = 1f
        showcaseOffset = Offset.Zero
    }

    LaunchedEffect(settings.pendingHeartPulseForHome, canTriggerPendingHeartPulse) {
        if (settings.pendingHeartPulseForHome && canTriggerPendingHeartPulse) {
            delay(120L)
            oneShotBurstTrigger++
            onPendingHeartPulseBurst()
            onClearPendingHeartPulse()
        }
    }

    LaunchedEffect(externalHeartBurstSeq) {
        if (externalHeartBurstSeq > 0L) {
            oneShotBurstTrigger++
        }
    }

    val currentShowcaseCover = validCovers.getOrNull(pagerState.currentPage)
    val currentShowcaseOwnerName = remember(currentShowcaseCover, myDisplay, partnerDisplay) {
        when (currentShowcaseCover?.addedBy?.uppercase(Locale.US)) {
            "PARTNER" -> partnerDisplay
            else -> myDisplay
        }
    }
    val showShowcaseHud = isShowcaseMode && !hudManuallyHidden && showcaseZoom <= 1.01f

    val unreadNotifCount = remember(notifications) { notifications.count { !it.isRead } }

    Box(modifier = Modifier.fillMaxSize()) {
        // 1. Full-Bleed Romantic Cover Background (long-press opens showcase when cover exists; tap toggles HUD + pinch-to-zoom up to 8x)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .combinedClickable(
                    indication = null,
                    interactionSource = remember { MutableInteractionSource() },
                    onClick = {
                        if (isShowcaseMode) {
                            hudManuallyHidden = !hudManuallyHidden
                        }
                    },
                    onDoubleClick = {
                        if (isShowcaseMode && validCovers.isNotEmpty()) {
                            if (showcaseZoom > 1.5f) {
                                showcaseZoom = 1f
                                showcaseOffset = Offset.Zero
                            } else {
                                showcaseZoom = 4f
                            }
                        }
                    },
                    onLongClick = {
                        if (!isShowcaseMode && heartCurtainDirection == null && validCovers.isNotEmpty()) {
                            playSound(AppSoundEffect.TAP)
                            heartCurtainDirection = "ENTER"
                        }
                    }
                )
                .then(
                    if (isShowcaseMode && validCovers.isNotEmpty()) {
                        Modifier.pointerInput(pagerState.currentPage, isShowcaseMode) {
                            awaitEachGesture {
                                awaitFirstDown(requireUnconsumed = false)
                                do {
                                    val event = awaitPointerEvent()
                                    val pressedCount = event.changes.count { it.pressed }
                                    val zoomChange = event.calculateZoom()
                                    val panChange = event.calculatePan()
                                    if (pressedCount > 1 || showcaseZoom > 1.02f) {
                                        val nextScale = (showcaseZoom * zoomChange).coerceIn(1f, 8f)
                                        val nextOffset = if (nextScale <= 1.01f) {
                                            Offset.Zero
                                        } else {
                                            val maxX = size.width * (nextScale - 1f) * 0.5f
                                            val maxY = size.height * (nextScale - 1f) * 0.5f
                                            Offset(
                                                x = (showcaseOffset.x + panChange.x).coerceIn(-maxX, maxX),
                                                y = (showcaseOffset.y + panChange.y).coerceIn(-maxY, maxY)
                                            )
                                        }
                                        showcaseZoom = nextScale
                                        showcaseOffset = nextOffset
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
                .testTag("home_background_surface")
        ) {
            if (validCovers.isNotEmpty()) {
                HorizontalPager(
                    state = pagerState,
                    userScrollEnabled = validCovers.size > 1 &&
                        ((!isShowcaseMode && settings.homeCoverMode == "SWIPE") || (isShowcaseMode && showcaseZoom <= 1.02f)),
                    modifier = Modifier.fillMaxSize()
                ) { page ->
                    val entry = validCovers.getOrNull(page)
                    if (entry != null) {
                        val isCurrent = page == pagerState.currentPage && isShowcaseMode
                        AsyncImage(
                            model = File(entry.path),
                            contentDescription = strings.homeGreetingDefault,
                            contentScale = if (isShowcaseMode) ContentScale.Fit else ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxSize()
                                .then(
                                    if (isCurrent) {
                                        Modifier.graphicsLayer {
                                            scaleX = showcaseZoom
                                            scaleY = showcaseZoom
                                            translationX = showcaseOffset.x
                                            translationY = showcaseOffset.y
                                        }
                                    } else {
                                        Modifier
                                    }
                                )
                        )
                    }
                }
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Brush.verticalGradient(chosenGradient))
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        drawCircle(
                            color = Color.White.copy(alpha = 0.22f),
                            radius = size.width * 0.42f,
                            center = Offset(size.width * 0.22f, size.height * 0.42f)
                        )
                        drawCircle(
                            color = Color.White.copy(alpha = 0.16f),
                            radius = size.width * 0.50f,
                            center = Offset(size.width * 0.78f, size.height * 0.62f)
                        )
                        drawCircle(
                            color = Color(0xFFFFE5EB).copy(alpha = 0.20f),
                            radius = size.width * 0.30f,
                            center = Offset(size.width * 0.50f, size.height * 0.48f)
                        )
                    }
                    Column(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(horizontal = 28.dp)
                            .clip(RoundedCornerShape(22.dp))
                            .clickable {
                                multiCoverPicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            }
                            .padding(16.dp)
                            .testTag("empty_home_cover_prompt"),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        val density = LocalDensity.current
                        val twinHeartPath1 = remember(density) {
                            buildHeartPath(with(density) { 15.dp.toPx() })
                        }
                        val twinHeartPath2 = remember(density) {
                            buildHeartPath(with(density) { (15f * 1.05f).dp.toPx() })
                        }
                        Canvas(
                            modifier = Modifier
                                .size(width = 86.dp, height = 62.dp)
                                .graphicsLayer {
                                    val s = pulseScaleState.value
                                    scaleX = s
                                    scaleY = s
                                }
                        ) {
                            val w = size.width
                            val h = size.height
                            withTransform({
                                translate(left = w * 0.39f, top = h * 0.44f)
                                rotate(degrees = -14f, pivot = Offset.Zero)
                            }) {
                                drawPath(
                                    path = twinHeartPath1,
                                    color = Color(0xFFFF88AC).copy(alpha = 0.88f)
                                )
                            }
                            withTransform({
                                translate(left = w * 0.61f, top = h * 0.56f)
                                rotate(degrees = 14f, pivot = Offset.Zero)
                            }) {
                                drawPath(
                                    path = twinHeartPath2,
                                    color = Color(0xFFFFE5EE).copy(alpha = 0.96f)
                                )
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = Color.Black.copy(alpha = 0.25f)
                        ) {
                            Text(
                                text = strings.emptyHomeCoverPrompt,
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                            )
                        }
                    }
                }
            }
        }

        // Continuous upward floating hearts layer strictly when Home has cover photo(s) and not in showcase
        AnimatedVisibility(
            visible = !isShowcaseMode && settings.floatingHomeHeartsEnabled && validCovers.isNotEmpty(),
            enter = fadeIn(tween(260)),
            exit = fadeOut(tween(220))
        ) {
            ContinuousHomeFloatingHeartsOverlay()
        }

        // One-shot burst animation when user taps Love pulse or opens Home with a queued offline pulse
        if (!isShowcaseMode && oneShotBurstTrigger > 0) {
            OneShotFloatingHeartsBurst(trigger = oneShotBurstTrigger)
        }

        // Animated heart curtain rendered under HUD buttons when entering or exiting Showcase mode
        HeartCurtainTransitionOverlay(
            direction = heartCurtainDirection,
            backdropAlpha = 0.25f,
            onHalfway = {
                onSetShowcaseMode(heartCurtainDirection == "ENTER")
            },
            onFinished = {
                heartCurtainDirection = null
            }
        )

        AnimatedVisibility(
            visible = !isShowcaseMode,
            enter = fadeIn(tween(220)),
            exit = fadeOut(tween(220))
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                // Top soft frosted header scrim
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(180.dp)
                        .align(Alignment.TopCenter)
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
                                    MaterialTheme.colorScheme.surface.copy(alpha = 0.52f),
                                    Color.Transparent
                                )
                            )
                        )
                )

                // Bottom gentle scrim
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(145.dp)
                        .align(Alignment.BottomCenter)
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    Color.Transparent,
                                    Color.Black.copy(alpha = 0.28f)
                                )
                            )
                        )
                )

                // 2. Main Top Header (Avatars + Weather + Centered Counter & Couple Names)
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Top))
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .widthIn(max = 640.dp)
                            .fillMaxWidth()
                            .align(Alignment.TopCenter),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top
                    ) {
                        // Start: My Circular Avatar + Live Weather
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .clip(RoundedCornerShape(18.dp))
                                .clickable { showMyMiniProfile = true }
                                .padding(4.dp)
                                .testTag("home_mood_weather_card")
                        ) {
                            CoupleCircleAvatar(
                                name = myDisplay,
                                avatarPath = settings.myAvatarPath,
                                isOnline = true,
                                showOnlineDot = false,
                                isPartnerBorder = false
                            )
                            Spacer(Modifier.width(6.dp))
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(weatherToEmoji(settings.myWeather), fontSize = 18.sp)
                                if (tempText != null) {
                                    Text(
                                        text = tempText,
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                } else {
                                    Text(moodToEmoji(settings.myMood), fontSize = 12.sp)
                                }
                            }
                        }

                        // Center: Event Name, Bold Day Counter, Name ♥ Partner
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(16.dp))
                                .clickable { showSpecialDayPicker = true }
                                .padding(horizontal = 8.dp, vertical = 2.dp)
                                .testTag("home_day_counter_header")
                        ) {
                            Text(
                                text = mainSpecial?.title ?: strings.homeGreetingDefault,
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.82f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center
                            )
                            if (!counterText.isNullOrBlank()) {
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = counterText,
                                    style = MaterialTheme.typography.titleLarge.copy(
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 20.sp
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center
                                )
                            }
                            Spacer(Modifier.height(2.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = myDisplay,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(Modifier.width(4.dp))
                                Icon(
                                    Icons.Default.Favorite,
                                    contentDescription = null,
                                    tint = HeartGlow,
                                    modifier = Modifier
                                        .size(14.dp)
                                        .graphicsLayer {
                                            val s = pulseScaleState.value
                                            scaleX = s
                                            scaleY = s
                                        }
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = partnerDisplay,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        // End: Partner Weather + Circular Avatar
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .clip(RoundedCornerShape(18.dp))
                                .clickable { showPartnerMiniProfile = true }
                                .padding(4.dp)
                                .testTag("home_partner_avatar")
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(weatherToEmoji(settings.partnerWeather), fontSize = 18.sp)
                                if (partnerTempText != null) {
                                    Text(
                                        text = partnerTempText,
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                } else {
                                    Text(moodToEmoji(settings.partnerMood), fontSize = 12.sp)
                                }
                            }
                            Spacer(Modifier.width(6.dp))
                            CoupleCircleAvatar(
                                name = partnerDisplay,
                                avatarPath = settings.partnerAvatarPath,
                                isOnline = p2pState.isPartnerOnline,
                                showOnlineDot = false,
                                isPartnerBorder = true
                            )
                        }
                    }

                    // 3. Bottom Overlay: Theme-Adapted Circular Dock (Decorate, Letters, Heart Pulse, Call Log, Notifications)
                    Row(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(bottom = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FrostedHomeActionCircle(
                            icon = Icons.Default.Image,
                            contentDescription = strings.customizeHomeBtn,
                            badgeCount = 0,
                            onClick = {
                                playSound(AppSoundEffect.TAP)
                                showDecorateDialog = true
                            },
                            modifier = Modifier.testTag("home_decorate_button")
                        )
                        FrostedHomeActionCircle(
                            icon = Icons.Default.MailOutline,
                            contentDescription = strings.loveLettersBtn,
                            badgeCount = unreadLettersCount,
                            onClick = {
                                playSound(AppSoundEffect.LOVE_LETTER)
                                onOpenLoveLetters()
                            },
                            modifier = Modifier.testTag("home_love_letters_button")
                        )
                        FrostedHomeActionCircle(
                            icon = Icons.Default.Favorite,
                            contentDescription = strings.loveYouLotsBtn,
                            badgeCount = 0,
                            iconScaleProvider = { pulseScaleState.value },
                            onClick = {
                                oneShotBurstTrigger++
                                onSendHeartPulse()
                            },
                            modifier = Modifier.testTag("home_send_heart_button")
                        )
                        FrostedHomeActionCircle(
                            icon = Icons.Default.Call,
                            contentDescription = strings.callLogBtn,
                            badgeCount = 0,
                            onClick = {
                                playSound(AppSoundEffect.TAP)
                                onOpenCallLog()
                            },
                            modifier = Modifier.testTag("home_call_log_button")
                        )
                        FrostedHomeActionCircle(
                            icon = Icons.Default.Notifications,
                            contentDescription = strings.notificationsBtn,
                            badgeCount = unreadNotifCount,
                            onClick = {
                                playSound(AppSoundEffect.TAP)
                                onMarkNotificationsRead()
                                onOpenNotifications()
                            },
                            modifier = Modifier.testTag("home_notifications_button")
                        )
                    }
                }
            }
        }

        // Fullscreen Showcase Mode HUD: Unified with ZoomableImageViewer (Top-right Close + Bottom Owner & Save pills)
        AnimatedVisibility(
            visible = showShowcaseHud,
            enter = fadeIn(tween(180)),
            exit = fadeOut(tween(180)),
            modifier = Modifier.fillMaxSize()
        ) {
            HeartViewerOverlayControls(
                ownerName = if (currentShowcaseCover != null) currentShowcaseOwnerName else null,
                onOwnerClick = if (currentShowcaseCover != null) {
                    {
                        playSound(AppSoundEffect.TAP)
                        if (currentShowcaseCover.addedBy.equals("PARTNER", ignoreCase = true)) {
                            showPartnerMiniProfile = true
                        } else {
                            showMyMiniProfile = true
                        }
                    }
                } else null,
                closeText = strings.exitShowcaseBtn,
                saveText = strings.savePhotoBtn,
                isSaving = isSavingShowcase,
                onSavePhoto = {
                    if (!isSavingShowcase && currentShowcaseCover != null) {
                        playSound(AppSoundEffect.TAP)
                        showSaveShowcaseConfirm = true
                    }
                },
                onDismiss = {
                    playSound(AppSoundEffect.TAP)
                    if (heartCurtainDirection == null) {
                        heartCurtainDirection = "EXIT"
                    }
                },
                closeTestTag = "home_showcase_exit_button",
                ownerTestTag = "home_showcase_owner_pill",
                saveTestTag = "home_showcase_download_button"
            )
        }
    }

    // Zoomable Image Dialog (rendered BEFORE MiniProfilePopupDialog so clicking Owner stacks popup cleanly on top)
    zoomImageModel?.let { model ->
        ZoomableImageDialog(
            imageModel = model,
            contentDescription = if (zoomImageIsPartner) partnerDisplay else myDisplay,
            ownerName = if (zoomImageIsPartner) partnerDisplay else myDisplay,
            onOwnerClick = {
                if (zoomImageIsPartner) showPartnerMiniProfile = true else showMyMiniProfile = true
            },
            closeText = strings.closeBtn,
            saveText = strings.savePhotoBtn,
            confirmSaveTitle = strings.savePhotoConfirmTitle,
            confirmSaveBody = strings.savePhotoConfirmBody,
            confirmSaveYesText = strings.saveBtn,
            confirmSaveCancelText = strings.cancelBtn,
            savedSuccessText = strings.photoSavedMsg,
            saveFailedText = strings.photoSaveFailedMsg,
            onDismiss = { zoomImageModel = null }
        )
    }

    // Mini Profile Popup Card for ME
    val localizedMyLocation = remember(settings.myLocationLabel, settings.myCity, settings.myGovernorate, isArabic) {
        val raw = settings.myLocationLabel.ifBlank {
            listOf(settings.myCity, settings.myGovernorate).filter { it.isNotBlank() }.joinToString("، ")
        }
        EgyptLocationsCatalog.localizeLocationLabel(
            rawLabel = raw,
            governorateName = settings.myGovernorate,
            cityName = settings.myCity,
            isArabic = isArabic
        )
    }
    if (showMyMiniProfile) {
        MiniProfilePopupDialog(
            name = myDisplay,
            avatarPath = settings.myAvatarPath,
            age = settings.myAge,
            birthdayEpochDay = settings.myBirthdayEpochDay,
            birthdayText = settings.myBirthdayEpochDay?.let { EpochDayUtils.formatEpochDayUtc(it) },
            locationText = localizedMyLocation,
            weatherEmoji = weatherToEmoji(settings.myWeather),
            tempText = myDetailedTempText,
            conditionText = settings.myWeatherCondition,
            statusMessage = settings.myStatusMessage,
            statusEmoji = settings.myStatusEmoji,
            gender = settings.myGender,
            isPartner = false,
            isPartnerOnline = true,
            isArabic = isArabic,
            strings = strings,
            onTapPhotoZoom = {
                settings.myAvatarPath?.let { path ->
                    val f = File(path)
                    if (f.exists()) {
                        showMyMiniProfile = false
                        zoomImageIsPartner = false
                        zoomImageModel = f
                    }
                }
            },
            onPrimaryAction = {
                showMyMiniProfile = false
                if (isShowcaseMode) onSetShowcaseMode(false)
                onRequestOpenEditProfile()
            },
            onDismiss = { showMyMiniProfile = false }
        )
    }

    // Mini Profile Popup Card for PARTNER
    val localizedPartnerLocation = remember(settings.partnerLocationLabel, p2pState.isPartnerOnline, isArabic, strings) {
        if (settings.partnerLocationLabel.isBlank()) {
            if (p2pState.isPartnerOnline) strings.e2eeVerifiedBadge else strings.partnerOfflineNotice
        } else {
            EgyptLocationsCatalog.localizeLocationLabel(
                rawLabel = settings.partnerLocationLabel,
                isArabic = isArabic
            )
        }
    }
    if (showPartnerMiniProfile) {
        MiniProfilePopupDialog(
            name = partnerDisplay,
            avatarPath = settings.partnerAvatarPath,
            age = settings.partnerAge,
            birthdayEpochDay = settings.partnerBirthdayEpochDay,
            birthdayText = settings.partnerBirthdayEpochDay?.let { EpochDayUtils.formatEpochDayUtc(it) },
            locationText = localizedPartnerLocation,
            weatherEmoji = weatherToEmoji(settings.partnerWeather),
            tempText = partnerDetailedTempText,
            conditionText = settings.partnerWeatherCondition,
            statusMessage = settings.partnerStatusMessage,
            statusEmoji = settings.partnerStatusEmoji,
            gender = settings.partnerGender,
            isPartner = true,
            isPartnerOnline = p2pState.isPartnerOnline,
            isArabic = isArabic,
            strings = strings,
            onTapPhotoZoom = {
                settings.partnerAvatarPath?.let { path ->
                    val f = File(path)
                    if (f.exists()) {
                        showPartnerMiniProfile = false
                        zoomImageIsPartner = true
                        zoomImageModel = f
                    }
                }
            },
            onPrimaryAction = {
                showPartnerMiniProfile = false
                showPartnerCallTypeDialog = true
            },
            onDismiss = { showPartnerMiniProfile = false }
        )
    }

    if (showPartnerCallTypeDialog) {
        AlertDialog(
            onDismissRequest = { showPartnerCallTypeDialog = false },
            title = { Text(strings.chooseCallTypeTitle) },
            text = {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Button(
                        onClick = {
                            showPartnerCallTypeDialog = false
                            onStartVoiceCall()
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("choose_voice_call_btn")
                    ) {
                        Icon(Icons.Default.Call, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(strings.callVoiceAnsweredLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Button(
                        onClick = {
                            showPartnerCallTypeDialog = false
                            onStartVideoCall()
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("choose_video_call_btn")
                    ) {
                        Icon(Icons.Default.Videocam, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(strings.videoCallBtn, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                CircularCancelButton(
                    text = strings.cancelBtn,
                    onClick = { showPartnerCallTypeDialog = false }
                )
            }
        )
    }

    if (showSaveShowcaseConfirm && currentShowcaseCover != null) {
        AlertDialog(
            onDismissRequest = { if (!isSavingShowcase) showSaveShowcaseConfirm = false },
            title = { Text(strings.savePhotoConfirmTitle) },
            text = { Text(strings.savePhotoConfirmBody) },
            confirmButton = {
                CircularConfirmButton(
                    text = strings.saveBtn,
                    enabled = !isSavingShowcase,
                    onClick = {
                        isSavingShowcase = true
                        val filePath = currentShowcaseCover.path
                        uiScope.launch {
                            val saved = saveCoverFileToGallery(context, filePath)
                            isSavingShowcase = false
                            showSaveShowcaseConfirm = false
                            if (saved) playSound(AppSoundEffect.PHOTO_SAVED)
                            Toast.makeText(
                                context,
                                if (saved) strings.photoSavedMsg else strings.photoSaveFailedMsg,
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    }
                )
            },
            dismissButton = {
                CircularCancelButton(
                    text = strings.cancelBtn,
                    enabled = !isSavingShowcase,
                    onClick = { showSaveShowcaseConfirm = false }
                )
            }
        )
    }

    if (showDecorateDialog) {
        LaunchedEffect(validCovers) {
            if (validCovers.isEmpty()) {
                isCoverSelectionMode = false
                selectedCoverIds = emptySet()
            } else {
                val validIds = validCovers.map { it.id }.toSet()
                selectedCoverIds = selectedCoverIds.filter { it in validIds }.toSet()
            }
        }
        AlertDialog(
            onDismissRequest = {
                isCoverSelectionMode = false
                selectedCoverIds = emptySet()
                showDecorateDialog = false
            },
            title = { Text(strings.customizeHomeBtn) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = {
                            multiCoverPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("home_decorate_add_photos_button")
                    ) {
                        Icon(Icons.Default.Image, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(strings.pickCoverPhoto)
                    }

                    if (validCovers.isNotEmpty()) {
                        Text(
                            text = "${strings.coverGalleryTitle} (${validCovers.size})",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = strings.tapPhotoToEditHint,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (isCoverSelectionMode) {
                            val allSelected = validCovers.isNotEmpty() && validCovers.all { it.id in selectedCoverIds }
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.72f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 8.dp, vertical = 4.dp)
                                ) {
                                    TextButton(
                                        onClick = {
                                            selectedCoverIds = if (allSelected) emptySet() else validCovers.map { it.id }.toSet()
                                        },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                        modifier = Modifier.testTag("home_cover_select_all_button")
                                    ) {
                                        Text(
                                            text = if (allSelected) strings.clearSelectionBtn else strings.selectAllBtn,
                                            style = MaterialTheme.typography.labelMedium,
                                            maxLines = 1
                                        )
                                    }
                                    Spacer(Modifier.weight(1f))
                                    if (selectedCoverIds.isNotEmpty()) {
                                        Button(
                                            onClick = { pendingBatchDeleteCoverIds = selectedCoverIds.toList() },
                                            shape = CircleShape,
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = MaterialTheme.colorScheme.error,
                                                contentColor = MaterialTheme.colorScheme.onError
                                            ),
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                            modifier = Modifier.testTag("home_cover_delete_selected_button")
                                        ) {
                                            Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text(
                                                "${strings.deleteBtn} (${selectedCoverIds.size})",
                                                style = MaterialTheme.typography.labelMedium,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                    IconButton(
                                        onClick = {
                                            isCoverSelectionMode = false
                                            selectedCoverIds = emptySet()
                                        },
                                        modifier = Modifier.size(34.dp)
                                    ) {
                                        Icon(Icons.Default.Close, contentDescription = strings.cancelBtn, modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            contentPadding = PaddingValues(vertical = 4.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            items(validCovers, key = { it.id }) { entry ->
                                val isSelected = entry.id in selectedCoverIds
                                Box(
                                    modifier = Modifier
                                        .size(96.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .border(
                                            width = if (isSelected) 2.5.dp else 1.5.dp,
                                            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.primary.copy(alpha = 0.55f),
                                            shape = RoundedCornerShape(14.dp)
                                        )
                                        .combinedClickable(
                                            onClick = {
                                                if (isCoverSelectionMode) {
                                                    selectedCoverIds = if (isSelected) {
                                                        selectedCoverIds - entry.id
                                                    } else {
                                                        selectedCoverIds + entry.id
                                                    }
                                                } else {
                                                    actionTargetCoverEntry = entry
                                                }
                                            },
                                            onLongClick = {
                                                isCoverSelectionMode = true
                                                selectedCoverIds = selectedCoverIds + entry.id
                                            }
                                        )
                                        .testTag("home_cover_thumb_${entry.id}")
                                ) {
                                    AsyncImage(
                                        model = File(entry.path),
                                        contentDescription = strings.coverGalleryTitle,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                    if (isSelected) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.25f))
                                        )
                                        Icon(
                                            imageVector = Icons.Default.CheckCircle,
                                            contentDescription = strings.selectBtn,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .padding(6.dp)
                                                .size(22.dp)
                                                .background(Color.White, CircleShape)
                                        )
                                    }
                                }
                            }
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(IntrinsicSize.Min)
                        ) {
                            FilterChip(
                                selected = settings.homeCoverMode == "AUTO_25S",
                                onClick = { onSetCoverMode("AUTO_25S") },
                                label = {
                                    Text(
                                        strings.coverModeAuto25s,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        textAlign = TextAlign.Center,
                                        style = MaterialTheme.typography.labelSmall,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .testTag("cover_mode_auto_25s")
                            )
                            FilterChip(
                                selected = settings.homeCoverMode == "SWIPE",
                                onClick = { onSetCoverMode("SWIPE") },
                                label = {
                                    Text(
                                        strings.coverModeSwipe,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        textAlign = TextAlign.Center,
                                        style = MaterialTheme.typography.labelSmall,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .testTag("cover_mode_swipe")
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onSetFloatingHearts(!settings.floatingHomeHeartsEnabled) }
                            .padding(horizontal = 4.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = strings.floatingHeartsToggleLabel,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f)
                        )
                        Switch(
                            checked = settings.floatingHomeHeartsEnabled,
                            onCheckedChange = { onSetFloatingHearts(it) },
                            modifier = Modifier.testTag("home_floating_hearts_switch")
                        )
                    }

                    OutlinedButton(
                        onClick = {
                            showConfirmResetCover = true
                        },
                        border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("home_reset_cover_button")
                    ) {
                        Icon(Icons.Default.RestartAlt, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text(strings.resetHomeBtn)
                    }
                }
            },
            confirmButton = {
                CircularConfirmButton(
                    text = strings.closeBtn,
                    onClick = {
                        isCoverSelectionMode = false
                        selectedCoverIds = emptySet()
                        showDecorateDialog = false
                    }
                )
            }
        )
    }

    actionTargetCoverEntry?.let { targetEntry ->
        AlertDialog(
            onDismissRequest = { actionTargetCoverEntry = null },
            title = { Text(strings.coverGalleryTitle) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            editingCoverEntry = targetEntry
                            actionTargetCoverEntry = null
                        },
                        shape = CircleShape,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("home_cover_action_edit")
                    ) {
                        Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(strings.editPhotoBtn)
                    }
                    OutlinedButton(
                        onClick = {
                            isCoverSelectionMode = true
                            selectedCoverIds = selectedCoverIds + targetEntry.id
                            actionTargetCoverEntry = null
                        },
                        shape = CircleShape,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("home_cover_action_select")
                    ) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(strings.selectBtn)
                    }
                    Button(
                        onClick = {
                            pendingDeleteCoverId = targetEntry.id
                            actionTargetCoverEntry = null
                        },
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("home_cover_action_delete")
                    ) {
                        Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(strings.deleteBtn)
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                CircularCancelButton(
                    text = strings.cancelBtn,
                    onClick = { actionTargetCoverEntry = null }
                )
            }
        )
    }

    if (pendingBatchDeleteCoverIds.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { pendingBatchDeleteCoverIds = emptyList() },
            title = { Text(strings.deleteConfirmTitle) },
            text = { Text(strings.deleteBatchConfirmBody) },
            confirmButton = {
                EqualWidthDialogActionRow(
                    cancelText = strings.cancelBtn,
                    confirmText = strings.deleteBtn,
                    confirmColors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    onCancel = { pendingBatchDeleteCoverIds = emptyList() },
                    onConfirm = {
                        onRemoveCoverPhotos(pendingBatchDeleteCoverIds)
                        selectedCoverIds = emptySet()
                        isCoverSelectionMode = false
                        pendingBatchDeleteCoverIds = emptyList()
                    }
                )
            }
        )
    }

    pendingDeleteCoverId?.let { coverId ->
        AlertDialog(
            onDismissRequest = { pendingDeleteCoverId = null },
            title = { Text(strings.deleteConfirmTitle) },
            text = { Text(strings.deleteCoverConfirmBody) },
            confirmButton = {
                EqualWidthDialogActionRow(
                    cancelText = strings.cancelBtn,
                    confirmText = strings.deleteBtn,
                    confirmColors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    onCancel = { pendingDeleteCoverId = null },
                    onConfirm = {
                        onRemoveCoverPhoto(coverId)
                        pendingDeleteCoverId = null
                    }
                )
            }
        )
    }

    if (showConfirmResetCover) {
        AlertDialog(
            onDismissRequest = { showConfirmResetCover = false },
            title = { Text(strings.deleteConfirmTitle) },
            text = { Text(strings.resetCoverConfirmBody) },
            confirmButton = {
                EqualWidthDialogActionRow(
                    cancelText = strings.cancelBtn,
                    confirmText = strings.deleteBtn,
                    confirmColors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    onCancel = { showConfirmResetCover = false },
                    onConfirm = {
                        onResetCover()
                        showConfirmResetCover = false
                        showDecorateDialog = false
                    }
                )
            }
        )
    }

    // In-app Photo Editor when tapping any cover photo inside Decorate Home
    editingCoverEntry?.let { entry ->
        val file = File(entry.path)
        if (file.exists()) {
            PhotoEditorDialog(
                imageUri = Uri.fromFile(file),
                isArabic = isArabic,
                saveText = strings.saveBtn,
                cancelText = strings.cancelBtn,
                onSavedEditedPath = { editedPath ->
                    onSaveEditedCover(entry.id, editedPath)
                },
                onDismiss = {
                    editingCoverEntry = null
                }
            )
        }
    }

    if (showSpecialDayPicker) {
        val specialDays = remember(calendarItems) {
            calendarItems.filter { it.kind == "SPECIAL_DAY" }
        }
        AlertDialog(
            onDismissRequest = { showSpecialDayPicker = false },
            title = { Text(strings.homeSpecialDayPickerTitle) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = strings.homeSpecialDayPickerSubtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (specialDays.isEmpty()) {
                        Text(
                            text = strings.addCalendarItem,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        specialDays.take(8).forEach { sp ->
                            val rawAnchor = sp.createdAt.takeIf { it > 0L }
                                ?: settings.lastPairedAt.takeIf { it > 0L }
                                ?: sp.updatedAt
                            val anchorMs = if (rawAnchor > 0L && EpochDayUtils.millisToLocalEpochDay(rawAnchor) == sp.epochDay) {
                                rawAnchor
                            } else {
                                0L
                            }
                            val cs = EpochDayUtils.computeSpecialDayCounter(
                                epochDay = sp.epochDay,
                                countFromDayOne = sp.countFromDayOne,
                                repeatAnnually = sp.repeatAnnually,
                                todayEpochDay = todayEpoch,
                                anchorTimestampMs = anchorMs
                            )
                            val countLabel = when {
                                cs.isCountdown && cs.isToday -> strings.todayCountdownLabel
                                cs.isCountdown -> "${strings.daysLeftPrefix} ${cs.days} ${strings.dayLabel}"
                                cs.days == 0L -> "${strings.togetherForDays} ${strings.lessThanOneDayLabel}"
                                cs.days == 1L -> strings.togetherOneDayLabel
                                else -> "${strings.togetherForDays} ${cs.days} ${strings.dayLabel}"
                            }
                            val isPinned = mainSpecial?.id == sp.id
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = if (isPinned) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable {
                                        onPinSpecialDay(sp.id)
                                        showSpecialDayPicker = false
                                    }
                                    .testTag("home_pick_special_day_${sp.id}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = sp.title,
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                                        )
                                        Text(
                                            text = "$countLabel • ${EpochDayUtils.formatEpochDayUtc(sp.epochDay)}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Icon(
                                        imageVector = Icons.Default.Favorite,
                                        contentDescription = strings.pinSpecialDayForHomeBtn,
                                        tint = if (isPinned) HeartGlow else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                CircularConfirmButton(
                    text = strings.openFullCalendarBtn,
                    onClick = {
                        showSpecialDayPicker = false
                        onOpenCalendarTab()
                    }
                )
            },
            dismissButton = {
                CircularCancelButton(
                    text = strings.closeBtn,
                    onClick = { showSpecialDayPicker = false }
                )
            }
        )
    }
}

@Composable
internal fun MiniProfilePopupDialog(
    name: String,
    avatarPath: String?,
    age: Int?,
    birthdayEpochDay: Long?,
    birthdayText: String?,
    locationText: String,
    weatherEmoji: String,
    tempText: String?,
    conditionText: String,
    statusMessage: String = "",
    statusEmoji: String = "",
    gender: String = "",
    isPartner: Boolean,
    isPartnerOnline: Boolean,
    isArabic: Boolean,
    strings: AppStrings,
    onTapPhotoZoom: () -> Unit,
    onPrimaryAction: () -> Unit,
    onDismiss: () -> Unit
) {
    val avatarFile = remember(avatarPath) { avatarPath?.let { File(it) }?.takeIf { it.exists() } }
    val avatarBorderColor = if (isPartner && isPartnerOnline) {
        Color(0xFF22C55E)
    } else {
        HeartGlow
    }
    val zodiacInfo = remember(birthdayEpochDay) {
        birthdayEpochDay?.let { EpochDayUtils.getZodiacSign(it) }
    }
    Dialog(onDismissRequest = onDismiss) {
        Card(
            shape = RoundedCornerShape(28.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(92.dp)
                        .shadow(6.dp, CircleShape)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer)
                        .border(3.dp, avatarBorderColor, CircleShape)
                        .clickable(enabled = avatarFile != null) { onTapPhotoZoom() },
                    contentAlignment = Alignment.Center
                ) {
                    if (avatarFile != null) {
                        AsyncImage(
                            model = avatarFile,
                            contentDescription = name,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Text(
                            text = name.trim().take(1).uppercase(Locale.getDefault()),
                            style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                Text(name, style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold))
                val genderLabel = when (gender.uppercase(Locale.US)) {
                    "MALE" -> "♂ ${strings.genderMale}"
                    "FEMALE" -> "♀ ${strings.genderFemale}"
                    else -> null
                }
                val infoLine = listOfNotNull(
                    genderLabel,
                    age?.let { if (isArabic) "$it سنة" else "Age $it" },
                    birthdayText
                ).joinToString(" • ")
                if (infoLine.isNotBlank()) {
                    Text(
                        text = infoLine,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
                if (zodiacInfo != null) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        ) {
                            ZodiacThemeIcon(
                                zodiacId = zodiacInfo.id,
                                contentDescription = if (isArabic) zodiacInfo.nameAr else zodiacInfo.nameEn,
                                size = 24.dp
                            )
                            Text(
                                text = if (isArabic) zodiacInfo.nameAr else zodiacInfo.nameEn,
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
                if (statusMessage.isNotBlank() || statusEmoji.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "${statusEmoji.ifBlank { "💬" }} $statusMessage".trim(),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }
                if (locationText.isNotBlank()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Default.LocationOn,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = locationText,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (conditionText.isNotBlank() || tempText != null) {
                    Text(
                        text = "$weatherEmoji ${tempText ?: ""} $conditionText".trim(),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        textAlign = TextAlign.Center
                    )
                }

                Spacer(Modifier.height(4.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Button(
                        onClick = onPrimaryAction,
                        modifier = Modifier
                            .weight(1f)
                            .testTag(if (isPartner) "mini_profile_free_call_button" else "mini_profile_edit_button")
                    ) {
                        Icon(
                            if (isPartner) Icons.Default.Call else Icons.Default.Edit,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            if (isPartner) strings.freeVoiceCallBtn else strings.editProfileBtn,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    OutlinedButton(
                        onClick = onDismiss,
                        border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("mini_profile_close_button")
                    ) {
                        Text(strings.closeBtn, maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
private fun ContinuousHomeFloatingHeartsOverlay() {
    val phase by rememberInfiniteTransition(label = "continuous_home_hearts").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 36000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "floating_phase"
    )
    val specs = remember {
        val palette = listOf(
            Color(0xFFFF6B95),
            Color(0xFFFF93B2),
            Color(0xFFFFCAD9),
            Color(0xFFE11D48),
            Color(0xFFF43F5E)
        )
        List(20) { i ->
            CurtainHeartSpec(
                xFraction = ((i * 0.137f + 0.08f) % 0.90f) + 0.05f,
                yOffsetFraction = (i * 0.19f) % 1.0f,
                radiusDp = 6.5f + ((i * 2) % 4),
                color = palette[i % palette.size],
                speedMult = 1f,
                swayPx = 10f + (i % 4) * 5f
            )
        }
    }
    val density = LocalDensity.current
    val pathByRadiusDp = remember(density, specs) {
        specs.map { it.radiusDp }.distinct().associateWith { rDp ->
            buildHeartPath(with(density) { rDp.dp.toPx() })
        }
    }
    Canvas(modifier = Modifier.fillMaxSize()) {
        val w = size.width.coerceAtLeast(1f)
        val h = size.height.coerceAtLeast(1f)
        specs.forEachIndexed { idx, spec ->
            val progress = (phase + spec.yOffsetFraction) % 1f
            val cy = h * (1.06f - progress * 1.18f)
            val cx = w * spec.xFraction + sin(progress * 2f * PI.toFloat() + idx) * spec.swayPx
            val alpha = when {
                progress < 0.12f -> progress / 0.12f
                progress > 0.85f -> (1f - progress) / 0.15f
                else -> 1f
            }.coerceIn(0f, 1f) * 0.72f
            val heartPath = pathByRadiusDp[spec.radiusDp] ?: return@forEachIndexed
            withTransform({
                translate(left = cx, top = cy)
            }) {
                drawPath(path = heartPath, color = spec.color.copy(alpha = alpha))
            }
        }
    }
}

@Composable
private fun OneShotFloatingHeartsBurst(trigger: Int) {
    val progress = remember(trigger) { Animatable(0f) }
    LaunchedEffect(trigger) {
        progress.snapTo(0f)
        progress.animateTo(1f, tween(durationMillis = 2600, easing = FastOutSlowInEasing))
    }
    if (progress.value >= 1f) return
    val specs = remember {
        val palette = listOf(Color(0xFFFF6B95), Color(0xFFFF93B2), Color(0xFFE11D48), Color(0xFFF43F5E))
        List(18) { i ->
            CurtainHeartSpec(
                xFraction = 0.12f + (i / 17f) * 0.76f,
                yOffsetFraction = (i % 4) * 0.08f,
                radiusDp = 6.5f + (i % 4) * 1.0f,
                color = palette[i % palette.size],
                speedMult = 1.05f + (i % 3) * 0.14f,
                swayPx = 14f
            )
        }
    }
    val density = LocalDensity.current
    val pathByRadiusDp = remember(density, specs) {
        specs.map { it.radiusDp }.distinct().associateWith { rDp ->
            buildHeartPath(with(density) { rDp.dp.toPx() })
        }
    }
    Canvas(modifier = Modifier.fillMaxSize()) {
        val p = progress.value
        val w = size.width.coerceAtLeast(1f)
        val h = size.height.coerceAtLeast(1f)
        val alpha = (1f - p).coerceIn(0f, 1f)
        specs.forEachIndexed { idx, spec ->
            val travel = p * spec.speedMult
            val cy = h * (0.94f + spec.yOffsetFraction - travel * 0.85f)
            val cx = w * spec.xFraction + sin(travel * 4f * PI.toFloat() + idx) * spec.swayPx
            val heartPath = pathByRadiusDp[spec.radiusDp] ?: return@forEachIndexed
            withTransform({
                translate(left = cx, top = cy)
            }) {
                drawPath(path = heartPath, color = spec.color.copy(alpha = alpha * 0.9f))
            }
        }
    }
}

private fun buildHeartPath(radiusPx: Float): Path = Path().apply {
    val r = radiusPx.coerceAtLeast(1f)
    moveTo(0f, -0.35f * r)
    cubicTo(-0.32f * r, -0.95f * r, -1.15f * r, -0.68f * r, -1.0f * r, 0.08f * r)
    cubicTo(-0.85f * r, 0.68f * r, -0.22f * r, 0.95f * r, 0f, 1.15f * r)
    cubicTo(0.22f * r, 0.95f * r, 0.85f * r, 0.68f * r, 1.0f * r, 0.08f * r)
    cubicTo(1.15f * r, -0.68f * r, 0.32f * r, -0.95f * r, 0f, -0.35f * r)
    close()
}

private data class CurtainHeartSpec(
    val xFraction: Float,
    val yOffsetFraction: Float,
    val radiusDp: Float,
    val color: Color,
    val speedMult: Float,
    val swayPx: Float
)

@Composable
internal fun HeartCurtainTransitionOverlay(
    direction: String?,
    onHalfway: () -> Unit,
    onFinished: () -> Unit,
    backdropAlpha: Float = 0.96f,
    testTag: String = "home_heart_curtain_overlay"
) {
    if (direction == null) return
    val progress = remember(direction) { Animatable(0f) }
    val specs = remember {
        val palette = listOf(
            Color(0xFFFF6B95),
            Color(0xFFFF93B2),
            Color(0xFFFFCAD9),
            Color(0xFFE11D48),
            Color(0xFFF43F5E),
            Color(0xFFFFE4EC)
        )
        List(72) { idx ->
            val col = idx % 8
            val row = idx / 8
            CurtainHeartSpec(
                xFraction = ((col * 0.125f) + ((row % 3) * 0.032f)).coerceIn(0.02f, 0.96f),
                yOffsetFraction = (row / 8f) * 0.95f,
                radiusDp = 7.5f + ((idx * 3) % 5),
                color = palette[idx % palette.size],
                speedMult = 1.10f + (idx % 4) * 0.16f,
                swayPx = 12f + (idx % 5) * 4f
            )
        }
    }
    val density = LocalDensity.current
    val pathByRadiusDp = remember(density, specs) {
        specs.map { it.radiusDp }.distinct().associateWith { rDp ->
            buildHeartPath(with(density) { rDp.dp.toPx() })
        }
    }

    LaunchedEffect(direction) {
        progress.snapTo(0f)
        progress.animateTo(
            targetValue = 0.50f,
            animationSpec = tween(durationMillis = 360, easing = FastOutSlowInEasing)
        )
        onHalfway()
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 400, easing = FastOutSlowInEasing)
        )
        onFinished()
    }

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {}
                .testTag(testTag)
        ) {
            val p = progress.value
            val curtainAlpha = when {
                p < 0.22f -> p / 0.22f
                p > 0.72f -> (1f - p) / 0.28f
                else -> 1f
            }.coerceIn(0f, 1f)

            drawRect(color = Color(0xFFD83B66).copy(alpha = backdropAlpha * curtainAlpha))

            val wPx = size.width.coerceAtLeast(1f)
            val hPx = size.height.coerceAtLeast(1f)
            specs.forEachIndexed { idx, spec ->
                val travel = (p * spec.speedMult).coerceIn(0f, 1.35f)
                val cy = hPx * (1.06f + spec.yOffsetFraction * 0.72f - travel * 1.56f)
                val cx = wPx * spec.xFraction + sin(travel * 4f * PI.toFloat() + idx) * spec.swayPx
                val heartPath = pathByRadiusDp[spec.radiusDp] ?: return@forEachIndexed
                withTransform({
                    translate(left = cx, top = cy)
                }) {
                    drawPath(
                        path = heartPath,
                        color = spec.color.copy(alpha = curtainAlpha)
                    )
                }
            }
        }
    }
}

@Composable
private fun CoupleCircleAvatar(
    name: String,
    avatarPath: String?,
    isOnline: Boolean,
    showOnlineDot: Boolean,
    isPartnerBorder: Boolean = false
) {
    val borderColor = if (isPartnerBorder && isOnline) {
        Color(0xFF22C55E)
    } else {
        HeartGlow
    }
    Box(modifier = Modifier.size(52.dp)) {
        val avatarFile = remember(avatarPath) { avatarPath?.let { File(it) }?.takeIf { it.exists() } }
        Box(
            modifier = Modifier
                .size(44.dp)
                .align(Alignment.Center)
                .shadow(4.dp, CircleShape)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer)
                .border(if (isPartnerBorder) 2.5.dp else 2.dp, borderColor, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            if (avatarFile != null) {
                AsyncImage(
                    model = avatarFile,
                    contentDescription = name,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Text(
                    text = name.trim().take(1).uppercase(Locale.getDefault()),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
        }
        if (showOnlineDot) {
            Box(
                modifier = Modifier
                    .size(14.dp)
                    .align(Alignment.BottomEnd)
                    .padding(1.dp)
                    .clip(CircleShape)
                    .background(if (isOnline) Color(0xFF22C55E) else Color(0xFF9CA3AF))
                    .border(2.dp, Color.White, CircleShape)
                    .testTag("home_partner_online_dot")
            )
        }
    }
}

@Composable
private fun FrostedHomeActionCircle(
    icon: ImageVector,
    contentDescription: String,
    badgeCount: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    iconTint: Color? = null,
    iconScaleProvider: () -> Float = { 1f }
) {
    val circleBg = MaterialTheme.colorScheme.surface.copy(alpha = 0.84f)
    val circleBorder = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
    val finalTint = iconTint ?: MaterialTheme.colorScheme.onSurface
    Box(
        modifier = modifier
            .size(48.dp)
            .shadow(4.dp, CircleShape)
            .clip(CircleShape)
            .background(circleBg)
            .border(1.dp, circleBorder, CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = finalTint,
            modifier = Modifier
                .size(22.dp)
                .graphicsLayer {
                    val s = iconScaleProvider()
                    scaleX = s
                    scaleY = s
                }
        )
        if (badgeCount > 0) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(7.dp)
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(HeartGlow)
                    .border(1.dp, MaterialTheme.colorScheme.surface, CircleShape)
            )
        }
    }
}

private suspend fun saveCoverFileToGallery(context: Context, filePath: String): Boolean =
    withContext(Dispatchers.IO) {
        runCatching {
            val file = File(filePath)
            if (!file.exists()) return@withContext false
            val bytes = file.readBytes()
            val filename = "Baynana_${System.currentTimeMillis()}.jpg"
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, filename)
                    put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                    put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/Baynana")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return@withContext false
                resolver.openOutputStream(uri)?.use { it.write(bytes) }
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                true
            } else {
                val dir = File(
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES),
                    "Baynana"
                ).apply { mkdirs() }
                File(dir, filename).writeBytes(bytes)
                true
            }
        }.getOrDefault(false)
    }

private fun formatTemperature(tempC: Double?, unit: String): String? {
    if (tempC == null) return null
    return if (unit.equals("F", ignoreCase = true)) {
        "${((tempC * 9.0 / 5.0) + 32.0).roundToInt()}°F"
    } else {
        "${tempC.roundToInt()}°C"
    }
}

internal fun formatHeaderWeatherRange(
    tempC: Double?,
    maxC: Double?,
    minC: Double?,
    unit: String,
    @Suppress("UNUSED_PARAMETER") isDaytime: Boolean
): String? {
    val selectedC = tempC ?: maxC ?: minC
    return formatTemperature(selectedC, unit)
}

internal fun formatDetailedWeatherTemp(
    tempC: Double?,
    maxC: Double?,
    minC: Double?,
    unit: String,
    @Suppress("UNUSED_PARAMETER") isDaytime: Boolean,
    @Suppress("UNUSED_PARAMETER") isArabic: Boolean
): String? {
    val selectedC = tempC ?: maxC ?: minC
    return formatTemperature(selectedC, unit)
}

internal fun weatherToEmoji(raw: String): String = when (raw.lowercase(Locale.US)) {
    "sunny", "clear" -> "☀️"
    "cloudy" -> "⛅"
    "rainy" -> "🌧️"
    "night" -> "🌙"
    else -> raw.ifBlank { "☀️" }
}

private fun moodToEmoji(raw: String): String = when (raw.lowercase(Locale.US)) {
    "happy" -> "😊"
    "loving" -> "🥰"
    "sleepy" -> "😴"
    else -> raw.ifBlank { "🥰" }
}
