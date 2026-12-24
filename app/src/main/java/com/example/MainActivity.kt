package com.example

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Bundle
import android.provider.CalendarContract
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import android.content.res.Configuration
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.core.audio.AppSoundEffect
import com.example.core.audio.LocalSoundEffects
import com.example.core.p2p.VoiceCallStatus
import com.example.core.service.BaynanaBackgroundService
import com.example.core.service.BaynanaNotificationHelper
import com.example.core.time.EpochDayUtils
import com.example.data.db.CalendarItemEntity
import com.example.data.prefs.LanguageMode
import com.example.data.prefs.formatNameWithNickname
import com.example.ui.BaynanaViewModel
import com.example.ui.components.CircularCancelButton
import com.example.ui.components.CircularConfirmButton
import com.example.ui.components.FullscreenOverlayHost
import com.example.ui.components.LocalFullscreenOverlayHost
import com.example.ui.components.LocalSetFullscreenOverlay
import com.example.ui.i18n.AppStrings
import com.example.ui.i18n.EgyptianArabicStrings
import com.example.ui.i18n.EnglishStrings
import com.example.ui.screens.AppLockScreen
import com.example.ui.screens.BaynanaIntroVideoSplash
import com.example.ui.screens.CalendarScreen
import com.example.ui.screens.CallLogScreen
import com.example.ui.screens.ChatFavoritesScreen
import com.example.ui.screens.ChatScreen
import com.example.ui.screens.HeartCurtainTransitionOverlay
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.LoveLettersScreen
import com.example.ui.screens.MemoriesAndNotesScreen
import com.example.ui.screens.NotificationsScreen
import com.example.ui.screens.OnboardingChoiceScreen
import com.example.ui.screens.OnboardingWalkthroughScreen
import com.example.ui.screens.PairingBottomSheet
import com.example.ui.screens.PairingFullScreen
import com.example.ui.screens.PairingSuccessHeartsScreen
import com.example.ui.screens.ProfileAndSettingsScreen
import com.example.ui.screens.ProfileSetupScreen
import com.example.ui.screens.SasVerificationDialog
import com.example.ui.screens.UnpairChoiceFullScreen
import com.example.ui.screens.VoiceCallOverlay
import com.example.ui.screens.buildBaynanaLogoHeartPath
import com.example.ui.stickers.RomanticSticker
import com.example.ui.theme.AppThemeVariant
import com.example.ui.theme.BaynanaTheme
import com.example.ui.theme.HeartGlow
import com.example.ui.theme.LocalAppThemeVariant
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.PI
import kotlin.math.sin

private const val ROUTE_HOME = "home"
private const val ROUTE_CHAT = "chat"
private const val ROUTE_MEMORIES = "memories"
private const val ROUTE_CALENDAR = "calendar"
private const val ROUTE_PROFILE = "profile"
private const val ROUTE_LOVE_LETTERS = "love_letters"
private const val ROUTE_CALL_LOG = "call_log"
private const val ROUTE_FAVORITES = "favorites"
private const val ROUTE_NOTIFICATIONS = "notifications"
private const val ROUTE_UNPAIR_CHOICE = "unpair_choice"

private enum class SplashStage {
    LOGO,
    VIDEO,
    DONE
}

private enum class OnboardingStep {
    WALKTHROUGH,
    CHOICE,
    PROFILE_SETUP
}

private data class NavTab(
    val route: String,
    val label: String,
    val icon: ImageVector,
    val testTag: String
)

private data class SkyHeartParticle(
    val xFraction: Float,
    val emoji: String,
    val sizeSp: Float,
    val speedMult: Float,
    val delayFraction: Float,
    val swayAmplitude: Float,
    val phaseOffset: Float
)

class MainActivity : FragmentActivity() {
    private var intentRouteState by mutableStateOf<String?>(null)
    private var intentIncomingCallState by mutableStateOf(false)
    private var isShowcaseWindowActive: Boolean = false
    private val activityVm: BaynanaViewModel by lazy {
        ViewModelProvider(this)[BaynanaViewModel::class.java]
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        applyImmersiveStatusBar(isShowcaseWindowActive)
        handleLaunchIntent(intent)
        setContent {
            BaynanaRootApp(
                vm = activityVm,
                pendingOpenRoute = intentRouteState,
                pendingIncomingCall = intentIncomingCallState,
                onConsumeOpenRoute = {
                    intentRouteState = null
                    intentIncomingCallState = false
                },
                onShowcaseModeChanged = { active ->
                    isShowcaseWindowActive = active
                }
            )
        }
    }

    override fun onResume() {
        super.onResume()
        applyImmersiveStatusBar(isShowcaseWindowActive)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            applyImmersiveStatusBar(isShowcaseWindowActive)
        }
    }

    private fun applyImmersiveStatusBar(fullscreen: Boolean = false) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                } else {
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                }
            }
        }
        WindowCompat.setDecorFitsSystemWindows(window, false)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isStatusBarContrastEnforced = false
            window.isNavigationBarContrastEnforced = false
        }
        @Suppress("DEPRECATION")
        if (Build.VERSION.SDK_INT < 35) {
            window.statusBarColor = android.graphics.Color.TRANSPARENT
            window.navigationBarColor = android.graphics.Color.TRANSPARENT
        }
        val ctrl = WindowCompat.getInsetsController(window, window.decorView)
        ctrl.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (fullscreen) {
            ctrl.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            ctrl.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if ((keyCode == KeyEvent.KEYCODE_VOLUME_DOWN || keyCode == KeyEvent.KEYCODE_VOLUME_UP) &&
            activityVm.p2pState.value.callStatus == VoiceCallStatus.INCOMING_RINGING
        ) {
            activityVm.p2p.voiceCallEngine.muteIncomingRingtone()
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleLaunchIntent(intent)
    }

    private fun handleLaunchIntent(intent: Intent?) {
        if (intent == null) return
        val route = intent.getStringExtra(BaynanaNotificationHelper.EXTRA_OPEN_ROUTE)
        val incoming = intent.getBooleanExtra(BaynanaNotificationHelper.EXTRA_INCOMING_CALL, false)
        if (!route.isNullOrBlank()) {
            intentRouteState = route
        }
        if (incoming) {
            intentIncomingCallState = true
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BaynanaRootApp(
    vm: BaynanaViewModel = viewModel(),
    pendingOpenRoute: String? = null,
    pendingIncomingCall: Boolean = false,
    onConsumeOpenRoute: () -> Unit = {},
    onShowcaseModeChanged: (Boolean) -> Unit = {}
) {
    val context = LocalContext.current
    val settings by vm.settings.collectAsStateWithLifecycle()
    val messages by vm.messages.collectAsStateWithLifecycle()
    val callLogs by vm.callLogs.collectAsStateWithLifecycle()
    val partnerTyping by vm.partnerTyping.collectAsStateWithLifecycle()
    val favoriteMedia by vm.favoriteMediaMessages.collectAsStateWithLifecycle()
    val loveLetters by vm.loveLetters.collectAsStateWithLifecycle()
    val memories by vm.memories.collectAsStateWithLifecycle()
    val albums by vm.albums.collectAsStateWithLifecycle()
    val notes by vm.notes.collectAsStateWithLifecycle()
    val calendarItems by vm.calendarItems.collectAsStateWithLifecycle()
    val notifications by vm.notifications.collectAsStateWithLifecycle()
    val unreadChatCount by vm.unreadChatCount.collectAsStateWithLifecycle()
    val p2pState by vm.p2pState.collectAsStateWithLifecycle()
    val wifiPeers by vm.wifiPeers.collectAsStateWithLifecycle()
    val partnerDisconnectPrompt by vm.p2p.partnerDisconnectPrompt.collectAsStateWithLifecycle()
    val isLocked by vm.isLocked.collectAsStateWithLifecycle()
    val isRecordingAudio by vm.isRecordingAudio.collectAsStateWithLifecycle()
    val statusBanner by vm.statusBanner.collectAsStateWithLifecycle()
    val isMuted by vm.p2p.voiceCallEngine.isMuted.collectAsStateWithLifecycle()
    val isSpeakerOn by vm.p2p.voiceCallEngine.isSpeakerOn.collectAsStateWithLifecycle()
    val remoteVideoFrame by vm.remoteVideoFrame.collectAsStateWithLifecycle()
    val webServerRunning by vm.webServerRunning.collectAsStateWithLifecycle()
    val webServerPort by vm.webServerPort.collectAsStateWithLifecycle()
    val pendingWebApproval by vm.pendingWebApproval.collectAsStateWithLifecycle()
    val activeWebChallenge by vm.activeWebChallenge.collectAsStateWithLifecycle()
    val webSessionCount by vm.webSessionCount.collectAsStateWithLifecycle()
    val myPublicKeyBase64 by vm.myPublicKeyBase64.collectAsStateWithLifecycle()

    val (webWifiUrl, webZeroTierUrl) = remember(webServerRunning, webServerPort, p2pState.localIp, p2pState.zeroTierIp) {
        vm.getWebAccessUrls()
    }

    val isArabic = when (settings.languageMode) {
        LanguageMode.AR_EG -> true
        LanguageMode.EN -> false
        LanguageMode.AUTO -> Locale.getDefault().language.equals("ar", ignoreCase = true)
    }
    val strings: AppStrings = if (isArabic) EgyptianArabicStrings else EnglishStrings
    val layoutDirection = if (isArabic) LayoutDirection.Rtl else LayoutDirection.Ltr

    val snackbarHostState = remember { SnackbarHostState() }
    val lifecycleOwner = LocalLifecycleOwner.current
    var splashStage by remember { mutableStateOf(SplashStage.LOGO) }
    var introHeartCurtainDirection by remember { mutableStateOf<String?>(null) }
    var pairingHeartCurtainDirection by remember { mutableStateOf<String?>(null) }
    val showSplash = splashStage != SplashStage.DONE
    LaunchedEffect(splashStage) {
        if (splashStage == SplashStage.LOGO) {
            delay(800L)
            splashStage = SplashStage.VIDEO
        }
    }
    var onboardingStep by remember { mutableStateOf(OnboardingStep.WALKTHROUGH) }
    var showInitialPairingFlow by remember { mutableStateOf(false) }
    var showPairingSuccessScreen by remember { mutableStateOf(false) }
    var showPairingSheet by remember { mutableStateOf(false) }
    var showExitConfirmDialog by remember { mutableStateOf(false) }
    var wasInPairingUi by remember { mutableStateOf(false) }
    var activeHeartBurstId by remember { mutableLongStateOf(0L) }
    var queuedHeartBurstId by remember { mutableLongStateOf(0L) }
    var homeOneShotBurstSeq by remember { mutableLongStateOf(0L) }
    var activeMainRoute by remember { mutableStateOf(ROUTE_HOME) }
    var isActivityResumed by remember {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
    }
    var isHomeShowcaseMode by remember { mutableStateOf(false) }
    var fullscreenOverlayCount by remember { mutableIntStateOf(0) }
    val fullscreenOverlayHost = remember { FullscreenOverlayHost() }
    var openEditProfileTrigger by remember { mutableIntStateOf(0) }

    val mustPairNow = showInitialPairingFlow ||
        (settings.onboardingCompleted && !settings.isPaired && !p2pState.isVerifiedSession && !showPairingSuccessScreen)

    val isMainAppContentVisible = !showSplash &&
        introHeartCurtainDirection == null &&
        pairingHeartCurtainDirection == null &&
        settings.onboardingCompleted &&
        !isLocked &&
        !showPairingSuccessScreen &&
        !mustPairNow
    val canReleaseHeartBurst = isMainAppContentVisible && isActivityResumed
    val latestCanReleaseHeartBurst by rememberUpdatedState(canReleaseHeartBurst)
    val latestPendingHeartPulse by rememberUpdatedState(settings.pendingHeartPulseForHome)

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    isActivityResumed = true
                    vm.setAppForeground(true)
                }
                Lifecycle.Event.ON_PAUSE -> {
                    isActivityResumed = false
                }
                Lifecycle.Event.ON_STOP -> {
                    isActivityResumed = false
                    vm.setAppForeground(false)
                }
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val isCallActivityActive by CallActivity.isActivityActive.collectAsStateWithLifecycle()
    val isCallActiveOrRinging = p2pState.callStatus == VoiceCallStatus.INCOMING_RINGING ||
        p2pState.callStatus == VoiceCallStatus.OUTGOING_RINGING ||
        p2pState.callStatus == VoiceCallStatus.ACTIVE

    LaunchedEffect(isCallActiveOrRinging) {
        val act = context as? android.app.Activity ?: return@LaunchedEffect
        if (isCallActiveOrRinging) {
            act.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            act.window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    val allowAppMusicPlayback = isActivityResumed && !showSplash && !isCallActiveOrRinging && !isCallActivityActive
    LaunchedEffect(settings.appMusicEnabled, settings.appMusicTrack, allowAppMusicPlayback) {
        vm.updateAppMusicPlayback(
            enabled = settings.appMusicEnabled,
            trackId = settings.appMusicTrack,
            allowPlayback = allowAppMusicPlayback
        )
    }

    val isPairingUiVisible = !showSplash && settings.onboardingCompleted && !isLocked && (mustPairNow || showPairingSheet)
    LaunchedEffect(isPairingUiVisible) {
        vm.p2p.setPairingUiActive(isPairingUiVisible)
    }

    LaunchedEffect(mustPairNow, showPairingSheet) {
        if (mustPairNow || showPairingSheet) {
            wasInPairingUi = true
        }
    }

    LaunchedEffect(Unit) {
        vm.p2p.pairingSuccessEvents.collect {
            if (wasInPairingUi || mustPairNow || showPairingSheet || !settings.isPaired) {
                showPairingSuccessScreen = true
                showInitialPairingFlow = false
                showPairingSheet = false
                wasInPairingUi = false
            }
        }
    }

    LaunchedEffect(p2pState.isVerifiedSession) {
        if (p2pState.isVerifiedSession && (wasInPairingUi || mustPairNow || showPairingSheet)) {
            showPairingSuccessScreen = true
            showInitialPairingFlow = false
            showPairingSheet = false
            wasInPairingUi = false
        }
    }

    LaunchedEffect(isMainAppContentVisible) {
        if (!isMainAppContentVisible) {
            activeHeartBurstId = 0L
        }
    }

    LaunchedEffect(Unit) {
        vm.p2p.heartBurstEvents.collect { ts ->
            val uniqueBurstId = maxOf(System.currentTimeMillis(), maxOf(activeHeartBurstId, queuedHeartBurstId) + 1L)
                .coerceAtLeast(ts)
            if (latestCanReleaseHeartBurst) {
                activeHeartBurstId = uniqueBurstId
                homeOneShotBurstSeq++
                if (latestPendingHeartPulse) {
                    vm.clearPendingHeartPulseForHome()
                }
            } else {
                queuedHeartBurstId = uniqueBurstId
            }
        }
    }

    LaunchedEffect(canReleaseHeartBurst, queuedHeartBurstId) {
        if (canReleaseHeartBurst && queuedHeartBurstId > 0L) {
            val nextBurstId = maxOf(System.currentTimeMillis(), maxOf(activeHeartBurstId, queuedHeartBurstId) + 1L)
            delay(120L)
            activeHeartBurstId = nextBurstId
            homeOneShotBurstSeq++
            if (latestPendingHeartPulse) {
                vm.clearPendingHeartPulseForHome()
            }
            queuedHeartBurstId = 0L
        }
    }

    LaunchedEffect(Unit) {
        vm.p2p.callOfflineEvents.collect {
            snackbarHostState.showSnackbar(strings.partnerNotConnectedCallMsg)
        }
    }

    LaunchedEffect(Unit) {
        vm.p2p.callEndedEvents.collect {
            snackbarHostState.showSnackbar(strings.callEndedMsg)
        }
    }

    LaunchedEffect(statusBanner) {
        val msg = statusBanner
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            vm.clearBanner()
        }
    }

    // Request notification permission once on Android 13+ after onboarding
    val notifPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }
    LaunchedEffect(settings.onboardingCompleted) {
        if (settings.onboardingCompleted) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val granted = ContextCompat.checkSelfPermission(
                    context, Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
                if (!granted) {
                    notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }
        }
    }

    val callAudioPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) vm.p2p.startVoiceCallOffer(withVideo = false)
    }

    val videoCallPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val micOk = grants[Manifest.permission.RECORD_AUDIO] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        val camOk = grants[Manifest.permission.CAMERA] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        if (micOk) vm.p2p.startVoiceCallOffer(withVideo = camOk)
    }

    val answerCallMultiPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val micOk = grants[Manifest.permission.RECORD_AUDIO] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        val camOk = grants[Manifest.permission.CAMERA] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        if (micOk) {
            vm.p2p.acceptIncomingCall(enableVideo = p2pState.isVideoCall && camOk)
        }
    }

    val upgradeCallCameraLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) vm.p2p.toggleCallVideo()
    }

    val triggerVoiceCall = {
        val granted = ContextCompat.checkSelfPermission(
            context, Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            vm.p2p.startVoiceCallOffer(withVideo = false)
        } else {
            callAudioPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    val triggerVideoCall = {
        val micOk = ContextCompat.checkSelfPermission(
            context, Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        val camOk = ContextCompat.checkSelfPermission(
            context, Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
        if (micOk && camOk) {
            vm.p2p.startVoiceCallOffer(withVideo = true)
        } else {
            videoCallPermLauncher.launch(
                arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.CAMERA)
            )
        }
    }

    val answerVoiceCall = {
        val needCam = p2pState.isVideoCall
        val micOk = ContextCompat.checkSelfPermission(
            context, Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        val camOk = !needCam || ContextCompat.checkSelfPermission(
            context, Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
        if (micOk && camOk) {
            vm.p2p.acceptIncomingCall(enableVideo = needCam)
        } else {
            val perms = if (needCam) {
                arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.CAMERA)
            } else {
                arrayOf(Manifest.permission.RECORD_AUDIO)
            }
            answerCallMultiPermLauncher.launch(perms)
        }
    }

    val handleToggleCallVideo = {
        if (p2pState.isLocalVideoEnabled) {
            vm.p2p.toggleCallVideo()
        } else {
            val camOk = ContextCompat.checkSelfPermission(
                context, Manifest.permission.CAMERA
            ) == PackageManager.PERMISSION_GRANTED
            if (camOk) {
                vm.p2p.toggleCallVideo()
            } else {
                upgradeCallCameraLauncher.launch(Manifest.permission.CAMERA)
            }
        }
    }

    val screenShareLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { res ->
        val dataIntent = res.data
        if (res.resultCode == Activity.RESULT_OK && dataIntent != null) {
            vm.p2p.setScreenSharingActive(true)
            BaynanaBackgroundService.startScreenShare(context, res.resultCode, dataIntent)
        }
    }

    val triggerScreenShare = {
        val mpm = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as? MediaProjectionManager
        if (mpm != null) {
            screenShareLauncher.launch(mpm.createScreenCaptureIntent())
        }
    }

    LaunchedEffect(p2pState.callStatus) {
        if (p2pState.callStatus == VoiceCallStatus.IDLE) {
            if (BaynanaBackgroundService.isScreenSharingActive || p2pState.isScreenSharing) {
                BaynanaBackgroundService.stopScreenShare(context)
                vm.p2p.setScreenSharingActive(false)
            }
        }
    }

    val isAnyHeartCurtainActive = introHeartCurtainDirection != null || pairingHeartCurtainDirection != null
    val isAnyFullscreenOverlay = showSplash || isHomeShowcaseMode || isAnyHeartCurtainActive ||
        fullscreenOverlayCount > 0 || fullscreenOverlayHost.entries.isNotEmpty()

    val baseConfig = LocalConfiguration.current
    val latinLocale = remember(isArabic) { EpochDayUtils.latinDigitsLocale(isArabic) }
    LaunchedEffect(latinLocale) {
        Locale.setDefault(Locale.Category.FORMAT, latinLocale)
    }
    val latinConfig = remember(baseConfig, latinLocale) {
        Configuration(baseConfig).apply { setLocale(latinLocale) }
    }

    CompositionLocalProvider(
        LocalConfiguration provides latinConfig,
        LocalLayoutDirection provides layoutDirection,
        LocalSoundEffects provides vm::playSound,
        LocalFullscreenOverlayHost provides fullscreenOverlayHost,
        LocalSetFullscreenOverlay provides { active ->
            fullscreenOverlayCount = (fullscreenOverlayCount + if (active) 1 else -1).coerceAtLeast(0)
        }
    ) {
        BaynanaTheme(themeMode = settings.themeMode, isArabic = isArabic) {
            val hostView = LocalView.current
            val activeThemeVariant = LocalAppThemeVariant.current
            val isLightVariant = activeThemeVariant == AppThemeVariant.LIGHT ||
                activeThemeVariant == AppThemeVariant.ROMANTIC_DAY
            val lightStatusIcons = !showSplash && isLightVariant
            if (!hostView.isInEditMode) {
                SideEffect {
                    val isFullscreen = isAnyFullscreenOverlay
                    onShowcaseModeChanged(isFullscreen)
                    val win = (hostView.context as? Activity)?.window ?: return@SideEffect
                    val ctrl = WindowCompat.getInsetsController(win, hostView)
                    ctrl.systemBarsBehavior =
                        WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                    if (isFullscreen) {
                        ctrl.hide(WindowInsetsCompat.Type.systemBars())
                    } else {
                        ctrl.show(WindowInsetsCompat.Type.systemBars())
                    }
                    ctrl.isAppearanceLightStatusBars = lightStatusIcons
                    ctrl.isAppearanceLightNavigationBars = isLightVariant
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
            ) {
                when {
                    splashStage == SplashStage.LOGO -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(MaterialTheme.colorScheme.background),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(14.dp)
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
                                Text(
                                    text = strings.appName,
                                    style = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                    splashStage == SplashStage.VIDEO -> {
                        BaynanaIntroVideoSplash(
                            restoreSystemBarsOnDispose = false,
                            onFinished = {
                                if (introHeartCurtainDirection == null && splashStage == SplashStage.VIDEO) {
                                    introHeartCurtainDirection = "INTRO_TO_HOME"
                                }
                            }
                        )
                    }
                    !settings.onboardingCompleted -> {
                        val onboardingForwardState = remember { mutableStateOf(true) }
                        AnimatedContent(
                            targetState = onboardingStep,
                            transitionSpec = {
                                val forward = onboardingForwardState.value
                                val enter = slideInHorizontally(tween(260, easing = FastOutSlowInEasing)) { w ->
                                    if (forward) -w else w
                                } + fadeIn(tween(180))
                                val exit = slideOutHorizontally(tween(260, easing = FastOutSlowInEasing)) { w ->
                                    if (forward) w else -w
                                } + fadeOut(tween(180))
                                enter togetherWith exit
                            },
                            label = "onboarding_step_transition"
                        ) { step ->
                            when (step) {
                                OnboardingStep.WALKTHROUGH -> {
                                    OnboardingWalkthroughScreen(
                                        strings = strings,
                                        isArabic = isArabic,
                                        themeMode = settings.themeMode,
                                        languageMode = settings.languageMode,
                                        onSelectThemeMode = vm::setThemeMode,
                                        onSelectLanguageMode = vm::setLanguageMode,
                                        onContinueToProfileSetup = {
                                            onboardingForwardState.value = true
                                            onboardingStep = OnboardingStep.CHOICE
                                        }
                                    )
                                }
                                OnboardingStep.CHOICE -> {
                                    BackHandler {
                                        onboardingForwardState.value = false
                                        onboardingStep = OnboardingStep.WALKTHROUGH
                                    }
                                    OnboardingChoiceScreen(
                                        strings = strings,
                                        isArabic = isArabic,
                                        onChooseProfileSetup = {
                                            onboardingForwardState.value = true
                                            onboardingStep = OnboardingStep.PROFILE_SETUP
                                        },
                                        onImportBackup = { uri, pass, onResult ->
                                            vm.restoreEncryptedBackup(
                                                uri = uri,
                                                password = pass,
                                                donePrefix = if (isArabic) "اترجعت البيانات:" else "Restored items:",
                                                errMsg = if (isArabic) "كلمة السر أو الملف مش صح" else "Invalid password or backup file",
                                                markOnboarded = true,
                                                onResult = onResult
                                            )
                                        },
                                        onImportSuccessNavigateToPairing = {
                                            showInitialPairingFlow = true
                                        }
                                    )
                                }
                                OnboardingStep.PROFILE_SETUP -> {
                                    BackHandler {
                                        onboardingForwardState.value = false
                                        onboardingStep = OnboardingStep.CHOICE
                                    }
                                    ProfileSetupScreen(
                                        strings = strings,
                                        isArabic = isArabic,
                                        onDone = { myName, gender, age, birthdayEpochDay, governorate, city, avatarUri ->
                                            vm.completeProfileSetup(
                                                myName = myName,
                                                gender = gender,
                                                age = age,
                                                birthdayEpochDay = birthdayEpochDay,
                                                governorate = governorate,
                                                city = city,
                                                avatarUri = avatarUri
                                            )
                                            showInitialPairingFlow = true
                                        }
                                    )
                                }
                            }
                        }
                    }
                    isLocked && (settings.pinLockEnabled || settings.biometricLockEnabled) -> {
                        AppLockScreen(
                            strings = strings,
                            pinEnabled = settings.pinLockEnabled,
                            biometricEnabled = settings.biometricLockEnabled,
                            pinLockoutRemainingMsProvider = vm::getPinLockoutRemainingMs,
                            onVerifyPin = vm::unlockWithPin,
                            onBiometricSuccess = vm::unlockAppWithBiometric
                        )
                    }
                    showPairingSuccessScreen -> {
                        BackHandler {}
                        PairingSuccessHeartsScreen(
                            strings = strings,
                            myName = formatNameWithNickname(
                                settings.myDisplayName,
                                settings.myNickname,
                                if (isArabic) "أنا" else "Me"
                            ),
                            myAvatarPath = settings.myAvatarPath,
                            partnerName = settings.partnerCustomNickname.ifBlank {
                                formatNameWithNickname(
                                    settings.partnerName,
                                    settings.partnerNickname,
                                    p2pState.connectedPeerLabel ?: ""
                                )
                            },
                            partnerAvatarPath = settings.partnerAvatarPath,
                            onFinished = {
                                if (pairingHeartCurtainDirection == null) {
                                    pairingHeartCurtainDirection = "PAIRING_TO_HOME"
                                }
                            }
                        )
                    }
                    mustPairNow -> {
                        BackHandler {}
                        PairingFullScreen(
                            strings = strings,
                            p2pState = p2pState,
                            wifiPeers = wifiPeers,
                            isPaired = settings.isPaired,
                            myQrPayloadProvider = { vm.p2p.buildMyQrPayloadJson() },
                            shareableCodeProvider = { vm.p2p.buildShareablePairingCode() },
                            onRefreshDiscovery = vm.p2p::refreshDiscovery,
                            onConnectWifiPeer = { peer -> vm.p2p.connectWifiPeer(peer) },
                            onConnectManualWifi = { host, port -> vm.p2p.connectWifiManual(host, port) },
                            onQrScanned = { raw -> vm.p2p.connectUsingPairingCode(raw) },
                            onConnectByCode = { code -> vm.p2p.connectUsingPairingCode(code) },
                            onDisconnect = vm.p2p::disconnectTransportOnly,
                            onUnpairPartner = vm.p2p::unpairKeepLocalData
                        )
                    }
                    else -> {
                        val navController = rememberNavController()
                        val navBackStackEntry by navController.currentBackStackEntryAsState()
                        val currentRoute = navBackStackEntry?.destination?.route ?: ROUTE_HOME
                        val navForwardState = remember { mutableStateOf(true) }
                        val fullScreenSubRoutes = remember {
                            setOf(
                                ROUTE_LOVE_LETTERS,
                                ROUTE_CALL_LOG,
                                ROUTE_FAVORITES,
                                ROUTE_NOTIFICATIONS,
                                ROUTE_UNPAIR_CHOICE
                            )
                        }
                        val subRouteStack = remember { mutableStateListOf<String>() }
                        val currentSubRoute = subRouteStack.lastOrNull()
                        val effectiveRoute = currentSubRoute ?: currentRoute

                        LaunchedEffect(effectiveRoute) {
                            activeMainRoute = effectiveRoute
                            if (effectiveRoute != ROUTE_HOME) {
                                isHomeShowcaseMode = false
                            }
                        }

                        LaunchedEffect(effectiveRoute, isLocked, settings.onboardingCompleted) {
                            val chatVisible = settings.onboardingCompleted && !isLocked && effectiveRoute == ROUTE_CHAT
                            vm.onChatScreenVisibleChanged(chatVisible)
                        }

                        val tabs = remember(strings) {
                            listOf(
                                NavTab(ROUTE_HOME, strings.navHome, Icons.Default.Home, "nav_home"),
                                NavTab(ROUTE_MEMORIES, strings.navMemories, Icons.Default.PhotoLibrary, "nav_memories"),
                                NavTab(ROUTE_CHAT, strings.navChat, Icons.AutoMirrored.Filled.Chat, "nav_chat"),
                                NavTab(ROUTE_CALENDAR, strings.navCalendar, Icons.Default.CalendarMonth, "nav_calendar"),
                                NavTab(ROUTE_PROFILE, strings.navProfile, Icons.Default.Person, "nav_profile")
                            )
                        }

                        val navigateToTab: (String) -> Unit = { route ->
                            if (subRouteStack.isNotEmpty()) {
                                subRouteStack.clear()
                            }
                            if (currentRoute != route) {
                                navForwardState.value = (route != ROUTE_HOME)
                                vm.playSound(AppSoundEffect.TAB_SWITCH)
                                navController.navigate(route) {
                                    popUpTo(navController.graph.findStartDestination().id) {
                                        saveState = true
                                    }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            }
                        }

                        val navigateForward: (String) -> Unit = { route ->
                            navForwardState.value = true
                            if (route in fullScreenSubRoutes) {
                                if (subRouteStack.lastOrNull() != route) {
                                    subRouteStack.add(route)
                                }
                            } else {
                                navController.navigate(route)
                            }
                        }

                        val popBackNav: () -> Unit = {
                            navForwardState.value = false
                            if (subRouteStack.isNotEmpty()) {
                                subRouteStack.removeAt(subRouteStack.lastIndex)
                            } else {
                                navController.popBackStack()
                            }
                        }

                        LaunchedEffect(pendingOpenRoute, pendingIncomingCall) {
                            val reqRoute = pendingOpenRoute ?: if (pendingIncomingCall) ROUTE_HOME else null
                            if (!reqRoute.isNullOrBlank()) {
                                when (reqRoute.lowercase(Locale.US)) {
                                    "love_letters", "letter" -> navigateForward(ROUTE_LOVE_LETTERS)
                                    "notifications" -> navigateForward(ROUTE_NOTIFICATIONS)
                                    "chat" -> navigateToTab(ROUTE_CHAT)
                                    "memories", "notes" -> navigateToTab(ROUTE_MEMORIES)
                                    "calendar" -> navigateToTab(ROUTE_CALENDAR)
                                    "profile" -> navigateToTab(ROUTE_PROFILE)
                                    else -> navigateToTab(ROUTE_HOME)
                                }
                                onConsumeOpenRoute()
                            }
                        }

                        BackHandler(
                            enabled = currentSubRoute == null &&
                                currentRoute != ROUTE_HOME &&
                                !showPairingSheet &&
                                !partnerDisconnectPrompt
                        ) {
                            navForwardState.value = false
                            if (!navController.popBackStack(ROUTE_HOME, inclusive = false)) {
                                navController.navigate(ROUTE_HOME) {
                                    popUpTo(navController.graph.findStartDestination().id) {
                                        saveState = true
                                    }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            }
                            vm.playSound(AppSoundEffect.TAB_SWITCH)
                        }

                        BackHandler(
                            enabled = currentSubRoute == null &&
                                currentRoute == ROUTE_HOME &&
                                !isHomeShowcaseMode &&
                                !showPairingSheet &&
                                !showExitConfirmDialog &&
                                !partnerDisconnectPrompt
                        ) {
                            showExitConfirmDialog = true
                        }

                        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                            val useRail = maxWidth >= 600.dp
                            val imeVisible = WindowInsets.isImeVisible
                            val showNavChrome = true

                            Scaffold(
                                contentWindowInsets = WindowInsets.navigationBars,
                                snackbarHost = { SnackbarHost(snackbarHostState) },
                                bottomBar = {
                                    if (!useRail && showNavChrome && !isAnyFullscreenOverlay && !(currentSubRoute == null && currentRoute == ROUTE_CHAT && imeVisible)) {
                                        NavigationBar {
                                            tabs.forEach { tab ->
                                                if (tab.route == ROUTE_CHAT) {
                                                    HeartChatNavBarItem(
                                                        label = tab.label,
                                                        selected = currentRoute == tab.route,
                                                        unreadCount = unreadChatCount,
                                                        onClick = { navigateToTab(tab.route) },
                                                        modifier = Modifier
                                                            .weight(1f)
                                                            .testTag(tab.testTag)
                                                    )
                                                } else {
                                                    HeartTabNavBarItem(
                                                        label = tab.label,
                                                        icon = tab.icon,
                                                        selected = currentRoute == tab.route,
                                                        onClick = { navigateToTab(tab.route) },
                                                        modifier = Modifier
                                                            .weight(1f)
                                                            .testTag(tab.testTag)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            ) { innerPadding ->
                                val contentModifier = when {
                                    currentRoute == ROUTE_HOME -> {
                                        Modifier
                                            .fillMaxSize()
                                            .padding(
                                                PaddingValues(
                                                    start = innerPadding.calculateStartPadding(layoutDirection),
                                                    end = innerPadding.calculateEndPadding(layoutDirection),
                                                    bottom = innerPadding.calculateBottomPadding()
                                                )
                                            )
                                    }
                                    currentRoute == ROUTE_CHAT -> {
                                        Modifier
                                            .fillMaxSize()
                                            .padding(innerPadding)
                                            .consumeWindowInsets(innerPadding)
                                            .imePadding()
                                    }
                                    else -> {
                                        Modifier
                                            .fillMaxSize()
                                            .padding(innerPadding)
                                    }
                                }
                                Box(modifier = Modifier.fillMaxSize()) {
                                    Row(
                                        modifier = contentModifier
                                    ) {
                                        if (useRail && showNavChrome) {
                                            NavigationRail {
                                                tabs.forEach { tab ->
                                                    if (tab.route == ROUTE_CHAT) {
                                                        HeartChatNavBarItem(
                                                            label = tab.label,
                                                            selected = currentRoute == tab.route,
                                                            unreadCount = unreadChatCount,
                                                            onClick = { navigateToTab(tab.route) },
                                                            modifier = Modifier
                                                                .padding(vertical = 6.dp)
                                                                .testTag(tab.testTag)
                                                        )
                                                    } else {
                                                        HeartTabNavBarItem(
                                                            label = tab.label,
                                                            icon = tab.icon,
                                                            selected = currentRoute == tab.route,
                                                            onClick = { navigateToTab(tab.route) },
                                                            modifier = Modifier
                                                                .padding(vertical = 4.dp)
                                                                .testTag(tab.testTag)
                                                        )
                                                    }
                                                }
                                            }
                                        }

                                        NavHost(
                                            navController = navController,
                                            startDestination = ROUTE_HOME,
                                            enterTransition = {
                                                val forward = navForwardState.value
                                                slideInHorizontally(
                                                    animationSpec = tween(250, easing = FastOutSlowInEasing),
                                                    initialOffsetX = { fullWidth -> if (forward) -fullWidth else fullWidth }
                                                ) + fadeIn(tween(180))
                                            },
                                            exitTransition = {
                                                val forward = navForwardState.value
                                                slideOutHorizontally(
                                                    animationSpec = tween(250, easing = FastOutSlowInEasing),
                                                    targetOffsetX = { fullWidth -> if (forward) fullWidth else -fullWidth }
                                                ) + fadeOut(tween(180))
                                            },
                                            popEnterTransition = {
                                                val forward = navForwardState.value
                                                slideInHorizontally(
                                                    animationSpec = tween(250, easing = FastOutSlowInEasing),
                                                    initialOffsetX = { fullWidth -> if (forward) -fullWidth else fullWidth }
                                                ) + fadeIn(tween(180))
                                            },
                                            popExitTransition = {
                                                val forward = navForwardState.value
                                                slideOutHorizontally(
                                                    animationSpec = tween(250, easing = FastOutSlowInEasing),
                                                    targetOffsetX = { fullWidth -> if (forward) fullWidth else -fullWidth }
                                                ) + fadeOut(tween(180))
                                            },
                                            modifier = Modifier.weight(1f)
                                        ) {
                                        composable(ROUTE_HOME) {
                                            val unreadLetters = loveLetters.count {
                                                it.senderId == "PARTNER" && !it.isOpened &&
                                                    it.deliverAt <= System.currentTimeMillis()
                                            }
                                            HomeScreen(
                                                strings = strings,
                                                isArabic = isArabic,
                                                settings = settings,
                                                p2pState = p2pState,
                                                calendarItems = calendarItems,
                                                notifications = notifications,
                                                unreadLettersCount = unreadLetters,
                                                isShowcaseMode = isHomeShowcaseMode,
                                                onSetShowcaseMode = { isHomeShowcaseMode = it },
                                                onSendHeartPulse = {
                                                    vm.sendHeartPulse()
                                                    activeHeartBurstId = maxOf(System.currentTimeMillis(), activeHeartBurstId + 1L)
                                                },
                                                onOpenLoveLetters = {
                                                    navigateForward(ROUTE_LOVE_LETTERS)
                                                },
                                                onStartVoiceCall = triggerVoiceCall,
                                                onStartVideoCall = triggerVideoCall,
                                                onOpenCallLog = { navigateForward(ROUTE_CALL_LOG) },
                                                onOpenCalendarTab = { navigateToTab(ROUTE_CALENDAR) },
                                                onPinSpecialDay = vm::pinSpecialDayToHome,
                                                onAddCoverPhotos = vm::addHomeCoverUris,
                                                onSaveEditedCover = vm::saveEditedHomeCover,
                                                onRemoveCoverPhoto = vm::removeHomeCover,
                                                onRemoveCoverPhotos = vm::removeHomeCovers,
                                                onSetCoverMode = vm::setHomeCoverMode,
                                                onSetFloatingHearts = vm::setFloatingHomeHearts,
                                                onClearPendingHeartPulse = vm::clearPendingHeartPulseForHome,
                                                canTriggerPendingHeartPulse = canReleaseHeartBurst && queuedHeartBurstId == 0L,
                                                externalHeartBurstSeq = homeOneShotBurstSeq,
                                                onPendingHeartPulseBurst = {
                                                    activeHeartBurstId = maxOf(System.currentTimeMillis(), activeHeartBurstId + 1L)
                                                },
                                                onResetCover = vm::resetHomeCover,
                                                onRequestOpenEditProfile = {
                                                    openEditProfileTrigger++
                                                    navigateToTab(ROUTE_PROFILE)
                                                },
                                                onClearNotifications = vm::clearNotifications,
                                                onMarkNotificationsRead = vm::markNotificationsRead,
                                                onOpenNotifications = {
                                                    navigateForward(ROUTE_NOTIFICATIONS)
                                                },
                                                onOpenNotification = { notif ->
                                                    when (notif.kind.lowercase(Locale.US)) {
                                                        "chat" -> navigateToTab(ROUTE_CHAT)
                                                        "letter" -> navigateForward(ROUTE_LOVE_LETTERS)
                                                        "memory", "note" -> navigateToTab(ROUTE_MEMORIES)
                                                        "calendar" -> navigateToTab(ROUTE_CALENDAR)
                                                        "profile", "system" -> navigateToTab(ROUTE_PROFILE)
                                                        else -> navigateToTab(ROUTE_CHAT)
                                                    }
                                                },
                                                onUnpairKeepLocalData = {
                                                    vm.p2p.unpairKeepLocalData()
                                                    showInitialPairingFlow = true
                                                },
                                                onUnpairAndWipeAllData = {
                                                    vm.disconnectAndWipeAllData {
                                                        onboardingStep = OnboardingStep.WALKTHROUGH
                                                        showInitialPairingFlow = false
                                                        showPairingSheet = false
                                                        showPairingSuccessScreen = false
                                                    }
                                                }
                                            )
                                        }

                                        composable(ROUTE_CHAT) {
                                            ChatScreen(
                                                strings = strings,
                                                isArabic = isArabic,
                                                settings = settings,
                                                p2pState = p2pState,
                                                messages = messages,
                                                favoriteMessages = favoriteMedia,
                                                partnerTyping = partnerTyping,
                                                isRecordingAudio = isRecordingAudio,
                                                voiceNoteRecorder = vm.voiceNoteRecorder,
                                                onSendText = { txt, replyId ->
                                                    vm.sendChatMessage(
                                                        msgType = "TEXT",
                                                        text = txt,
                                                        replyToId = replyId
                                                    )
                                                },
                                                onSendLoveYouToChat = vm::sendLoveYouLotsToChat,
                                                onSendSticker = { sticker ->
                                                    vm.sendChatMessage(
                                                        msgType = "STICKER",
                                                        text = sticker.emoji,
                                                        stickerId = sticker.id
                                                    )
                                                },
                                                onSendPhoto = vm::sendPhotoInChat,
                                                onSendVideo = vm::sendVideoInChat,
                                                onSendFile = vm::sendFileInChat,
                                                onCopyChatDraftMedia = vm::copyChatDraftMedia,
                                                onSendMediaBatch = vm::sendMediaBatchInChat,
                                                onDeleteBatchMediaItems = vm::deleteBatchMediaItems,
                                                onToggleVoiceRecord = vm::toggleVoiceRecording,
                                                onCancelVoiceRecord = vm::cancelVoiceRecording,
                                                onStartVoiceCall = triggerVoiceCall,
                                                onStartVideoCall = triggerVideoCall,
                                                onSaveGifSelfie = vm::saveGifSelfieBurst,
                                                onEditMessage = vm::editChatMessage,
                                                onRecallMessage = vm::recallMessageForBoth,
                                                onDeleteLocal = vm::deleteMessageLocally,
                                                onToggleFavorite = vm::toggleMessageFavorite,
                                                onSetMessagesFavorite = vm::setMessagesFavorite,
                                                onUpdateChatToggles = vm::setChatToggles,
                                                onToggleStickerPack = vm::toggleStickerPack,
                                                onTypingChanged = vm::sendTyping,
                                                onOpenFavoritesScreen = { navigateForward(ROUTE_FAVORITES) }
                                            )
                                        }

                                        composable(ROUTE_MEMORIES) {
                                            MemoriesAndNotesScreen(
                                                strings = strings,
                                                isArabic = isArabic,
                                                memories = memories,
                                                albums = albums,
                                                notes = notes,
                                                myDisplayName = formatNameWithNickname(
                                                    settings.myDisplayName,
                                                    settings.myNickname,
                                                    if (isArabic) "أنا" else "Me"
                                                ),
                                                partnerDisplayName = settings.partnerCustomNickname.ifBlank {
                                                    formatNameWithNickname(
                                                        settings.partnerName,
                                                        settings.partnerNickname,
                                                        if (isArabic) "شريكي" else "Partner"
                                                    )
                                                },
                                                onAddMemoryMedia = vm::addMemoryMedia,
                                                onAddMemoriesBatch = { uris, editedPathsByIndex, album, caption, epochDay ->
                                                    vm.addMemoriesBatch(
                                                        uris = uris,
                                                        editedPath = null,
                                                        albumName = album,
                                                        caption = caption,
                                                        storyEpochDay = epochDay,
                                                        editedPathsByIndex = editedPathsByIndex
                                                    )
                                                },
                                                onToggleMemoryFavorite = vm::toggleMemoryFavorite,
                                                onUpdateMemoryMeta = vm::updateMemoryMeta,
                                                onDeleteMemory = vm::deleteMemory,
                                                onDeleteMemories = vm::deleteMemories,
                                                onDownloadAllPhotos = {
                                                    vm.downloadAllMemories(
                                                        if (isArabic) "تم حفظ الصور والفيديوهات في المعرض:" else "Saved media to gallery:"
                                                    )
                                                },
                                                onSaveNote = vm::saveSharedNote,
                                                onToggleNoteFavorite = vm::toggleNoteFavorite,
                                                onDeleteNote = vm::deleteNote,
                                                onDeleteNotes = vm::deleteNotes,
                                                onCreateAlbum = vm::createCustomAlbum,
                                                onUpdateAlbum = vm::updateCustomAlbum,
                                                onDeleteAlbum = vm::deleteCustomAlbum,
                                                onDeleteAlbums = vm::deleteCustomAlbums,
                                                onAssignMemoriesToAlbum = vm::assignMemoriesToAlbum,
                                                onRemoveMemoriesFromAlbum = vm::removeMemoriesFromAlbum,
                                                onSetMemoriesFavorite = vm::setMemoriesFavorite,
                                                onUpdateMemoriesCaption = vm::updateMemoriesCaption
                                            )
                                        }

                                        composable(ROUTE_CALENDAR) {
                                            CalendarScreen(
                                                strings = strings,
                                                isArabic = isArabic,
                                                items = calendarItems,
                                                onSaveItem = vm::saveCalendarItem,
                                                onDeleteItem = vm::deleteCalendarItem,
                                                onExportToSystemCalendar = { item ->
                                                    exportItemToSystemCalendar(context, item)
                                                },
                                                holidayCountries = settings.holidayCountries,
                                                onToggleHolidayCountry = vm::toggleHolidayCountry,
                                                pairingAnchorMs = settings.lastPairedAt
                                            )
                                        }

                                        composable(ROUTE_PROFILE) {
                                            ProfileAndSettingsScreen(
                                                strings = strings,
                                                isArabic = isArabic,
                                                settings = settings,
                                                p2pState = p2pState,
                                                myPublicKeyBase64 = myPublicKeyBase64,
                                                partnerPublicKeyBase64 = vm.crypto.getSavedPartnerPublicKey(),
                                                openEditProfileTrigger = openEditProfileTrigger,
                                                onEditProfileTriggerConsumed = { openEditProfileTrigger = 0 },
                                                onSelectThemeMode = vm::setThemeMode,
                                                onSelectLanguageMode = vm::setLanguageMode,
                                                onSaveProfile = vm::updateProfileAndSync,
                                                onUpdateSecurityLocks = vm::updateSecurityLocks,
                                                onUpdateExtraSettings = vm::setExtraSettings,
                                                onUpdateAlertSettings = vm::setAlertSettings,
                                                onToggleSoundEffects = vm::setSoundEffectsEnabled,
                                                onToggleAppMusic = vm::setAppMusicEnabled,
                                                onSelectAppMusicTrack = vm::setAppMusicTrack,
                                                onToggleStickerSuggestions = { enabled ->
                                                    vm.setChatToggles(settings.walkieTalkieMode, enabled)
                                                },
                                                onSelectCustomRingtone = vm::setCustomRingtoneFromUri,
                                                onResetCustomRingtone = { vm.setCustomRingtoneFromUri(null) },
                                                onOpenUnpairScreen = { navigateForward(ROUTE_UNPAIR_CHOICE) },
                                                onExportEncryptedBackup = { uri, pass ->
                                                    vm.exportEncryptedBackup(
                                                        uri = uri,
                                                        password = pass,
                                                        doneMsg = if (isArabic) "اتحفظت النسخة المشفرة" else "Encrypted backup saved",
                                                        errMsg = if (isArabic) "مقدرناش نحفظ النسخة" else "Backup export failed"
                                                    )
                                                },
                                                onRestoreEncryptedBackup = { uri, pass ->
                                                    vm.restoreEncryptedBackup(
                                                        uri = uri,
                                                        password = pass,
                                                        donePrefix = if (isArabic) "اترجعت البيانات:" else "Restored items:",
                                                        errMsg = if (isArabic) "كلمة السر أو الملف مش صح" else "Invalid password or backup file"
                                                    )
                                                },
                                                onUnpairKeepLocalData = {
                                                    vm.p2p.unpairKeepLocalData()
                                                    showInitialPairingFlow = true
                                                },
                                                onUnpairAndWipeAllData = {
                                                    vm.disconnectAndWipeAllData {
                                                        onboardingStep = OnboardingStep.WALKTHROUGH
                                                        showInitialPairingFlow = false
                                                        showPairingSheet = false
                                                        showPairingSuccessScreen = false
                                                    }
                                                },
                                                onOpenPairing = { showPairingSheet = true },
                                                webServerRunning = webServerRunning,
                                                webServerPort = webServerPort,
                                                webSessionCount = webSessionCount,
                                                webWifiUrl = webWifiUrl,
                                                webZeroTierUrl = webZeroTierUrl,
                                                onToggleWebAccess = vm::setWebAccessEnabled,
                                                onScanBrowserQr = { raw ->
                                                    val ok = vm.authorizeWebViaQr(raw)
                                                    vm.showBanner(
                                                        if (ok) {
                                                            if (isArabic) "تم فتح التطبيق على المتصفح بنجاح" else "Browser authorized"
                                                        } else {
                                                            if (isArabic) "كود QR غير صالح أو منتهي" else "Invalid or expired QR"
                                                        }
                                                    )
                                                    ok
                                                },
                                                onRemoveTrustedBrowserDevice = vm::removeTrustedWebDevice,
                                                onRevokeWebSessions = vm::revokeWebSessions,
                                                initialPrivateRelayToken = remember(settings.privateRelayEnabled, settings.privateRelayUrl) {
                                                    vm.getPrivateRelayToken()
                                                },
                                                onSavePrivateRelay = vm::savePrivateRelaySettings,
                                                onTestPrivateRelay = vm::testPrivateRelayConnection,
                                                onShowBanner = vm::showBanner
                                            )
                                        }

                                        }
                                    }
                                }
                            }

                            // Full-screen sub-screens slide smoothly OVER Home + its bottom heart bar
                            // so the heart buttons remain intact on Home throughout the transition.
                            androidx.compose.animation.AnimatedContent(
                                targetState = currentSubRoute,
                                transitionSpec = {
                                    val entering = targetState != null
                                    val forward = navForwardState.value && entering
                                    val rtlSign = if (isArabic) -1 else 1
                                    if (targetState == null && initialState == null) {
                                        fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                                    } else if (entering) {
                                        (slideInHorizontally(
                                            animationSpec = tween(250, easing = FastOutSlowInEasing),
                                            initialOffsetX = { fullWidth -> (if (forward) 1 else -1) * rtlSign * fullWidth }
                                        ) + fadeIn(tween(180))) togetherWith fadeOut(tween(250))
                                    } else {
                                        fadeIn(tween(220)) togetherWith (slideOutHorizontally(
                                            animationSpec = tween(250, easing = FastOutSlowInEasing),
                                            targetOffsetX = { fullWidth -> rtlSign * fullWidth }
                                        ) + fadeOut(tween(180)))
                                    }
                                },
                                label = "sub_route_overlay_transition",
                                modifier = Modifier.fillMaxSize()
                            ) { subRoute ->
                                if (subRoute != null) {
                                    BackHandler { popBackNav() }
                                    Surface(
                                        modifier = Modifier.fillMaxSize(),
                                        color = MaterialTheme.colorScheme.background
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .windowInsetsPadding(WindowInsets.navigationBars)
                                        ) {
                                            when (subRoute) {
                                                ROUTE_LOVE_LETTERS -> {
                                                    LoveLettersScreen(
                                                        strings = strings,
                                                        isArabic = isArabic,
                                                        letters = loveLetters,
                                                        musicPlayer = vm.ambientMusicPlayer,
                                                        onSendLetter = vm::sendLoveLetter,
                                                        onMarkOpened = vm::markLetterOpened,
                                                        onDeleteLetters = vm::deleteLoveLetters,
                                                        onBack = { popBackNav() }
                                                    )
                                                }
                                                ROUTE_CALL_LOG -> {
                                                    CallLogScreen(
                                                        strings = strings,
                                                        isArabic = isArabic,
                                                        partnerName = settings.partnerCustomNickname.ifBlank {
                                                            formatNameWithNickname(
                                                                settings.partnerName,
                                                                settings.partnerNickname,
                                                                if (isArabic) "شريكي" else "Partner"
                                                            )
                                                        },
                                                        callLogs = callLogs,
                                                        onRedialCall = { isVideo ->
                                                            if (isVideo) triggerVideoCall() else triggerVoiceCall()
                                                        },
                                                        onDeleteCallLogs = vm::deleteCallLogs,
                                                        onBack = { popBackNav() }
                                                    )
                                                }
                                                ROUTE_FAVORITES -> {
                                                    ChatFavoritesScreen(
                                                        strings = strings,
                                                        isArabic = isArabic,
                                                        favoriteMessages = favoriteMedia,
                                                        settings = settings,
                                                        isPartnerOnline = p2pState.isPartnerOnline,
                                                        onStartVoiceCall = triggerVoiceCall,
                                                        onStartVideoCall = triggerVideoCall,
                                                        onToggleFavorite = vm::toggleMessageFavorite,
                                                        onSendSticker = { sticker ->
                                                            vm.sendChatMessage(
                                                                msgType = "STICKER",
                                                                text = sticker.emoji,
                                                                stickerId = sticker.id
                                                            )
                                                            popBackNav()
                                                        },
                                                        onDeleteBatchMediaItems = vm::deleteBatchMediaItems,
                                                        onBack = { popBackNav() }
                                                    )
                                                }
                                                ROUTE_NOTIFICATIONS -> {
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
                                                                fullDays < 1L -> ""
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
                                                                state.days <= 0L -> ""
                                                                state.days == 1L -> strings.togetherOneDayLabel
                                                                else -> "${strings.togetherForDays} ${state.days} ${strings.dayLabel}"
                                                            }
                                                        }
                                                    }
                                                    NotificationsScreen(
                                                        strings = strings,
                                                        isArabic = isArabic,
                                                        notifications = notifications,
                                                        showDayCountHero = settings.previewDayCountInNotif,
                                                        specialDayTitle = mainSpecial?.title ?: strings.homeGreetingDefault,
                                                        dayCounterText = counterText,
                                                        onOpenNotification = { notif ->
                                                            navForwardState.value = true
                                                            subRouteStack.clear()
                                                            when (notif.kind.lowercase(Locale.US)) {
                                                                "chat" -> navigateToTab(ROUTE_CHAT)
                                                                "letter" -> navigateForward(ROUTE_LOVE_LETTERS)
                                                                "memory", "note" -> navigateToTab(ROUTE_MEMORIES)
                                                                "calendar" -> navigateToTab(ROUTE_CALENDAR)
                                                                "profile", "system" -> navigateToTab(ROUTE_PROFILE)
                                                                else -> navigateToTab(ROUTE_CHAT)
                                                            }
                                                        },
                                                        onClearAll = vm::clearNotifications,
                                                        onDeleteNotifications = vm::deleteNotifications,
                                                        onBack = { popBackNav() }
                                                    )
                                                }
                                                ROUTE_UNPAIR_CHOICE -> {
                                                    UnpairChoiceFullScreen(
                                                        strings = strings,
                                                        onUnpairKeepLocalData = {
                                                            popBackNav()
                                                            vm.p2p.unpairKeepLocalData()
                                                            showInitialPairingFlow = true
                                                        },
                                                        onUnpairAndWipeAllData = {
                                                            popBackNav()
                                                            vm.disconnectAndWipeAllData {
                                                                onboardingStep = OnboardingStep.WALKTHROUGH
                                                                showInitialPairingFlow = false
                                                                showPairingSheet = false
                                                                showPairingSuccessScreen = false
                                                            }
                                                        },
                                                        onBack = { popBackNav() }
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

                // Heart Curtain Transition right after Intro Video to reveal the Home / main screen
                HeartCurtainTransitionOverlay(
                    direction = introHeartCurtainDirection,
                    onHalfway = {
                        splashStage = SplashStage.DONE
                    },
                    onFinished = {
                        introHeartCurtainDirection = null
                    },
                    useFullscreenDialog = true,
                    testTag = "intro_heart_curtain_overlay"
                )

                // Heart Curtain Transition right after Pairing Success ('تم الربط') to reveal the Home screen
                HeartCurtainTransitionOverlay(
                    direction = pairingHeartCurtainDirection,
                    onHalfway = {
                        showPairingSuccessScreen = false
                    },
                    onFinished = {
                        pairingHeartCurtainDirection = null
                    },
                    useFullscreenDialog = true,
                    testTag = "pairing_heart_curtain_overlay"
                )

                // Full-screen encrypted voice & video call overlay (when handled in-app)
                if (!isCallActivityActive) {
                    VoiceCallOverlay(
                        strings = strings,
                        partnerName = settings.partnerCustomNickname.ifBlank {
                            formatNameWithNickname(
                                settings.partnerName,
                                settings.partnerNickname,
                                if (isArabic) "شريكي" else "Partner"
                            )
                        },
                        partnerAvatarPath = settings.partnerAvatarPath,
                        isPartnerOnline = p2pState.isPartnerOnline,
                        callStatus = p2pState.callStatus,
                        callStartedAtMs = p2pState.callStartedAtMs,
                        isCallRingbackActive = p2pState.isCallRingbackActive,
                        isVideoCall = p2pState.isVideoCall,
                        isLocalVideoEnabled = p2pState.isLocalVideoEnabled,
                        isRemoteVideoEnabled = p2pState.isRemoteVideoEnabled,
                        isScreenSharing = p2pState.isScreenSharing,
                        isFrontCamera = p2pState.isFrontCamera,
                        remoteVideoFrame = remoteVideoFrame,
                        isMuted = isMuted,
                        isSpeakerOn = isSpeakerOn,
                        onAnswer = answerVoiceCall,
                        onEndOrReject = vm.p2p::endOrRejectVoiceCall,
                        onToggleMute = vm.p2p.voiceCallEngine::toggleMute,
                        onToggleSpeaker = vm.p2p.voiceCallEngine::toggleSpeaker,
                        onToggleVideo = handleToggleCallVideo,
                        onSwitchCamera = vm.p2p::switchCallCamera,
                        onStartScreenShare = triggerScreenShare,
                        onStopScreenShare = {
                            BaynanaBackgroundService.stopScreenShare(context)
                            vm.p2p.setScreenSharingActive(false)
                        },
                        onLocalVideoFrame = vm.p2p::sendVideoFrame
                    )
                }

                // Sky-Rising "بحبك موت" + Multi-Heart Particle Celebration Overlay — never rendered during Splash/Video/Lock
                if (isMainAppContentVisible) {
                    HeartBurstOverlay(
                        burstId = activeHeartBurstId,
                        loveText = strings.loveYouLotsBtn,
                        showRisingParticles = (activeMainRoute != ROUTE_HOME)
                    )
                }

                // Pairing Bottom Sheet (from My Account -> Pair Partner)
                if (!showSplash && settings.onboardingCompleted && !isLocked && showPairingSheet) {
                    PairingBottomSheet(
                        strings = strings,
                        p2pState = p2pState,
                        wifiPeers = wifiPeers,
                        isPaired = settings.isPaired,
                        myQrPayloadProvider = { vm.p2p.buildMyQrPayloadJson() },
                        shareableCodeProvider = { vm.p2p.buildShareablePairingCode() },
                        onRefreshDiscovery = vm.p2p::refreshDiscovery,
                        onConnectWifiPeer = { peer -> vm.p2p.connectWifiPeer(peer) },
                        onConnectManualWifi = { host, port -> vm.p2p.connectWifiManual(host, port) },
                        onQrScanned = { raw -> vm.p2p.connectUsingPairingCode(raw) },
                        onConnectByCode = { code -> vm.p2p.connectUsingPairingCode(code) },
                        onDisconnect = vm.p2p::disconnectTransportOnly,
                        onUnpairPartner = vm.p2p::unpairKeepLocalData,
                        onDismiss = { showPairingSheet = false }
                    )
                }

                // 15-Digit E2EE Verification Dialog — never shown over Splash, Onboarding, Lock, or Unpair prompt
                if (!showSplash && settings.onboardingCompleted && !isLocked && !partnerDisconnectPrompt) {
                    p2pState.sasPrompt?.let { prompt ->
                        SasVerificationDialog(
                            strings = strings,
                            prompt = prompt,
                            onVerifyPartnerCode = { enteredCode -> vm.p2p.verifyAndConfirmPartnerCode(enteredCode) },
                            onReject = { vm.p2p.rejectSasVerification() }
                        )
                    }
                }

                if (showExitConfirmDialog) {
                    AlertDialog(
                        onDismissRequest = { showExitConfirmDialog = false },
                        title = { Text(strings.exitAppTitle) },
                        text = { Text(strings.exitAppBody) },
                        confirmButton = {
                            CircularConfirmButton(
                                text = strings.exitAppConfirmBtn,
                                onClick = {
                                    showExitConfirmDialog = false
                                    (context as? android.app.Activity)?.finish()
                                },
                                modifier = Modifier.testTag("confirm_exit_app_btn")
                            )
                        },
                        dismissButton = {
                            CircularCancelButton(
                                text = strings.cancelBtn,
                                onClick = { showExitConfirmDialog = false }
                            )
                        }
                    )
                }

                if (partnerDisconnectPrompt) {
                    AlertDialog(
                        onDismissRequest = {},
                        title = { Text(strings.partnerDisconnectedTitle) },
                        text = {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(strings.partnerDisconnectedBody)
                                OutlinedButton(
                                    onClick = {
                                        vm.p2p.confirmPartnerDisconnectKeepData()
                                        showPairingSheet = false
                                        showInitialPairingFlow = true
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("partner_disconnect_keep_data_btn")
                                ) {
                                    Text(strings.keepDataSameFormatBtn)
                                }
                                Button(
                                    onClick = {
                                        vm.disconnectAndWipeAllData {
                                            onboardingStep = OnboardingStep.WALKTHROUGH
                                            showInitialPairingFlow = false
                                            showPairingSheet = false
                                            showPairingSuccessScreen = false
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.error
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("partner_disconnect_wipe_btn")
                                ) {
                                    Text(strings.wipeAllDataNowBtn)
                                }
                            }
                        },
                        confirmButton = {}
                    )
                }

                if (!showSplash && settings.onboardingCompleted && !isLocked) {
                    pendingWebApproval?.let { req ->
                        AlertDialog(
                            onDismissRequest = { vm.rejectWebRequest(req.requestId) },
                            title = { Text(strings.webAccessApprovalTitle) },
                            text = {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(strings.webAccessApprovalBodyPrefix)
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(modifier = Modifier.padding(12.dp)) {
                                            Text(
                                                text = req.browserLabel,
                                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                                            )
                                            Text(
                                                text = req.clientIp,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            },
                            confirmButton = {
                                Button(
                                    onClick = {
                                        val act = context as? FragmentActivity
                                        if (settings.biometricLockEnabled && act != null) {
                                            val bm = BiometricManager.from(act)
                                            val canAuth = bm.canAuthenticate(
                                                BiometricManager.Authenticators.BIOMETRIC_WEAK or
                                                    BiometricManager.Authenticators.DEVICE_CREDENTIAL
                                            )
                                            if (canAuth == BiometricManager.BIOMETRIC_SUCCESS) {
                                                val executor = ContextCompat.getMainExecutor(act)
                                                val prompt = BiometricPrompt(
                                                    act,
                                                    executor,
                                                    object : BiometricPrompt.AuthenticationCallback() {
                                                        override fun onAuthenticationSucceeded(
                                                            result: BiometricPrompt.AuthenticationResult
                                                        ) {
                                                            vm.approveWebRequest(req.requestId)
                                                        }
                                                    }
                                                )
                                                val info = BiometricPrompt.PromptInfo.Builder()
                                                    .setTitle(strings.webAccessApprovalTitle)
                                                    .setSubtitle("${req.browserLabel} (${req.clientIp})")
                                                    .setAllowedAuthenticators(
                                                        BiometricManager.Authenticators.BIOMETRIC_WEAK or
                                                            BiometricManager.Authenticators.DEVICE_CREDENTIAL
                                                    )
                                                    .build()
                                                prompt.authenticate(info)
                                            } else {
                                                vm.approveWebRequest(req.requestId)
                                            }
                                        } else {
                                            vm.approveWebRequest(req.requestId)
                                        }
                                    },
                                    modifier = Modifier.testTag("web_approve_btn")
                                ) {
                                    Text(strings.webAccessApproveBtn)
                                }
                            },
                            dismissButton = {
                                TextButton(
                                    onClick = { vm.rejectWebRequest(req.requestId) },
                                    modifier = Modifier.testTag("web_reject_btn")
                                ) {
                                    Text(strings.webAccessRejectBtn)
                                }
                            }
                        )
                    }

                    activeWebChallenge?.let { challenge ->
                        AlertDialog(
                            onDismissRequest = { vm.dismissWebCodeDialog(challenge.requestId) },
                            title = { Text(strings.webAccessCodeTitle) },
                            text = {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(12.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(strings.webAccessCodeBody)
                                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                        Surface(
                                            shape = RoundedCornerShape(16.dp),
                                            color = MaterialTheme.colorScheme.primaryContainer,
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text(
                                                text = challenge.code5.toCharArray().joinToString(" "),
                                                style = MaterialTheme.typography.headlineMedium.copy(
                                                    fontWeight = FontWeight.Bold,
                                                    letterSpacing = 6.sp
                                                ),
                                                textAlign = TextAlign.Center,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(vertical = 14.dp, horizontal = 12.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        text = "${challenge.browserLabel} (${challenge.clientIp})",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            },
                            confirmButton = {
                                Button(onClick = { vm.dismissWebCodeDialog(challenge.requestId) }) {
                                    Text(strings.closeBtn)
                                }
                            }
                        )
                    }
                }
                fullscreenOverlayHost.entries.forEach { entry ->
                    androidx.compose.runtime.key(entry.id) {
                        Box(modifier = Modifier.fillMaxSize()) {
                            entry.content()
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HeartBurstOverlay(
    burstId: Long,
    loveText: String,
    showRisingParticles: Boolean = true
) {
    var visible by remember { mutableStateOf(false) }
    val wordScale = remember { Animatable(0.5f) }
    val wordAlpha = remember { Animatable(0f) }
    val progress = remember { Animatable(0f) }

    val particles = remember {
        val emojis = listOf("💗", "💖", "💞", "❤️", "💕", "🩷")
        List(24) { idx ->
            SkyHeartParticle(
                xFraction = 0.06f + ((idx * 37) % 88) / 100f,
                emoji = emojis[idx % emojis.size],
                sizeSp = 11f + (idx % 4) * 1.2f,
                speedMult = 0.78f + ((idx * 19) % 45) / 100f,
                delayFraction = (idx % 10) * 0.045f,
                swayAmplitude = 14f + (idx % 5) * 6f,
                phaseOffset = (idx * 0.7f)
            )
        }
    }

    LaunchedEffect(burstId) {
        if (burstId > 0L) {
            visible = true
            wordScale.snapTo(0.5f)
            wordAlpha.snapTo(0f)
            progress.snapTo(0f)

            // Phase 1: Display "بحبك موت" clearly first
            wordAlpha.animateTo(1f, tween(220))
            wordScale.animateTo(1.16f, tween(420, easing = FastOutSlowInEasing))
            delay(360)

            // Phase 2: Launch dense sky-rising multi-heart particles from bottom to top while fading the word
            wordAlpha.animateTo(0f, tween(400))
            progress.animateTo(1f, tween(2000))
            visible = false
        }
    }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(150)),
        exit = fadeOut(tween(300))
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val widthPx = constraints.maxWidth.toFloat().coerceAtLeast(1f)
            val heightPx = constraints.maxHeight.toFloat().coerceAtLeast(1f)

            if (wordAlpha.value > 0.02f) {
                Surface(
                    shape = RoundedCornerShape(32.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.95f),
                    shadowElevation = 10.dp,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .scale(wordScale.value)
                        .alpha(wordAlpha.value)
                ) {
                    Text(
                        text = "💖 $loveText",
                        style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 26.dp, vertical = 14.dp)
                    )
                }
            }

            if (showRisingParticles && progress.value > 0f) {
                particles.forEach { p ->
                    val localT = ((progress.value - p.delayFraction) / (1f - p.delayFraction)).coerceIn(0f, 1f)
                    if (localT > 0f) {
                        val travel = (localT * p.speedMult).coerceIn(0f, 1f)
                        val yPx = heightPx * (0.96f - travel * 1.10f)
                        val xPx = widthPx * p.xFraction + sin(travel * 3f * PI.toFloat() + p.phaseOffset) * p.swayAmplitude
                        val pAlpha = when {
                            travel < 0.12f -> (travel / 0.12f)
                            travel > 0.72f -> ((1f - travel) / 0.28f)
                            else -> 1f
                        }.coerceIn(0f, 1f)

                        Text(
                            text = p.emoji,
                            fontSize = p.sizeSp.sp,
                            modifier = Modifier
                                .offset { IntOffset(xPx.toInt(), yPx.toInt()) }
                                .alpha(pAlpha)
                        )
                    }
                }
            }
        }
    }
}

private fun exportItemToSystemCalendar(context: android.content.Context, item: CalendarItemEntity) {
    val startMillis = EpochDayUtils.epochDayToUtcMillis(item.epochDay) + item.timeMinutes * 60_000L
    val intent = Intent(Intent.ACTION_INSERT).apply {
        data = CalendarContract.Events.CONTENT_URI
        putExtra(CalendarContract.Events.TITLE, item.title)
        putExtra(CalendarContract.Events.DESCRIPTION, item.notes)
        putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, startMillis)
        putExtra(CalendarContract.EXTRA_EVENT_ALL_DAY, item.kind == "SPECIAL_DAY")
    }
    runCatching { context.startActivity(intent) }
}

@Composable
private fun HeartChatNavBarItem(
    label: String,
    selected: Boolean,
    unreadCount: Int = 0,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val heartScale by animateFloatAsState(
        targetValue = if (selected) 1.07f else 1.0f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 420f),
        label = "heart_chat_scale"
    )
    val primaryColor = MaterialTheme.colorScheme.primary
    val containerGlowColor = MaterialTheme.colorScheme.primaryContainer
    val surfaceVariantColor = MaterialTheme.colorScheme.surfaceVariant
    val labelColor = if (selected) primaryColor else MaterialTheme.colorScheme.onSurfaceVariant
    val iconTint = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(18.dp))
            .clickable(role = Role.Tab, onClick = onClick)
            .semantics { contentDescription = label }
            .padding(vertical = 4.dp, horizontal = 6.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(width = 66.dp, height = 54.dp)
                .scale(heartScale)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(width = 60.dp, height = 52.dp)
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val w = size.width
                    val h = size.height
                    val heartPath = Path().apply {
                        moveTo(0.50f * w, 0.26f * h)
                        cubicTo(0.36f * w, 0.04f * h, 0.02f * w, 0.14f * h, 0.05f * w, 0.44f * h)
                        cubicTo(0.08f * w, 0.68f * h, 0.34f * w, 0.84f * h, 0.50f * w, 0.95f * h)
                        cubicTo(0.66f * w, 0.84f * h, 0.92f * w, 0.68f * h, 0.95f * w, 0.44f * h)
                        cubicTo(0.98f * w, 0.14f * h, 0.64f * w, 0.04f * h, 0.50f * w, 0.26f * h)
                        close()
                    }
                    if (selected) {
                        drawPath(
                            path = heartPath,
                            color = HeartGlow.copy(alpha = 0.32f),
                            style = Stroke(width = 5.dp.toPx())
                        )
                        drawPath(
                            path = heartPath,
                            brush = Brush.verticalGradient(
                                colors = listOf(HeartGlow, primaryColor)
                            )
                        )
                        drawPath(
                            path = heartPath,
                            color = containerGlowColor,
                            style = Stroke(width = 1.8.dp.toPx())
                        )
                    } else {
                        drawPath(
                            path = heartPath,
                            color = surfaceVariantColor.copy(alpha = 0.72f)
                        )
                        drawPath(
                            path = heartPath,
                            color = primaryColor.copy(alpha = 0.42f),
                            style = Stroke(width = 1.3.dp.toPx())
                        )
                    }
                }
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Chat,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier
                        .offset(y = 0.dp)
                        .size(22.dp)
                )
            }
            if (unreadCount > 0) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .size(21.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFEF4444))
                        .border(1.5.dp, Color.White, CircleShape)
                        .testTag("chat_unread_badge")
                ) {
                    Text(
                        text = if (unreadCount > 99) "99+" else unreadCount.toString(),
                        color = Color.White,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = if (unreadCount > 99) 8.sp else 10.sp
                        ),
                        maxLines = 1
                    )
                }
            }
        }
        Spacer(Modifier.height(1.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                fontSize = 10.sp,
                lineHeight = 12.sp
            ),
            color = labelColor,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun HeartTabNavBarItem(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val heartScale by animateFloatAsState(
        targetValue = if (selected) 1.08f else 1.0f,
        animationSpec = spring(dampingRatio = 0.68f, stiffness = 440f),
        label = "heart_tab_scale"
    )
    val primaryColor = MaterialTheme.colorScheme.primary
    val containerColor = MaterialTheme.colorScheme.primaryContainer
    val surfaceVariantColor = MaterialTheme.colorScheme.surfaceVariant
    val labelColor = if (selected) primaryColor else MaterialTheme.colorScheme.onSurfaceVariant
    val iconTint = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(16.dp))
            .clickable(role = Role.Tab, onClick = onClick)
            .semantics { contentDescription = label }
            .padding(vertical = 4.dp, horizontal = 4.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(width = 44.dp, height = 38.dp)
                .scale(heartScale)
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val heartPath = buildBaynanaLogoHeartPath(size.width, size.height)
                if (selected) {
                    drawPath(
                        path = heartPath,
                        color = HeartGlow.copy(alpha = 0.25f),
                        style = Stroke(width = 4.dp.toPx())
                    )
                    drawPath(
                        path = heartPath,
                        brush = Brush.verticalGradient(
                            colors = listOf(HeartGlow, primaryColor)
                        )
                    )
                    drawPath(
                        path = heartPath,
                        color = containerColor,
                        style = Stroke(width = 1.5.dp.toPx())
                    )
                } else {
                    drawPath(
                        path = heartPath,
                        color = surfaceVariantColor.copy(alpha = 0.72f)
                    )
                    drawPath(
                        path = heartPath,
                        color = primaryColor.copy(alpha = 0.42f),
                        style = Stroke(width = 1.3.dp.toPx())
                    )
                }
            }
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(18.dp)
            )
        }
        Spacer(Modifier.height(3.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                fontSize = 10.sp,
                lineHeight = 12.sp
            ),
            color = labelColor,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

