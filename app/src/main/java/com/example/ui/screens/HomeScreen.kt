package com.example.ui.screens

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.os.Looper
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.MailOutline
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import com.example.core.p2p.P2pUiState
import com.example.core.weather.EgyptLocationsCatalog
import com.example.data.db.ActivityNotificationEntity
import com.example.data.db.CalendarItemEntity
import com.example.data.prefs.AppSettings
import com.example.data.prefs.SocialLinkItem
import com.example.data.prefs.formatNameWithNickname
import com.example.ui.components.PhotoEditorDialog
import com.example.ui.components.ZoomableImageDialog
import com.example.ui.i18n.AppStrings
import com.example.ui.stickers.AnimatedRomanticStickerView
import com.example.ui.stickers.RomanticStickerCatalog
import com.example.ui.theme.HeartGlow
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.roundToInt

@Composable
fun HomeScreen(
    strings: AppStrings,
    isArabic: Boolean,
    settings: AppSettings,
    p2pState: P2pUiState,
    calendarItems: List<CalendarItemEntity>,
    notifications: List<ActivityNotificationEntity>,
    unreadLettersCount: Int,
    onSendHeartPulse: () -> Unit,
    onOpenLoveLetters: () -> Unit,
    onStartVoiceCall: () -> Unit,
    onOpenCalendarTab: () -> Unit = {},
    onSetCoverUri: (Uri?) -> Unit,
    onSetCoverEditedPath: (String) -> Unit = {},
    onSelectPreset: (Int) -> Unit,
    onResetCover: () -> Unit,
    onSaveProfile: (
        displayName: String,
        myNickname: String,
        age: Int?,
        governorate: String?,
        city: String?,
        mood: String,
        weather: String,
        locationLabel: String,
        birthdayEpochDay: Long?,
        socialLinks: List<SocialLinkItem>,
        avatarUri: Uri?
    ) -> Unit = { _, _, _, _, _, _, _, _, _, _, _ -> },
    onUpdateLocationGps: (Double, Double) -> Unit = { _, _ -> },
    onUpdateLocationManual: (String, String) -> Unit = { _, _ -> },
    onLocationMessage: (String) -> Unit = {},
    onClearNotifications: () -> Unit,
    onMarkNotificationsRead: () -> Unit,
    onDisconnectPartner: () -> Unit = {}
) {
    val context = LocalContext.current
    var showDecorateDialog by remember { mutableStateOf(false) }
    var pendingCoverEditUri by remember { mutableStateOf<Uri?>(null) }
    var showLocationDialog by remember { mutableStateOf(false) }
    var showEditProfileDialog by remember { mutableStateOf(false) }
    var showNotifDialog by remember { mutableStateOf(false) }
    var showMyMiniProfile by remember { mutableStateOf(false) }
    var showPartnerMiniProfile by remember { mutableStateOf(false) }
    var zoomImageModel by remember { mutableStateOf<Any?>(null) }

    val photoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) pendingCoverEditUri = uri
    }

    val mainSpecial = remember(calendarItems) {
        calendarItems.firstOrNull { it.kind == "SPECIAL_DAY" && it.showOnHome }
            ?: calendarItems.firstOrNull { it.kind == "SPECIAL_DAY" }
    }

    val todayEpoch = System.currentTimeMillis() / 86_400_000L
    val counterText = remember(mainSpecial, todayEpoch, strings) {
        if (mainSpecial == null) {
            "1 ${strings.dayLabel}"
        } else if (mainSpecial.repeatAnnually) {
            val nextDays = computeDaysUntilAnnual(mainSpecial.epochDay)
            "${strings.daysLeftPrefix} $nextDays ${strings.dayLabel}"
        } else {
            val diff = (todayEpoch - mainSpecial.epochDay) + if (mainSpecial.countFromDayOne) 1 else 0
            val days = diff.coerceAtLeast(1)
            "${strings.togetherForDays} $days ${strings.dayLabel}"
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
        settings.partnerNickname,
        if (isArabic) "شريك حياتي" else "Partner"
    )

    val tempText = formatTemperature(settings.myWeatherTempC, settings.temperatureUnit)
    val partnerTempText = formatTemperature(settings.partnerWeatherTempC, settings.temperatureUnit)

    val presetPalettes = listOf(
        listOf(Color(0xFFF6ECE8), Color(0xFFE7B8C1), Color(0xFFC98B98)),
        listOf(Color(0xFFF5ECE3), Color(0xFFE5BEAA), Color(0xFFB57C75)),
        listOf(Color(0xFFEDE8F0), Color(0xFFC8ADC0), Color(0xFF8C6B7E)),
        listOf(Color(0xFF281D21), Color(0xFF53333D), Color(0xFF8B515F))
    )
    val chosenGradient = presetPalettes[settings.homeCoverPreset.coerceIn(0, presetPalettes.lastIndex)]
    val coverFile = settings.homeCoverUri?.let { File(it) }?.takeIf { it.exists() }
    val unreadNotifCount = remember(notifications) { notifications.count { !it.isRead } }

    Box(modifier = Modifier.fillMaxSize()) {
        // 1. Full-Bleed Romantic Cover Background
        if (coverFile != null) {
            AsyncImage(
                model = coverFile,
                contentDescription = strings.homeGreetingDefault,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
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
                    modifier = Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("💞", fontSize = 68.sp, modifier = Modifier.scale(pulseScale))
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = strings.homeGreetingDefault,
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White.copy(alpha = 0.92f)
                    )
                }
            }
        }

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
                // Start: My Circular Avatar + Live Weather (tap to open Mini Profile popup)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .clickable { showMyMiniProfile = true }
                        .padding(4.dp)
                        .testTag("home_mood_weather_card")
                ) {
                    CoupleCircleAvatar(
                        name = myDisplay,
                        avatarPath = settings.myAvatarPath,
                        isOnline = true,
                        showOnlineDot = false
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
                        .clickable { onOpenCalendarTab() }
                        .padding(horizontal = 8.dp, vertical = 2.dp)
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

                // End: Partner Weather + Circular Avatar (tap to open Partner Mini Profile popup)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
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
                        showOnlineDot = true
                    )
                }
            }

            // 3. Bottom Overlay: Circular Floating "بحبك موت" Sticker + Circular Dock
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .offset(y = floatOffset.dp)
                        .clip(CircleShape)
                        .clickable { onSendHeartPulse() }
                        .testTag("home_send_heart_button")
                ) {
                    AnimatedRomanticStickerView(
                        sticker = RomanticStickerCatalog.allStickers.first(),
                        size = 76.dp,
                        isArabic = isArabic
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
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

    // Mini Profile Popup Card for ME (with Set Your Location + Edit Profile opening shared EditProfileDialog)
    if (showMyMiniProfile) {
        val sdf = remember {
            SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }
        }
        MiniProfilePopupDialog(
            name = myDisplay,
            avatarPath = settings.myAvatarPath,
            age = settings.myAge,
            birthdayText = settings.myBirthdayEpochDay?.let { sdf.format(Date(it * 86_400_000L)) },
            locationText = settings.myLocationLabel.ifBlank { "${settings.myCity}، ${settings.myGovernorate}" },
            weatherEmoji = weatherToEmoji(settings.myWeather),
            tempText = tempText,
            conditionText = settings.myWeatherCondition,
            moodEmoji = moodToEmoji(settings.myMood),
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
            onSetLocation = {
                showMyMiniProfile = false
                showLocationDialog = true
            },
            onPrimaryAction = {
                showMyMiniProfile = false
                showEditProfileDialog = true
            },
            onDismiss = { showMyMiniProfile = false }
        )
    }

    // Mini Profile Popup Card for PARTNER
    if (showPartnerMiniProfile) {
        val partnerSdf = remember {
            SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }
        }
        MiniProfilePopupDialog(
            name = partnerDisplay,
            avatarPath = settings.partnerAvatarPath,
            age = settings.partnerAge,
            birthdayText = settings.partnerBirthdayEpochDay?.let { partnerSdf.format(Date(it * 86_400_000L)) },
            locationText = settings.partnerLocationLabel.ifBlank {
                if (p2pState.isConnected) strings.e2eeVerifiedBadge else strings.partnerOfflineNotice
            },
            weatherEmoji = weatherToEmoji(settings.partnerWeather),
            tempText = partnerTempText,
            conditionText = settings.partnerWeatherCondition,
            moodEmoji = moodToEmoji(settings.partnerMood),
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
            onSetLocation = { showPartnerMiniProfile = false },
            onPrimaryAction = {
                showPartnerMiniProfile = false
                onStartVoiceCall()
            },
            showDisconnectAction = settings.isPaired || p2pState.isConnected,
            onDisconnectPartner = {
                showPartnerMiniProfile = false
                onDisconnectPartner()
            },
            onDismiss = { showPartnerMiniProfile = false }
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
                            showDecorateDialog = false
                            photoPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Image, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(strings.pickCoverPhoto)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        (0..3).forEach { idx ->
                            OutlinedButton(
                                onClick = {
                                    onSelectPreset(idx)
                                    showDecorateDialog = false
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("#${idx + 1}")
                            }
                        }
                    }
                    TextButton(
                        onClick = {
                            onResetCover()
                            showDecorateDialog = false
                        },
                        modifier = Modifier.fillMaxWidth()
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

    // In-app Photo Editor before applying picked cover photo
    pendingCoverEditUri?.let { uri ->
        PhotoEditorDialog(
            imageUri = uri,
            isArabic = isArabic,
            saveText = strings.saveBtn,
            cancelText = strings.cancelBtn,
            onSavedEditedPath = { editedPath ->
                onSetCoverEditedPath(editedPath)
            },
            onDismiss = {
                pendingCoverEditUri = null
            }
        )
    }

    if (showLocationDialog) {
        LocationPickerDialog(
            settings = settings,
            strings = strings,
            isArabic = isArabic,
            onGpsLocation = { lat, lon ->
                onUpdateLocationGps(lat, lon)
                showLocationDialog = false
            },
            onManualLocation = { gov, city ->
                onUpdateLocationManual(gov, city)
                showLocationDialog = false
            },
            onMessage = onLocationMessage,
            onDismiss = { showLocationDialog = false }
        )
    }

    if (showEditProfileDialog) {
        EditProfileDialog(
            settings = settings,
            strings = strings,
            isArabic = isArabic,
            onSaveProfile = onSaveProfile,
            onDismiss = { showEditProfileDialog = false }
        )
    }

    if (showNotifDialog) {
        val sdf = remember { SimpleDateFormat("MM/dd HH:mm", Locale.getDefault()) }
        AlertDialog(
            onDismissRequest = { showNotifDialog = false },
            title = { Text(strings.recentActivityTitle) },
            text = {
                if (notifications.isEmpty()) {
                    Text(if (isArabic) "مفيش إشعارات جديدة حالياً" else "No notifications yet")
                } else {
                    LazyColumn(modifier = Modifier.height(260.dp)) {
                        items(notifications) { n ->
                            Column(modifier = Modifier.padding(vertical = 6.dp)) {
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
    moodEmoji: String,
    isPartner: Boolean,
    isPartnerOnline: Boolean,
    isArabic: Boolean,
    strings: AppStrings,
    onTapPhotoZoom: () -> Unit,
    onSetLocation: () -> Unit,
    onPrimaryAction: () -> Unit,
    showDisconnectAction: Boolean = false,
    onDisconnectPartner: () -> Unit = {},
    onDismiss: () -> Unit
) {
    val avatarFile = avatarPath?.let { File(it) }?.takeIf { it.exists() }
    Dialog(onDismissRequest = onDismiss) {
        Card(
            shape = RoundedCornerShape(28.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                // Blurred-bokeh gradient header matching Between mini profile
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(110.dp)
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    MaterialTheme.colorScheme.primaryContainer,
                                    MaterialTheme.colorScheme.tertiaryContainer
                                )
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        drawCircle(
                            Color.White.copy(alpha = 0.25f),
                            radius = size.height * 0.45f,
                            center = Offset(size.width * 0.2f, size.height * 0.3f)
                        )
                        drawCircle(
                            Color.White.copy(alpha = 0.20f),
                            radius = size.height * 0.50f,
                            center = Offset(size.width * 0.85f, size.height * 0.7f)
                        )
                    }
                    Row(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("$weatherEmoji ${tempText ?: ""} $moodEmoji", style = MaterialTheme.typography.titleMedium)
                    }
                }

                // Overlapping Avatar (tap to zoom original quality!) + green/gray connection badge for partner
                Box(
                    modifier = Modifier
                        .offset(y = (-42).dp)
                        .size(86.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .shadow(6.dp, CircleShape)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer)
                            .border(3.dp, MaterialTheme.colorScheme.surface, CircleShape)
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
                    if (isPartner) {
                        Box(
                            modifier = Modifier
                                .size(18.dp)
                                .align(Alignment.BottomEnd)
                                .clip(CircleShape)
                                .background(if (isPartnerOnline) Color(0xFF22C55E) else Color(0xFF9CA3AF))
                                .border(2.5.dp, MaterialTheme.colorScheme.surface, CircleShape)
                                .testTag("partner_mini_profile_online_dot")
                        )
                    }
                }

                Column(
                    modifier = Modifier
                        .offset(y = (-28).dp)
                        .padding(horizontal = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(name, style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold))
                    if (age != null || !birthdayText.isNullOrBlank()) {
                        Text(
                            text = listOfNotNull(
                                age?.let { if (isArabic) "$it سنة" else "Age $it" },
                                birthdayText
                            ).joinToString(" • "),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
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
                            text = "$weatherEmoji ${tempText ?: ""} ${conditionText}".trim(),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    Spacer(Modifier.height(6.dp))
                    if (!isPartner) {
                        OutlinedButton(
                            onClick = onSetLocation,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("my_profile_set_location_button")
                        ) {
                            Icon(Icons.Default.MyLocation, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(strings.setYourLocationBtn, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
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
                            Text(if (isPartner) strings.freeVoiceCallBtn else strings.editProfileBtn, maxLines = 1)
                        }
                        TextButton(onClick = onDismiss) {
                            Text(strings.closeBtn)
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
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LocationPickerDialog(
    settings: AppSettings,
    strings: AppStrings,
    isArabic: Boolean,
    onGpsLocation: (Double, Double) -> Unit,
    onManualLocation: (String, String) -> Unit,
    onMessage: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var showManualSection by remember { mutableStateOf(false) }
    var isDetectingGps by remember { mutableStateOf(false) }

    var selectedGov by remember {
        mutableStateOf(
            EgyptLocationsCatalog.governorates.firstOrNull {
                it.nameAr == settings.myGovernorate || it.nameEn == settings.myGovernorate
            } ?: EgyptLocationsCatalog.governorates.first()
        )
    }
    var selectedCity by remember {
        mutableStateOf(
            selectedGov.cities.firstOrNull {
                it.nameAr == settings.myCity || it.nameEn == settings.myCity
            } ?: selectedGov.cities.first()
        )
    }
    var govExpanded by remember { mutableStateOf(false) }
    var cityExpanded by remember { mutableStateOf(false) }

    val startGpsDetection: () -> Unit = {
        isDetectingGps = true
        fetchBestCurrentLocation(
            context = context,
            onResult = { loc ->
                isDetectingGps = false
                if (loc != null) {
                    onGpsLocation(loc.latitude, loc.longitude)
                } else {
                    onMessage(strings.locationGpsUnavailableMsg)
                    showManualSection = true
                }
            }
        )
    }

    val locationPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val ok = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (ok) {
            startGpsDetection()
        } else {
            onMessage(strings.locationPermissionDeniedMsg)
            showManualSection = true
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.setYourLocationBtn) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    enabled = !isDetectingGps,
                    onClick = {
                        val fineOk = ContextCompat.checkSelfPermission(
                            context, Manifest.permission.ACCESS_FINE_LOCATION
                        ) == PackageManager.PERMISSION_GRANTED
                        val coarseOk = ContextCompat.checkSelfPermission(
                            context, Manifest.permission.ACCESS_COARSE_LOCATION
                        ) == PackageManager.PERMISSION_GRANTED
                        if (fineOk || coarseOk) {
                            startGpsDetection()
                        } else {
                            locationPermLauncher.launch(
                                arrayOf(
                                    Manifest.permission.ACCESS_FINE_LOCATION,
                                    Manifest.permission.ACCESS_COARSE_LOCATION
                                )
                            )
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("location_gps_button")
                ) {
                    if (isDetectingGps) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(strings.detectingLocationMsg)
                    } else {
                        Icon(Icons.Default.MyLocation, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(strings.gpsLocationOption)
                    }
                }

                OutlinedButton(
                    onClick = { showManualSection = !showManualSection },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("location_manual_toggle_button")
                ) {
                    Icon(Icons.Default.LocationOn, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(strings.manualLocationOption)
                }

                if (showManualSection) {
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
                            modifier = Modifier.menuAnchor().fillMaxWidth()
                        )
                        ExposedDropdownMenu(expanded = govExpanded, onDismissRequest = { govExpanded = false }) {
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
                            modifier = Modifier.menuAnchor().fillMaxWidth()
                        )
                        ExposedDropdownMenu(expanded = cityExpanded, onDismissRequest = { cityExpanded = false }) {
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
                }
            }
        },
        confirmButton = {
            if (showManualSection) {
                Button(
                    onClick = {
                        val govStr = if (isArabic) selectedGov.nameAr else selectedGov.nameEn
                        val cityStr = if (isArabic) selectedCity.nameAr else selectedCity.nameEn
                        onManualLocation(govStr, cityStr)
                    }
                ) { Text(strings.saveBtn) }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(strings.cancelBtn) }
        }
    )
}

@SuppressLint("MissingPermission")
private fun fetchBestCurrentLocation(
    context: Context,
    onResult: (Location?) -> Unit
) {
    val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
    if (lm == null) {
        onResult(null)
        return
    }
    val providers = listOf(
        LocationManager.GPS_PROVIDER,
        LocationManager.NETWORK_PROVIDER,
        LocationManager.PASSIVE_PROVIDER
    ).filter { runCatching { lm.isProviderEnabled(it) }.getOrDefault(false) }

    val cached = providers
        .mapNotNull { p -> runCatching { lm.getLastKnownLocation(p) }.getOrNull() }
        .maxByOrNull { it.time }

    val activeProvider = when {
        runCatching { lm.isProviderEnabled(LocationManager.GPS_PROVIDER) }.getOrDefault(false) ->
            LocationManager.GPS_PROVIDER
        runCatching { lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER) }.getOrDefault(false) ->
            LocationManager.NETWORK_PROVIDER
        else -> null
    }

    if (activeProvider == null) {
        onResult(cached)
        return
    }

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        runCatching {
            val cancelSignal = CancellationSignal()
            lm.getCurrentLocation(
                activeProvider,
                cancelSignal,
                ContextCompat.getMainExecutor(context)
            ) { loc ->
                onResult(loc ?: cached)
            }
        }.onFailure {
            onResult(cached)
        }
    } else {
        var settled = false
        val listener = object : LocationListener {
            override fun onLocationChanged(location: Location) {
                if (!settled) {
                    settled = true
                    runCatching { lm.removeUpdates(this) }
                    onResult(location)
                }
            }
            @Deprecated("Deprecated in Java")
            override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
            override fun onProviderEnabled(provider: String) {}
            override fun onProviderDisabled(provider: String) {}
        }
        runCatching {
            @Suppress("DEPRECATION")
            lm.requestSingleUpdate(activeProvider, listener, Looper.getMainLooper())
            android.os.Handler(Looper.getMainLooper()).postDelayed({
                if (!settled) {
                    settled = true
                    runCatching { lm.removeUpdates(listener) }
                    onResult(cached)
                }
            }, 6000L)
        }.onFailure {
            onResult(cached)
        }
    }
}

@Composable
private fun CoupleCircleAvatar(
    name: String,
    avatarPath: String?,
    isOnline: Boolean,
    showOnlineDot: Boolean
) {
    Box(modifier = Modifier.size(46.dp)) {
        val avatarFile = avatarPath?.let { File(it) }?.takeIf { it.exists() }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .shadow(4.dp, CircleShape)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer)
                .border(2.dp, Color.White, CircleShape),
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
                    .size(13.dp)
                    .align(Alignment.BottomEnd)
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

private fun computeDaysUntilAnnual(baseEpochDay: Long): Long {
    val baseCal = Calendar.getInstance().apply { timeInMillis = baseEpochDay * 86_400_000L }
    val todayCal = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }
    val nextCal = Calendar.getInstance().apply {
        set(Calendar.YEAR, todayCal.get(Calendar.YEAR))
        set(Calendar.MONTH, baseCal.get(Calendar.MONTH))
        set(Calendar.DAY_OF_MONTH, baseCal.get(Calendar.DAY_OF_MONTH))
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }
    if (nextCal.before(todayCal)) {
        nextCal.add(Calendar.YEAR, 1)
    }
    return ((nextCal.timeInMillis - todayCal.timeInMillis) / 86_400_000L).coerceAtLeast(0L)
}
