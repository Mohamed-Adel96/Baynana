package com.example.ui.screens

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.util.Base64
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Cake
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.MenuAnchorType
import androidx.core.net.toUri
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.core.audio.AppMusicTrack
import com.example.core.audio.AppSoundEffect
import com.example.core.audio.LocalSoundEffects
import com.example.core.p2p.P2pUiState
import com.example.core.p2p.PrivateRelayClient
import com.example.core.time.EpochDayUtils
import com.example.core.weather.EgyptLocationsCatalog
import com.example.core.web.LocalWebPortalServer
import com.example.data.prefs.AppSettings
import com.example.data.prefs.LanguageMode
import com.example.data.prefs.SocialLinkItem
import com.example.data.prefs.TrustedWebDevice
import com.example.data.prefs.formatNameWithNickname
import com.example.ui.components.CircularCancelButton
import com.example.ui.components.CircularConfirmButton
import com.example.ui.components.SafeEmojiPickerDialog
import com.example.ui.components.rememberSafeSingleImagePicker
import com.example.ui.components.ZodiacThemeIcon
import com.example.ui.components.ZoomableImageDialog
import com.example.ui.i18n.AppStrings
import com.example.ui.theme.HeartGlow
import com.example.ui.theme.ThemeMode
import java.io.File
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

private enum class SettingsDestination {
    ACCOUNT,
    HUB,
    APPEARANCE,
    LANGUAGE,
    DISPLAY_SOUND,
    SOUNDS_MUSIC,
    ALERTS,
    SECURITY,
    WEB_ACCESS,
    PRIVATE_RELAY,
    BACKUP_UNPAIR,
    FAMILY_RESOURCES,
    ABOUT
}

private data class SocialPlatformSpec(
    val name: String,
    val badgeColor: Color
)

private val SocialPlatformCatalog = listOf(
    SocialPlatformSpec("Instagram", Color(0xFFE1306C)),
    SocialPlatformSpec("Facebook", Color(0xFF1877F2)),
    SocialPlatformSpec("TikTok", Color(0xFF010101)),
    SocialPlatformSpec("WhatsApp", Color(0xFF25D366)),
    SocialPlatformSpec("Telegram", Color(0xFF26A5E4)),
    SocialPlatformSpec("X", Color(0xFF000000)),
    SocialPlatformSpec("Snapchat", Color(0xFFFFD600)),
    SocialPlatformSpec("YouTube", Color(0xFFFF0000)),
    SocialPlatformSpec("LinkedIn", Color(0xFF0A66C2)),
    SocialPlatformSpec("Pinterest", Color(0xFFE60023)),
    SocialPlatformSpec("Spotify", Color(0xFF1DB954)),
    SocialPlatformSpec("Threads", Color(0xFF101010)),
    SocialPlatformSpec("Discord", Color(0xFF5865F2)),
    SocialPlatformSpec("Website", Color(0xFF6B5E62))
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ProfileAndSettingsScreen(
    strings: AppStrings,
    isArabic: Boolean,
    settings: AppSettings,
    p2pState: P2pUiState,
    myPublicKeyBase64: String,
    partnerPublicKeyBase64: String?,
    openEditProfileTrigger: Int = 0,
    onEditProfileTriggerConsumed: () -> Unit = {},
    onSelectThemeMode: (ThemeMode) -> Unit,
    onSelectLanguageMode: (LanguageMode) -> Unit,
    onSaveProfile: (
        displayName: String,
        myNickname: String,
        age: Int?,
        governorate: String?,
        city: String?,
        mood: String,
        weather: String,
        locationLabel: String,
        statusMessage: String,
        statusEmoji: String,
        gender: String,
        partnerCustomNickname: String,
        birthdayEpochDay: Long?,
        socialLinks: List<SocialLinkItem>,
        avatarUri: Uri?
    ) -> Unit,
    onUpdateSecurityLocks: (pin: String?, pinEnabled: Boolean, biometricEnabled: Boolean) -> Unit,
    onUpdateExtraSettings: (tempUnit: String, photoQuality: String, previewDayCount: Boolean) -> Unit,
    onUpdateAlertSettings: (notifyChat: Boolean, notifyCalls: Boolean, notifyCalendar: Boolean, notifyHeartPulse: Boolean, loginAlertEnabled: Boolean) -> Unit = { _, _, _, _, _ -> },
    onToggleSoundEffects: (Boolean) -> Unit = {},
    onToggleAppMusic: (Boolean) -> Unit = {},
    onSelectAppMusicTrack: (String) -> Unit = {},
    onToggleStickerSuggestions: (Boolean) -> Unit = {},
    onSelectCustomRingtone: (Uri) -> Unit = {},
    onResetCustomRingtone: () -> Unit = {},
    onOpenUnpairScreen: () -> Unit = {},
    onExportEncryptedBackup: (Uri, String) -> Unit,
    onRestoreEncryptedBackup: (Uri, String) -> Unit,
    onUnpairKeepLocalData: () -> Unit,
    onUnpairAndWipeAllData: () -> Unit,
    onOpenPairing: () -> Unit,
    webServerRunning: Boolean = false,
    webServerPort: Int = LocalWebPortalServer.DEFAULT_WEB_PORT,
    webSessionCount: Int = 0,
    webWifiUrl: String? = null,
    webZeroTierUrl: String? = null,
    onToggleWebAccess: (Boolean) -> Unit = {},
    onScanBrowserQr: (String) -> Boolean = { false },
    onRemoveTrustedBrowserDevice: (String) -> Unit = {},
    onRevokeWebSessions: () -> Unit = {},
    initialPrivateRelayToken: String = "",
    onSavePrivateRelay: (enabled: Boolean, url: String, token: String) -> Unit = { _, _, _ -> },
    onTestPrivateRelay: (url: String, token: String, onResult: (Boolean, String) -> Unit) -> Unit = { _, _, _ -> },
    onShowBanner: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val playSound = LocalSoundEffects.current

    var currentDestination by remember { mutableStateOf(SettingsDestination.ACCOUNT) }
    var navForward by remember { mutableStateOf(true) }

    var showMyFullDetailsDialog by remember { mutableStateOf(false) }
    var showPartnerMiniProfile by remember { mutableStateOf(false) }
    var showProfileDialog by remember { mutableStateOf(false) }
    var showPinDialog by remember { mutableStateOf(false) }
    var showDeviceInfoDialog by remember { mutableStateOf(false) }
    var showBrowserQrScanner by remember { mutableStateOf(false) }
    var pendingRemoveTrustedDevice by remember { mutableStateOf<TrustedWebDevice?>(null) }
    var pendingConfirmRevokeWebSessions by remember { mutableStateOf(false) }
    var showAppMusicDialog by remember { mutableStateOf(false) }
    var zoomPhotoModel by remember { mutableStateOf<Any?>(null) }
    var zoomPhotoIsPartner by remember { mutableStateOf(false) }

    fun navigateTo(dest: SettingsDestination, forward: Boolean = true) {
        navForward = forward
        currentDestination = dest
    }

    BackHandler(enabled = currentDestination != SettingsDestination.ACCOUNT) {
        if (currentDestination == SettingsDestination.HUB) {
            navigateTo(SettingsDestination.ACCOUNT, forward = false)
        } else {
            navigateTo(SettingsDestination.HUB, forward = false)
        }
    }

    LaunchedEffect(openEditProfileTrigger) {
        if (openEditProfileTrigger > 0) {
            showProfileDialog = true
            onEditProfileTriggerConsumed()
        }
    }

    val ringtonePickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onSelectCustomRingtone(uri)
    }

    var pendingBackupMode by remember { mutableStateOf<String?>(null) } // "EXPORT_CREATE_PASS" or "RESTORE"
    var pendingBackupUri by remember { mutableStateOf<Uri?>(null) }
    var pendingExportPassword by remember { mutableStateOf<String?>(null) }

    val exportBackupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        val chosenPassword = pendingExportPassword
        pendingExportPassword = null
        if (uri != null && !chosenPassword.isNullOrEmpty()) {
            onExportEncryptedBackup(uri, chosenPassword)
        }
    }

    val restoreBackupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            pendingBackupUri = uri
            pendingBackupMode = "RESTORE"
        }
    }

    val qrCameraPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) showBrowserQrScanner = true
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        AnimatedContent(
            targetState = currentDestination,
            transitionSpec = {
                if (navForward) {
                    (slideInHorizontally(tween(240)) { -it } + fadeIn(tween(180)))
                        .togetherWith(slideOutHorizontally(tween(240)) { it } + fadeOut(tween(180)))
                } else {
                    (slideInHorizontally(tween(240)) { it } + fadeIn(tween(180)))
                        .togetherWith(slideOutHorizontally(tween(240)) { -it } + fadeOut(tween(180)))
                }
            },
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxSize(),
            label = "profile_settings_nav"
        ) { dest ->
            when (dest) {
                SettingsDestination.ACCOUNT -> {
                    val myAvatarFile = remember(settings.myAvatarPath) {
                        settings.myAvatarPath?.let { File(it) }?.takeIf { it.exists() }
                    }
                    val partnerAvatarFile = remember(settings.partnerAvatarPath) {
                        settings.partnerAvatarPath?.let { File(it) }?.takeIf { it.exists() }
                    }
                    val myNameWithNick = formatNameWithNickname(
                        settings.myDisplayName,
                        settings.myNickname,
                        if (isArabic) "أنا" else "Me"
                    )
                    val partnerLabel = settings.partnerCustomNickname.ifBlank {
                        formatNameWithNickname(
                            settings.partnerName,
                            settings.partnerNickname,
                            if (isArabic) "الشريك" else "Partner"
                        )
                    }

                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .windowInsetsPadding(WindowInsets.statusBars.union(WindowInsets.displayCutout).only(WindowInsetsSides.Top)),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        item {
                            Text(strings.profileTitle, style = MaterialTheme.typography.headlineMedium)
                        }

                        // My Account Card (tap card to inspect all personal data & zoom photo)
                        item {
                            Card(
                                shape = RoundedCornerShape(24.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { showMyFullDetailsDialog = true }
                                    .testTag("my_account_profile_card")
                            ) {
                                Column(modifier = Modifier.padding(18.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Box(
                                            modifier = Modifier
                                                .size(64.dp)
                                                .clip(CircleShape)
                                                .background(MaterialTheme.colorScheme.primaryContainer)
                                                .border(2.dp, HeartGlow, CircleShape)
                                                .clickable(enabled = myAvatarFile != null) {
                                                    if (myAvatarFile != null) {
                                                        playSound(AppSoundEffect.TAP)
                                                        zoomPhotoIsPartner = false
                                                        zoomPhotoModel = myAvatarFile
                                                    }
                                                },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            if (myAvatarFile != null) {
                                                AsyncImage(
                                                    model = myAvatarFile,
                                                    contentDescription = myNameWithNick,
                                                    contentScale = ContentScale.Fit,
                                                    modifier = Modifier.fillMaxSize()
                                                )
                                            } else {
                                                Icon(
                                                    Icons.Default.Person,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(32.dp)
                                                )
                                            }
                                        }
                                        Spacer(Modifier.width(14.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = myNameWithNick,
                                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                                            )
                                            Spacer(Modifier.height(2.dp))
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(28.dp)
                                                        .clip(CircleShape)
                                                        .background(MaterialTheme.colorScheme.primaryContainer)
                                                        .border(
                                                            width = 2.dp,
                                                            color = if (p2pState.isPartnerOnline) Color(0xFF22C55E) else HeartGlow,
                                                            shape = CircleShape
                                                        )
                                                        .clickable {
                                                            playSound(AppSoundEffect.TAP)
                                                            if (partnerAvatarFile != null) {
                                                                zoomPhotoIsPartner = true
                                                                zoomPhotoModel = partnerAvatarFile
                                                            } else if (settings.isPaired || !partnerPublicKeyBase64.isNullOrBlank()) {
                                                                showPartnerMiniProfile = true
                                                            }
                                                        }
                                                        .testTag("profile_partner_online_dot"),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    if (partnerAvatarFile != null) {
                                                        AsyncImage(
                                                            model = partnerAvatarFile,
                                                            contentDescription = partnerLabel,
                                                            contentScale = ContentScale.Fit,
                                                            modifier = Modifier.fillMaxSize()
                                                        )
                                                    } else {
                                                        Icon(
                                                            Icons.Default.Person,
                                                            contentDescription = null,
                                                            tint = MaterialTheme.colorScheme.primary,
                                                            modifier = Modifier.size(16.dp)
                                                        )
                                                    }
                                                }
                                                Text(
                                                    text = if (isArabic) "شريكي: $partnerLabel" else "Partner: $partnerLabel",
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            val genderTag = when (settings.myGender.uppercase(Locale.US)) {
                                                "MALE" -> "♂ ${strings.genderMale}"
                                                "FEMALE" -> "♀ ${strings.genderFemale}"
                                                else -> null
                                            }
                                            val localizedLoc = EgyptLocationsCatalog.localizeLocationLabel(
                                                rawLabel = settings.myLocationLabel,
                                                governorateName = settings.myGovernorate,
                                                cityName = settings.myCity,
                                                isArabic = isArabic
                                            )
                                            val metaParts = buildList {
                                                genderTag?.let { add(it) }
                                                settings.myAge?.let { add(if (isArabic) "$it سنة" else "Age $it") }
                                                if (localizedLoc.isNotBlank()) add(localizedLoc)
                                            }
                                            if (metaParts.isNotEmpty()) {
                                                Text(
                                                    text = metaParts.joinToString(" • "),
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                            if (settings.myStatusMessage.isNotBlank() || settings.myStatusEmoji.isNotBlank()) {
                                                Text(
                                                    text = "${settings.myStatusEmoji.ifBlank { "💬" }} ${settings.myStatusMessage}".trim(),
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            settings.myBirthdayEpochDay?.let { epoch ->
                                                Spacer(Modifier.height(2.dp))
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    Icon(
                                                        Icons.Default.Cake,
                                                        contentDescription = null,
                                                        modifier = Modifier.size(14.dp),
                                                        tint = MaterialTheme.colorScheme.primary
                                                    )
                                                    Spacer(Modifier.width(4.dp))
                                                    Text(
                                                        EpochDayUtils.formatEpochDayUtc(epoch),
                                                        style = MaterialTheme.typography.labelSmall
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    Spacer(Modifier.height(14.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        OutlinedButton(
                                            onClick = { showProfileDialog = true },
                                            shape = CircleShape,
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                                            modifier = Modifier
                                                .weight(1f)
                                                .defaultMinSize(minHeight = 50.dp)
                                                .testTag("edit_profile_button")
                                        ) {
                                            Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text(
                                                strings.editProfileBtn,
                                                maxLines = 2,
                                                textAlign = TextAlign.Center,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        if (!settings.isPaired && !p2pState.isConnected) {
                                            OutlinedButton(
                                                onClick = onOpenPairing,
                                                shape = CircleShape,
                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .defaultMinSize(minHeight = 50.dp)
                                            ) {
                                                Icon(Icons.Default.Devices, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(6.dp))
                                                Text(
                                                    strings.connectPartner,
                                                    maxLines = 2,
                                                    textAlign = TextAlign.Center,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        } else {
                                            OutlinedButton(
                                                onClick = { showPartnerMiniProfile = true },
                                                shape = CircleShape,
                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .defaultMinSize(minHeight = 50.dp)
                                                    .testTag("view_partner_profile_button")
                                            ) {
                                                Icon(Icons.Default.Person, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(6.dp))
                                                Text(
                                                    partnerLabel,
                                                    maxLines = 2,
                                                    textAlign = TextAlign.Center,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Dedicated "الإعدادات" (Settings Hub) pill button
                        item {
                            SettingsCategoryPillButton(
                                icon = Icons.Default.Settings,
                                title = strings.settingsTitle,
                                subtitle = if (isArabic) "المظهر، اللغة، الأمان، التنبيهات، المتصفح والنسخ" else "Appearance, Language, Security, Alerts & Backup",
                                onClick = {
                                    playSound(AppSoundEffect.TAP)
                                    navigateTo(SettingsDestination.HUB, forward = true)
                                },
                                modifier = Modifier.testTag("open_settings_hub_button")
                            )
                            Spacer(Modifier.height(16.dp))
                        }
                    }
                }

                SettingsDestination.HUB -> {
                    SettingsSubScreenScaffold(
                        title = strings.settingsTitle,
                        backContentDescription = strings.closeBtn,
                        onBack = {
                            playSound(AppSoundEffect.TAP)
                            navigateTo(SettingsDestination.ACCOUNT, forward = false)
                        }
                    ) {
                        SettingsCategoryPillButton(
                            icon = Icons.Default.DarkMode,
                            title = strings.themeModeTitle,
                            subtitle = when (settings.themeMode) {
                                ThemeMode.AUTO -> "${strings.themeCalmGroup} • ${strings.themeSubAuto}"
                                ThemeMode.LIGHT -> "${strings.themeCalmGroup} • ${strings.themeSubLight}"
                                ThemeMode.DARK -> "${strings.themeCalmGroup} • ${strings.themeSubDark}"
                                ThemeMode.ROMANTIC_AUTO -> "${strings.themeRomanticGroup} • ${strings.themeSubAuto}"
                                ThemeMode.ROMANTIC_DAY -> "${strings.themeRomanticGroup} • ${strings.themeSubLight}"
                                ThemeMode.BURGUNDY -> "${strings.themeRomanticGroup} • ${strings.themeSubDark}"
                            },
                            onClick = {
                                playSound(AppSoundEffect.TAP)
                                navigateTo(SettingsDestination.APPEARANCE, forward = true)
                            },
                            modifier = Modifier.testTag("settings_cat_appearance")
                        )
                        SettingsCategoryPillButton(
                            icon = Icons.Default.Language,
                            title = strings.languageTitle,
                            subtitle = when (settings.languageMode) {
                                LanguageMode.AUTO -> strings.langAuto
                                LanguageMode.AR_EG -> strings.langArEg
                                LanguageMode.EN -> strings.langEn
                            },
                            onClick = {
                                playSound(AppSoundEffect.TAP)
                                navigateTo(SettingsDestination.LANGUAGE, forward = true)
                            },
                            modifier = Modifier.testTag("settings_cat_language")
                        )
                        SettingsCategoryPillButton(
                            icon = Icons.Default.Tune,
                            title = strings.displayPrefsTitle,
                            subtitle = "°${settings.temperatureUnit}",
                            onClick = {
                                playSound(AppSoundEffect.TAP)
                                navigateTo(SettingsDestination.DISPLAY_SOUND, forward = true)
                            },
                            modifier = Modifier.testTag("settings_cat_display")
                        )
                        SettingsCategoryPillButton(
                            icon = Icons.Default.MusicNote,
                            title = strings.appSoundsMusicTitle,
                            subtitle = buildString {
                                append(if (settings.soundEffectsEnabled) strings.soundEffectsLabel else (if (isArabic) "المؤثرات متوقفة" else "Effects off"))
                                if (settings.appMusicEnabled) {
                                    append(" • ")
                                    append(AppMusicTrack.fromId(settings.appMusicTrack).label(isArabic))
                                }
                                if (!settings.customRingtonePath.isNullOrBlank()) {
                                    append(" • ")
                                    append(File(settings.customRingtonePath).name)
                                }
                            },
                            onClick = {
                                playSound(AppSoundEffect.TAP)
                                navigateTo(SettingsDestination.SOUNDS_MUSIC, forward = true)
                            },
                            modifier = Modifier.testTag("settings_cat_sounds_music")
                        )
                        SettingsCategoryPillButton(
                            icon = Icons.Default.Notifications,
                            title = strings.alertSettingsTitle,
                            onClick = {
                                playSound(AppSoundEffect.TAP)
                                navigateTo(SettingsDestination.ALERTS, forward = true)
                            },
                            modifier = Modifier.testTag("settings_cat_alerts")
                        )
                        SettingsCategoryPillButton(
                            icon = Icons.Default.Security,
                            title = strings.securityPrivacyTitle,
                            subtitle = if (settings.pinLockEnabled || settings.biometricLockEnabled) "🔒 ${strings.enablePinLock}" else strings.deviceInfoBtn,
                            onClick = {
                                playSound(AppSoundEffect.TAP)
                                navigateTo(SettingsDestination.SECURITY, forward = true)
                            },
                            modifier = Modifier.testTag("settings_cat_security")
                        )
                        SettingsCategoryPillButton(
                            icon = Icons.Default.Devices,
                            title = strings.webAccessTitle,
                            subtitle = if (settings.webAccessEnabled) "${strings.webAccessActiveSessionsPrefix} $webSessionCount" else null,
                            onClick = {
                                playSound(AppSoundEffect.TAP)
                                navigateTo(SettingsDestination.WEB_ACCESS, forward = true)
                            },
                            modifier = Modifier.testTag("settings_cat_web")
                        )
                        SettingsCategoryPillButton(
                            icon = Icons.Default.Sync,
                            title = strings.privateRelayTitle,
                            subtitle = if (settings.privateRelayEnabled && settings.privateRelayUrl.isNotBlank()) {
                                settings.privateRelayUrl
                            } else {
                                strings.privateRelaySubtitle
                            },
                            onClick = {
                                playSound(AppSoundEffect.TAP)
                                navigateTo(SettingsDestination.PRIVATE_RELAY, forward = true)
                            },
                            modifier = Modifier.testTag("settings_cat_private_relay")
                        )
                        SettingsCategoryPillButton(
                            icon = Icons.Default.Backup,
                            title = strings.backupRestoreTitle,
                            subtitle = strings.backupRestoreSubtitle,
                            onClick = {
                                playSound(AppSoundEffect.TAP)
                                navigateTo(SettingsDestination.BACKUP_UNPAIR, forward = true)
                            },
                            modifier = Modifier.testTag("settings_cat_backup")
                        )
                        SettingsCategoryPillButton(
                            icon = Icons.Default.Public,
                            title = strings.familyResourcesTitle,
                            subtitle = strings.familyResourcesSubtitle,
                            onClick = {
                                playSound(AppSoundEffect.TAP)
                                navigateTo(SettingsDestination.FAMILY_RESOURCES, forward = true)
                            },
                            modifier = Modifier.testTag("settings_cat_family_resources")
                        )
                        SettingsCategoryPillButton(
                            icon = Icons.Default.Info,
                            title = strings.aboutAppTitle,
                            subtitle = strings.aboutAppSubtitle,
                            onClick = {
                                playSound(AppSoundEffect.TAP)
                                navigateTo(SettingsDestination.ABOUT, forward = true)
                            },
                            modifier = Modifier.testTag("settings_cat_about")
                        )
                    }
                }

                SettingsDestination.APPEARANCE -> {
                    var activeThemeGroupDialog by remember { mutableStateOf<String?>(null) }
                    val isCalmGroup = settings.themeMode in listOf(
                        ThemeMode.AUTO,
                        ThemeMode.LIGHT,
                        ThemeMode.DARK
                    )
                    val isRomanticGroup = settings.themeMode in listOf(
                        ThemeMode.ROMANTIC_AUTO,
                        ThemeMode.ROMANTIC_DAY,
                        ThemeMode.BURGUNDY
                    )
                    val activeSubLabel = when (settings.themeMode) {
                        ThemeMode.AUTO, ThemeMode.ROMANTIC_AUTO -> strings.themeSubAuto
                        ThemeMode.LIGHT, ThemeMode.ROMANTIC_DAY -> strings.themeSubLight
                        ThemeMode.DARK, ThemeMode.BURGUNDY -> strings.themeSubDark
                    }
                    SettingsSubScreenScaffold(
                        title = strings.themeModeTitle,
                        backContentDescription = strings.closeBtn,
                        onBack = {
                            playSound(AppSoundEffect.TAP)
                            navigateTo(SettingsDestination.HUB, forward = false)
                        }
                    ) {
                        SettingsRadioPillOption(
                            label = if (isCalmGroup) "${strings.themeCalmGroup} ($activeSubLabel)" else strings.themeCalmGroup,
                            selected = isCalmGroup,
                            onClick = {
                                playSound(AppSoundEffect.TAP)
                                activeThemeGroupDialog = "CALM"
                            },
                            modifier = Modifier.testTag("settings_theme_group_calm")
                        )
                        SettingsRadioPillOption(
                            label = if (isRomanticGroup) "${strings.themeRomanticGroup} ($activeSubLabel)" else strings.themeRomanticGroup,
                            selected = isRomanticGroup,
                            onClick = {
                                playSound(AppSoundEffect.TAP)
                                activeThemeGroupDialog = "ROMANTIC"
                            },
                            modifier = Modifier.testTag("settings_theme_group_romantic")
                        )
                    }

                    activeThemeGroupDialog?.let { groupKey ->
                        val isCalm = groupKey == "CALM"
                        val autoMode = if (isCalm) ThemeMode.AUTO else ThemeMode.ROMANTIC_AUTO
                        val lightMode = if (isCalm) ThemeMode.LIGHT else ThemeMode.ROMANTIC_DAY
                        val darkMode = if (isCalm) ThemeMode.DARK else ThemeMode.BURGUNDY
                        AlertDialog(
                            onDismissRequest = { activeThemeGroupDialog = null },
                            title = {
                                Text(if (isCalm) strings.themeCalmGroup else strings.themeRomanticGroup)
                            },
                            text = {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    SettingsRadioPillOption(
                                        label = strings.themeSubAuto,
                                        selected = settings.themeMode == autoMode,
                                        onClick = {
                                            playSound(AppSoundEffect.TAP)
                                            onSelectThemeMode(autoMode)
                                            activeThemeGroupDialog = null
                                        },
                                        modifier = Modifier.testTag("settings_theme_sub_auto")
                                    )
                                    SettingsRadioPillOption(
                                        label = strings.themeSubLight,
                                        selected = settings.themeMode == lightMode,
                                        onClick = {
                                            playSound(AppSoundEffect.TAP)
                                            onSelectThemeMode(lightMode)
                                            activeThemeGroupDialog = null
                                        },
                                        modifier = Modifier.testTag("settings_theme_sub_light")
                                    )
                                    SettingsRadioPillOption(
                                        label = strings.themeSubDark,
                                        selected = settings.themeMode == darkMode,
                                        onClick = {
                                            playSound(AppSoundEffect.TAP)
                                            onSelectThemeMode(darkMode)
                                            activeThemeGroupDialog = null
                                        },
                                        modifier = Modifier.testTag("settings_theme_sub_dark")
                                    )
                                }
                            },
                            confirmButton = {},
                            dismissButton = {
                                CircularCancelButton(
                                    text = strings.closeBtn,
                                    onClick = { activeThemeGroupDialog = null }
                                )
                            }
                        )
                    }
                }

                SettingsDestination.LANGUAGE -> {
                    SettingsSubScreenScaffold(
                        title = strings.languageTitle,
                        backContentDescription = strings.closeBtn,
                        onBack = {
                            playSound(AppSoundEffect.TAP)
                            navigateTo(SettingsDestination.HUB, forward = false)
                        }
                    ) {
                        SettingsRadioPillOption(
                            label = strings.langAuto,
                            selected = settings.languageMode == LanguageMode.AUTO,
                            onClick = { onSelectLanguageMode(LanguageMode.AUTO) },
                            modifier = Modifier.testTag("settings_lang_auto")
                        )
                        SettingsRadioPillOption(
                            label = strings.langArEg,
                            selected = settings.languageMode == LanguageMode.AR_EG,
                            onClick = { onSelectLanguageMode(LanguageMode.AR_EG) },
                            modifier = Modifier.testTag("settings_lang_ar")
                        )
                        SettingsRadioPillOption(
                            label = strings.langEn,
                            selected = settings.languageMode == LanguageMode.EN,
                            onClick = { onSelectLanguageMode(LanguageMode.EN) },
                            modifier = Modifier.testTag("settings_lang_en")
                        )
                    }
                }

                SettingsDestination.DISPLAY_SOUND -> {
                    SettingsSubScreenScaffold(
                        title = strings.displayPrefsTitle,
                        backContentDescription = strings.closeBtn,
                        onBack = {
                            playSound(AppSoundEffect.TAP)
                            navigateTo(SettingsDestination.HUB, forward = false)
                        }
                    ) {
                        Text(
                            text = if (isArabic) "وحدة درجة الحرارة" else "Temperature Unit",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.primary
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            SettingsRadioPillOption(
                                label = "°C",
                                selected = settings.temperatureUnit == "C",
                                onClick = {
                                    onUpdateExtraSettings("C", settings.photoUploadQuality, settings.previewDayCountInNotif)
                                },
                                modifier = Modifier.weight(1f)
                            )
                            SettingsRadioPillOption(
                                label = "°F",
                                selected = settings.temperatureUnit == "F",
                                onClick = {
                                    onUpdateExtraSettings("F", settings.photoUploadQuality, settings.previewDayCountInNotif)
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        SettingsSwitchPillRow(
                            title = if (isArabic) "عرض عداد الأيام في الإشعارات" else "Preview Day Count in Notifications",
                            checked = settings.previewDayCountInNotif,
                            onCheckedChange = { enabled ->
                                onUpdateExtraSettings(settings.temperatureUnit, settings.photoUploadQuality, enabled)
                            }
                        )
                        SettingsSwitchPillRow(
                            title = if (isArabic) "اقتراحات الملصقات" else "Sticker Suggestions",
                            checked = settings.stickerSuggestionsEnabled,
                            onCheckedChange = onToggleStickerSuggestions
                        )
                    }
                }

                SettingsDestination.SOUNDS_MUSIC -> {
                    SettingsSubScreenScaffold(
                        title = strings.appSoundsMusicTitle,
                        backContentDescription = strings.closeBtn,
                        onBack = {
                            playSound(AppSoundEffect.TAP)
                            navigateTo(SettingsDestination.HUB, forward = false)
                        }
                    ) {
                        SettingsSwitchPillRow(
                            title = strings.soundEffectsLabel,
                            subtitle = strings.soundEffectsDesc,
                            checked = settings.soundEffectsEnabled,
                            onCheckedChange = { enabled ->
                                onToggleSoundEffects(enabled)
                            },
                            playTapSound = false,
                            modifier = Modifier.testTag("settings_sound_effects_switch")
                        )
                        SettingsSwitchPillRow(
                            title = strings.appMusicLabel,
                            subtitle = if (settings.appMusicEnabled) {
                                AppMusicTrack.fromId(settings.appMusicTrack).label(isArabic)
                            } else {
                                strings.appMusicDesc
                            },
                            checked = settings.appMusicEnabled,
                            onCheckedChange = { enabled ->
                                onToggleAppMusic(enabled)
                                if (enabled) showAppMusicDialog = true
                            },
                            modifier = Modifier.testTag("settings_app_music_switch")
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "${strings.customRingtoneLabel}: ${if (!settings.customRingtonePath.isNullOrBlank()) File(settings.customRingtonePath).name else strings.defaultRingtoneLabel}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 4.dp)
                        )
                        SettingsActionPillButton(
                            icon = Icons.Default.MusicNote,
                            label = strings.chooseRingtoneBtn,
                            onClick = { ringtonePickerLauncher.launch(arrayOf("audio/*")) },
                            modifier = Modifier.testTag("choose_ringtone_button")
                        )
                        if (!settings.customRingtonePath.isNullOrBlank()) {
                            SettingsActionPillButton(
                                icon = Icons.Default.Delete,
                                label = strings.resetRingtoneBtn,
                                isDestructive = true,
                                onClick = onResetCustomRingtone,
                                modifier = Modifier.testTag("reset_ringtone_button")
                            )
                        }
                    }
                }

                SettingsDestination.SECURITY -> {
                    SettingsSubScreenScaffold(
                        title = strings.securityPrivacyTitle,
                        backContentDescription = strings.closeBtn,
                        onBack = {
                            playSound(AppSoundEffect.TAP)
                            navigateTo(SettingsDestination.HUB, forward = false)
                        }
                    ) {
                        SettingsSwitchPillRow(
                            title = strings.enablePinLock,
                            icon = Icons.Default.Lock,
                            checked = settings.pinLockEnabled,
                            onCheckedChange = { enabled ->
                                if (enabled) {
                                    showPinDialog = true
                                } else {
                                    onUpdateSecurityLocks(null, false, settings.biometricLockEnabled)
                                }
                            },
                            modifier = Modifier.testTag("pin_lock_switch")
                        )
                        SettingsSwitchPillRow(
                            title = strings.enableBiometric,
                            icon = Icons.Default.Fingerprint,
                            checked = settings.biometricLockEnabled,
                            onCheckedChange = { enabled ->
                                if (!enabled) {
                                    onUpdateSecurityLocks(null, settings.pinLockEnabled, false)
                                } else {
                                    val act = context as? FragmentActivity
                                    val bm = act?.let { BiometricManager.from(it) }
                                    val canAuth = bm?.canAuthenticate(
                                        BiometricManager.Authenticators.BIOMETRIC_WEAK or
                                            BiometricManager.Authenticators.DEVICE_CREDENTIAL
                                    )
                                    if (act != null && canAuth == BiometricManager.BIOMETRIC_SUCCESS) {
                                        val executor = ContextCompat.getMainExecutor(act)
                                        val prompt = BiometricPrompt(
                                            act,
                                            executor,
                                            object : BiometricPrompt.AuthenticationCallback() {
                                                override fun onAuthenticationSucceeded(
                                                    result: BiometricPrompt.AuthenticationResult
                                                ) {
                                                    onUpdateSecurityLocks(null, settings.pinLockEnabled, true)
                                                }
                                            }
                                        )
                                        val info = BiometricPrompt.PromptInfo.Builder()
                                            .setTitle(strings.enableBiometric)
                                            .setSubtitle(strings.useBiometricBtn)
                                            .setAllowedAuthenticators(
                                                BiometricManager.Authenticators.BIOMETRIC_WEAK or
                                                    BiometricManager.Authenticators.DEVICE_CREDENTIAL
                                            )
                                            .build()
                                        prompt.authenticate(info)
                                    } else if (act == null) {
                                        onUpdateSecurityLocks(null, settings.pinLockEnabled, true)
                                    }
                                }
                            },
                            modifier = Modifier.testTag("biometric_lock_switch")
                        )
                        SettingsActionPillButton(
                            icon = Icons.Default.Smartphone,
                            label = strings.deviceInfoBtn,
                            onClick = { showDeviceInfoDialog = true },
                            modifier = Modifier.testTag("device_info_button")
                        )
                    }
                }

                SettingsDestination.ALERTS -> {
                    SettingsSubScreenScaffold(
                        title = strings.alertSettingsTitle,
                        backContentDescription = strings.closeBtn,
                        onBack = {
                            playSound(AppSoundEffect.TAP)
                            navigateTo(SettingsDestination.HUB, forward = false)
                        }
                    ) {
                        SettingsSwitchPillRow(
                            title = strings.notifyChatLabel,
                            checked = settings.notifyChat,
                            onCheckedChange = {
                                onUpdateAlertSettings(it, settings.notifyCalls, settings.notifyCalendar, settings.notifyHeartPulse, settings.loginAlertEnabled)
                            },
                            modifier = Modifier.testTag("settings_notify_chat_switch")
                        )
                        SettingsSwitchPillRow(
                            title = strings.notifyCallsLabel,
                            checked = settings.notifyCalls,
                            onCheckedChange = {
                                onUpdateAlertSettings(settings.notifyChat, it, settings.notifyCalendar, settings.notifyHeartPulse, settings.loginAlertEnabled)
                            },
                            modifier = Modifier.testTag("settings_notify_calls_switch")
                        )
                        SettingsSwitchPillRow(
                            title = strings.notifyCalendarLabel,
                            checked = settings.notifyCalendar,
                            onCheckedChange = {
                                onUpdateAlertSettings(settings.notifyChat, settings.notifyCalls, it, settings.notifyHeartPulse, settings.loginAlertEnabled)
                            },
                            modifier = Modifier.testTag("settings_notify_calendar_switch")
                        )
                        SettingsSwitchPillRow(
                            title = strings.notifyHeartLabel,
                            checked = settings.notifyHeartPulse,
                            onCheckedChange = {
                                onUpdateAlertSettings(settings.notifyChat, settings.notifyCalls, settings.notifyCalendar, it, settings.loginAlertEnabled)
                            },
                            modifier = Modifier.testTag("settings_notify_heart_switch")
                        )
                        SettingsSwitchPillRow(
                            title = strings.enableLoginAlertLabel,
                            subtitle = strings.enableLoginAlertDesc,
                            checked = settings.loginAlertEnabled,
                            onCheckedChange = {
                                onUpdateAlertSettings(settings.notifyChat, settings.notifyCalls, settings.notifyCalendar, settings.notifyHeartPulse, it)
                            },
                            modifier = Modifier.testTag("settings_login_alert_switch")
                        )
                    }
                }

                SettingsDestination.BACKUP_UNPAIR -> {
                    SettingsSubScreenScaffold(
                        title = strings.backupRestoreTitle,
                        backContentDescription = strings.closeBtn,
                        onBack = {
                            playSound(AppSoundEffect.TAP)
                            navigateTo(SettingsDestination.HUB, forward = false)
                        }
                    ) {
                        Text(
                            text = strings.backupRestoreTitle,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = strings.backupIncludesAllDesc,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        SettingsActionPillButton(
                            icon = Icons.Default.Backup,
                            label = strings.exportBackupBtn,
                            isFilled = true,
                            onClick = {
                                pendingBackupUri = null
                                pendingExportPassword = null
                                pendingBackupMode = "EXPORT_CREATE_PASS"
                            },
                            modifier = Modifier.testTag("export_backup_button")
                        )
                        SettingsActionPillButton(
                            icon = Icons.Default.Restore,
                            label = strings.restoreBackupBtn,
                            onClick = { restoreBackupLauncher.launch(arrayOf("*/*")) },
                            modifier = Modifier.testTag("restore_backup_button")
                        )
                        if (settings.isPaired || p2pState.isConnected || !partnerPublicKeyBase64.isNullOrBlank()) {
                            Spacer(Modifier.height(6.dp))
                            SettingsActionPillButton(
                                icon = Icons.Default.LinkOff,
                                label = strings.unpairKeepDataBtn,
                                isDestructive = true,
                                onClick = onOpenUnpairScreen,
                                modifier = Modifier.testTag("unpair_keep_data_button")
                            )
                        }
                    }
                }

                SettingsDestination.WEB_ACCESS -> {
                    SettingsSubScreenScaffold(
                        title = strings.webAccessTitle,
                        backContentDescription = strings.closeBtn,
                        onBack = {
                            playSound(AppSoundEffect.TAP)
                            navigateTo(SettingsDestination.HUB, forward = false)
                        }
                    ) {
                        Text(
                            text = strings.webAccessDesc,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        SettingsSwitchPillRow(
                            title = strings.webAccessToggleLabel,
                            checked = settings.webAccessEnabled,
                            onCheckedChange = onToggleWebAccess,
                            modifier = Modifier.testTag("web_access_switch")
                        )
                        if (settings.webAccessEnabled) {
                            val activeWifiUrl = webWifiUrl ?: if (webServerRunning) "http://127.0.0.1:$webServerPort" else null
                            activeWifiUrl?.let { url ->
                                Surface(
                                    shape = RoundedCornerShape(20.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = strings.webAccessWifiUrlLabel,
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                            Text(
                                                text = url,
                                                style = MaterialTheme.typography.bodyMedium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        IconButton(onClick = { copyToClipboard(context, url) }) {
                                            Icon(Icons.Default.ContentCopy, contentDescription = "Copy")
                                        }
                                        IconButton(
                                            onClick = {
                                                runCatching {
                                                    context.startActivity(
                                                        Intent(Intent.ACTION_VIEW, url.toUri()).apply {
                                                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                                        }
                                                    )
                                                }
                                            }
                                        ) {
                                            Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = strings.webAccessOpenBrowserBtn)
                                        }
                                    }
                                }
                            }
                            webZeroTierUrl?.let { ztUrl ->
                                Surface(
                                    shape = RoundedCornerShape(20.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = strings.webAccessZeroTierUrlLabel,
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                            Text(
                                                text = ztUrl,
                                                style = MaterialTheme.typography.bodyMedium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        IconButton(onClick = { copyToClipboard(context, ztUrl) }) {
                                            Icon(Icons.Default.ContentCopy, contentDescription = "Copy")
                                        }
                                        IconButton(
                                            onClick = {
                                                runCatching {
                                                    context.startActivity(
                                                        Intent(Intent.ACTION_VIEW, ztUrl.toUri()).apply {
                                                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                                        }
                                                    )
                                                }
                                            }
                                        ) {
                                            Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = strings.webAccessOpenBrowserBtn)
                                        }
                                    }
                                }
                            }
                            Text(
                                text = "${strings.webAccessActiveSessionsPrefix} $webSessionCount",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            SettingsActionPillButton(
                                icon = Icons.Default.QrCodeScanner,
                                label = strings.scanBrowserQrBtn,
                                onClick = {
                                    val camOk = ContextCompat.checkSelfPermission(
                                        context,
                                        Manifest.permission.CAMERA
                                    ) == PackageManager.PERMISSION_GRANTED
                                    if (camOk) {
                                        showBrowserQrScanner = true
                                    } else {
                                        qrCameraPermLauncher.launch(Manifest.permission.CAMERA)
                                    }
                                },
                                modifier = Modifier.testTag("scan_browser_qr_button")
                            )
                            if (webSessionCount > 0 || settings.trustedWebDevices.isNotEmpty()) {
                                SettingsActionPillButton(
                                    icon = Icons.Default.LinkOff,
                                    label = strings.webAccessRevokeBtn,
                                    isDestructive = true,
                                    onClick = { pendingConfirmRevokeWebSessions = true },
                                    modifier = Modifier.testTag("web_revoke_sessions_btn")
                                )
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = strings.trustedBrowsersTitle,
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                            if (settings.trustedWebDevices.isEmpty()) {
                                Text(
                                    text = strings.noTrustedBrowsersMsg,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    settings.trustedWebDevices.forEach { dev ->
                                        Surface(
                                            shape = CircleShape,
                                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(min = 56.dp)
                                                .testTag("trusted_browser_item_${dev.id}")
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Icon(
                                                    Icons.Default.Devices,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(20.dp)
                                                )
                                                Spacer(Modifier.width(10.dp))
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = "${dev.deviceName} • ${dev.browserName}",
                                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    Text(
                                                        text = "${dev.clientIp} • ${EpochDayUtils.formatDateTime12h(dev.lastSeenAt, isArabic)}",
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                                IconButton(
                                                    onClick = { pendingRemoveTrustedDevice = dev },
                                                    modifier = Modifier.testTag("remove_trusted_browser_${dev.id}")
                                                ) {
                                                    Icon(
                                                        Icons.Default.Delete,
                                                        contentDescription = strings.deleteBtn,
                                                        tint = MaterialTheme.colorScheme.error
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                SettingsDestination.PRIVATE_RELAY -> {
                    var enabledDraft by remember(settings.privateRelayEnabled) { mutableStateOf(settings.privateRelayEnabled) }
                    var urlDraft by remember(settings.privateRelayUrl) { mutableStateOf(settings.privateRelayUrl) }
                    var tokenDraft by remember(initialPrivateRelayToken) { mutableStateOf(initialPrivateRelayToken) }
                    var isTestingRelay by remember { mutableStateOf(false) }
                    var relayStatusMsg by remember { mutableStateOf<String?>(null) }
                    var relayStatusIsError by remember { mutableStateOf(false) }
                    var showRelayScriptDialog by remember { mutableStateOf(false) }

                    SettingsSubScreenScaffold(
                        title = strings.privateRelayTitle,
                        backContentDescription = strings.closeBtn,
                        onBack = {
                            playSound(AppSoundEffect.TAP)
                            navigateTo(SettingsDestination.HUB, forward = false)
                        }
                    ) {
                        Text(
                            text = strings.privateRelayDesc,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        SettingsSwitchPillRow(
                            title = strings.privateRelayToggleLabel,
                            icon = Icons.Default.Sync,
                            checked = enabledDraft,
                            onCheckedChange = { next ->
                                enabledDraft = next
                                relayStatusMsg = null
                            },
                            modifier = Modifier.testTag("private_relay_enable_switch")
                        )
                        OutlinedTextField(
                            value = urlDraft,
                            onValueChange = {
                                urlDraft = it
                                relayStatusMsg = null
                            },
                            label = { Text(strings.privateRelayUrlLabel, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            placeholder = { Text(strings.privateRelayUrlHint, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            singleLine = true,
                            shape = CircleShape,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("private_relay_url_input")
                        )
                        OutlinedTextField(
                            value = tokenDraft,
                            onValueChange = {
                                tokenDraft = it
                                relayStatusMsg = null
                            },
                            label = { Text(strings.privateRelayTokenLabel, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            placeholder = { Text(strings.privateRelayTokenHint, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            singleLine = true,
                            shape = CircleShape,
                            visualTransformation = PasswordVisualTransformation(),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("private_relay_token_input")
                        )
                        relayStatusMsg?.let { status ->
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = if (relayStatusIsError) MaterialTheme.colorScheme.errorContainer
                                else MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = status,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (relayStatusIsError) MaterialTheme.colorScheme.onErrorContainer
                                    else MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                                )
                            }
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            OutlinedButton(
                                enabled = !isTestingRelay,
                                onClick = {
                                    playSound(AppSoundEffect.TAP)
                                    val valid = PrivateRelayClient.normalizeAndValidateBaseUrl(urlDraft)
                                    if (valid == null) {
                                        relayStatusIsError = true
                                        relayStatusMsg = strings.privateRelayInvalidUrlMsg
                                    } else {
                                        isTestingRelay = true
                                        relayStatusIsError = false
                                        relayStatusMsg = strings.privateRelayTestingLabel
                                        onTestPrivateRelay(valid, tokenDraft.trim()) { ok, msg ->
                                            isTestingRelay = false
                                            relayStatusIsError = !ok
                                            relayStatusMsg = if (ok) {
                                                "${strings.privateRelayTestOkPrefix} ($msg)"
                                            } else {
                                                "${strings.privateRelayTestFailPrefix} $msg"
                                            }
                                        }
                                    }
                                },
                                shape = CircleShape,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(50.dp)
                                    .testTag("private_relay_test_button")
                            ) {
                                Text(
                                    text = if (isTestingRelay) strings.privateRelayTestingLabel else strings.privateRelayTestBtn,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Button(
                                onClick = {
                                    playSound(AppSoundEffect.TAP)
                                    val valid = PrivateRelayClient.normalizeAndValidateBaseUrl(urlDraft)
                                    if (enabledDraft && valid == null) {
                                        relayStatusIsError = true
                                        relayStatusMsg = strings.privateRelayInvalidUrlMsg
                                    } else {
                                        onSavePrivateRelay(enabledDraft, valid ?: urlDraft.trim(), tokenDraft.trim())
                                        relayStatusIsError = false
                                        relayStatusMsg = strings.privateRelaySavedMsg
                                        onShowBanner(strings.privateRelaySavedMsg)
                                    }
                                },
                                shape = CircleShape,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(50.dp)
                                    .testTag("private_relay_save_button")
                            ) {
                                Text(strings.saveBtn, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        SettingsActionPillButton(
                            icon = Icons.Default.ContentCopy,
                            label = strings.privateRelayViewScriptBtn,
                            onClick = {
                                playSound(AppSoundEffect.TAP)
                                showRelayScriptDialog = true
                            },
                            modifier = Modifier.testTag("private_relay_view_script_button")
                        )
                    }

                    if (showRelayScriptDialog) {
                        AlertDialog(
                            onDismissRequest = { showRelayScriptDialog = false },
                            title = { Text(strings.privateRelayScriptDialogTitle) },
                            text = {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(
                                        text = strings.privateRelayScriptDialogNote,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant,
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(max = 260.dp)
                                    ) {
                                        Text(
                                            text = PrivateRelayClient.SELF_HOSTED_RELAY_REFERENCE_SCRIPT,
                                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                            modifier = Modifier
                                                .verticalScroll(rememberScrollState())
                                                .padding(10.dp)
                                        )
                                    }
                                }
                            },
                            confirmButton = {
                                Button(
                                    onClick = {
                                        copyToClipboard(context, PrivateRelayClient.SELF_HOSTED_RELAY_REFERENCE_SCRIPT)
                                        onShowBanner(strings.privateRelayScriptCopiedMsg)
                                        showRelayScriptDialog = false
                                    },
                                    shape = CircleShape,
                                    modifier = Modifier.testTag("private_relay_copy_script_button")
                                ) {
                                    Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(strings.privateRelayCopyScriptBtn)
                                }
                            },
                            dismissButton = {
                                CircularCancelButton(
                                    text = strings.closeBtn,
                                    onClick = { showRelayScriptDialog = false }
                                )
                            }
                        )
                    }
                }

                SettingsDestination.FAMILY_RESOURCES -> {
                    SettingsSubScreenScaffold(
                        title = strings.familyResourcesTitle,
                        backContentDescription = strings.closeBtn,
                        onBack = {
                            playSound(AppSoundEffect.TAP)
                            navigateTo(SettingsDestination.HUB, forward = false)
                        }
                    ) {
                        SettingsCategoryPillButton(
                            icon = Icons.AutoMirrored.Filled.OpenInNew,
                            title = strings.mawaddaTitle,
                            subtitle = strings.mawaddaSubtitle,
                            onClick = {
                                playSound(AppSoundEffect.TAP)
                                runCatching {
                                    context.startActivity(
                                        Intent(Intent.ACTION_VIEW, "https://mawadda-eg.com".toUri()).apply {
                                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        }
                                    )
                                }
                            },
                            modifier = Modifier.testTag("family_resource_mawadda_btn")
                        )
                        SettingsCategoryPillButton(
                            icon = Icons.AutoMirrored.Filled.OpenInNew,
                            title = strings.sakanTitle,
                            subtitle = strings.sakanSubtitle,
                            onClick = {
                                playSound(AppSoundEffect.TAP)
                                runCatching {
                                    context.startActivity(
                                        Intent(
                                            Intent.ACTION_VIEW,
                                            "https://sakan.dar-alifta.org/".toUri()
                                        ).apply {
                                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        }
                                    )
                                }
                            },
                            modifier = Modifier.testTag("family_resource_sakan_btn")
                        )
                        SettingsCategoryPillButton(
                            icon = Icons.AutoMirrored.Filled.OpenInNew,
                            title = strings.almentorTitle,
                            subtitle = strings.almentorSubtitle,
                            onClick = {
                                playSound(AppSoundEffect.TAP)
                                runCatching {
                                    context.startActivity(
                                        Intent(
                                            Intent.ACTION_VIEW,
                                            "https://app.almentor.net/categories/family-relationships".toUri()
                                        ).apply {
                                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        }
                                    )
                                }
                            },
                            modifier = Modifier.testTag("family_resource_almentor_btn")
                        )
                    }
                }

                SettingsDestination.ABOUT -> {
                    val appVersion = remember(context) {
                        runCatching {
                            @Suppress("DEPRECATION")
                            context.packageManager.getPackageInfo(context.packageName, 0)?.versionName
                        }.getOrNull().orEmpty().ifBlank { "1.0" }
                    }
                    val primaryHeartColor = MaterialTheme.colorScheme.primary
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Top))
                            .padding(16.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = {
                                    playSound(AppSoundEffect.TAP)
                                    navigateTo(SettingsDestination.HUB, forward = false)
                                },
                                modifier = Modifier.testTag("settings_about_back_btn")
                            ) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = strings.closeBtn)
                            }
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = strings.aboutAppTitle,
                                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold)
                            )
                        }
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.padding(24.dp)
                            ) {
                                Canvas(
                                    modifier = Modifier
                                        .size(124.dp)
                                        .testTag("about_app_logo")
                                ) {
                                    val sx = size.width / 108f
                                    val sy = size.height / 108f
                                    val leftHeart = Path().apply {
                                        moveTo(45f * sx, 81f * sy)
                                        cubicTo(45f * sx, 81f * sy, 19f * sx, 63f * sy, 19f * sx, 44f * sy)
                                        cubicTo(19f * sx, 34.4f * sy, 26.5f * sx, 27.5f * sy, 35.1f * sx, 27.5f * sy)
                                        cubicTo(40.3f * sx, 27.5f * sy, 44.5f * sx, 30.2f * sy, 46.9f * sx, 34f * sy)
                                        cubicTo(49.4f * sx, 30.2f * sy, 53.6f * sx, 27.5f * sy, 58.8f * sx, 27.5f * sy)
                                        cubicTo(67.4f * sx, 27.5f * sy, 74.9f * sx, 34.4f * sy, 74.9f * sx, 44f * sy)
                                        cubicTo(74.9f * sx, 63f * sy, 49f * sx, 81f * sy, 45f * sx, 81f * sy)
                                        close()
                                    }
                                    val rightHeart = Path().apply {
                                        moveTo(64f * sx, 84f * sy)
                                        cubicTo(64f * sx, 84f * sy, 44f * sx, 70f * sy, 44f * sx, 55.2f * sy)
                                        cubicTo(44f * sx, 47.6f * sy, 49.9f * sx, 42.1f * sy, 56.7f * sx, 42.1f * sy)
                                        cubicTo(60.8f * sx, 42.1f * sy, 64.1f * sx, 44.3f * sy, 66f * sx, 47.2f * sy)
                                        cubicTo(67.9f * sx, 44.3f * sy, 71.2f * sx, 42.1f * sy, 75.3f * sx, 42.1f * sy)
                                        cubicTo(82.1f * sx, 42.1f * sy, 88f * sx, 47.6f * sy, 88f * sx, 55.2f * sy)
                                        cubicTo(88f * sx, 70f * sy, 68f * sx, 84f * sy, 64f * sx, 84f * sy)
                                        close()
                                    }
                                    drawPath(path = leftHeart, color = primaryHeartColor)
                                    drawPath(path = rightHeart, color = HeartGlow.copy(alpha = 0.90f))
                                }
                                Text(
                                    text = strings.appName,
                                    style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    textAlign = TextAlign.Center
                                )
                                Text(
                                    text = "${strings.versionLabel}: $appVersion",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.testTag("about_app_version_text")
                                )
                                Surface(
                                    shape = RoundedCornerShape(18.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 6.dp)
                                ) {
                                    Text(
                                        text = strings.aboutAppDescription,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier
                                            .padding(horizontal = 16.dp, vertical = 14.dp)
                                            .testTag("about_app_description_text")
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    zoomPhotoModel?.let { model ->
        val zoomOwnerName = if (zoomPhotoIsPartner) {
            formatNameWithNickname(
                settings.partnerName,
                settings.partnerCustomNickname.ifBlank { settings.partnerNickname },
                if (isArabic) "الشريك" else "Partner"
            )
        } else {
            formatNameWithNickname(
                settings.myDisplayName,
                settings.myNickname,
                if (isArabic) "أنا" else "Me"
            )
        }
        ZoomableImageDialog(
            imageModel = model,
            contentDescription = zoomOwnerName,
            ownerName = zoomOwnerName,
            onOwnerClick = {
                if (zoomPhotoIsPartner) showPartnerMiniProfile = true else showMyFullDetailsDialog = true
            },
            closeText = strings.closeBtn,
            saveText = strings.savePhotoBtn,
            confirmSaveTitle = strings.savePhotoConfirmTitle,
            confirmSaveBody = strings.savePhotoConfirmBody,
            confirmSaveYesText = strings.saveBtn,
            confirmSaveCancelText = strings.cancelBtn,
            savedSuccessText = strings.photoSavedMsg,
            saveFailedText = strings.photoSaveFailedMsg,
            onDismiss = { zoomPhotoModel = null }
        )
    }

    // Full Account Details Popup (exact match with Home MiniProfilePopupDialog, stacked after zoomPhotoModel)
    if (showMyFullDetailsDialog) {
        val myDisplay = formatNameWithNickname(
            settings.myDisplayName,
            settings.myNickname,
            if (isArabic) "أنا" else "Me"
        )
        val localizedMyLocation = remember(settings.myLocationLabel, settings.myCity, settings.myGovernorate, isArabic) {
            val raw = settings.myLocationLabel.ifBlank {
                listOf(settings.myCity, settings.myGovernorate).filter { it.isNotBlank() }.joinToString(", ")
            }
            EgyptLocationsCatalog.localizeLocationLabel(
                rawLabel = raw,
                governorateName = settings.myGovernorate,
                cityName = settings.myCity,
                isArabic = isArabic
            )
        }
        val myDetailedTempText = formatDetailedWeatherTemp(
            tempC = settings.myWeatherTempC,
            maxC = settings.myWeatherMaxC,
            minC = settings.myWeatherMinC,
            unit = settings.temperatureUnit,
            isDaytime = EpochDayUtils.isDaytimeLocalHour(),
            isArabic = isArabic
        )
        MiniProfilePopupDialog(
            name = myDisplay,
            avatarPath = settings.myAvatarPath,
            age = settings.myAge,
            birthdayEpochDay = settings.myBirthdayEpochDay,
            birthdayText = settings.myBirthdayEpochDay?.let { EpochDayUtils.formatEpochDayUtc(it) },
            locationText = localizedMyLocation,
            weatherEmoji = weatherToEmoji(settings.myWeather),
            tempText = myDetailedTempText,
            conditionText = EgyptLocationsCatalog.localizeWeatherCondition(settings.myWeatherCondition, isArabic),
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
                        showMyFullDetailsDialog = false
                        zoomPhotoIsPartner = false
                        zoomPhotoModel = f
                    }
                }
            },
            onPrimaryAction = {
                showMyFullDetailsDialog = false
                showProfileDialog = true
            },
            onDismiss = { showMyFullDetailsDialog = false }
        )
    }

    if (showPartnerMiniProfile) {
        val partnerDisplay = formatNameWithNickname(
            settings.partnerName,
            settings.partnerCustomNickname.ifBlank { settings.partnerNickname },
            if (isArabic) "شريك حياتي" else "Partner"
        )
        val localizedPartnerLocation = remember(settings.partnerLocationLabel, p2pState.isPartnerOnline, isArabic, strings) {
            if (settings.partnerLocationLabel.isBlank()) {
                if (p2pState.isPartnerOnline) strings.e2eeVerifiedBadge else strings.partnerOfflineNotice
            } else {
                EgyptLocationsCatalog.localizeLocationLabel(settings.partnerLocationLabel, isArabic = isArabic)
            }
        }
        MiniProfilePopupDialog(
            name = partnerDisplay,
            avatarPath = settings.partnerAvatarPath,
            age = settings.partnerAge,
            birthdayEpochDay = settings.partnerBirthdayEpochDay,
            birthdayText = settings.partnerBirthdayEpochDay?.let { EpochDayUtils.formatEpochDayUtc(it) },
            locationText = localizedPartnerLocation,
            weatherEmoji = weatherToEmoji(settings.partnerWeather),
            tempText = formatDetailedWeatherTemp(
                tempC = settings.partnerWeatherTempC,
                maxC = settings.partnerWeatherMaxC,
                minC = settings.partnerWeatherMinC,
                unit = settings.temperatureUnit,
                isDaytime = EpochDayUtils.isDaytimeLocalHour(),
                isArabic = isArabic
            ),
            conditionText = EgyptLocationsCatalog.localizeWeatherCondition(settings.partnerWeatherCondition, isArabic),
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
                        zoomPhotoIsPartner = true
                        zoomPhotoModel = f
                    }
                }
            },
            onPrimaryAction = {
                playSound(AppSoundEffect.TAP)
                showPartnerMiniProfile = false
            },
            onDismiss = { showPartnerMiniProfile = false }
        )
    }

    if (showProfileDialog) {
        EditProfileDialog(
            settings = settings,
            strings = strings,
            isArabic = isArabic,
            onSaveProfile = onSaveProfile,
            onDismiss = { showProfileDialog = false }
        )
    }

    if (showPinDialog) {
        var pin by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showPinDialog = false },
            title = { Text(strings.enablePinLock) },
            text = {
                OutlinedTextField(
                    value = pin,
                    onValueChange = { if (it.length <= 6 && it.all(Char::isDigit)) pin = it },
                    label = { Text(strings.setPinPrompt) },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                CircularConfirmButton(
                    text = strings.saveBtn,
                    enabled = pin.length in 4..6,
                    onClick = {
                        onUpdateSecurityLocks(pin, true, settings.biometricLockEnabled)
                        showPinDialog = false
                    }
                )
            },
            dismissButton = {
                CircularCancelButton(
                    text = strings.cancelBtn,
                    onClick = { showPinDialog = false }
                )
            }
        )
    }

    if (showAppMusicDialog) {
        val currentTrack = AppMusicTrack.fromId(settings.appMusicTrack)
        AlertDialog(
            onDismissRequest = { showAppMusicDialog = false },
            title = { Text(strings.appMusicDialogTitle) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    AppMusicTrack.entries.forEach { track ->
                        val selected = currentTrack == track && settings.appMusicEnabled
                        Surface(
                            shape = CircleShape,
                            color = if (selected) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            border = BorderStroke(
                                width = if (selected) 1.8.dp else 1.dp,
                                color = if (selected) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 52.dp)
                                .clip(CircleShape)
                                .clickable {
                                    playSound(AppSoundEffect.TAP)
                                    onSelectAppMusicTrack(track.id)
                                }
                                .testTag("app_music_option_${track.id.lowercase()}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.MusicNote,
                                        contentDescription = null,
                                        tint = if (selected) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Text(
                                        text = track.label(isArabic),
                                        style = MaterialTheme.typography.titleSmall.copy(
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                        ),
                                        color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                                        else MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (selected) {
                                    Icon(
                                        imageVector = Icons.Default.Check,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                CircularConfirmButton(
                    text = strings.doneBtn,
                    onClick = {
                        playSound(AppSoundEffect.TAP)
                        showAppMusicDialog = false
                    }
                )
            },
            dismissButton = {
                CircularCancelButton(
                    text = strings.closeBtn,
                    onClick = {
                        playSound(AppSoundEffect.TAP)
                        showAppMusicDialog = false
                    }
                )
            }
        )
    }

    if (showDeviceInfoDialog) {
        val myFingerprint = remember(myPublicKeyBase64) { keyFingerprint(myPublicKeyBase64) }
        val partnerFingerprint = remember(partnerPublicKeyBase64) {
            partnerPublicKeyBase64?.let { keyFingerprint(it) } ?: "—"
        }
        val regText = settings.firstRegisteredAt.takeIf { it > 0L }?.let { EpochDayUtils.formatDateTime12h(it, isArabic) } ?: "—"
        val lastText = settings.lastAccessAt.takeIf { it > 0L }?.let { EpochDayUtils.formatDateTime12h(it, isArabic) } ?: "—"
        AlertDialog(
            onDismissRequest = { showDeviceInfoDialog = false },
            title = { Text(strings.deviceInfoBtn) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        if (isArabic) "جهازي: ${Build.MANUFACTURER} ${Build.MODEL} (${settings.myDeviceId})"
                        else "This device: ${Build.MANUFACTURER} ${Build.MODEL} (${settings.myDeviceId})",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        text = "${strings.registeredDateLabel}: $regText",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "${strings.lastAccessDateLabel}: $lastText",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    val dbEncLabel = if (com.example.data.db.BaynanaDatabase.isEncryptedAtRest) {
                        if (isArabic) "مشفّرة بـ SQLCipher AES-256" else "SQLCipher AES-256 encrypted"
                    } else {
                        if (isArabic) "قياسية محلية" else "Local standard"
                    }
                    Text(
                        if (isArabic) {
                            "نظام التشفير: Paranoia C4V3 (2048-bit)\n" +
                                "تبادل المفاتيح: ML-KEM-768 + X25519 + ECDH P-384\n" +
                                "التحقق والتدوير: Ed25519 • Double Ratchet\n" +
                                "قاعدة البيانات: $dbEncLabel\n" +
                                "بصمة المفتاح:\n$myFingerprint"
                        } else {
                            "Cipher: Paranoia C4V3 (2048-bit)\n" +
                                "Key Exchange: ML-KEM-768 + X25519 + ECDH P-384\n" +
                                "Auth & Forward Secrecy: Ed25519 • Double Ratchet\n" +
                                "Local Database: $dbEncLabel\n" +
                                "Key Fingerprint:\n$myFingerprint"
                        },
                        style = MaterialTheme.typography.labelMedium
                    )
                    Text(
                        if (isArabic) "جهاز الشريك: ${settings.partnerDeviceModel.ifBlank { "غير مقترن" }}"
                        else "Partner device: ${settings.partnerDeviceModel.ifBlank { "Not paired" }}",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        if (isArabic) "بصمة مفتاح الشريك:\n$partnerFingerprint"
                        else "Partner Key Fingerprint:\n$partnerFingerprint",
                        style = MaterialTheme.typography.labelMedium
                    )
                }
            },
            confirmButton = {
                CircularCancelButton(
                    text = strings.closeBtn,
                    onClick = { showDeviceInfoDialog = false }
                )
            }
        )
    }

    val activeBackupMode = pendingBackupMode
    val activeBackupUri = pendingBackupUri
    val showExportPassDialog = activeBackupMode == "EXPORT_CREATE_PASS"
    val showRestorePassDialog = activeBackupMode == "RESTORE" && activeBackupUri != null
    if (showExportPassDialog || showRestorePassDialog) {
        var password by remember(activeBackupMode, activeBackupUri) { mutableStateOf("") }
        var confirmPassword by remember(activeBackupMode, activeBackupUri) { mutableStateOf("") }
        var showPassword by remember(activeBackupMode, activeBackupUri) { mutableStateOf(false) }
        var showConfirmPassword by remember(activeBackupMode, activeBackupUri) { mutableStateOf(false) }
        val isExport = showExportPassDialog
        val tooShort = password.isNotEmpty() && password.length < 4
        val mismatch = isExport && confirmPassword.isNotEmpty() && password != confirmPassword
        val ready = if (isExport) password.length >= 4 && password == confirmPassword else password.length >= 4

        AlertDialog(
            onDismissRequest = {
                pendingBackupMode = null
                pendingBackupUri = null
                pendingExportPassword = null
            },
            title = {
                Text(if (isExport) strings.exportBackupBtn else strings.restoreBackupBtn)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = if (isExport) strings.backupPasswordCreateDesc else strings.backupPasswordEnterDesc,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text(strings.backupPasswordHint) },
                        visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(
                                onClick = { showPassword = !showPassword },
                                modifier = Modifier.testTag("backup_password_visibility_toggle")
                            ) {
                                Icon(
                                    imageVector = if (showPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                    contentDescription = if (showPassword) "Hide password" else "Show password"
                                )
                            }
                        },
                        isError = tooShort,
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("backup_password_input")
                    )
                    if (tooShort) {
                        Text(
                            text = strings.backupPasswordTooShortErr,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                    if (isExport) {
                        OutlinedTextField(
                            value = confirmPassword,
                            onValueChange = { confirmPassword = it },
                            label = { Text(strings.confirmPasswordHint) },
                            visualTransformation = if (showConfirmPassword) VisualTransformation.None else PasswordVisualTransformation(),
                            trailingIcon = {
                                IconButton(
                                    onClick = { showConfirmPassword = !showConfirmPassword },
                                    modifier = Modifier.testTag("backup_confirm_password_visibility_toggle")
                                ) {
                                    Icon(
                                        imageVector = if (showConfirmPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                        contentDescription = if (showConfirmPassword) "Hide password" else "Show password"
                                    )
                                }
                            },
                            isError = mismatch,
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("backup_confirm_password_input")
                        )
                        if (mismatch) {
                            Text(
                                text = strings.passwordsMismatchErr,
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    }
                }
            },
            confirmButton = {
                CircularConfirmButton(
                    text = if (isExport) strings.backupEncryptSaveBtn else strings.backupDecryptRestoreBtn,
                    enabled = ready,
                    onClick = {
                        if (isExport) {
                            val safeName = settings.myDisplayName
                                .ifBlank { "Baynana" }
                                .replace(Regex("[^a-zA-Z0-9_\\u0600-\\u06FF-]"), "_")
                            pendingExportPassword = password
                            pendingBackupMode = null
                            pendingBackupUri = null
                            exportBackupLauncher.launch("${safeName}.baynana")
                        } else {
                            val uri = activeBackupUri ?: return@CircularConfirmButton
                            onRestoreEncryptedBackup(uri, password)
                            pendingBackupMode = null
                            pendingBackupUri = null
                        }
                    },
                    modifier = Modifier.testTag("backup_password_confirm_btn")
                )
            },
            dismissButton = {
                CircularCancelButton(
                    text = strings.cancelBtn,
                    onClick = {
                        pendingBackupMode = null
                        pendingBackupUri = null
                        pendingExportPassword = null
                    }
                )
            }
        )
    }

    if (showBrowserQrScanner) {
        AlertDialog(
            onDismissRequest = { showBrowserQrScanner = false },
            title = { Text(strings.scanBrowserQrBtn) },
            text = {
                QrCameraScannerBox(
                    onQrDetected = { raw ->
                        if (onScanBrowserQr(raw)) {
                            showBrowserQrScanner = false
                        }
                    },
                    onCancel = { showBrowserQrScanner = false },
                    cancelText = strings.cancelBtn
                )
            },
            confirmButton = {}
        )
    }

    pendingRemoveTrustedDevice?.let { dev ->
        AlertDialog(
            onDismissRequest = { pendingRemoveTrustedDevice = null },
            title = { Text("${dev.deviceName} • ${dev.browserName}") },
            text = { Text(strings.removeTrustedBrowserConfirm) },
            confirmButton = {
                CircularConfirmButton(
                    text = strings.deleteBtn,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    onClick = {
                        onRemoveTrustedBrowserDevice(dev.id)
                        pendingRemoveTrustedDevice = null
                    },
                    modifier = Modifier.testTag("confirm_remove_trusted_browser_btn")
                )
            },
            dismissButton = {
                CircularCancelButton(
                    text = strings.cancelBtn,
                    onClick = { pendingRemoveTrustedDevice = null }
                )
            }
        )
    }

    if (pendingConfirmRevokeWebSessions) {
        AlertDialog(
            onDismissRequest = { pendingConfirmRevokeWebSessions = false },
            title = { Text(strings.deleteConfirmTitle) },
            text = { Text(strings.removeTrustedBrowserConfirm) },
            confirmButton = {
                CircularConfirmButton(
                    text = strings.webAccessRevokeBtn,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    onClick = {
                        onRevokeWebSessions()
                        pendingConfirmRevokeWebSessions = false
                    },
                    modifier = Modifier.testTag("confirm_revoke_web_sessions_btn")
                )
            },
            dismissButton = {
                CircularCancelButton(
                    text = strings.cancelBtn,
                    onClick = { pendingConfirmRevokeWebSessions = false }
                )
            }
        )
    }
}

@Composable
private fun SettingsSubScreenScaffold(
    title: String,
    backContentDescription: String,
    onBack: () -> Unit,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.statusBars.union(WindowInsets.displayCutout).only(WindowInsetsSides.Top))
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("settings_subscreen_back_btn")
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = backContentDescription)
            }
            Spacer(Modifier.width(8.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold)
            )
        }
        Spacer(Modifier.height(4.dp))
        content()
        Spacer(Modifier.height(20.dp))
    }
}

@Composable
private fun SettingsCategoryPillButton(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val playSound = LocalSoundEffects.current
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .clip(CircleShape)
            .clickable(role = Role.Button) {
                playSound(AppSoundEffect.TAP)
                onClick()
            }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun SettingsRadioPillOption(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val playSound = LocalSoundEffects.current
    Surface(
        shape = CircleShape,
        color = if (selected) MaterialTheme.colorScheme.primaryContainer
        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        border = BorderStroke(
            width = if (selected) 1.8.dp else 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clip(CircleShape)
            .clickable(role = Role.RadioButton) {
                playSound(AppSoundEffect.TAP)
                onClick()
            }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                ),
                color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (selected) {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
private fun SettingsSwitchPillRow(
    title: String,
    subtitle: String? = null,
    icon: ImageVector? = null,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    playTapSound: Boolean = true,
    modifier: Modifier = Modifier
) {
    val playSound = LocalSoundEffects.current
    val handleToggle: (Boolean) -> Unit = { next ->
        if (playTapSound) playSound(AppSoundEffect.TAP)
        onCheckedChange(next)
    }
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clip(CircleShape)
            .clickable { handleToggle(!checked) }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (icon != null) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(10.dp))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            Switch(
                checked = checked,
                onCheckedChange = handleToggle
            )
        }
    }
}

@Composable
private fun SettingsActionPillButton(
    icon: ImageVector,
    label: String,
    isFilled: Boolean = false,
    isDestructive: Boolean = false,
    playTapSound: Boolean = true,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val playSound = LocalSoundEffects.current
    val handleClick: () -> Unit = {
        if (playTapSound) playSound(AppSoundEffect.TAP)
        onClick()
    }
    if (isFilled) {
        Button(
            onClick = handleClick,
            shape = CircleShape,
            modifier = modifier
                .fillMaxWidth()
                .height(52.dp)
        ) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    } else {
        OutlinedButton(
            onClick = handleClick,
            shape = CircleShape,
            border = BorderStroke(
                1.3.dp,
                if (isDestructive) HeartGlow.copy(alpha = 0.7f) else MaterialTheme.colorScheme.outlineVariant
            ),
            colors = if (isDestructive) ButtonDefaults.outlinedButtonColors(contentColor = HeartGlow)
            else ButtonDefaults.outlinedButtonColors(),
            modifier = modifier
                .fillMaxWidth()
                .height(52.dp)
        ) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
fun UnpairChoiceFullScreen(
    strings: AppStrings,
    onUnpairKeepLocalData: () -> Unit,
    onUnpairAndWipeAllData: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler { onBack() }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.statusBars.union(WindowInsets.displayCutout).only(WindowInsetsSides.Top))
            .padding(20.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("unpair_screen_back_btn")
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = strings.cancelBtn)
            }
            Spacer(Modifier.width(8.dp))
            Text(
                text = strings.unpairKeepDataBtn,
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
            )
        }
        Spacer(Modifier.height(24.dp))
        Card(
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.LinkOff,
                    contentDescription = null,
                    tint = HeartGlow,
                    modifier = Modifier.size(44.dp)
                )
                Text(
                    text = strings.disconnectDialogBody,
                    style = MaterialTheme.typography.bodyLarge
                )
                OutlinedButton(
                    onClick = onUnpairKeepLocalData,
                    shape = CircleShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("disconnect_keep_data_button")
                ) {
                    Text(strings.disconnectKeepDataGoPairingBtn)
                }
                Button(
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(containerColor = HeartGlow),
                    onClick = onUnpairAndWipeAllData,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("disconnect_wipe_all_button")
                ) {
                    Text(strings.disconnectDeleteAllDataBtn)
                }
            }
        }
    }
}

@Composable
fun PartnerDisconnectedFullScreen(
    strings: AppStrings,
    onKeepDataReturnToPairing: () -> Unit,
    onWipeAllData: () -> Unit
) {
    BackHandler {}
    Surface(
        modifier = Modifier
            .fillMaxSize()
            .testTag("partner_disconnected_screen"),
        color = MaterialTheme.colorScheme.background
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBars.union(WindowInsets.displayCutout).only(WindowInsetsSides.Top))
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 24.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier.widthIn(max = 460.dp).fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                    modifier = Modifier.size(92.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.LinkOff,
                            contentDescription = null,
                            tint = HeartGlow,
                            modifier = Modifier.size(44.dp)
                        )
                    }
                }
                Text(
                    text = strings.partnerDisconnectedTitle,
                    style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onBackground,
                    textAlign = TextAlign.Center
                )
                Card(
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = strings.partnerDisconnectedBody,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        OutlinedButton(
                            onClick = onKeepDataReturnToPairing,
                            shape = CircleShape,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(54.dp)
                                .testTag("partner_disconnect_keep_data_btn")
                        ) {
                            Text(
                                text = strings.keepDataSameFormatBtn,
                                textAlign = TextAlign.Center
                            )
                        }
                        Button(
                            onClick = onWipeAllData,
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.error
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(54.dp)
                                .testTag("partner_disconnect_wipe_btn")
                        ) {
                            Text(
                                text = strings.wipeAllDataNowBtn,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ZodiacBadgeRow(
    zodiac: EpochDayUtils.ZodiacSignInfo,
    strings: AppStrings,
    isArabic: Boolean
) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 52.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            ZodiacThemeIcon(
                zodiacId = zodiac.id,
                contentDescription = if (isArabic) zodiac.nameAr else zodiac.nameEn,
                size = 30.dp
            )
            Text(
                text = "${strings.zodiacSignLabel}: ${if (isArabic) zodiac.nameAr else zodiac.nameEn}",
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditProfileDialog(
    settings: AppSettings,
    strings: AppStrings,
    isArabic: Boolean,
    onSaveProfile: (
        displayName: String,
        myNickname: String,
        age: Int?,
        governorate: String?,
        city: String?,
        mood: String,
        weather: String,
        locationLabel: String,
        statusMessage: String,
        statusEmoji: String,
        gender: String,
        partnerCustomNickname: String,
        birthdayEpochDay: Long?,
        socialLinks: List<SocialLinkItem>,
        avatarUri: Uri?
    ) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current

    var name by remember { mutableStateOf(settings.myDisplayName) }
    var myNick by remember { mutableStateOf(settings.myNickname) }
    var partnerCustomNick by remember { mutableStateOf(settings.partnerCustomNickname) }
    var statusMsg by remember { mutableStateOf(settings.myStatusMessage) }
    var statusEmoji by remember { mutableStateOf(settings.myStatusEmoji) }
    var showStatusEmojiPicker by remember { mutableStateOf(false) }
    var gender by remember { mutableStateOf(settings.myGender) }
    var bdayEpoch by remember { mutableStateOf(settings.myBirthdayEpochDay) }
    val calculatedAge = remember(bdayEpoch, settings.myAge) {
        EpochDayUtils.calculateAgeFromEpochDay(bdayEpoch) ?: settings.myAge
    }
    var selectedGov by remember {
        mutableStateOf(
            EgyptLocationsCatalog.findGovernorate(settings.myGovernorate)
                ?: EgyptLocationsCatalog.governorates.first()
        )
    }
    var selectedCity by remember {
        mutableStateOf(
            selectedGov.cities.firstOrNull {
                it.nameAr.equals(settings.myCity.trim(), ignoreCase = true) ||
                    it.nameEn.equals(settings.myCity.trim(), ignoreCase = true)
            } ?: selectedGov.cities.first()
        )
    }
    var govExpanded by remember { mutableStateOf(false) }
    var cityExpanded by remember { mutableStateOf(false) }
    var showBdayPicker by remember { mutableStateOf(false) }
    var pickedAvatarUri by remember { mutableStateOf<Uri?>(null) }
    var draftSocialLinks by remember { mutableStateOf(settings.mySocialLinks) }
    var pendingDeleteSocialLink by remember { mutableStateOf<SocialLinkItem?>(null) }
    var showAddSocialDialog by remember { mutableStateOf(false) }
    var zoomAvatarModel by remember { mutableStateOf<Any?>(null) }

    val existingAvatarFile = remember(settings.myAvatarPath) {
        settings.myAvatarPath?.let { File(it) }?.takeIf { it.exists() }
    }
    val displayedAvatarModel: Any? = pickedAvatarUri ?: existingAvatarFile

    val openAvatarPicker = rememberSafeSingleImagePicker(
        noPickerAppMessage = if (isArabic) "لا يوجد تطبيق معرض لاختيار الصورة" else "No gallery app available to pick a photo"
    ) { uri ->
        pickedAvatarUri = uri
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 20.dp)
                .widthIn(max = 520.dp)
                .heightIn(max = 760.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = strings.editProfileBtn,
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )

                Column(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                ) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterHorizontally)
                            .size(96.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primaryContainer)
                                .border(2.5.dp, MaterialTheme.colorScheme.primary, CircleShape)
                                .clickable {
                                    if (displayedAvatarModel != null) {
                                        zoomAvatarModel = displayedAvatarModel
                                    } else {
                                        openAvatarPicker()
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            if (displayedAvatarModel != null) {
                                AsyncImage(
                                    model = displayedAvatarModel,
                                    contentDescription = name.ifBlank { strings.yourNameLabel },
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Icon(
                                    Icons.Default.Person,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(44.dp)
                                )
                            }
                        }

                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primary,
                            shadowElevation = 4.dp,
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .size(34.dp)
                                .border(2.dp, MaterialTheme.colorScheme.surface, CircleShape)
                                .clip(CircleShape)
                                .clickable(role = Role.Button) {
                                    openAvatarPicker()
                                }
                                .testTag("edit_profile_avatar_pencil_button")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    Icons.Default.Edit,
                                    contentDescription = strings.uploadPhotoOriginalBtn,
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text(strings.yourNameLabel, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        singleLine = true,
                        shape = CircleShape,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = myNick,
                        onValueChange = { myNick = it },
                        label = { Text(strings.myNicknameLabel, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        singleLine = true,
                        shape = CircleShape,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = statusMsg,
                            onValueChange = { statusMsg = it },
                            label = { Text(strings.statusMessageLabel, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            placeholder = { Text(strings.statusMessageHint, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            singleLine = true,
                            shape = CircleShape,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("edit_profile_status_input")
                        )
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .padding(top = 6.dp)
                                .size(56.dp)
                                .clip(CircleShape)
                                .clickable(role = Role.Button) { showStatusEmojiPicker = true }
                                .testTag("edit_profile_status_emoji_button")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = statusEmoji.ifBlank { "😊" },
                                    fontSize = 24.sp
                                )
                            }
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = strings.genderLabel,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 6.dp)
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val maleSelected = gender == "MALE"
                            val femaleSelected = gender == "FEMALE"
                            Surface(
                                shape = CircleShape,
                                color = if (maleSelected) MaterialTheme.colorScheme.primaryContainer
                                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                border = BorderStroke(
                                    width = if (maleSelected) 1.5.dp else 1.dp,
                                    color = if (maleSelected) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.outlineVariant
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = 48.dp)
                                    .clip(CircleShape)
                                    .clickable(role = Role.Button) {
                                        gender = if (maleSelected) "" else "MALE"
                                    }
                                    .testTag("edit_profile_gender_male")
                            ) {
                                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
                                    Text(
                                        text = strings.genderMale,
                                        style = MaterialTheme.typography.labelLarge.copy(
                                            fontWeight = if (maleSelected) FontWeight.Bold else FontWeight.Medium
                                        ),
                                        color = if (maleSelected) MaterialTheme.colorScheme.onPrimaryContainer
                                        else MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                            Surface(
                                shape = CircleShape,
                                color = if (femaleSelected) MaterialTheme.colorScheme.primaryContainer
                                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                border = BorderStroke(
                                    width = if (femaleSelected) 1.5.dp else 1.dp,
                                    color = if (femaleSelected) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.outlineVariant
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = 48.dp)
                                    .clip(CircleShape)
                                    .clickable(role = Role.Button) {
                                        gender = if (femaleSelected) "" else "FEMALE"
                                    }
                                    .testTag("edit_profile_gender_female")
                            ) {
                                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
                                    Text(
                                        text = strings.genderFemale,
                                        style = MaterialTheme.typography.labelLarge.copy(
                                            fontWeight = if (femaleSelected) FontWeight.Bold else FontWeight.Medium
                                        ),
                                        color = if (femaleSelected) MaterialTheme.colorScheme.onPrimaryContainer
                                        else MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }
                    }

                    Box(modifier = Modifier.fillMaxWidth()) {
                        OutlinedTextField(
                            value = bdayEpoch?.let { EpochDayUtils.formatEpochDayUtc(it) } ?: "",
                            onValueChange = {},
                            readOnly = true,
                            label = {
                                Text(
                                    strings.birthdayLabel,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            placeholder = { Text("DD/MM/YYYY", maxLines = 1) },
                            leadingIcon = {
                                Icon(
                                    Icons.Default.Cake,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            },
                            singleLine = true,
                            shape = CircleShape,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Box(
                            modifier = Modifier
                                .matchParentSize()
                                .clip(CircleShape)
                                .clickable(role = Role.Button) { showBdayPicker = true }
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
                        shape = CircleShape,
                        colors = OutlinedTextFieldDefaults.colors(
                            disabledTextColor = MaterialTheme.colorScheme.onSurface,
                            disabledBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.65f),
                            disabledLabelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            disabledPlaceholderColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                            disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.28f)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )

                    EpochDayUtils.getZodiacSign(bdayEpoch)?.let { zodiac ->
                        ZodiacBadgeRow(zodiac = zodiac, strings = strings, isArabic = isArabic)
                    }

                    ExposedDropdownMenuBox(
                        expanded = govExpanded,
                        onExpandedChange = { govExpanded = !govExpanded },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        OutlinedTextField(
                            value = if (isArabic) selectedGov.nameAr else selectedGov.nameEn,
                            onValueChange = {},
                            readOnly = true,
                            singleLine = true,
                            shape = CircleShape,
                            label = { Text(strings.governorateLabel, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = govExpanded) },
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

                    ExposedDropdownMenuBox(
                        expanded = cityExpanded,
                        onExpandedChange = { cityExpanded = !cityExpanded },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        OutlinedTextField(
                            value = if (isArabic) selectedCity.nameAr else selectedCity.nameEn,
                            onValueChange = {},
                            readOnly = true,
                            singleLine = true,
                            shape = CircleShape,
                            label = { Text(strings.cityLabel, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = cityExpanded) },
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

                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("profile_dialog_social_links_box")
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        Icons.Default.Share,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = strings.socialLinksTitle,
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                                    )
                                }
                                OutlinedButton(
                                    onClick = { showAddSocialDialog = true },
                                    shape = CircleShape,
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                    modifier = Modifier
                                        .defaultMinSize(minHeight = 40.dp)
                                        .testTag("add_social_link_button")
                                ) {
                                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(strings.addSocialLinkBtn, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                            if (draftSocialLinks.isEmpty()) {
                                Text(
                                    text = if (isArabic) "مفيش روابط متضافة لسه" else "No links added yet",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else {
                                draftSocialLinks.forEach { item ->
                                    SocialLinkRow(
                                        item = item,
                                        canDelete = true,
                                        onOpen = { openSocialLink(context, item) },
                                        onCopy = { copyToClipboard(context, item.handleOrUrl) },
                                        onDelete = {
                                            pendingDeleteSocialLink = item
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        shape = CircleShape,
                        border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("edit_profile_cancel_button")
                    ) {
                        Text(strings.cancelBtn, maxLines = 2, textAlign = TextAlign.Center, overflow = TextOverflow.Ellipsis)
                    }
                    Button(
                        onClick = {
                            val govStr = if (isArabic) selectedGov.nameAr else selectedGov.nameEn
                            val cityStr = if (isArabic) selectedCity.nameAr else selectedCity.nameEn
                            onSaveProfile(
                                name.trim(),
                                myNick.trim(),
                                calculatedAge,
                                govStr,
                                cityStr,
                                settings.myMood,
                                settings.myWeather,
                                "$cityStr, $govStr",
                                statusMsg.trim(),
                                statusEmoji.trim(),
                                gender,
                                partnerCustomNick.trim(),
                                bdayEpoch,
                                draftSocialLinks,
                                pickedAvatarUri
                            )
                            onDismiss()
                        },
                        shape = CircleShape,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("edit_profile_save_button")
                    ) {
                        Text(strings.saveBtn, maxLines = 2, textAlign = TextAlign.Center, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }

    if (showStatusEmojiPicker) {
        SafeEmojiPickerDialog(
            isArabic = isArabic,
            onSelectEmoji = { emoji ->
                statusEmoji = emoji
                showStatusEmojiPicker = false
            },
            onDismiss = { showStatusEmojiPicker = false }
        )
    }

    if (showBdayPicker) {
        val nowMillis = remember { System.currentTimeMillis() }
        val defaultBdayEpoch = remember { EpochDayUtils.ymdToEpochDay(2000, 0, 1) }
        val dpState = rememberDatePickerState(
            initialSelectedDateMillis = EpochDayUtils.epochDayToUtcMillis(bdayEpoch ?: defaultBdayEpoch),
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long): Boolean = utcTimeMillis <= nowMillis
            }
        )
        DatePickerDialog(
            onDismissRequest = { showBdayPicker = false },
            confirmButton = {
                CircularConfirmButton(
                    text = strings.saveBtn,
                    onClick = {
                        dpState.selectedDateMillis?.let { bdayEpoch = EpochDayUtils.datePickerMillisToEpochDay(it) }
                        showBdayPicker = false
                    }
                )
            },
            dismissButton = {
                CircularCancelButton(
                    text = strings.cancelBtn,
                    onClick = { showBdayPicker = false }
                )
            }
        ) { DatePicker(state = dpState) }
    }

    pendingDeleteSocialLink?.let { link ->
        AlertDialog(
            onDismissRequest = { pendingDeleteSocialLink = null },
            title = { Text(strings.deleteConfirmTitle) },
            text = { Text("${link.platform}: ${link.handleOrUrl}") },
            confirmButton = {
                CircularConfirmButton(
                    text = strings.deleteBtn,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    onClick = {
                        draftSocialLinks = draftSocialLinks.filterNot { it.id == link.id }
                        pendingDeleteSocialLink = null
                    }
                )
            },
            dismissButton = {
                CircularCancelButton(
                    text = strings.cancelBtn,
                    onClick = { pendingDeleteSocialLink = null }
                )
            }
        )
    }

    if (showAddSocialDialog) {
        AddSocialLinkDialog(
            strings = strings,
            onAdd = { newItem ->
                draftSocialLinks = draftSocialLinks + newItem
                showAddSocialDialog = false
            },
            onDismiss = { showAddSocialDialog = false }
        )
    }

    zoomAvatarModel?.let { model ->
        ZoomableImageDialog(
            imageModel = model,
            contentDescription = name.ifBlank { settings.myDisplayName },
            ownerName = name.ifBlank { settings.myDisplayName },
            closeText = strings.closeBtn,
            saveText = strings.savePhotoBtn,
            confirmSaveTitle = strings.savePhotoConfirmTitle,
            confirmSaveBody = strings.savePhotoConfirmBody,
            confirmSaveYesText = strings.saveBtn,
            confirmSaveCancelText = strings.cancelBtn,
            savedSuccessText = strings.photoSavedMsg,
            saveFailedText = strings.photoSaveFailedMsg,
            onDismiss = { zoomAvatarModel = null }
        )
    }
}

@Composable
private fun AddSocialLinkDialog(
    strings: AppStrings,
    onAdd: (SocialLinkItem) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedPlatform by remember { mutableStateOf(SocialPlatformCatalog.first()) }
    var handle by remember { mutableStateOf("") }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 20.dp)
                .widthIn(max = 520.dp)
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = strings.addSocialLinkBtn,
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold)
                )
                Text(strings.platformHint, style = MaterialTheme.typography.labelLarge)
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.height(220.dp)
                ) {
                    items(SocialPlatformCatalog, key = { it.name }) { spec ->
                        val isSelected = selectedPlatform.name == spec.name
                        Surface(
                            shape = CircleShape,
                            color = if (isSelected) spec.badgeColor.copy(alpha = 0.16f)
                            else MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .clip(CircleShape)
                                .border(
                                    width = if (isSelected) 2.dp else 1.dp,
                                    color = if (isSelected) spec.badgeColor
                                    else MaterialTheme.colorScheme.outlineVariant,
                                    shape = CircleShape
                                )
                                .clickable { selectedPlatform = spec }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                PlatformLogoBadge(spec)
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = spec.name,
                                    style = MaterialTheme.typography.labelLarge,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = handle,
                    onValueChange = { handle = it },
                    label = { Text("${selectedPlatform.name} — ${strings.handleUrlHint}", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    singleLine = true,
                    shape = CircleShape,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        shape = CircleShape,
                        border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp)
                    ) {
                        Text(strings.cancelBtn, maxLines = 2, textAlign = TextAlign.Center, overflow = TextOverflow.Ellipsis)
                    }
                    Button(
                        enabled = handle.isNotBlank(),
                        onClick = {
                            onAdd(
                                SocialLinkItem(
                                    id = UUID.randomUUID().toString(),
                                    platform = selectedPlatform.name,
                                    handleOrUrl = handle.trim()
                                )
                            )
                        },
                        shape = CircleShape,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp)
                    ) {
                        Text(strings.saveBtn, maxLines = 2, textAlign = TextAlign.Center, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

@Composable
private fun PlatformLogoBadge(spec: SocialPlatformSpec) {
    val boxShape = when (spec.name) {
        "Instagram", "LinkedIn", "YouTube", "Snapchat", "Discord", "X", "TikTok", "Threads" ->
            RoundedCornerShape(9.dp)
        else -> CircleShape
    }
    val igBrush = remember {
        Brush.linearGradient(
            colors = listOf(
                Color(0xFFF58529),
                Color(0xFFDD2A7B),
                Color(0xFF8134AF),
                Color(0xFF515BD4)
            )
        )
    }

    Box(
        modifier = Modifier
            .size(32.dp)
            .clip(boxShape)
            .then(
                if (spec.name == "Instagram") Modifier.background(igBrush)
                else Modifier.background(spec.badgeColor)
            ),
        contentAlignment = Alignment.Center
    ) {
        when (spec.name) {
            "Instagram" -> {
                Canvas(modifier = Modifier.size(20.dp)) {
                    val s = size.minDimension
                    drawRoundRect(
                        color = Color.White,
                        topLeft = Offset(s * 0.10f, s * 0.10f),
                        size = Size(s * 0.80f, s * 0.80f),
                        cornerRadius = CornerRadius(s * 0.24f, s * 0.24f),
                        style = Stroke(width = s * 0.11f)
                    )
                    drawCircle(
                        color = Color.White,
                        radius = s * 0.21f,
                        center = Offset(s * 0.50f, s * 0.50f),
                        style = Stroke(width = s * 0.11f)
                    )
                    drawCircle(
                        color = Color.White,
                        radius = s * 0.06f,
                        center = Offset(s * 0.72f, s * 0.28f)
                    )
                }
            }
            "Facebook" -> {
                Text(
                    text = "f",
                    color = Color.White,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.ExtraBold,
                    fontFamily = FontFamily.SansSerif,
                    modifier = Modifier.offset(y = 1.dp)
                )
            }
            "TikTok" -> {
                Canvas(modifier = Modifier.size(20.dp)) {
                    val w = size.width
                    val h = size.height
                    val notePath = { dx: Float, dy: Float ->
                        Path().apply {
                            moveTo(0.56f * w + dx, 0.15f * h + dy)
                            lineTo(0.56f * w + dx, 0.68f * h + dy)
                            moveTo(0.56f * w + dx, 0.22f * h + dy)
                            cubicTo(0.62f * w + dx, 0.34f * h + dy, 0.76f * w + dx, 0.36f * h + dy, 0.82f * w + dx, 0.35f * h + dy)
                        }
                    }
                    // Cyan left offset + Magenta right offset + Crisp white top layer
                    val strokeW = w * 0.14f
                    drawCircle(Color(0xFF25F4EE), radius = w * 0.18f, center = Offset(0.40f * w - 1.5f, 0.70f * h - 1.5f), style = Stroke(strokeW))
                    drawPath(notePath(-1.5f, -1.5f), Color(0xFF25F4EE), style = Stroke(strokeW, cap = StrokeCap.Round))

                    drawCircle(Color(0xFFFE2C55), radius = w * 0.18f, center = Offset(0.40f * w + 1.5f, 0.70f * h + 1.5f), style = Stroke(strokeW))
                    drawPath(notePath(1.5f, 1.5f), Color(0xFFFE2C55), style = Stroke(strokeW, cap = StrokeCap.Round))

                    drawCircle(Color.White, radius = w * 0.17f, center = Offset(0.40f * w, 0.70f * h), style = Stroke(strokeW * 0.9f))
                    drawPath(notePath(0f, 0f), Color.White, style = Stroke(strokeW * 0.9f, cap = StrokeCap.Round))
                }
            }
            "WhatsApp" -> {
                Canvas(modifier = Modifier.size(20.dp)) {
                    val w = size.width
                    val h = size.height
                    drawCircle(
                        color = Color.White,
                        radius = w * 0.38f,
                        center = Offset(w * 0.50f, h * 0.48f),
                        style = Stroke(width = w * 0.11f)
                    )
                    val tail = Path().apply {
                        moveTo(0.24f * w, 0.76f * h)
                        lineTo(0.16f * w, 0.90f * h)
                        lineTo(0.34f * w, 0.84f * h)
                        close()
                    }
                    drawPath(tail, Color.White)
                    val handset = Path().apply {
                        moveTo(0.37f * w, 0.34f * h)
                        quadraticTo(0.35f * w, 0.56f * h, 0.62f * w, 0.62f * h)
                    }
                    drawPath(handset, Color.White, style = Stroke(width = w * 0.12f, cap = StrokeCap.Round))
                }
            }
            "Telegram" -> {
                Canvas(modifier = Modifier.size(20.dp)) {
                    val w = size.width
                    val h = size.height
                    val plane = Path().apply {
                        moveTo(0.86f * w, 0.18f * h)
                        lineTo(0.14f * w, 0.48f * h)
                        lineTo(0.40f * w, 0.58f * h)
                        lineTo(0.76f * w, 0.28f * h)
                        lineTo(0.48f * w, 0.62f * h)
                        lineTo(0.68f * w, 0.80f * h)
                        close()
                    }
                    drawPath(plane, Color.White)
                }
            }
            "X" -> {
                Canvas(modifier = Modifier.size(18.dp)) {
                    val w = size.width
                    val h = size.height
                    drawLine(Color.White, Offset(0.16f * w, 0.16f * h), Offset(0.84f * w, 0.84f * h), strokeWidth = w * 0.16f, cap = StrokeCap.Round)
                    drawLine(Color.White, Offset(0.84f * w, 0.16f * h), Offset(0.16f * w, 0.84f * h), strokeWidth = w * 0.11f, cap = StrokeCap.Round)
                }
            }
            "Snapchat" -> {
                Canvas(modifier = Modifier.size(20.dp)) {
                    val w = size.width
                    val h = size.height
                    val ghost = Path().apply {
                        moveTo(0.50f * w, 0.14f * h)
                        cubicTo(0.30f * w, 0.14f * h, 0.28f * w, 0.38f * h, 0.30f * w, 0.52f * h)
                        lineTo(0.20f * w, 0.58f * h)
                        lineTo(0.28f * w, 0.64f * h)
                        cubicTo(0.24f * w, 0.78f * h, 0.16f * w, 0.82f * h, 0.36f * w, 0.84f * h)
                        lineTo(0.50f * w, 0.88f * h)
                        lineTo(0.64f * w, 0.84f * h)
                        cubicTo(0.84f * w, 0.82f * h, 0.76f * w, 0.78f * h, 0.72f * w, 0.64f * h)
                        lineTo(0.80f * w, 0.58f * h)
                        lineTo(0.70f * w, 0.52f * h)
                        cubicTo(0.72f * w, 0.38f * h, 0.70f * w, 0.14f * h, 0.50f * w, 0.14f * h)
                        close()
                    }
                    drawPath(ghost, Color.White)
                    drawPath(ghost, Color.Black, style = Stroke(width = w * 0.08f, join = StrokeJoin.Round))
                }
            }
            "YouTube" -> {
                Canvas(modifier = Modifier.size(18.dp)) {
                    val w = size.width
                    val h = size.height
                    val play = Path().apply {
                        moveTo(0.34f * w, 0.24f * h)
                        lineTo(0.78f * w, 0.50f * h)
                        lineTo(0.34f * w, 0.76f * h)
                        close()
                    }
                    drawPath(play, Color.White)
                }
            }
            "LinkedIn" -> {
                Text(
                    text = "in",
                    color = Color.White,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.ExtraBold,
                    fontFamily = FontFamily.SansSerif
                )
            }
            "Pinterest" -> {
                Text(
                    text = "P",
                    color = Color.White,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.ExtraBold,
                    fontFamily = FontFamily.Serif
                )
            }
            "Spotify" -> {
                Canvas(modifier = Modifier.size(20.dp)) {
                    val w = size.width
                    val h = size.height
                    val wave1 = Path().apply {
                        moveTo(0.18f * w, 0.34f * h)
                        quadraticTo(0.50f * w, 0.22f * h, 0.82f * w, 0.36f * h)
                    }
                    val wave2 = Path().apply {
                        moveTo(0.24f * w, 0.52f * h)
                        quadraticTo(0.50f * w, 0.42f * h, 0.76f * w, 0.54f * h)
                    }
                    val wave3 = Path().apply {
                        moveTo(0.30f * w, 0.70f * h)
                        quadraticTo(0.50f * w, 0.62f * h, 0.70f * w, 0.72f * h)
                    }
                    drawPath(wave1, Color.White, style = Stroke(width = w * 0.12f, cap = StrokeCap.Round))
                    drawPath(wave2, Color.White, style = Stroke(width = w * 0.11f, cap = StrokeCap.Round))
                    drawPath(wave3, Color.White, style = Stroke(width = w * 0.10f, cap = StrokeCap.Round))
                }
            }
            "Threads" -> {
                Text(
                    text = "@",
                    color = Color.White,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            "Discord" -> {
                Canvas(modifier = Modifier.size(20.dp)) {
                    val w = size.width
                    val h = size.height
                    drawRoundRect(
                        color = Color.White,
                        topLeft = Offset(0.14f * w, 0.24f * h),
                        size = Size(0.72f * w, 0.52f * h),
                        cornerRadius = CornerRadius(0.24f * w, 0.24f * w)
                    )
                    drawCircle(Color(0xFF5865F2), radius = w * 0.09f, center = Offset(0.37f * w, 0.50f * h))
                    drawCircle(Color(0xFF5865F2), radius = w * 0.09f, center = Offset(0.63f * w, 0.50f * h))
                }
            }
            else -> {
                Icon(
                    imageVector = Icons.Default.Public,
                    contentDescription = spec.name,
                    tint = Color.White,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun SocialLinkRow(
    item: SocialLinkItem,
    canDelete: Boolean,
    onOpen: () -> Unit,
    onCopy: () -> Unit,
    onDelete: () -> Unit
) {
    val spec = remember(item.platform) {
        SocialPlatformCatalog.firstOrNull {
            it.name.equals(item.platform, ignoreCase = true)
        } ?: SocialPlatformCatalog.last()
    }
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 56.dp)
            .padding(vertical = 3.dp)
            .clip(CircleShape)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            PlatformLogoBadge(spec)
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(item.platform, style = MaterialTheme.typography.labelLarge, color = spec.badgeColor)
                Text(
                    item.handleOrUrl,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(onClick = onOpen) {
                Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = item.platform)
            }
            IconButton(onClick = onCopy) {
                Icon(Icons.Default.ContentCopy, contentDescription = "Copy")
            }
            if (canDelete) {
                IconButton(onClick = onDelete) {
                    Icon(Icons.Default.Delete, contentDescription = "Remove")
                }
            }
        }
    }
}

private fun openSocialLink(context: Context, item: SocialLinkItem) {
    val raw = item.handleOrUrl.trim()
    val url = if (raw.startsWith("http://", true) || raw.startsWith("https://", true)) {
        raw
    } else {
        val handle = raw.removePrefix("@")
        when (item.platform.lowercase(Locale.US)) {
            "instagram" -> "https://instagram.com/$handle"
            "facebook" -> "https://facebook.com/$handle"
            "tiktok" -> "https://www.tiktok.com/@$handle"
            "x", "twitter" -> "https://x.com/$handle"
            "snapchat" -> "https://www.snapchat.com/add/$handle"
            "whatsapp" -> "https://wa.me/${handle.filter { it.isDigit() || it == '+' }}"
            "telegram" -> "https://t.me/$handle"
            "youtube" -> "https://www.youtube.com/@$handle"
            "linkedin" -> "https://www.linkedin.com/in/$handle"
            "pinterest" -> "https://www.pinterest.com/$handle"
            "spotify" -> "https://open.spotify.com/user/$handle"
            "threads" -> "https://www.threads.net/@$handle"
            "discord" -> "https://discord.com/users/$handle"
            else -> "https://$raw"
        }
    }
    val parsed = url.toUri()
    val scheme = parsed.scheme?.lowercase(Locale.US)
    if (scheme !in setOf("http", "https") || parsed.host.isNullOrBlank()) return
    runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, parsed).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        })
    }
}

private fun copyToClipboard(context: Context, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    cm?.setPrimaryClip(ClipData.newPlainText("social_link", text))
}

private fun keyFingerprint(pubKeyBase64: String): String {
    return runCatching {
        val raw = Base64.decode(pubKeyBase64, Base64.NO_WRAP)
        val digest = MessageDigest.getInstance("SHA-256").digest(raw)
        digest.take(12).joinToString(":") { "%02X".format(it) }
    }.getOrDefault("—")
}
