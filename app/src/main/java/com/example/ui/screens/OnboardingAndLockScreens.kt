package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import android.util.Size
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
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.statusBarsPadding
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
import androidx.compose.material.icons.filled.AddAPhoto
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Cake
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import coil.compose.AsyncImage
import com.example.R
import com.example.core.crypto.QrCodeUtils
import com.example.core.p2p.DiscoveredBluetoothPeer
import com.example.core.p2p.DiscoveredWifiPeer
import com.example.core.p2p.P2pUiState
import com.example.core.p2p.SasPromptState
import com.example.core.p2p.TransportChannel
import com.example.core.weather.EgyptLocationsCatalog
import com.example.ui.components.ZoomableImageDialog
import com.example.ui.i18n.AppStrings
import com.example.ui.theme.HeartGlow
import com.example.ui.theme.SoftSageOnline
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.Executors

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

private data class WalkthroughSlide(
    val emoji: String,
    val titleAr: String,
    val titleEn: String,
    val descAr: String,
    val descEn: String
)

@Composable
fun OnboardingWalkthroughScreen(
    strings: AppStrings,
    isArabic: Boolean,
    onContinueToProfileSetup: () -> Unit
) {
    val slides = remember {
        listOf(
            WalkthroughSlide(
                emoji = "💬📞",
                titleAr = "شات ومكالمات مجانية بدون نت",
                titleEn = "Offline Chat & Voice Calls",
                descAr = "اتكلموا سوا على نفس الواي فاي أو بالبلوتوث، وابعتوا فويس نوت، صور، فيديوهات، وسيلفي متحرك GIF من غير إنترنت ولا اشتراك.",
                descEn = "Chat and talk over local Wi-Fi or Bluetooth with voice notes, photos, videos, and GIF selfies—zero internet or fees."
            ),
            WalkthroughSlide(
                emoji = "💌📸",
                titleAr = "ذكرياتكم وجوابات الحب",
                titleEn = "Stories, Albums & Love Letters",
                descAr = "احفظوا صوركم وفيديوهاتكم في القصة والألبومات، وابعتوا جوابات حب مع موسيقى هادية وميعاد فتح متأجل.",
                descEn = "Organize photos and videos in Story & Albums, and send scheduled love letters with ambient music."
            ),
            CalendarSlide(),
            WalkthroughSlide(
                emoji = "🛡️🔐",
                titleAr = "تشفير تام من طرف لطرف",
                titleEn = "Paranoia C4 2048-Bit E2EE",
                descAr = "كل رسايلكم وبياناتكم متشفرة بأقوى خوارزمية (2048-bit) مع توثيق بكود من 15 رقم وقفل بصمة ونسخ احتياطي مشفر.",
                descEn = "Everything is end-to-end encrypted with 2048-bit cascade security, 15-digit verification, biometrics, and encrypted backups."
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
            .statusBarsPadding()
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
                Box(
                    modifier = Modifier
                        .size(120.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Text(slide.emoji, fontSize = 44.sp)
                }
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
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                repeat(slides.size) { index ->
                    Box(
                        modifier = Modifier
                            .size(width = if (pagerState.currentPage == index) 24.dp else 8.dp, height = 8.dp)
                            .clip(CircleShape)
                            .background(
                                if (pagerState.currentPage == index) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.outlineVariant
                            )
                    )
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
    emoji = "📅✨",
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
            if (displayName != null && !displayName!!.endsWith(".baynana", ignoreCase = true)) {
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
            .statusBarsPadding()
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
            Box(
                modifier = Modifier
                    .size(104.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Text("💞", fontSize = 44.sp)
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
                                    "كلمة السر أو ملف البيانات غير صحيح"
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
                TextButton(
                    enabled = !isImporting,
                    onClick = { pendingImportUri = null }
                ) { Text(strings.cancelBtn) }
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
        age: Int?,
        birthdayEpochDay: Long?,
        governorate: String,
        city: String,
        avatarUri: Uri?
    ) -> Unit
) {
    var myName by remember { mutableStateOf("") }
    var birthdayEpochDay by remember { mutableStateOf<Long?>(null) }
    val calculatedAge = remember(birthdayEpochDay) { calculateAgeFromEpochDay(birthdayEpochDay) }
    var showDatePicker by remember { mutableStateOf(false) }

    var selectedGov by remember { mutableStateOf(EgyptLocationsCatalog.governorates.first()) }
    var selectedCity by remember { mutableStateOf(selectedGov.cities.first()) }
    var govExpanded by remember { mutableStateOf(false) }
    var cityExpanded by remember { mutableStateOf(false) }

    var avatarUri by remember { mutableStateOf<Uri?>(null) }
    var showZoomViewer by remember { mutableStateOf(false) }

    val sdf = remember {
        SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
    }

    val photoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) avatarUri = uri
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding(),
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

            // Original-quality profile photo uploader + tap-to-zoom preview
            Box(
                modifier = Modifier
                    .size(118.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer)
                    .border(2.dp, MaterialTheme.colorScheme.primary, CircleShape)
                    .clickable {
                        if (avatarUri != null) {
                            showZoomViewer = true
                        } else {
                            photoPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                if (avatarUri != null) {
                    AsyncImage(
                        model = avatarUri,
                        contentDescription = strings.uploadPhotoOriginalBtn,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Surface(
                        color = Color.Black.copy(alpha = 0.55f),
                        shape = CircleShape,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(6.dp)
                    ) {
                        Icon(
                            Icons.Default.ZoomIn,
                            contentDescription = "Zoom",
                            tint = Color.White,
                            modifier = Modifier.padding(6.dp).size(16.dp)
                        )
                    }
                } else {
                    Icon(
                        Icons.Default.AddAPhoto,
                        contentDescription = strings.uploadPhotoOriginalBtn,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(36.dp)
                    )
                }
            }

            OutlinedButton(
                onClick = {
                    photoPicker.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                },
                modifier = Modifier.testTag("setup_upload_photo_button")
            ) {
                Icon(Icons.Default.AddAPhoto, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(strings.uploadPhotoOriginalBtn)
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

            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(modifier = Modifier.weight(1.45f)) {
                    OutlinedTextField(
                        value = birthdayEpochDay?.let { sdf.format(Date(it * 86_400_000L)) } ?: "",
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
                        .menuAnchor()
                        .fillMaxWidth()
                )
                ExposedDropdownMenu(
                    expanded = govExpanded,
                    onDismissRequest = { govExpanded = false }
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
                        .menuAnchor()
                        .fillMaxWidth()
                )
                ExposedDropdownMenu(
                    expanded = cityExpanded,
                    onDismissRequest = { cityExpanded = false }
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

            Spacer(Modifier.height(8.dp))
            Button(
                onClick = {
                    onDone(
                        myName.trim(),
                        calculatedAge,
                        birthdayEpochDay,
                        if (isArabic) selectedGov.nameAr else selectedGov.nameEn,
                        if (isArabic) selectedCity.nameAr else selectedCity.nameEn,
                        avatarUri
                    )
                },
                enabled = myName.isNotBlank(),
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
            initialSelectedDateMillis = (birthdayEpochDay ?: (946684800L / 86400L)) * 86_400_000L,
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long): Boolean = utcTimeMillis <= nowMillis
            }
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        dpState.selectedDateMillis?.let { birthdayEpochDay = it / 86_400_000L }
                        showDatePicker = false
                    }
                ) { Text(strings.saveBtn) }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text(strings.cancelBtn) }
            }
        ) { DatePicker(state = dpState) }
    }

    if (showZoomViewer && avatarUri != null) {
        ZoomableImageDialog(
            imageModel = avatarUri!!,
            contentDescription = strings.uploadPhotoOriginalBtn,
            closeText = strings.closeBtn,
            onDismiss = { showZoomViewer = false }
        )
    }
}

@Composable
fun PairingFullScreen(
    strings: AppStrings,
    isArabic: Boolean,
    p2pState: P2pUiState,
    wifiPeers: List<DiscoveredWifiPeer>,
    btPeers: List<DiscoveredBluetoothPeer>,
    myQrPayloadProvider: suspend () -> String,
    onRefreshDiscovery: () -> Unit,
    onConnectWifiPeer: (DiscoveredWifiPeer) -> Unit,
    onConnectManualWifi: (String, Int) -> Unit,
    onConnectBtPeer: (DiscoveredBluetoothPeer) -> Unit,
    onQrScanned: (String) -> Unit,
    onDisconnect: () -> Unit,
    onSkipToHome: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .padding(20.dp)
            .verticalScroll(rememberScrollState())
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(strings.connectPartner, style = MaterialTheme.typography.headlineMedium)
            TextButton(
                onClick = onSkipToHome,
                modifier = Modifier.testTag("pairing_skip_home_button")
            ) {
                Text(if (isArabic) "تخطي للرئيسية" else "Continue to Home")
            }
        }
        Spacer(Modifier.height(10.dp))
        PairingContentBody(
            strings = strings,
            p2pState = p2pState,
            wifiPeers = wifiPeers,
            btPeers = btPeers,
            myQrPayloadProvider = myQrPayloadProvider,
            onRefreshDiscovery = onRefreshDiscovery,
            onConnectWifiPeer = onConnectWifiPeer,
            onConnectManualWifi = onConnectManualWifi,
            onConnectBtPeer = onConnectBtPeer,
            onQrScanned = onQrScanned,
            onDisconnect = onDisconnect
        )
    }
}

@Composable
fun AppLockScreen(
    strings: AppStrings,
    pinEnabled: Boolean,
    biometricEnabled: Boolean,
    onVerifyPin: (String) -> Boolean,
    onBiometricSuccess: () -> Unit
) {
    val context = LocalContext.current
    var pinInput by remember { mutableStateOf("") }
    var showError by remember { mutableStateOf(false) }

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
                        label = { Text(strings.enterPinHint) },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("lock_pin_input")
                    )
                    if (showError) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            strings.wrongPinMsg,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    Button(
                        onClick = {
                            if (!onVerifyPin(pinInput)) showError = true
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
    var partnerCodeInput by remember { mutableStateOf("") }
    var showMismatchErr by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onReject,
        icon = {
            Icon(
                Icons.Default.Security,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(36.dp)
            )
        },
        title = { Text(strings.sasVerifyTitle) },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                Text(
                    "${prompt.partnerName} (${if (prompt.channel == TransportChannel.WIFI_LAN) strings.wifiLanTab else strings.bluetoothTab})",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.height(8.dp))
                Text(strings.sasVerifyBody, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
                Spacer(Modifier.height(12.dp))
                Text(strings.my15CodeLabel, style = MaterialTheme.typography.labelLarge)
                Spacer(Modifier.height(6.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(16.dp))
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = prompt.myCode15.chunked(3).joinToString(" "),
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        textAlign = TextAlign.Center
                    )
                }
                Spacer(Modifier.height(14.dp))
                OutlinedTextField(
                    value = partnerCodeInput,
                    onValueChange = {
                        val digits = it.filter(Char::isDigit)
                        if (digits.length <= 15) {
                            partnerCodeInput = digits
                            showMismatchErr = false
                        }
                    },
                    label = { Text(strings.enterPartner15CodeLabel) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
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
            Button(
                enabled = partnerCodeInput.length == 15,
                onClick = {
                    if (!onVerifyPartnerCode(partnerCodeInput)) {
                        showMismatchErr = true
                    }
                },
                modifier = Modifier.testTag("sas_confirm_button")
            ) {
                Text(strings.verifyPairBtn)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onReject,
                modifier = Modifier.testTag("sas_reject_button")
            ) {
                Text(strings.sasReject)
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PairingBottomSheet(
    strings: AppStrings,
    p2pState: P2pUiState,
    wifiPeers: List<DiscoveredWifiPeer>,
    btPeers: List<DiscoveredBluetoothPeer>,
    myQrPayloadProvider: suspend () -> String,
    onRefreshDiscovery: () -> Unit,
    onConnectWifiPeer: (DiscoveredWifiPeer) -> Unit,
    onConnectManualWifi: (String, Int) -> Unit,
    onConnectBtPeer: (DiscoveredBluetoothPeer) -> Unit,
    onQrScanned: (String) -> Unit,
    onDisconnect: () -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
        ) {
            Text(strings.connectPartner, style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.height(10.dp))
            PairingContentBody(
                strings = strings,
                p2pState = p2pState,
                wifiPeers = wifiPeers,
                btPeers = btPeers,
                myQrPayloadProvider = myQrPayloadProvider,
                onRefreshDiscovery = onRefreshDiscovery,
                onConnectWifiPeer = onConnectWifiPeer,
                onConnectManualWifi = onConnectManualWifi,
                onConnectBtPeer = onConnectBtPeer,
                onQrScanned = onQrScanned,
                onDisconnect = onDisconnect
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PairingContentBody(
    strings: AppStrings,
    p2pState: P2pUiState,
    wifiPeers: List<DiscoveredWifiPeer>,
    btPeers: List<DiscoveredBluetoothPeer>,
    myQrPayloadProvider: suspend () -> String,
    onRefreshDiscovery: () -> Unit,
    onConnectWifiPeer: (DiscoveredWifiPeer) -> Unit,
    onConnectManualWifi: (String, Int) -> Unit,
    onConnectBtPeer: (DiscoveredBluetoothPeer) -> Unit,
    onQrScanned: (String) -> Unit,
    onDisconnect: () -> Unit
) {
    val context = LocalContext.current
    var selectedTab by remember { mutableIntStateOf(0) }
    var manualIp by remember { mutableStateOf("") }
    var manualPort by remember { mutableStateOf("") }
    var qrPayload by remember { mutableStateOf("") }
    var showQrScanner by remember { mutableStateOf(false) }

    val btPermsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { onRefreshDiscovery() }

    val cameraPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) showQrScanner = true
    }

    LaunchedEffect(Unit) {
        qrPayload = myQrPayloadProvider()
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(strings.e2eeVerifiedBadge, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        IconButtonWithBadge(
            connected = p2pState.isConnected,
            onRefresh = onRefreshDiscovery
        )
    }
    Spacer(Modifier.height(8.dp))

    if (p2pState.isConnected) {
        Card(
            colors = CardDefaults.cardColors(containerColor = SoftSageOnline.copy(alpha = 0.16f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.CheckCircle, contentDescription = null, tint = SoftSageOnline)
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (p2pState.activeChannel == TransportChannel.WIFI_LAN) {
                            strings.connectedViaWifi
                        } else strings.connectedViaBt,
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = p2pState.connectedPeerLabel ?: "",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
                TextButton(onClick = onDisconnect) {
                    Text(strings.disconnectSessionBtn)
                }
            }
        }
        Spacer(Modifier.height(12.dp))
    }

    PrimaryTabRow(selectedTabIndex = selectedTab) {
        Tab(
            selected = selectedTab == 0,
            onClick = { selectedTab = 0 },
            text = { Text(strings.wifiLanTab) },
            icon = { Icon(Icons.Default.Wifi, contentDescription = null) }
        )
        Tab(
            selected = selectedTab == 1,
            onClick = {
                selectedTab = 1
                val perms = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    arrayOf(
                        Manifest.permission.BLUETOOTH_CONNECT,
                        Manifest.permission.BLUETOOTH_SCAN,
                        Manifest.permission.BLUETOOTH_ADVERTISE
                    )
                } else {
                    arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION)
                }
                btPermsLauncher.launch(perms)
            },
            text = { Text(strings.bluetoothTab) },
            icon = { Icon(Icons.Default.Bluetooth, contentDescription = null) }
        )
        Tab(
            selected = selectedTab == 2,
            onClick = { selectedTab = 2 },
            text = { Text(strings.qrTab) },
            icon = { Icon(Icons.Default.QrCode2, contentDescription = null) }
        )
    }

    Spacer(Modifier.height(14.dp))

    when (selectedTab) {
        0 -> {
            if (!p2pState.localIp.isNullOrBlank()) {
                Text(
                    "IP: ${p2pState.localIp}:${p2pState.localPort}",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.height(8.dp))
            }
            if (wifiPeers.isEmpty()) {
                Text(
                    strings.noPeersFound,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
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
                            Icon(Icons.Default.Wifi, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(peer.serviceName, style = MaterialTheme.typography.titleMedium)
                                Text("${peer.host}:${peer.port}", style = MaterialTheme.typography.bodyMedium)
                            }
                            Text(strings.connectBtn, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            Text(strings.manualConnectTitle, style = MaterialTheme.typography.labelLarge)
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = manualIp,
                    onValueChange = { manualIp = it },
                    label = { Text(strings.ipAddressHint) },
                    singleLine = true,
                    modifier = Modifier.weight(2f)
                )
                OutlinedTextField(
                    value = manualPort,
                    onValueChange = { manualPort = it.filter(Char::isDigit) },
                    label = { Text(strings.portHint) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = {
                    val port = manualPort.toIntOrNull() ?: 0
                    if (manualIp.isNotBlank() && port > 0) onConnectManualWifi(manualIp, port)
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(strings.connectBtn)
            }
        }
        1 -> {
            if (btPeers.isEmpty()) {
                Text(
                    strings.noPeersFound,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                btPeers.forEach { peer ->
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                            .clickable { onConnectBtPeer(peer) }
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.Bluetooth, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(peer.name, style = MaterialTheme.typography.titleMedium)
                                Text(peer.address, style = MaterialTheme.typography.bodyMedium)
                            }
                            Text(strings.connectBtn, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
        }
        2 -> {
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
                    Text(strings.myQrTitle, style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(10.dp))
                    if (qrPayload.isNotBlank()) {
                        val qrBitmap = remember(qrPayload) { QrCodeUtils.generateQrBitmap(qrPayload, 440) }
                        Image(
                            bitmap = qrBitmap.asImageBitmap(),
                            contentDescription = strings.myQrTitle,
                            modifier = Modifier
                                .size(210.dp)
                                .clip(RoundedCornerShape(18.dp))
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    Button(
                        onClick = {
                            val granted = ContextCompat.checkSelfPermission(
                                context, Manifest.permission.CAMERA
                            ) == PackageManager.PERMISSION_GRANTED
                            if (granted) showQrScanner = true
                            else cameraPermLauncher.launch(Manifest.permission.CAMERA)
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.QrCodeScanner, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(strings.scanPartnerQrBtn)
                    }
                }
            }
        }
    }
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
private fun QrCameraScannerBox(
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
                    val provider = cameraProviderFuture.get()
                    val preview = Preview.Builder().build().also {
                        it.surfaceProvider = previewView.surfaceProvider
                    }
                    @Suppress("DEPRECATION")
                    val analysis = ImageAnalysis.Builder()
                        .setTargetResolution(Size(640, 480))
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                        .build()
                    analysis.setAnalyzer(executor) { imageProxy ->
                        if (!detected) {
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
        Spacer(Modifier.height(8.dp))
        TextButton(onClick = onCancel) { Text(cancelText) }
    }
}

internal fun calculateAgeFromEpochDay(birthdayEpochDay: Long?): Int? {
    if (birthdayEpochDay == null) return null
    val bday = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
        timeInMillis = birthdayEpochDay * 86_400_000L
    }
    val today = Calendar.getInstance()
    var age = today.get(Calendar.YEAR) - bday.get(Calendar.YEAR)
    val todayMonth = today.get(Calendar.MONTH)
    val bdayMonth = bday.get(Calendar.MONTH)
    if (todayMonth < bdayMonth ||
        (todayMonth == bdayMonth && today.get(Calendar.DAY_OF_MONTH) < bday.get(Calendar.DAY_OF_MONTH))
    ) {
        age--
    }
    return age.takeIf { it in 0..120 }
}
