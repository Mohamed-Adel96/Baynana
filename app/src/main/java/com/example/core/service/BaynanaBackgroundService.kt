package com.example.core.service

import android.app.Activity
import android.app.AlarmManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.util.DisplayMetrics
import android.view.WindowManager
import androidx.core.content.ContextCompat
import androidx.core.graphics.createBitmap
import com.example.BaynanaApplication
import com.example.data.prefs.LanguageMode
import java.io.ByteArrayOutputStream
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class BaynanaBackgroundService : Service() {

    private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null
    private var captureThread: HandlerThread? = null
    private var captureHandler: Handler? = null
    private val frameSeq = AtomicLong(1L)
    @Volatile private var lastCapturedFrameMs: Long = 0L

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val app = application as? BaynanaApplication ?: run {
            stopSelf()
            return START_NOT_STICKY
        }
        val container = app.container
        val action = intent?.action.orEmpty()

        if (action == ACTION_START_SCREEN_SHARE) {
            val resultCode = intent?.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
                ?: Activity.RESULT_CANCELED
            @Suppress("DEPRECATION")
            val dataIntent: Intent? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                intent?.getParcelableExtra(EXTRA_DATA_INTENT, Intent::class.java)
            } else {
                intent?.getParcelableExtra(EXTRA_DATA_INTENT)
            }
            if (resultCode == Activity.RESULT_OK && dataIntent != null) {
                isScreenSharingActive = true
                postForeground(container, includeMediaProjection = true)
                startProjectionCapture(container, resultCode, dataIntent)
                return START_STICKY
            }
        } else if (action == ACTION_STOP_SCREEN_SHARE) {
            stopProjectionCapture(container)
            val settings = container.latestSettingsSnapshot()
            val keepRunning = settings.onboardingCompleted && (settings.webAccessEnabled || settings.isPaired)
            if (!keepRunning) {
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            postForeground(container, includeMediaProjection = false)
            return START_STICKY
        }

        // Always enter foreground immediately when started via startForegroundService/PendingIntent.getForegroundService
        // so Android never raises ForegroundServiceDidNotStartInTimeException during cold-start DataStore loads
        // or rapid setting toggles.
        postForeground(container, includeMediaProjection = isScreenSharingActive)

        val cached = container.latestSettingsSnapshot()
        val cachedWebShouldRun = cached.webAccessEnabled && cached.onboardingCompleted
        val cachedKeepAlive = (cached.webAccessEnabled || cached.isPaired) && cached.onboardingCompleted
        if (cachedKeepAlive || isScreenSharingActive) {
            if (cachedKeepAlive) {
                container.p2p.startLocalServices()
            }
            if (cachedWebShouldRun) {
                container.webPortal.start()
            }
            return START_STICKY
        }

        container.appScope.launch(Dispatchers.IO) {
            val actual = runCatching { container.prefsStore.settingsFlow.first() }.getOrDefault(cached)
            val shouldRunWeb = actual.webAccessEnabled && actual.onboardingCompleted
            val shouldKeepAlive = (actual.webAccessEnabled || actual.isPaired) && actual.onboardingCompleted
            if (shouldKeepAlive || isScreenSharingActive) {
                if (shouldKeepAlive) {
                    container.p2p.startLocalServices()
                }
                if (shouldRunWeb) {
                    container.webPortal.start()
                }
                withContext(Dispatchers.Main) {
                    postForeground(container, includeMediaProjection = isScreenSharingActive)
                }
            } else {
                withContext(Dispatchers.Main) {
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf()
                }
            }
        }
        return START_NOT_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        val app = application as? BaynanaApplication
        val container = app?.container
        if (container != null) {
            val settings = container.latestSettingsSnapshot()
            val shouldKeepAlive = settings.onboardingCompleted && (settings.webAccessEnabled || settings.isPaired)
            if (shouldKeepAlive) {
                container.p2p.startLocalServices()
                if (settings.webAccessEnabled) {
                    container.webPortal.start()
                }
                scheduleRestartPing(applicationContext)
            }
        }
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        val app = application as? BaynanaApplication
        stopProjectionCapture(app?.container)
        super.onDestroy()
    }

    private fun postForeground(container: BaynanaAppContainer, includeMediaProjection: Boolean) {
        val settings = container.latestSettingsSnapshot()
        val isArabic = when (settings.languageMode) {
            LanguageMode.AR_EG -> true
            LanguageMode.EN -> false
            LanguageMode.AUTO -> Locale.getDefault().language.equals("ar", ignoreCase = true)
        }
        val p2pState = container.p2p.state.value
        val webUrl = (p2pState.localIp ?: p2pState.zeroTierIp)?.let { ip ->
            "http://$ip:${container.webPortal.serverPort.value}"
        }
        val webOn = settings.webAccessEnabled && settings.onboardingCompleted
        val pairedOn = settings.isPaired && settings.onboardingCompleted
        val notif = container.notificationHelper.buildForegroundServiceNotification(
            isArabic = isArabic,
            webAccessEnabled = webOn,
            webUrl = webUrl,
            isScreenSharing = includeMediaProjection,
            isPaired = pairedOn
        )
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val serviceType = when {
                    includeMediaProjection && (webOn || pairedOn) ->
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC or ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
                    includeMediaProjection ->
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
                    else ->
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
                }
                startForeground(BaynanaNotificationHelper.NOTIF_ID_SERVICE, notif, serviceType)
            } else {
                startForeground(BaynanaNotificationHelper.NOTIF_ID_SERVICE, notif)
            }
        }
    }

    private fun startProjectionCapture(
        container: BaynanaAppContainer,
        resultCode: Int,
        data: Intent
    ) {
        stopProjectionCapture(null)
        runCatching {
            val mpm = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            val projection = mpm.getMediaProjection(resultCode, data) ?: run {
                isScreenSharingActive = false
                container.p2p.setScreenSharingActive(false)
                return
            }
            val wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
            val metrics = DisplayMetrics()
            @Suppress("DEPRECATION")
            wm.defaultDisplay.getRealMetrics(metrics)
            val rawW = metrics.widthPixels.coerceAtLeast(360)
            val rawH = metrics.heightPixels.coerceAtLeast(640)
            val scale = minOf(540f / rawW.toFloat(), 960f / rawH.toFloat(), 1f)
            val capW = ((rawW * scale).toInt() and 0xFFFE).coerceAtLeast(240)
            val capH = ((rawH * scale).toInt() and 0xFFFE).coerceAtLeast(320)
            val dpi = metrics.densityDpi.coerceAtLeast(160)

            val thread = HandlerThread("baynana_screen_share").apply { start() }
            val handler = Handler(thread.looper)
            captureThread = thread
            captureHandler = handler

            val reader = ImageReader.newInstance(capW, capH, PixelFormat.RGBA_8888, 2)
            imageReader = reader
            reader.setOnImageAvailableListener({ r ->
                val img = r.acquireLatestImage() ?: return@setOnImageAvailableListener
                try {
                    val now = System.currentTimeMillis()
                    if (now - lastCapturedFrameMs < 130L) return@setOnImageAvailableListener
                    lastCapturedFrameMs = now
                    val plane = img.planes.firstOrNull() ?: return@setOnImageAvailableListener
                    val pixelStride = plane.pixelStride
                    val rowStride = plane.rowStride
                    val rowPadding = (rowStride - pixelStride * img.width).coerceAtLeast(0)
                    val bmpWidth = img.width + rowPadding / pixelStride.coerceAtLeast(1)
                    val fullBmp = createBitmap(bmpWidth, img.height)
                    fullBmp.copyPixelsFromBuffer(plane.buffer)
                    val cropped = if (bmpWidth != img.width) {
                        Bitmap.createBitmap(fullBmp, 0, 0, img.width, img.height).also {
                            fullBmp.recycle()
                        }
                    } else {
                        fullBmp
                    }
                    val baos = ByteArrayOutputStream()
                    cropped.compress(Bitmap.CompressFormat.JPEG, 55, baos)
                    cropped.recycle()
                    val bytes = baos.toByteArray()
                    if (bytes.isNotEmpty()) {
                        container.p2p.sendScreenShareFrame(bytes, frameSeq.incrementAndGet())
                    }
                } catch (_: Throwable) {
                } finally {
                    runCatching { img.close() }
                }
            }, handler)

            projection.registerCallback(object : MediaProjection.Callback() {
                override fun onStop() {
                    Handler(Looper.getMainLooper()).post {
                        stopProjectionCapture(container)
                        val s = container.latestSettingsSnapshot()
                        val keepRunning = s.onboardingCompleted && (s.webAccessEnabled || s.isPaired)
                        if (!keepRunning) {
                            stopForeground(STOP_FOREGROUND_REMOVE)
                            stopSelf()
                        } else {
                            postForeground(container, includeMediaProjection = false)
                        }
                    }
                }
            }, handler)

            val display = projection.createVirtualDisplay(
                "BaynanaScreenShare",
                capW,
                capH,
                dpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                reader.surface,
                null,
                handler
            )
            mediaProjection = projection
            virtualDisplay = display
            isScreenSharingActive = true
            container.p2p.setScreenSharingActive(true)
        }.onFailure {
            isScreenSharingActive = false
            container.p2p.setScreenSharingActive(false)
        }
    }

    private fun stopProjectionCapture(container: BaynanaAppContainer?) {
        isScreenSharingActive = false
        runCatching { imageReader?.setOnImageAvailableListener(null, null) }
        runCatching { virtualDisplay?.release() }
        virtualDisplay = null
        runCatching { imageReader?.close() }
        imageReader = null
        runCatching { mediaProjection?.stop() }
        mediaProjection = null
        runCatching { captureThread?.quitSafely() }
        captureThread = null
        captureHandler = null
        container?.p2p?.setScreenSharingActive(false)
    }

    companion object {
        const val ACTION_START_SCREEN_SHARE = "com.example.action.START_SCREEN_SHARE"
        const val ACTION_STOP_SCREEN_SHARE = "com.example.action.STOP_SCREEN_SHARE"
        const val EXTRA_RESULT_CODE = "result_code"
        const val EXTRA_DATA_INTENT = "data_intent"

        @Volatile
        var isScreenSharingActive: Boolean = false
            private set

        fun ensureStarted(context: Context) {
            runCatching {
                val intent = Intent(context, BaynanaBackgroundService::class.java)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    ContextCompat.startForegroundService(context, intent)
                } else {
                    context.startService(intent)
                }
            }
        }

        fun startScreenShare(context: Context, resultCode: Int, data: Intent) {
            runCatching {
                val intent = Intent(context, BaynanaBackgroundService::class.java).apply {
                    action = ACTION_START_SCREEN_SHARE
                    putExtra(EXTRA_RESULT_CODE, resultCode)
                    putExtra(EXTRA_DATA_INTENT, data)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    ContextCompat.startForegroundService(context, intent)
                } else {
                    context.startService(intent)
                }
            }
        }

        fun stopScreenShare(context: Context) {
            runCatching {
                val intent = Intent(context, BaynanaBackgroundService::class.java).apply {
                    action = ACTION_STOP_SCREEN_SHARE
                }
                context.startService(intent)
            }
        }

        fun refreshNotification(context: Context) {
            ensureStarted(context)
        }

        fun stop(context: Context) {
            isScreenSharingActive = false
            runCatching {
                context.stopService(Intent(context, BaynanaBackgroundService::class.java))
            }
        }

        private fun scheduleRestartPing(context: Context) {
            runCatching {
                val intent = Intent(context, BaynanaBackgroundService::class.java)
                val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                val pi = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    PendingIntent.getForegroundService(context, 7272, intent, flags)
                } else {
                    PendingIntent.getService(context, 7272, intent, flags)
                }
                val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
                am?.set(
                    AlarmManager.ELAPSED_REALTIME_WAKEUP,
                    SystemClock.elapsedRealtime() + 800L,
                    pi
                )
            }
        }
    }
}
