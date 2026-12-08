package com.example.core.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import com.example.data.db.ActivityNotificationEntity

class BaynanaNotificationHelper(private val context: Context) {

    private val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    init {
        ensureChannels()
    }

    fun ensureChannels() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return

        val bgChannel = NotificationChannel(
            CHANNEL_BG_SERVICE,
            "Baynana Background Sync",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Keeps encrypted P2P partner connection and notifications ready"
            setShowBadge(false)
        }

        val activityChannel = NotificationChannel(
            CHANNEL_ACTIVITY,
            "Partner Activity & Messages",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Alerts when your partner sends messages, love letters, memories, or heart pulses"
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 180, 120, 180)
        }

        val callChannel = NotificationChannel(
            CHANNEL_CALLS,
            "Incoming Partner Calls",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Incoming voice and video calls from your partner"
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 400, 350, 400)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            setSound(
                RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE),
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
        }

        manager.createNotificationChannel(bgChannel)
        manager.createNotificationChannel(activityChannel)
        manager.createNotificationChannel(callChannel)
    }

    fun buildForegroundServiceNotification(
        isArabic: Boolean,
        isPartnerConnected: Boolean,
        webAccessEnabled: Boolean = false,
        webUrl: String? = null,
        dayCounterSummary: String? = null
    ): Notification {
        ensureChannels()
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_ROUTE, "home")
        }
        val pi = PendingIntent.getActivity(
            context,
            REQ_SERVICE,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val baseTitle = if (isArabic) "بيننا" else "Baynana"
        val title = if (!dayCounterSummary.isNullOrBlank()) "$baseTitle • $dayCounterSummary" else baseTitle
        val lines = mutableListOf<String>()
        if (webAccessEnabled) {
            lines += if (isArabic) {
                if (!webUrl.isNullOrBlank()) "🌐 المتصفح شغال في الخلفية ($webUrl)"
                else "🌐 المتصفح شغال في الخلفية حتى لو قفلت التطبيق"
            } else {
                if (!webUrl.isNullOrBlank()) "🌐 Browser mode active ($webUrl)"
                else "🌐 Browser mode active even when app is closed"
            }
        }
        lines += when {
            isArabic && isPartnerConnected -> "متصل بشريكك في الخلفية ومستعد للإشعارات"
            isArabic -> "شغال في الخلفية لاستقبال الرسائل والمكالمات"
            isPartnerConnected -> "Connected privately to your partner in background"
            else -> "Ready in background for partner messages & calls"
        }
        val primaryText = lines.first()
        val builder = NotificationCompat.Builder(context, CHANNEL_BG_SERVICE)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(primaryText)
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(pi)
        if (lines.size > 1) {
            builder.setStyle(NotificationCompat.BigTextStyle().bigText(lines.joinToString("\n")))
        }
        return builder.build()
    }

    fun showActivityNotification(entity: ActivityNotificationEntity, isArabic: Boolean) {
        ensureChannels()
        val targetRoute = routeForKind(entity.kind)
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_ROUTE, targetRoute)
        }
        val requestCode = (entity.id.hashCode() and 0x7FFFFFFF).coerceAtLeast(100)
        val pi = PendingIntent.getActivity(
            context,
            requestCode,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val title = if (isArabic) entity.titleAr else entity.titleEn
        val body = if (isArabic) entity.bodyAr else entity.bodyEn
        val notif = NotificationCompat.Builder(context, CHANNEL_ACTIVITY)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()
        val notifId = 2000 + (entity.id.hashCode() and 0x0FFF)
        runCatching { manager.notify(notifId, notif) }
    }

    fun showIncomingCallNotification(partnerName: String, isVideo: Boolean, isArabic: Boolean) {
        ensureChannels()
        val callIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_ROUTE, "home")
            putExtra(EXTRA_INCOMING_CALL, true)
        }
        val pi = PendingIntent.getActivity(
            context,
            REQ_INCOMING_CALL,
            callIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val label = if (isArabic) {
            if (isVideo) "مكالمة فيديو واردة من $partnerName" else "مكالمة صوتية واردة من $partnerName"
        } else {
            if (isVideo) "Incoming video call from $partnerName" else "Incoming voice call from $partnerName"
        }
        val title = if (isArabic) "بيننا • مكالمة واردة" else "Baynana • Incoming Call"
        val notif = NotificationCompat.Builder(context, CHANNEL_CALLS)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(label)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setAutoCancel(false)
            .setContentIntent(pi)
            .setFullScreenIntent(pi, true)
            .build()
        runCatching { manager.notify(NOTIF_ID_INCOMING_CALL, notif) }
    }

    fun cancelIncomingCallNotification() {
        runCatching { manager.cancel(NOTIF_ID_INCOMING_CALL) }
    }

    fun showCallEndedNotice(isArabic: Boolean) {
        ensureChannels()
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_ROUTE, "home")
        }
        val pi = PendingIntent.getActivity(
            context,
            REQ_CALL_ENDED,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notif = NotificationCompat.Builder(context, CHANNEL_ACTIVITY)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(if (isArabic) "بيننا" else "Baynana")
            .setContentText(if (isArabic) "تم إنهاء المكالمة" else "Call ended")
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(pi)
            .build()
        runCatching { manager.notify(NOTIF_ID_CALL_ENDED, notif) }
    }

    fun showBrowserLoginAlert(
        deviceName: String,
        browserName: String,
        clientIp: String,
        isArabic: Boolean
    ) {
        ensureChannels()
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_ROUTE, "profile")
        }
        val pi = PendingIntent.getActivity(
            context,
            REQ_WEB_ALERT,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val title = if (isArabic) "🔐 دخول جديد من المتصفح" else "🔐 New Browser Login"
        val body = if (isArabic) {
            "تم فتح بيننا من $deviceName ($browserName) • $clientIp"
        } else {
            "Baynana opened from $deviceName ($browserName) • $clientIp"
        }
        val notif = NotificationCompat.Builder(context, CHANNEL_ACTIVITY)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()
        runCatching { manager.notify(NOTIF_ID_WEB_LOGIN_ALERT, notif) }
    }

    fun showBrowserApprovalNeededNotification(
        browserLabel: String,
        clientIp: String,
        isArabic: Boolean
    ) {
        ensureChannels()
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_ROUTE, "home")
        }
        val pi = PendingIntent.getActivity(
            context,
            REQ_WEB_APPROVAL,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val title = if (isArabic) "🌐 طلب فتح التطبيق من المتصفح" else "🌐 Browser Access Request"
        val body = if (isArabic) {
            "$browserLabel ($clientIp) عايز يفتح بيننا — افتح التطبيق للموافقة أو امسح QR"
        } else {
            "$browserLabel ($clientIp) requested access — open Baynana to approve"
        }
        val notif = NotificationCompat.Builder(context, CHANNEL_ACTIVITY)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()
        runCatching { manager.notify(NOTIF_ID_WEB_APPROVAL, notif) }
    }

    companion object {
        const val CHANNEL_BG_SERVICE = "baynana_bg_service"
        const val CHANNEL_ACTIVITY = "baynana_activity"
        const val CHANNEL_CALLS = "baynana_calls"

        const val EXTRA_OPEN_ROUTE = "baynana_open_route"
        const val EXTRA_INCOMING_CALL = "baynana_incoming_call"

        const val NOTIF_ID_SERVICE = 1001
        const val NOTIF_ID_INCOMING_CALL = 1002
        const val NOTIF_ID_CALL_ENDED = 1003
        const val NOTIF_ID_WEB_LOGIN_ALERT = 1004
        const val NOTIF_ID_WEB_APPROVAL = 1005

        private const val REQ_SERVICE = 11
        private const val REQ_INCOMING_CALL = 12
        private const val REQ_CALL_ENDED = 13
        private const val REQ_WEB_ALERT = 14
        private const val REQ_WEB_APPROVAL = 15

        fun routeForKind(kind: String): String = when (kind.lowercase()) {
            "chat" -> "chat"
            "letter", "love_letter" -> "love_letters"
            "memory", "album" -> "memories"
            "calendar" -> "calendar"
            "note" -> "notes"
            "profile", "security", "system" -> "profile"
            else -> "home"
        }
    }
}
