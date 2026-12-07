package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.core.crypto.CryptoManager
import com.example.core.web.LocalWebPortalServer
import com.example.data.db.BaynanaDatabase
import com.example.data.db.LoveLetterEntity
import com.example.data.prefs.AppPreferencesStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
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

        // 1. HTML SPA contains Desktop / Computer Mode controls and safe DOM rendering
        val homeRes = httpGet("$baseUrl/")
        assertEquals(200, homeRes.first)
        assertTrue(homeRes.second.contains("desktop-mode"))
        assertTrue(homeRes.second.contains("layoutToggleBtn"))
        assertTrue(homeRes.second.contains("desktopSidebar"))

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

        // 6. Authenticated /api/state returns 200 and redacts locked scheduled letter body
        val stateRes = httpGet("$baseUrl/api/state", bearerToken = token)
        assertEquals(200, stateRes.first)
        assertFalse(
            "Locked scheduled partner letter body must not leak to browser",
            stateRes.second.contains("TOP_SECRET_SCHEDULED_BODY")
        )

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
            JSONObject().put("mood", "😍").put("themeMode", "ROSE_DARK").toString(),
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

        // 8. Revoke invalidates active session immediately
        server.revokeAllSessionsAndPending()
        assertEquals(0, server.activeSessionCount.value)
        assertEquals(401, httpGet("$baseUrl/api/state", bearerToken = token).first)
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
