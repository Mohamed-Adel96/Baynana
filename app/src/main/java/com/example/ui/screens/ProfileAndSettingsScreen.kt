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
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Cake
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.ZoomIn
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
import androidx.compose.material3.FilterChip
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
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.core.p2p.P2pUiState
import com.example.core.time.EpochDayUtils
import com.example.core.weather.EgyptLocationsCatalog
import com.example.core.web.LocalWebPortalServer
import com.example.data.prefs.AppSettings
import com.example.data.prefs.LanguageMode
import com.example.data.prefs.SocialLinkItem
import com.example.data.prefs.TrustedWebDevice
import com.example.data.prefs.formatNameWithNickname
import com.example.ui.components.SafeEmojiPickerDialog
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
    onToggleStickerSuggestions: (Boolean) -> Unit = {},
    onSelectCustomRingtone: (Uri) -> Unit = {},
    onResetCustomRingtone: () -> Unit = {},
    onOpenUnpairScreen: () -> Unit = {},
    onExportEncryptedBackup: (Uri, String) -> Unit,
    onRestoreEncryptedBackup: (Uri, String) -> Unit,
    onExportChatTxt: (Uri) -> Unit = {},
    onImportExternalChat: (Uri) -> Unit = {},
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
    onRevokeWebSessions: () -> Unit = {}
) {
    val context = LocalContext.current

    var showMyFullDetailsDialog by remember { mutableStateOf(false) }
    var showProfileDialog by remember { mutableStateOf(false) }
    var showPinDialog by remember { mutableStateOf(false) }
    var showDeviceInfoDialog by remember { mutableStateOf(false) }
    var showBrowserQrScanner by remember { mutableStateOf(false) }
    var pendingRemoveTrustedDevice by remember { mutableStateOf<TrustedWebDevice?>(null) }
    var zoomPhotoModel by remember { mutableStateOf<Any?>(null) }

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

    var pendingBackupMode by remember { mutableStateOf<String?>(null) } // "EXPORT" or "RESTORE"
    var pendingBackupUri by remember { mutableStateOf<Uri?>(null) }

    val exportBackupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        if (uri != null) {
            pendingBackupUri = uri
            pendingBackupMode = "EXPORT"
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

    val exportChatTxtLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        if (uri != null) onExportChatTxt(uri)
    }

    val importChatTxtLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onImportExternalChat(uri)
    }

    val qrCameraPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) showBrowserQrScanner = true
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Text(strings.profileTitle, style = MaterialTheme.typography.headlineMedium)
            }

            // My Account Card (tap card to inspect all personal data & zoom photo)
            item {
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
                                    .size(62.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primaryContainer)
                                    .border(2.dp, HeartGlow, CircleShape)
                                    .clickable(enabled = myAvatarFile != null) {
                                        if (myAvatarFile != null) zoomPhotoModel = myAvatarFile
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
                                            .clickable(enabled = partnerAvatarFile != null) {
                                                if (partnerAvatarFile != null) zoomPhotoModel = partnerAvatarFile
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

                        Spacer(Modifier.height(12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { showProfileDialog = true },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("edit_profile_button")
                            ) {
                                Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(strings.editProfileBtn, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            if (!settings.isPaired && !p2pState.isConnected) {
                                OutlinedButton(
                                    onClick = onOpenPairing,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Default.Devices, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(strings.connectPartner, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
            }

            // Theme & Language Card
            item {
                Card(
                    shape = RoundedCornerShape(22.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.DarkMode, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(8.dp))
                            Text(strings.themeModeTitle, style = MaterialTheme.typography.titleMedium)
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = settings.themeMode == ThemeMode.AUTO,
                                onClick = { onSelectThemeMode(ThemeMode.AUTO) },
                                label = { Text(strings.themeAuto) },
                                modifier = Modifier.testTag("settings_theme_auto")
                            )
                            FilterChip(
                                selected = settings.themeMode == ThemeMode.LIGHT,
                                onClick = { onSelectThemeMode(ThemeMode.LIGHT) },
                                label = { Text(strings.themeLight) },
                                modifier = Modifier.testTag("settings_theme_light")
                            )
                            FilterChip(
                                selected = settings.themeMode == ThemeMode.DARK,
                                onClick = { onSelectThemeMode(ThemeMode.DARK) },
                                label = { Text(strings.themeDark) },
                                modifier = Modifier.testTag("settings_theme_dark")
                            )
                            FilterChip(
                                selected = settings.themeMode == ThemeMode.BURGUNDY,
                                onClick = { onSelectThemeMode(ThemeMode.BURGUNDY) },
                                label = { Text(strings.themeBurgundy) },
                                modifier = Modifier.testTag("settings_theme_burgundy")
                            )
                        }

                        Spacer(Modifier.height(4.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Language, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(8.dp))
                            Text(strings.languageTitle, style = MaterialTheme.typography.titleMedium)
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = settings.languageMode == LanguageMode.AUTO,
                                onClick = { onSelectLanguageMode(LanguageMode.AUTO) },
                                label = { Text(strings.langAuto) },
                                modifier = Modifier.testTag("settings_lang_auto")
                            )
                            FilterChip(
                                selected = settings.languageMode == LanguageMode.AR_EG,
                                onClick = { onSelectLanguageMode(LanguageMode.AR_EG) },
                                label = { Text(strings.langArEg) },
                                modifier = Modifier.testTag("settings_lang_ar")
                            )
                            FilterChip(
                                selected = settings.languageMode == LanguageMode.EN,
                                onClick = { onSelectLanguageMode(LanguageMode.EN) },
                                label = { Text(strings.langEn) },
                                modifier = Modifier.testTag("settings_lang_en")
                            )
                        }
                    }
                }
            }

            // Display & Call Ringtone Preferences
            item {
                Card(
                    shape = RoundedCornerShape(22.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Tune, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                strings.displayPrefsTitle,
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(if (isArabic) "وحدة درجة الحرارة" else "Temperature Unit")
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                FilterChip(
                                    selected = settings.temperatureUnit == "C",
                                    onClick = {
                                        onUpdateExtraSettings("C", settings.photoUploadQuality, settings.previewDayCountInNotif)
                                    },
                                    label = { Text("°C") }
                                )
                                FilterChip(
                                    selected = settings.temperatureUnit == "F",
                                    onClick = {
                                        onUpdateExtraSettings("F", settings.photoUploadQuality, settings.previewDayCountInNotif)
                                    },
                                    label = { Text("°F") }
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (isArabic) "عرض عداد الأيام في الإشعارات" else "Preview Day Count in Notifications",
                                modifier = Modifier.weight(1f)
                            )
                            Switch(
                                checked = settings.previewDayCountInNotif,
                                onCheckedChange = { enabled ->
                                    onUpdateExtraSettings(settings.temperatureUnit, settings.photoUploadQuality, enabled)
                                }
                            )
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(strings.customRingtoneLabel, style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    text = if (!settings.customRingtonePath.isNullOrBlank()) {
                                        File(settings.customRingtonePath).name
                                    } else {
                                        strings.defaultRingtoneLabel
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = { ringtonePickerLauncher.launch(arrayOf("audio/*")) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("choose_ringtone_button")
                                ) {
                                    Icon(Icons.Default.MusicNote, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(strings.chooseRingtoneBtn, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                if (!settings.customRingtonePath.isNullOrBlank()) {
                                    TextButton(
                                        onClick = onResetCustomRingtone,
                                        modifier = Modifier.testTag("reset_ringtone_button")
                                    ) {
                                        Text(strings.resetRingtoneBtn, maxLines = 1)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Security & Privacy Card
            item {
                Card(
                    shape = RoundedCornerShape(22.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Security, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(8.dp))
                            Text(strings.securityPrivacyTitle, style = MaterialTheme.typography.titleMedium)
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(20.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(strings.enablePinLock)
                            }
                            Switch(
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
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Fingerprint, contentDescription = null, modifier = Modifier.size(20.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(strings.enableBiometric)
                            }
                            Switch(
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
                        }

                        OutlinedButton(
                            onClick = { showDeviceInfoDialog = true },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("device_info_button")
                        ) {
                            Icon(Icons.Default.Smartphone, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(strings.deviceInfoBtn)
                        }
                    }
                }
            }

            // Granular Alert & Notification Settings Card (matching Between Alert Settings)
            item {
                Card(
                    shape = RoundedCornerShape(22.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(strings.alertSettingsTitle, style = MaterialTheme.typography.titleMedium)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(strings.notifyChatLabel, modifier = Modifier.weight(1f))
                            Switch(
                                checked = settings.notifyChat,
                                onCheckedChange = {
                                    onUpdateAlertSettings(it, settings.notifyCalls, settings.notifyCalendar, settings.notifyHeartPulse, settings.loginAlertEnabled)
                                },
                                modifier = Modifier.testTag("settings_notify_chat_switch")
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(strings.notifyCallsLabel, modifier = Modifier.weight(1f))
                            Switch(
                                checked = settings.notifyCalls,
                                onCheckedChange = {
                                    onUpdateAlertSettings(settings.notifyChat, it, settings.notifyCalendar, settings.notifyHeartPulse, settings.loginAlertEnabled)
                                },
                                modifier = Modifier.testTag("settings_notify_calls_switch")
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(strings.notifyCalendarLabel, modifier = Modifier.weight(1f))
                            Switch(
                                checked = settings.notifyCalendar,
                                onCheckedChange = {
                                    onUpdateAlertSettings(settings.notifyChat, settings.notifyCalls, it, settings.notifyHeartPulse, settings.loginAlertEnabled)
                                },
                                modifier = Modifier.testTag("settings_notify_calendar_switch")
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(strings.notifyHeartLabel, modifier = Modifier.weight(1f))
                            Switch(
                                checked = settings.notifyHeartPulse,
                                onCheckedChange = {
                                    onUpdateAlertSettings(settings.notifyChat, settings.notifyCalls, settings.notifyCalendar, it, settings.loginAlertEnabled)
                                },
                                modifier = Modifier.testTag("settings_notify_heart_switch")
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(strings.enableLoginAlertLabel)
                                Text(
                                    text = strings.enableLoginAlertDesc,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Switch(
                                checked = settings.loginAlertEnabled,
                                onCheckedChange = {
                                    onUpdateAlertSettings(settings.notifyChat, settings.notifyCalls, settings.notifyCalendar, settings.notifyHeartPulse, it)
                                },
                                modifier = Modifier.testTag("settings_login_alert_switch")
                            )
                        }
                    }
                }
            }

            // Browser Access (Web & Desktop / Computer Mode)
            item {
                Card(
                    shape = RoundedCornerShape(22.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Devices, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(8.dp))
                            Text(strings.webAccessTitle, style = MaterialTheme.typography.titleMedium)
                        }
                        Text(
                            text = strings.webAccessDesc,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = strings.webAccessToggleLabel,
                                modifier = Modifier.weight(1f)
                            )
                            Switch(
                                checked = settings.webAccessEnabled,
                                onCheckedChange = onToggleWebAccess,
                                modifier = Modifier.testTag("web_access_switch")
                            )
                        }
                        if (settings.webAccessEnabled) {
                            val activeWifiUrl = webWifiUrl ?: if (webServerRunning) "http://127.0.0.1:$webServerPort" else null
                            activeWifiUrl?.let { url ->
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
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
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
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
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${strings.webAccessActiveSessionsPrefix} $webSessionCount",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (webSessionCount > 0 || settings.trustedWebDevices.isNotEmpty()) {
                                    TextButton(
                                        onClick = onRevokeWebSessions,
                                        modifier = Modifier.testTag("web_revoke_sessions_btn")
                                    ) {
                                        Text(strings.webAccessRevokeBtn, color = MaterialTheme.colorScheme.error)
                                    }
                                }
                            }
                            OutlinedButton(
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
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("scan_browser_qr_button")
                            ) {
                                Icon(Icons.Default.QrCodeScanner, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(strings.scanBrowserQrBtn)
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
                                val fmt = remember { SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()) }
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    settings.trustedWebDevices.forEach { dev ->
                                        Surface(
                                            shape = RoundedCornerShape(14.dp),
                                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("trusted_browser_item_${dev.id}")
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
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
                                                        text = "${dev.clientIp} • ${fmt.format(Date(dev.lastSeenAt))}",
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
            }

            // Chat Export & Import Card (moved here from Chat overflow menu)
            item {
                Card(
                    shape = RoundedCornerShape(22.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(strings.chatBackupTitle, style = MaterialTheme.typography.titleMedium)
                        Button(
                            onClick = {
                                val safeName = settings.myDisplayName
                                    .ifBlank { "Baynana" }
                                    .replace(Regex("[^a-zA-Z0-9_\\u0600-\\u06FF-]"), "_")
                                exportChatTxtLauncher.launch("${safeName}_chat.txt")
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_export_chat_button")
                        ) {
                            Icon(Icons.Default.Backup, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(strings.exportChatBtn)
                        }
                        OutlinedButton(
                            onClick = { importChatTxtLauncher.launch(arrayOf("text/plain", "*/*")) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_import_chat_button")
                        ) {
                            Icon(Icons.Default.Restore, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(strings.importChatBtn)
                        }
                    }
                }
            }

            // Offline Backup & Restore (<UserName>.baynana + Password Confirm) + Safe Unpair
            item {
                Card(
                    shape = RoundedCornerShape(22.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(strings.backupRestoreTitle, style = MaterialTheme.typography.titleMedium)
                        Button(
                            onClick = {
                                val safeName = settings.myDisplayName
                                    .ifBlank { "Baynana" }
                                    .replace(Regex("[^a-zA-Z0-9_\\u0600-\\u06FF-]"), "_")
                                exportBackupLauncher.launch("${safeName}.baynana")
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("export_backup_button")
                        ) {
                            Icon(Icons.Default.Backup, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(strings.exportBackupBtn)
                        }
                        OutlinedButton(
                            onClick = { restoreBackupLauncher.launch(arrayOf("*/*")) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("restore_backup_button")
                        ) {
                            Icon(Icons.Default.Restore, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(strings.restoreBackupBtn)
                        }

                        if (settings.isPaired || p2pState.isConnected || !partnerPublicKeyBase64.isNullOrBlank()) {
                            OutlinedButton(
                                onClick = onOpenUnpairScreen,
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = HeartGlow),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("unpair_keep_data_button")
                            ) {
                                Icon(Icons.Default.LinkOff, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(strings.unpairKeepDataBtn)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(20.dp))
            }
        }
    }

    // Full Account Details Popup (exact match with Home MiniProfilePopupDialog)
    if (showMyFullDetailsDialog) {
        val myDisplay = formatNameWithNickname(
            settings.myDisplayName,
            settings.myNickname,
            if (isArabic) "أنا" else "Me"
        )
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
                    if (f.exists()) zoomPhotoModel = f
                }
            },
            onPrimaryAction = {
                showMyFullDetailsDialog = false
                showProfileDialog = true
            },
            onDismiss = { showMyFullDetailsDialog = false }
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
                Button(
                    enabled = pin.length in 4..6,
                    onClick = {
                        onUpdateSecurityLocks(pin, true, settings.biometricLockEnabled)
                        showPinDialog = false
                    }
                ) { Text(strings.saveBtn) }
            },
            dismissButton = {
                TextButton(onClick = { showPinDialog = false }) { Text(strings.cancelBtn) }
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
                    Text(
                        if (isArabic) "خوارزمية التشفير: Paranoia C4 (2048-bit)\nبصمة المفتاح:\n$myFingerprint"
                        else "Cipher: Paranoia C4 (2048-bit)\nKey Fingerprint:\n$myFingerprint",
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
                TextButton(onClick = { showDeviceInfoDialog = false }) { Text(strings.closeBtn) }
            }
        )
    }

    val activeBackupMode = pendingBackupMode
    val activeBackupUri = pendingBackupUri
    if (activeBackupMode != null && activeBackupUri != null) {
        var password by remember { mutableStateOf("") }
        var confirmPassword by remember { mutableStateOf("") }
        val mode = activeBackupMode
        val uri = activeBackupUri
        val isExport = mode == "EXPORT"
        val mismatch = isExport && confirmPassword.isNotEmpty() && password != confirmPassword
        val ready = if (isExport) password.length >= 4 && password == confirmPassword else password.length >= 4

        AlertDialog(
            onDismissRequest = {
                pendingBackupMode = null
                pendingBackupUri = null
            },
            title = {
                Text(if (isExport) strings.exportBackupBtn else strings.restoreBackupBtn)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text(strings.backupPasswordHint) },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (isExport) {
                        OutlinedTextField(
                            value = confirmPassword,
                            onValueChange = { confirmPassword = it },
                            label = { Text(strings.confirmPasswordHint) },
                            visualTransformation = PasswordVisualTransformation(),
                            isError = mismatch,
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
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
                Button(
                    enabled = ready,
                    onClick = {
                        if (isExport) onExportEncryptedBackup(uri, password)
                        else onRestoreEncryptedBackup(uri, password)
                        pendingBackupMode = null
                        pendingBackupUri = null
                    }
                ) { Text(strings.saveBtn) }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        pendingBackupMode = null
                        pendingBackupUri = null
                    }
                ) { Text(strings.cancelBtn) }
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
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    onClick = {
                        onRemoveTrustedBrowserDevice(dev.id)
                        pendingRemoveTrustedDevice = null
                    },
                    modifier = Modifier.testTag("confirm_remove_trusted_browser_btn")
                ) {
                    Text(strings.deleteBtn)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingRemoveTrustedDevice = null }) {
                    Text(strings.cancelBtn)
                }
            }
        )
    }

    zoomPhotoModel?.let { model ->
        ZoomableImageDialog(
            imageModel = model,
            contentDescription = settings.myDisplayName,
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
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("disconnect_keep_data_button")
                ) {
                    Text(strings.disconnectKeepDataGoPairingBtn)
                }
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = HeartGlow),
                    onClick = onUnpairAndWipeAllData,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("disconnect_wipe_all_button")
                ) {
                    Text(strings.disconnectDeleteAllDataBtn)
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
    var showAddSocialDialog by remember { mutableStateOf(false) }
    var zoomAvatarModel by remember { mutableStateOf<Any?>(null) }

    val existingAvatarFile = remember(settings.myAvatarPath) {
        settings.myAvatarPath?.let { File(it) }?.takeIf { it.exists() }
    }
    val displayedAvatarModel: Any? = pickedAvatarUri ?: existingAvatarFile

    val avatarPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri -> if (uri != null) pickedAvatarUri = uri }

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
                                        avatarPicker.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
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
                                    avatarPicker.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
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
                    OutlinedTextField(
                        value = partnerCustomNick,
                        onValueChange = { partnerCustomNick = it },
                        label = { Text(strings.partnerCustomNicknameLabel, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        singleLine = true,
                        shape = CircleShape,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("edit_profile_partner_custom_nickname_input")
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
                                    .height(48.dp)
                                    .clip(CircleShape)
                                    .clickable(role = Role.Button) {
                                        gender = if (maleSelected) "" else "MALE"
                                    }
                                    .testTag("edit_profile_gender_male")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = strings.genderMale,
                                        style = MaterialTheme.typography.labelLarge.copy(
                                            fontWeight = if (maleSelected) FontWeight.Bold else FontWeight.Medium
                                        ),
                                        color = if (maleSelected) MaterialTheme.colorScheme.onPrimaryContainer
                                        else MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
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
                                    .height(48.dp)
                                    .clip(CircleShape)
                                    .clickable(role = Role.Button) {
                                        gender = if (femaleSelected) "" else "FEMALE"
                                    }
                                    .testTag("edit_profile_gender_female")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = strings.genderFemale,
                                        style = MaterialTheme.typography.labelLarge.copy(
                                            fontWeight = if (femaleSelected) FontWeight.Bold else FontWeight.Medium
                                        ),
                                        color = if (femaleSelected) MaterialTheme.colorScheme.onPrimaryContainer
                                        else MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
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
                            placeholder = { Text("YYYY-MM-DD", maxLines = 1) },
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
                            singleLine = true,
                            shape = CircleShape,
                            label = { Text(strings.cityLabel, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = cityExpanded) },
                            modifier = Modifier
                                .menuAnchor(MenuAnchorType.PrimaryNotEditable, enabled = true)
                                .fillMaxWidth()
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
                                            draftSocialLinks = draftSocialLinks.filterNot { it.id == item.id }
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
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("edit_profile_cancel_button")
                    ) {
                        Text(strings.cancelBtn, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
                                "$cityStr، $govStr",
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
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("edit_profile_save_button")
                    ) {
                        Text(strings.saveBtn, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
                TextButton(
                    onClick = {
                        dpState.selectedDateMillis?.let { bdayEpoch = EpochDayUtils.datePickerMillisToEpochDay(it) }
                        showBdayPicker = false
                    }
                ) { Text(strings.saveBtn) }
            },
            dismissButton = {
                TextButton(onClick = { showBdayPicker = false }) { Text(strings.cancelBtn) }
            }
        ) { DatePicker(state = dpState) }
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
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                    ) {
                        Text(strings.cancelBtn, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                    ) {
                        Text(strings.saveBtn, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
