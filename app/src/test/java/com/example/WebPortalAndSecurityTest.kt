package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.core.crypto.CryptoManager
import com.example.core.web.LocalWebPortalServer
import com.example.core.web.WebApprovalRequest
import com.example.data.db.BaynanaDatabase
import com.example.data.db.ChatMessageEntity
import com.example.data.db.LoveLetterEntity
import com.example.data.db.MemoryPhotoEntity
import com.example.data.prefs.AppPreferencesStore
import com.example.data.prefs.TrustedWebDevice
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class WebPortalAndSecurityTest {

    private lateinit var context: Context
    private lateinit var db: BaynanaDatabase
    private lateinit var prefs: AppPreferencesStore
    private lateinit var scope: CoroutineScope
    private lateinit var server: LocalWebPortalServer

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, BaynanaDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        prefs = AppPreferencesStore(context)
        scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        server = LocalWebPortalServer(
            context = context,
            scope = scope,
            db = db,
            prefs = prefs,
            isAppLockedProvider = { false },
            isPartnerOnlineProvider = { true },
            isArabicProvider = { true },
            onSendChatText = {},
            onSendHeartPulse = {},
            onSaveNote = { _, _, _ -> },
            onSaveCalendarEvent = { _, _, _ -> }
        )
    }

    @After
    fun tearDown() {
        server.stop()
        scope.cancel()
        db.close()
    }

    @Test
    fun webPortal_requiresApprovalAnd5DigitPin_servesDesktopMode_andEnforcesAccessControls() {
        runBlocking {
            prefs.completeOnboardingProfile(
                myName = "Mohamed",
                age = 30,
                birthdayEpochDay = 9779L,
                governorate = "القاهرة",
                city = "حلوان",
                avatarPath = null
            )
            db.loveLetterDao().upsert(
                LoveLetterEntity(
                    id = "locked_letter_1",
                    senderId = "PARTNER",
                    senderName = "Radwa",
                    title = "Future Surprise",
                    body = "TOP_SECRET_SCHEDULED_BODY",
                    stationeryId = "rose",
                    musicTrackId = "none",
                    deliverAt = System.currentTimeMillis() + 3_600_000L,
                    isOpened = false,
                    createdAt = System.currentTimeMillis()
                )
            )
        }

        server.start(preferredPort = 0)
        val deadline = System.currentTimeMillis() + 5_000L
        while (!server.isRunning.value && System.currentTimeMillis() < deadline) {
            Thread.sleep(25)
        }
        assertTrue("Local web server should start", server.isRunning.value)
        val baseUrl = "http://127.0.0.1:${server.serverPort.value}"

        // 1. HTML SPA enforces Mobile Mode only (no desktop mode toggle/sidebar), Baynana logo, language-aware tab title, and full Home Cover gallery controls
        val siteRes = httpGet("$baseUrl/")
        assertEquals(200, siteRes.first)
        assertTrue(siteRes.second.contains("href=\"/app\""))
        assertTrue(siteRes.second.contains("/logo.svg"))
        for (sitePath in listOf("/features", "/how-it-works", "/stickers", "/privacy", "/faq", "/download")) {
            assertEquals(200, httpGet("$baseUrl" + sitePath).first)
        }
        val homeRes = httpGet("$baseUrl/app")
        assertEquals(200, homeRes.first)
        assertTrue(homeRes.second.contains("<title>بيننا</title>"))
        assertTrue(homeRes.second.contains("/logo.svg"))
        assertFalse("Desktop mode CSS must be removed", homeRes.second.contains("desktop-mode"))
        assertFalse("Layout toggle button must be removed", homeRes.second.contains("layoutToggleBtn"))
        assertFalse("Desktop sidebar must be removed", homeRes.second.contains("desktopSidebar"))
        assertFalse("Desktop home dock must be removed", homeRes.second.contains("homeDesktopDock"))
        assertTrue(homeRes.second.contains("tabBtnHome"))
        assertTrue(homeRes.second.contains("homePhotosTopBtn"))
        assertTrue(homeRes.second.contains("homePhotosFullBtn"))
        assertTrue(homeRes.second.contains("homeCoverPrevBtn"))
        assertTrue(homeRes.second.contains("homeCoverNextBtn"))
        assertTrue(homeRes.second.contains("lightboxPrevBtn"))
        assertTrue(homeRes.second.contains("lightboxNextBtn"))
        assertTrue(homeRes.second.contains("webCalCard"))
        assertTrue(homeRes.second.contains("webCalHolidaysBtn"))
        assertTrue(homeRes.second.contains("webHolidaysModal"))
        assertFalse("Egypt holiday toggle chips must be removed", homeRes.second.contains("webHolidaysModalChips"))
        assertTrue(homeRes.second.contains("webCalPickerModal"))
        assertTrue(homeRes.second.contains("webDiscordCallDock"))
        assertTrue(homeRes.second.contains("formatIsoToDmy"))
        assertTrue(homeRes.second.contains("toLatinDigits"))
        assertTrue(homeRes.second.contains("saveAlertSettingsBtn"))
        assertTrue(homeRes.second.contains("profGenderSelect"))
        assertTrue(homeRes.second.contains("tabBtnCalls"))
        assertTrue(homeRes.second.contains("chatEditBar"))
        assertTrue(homeRes.second.contains("lightboxDownloadBtn"))
        assertTrue(homeRes.second.contains("themeGroupCalmBtn"))
        assertTrue(homeRes.second.contains("themeGroupRomanticBtn"))
        assertTrue(homeRes.second.contains("themeSubOptionsModal"))
        assertTrue(homeRes.second.contains("hubBtnResources"))
        assertTrue(homeRes.second.contains("profileSubResources"))
        assertTrue(homeRes.second.contains("hubBtnAbout"))
        assertTrue(homeRes.second.contains("profileSubAbout"))
        assertTrue(homeRes.second.contains("aboutAppDescTxt"))
        assertTrue(homeRes.second.contains("lightboxVidSpeedSelect"))
        assertTrue(homeRes.second.contains("lightboxVidLoopBtn"))
        assertTrue(homeRes.second.contains("chatFavSelectedBtn"))
        assertTrue(homeRes.second.contains("chatMsgMenuModal"))
        assertTrue(homeRes.second.contains("memEditModal"))
        assertTrue(homeRes.second.contains("memEditPhotoBtn"))
        assertTrue(homeRes.second.contains("memEditDeleteBtn"))
        assertTrue(homeRes.second.contains("editorTextFrameToggle"))
        assertTrue(homeRes.second.contains("memUploadMetaModal"))
        assertTrue(homeRes.second.contains("memMetaSelBar"))
        assertTrue(homeRes.second.contains("memChooseAlbumModal"))
        assertTrue(homeRes.second.contains("memPickFromStoryModal"))
        assertTrue(homeRes.second.contains("memBatchCommentModal"))
        val homeTabSlice = homeRes.second.substringAfter("id=\"tabHome\"").substringBefore("id=\"tabNotifications\"")
        assertFalse("Status card must be removed from Home tab", homeTabSlice.contains("quickStatusForm"))
        assertFalse("Status emoji drawer must be removed from Home tab", homeTabSlice.contains("webEmojiDrawer"))
        val profileAccountSlice = homeRes.second.substringAfter("id=\"profileViewAccount\"").substringBefore("id=\"profileViewHub\"")
        assertFalse("Status card must be removed from My Account view", profileAccountSlice.contains("quickStatusForm"))
        assertFalse("Status emoji drawer must be removed from My Account view", profileAccountSlice.contains("webEmojiDrawer"))
        val editProfileModalSlice = homeRes.second.substringAfter("id=\"editProfileModal\"").substringBefore("id=\"epSaveBtn\"")
        assertTrue("Status message input must remain in Edit Profile modal", editProfileModalSlice.contains("epStatusMsgInput"))
        assertTrue("Status emoji drawer must remain in Edit Profile modal", editProfileModalSlice.contains("epEmojiDrawer"))
        assertTrue("Lightbox fullscreen button must be present", homeRes.second.contains("lightboxFullscreenBtn"))
        assertFalse("Single photo choice modal must be removed", homeRes.second.contains("memSinglePhotoChoiceModal"))
        assertFalse("Memory album input must be removed", homeRes.second.contains("memAlbumInput"))
        assertFalse("Memory meta album select must be removed", homeRes.second.contains("memMetaAlbumSelect"))
        assertFalse("Partner custom nickname field must be removed", homeRes.second.contains("profPartnerNickInput"))
        assertFalse(
            "Web Portal HTML markup must never contain inline onclick=",
            homeRes.second.substringBefore("<script>").lowercase().contains("onclick=")
        )
        val renderedScript = homeRes.second.substringAfter("<script>").substringBefore("</script>")
        assertFalse("Rendered Web Portal JS must never contain $", renderedScript.contains("$"))
        assertFalse("Rendered Web Portal JS must never contain onclick=", renderedScript.lowercase().contains("onclick="))

        val logoRes = httpGet("$baseUrl/logo.svg")
        assertEquals(200, logoRes.first)
        assertTrue(logoRes.second.contains("<svg"))
        assertTrue(logoRes.second.contains("#D27B8B"))
        assertTrue(logoRes.second.contains("#FFF7F4"))

        val faviconRes = httpGet("$baseUrl/favicon.ico")
        assertEquals(200, faviconRes.first)
        assertTrue(faviconRes.second.contains("<svg"))

        // 2. Unauthenticated /api/state is denied (401)
        val unauth = httpGet("$baseUrl/api/state")
        assertEquals(401, unauth.first)

        // 3. Pairing request enters PENDING approval queue
        val req1 = httpPostJson("$baseUrl/api/auth/request", "{}")
        assertEquals(200, req1.first)
        val reqId1 = JSONObject(req1.second).getString("requestId")
        assertEquals("PENDING", JSONObject(httpGet("$baseUrl/api/auth/status?requestId=$reqId1").second).getString("status"))

        // Approve on phone -> emits 5-digit PIN
        val challenge1 = server.approvePendingRequest(reqId1)
        assertNotNull(challenge1)
        assertEquals(5, challenge1!!.code5.length)
        assertEquals("AWAITING_CODE", JSONObject(httpGet("$baseUrl/api/auth/status?requestId=$reqId1").second).getString("status"))

        // 4. Exhaust 5 wrong PIN guesses -> invalidates challenge with 403 TOO_MANY_ATTEMPTS
        val wrongGuess = if (challenge1.code5 == "00000") "99999" else "00000"
        repeat(4) {
            val fail = httpPostJson(
                "$baseUrl/api/auth/verify",
                JSONObject().put("requestId", reqId1).put("code", wrongGuess).toString()
            )
            assertEquals(401, fail.first)
        }
        val fifthFail = httpPostJson(
            "$baseUrl/api/auth/verify",
            JSONObject().put("requestId", reqId1).put("code", wrongGuess).toString()
        )
        assertEquals(403, fifthFail.first)
        assertEquals("TOO_MANY_ATTEMPTS", JSONObject(fifthFail.second).getString("error"))

        // 5. Fresh request + valid 5-digit PIN issues Bearer token and authorizes /api/state
        val req2 = httpPostJson("$baseUrl/api/auth/request", "{}")
        val reqId2 = JSONObject(req2.second).getString("requestId")
        val challenge2 = server.approvePendingRequest(reqId2)!!
        val verifyOk = httpPostJson(
            "$baseUrl/api/auth/verify",
            JSONObject().put("requestId", reqId2).put("code", challenge2.code5).toString()
        )
        assertEquals(200, verifyOk.first)
        val token = JSONObject(verifyOk.second).getString("token")
        assertTrue(token.length >= 32)
        assertEquals(1, server.activeSessionCount.value)

        // 6. Authenticated /api/state returns 200, redacts locked scheduled letter body, and exposes synced portal fields
        val stateRes = httpGet("$baseUrl/api/state", bearerToken = token)
        assertEquals(200, stateRes.first)
        assertFalse(
            "Locked scheduled partner letter body must not leak to browser",
            stateRes.second.contains("TOP_SECRET_SCHEDULED_BODY")
        )
        val stateJson = JSONObject(stateRes.second)
        assertEquals("بيننا", stateJson.getString("appTitle"))
        assertTrue(stateJson.has("homeCovers"))
        assertTrue(stateJson.has("holidayCountries"))
        assertTrue(stateJson.has("availableHolidayCountries"))
        assertTrue(stateJson.has("holidays"))
        assertTrue(stateJson.has("alertSettings"))
        assertTrue(stateJson.has("deviceInfo"))
        assertTrue(stateJson.has("appVersion"))
        assertTrue(stateJson.optString("aboutAppDescription").isNotBlank())
        assertEquals(1, stateJson.getJSONArray("availableHolidayCountries").length())
        assertEquals("EG", stateJson.getJSONArray("availableHolidayCountries").getJSONObject(0).getString("code"))
        assertTrue(stateJson.getJSONObject("me").has("gender"))
        assertTrue(stateJson.getJSONObject("partner").has("customNickname"))

        // 7. Path traversal on /api/media returns 404
        val traversal = httpGet("$baseUrl/api/media?type=chat&id=../../etc/passwd", bearerToken = token)
        assertEquals(404, traversal.first)

        // 7b. Full-app browser endpoints require auth and succeed with valid Bearer token
        val profileNoAuth = httpPostJson(
            "$baseUrl/api/profile/update",
            JSONObject().put("mood", "😊").toString()
        )
        assertEquals(401, profileNoAuth.first)
        val profileOk = httpPostJson(
            "$baseUrl/api/profile/update",
            JSONObject()
                .put("mood", "😍")
                .put("themeMode", "ROSE_DARK")
                .put("gender", "MALE")
                .put("partnerCustomNickname", "حبيبتي")
                .toString(),
            bearerToken = token
        )
        assertEquals(200, profileOk.first)
        val letterOk = httpPostJson(
            "$baseUrl/api/letter/send",
            JSONObject().put("title", "Miss You").put("body", "Always together").toString(),
            bearerToken = token
        )
        assertEquals(200, letterOk.first)
        val albumOk = httpPostJson(
            "$baseUrl/api/album/save",
            JSONObject().put("name", "Weekend Trip").toString(),
            bearerToken = token
        )
        assertEquals(200, albumOk.first)
        val holidayOk = httpPostJson(
            "$baseUrl/api/calendar/holidays",
            JSONObject().put("countryCode", "EG").toString(),
            bearerToken = token
        )
        assertEquals(200, holidayOk.first)
        val pinOk = httpPostJson(
            "$baseUrl/api/calendar/pin",
            JSONObject().put("id", "special_1").toString(),
            bearerToken = token
        )
        assertEquals(200, pinOk.first)
        val settingsOk = httpPostJson(
            "$baseUrl/api/settings/update",
            JSONObject()
                .put("temperatureUnit", "F")
                .put("notifyChat", true)
                .put("notifyCalls", true)
                .put("notifyCalendar", false)
                .put("notifyHeartPulse", true)
                .put("loginAlertEnabled", true)
                .put("previewDayCountInNotif", false)
                .toString(),
            bearerToken = token
        )
        assertEquals(200, settingsOk.first)

        // 8. Revoke invalidates active session immediately
        server.revokeAllSessionsAndPending()
        assertEquals(0, server.activeSessionCount.value)
        assertEquals(401, httpGet("$baseUrl/api/state", bearerToken = token).first)
    }

    @Test
    fun webPortal_englishModeAndExtendedCallbacks_useBaynanaTitleAndForwardChanges() {
        var capturedGender: String? = null
        var capturedPartnerNick: String? = null
        var capturedCountry: String? = null
        var capturedPinId: String? = null
        var capturedTempUnit: String? = null

        val enServer = LocalWebPortalServer(
            context = context,
            scope = scope,
            db = db,
            prefs = prefs,
            isAppLockedProvider = { false },
            isPartnerOnlineProvider = { true },
            isArabicProvider = { false },
            onSendChatText = {},
            onSendHeartPulse = {},
            onSaveNote = { _, _, _ -> },
            onSaveCalendarEvent = { _, _, _ -> },
            onUpdateExtendedProfile = { gender, partnerNick ->
                capturedGender = gender
                capturedPartnerNick = partnerNick
            },
            onToggleHolidayCountry = { code -> capturedCountry = code },
            onPinSpecialDay = { id -> capturedPinId = id },
            onUpdateAlertSettings = { _, _, _, _, _, _, tempUnit ->
                capturedTempUnit = tempUnit
            }
        )

        try {
            enServer.start(preferredPort = 0)
            val deadline = System.currentTimeMillis() + 5_000L
            while (!enServer.isRunning.value && System.currentTimeMillis() < deadline) {
                Thread.sleep(25)
            }
            assertTrue(enServer.isRunning.value)
            val baseUrl = "http://127.0.0.1:${enServer.serverPort.value}"

            val htmlRes = httpGet("$baseUrl/app")
            assertEquals(200, htmlRes.first)
            assertTrue(htmlRes.second.contains("<title>Baynana</title>"))

            val reqId = JSONObject(httpPostJson("$baseUrl/api/auth/request", "{}").second).getString("requestId")
            val challenge = enServer.approvePendingRequest(reqId)!!
            val token = JSONObject(
                httpPostJson(
                    "$baseUrl/api/auth/verify",
                    JSONObject().put("requestId", reqId).put("code", challenge.code5).toString()
                ).second
            ).getString("token")

            val stateJson = JSONObject(httpGet("$baseUrl/api/state", bearerToken = token).second)
            assertEquals("Baynana", stateJson.getString("appTitle"))

            assertEquals(
                200,
                httpPostJson(
                    "$baseUrl/api/profile/update",
                    JSONObject().put("gender", "FEMALE").put("partnerCustomNickname", "My Love").toString(),
                    bearerToken = token
                ).first
            )
            assertEquals("FEMALE", capturedGender)
            assertEquals("My Love", capturedPartnerNick)

            assertEquals(
                400,
                httpPostJson(
                    "$baseUrl/api/calendar/holidays",
                    JSONObject().put("countryCode", "SA").toString(),
                    bearerToken = token
                ).first
            )
            assertEquals(
                200,
                httpPostJson(
                    "$baseUrl/api/calendar/holidays",
                    JSONObject().put("countryCode", "EG").toString(),
                    bearerToken = token
                ).first
            )
            assertEquals("EG", capturedCountry)

            assertEquals(
                200,
                httpPostJson(
                    "$baseUrl/api/calendar/pin",
                    JSONObject().put("id", "anniv_1").toString(),
                    bearerToken = token
                ).first
            )
            assertEquals("anniv_1", capturedPinId)

            assertEquals(
                200,
                httpPostJson(
                    "$baseUrl/api/settings/update",
                    JSONObject().put("temperatureUnit", "F").toString(),
                    bearerToken = token
                ).first
            )
            assertEquals("F", capturedTempUnit)
        } finally {
            enServer.stop()
        }
    }

    @Test
    fun cryptoManager_enforcesPersistentPinLockoutAfterFiveFailures() {
        val crypto = CryptoManager(context)
        crypto.clearAllCryptoData()
        crypto.savePinHash("2468")
        assertEquals(0L, crypto.getPinLockoutRemainingMs())

        repeat(5) {
            assertFalse(crypto.verifyPin("0000"))
        }
        assertTrue("Lockout window must be active after 5 wrong PINs", crypto.getPinLockoutRemainingMs() > 0L)
        assertFalse("Correct PIN must remain blocked during active lockout", crypto.verifyPin("2468"))

        crypto.resetPinLockout()
        assertEquals(0L, crypto.getPinLockoutRemainingMs())
        assertTrue("Valid PIN succeeds after lockout reset", crypto.verifyPin("2468"))
    }

    @Test
    fun webPortal_qrAuthorize_persistsTrustedDeviceAcrossRestart_andSupportsResume() {
        server.start(preferredPort = 0)
        val deadline = System.currentTimeMillis() + 5_000L
        while (!server.isRunning.value && System.currentTimeMillis() < deadline) {
            Thread.sleep(25)
        }
        assertTrue(server.isRunning.value)
        val baseUrl1 = "http://127.0.0.1:${server.serverPort.value}"

        val req = httpPostJson("$baseUrl1/api/auth/request", "{}")
        assertEquals(200, req.first)
        val reqId = JSONObject(req.second).getString("requestId")

        val qrRes = httpGet("$baseUrl1/api/auth/qr.svg?requestId=$reqId")
        assertEquals(200, qrRes.first)
        assertTrue(qrRes.second.startsWith("<svg"))

        assertTrue(server.authorizeRequestDirectly(reqId))
        val statusRes = JSONObject(httpGet("$baseUrl1/api/auth/status?requestId=$reqId").second)
        assertEquals("AUTHORIZED", statusRes.getString("status"))
        val token = statusRes.getString("token")
        assertTrue(token.length >= 32)

        Thread.sleep(150) // allow async trusted-device DataStore write

        // Simulate app lock/restart or browser refresh while keeping trusted device
        server.stop()
        server.start(preferredPort = 0)
        val deadline2 = System.currentTimeMillis() + 5_000L
        while (!server.isRunning.value && System.currentTimeMillis() < deadline2) {
            Thread.sleep(25)
        }
        val baseUrl2 = "http://127.0.0.1:${server.serverPort.value}"

        val resumeOk = httpPostJson(
            "$baseUrl2/api/auth/resume",
            JSONObject().put("token", token).toString()
        )
        assertEquals(200, resumeOk.first)
        assertTrue(JSONObject(resumeOk.second).getBoolean("ok"))

        val stateAfterResume = httpGet("$baseUrl2/api/state", bearerToken = token)
        assertEquals(200, stateAfterResume.first)

        // Revoking the device hash blocks resume and API calls
        val devices = runBlocking {
            prefs.settingsFlow.first().trustedWebDevices
        }
        assertTrue("TrustedWebDevice should be persisted", devices.isNotEmpty())
        server.revokeTokenHash(devices.first().tokenHash)
        assertEquals(401, httpGet("$baseUrl2/api/state", bearerToken = token).first)
    }

    @Test
    fun webPortal_alwaysOnRemainsAccessibleWhenAppLocked_includesCallHistory_andFiresBrowserCallbacks() {
        var capturedApprovalReq: WebApprovalRequest? = null
        var capturedNewLogin: TrustedWebDevice? = null

        val alwaysOnServer = LocalWebPortalServer(
            context = context,
            scope = scope,
            db = db,
            prefs = prefs,
            isAppLockedProvider = { true },
            isPartnerOnlineProvider = { true },
            isArabicProvider = { true },
            onSendChatText = {},
            onSendHeartPulse = {},
            onSaveNote = { _, _, _ -> },
            onSaveCalendarEvent = { _, _, _ -> },
            onBrowserApprovalRequested = { req -> capturedApprovalReq = req },
            onNewBrowserLogin = { dev -> capturedNewLogin = dev }
        )

        try {
            runBlocking {
                db.chatDao().upsert(
                    ChatMessageEntity(
                        id = "call_hist_1",
                        senderId = "ME",
                        msgType = "CALL",
                        text = "ANSWERED|01:25|VOICE",
                        status = "DELIVERED",
                        epochDay = 20500L,
                        createdAt = System.currentTimeMillis()
                    )
                )
            }

            alwaysOnServer.start(preferredPort = 0)
            val deadline = System.currentTimeMillis() + 5_000L
            while (!alwaysOnServer.isRunning.value && System.currentTimeMillis() < deadline) {
                Thread.sleep(25)
            }
            assertTrue(alwaysOnServer.isRunning.value)
            val baseUrl = "http://127.0.0.1:${alwaysOnServer.serverPort.value}"

            val reqRes = httpPostJson("$baseUrl/api/auth/request", "{}")
            assertEquals(200, reqRes.first)
            val reqId = JSONObject(reqRes.second).getString("requestId")
            assertNotNull("Approval callback must fire on /api/auth/request", capturedApprovalReq)
            assertEquals(reqId, capturedApprovalReq!!.requestId)

            val challenge = alwaysOnServer.approvePendingRequest(reqId)!!
            val verifyRes = httpPostJson(
                "$baseUrl/api/auth/verify",
                JSONObject().put("requestId", reqId).put("code", challenge.code5).toString()
            )
            assertEquals(200, verifyRes.first)
            val token = JSONObject(verifyRes.second).getString("token")
            val loginDeadline = System.currentTimeMillis() + 2_000L
            while (capturedNewLogin == null && System.currentTimeMillis() < loginDeadline) {
                Thread.sleep(20)
            }
            assertNotNull("New browser login callback must fire after verification", capturedNewLogin)

            val resumeRes = httpPostJson(
                "$baseUrl/api/auth/resume",
                JSONObject().put("token", token).toString()
            )
            assertEquals("Always-on portal must resume even when phone UI is locked", 200, resumeRes.first)

            val stateRes = httpGet("$baseUrl/api/state", bearerToken = token)
            assertEquals("Always-on portal must serve /api/state when locked", 200, stateRes.first)
            assertTrue(stateRes.second.contains("CALL"))
            assertTrue(stateRes.second.contains("ANSWERED|01:25|VOICE"))
            val stateObj = JSONObject(stateRes.second)
            assertTrue(stateObj.has("callLogs"))
            assertEquals(1, stateObj.getJSONArray("callLogs").length())

            val callLogsRes = httpGet("$baseUrl/api/call-logs", bearerToken = token)
            assertEquals(200, callLogsRes.first)
            assertEquals(1, JSONObject(callLogsRes.second).getJSONArray("callLogs").length())
        } finally {
            alwaysOnServer.stop()
        }
    }

    @Test
    fun webPortal_forwardsChatEditAndCallLogDeletionCallbacks() {
        var editedPair: Pair<String, String>? = null
        var deletedCallIds: List<String>? = null

        val parityServer = LocalWebPortalServer(
            context = context,
            scope = scope,
            db = db,
            prefs = prefs,
            isAppLockedProvider = { false },
            isPartnerOnlineProvider = { true },
            isArabicProvider = { false },
            onSendChatText = {},
            onSendHeartPulse = {},
            onSaveNote = { _, _, _ -> },
            onSaveCalendarEvent = { _, _, _ -> },
            onEditChatMessage = { id, newText -> editedPair = id to newText },
            onDeleteCallLogs = { ids -> deletedCallIds = ids }
        )

        try {
            parityServer.start(preferredPort = 0)
            val deadline = System.currentTimeMillis() + 5_000L
            while (!parityServer.isRunning.value && System.currentTimeMillis() < deadline) {
                Thread.sleep(25)
            }
            val baseUrl = "http://127.0.0.1:${parityServer.serverPort.value}"
            val reqId = JSONObject(httpPostJson("$baseUrl/api/auth/request", "{}").second).getString("requestId")
            val challenge = parityServer.approvePendingRequest(reqId)!!
            val token = JSONObject(
                httpPostJson(
                    "$baseUrl/api/auth/verify",
                    JSONObject().put("requestId", reqId).put("code", challenge.code5).toString()
                ).second
            ).getString("token")

            val editRes = httpPostJson(
                "$baseUrl/api/chat/action",
                JSONObject().put("action", "edit").put("id", "msg_42").put("text", "Edited from browser").toString(),
                bearerToken = token
            )
            assertEquals(200, editRes.first)
            assertEquals("msg_42" to "Edited from browser", editedPair)

            val delCallsRes = httpPostJson(
                "$baseUrl/api/call-logs/delete",
                JSONObject().put("ids", org.json.JSONArray(listOf("call_a", "call_b"))).toString(),
                bearerToken = token
            )
            assertEquals(200, delCallsRes.first)
            assertEquals(listOf("call_a", "call_b"), deletedCallIds)
        } finally {
            parityServer.stop()
        }
    }

    @Test
    fun webPortal_forwardsMemoryActionsAndDatedUploads_andIncludesAddedToAlbumText() {
        var capturedUpload: Triple<String, String, Long>? = null // album, caption, storyEpochDay
        var uploadedPath: String? = null
        var assignedAlbum: Pair<List<String>, String>? = null
        var removedFromAlbumIds: List<String>? = null
        var favoriteBatch: Pair<List<String>, Boolean>? = null
        var commentedBatch: Pair<List<String>, String>? = null
        var chatFavBatch: Pair<List<String>, Boolean>? = null
        var editedMemoryMeta: List<Any?>? = null

        val memServer = LocalWebPortalServer(
            context = context,
            scope = scope,
            db = db,
            prefs = prefs,
            isAppLockedProvider = { false },
            isPartnerOnlineProvider = { true },
            isArabicProvider = { true },
            onSendChatText = {},
            onSendHeartPulse = {},
            onSaveNote = { _, _, _ -> },
            onSaveCalendarEvent = { _, _, _ -> },
            onAddMemoryWithDate = { filePath, _, albumName, caption, storyEpochDay ->
                uploadedPath = filePath
                capturedUpload = Triple(albumName, caption, storyEpochDay)
            },
            onAssignMemoriesToAlbum = { ids, albumName -> assignedAlbum = ids to albumName },
            onRemoveMemoriesFromAlbum = { ids -> removedFromAlbumIds = ids },
            onSetMemoriesFavorite = { ids, fav -> favoriteBatch = ids to fav },
            onUpdateMemoriesCaption = { ids, caption -> commentedBatch = ids to caption },
            onSetChatMessagesFavorite = { ids, fav -> chatFavBatch = ids to fav },
            onUpdateMemoryMetaWithImage = { id, caption, albumName, epochDay, editedImagePath ->
                editedMemoryMeta = listOf(id, caption, albumName, epochDay, editedImagePath)
            }
        )

        try {
            runBlocking<Unit> {
                db.memoryPhotoDao().upsert(
                    MemoryPhotoEntity(
                        id = "mem_state_1",
                        storyDateEpochDay = 20500L,
                        albumName = "Our Trip",
                        caption = "Beach sunset",
                        localImagePath = "",
                        isFavorite = true,
                        createdAt = 1_700_000_000_000L,
                        updatedAt = 1_700_005_000_000L
                    )
                )
            }

            memServer.start(preferredPort = 0)
            val deadline = System.currentTimeMillis() + 5_000L
            while (!memServer.isRunning.value && System.currentTimeMillis() < deadline) {
                Thread.sleep(25)
            }
            val baseUrl = "http://127.0.0.1:${memServer.serverPort.value}"
            val reqId = JSONObject(httpPostJson("$baseUrl/api/auth/request", "{}").second).getString("requestId")
            val challenge = memServer.approvePendingRequest(reqId)!!
            val token = JSONObject(
                httpPostJson(
                    "$baseUrl/api/auth/verify",
                    JSONObject().put("requestId", reqId).put("code", challenge.code5).toString()
                ).second
            ).getString("token")

            val stateJson = JSONObject(httpGet("$baseUrl/api/state", bearerToken = token).second)
            val memories = stateJson.getJSONArray("memories")
            assertEquals(1, memories.length())
            val memObj = memories.getJSONObject(0)
            assertEquals(20500L, memObj.getLong("storyDateEpochDay"))
            assertEquals(1_700_000_000_000L, memObj.getLong("createdAt"))
            assertEquals(1_700_005_000_000L, memObj.getLong("updatedAt"))
            assertTrue(memObj.getString("addedToAlbumText").isNotBlank())

            val b64 = android.util.Base64.encodeToString(byteArrayOf(1, 2, 3, 4), android.util.Base64.NO_WRAP)
            val uploadRes = httpPostJson(
                "$baseUrl/api/memory/upload",
                JSONObject()
                    .put("fileName", "photo.jpg")
                    .put("mimeType", "image/jpeg")
                    .put("albumName", "Alexandria")
                    .put("caption", "Morning coffee")
                    .put("storyEpochDay", 20512L)
                    .put("base64", b64)
                    .toString(),
                bearerToken = token
            )
            assertEquals(200, uploadRes.first)
            assertEquals(Triple("Alexandria", "Morning coffee", 20512L), capturedUpload)

            assertEquals(
                200,
                httpPostJson(
                    "$baseUrl/api/memory/action",
                    JSONObject()
                        .put("action", "assign_album")
                        .put("ids", org.json.JSONArray(listOf("m1", "m2")))
                        .put("albumName", "Summer")
                        .toString(),
                    bearerToken = token
                ).first
            )
            assertEquals(listOf("m1", "m2") to "Summer", assignedAlbum)

            assertEquals(
                200,
                httpPostJson(
                    "$baseUrl/api/memory/action",
                    JSONObject()
                        .put("action", "remove_from_album")
                        .put("ids", org.json.JSONArray(listOf("m1")))
                        .toString(),
                    bearerToken = token
                ).first
            )
            assertEquals(listOf("m1"), removedFromAlbumIds)

            assertEquals(
                200,
                httpPostJson(
                    "$baseUrl/api/memory/action",
                    JSONObject()
                        .put("action", "set_favorite")
                        .put("ids", org.json.JSONArray(listOf("m1", "m3")))
                        .put("favorite", false)
                        .toString(),
                    bearerToken = token
                ).first
            )
            assertEquals(listOf("m1", "m3") to false, favoriteBatch)

            assertEquals(
                200,
                httpPostJson(
                    "$baseUrl/api/memory/action",
                    JSONObject()
                        .put("action", "comment")
                        .put("ids", org.json.JSONArray(listOf("m2")))
                        .put("caption", "Best day")
                        .toString(),
                    bearerToken = token
                ).first
            )
            assertEquals(listOf("m2") to "Best day", commentedBatch)

            assertEquals(
                200,
                httpPostJson(
                    "$baseUrl/api/chat/action",
                    JSONObject()
                        .put("action", "favorite")
                        .put("ids", org.json.JSONArray(listOf("c1", "c2")))
                        .put("favorite", true)
                        .toString(),
                    bearerToken = token
                ).first
            )
            assertEquals(listOf("c1", "c2") to true, chatFavBatch)

            assertEquals(
                200,
                httpPostJson(
                    "$baseUrl/api/memory/edit",
                    JSONObject()
                        .put("id", "mem_state_1")
                        .put("caption", "Updated sunset")
                        .put("storyEpochDay", 20515L)
                        .put("base64", b64)
                        .toString(),
                    bearerToken = token
                ).first
            )
            val meta = requireNotNull(editedMemoryMeta)
            assertEquals("mem_state_1", meta[0])
            assertEquals("Updated sunset", meta[1])
            assertEquals("Our Trip", meta[2])
            assertEquals(20515L, meta[3])
            val editedPath = requireNotNull(meta[4] as? String)
            assertTrue(java.io.File(editedPath).exists())
            java.io.File(editedPath).delete()
        } finally {
            uploadedPath?.let { java.io.File(it).delete() }
            memServer.stop()
        }
    }

    private fun httpGet(url: String, bearerToken: String? = null): Pair<Int, String> {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 3000
            readTimeout = 3000
            setRequestProperty("User-Agent", "RobolectricBrowser/1.0 Chrome/120.0")
            if (bearerToken != null) {
                setRequestProperty("Authorization", "Bearer $bearerToken")
            }
        }
        val code = conn.responseCode
        val stream = if (code >= 400) conn.errorStream else conn.inputStream
        val body = stream?.use { BufferedReader(InputStreamReader(it, Charsets.UTF_8)).readText() }.orEmpty()
        conn.disconnect()
        return code to body
    }

    private fun httpPostJson(url: String, jsonBody: String, bearerToken: String? = null): Pair<Int, String> {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = 3000
            readTimeout = 3000
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
            setRequestProperty("User-Agent", "RobolectricBrowser/1.0 Chrome/120.0")
            if (bearerToken != null) {
                setRequestProperty("Authorization", "Bearer $bearerToken")
            }
            outputStream.use { it.write(jsonBody.toByteArray(Charsets.UTF_8)) }
        }
        val code = conn.responseCode
        val stream = if (code >= 400) conn.errorStream else conn.inputStream
        val body = stream?.use { BufferedReader(InputStreamReader(it, Charsets.UTF_8)).readText() }.orEmpty()
        conn.disconnect()
        return code to body
    }
}
