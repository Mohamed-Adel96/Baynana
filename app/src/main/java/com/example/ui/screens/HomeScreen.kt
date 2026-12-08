package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.MailOutline
import androidx.compose.material.icons.filled.Notifications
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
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
import com.example.core.p2p.P2pUiState
import com.example.core.time.EpochDayUtils
import com.example.data.db.ActivityNotificationEntity
import com.example.data.db.CalendarItemEntity
import com.example.data.prefs.AppSettings
import com.example.data.prefs.HomeCoverEntry
import com.example.data.prefs.formatNameWithNickname
import com.example.ui.components.PhotoEditorDialog
import com.example.ui.components.ZoomableImageDialog
import com.example.ui.i18n.AppStrings
import com.example.ui.theme.HeartGlow
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.PI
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
    onOpenCalendarTab: () -> Unit = {},
    onPinSpecialDay: (String) -> Unit = {},
    onAddCoverPhotos: (List<Uri>) -> Unit = {},
    onSaveEditedCover: (coverId: String?, editedPath: String) -> Unit = { _, _ -> },
    onRemoveCoverPhoto: (String) -> Unit = {},
    onSetCoverMode: (String) -> Unit = {},
    onResetCover: () -> Unit,
    onRequestOpenEditProfile: () -> Unit = {},
    onClearNotifications: () -> Unit,
    onMarkNotificationsRead: () -> Unit,
    onOpenNotification: (ActivityNotificationEntity) -> Unit = {},
    onUnpairKeepLocalData: () -> Unit = {},
    onUnpairAndWipeAllData: () -> Unit = {}
) {
    var showDecorateDialog by remember { mutableStateOf(false) }
    var editingCoverEntry by remember { mutableStateOf<HomeCoverEntry?>(null) }
    var showNotifDialog by remember { mutableStateOf(false) }
    var showSpecialDayPicker by remember { mutableStateOf(false) }
    var showMyMiniProfile by remember { mutableStateOf(false) }
    var showPartnerMiniProfile by remember { mutableStateOf(false) }
    var showDisconnectChoiceDialog by remember { mutableStateOf(false) }
    var zoomImageModel by remember { mutableStateOf<Any?>(null) }
    var heartCurtainDirection by remember { mutableStateOf<String?>(null) }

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
    val counterText = remember(mainSpecial, settings.lastPairedAt, todayEpoch, strings) {
        if (mainSpecial == null) {
            "${strings.togetherForDays} ${strings.lessThanOneDayLabel}"
        } else {
            val rawAnchor = if (mainSpecial.id == "special_first_day") {
                settings.lastPairedAt.takeIf { it > 0L } ?: mainSpecial.updatedAt
            } else {
                0L
            }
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
                state.days == 0L -> "${strings.togetherForDays} ${strings.lessThanOneDayLabel}"
                else -> "${strings.togetherForDays} ${state.days} ${strings.dayLabel}"
            }
        }
    }

    val pulseScale by rememberInfiniteTransition(label = "heart_pulse").animateFloat(
        initialValue = 0.92f,
        targetValue = 1.12f,
        animationSpec = infiniteRepeatable(
            animation = tween(900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse"
    )

    val floatOffset by rememberInfiniteTransition(label = "sticker_float").animateFloat(
        initialValue = -6f,
        targetValue = 6f,
        animationSpec = infiniteRepeatable(
            animation = tween(1800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "float"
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

    val unreadNotifCount = remember(notifications) { notifications.count { !it.isRead } }

    Box(modifier = Modifier.fillMaxSize()) {
        // 1. Full-Bleed Romantic Cover Background (long-press background for 1s heart-curtain showcase mode)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .combinedClickable(
                    indication = null,
                    interactionSource = remember { MutableInteractionSource() },
                    onClick = {},
                    onLongClick = {
                        if (!isShowcaseMode && heartCurtainDirection == null) {
                            heartCurtainDirection = "ENTER"
                        }
                    }
                )
                .testTag("home_background_surface")
        ) {
            if (validCovers.isNotEmpty()) {
                HorizontalPager(
                    state = pagerState,
                    userScrollEnabled = validCovers.size > 1 && (settings.homeCoverMode == "SWIPE" || isShowcaseMode),
                    modifier = Modifier.fillMaxSize()
                ) { page ->
                    val entry = validCovers.getOrNull(page)
                    if (entry != null) {
                        AsyncImage(
                            model = File(entry.path),
                            contentDescription = strings.homeGreetingDefault,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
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
                        Text("💞", fontSize = 68.sp, modifier = Modifier.scale(pulseScale))
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = strings.homeGreetingDefault,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = Color.White.copy(alpha = 0.95f),
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(6.dp))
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
                        .statusBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 14.dp)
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
                            Spacer(Modifier.height(2.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .clickable { onSendHeartPulse() }
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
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
                                    contentDescription = strings.sendHeartPulse,
                                    tint = HeartGlow,
                                    modifier = Modifier
                                        .size(14.dp)
                                        .scale(pulseScale)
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
                                isOnline = p2pState.isConnected,
                                showOnlineDot = false,
                                isPartnerBorder = true
                            )
                        }
                    }

                    // 3. Bottom Overlay: Transparent Heart-Shaped "بحبك موت" Button + 5-Icon Dock
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(bottom = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        FloatingHeartLoveButton(
                            text = strings.loveYouLotsBtn,
                            isArabic = isArabic,
                            pulseScale = pulseScale,
                            floatOffset = floatOffset,
                            onClick = onSendHeartPulse,
                            modifier = Modifier.testTag("home_send_heart_button")
                        )

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            FrostedHomeActionCircle(
                                icon = Icons.Default.Image,
                                contentDescription = strings.customizeHomeBtn,
                                badgeCount = 0,
                                onClick = { showDecorateDialog = true },
                                modifier = Modifier.testTag("home_decorate_button")
                            )
                            FrostedHomeActionCircle(
                                icon = Icons.Default.MailOutline,
                                contentDescription = strings.loveLettersBtn,
                                badgeCount = unreadLettersCount,
                                onClick = onOpenLoveLetters,
                                modifier = Modifier.testTag("home_love_letters_button")
                            )
                            FrostedHomeActionCircle(
                                icon = Icons.Default.Call,
                                contentDescription = strings.freeVoiceCallBtn,
                                badgeCount = 0,
                                onClick = onStartVoiceCall,
                                modifier = Modifier.testTag("home_voice_call_button")
                            )
                            FrostedHomeActionCircle(
                                icon = Icons.Default.Videocam,
                                contentDescription = strings.videoCallBtn,
                                badgeCount = 0,
                                onClick = onStartVideoCall,
                                modifier = Modifier.testTag("home_video_call_button")
                            )
                            FrostedHomeActionCircle(
                                icon = Icons.Default.Notifications,
                                contentDescription = strings.notificationsBtn,
                                badgeCount = unreadNotifCount,
                                onClick = {
                                    onMarkNotificationsRead()
                                    showNotifDialog = true
                                },
                                modifier = Modifier.testTag("home_notifications_button")
                            )
                        }
                    }
                }
            }
        }

        // Fullscreen Showcase Mode: Clean unobstructed cover photo + Top-Right Circular Close button
        AnimatedVisibility(
            visible = isShowcaseMode,
            enter = fadeIn(tween(180)),
            exit = fadeOut(tween(180))
        ) {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Box(modifier = Modifier.fillMaxSize()) {
                    IconButton(
                        onClick = {
                            if (heartCurtainDirection == null) {
                                heartCurtainDirection = "EXIT"
                            }
                        },
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .statusBarsPadding()
                            .padding(top = 12.dp, end = 14.dp)
                            .size(46.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.62f))
                            .border(1.5.dp, Color.White.copy(alpha = 0.85f), CircleShape)
                            .testTag("home_showcase_exit_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = strings.exitShowcaseBtn,
                            tint = Color.White,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }
        }

        // 1-second animated heart curtain when entering or exiting Showcase mode
        HeartCurtainTransitionOverlay(
            direction = heartCurtainDirection,
            onHalfway = {
                onSetShowcaseMode(heartCurtainDirection == "ENTER")
            },
            onFinished = {
                heartCurtainDirection = null
            }
        )
    }

    // Mini Profile Popup Card for ME
    if (showMyMiniProfile) {
        MiniProfilePopupDialog(
            name = myDisplay,
            avatarPath = settings.myAvatarPath,
            age = settings.myAge,
            birthdayText = settings.myBirthdayEpochDay?.let { EpochDayUtils.formatEpochDayUtc(it) },
            locationText = settings.myLocationLabel.ifBlank { "${settings.myCity}، ${settings.myGovernorate}" },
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
                    if (f.exists()) zoomImageModel = f
                }
            },
            onPrimaryAction = {
                showMyMiniProfile = false
                onRequestOpenEditProfile()
            },
            onDismiss = { showMyMiniProfile = false }
        )
    }

    // Mini Profile Popup Card for PARTNER
    if (showPartnerMiniProfile) {
        MiniProfilePopupDialog(
            name = partnerDisplay,
            avatarPath = settings.partnerAvatarPath,
            age = settings.partnerAge,
            birthdayText = settings.partnerBirthdayEpochDay?.let { EpochDayUtils.formatEpochDayUtc(it) },
            locationText = settings.partnerLocationLabel.ifBlank {
                if (p2pState.isConnected) strings.e2eeVerifiedBadge else strings.partnerOfflineNotice
            },
            weatherEmoji = weatherToEmoji(settings.partnerWeather),
            tempText = partnerDetailedTempText,
            conditionText = settings.partnerWeatherCondition,
            statusMessage = settings.partnerStatusMessage,
            statusEmoji = settings.partnerStatusEmoji,
            gender = settings.partnerGender,
            isPartner = true,
            isPartnerOnline = p2pState.isConnected,
            isArabic = isArabic,
            strings = strings,
            onTapPhotoZoom = {
                settings.partnerAvatarPath?.let { path ->
                    val f = File(path)
                    if (f.exists()) zoomImageModel = f
                }
            },
            onPrimaryAction = {
                showPartnerMiniProfile = false
                onStartVoiceCall()
            },
            showDisconnectAction = settings.isPaired || p2pState.isConnected,
            onDisconnectPartner = {
                showPartnerMiniProfile = false
                showDisconnectChoiceDialog = true
            },
            onDismiss = { showPartnerMiniProfile = false }
        )
    }

    if (showDisconnectChoiceDialog) {
        AlertDialog(
            onDismissRequest = { showDisconnectChoiceDialog = false },
            title = { Text(strings.unpairKeepDataBtn) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(strings.disconnectDialogBody)
                    OutlinedButton(
                        onClick = {
                            showDisconnectChoiceDialog = false
                            onUnpairKeepLocalData()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("home_disconnect_keep_data_button")
                    ) {
                        Text(strings.disconnectKeepDataGoPairingBtn)
                    }
                    Button(
                        onClick = {
                            showDisconnectChoiceDialog = false
                            onUnpairAndWipeAllData()
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("home_disconnect_wipe_all_button")
                    ) {
                        Text(strings.disconnectDeleteAllDataBtn)
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showDisconnectChoiceDialog = false }) {
                    Text(strings.cancelBtn)
                }
            }
        )
    }

    if (showDecorateDialog) {
        AlertDialog(
            onDismissRequest = { showDecorateDialog = false },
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
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            contentPadding = PaddingValues(vertical = 4.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            items(validCovers, key = { it.id }) { entry ->
                                Box(modifier = Modifier.size(96.dp)) {
                                    AsyncImage(
                                        model = File(entry.path),
                                        contentDescription = strings.coverGalleryTitle,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .clip(RoundedCornerShape(14.dp))
                                            .border(
                                                1.5.dp,
                                                MaterialTheme.colorScheme.primary.copy(alpha = 0.55f),
                                                RoundedCornerShape(14.dp)
                                            )
                                            .clickable { editingCoverEntry = entry }
                                    )
                                    Surface(
                                        color = Color.Black.copy(alpha = 0.6f),
                                        shape = CircleShape,
                                        modifier = Modifier
                                            .align(Alignment.BottomStart)
                                            .padding(5.dp)
                                            .size(26.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                                            Icon(
                                                Icons.Default.Edit,
                                                contentDescription = strings.tapPhotoToEditHint,
                                                tint = Color.White,
                                                modifier = Modifier.size(14.dp)
                                            )
                                        }
                                    }
                                    Surface(
                                        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.92f),
                                        shape = CircleShape,
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(5.dp)
                                            .size(26.dp)
                                            .clip(CircleShape)
                                            .clickable { onRemoveCoverPhoto(entry.id) }
                                    ) {
                                        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                                            Icon(
                                                Icons.Default.Delete,
                                                contentDescription = strings.deleteBtn,
                                                tint = MaterialTheme.colorScheme.onErrorContainer,
                                                modifier = Modifier.size(14.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            FilterChip(
                                selected = settings.homeCoverMode == "AUTO_25S",
                                onClick = { onSetCoverMode("AUTO_25S") },
                                label = {
                                    Text(
                                        strings.coverModeAuto25s,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                },
                                modifier = Modifier
                                    .weight(1f)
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
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("cover_mode_swipe")
                            )
                        }
                    }

                    OutlinedButton(
                        onClick = {
                            onResetCover()
                            showDecorateDialog = false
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
                TextButton(onClick = { showDecorateDialog = false }) { Text(strings.closeBtn) }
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

    if (showNotifDialog) {
        val sdf = remember { SimpleDateFormat("MM/dd HH:mm", Locale.getDefault()) }
        AlertDialog(
            onDismissRequest = { showNotifDialog = false },
            title = { Text(strings.recentActivityTitle) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (settings.previewDayCountInNotif && mainSpecial != null) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "💖 ${mainSpecial.title}",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.weight(1f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = counterText,
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                    if (notifications.isEmpty()) {
                        Text(if (isArabic) "مفيش إشعارات جديدة حالياً" else "No notifications yet")
                    } else {
                        LazyColumn(modifier = Modifier.height(260.dp)) {
                            items(notifications, key = { it.id }) { n ->
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable {
                                            showNotifDialog = false
                                            onOpenNotification(n)
                                        }
                                        .padding(horizontal = 8.dp, vertical = 8.dp)
                                ) {
                                    Text(
                                        if (isArabic) n.titleAr else n.titleEn,
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                    Text(
                                        "${if (isArabic) n.bodyAr else n.bodyEn} • ${sdf.format(Date(n.createdAt))}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showNotifDialog = false }) { Text(strings.closeBtn) }
            },
            dismissButton = {
                if (notifications.isNotEmpty()) {
                    TextButton(onClick = { onClearNotifications() }) { Text(strings.clearAll) }
                }
            }
        )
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
                            val rawAnchor = if (sp.id == "special_first_day") {
                                settings.lastPairedAt.takeIf { it > 0L } ?: sp.updatedAt
                            } else {
                                0L
                            }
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
                Button(
                    onClick = {
                        showSpecialDayPicker = false
                        onOpenCalendarTab()
                    }
                ) {
                    Text(strings.openFullCalendarBtn)
                }
            },
            dismissButton = {
                TextButton(onClick = { showSpecialDayPicker = false }) {
                    Text(strings.closeBtn)
                }
            }
        )
    }

    zoomImageModel?.let { model ->
        ZoomableImageDialog(
            imageModel = model,
            contentDescription = myDisplay,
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
}

@Composable
private fun MiniProfilePopupDialog(
    name: String,
    avatarPath: String?,
    age: Int?,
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
    showDisconnectAction: Boolean = false,
    onDisconnectPartner: () -> Unit = {},
    onDismiss: () -> Unit
) {
    val avatarFile = avatarPath?.let { File(it) }?.takeIf { it.exists() }
    val avatarBorderColor = if (isPartner) {
        if (isPartnerOnline) Color(0xFF22C55E) else Color.White
    } else {
        MaterialTheme.colorScheme.primary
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
                        modifier = Modifier.weight(1f)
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
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(strings.closeBtn, maxLines = 1)
                    }
                }

                if (isPartner && showDisconnectAction) {
                    OutlinedButton(
                        onClick = onDisconnectPartner,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = HeartGlow),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.LinkOff, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(strings.disconnectPartnerBtn, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

@Composable
private fun FloatingHeartLoveButton(
    text: String,
    isArabic: Boolean,
    pulseScale: Float,
    floatOffset: Float,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val displayLabel = remember(text, isArabic) {
        if (!isArabic && text.equals("Love you lots!", ignoreCase = true)) {
            "Love you\nlots!"
        } else {
            text
        }
    }
    val primaryColor = MaterialTheme.colorScheme.primary
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .offset(y = floatOffset.dp)
            .size(width = 104.dp, height = 92.dp)
            .scale(0.95f + (pulseScale - 0.92f) * 0.35f)
            .clickable(
                indication = null,
                interactionSource = remember { MutableInteractionSource() },
                onClick = onClick
            )
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val heartPath = Path().apply {
                moveTo(0.50f * w, 0.25f * h)
                cubicTo(0.36f * w, 0.03f * h, 0.02f * w, 0.13f * h, 0.05f * w, 0.43f * h)
                cubicTo(0.08f * w, 0.67f * h, 0.34f * w, 0.84f * h, 0.50f * w, 0.95f * h)
                cubicTo(0.66f * w, 0.84f * h, 0.92f * w, 0.67f * h, 0.95f * w, 0.43f * h)
                cubicTo(0.98f * w, 0.13f * h, 0.64f * w, 0.03f * h, 0.50f * w, 0.25f * h)
                close()
            }
            drawPath(
                path = heartPath,
                brush = Brush.verticalGradient(listOf(HeartGlow, primaryColor))
            )
            drawPath(
                path = heartPath,
                color = Color.White.copy(alpha = 0.85f),
                style = Stroke(width = 2.dp.toPx())
            )
        }
        Text(
            text = displayLabel,
            color = Color.White,
            style = MaterialTheme.typography.labelLarge.copy(
                fontWeight = FontWeight.Bold,
                fontSize = if (isArabic) 13.sp else 12.sp,
                lineHeight = 14.sp
            ),
            textAlign = TextAlign.Center,
            modifier = Modifier
                .padding(horizontal = 14.dp)
                .offset(y = (-4).dp)
        )
    }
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
private fun HeartCurtainTransitionOverlay(
    direction: String?,
    onHalfway: () -> Unit,
    onFinished: () -> Unit
) {
    if (direction == null) return
    val progress = remember(direction) { androidx.compose.animation.core.Animatable(0f) }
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
                radiusDp = 24f + ((idx * 11) % 28),
                color = palette[idx % palette.size],
                speedMult = 1.10f + (idx % 4) * 0.16f,
                swayPx = 12f + (idx % 5) * 4f
            )
        }
    }
    val unitHeartPath = remember {
        Path().apply {
            moveTo(0f, -0.35f)
            cubicTo(-0.32f, -0.95f, -1.15f, -0.68f, -1.0f, 0.08f)
            cubicTo(-0.85f, 0.68f, -0.22f, 0.95f, 0f, 1.15f)
            cubicTo(0.22f, 0.95f, 0.85f, 0.68f, 1.0f, 0.08f)
            cubicTo(1.15f, -0.68f, 0.32f, -0.95f, 0f, -0.35f)
            close()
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
                .testTag("home_heart_curtain_overlay")
        ) {
            val p = progress.value
            val curtainAlpha = when {
                p < 0.22f -> p / 0.22f
                p > 0.72f -> (1f - p) / 0.28f
                else -> 1f
            }.coerceIn(0f, 1f)

            drawRect(color = Color(0xFFD83B66).copy(alpha = 0.96f * curtainAlpha))

            val wPx = size.width.coerceAtLeast(1f)
            val hPx = size.height.coerceAtLeast(1f)
            specs.forEachIndexed { idx, spec ->
                val travel = (p * spec.speedMult).coerceIn(0f, 1.35f)
                val cy = hPx * (0.98f + spec.yOffsetFraction * 0.72f - travel * 1.48f)
                val cx = wPx * spec.xFraction + sin(travel * 4f * PI.toFloat() + idx) * spec.swayPx
                val scalePx = spec.radiusDp.dp.toPx()
                withTransform({
                    translate(left = cx, top = cy)
                    scale(scaleX = scalePx, scaleY = scalePx, pivot = Offset.Zero)
                }) {
                    drawPath(
                        path = unitHeartPath,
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
    val borderColor = if (isPartnerBorder) {
        if (isOnline) Color(0xFF22C55E) else Color.White
    } else {
        Color.White
    }
    Box(modifier = Modifier.size(52.dp)) {
        val avatarFile = avatarPath?.let { File(it) }?.takeIf { it.exists() }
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
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .size(48.dp)
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.42f))
            .border(1.dp, Color.White.copy(alpha = 0.28f), CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = Color.White,
            modifier = Modifier.size(22.dp)
        )
        if (badgeCount > 0) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(7.dp)
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(HeartGlow)
                    .border(1.dp, Color.White, CircleShape)
            )
        }
    }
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
    isDaytime: Boolean
): String? {
    val selectedC = if (isDaytime) (maxC ?: tempC) else (minC ?: tempC)
    return selectedC?.let { c ->
        val value = if (unit.equals("F", ignoreCase = true)) {
            ((c * 9.0 / 5.0) + 32.0).roundToInt()
        } else {
            c.roundToInt()
        }
        val u = if (unit.equals("F", ignoreCase = true)) "°F" else "°C"
        val arrow = if (isDaytime) "↑" else "↓"
        "$arrow$value$u"
    }
}

internal fun formatDetailedWeatherTemp(
    tempC: Double?,
    maxC: Double?,
    minC: Double?,
    unit: String,
    isDaytime: Boolean,
    @Suppress("UNUSED_PARAMETER") isArabic: Boolean
): String? {
    val cur = formatTemperature(tempC, unit)
    val selectedExt = if (isDaytime) maxC else minC
    val extLabel = selectedExt?.let { c ->
        val value = if (unit.equals("F", ignoreCase = true)) {
            ((c * 9.0 / 5.0) + 32.0).roundToInt()
        } else {
            c.roundToInt()
        }
        val u = if (unit.equals("F", ignoreCase = true)) "°F" else "°C"
        val arrow = if (isDaytime) "↑" else "↓"
        "$arrow$value$u"
    }
    return listOfNotNull(cur, extLabel).joinToString(" • ").ifBlank { null }
}

private fun weatherToEmoji(raw: String): String = when (raw.lowercase(Locale.US)) {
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
