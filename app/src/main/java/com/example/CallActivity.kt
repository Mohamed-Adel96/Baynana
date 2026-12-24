package com.example

import android.Manifest
import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.LayoutDirection
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.audio.LocalSoundEffects
import com.example.core.p2p.VoiceCallStatus
import com.example.core.service.BaynanaBackgroundService
import com.example.core.time.EpochDayUtils
import com.example.data.prefs.LanguageMode
import com.example.data.prefs.formatNameWithNickname
import com.example.ui.i18n.AppStrings
import com.example.ui.i18n.EgyptianArabicStrings
import com.example.ui.i18n.EnglishStrings
import com.example.ui.screens.VoiceCallOverlay
import com.example.ui.theme.AppThemeVariant
import com.example.ui.theme.BaynanaTheme
import com.example.ui.theme.LocalAppThemeVariant
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

class CallActivity : FragmentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        _isActivityActive.value = true
        enableEdgeToEdge()
        configureLockScreenWindow()
        applyImmersiveStatusBar()

        val app = application as? BaynanaApplication ?: run {
            finishAndRemoveTask()
            return
        }
        val container = app.container
        if (container.p2p.state.value.callStatus == VoiceCallStatus.IDLE) {
            container.notificationHelper.cancelIncomingCallNotification()
            finishAndRemoveTask()
            return
        }

        setContent {
            val context = LocalContext.current
            val settings by container.prefsStore.settingsFlow.collectAsStateWithLifecycle(
                initialValue = container.latestSettingsSnapshot()
            )
            val p2pState by container.p2p.state.collectAsStateWithLifecycle()
            val remoteVideoFrame by container.p2p.remoteVideoFrame.collectAsStateWithLifecycle()
            val isMuted by container.p2p.voiceCallEngine.isMuted.collectAsStateWithLifecycle()
            val isSpeakerOn by container.p2p.voiceCallEngine.isSpeakerOn.collectAsStateWithLifecycle()

            val isArabic = when (settings.languageMode) {
                LanguageMode.AR_EG -> true
                LanguageMode.EN -> false
                LanguageMode.AUTO -> Locale.getDefault().language.equals("ar", ignoreCase = true)
            }
            val strings: AppStrings = if (isArabic) EgyptianArabicStrings else EnglishStrings
            val layoutDirection = if (isArabic) LayoutDirection.Rtl else LayoutDirection.Ltr
            val baseConfig = LocalConfiguration.current
            val latinLocale = remember(isArabic) { EpochDayUtils.latinDigitsLocale(isArabic) }
            LaunchedEffect(latinLocale) {
                Locale.setDefault(Locale.Category.FORMAT, latinLocale)
            }
            val latinConfig = remember(baseConfig, latinLocale) {
                Configuration(baseConfig).apply { setLocale(latinLocale) }
            }

            val answerCallMultiPermLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestMultiplePermissions()
            ) { grants ->
                val micOk = grants[Manifest.permission.RECORD_AUDIO] == true ||
                    ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                val camOk = grants[Manifest.permission.CAMERA] == true ||
                    ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
                if (micOk) {
                    container.notificationHelper.cancelIncomingCallNotification()
                    container.p2p.acceptIncomingCall(enableVideo = p2pState.isVideoCall && camOk)
                }
            }

            val upgradeCallCameraLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestPermission()
            ) { granted ->
                if (granted) container.p2p.toggleCallVideo()
            }

            val screenShareLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.StartActivityForResult()
            ) { res ->
                val dataIntent = res.data
                if (res.resultCode == Activity.RESULT_OK && dataIntent != null) {
                    container.p2p.setScreenSharingActive(true)
                    BaynanaBackgroundService.startScreenShare(context, res.resultCode, dataIntent)
                }
            }

            val answerVoiceCall = {
                container.notificationHelper.cancelIncomingCallNotification()
                val needCam = p2pState.isVideoCall
                val micOk = ContextCompat.checkSelfPermission(
                    context, Manifest.permission.RECORD_AUDIO
                ) == PackageManager.PERMISSION_GRANTED
                val camOk = !needCam || ContextCompat.checkSelfPermission(
                    context, Manifest.permission.CAMERA
                ) == PackageManager.PERMISSION_GRANTED
                if (micOk && camOk) {
                    container.p2p.acceptIncomingCall(enableVideo = needCam)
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
                    container.p2p.toggleCallVideo()
                } else {
                    val camOk = ContextCompat.checkSelfPermission(
                        context, Manifest.permission.CAMERA
                    ) == PackageManager.PERMISSION_GRANTED
                    if (camOk) {
                        container.p2p.toggleCallVideo()
                    } else {
                        upgradeCallCameraLauncher.launch(Manifest.permission.CAMERA)
                    }
                }
            }

            val triggerScreenShare = {
                val mpm = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as? MediaProjectionManager
                if (mpm != null) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        val kg = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
                        if (kg?.isKeyguardLocked == true) {
                            kg.requestDismissKeyguard(this@CallActivity, null)
                        }
                    }
                    screenShareLauncher.launch(mpm.createScreenCaptureIntent())
                }
            }

            LaunchedEffect(p2pState.callStatus) {
                when (p2pState.callStatus) {
                    VoiceCallStatus.IDLE -> {
                        if (BaynanaBackgroundService.isScreenSharingActive || p2pState.isScreenSharing) {
                            BaynanaBackgroundService.stopScreenShare(context)
                            container.p2p.setScreenSharingActive(false)
                        }
                        container.notificationHelper.cancelIncomingCallNotification()
                        finishAndRemoveTask()
                    }
                    VoiceCallStatus.ACTIVE -> {
                        container.notificationHelper.cancelIncomingCallNotification()
                    }
                    else -> Unit
                }
            }

            BackHandler(enabled = p2pState.callStatus != VoiceCallStatus.IDLE) {
                // Keep call screen focused until user explicitly answers, rejects, or ends call
            }

            CompositionLocalProvider(
                LocalConfiguration provides latinConfig,
                LocalLayoutDirection provides layoutDirection,
                LocalSoundEffects provides container::playSound
            ) {
                BaynanaTheme(themeMode = settings.themeMode, isArabic = isArabic) {
                    val hostView = LocalView.current
                    val activeThemeVariant = LocalAppThemeVariant.current
                    if (!hostView.isInEditMode) {
                        SideEffect {
                            val win = (hostView.context as? Activity)?.window ?: return@SideEffect
                            val ctrl = WindowCompat.getInsetsController(win, hostView)
                            ctrl.systemBarsBehavior =
                                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                            ctrl.show(WindowInsetsCompat.Type.systemBars())
                            val isLightVariant = activeThemeVariant == AppThemeVariant.LIGHT ||
                                activeThemeVariant == AppThemeVariant.ROMANTIC_DAY
                            ctrl.isAppearanceLightStatusBars = isLightVariant
                            ctrl.isAppearanceLightNavigationBars = isLightVariant
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.background)
                    ) {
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
                            onEndOrReject = {
                                container.notificationHelper.cancelIncomingCallNotification()
                                container.p2p.endOrRejectVoiceCall()
                            },
                            onToggleMute = container.p2p.voiceCallEngine::toggleMute,
                            onToggleSpeaker = container.p2p.voiceCallEngine::toggleSpeaker,
                            onToggleVideo = handleToggleCallVideo,
                            onSwitchCamera = container.p2p::switchCallCamera,
                            onStartScreenShare = triggerScreenShare,
                            onStopScreenShare = {
                                BaynanaBackgroundService.stopScreenShare(context)
                                container.p2p.setScreenSharingActive(false)
                            },
                            onLocalVideoFrame = container.p2p::sendVideoFrame
                        )
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        _isActivityActive.value = true
        applyImmersiveStatusBar()
        val app = application as? BaynanaApplication ?: return
        if (app.container.p2p.state.value.callStatus == VoiceCallStatus.IDLE) {
            app.container.notificationHelper.cancelIncomingCallNotification()
            finishAndRemoveTask()
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            applyImmersiveStatusBar()
        }
    }

    override fun onDestroy() {
        _isActivityActive.value = false
        super.onDestroy()
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        val app = application as? BaynanaApplication
        if (app != null &&
            (keyCode == KeyEvent.KEYCODE_VOLUME_DOWN || keyCode == KeyEvent.KEYCODE_VOLUME_UP) &&
            app.container.p2p.state.value.callStatus == VoiceCallStatus.INCOMING_RINGING
        ) {
            app.container.p2p.voiceCallEngine.muteIncomingRingtone()
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    private fun configureLockScreenWindow() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        }
        @Suppress("DEPRECATION")
        val flags = WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON or
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O_MR1) {
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            } else 0
        window.addFlags(flags)
    }

    private fun applyImmersiveStatusBar() {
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
        ctrl.show(WindowInsetsCompat.Type.systemBars())
    }

    companion object {
        private val _isActivityActive = MutableStateFlow(false)
        val isActivityActive: StateFlow<Boolean> = _isActivityActive.asStateFlow()
    }
}
