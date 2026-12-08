package com.example.core.service

import android.app.AlarmManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import androidx.core.content.ContextCompat
import com.example.BaynanaApplication
import com.example.core.time.EpochDayUtils
import com.example.data.prefs.LanguageMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.util.Locale

class BaynanaBackgroundService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val app = application as? BaynanaApplication ?: return START_NOT_STICKY
        val container = app.container
        postForeground(container)
        serviceScope.launch {
            runCatching {
                refreshDayCountAndNotification(container)
            }
        }
        container.p2p.startLocalServices()
        val settings = container.latestSettingsSnapshot()
        if (settings.webAccessEnabled && settings.onboardingCompleted) {
            container.webPortal.start()
        }
        return START_STICKY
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
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun postForeground(container: BaynanaAppContainer, dayCounterSummary: String? = null) {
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
        val notif = container.notificationHelper.buildForegroundServiceNotification(
            isArabic = isArabic,
            isPartnerConnected = p2pState.isConnected,
            webAccessEnabled = settings.webAccessEnabled && settings.onboardingCompleted,
            webUrl = webUrl,
            dayCounterSummary = dayCounterSummary
        )
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    BaynanaNotificationHelper.NOTIF_ID_SERVICE,
                    notif,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
                )
            } else {
                startForeground(BaynanaNotificationHelper.NOTIF_ID_SERVICE, notif)
            }
        }
    }

    private suspend fun refreshDayCountAndNotification(container: BaynanaAppContainer) {
        val settings = container.latestSettingsSnapshot()
        val isArabic = when (settings.languageMode) {
            LanguageMode.AR_EG -> true
            LanguageMode.EN -> false
            LanguageMode.AUTO -> Locale.getDefault().language.equals("ar", ignoreCase = true)
        }
        val summary = if (settings.previewDayCountInNotif && settings.onboardingCompleted) {
            val allCal = runCatching { container.db.calendarDao().getAllItems() }.getOrDefault(emptyList())
            val mainSpecial = allCal.firstOrNull { it.kind == "SPECIAL_DAY" && it.showOnHome }
                ?: allCal.firstOrNull { it.kind == "SPECIAL_DAY" }
            mainSpecial?.let { item ->
                val now = System.currentTimeMillis()
                val todayEpoch = EpochDayUtils.localTodayEpochDay(nowMillis = now)
                val rawAnchor = if (item.id == "special_first_day") {
                    settings.lastPairedAt.takeIf { it > 0L } ?: item.updatedAt
                } else {
                    0L
                }
                val anchorMs = if (rawAnchor > 0L && EpochDayUtils.millisToLocalEpochDay(rawAnchor) == item.epochDay) {
                    rawAnchor
                } else {
                    0L
                }
                val cs = EpochDayUtils.computeSpecialDayCounter(
                    epochDay = item.epochDay,
                    countFromDayOne = item.countFromDayOne,
                    repeatAnnually = item.repeatAnnually,
                    todayEpochDay = todayEpoch,
                    anchorTimestampMs = anchorMs,
                    nowMillis = now
                )
                val label = when {
                    cs.isCountdown && cs.isToday -> if (isArabic) "النهاردة 🎉" else "Today 🎉"
                    cs.isCountdown -> if (isArabic) "فاضل ${cs.days} يوم" else "In ${cs.days}d"
                    cs.days == 0L -> if (isArabic) "أقل من يوم" else "< 1d"
                    else -> if (isArabic) "${cs.days} يوم" else "${cs.days}d"
                }
                "${item.title}: $label"
            }
        } else null
        postForeground(container, summary)
    }

    companion object {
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

        fun refreshNotification(context: Context) {
            ensureStarted(context)
        }

        fun stop(context: Context) {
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
