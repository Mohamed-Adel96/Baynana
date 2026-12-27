package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.core.crypto.CryptoManager
import com.example.core.crypto.QrCodeUtils
import com.example.core.p2p.SyncPacket
import com.example.core.service.BaynanaNotificationHelper
import com.example.core.time.EpochDayUtils
import com.example.core.time.HolidayCatalog
import com.example.core.weather.EgyptWeatherService
import com.example.core.web.LocalWebPortalServer
import com.example.data.prefs.AppPreferencesStore
import com.example.ui.components.SafeEmojiCatalog
import com.example.ui.screens.formatDetailedWeatherTemp
import com.example.ui.screens.formatHeaderWeatherRange
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.flow.first
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("Baynana", appName)
  }

  @Test
  fun `emoji catalog is comprehensive and excludes forbidden flags`() {
    val all = SafeEmojiCatalog.allEmojis
    assertTrue("Expected full multi-category emoji catalog", all.size > 200)
    assertFalse("Israel flag must never appear", all.contains("\uD83C\uDDEE\uD83C\uDDF1"))
    assertFalse("Rainbow pride flag must never appear", all.contains("\uD83C\uDFF3\uFE0F\u200D\uD83C\uDF08"))
    assertFalse("Rainbow flag variant must never appear", all.contains("\uD83C\uDFF3\u200D\uD83C\uDF08"))
    assertFalse("Trans pride flag must never appear", all.contains("\uD83C\uDFF3\uFE0F\u200D\u26A7\uFE0F"))
    assertFalse("Trans flag variant must never appear", all.contains("\uD83C\uDFF3\u200D\u26A7"))
    assertTrue("Egypt flag should be present", all.contains("\uD83C\uDDEA\uD83C\uDDEC"))
    assertTrue("Palestine flag should be present", all.contains("\uD83C\uDDF5\uD83C\uDDF8"))
  }

  @Test
  fun `weather display shows clean current temperature without min-max arrows or labels`() {
    val dayHeader = formatHeaderWeatherRange(tempC = 24.0, maxC = 29.0, minC = 14.0, unit = "C", isDaytime = true)
    assertEquals("24°C", dayHeader)

    val nightHeader = formatHeaderWeatherRange(tempC = 16.0, maxC = 29.0, minC = 14.0, unit = "C", isDaytime = false)
    assertEquals("16°C", nightHeader)

    val dayDetailed = formatDetailedWeatherTemp(
      tempC = 24.0,
      maxC = 29.0,
      minC = 14.0,
      unit = "C",
      isDaytime = true,
      isArabic = true
    )!!
    assertEquals("24°C", dayDetailed)
    assertFalse("Must not show العظمى label", dayDetailed.contains("العظمى"))
    assertFalse("Must not show up/down arrows", dayDetailed.contains("↑") || dayDetailed.contains("↓"))

    val nightDetailed = formatDetailedWeatherTemp(
      tempC = 16.0,
      maxC = 29.0,
      minC = 14.0,
      unit = "C",
      isDaytime = false,
      isArabic = true
    )!!
    assertEquals("16°C", nightDetailed)
    assertFalse("Must not show الصغرى label", nightDetailed.contains("الصغرى"))
    assertFalse("Must not show up/down arrows", nightDetailed.contains("↑") || nightDetailed.contains("↓"))
  }

  @Test
  fun `google weather html parser extracts temp condition and hi-lo`() {
    val sampleHtml = """
      <html><body>
        <span id="wob_tm">27</span>
        <span id="wob_dc">Mostly Sunny</span>
        <div class="wob_t" style="display:inline">31</div>
        <div class="wob_t" style="display:inline">18</div>
      </body></html>
    """.trimIndent()
    val parsed = EgyptWeatherService.parseGoogleWeatherHtml(sampleHtml)
    assertNotNull(parsed)
    assertEquals(27.0, parsed!!.tempCelsius, 0.01)
    assertEquals(31.0, parsed.tempMaxCelsius!!, 0.01)
    assertEquals(18.0, parsed.tempMinCelsius!!, 0.01)
    assertEquals("غائم جزئياً", parsed.conditionAr)
  }

  @Test
  fun `offline unpair preserves pending partner key across wipe and roundtrips notice`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val crypto = CryptoManager(context)
    crypto.savePendingUnpairPartnerKey("PARTNER_PUB_KEY_ABC")
    crypto.clearAllCryptoData(preservePendingUnpairPartnerKey = "PARTNER_PUB_KEY_ABC")
    assertEquals("PARTNER_PUB_KEY_ABC", crypto.getPendingUnpairPartnerKey())

    val moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
    val adapter = moshi.adapter(SyncPacket::class.java)
    val pkt = SyncPacket(
      packetId = "pkt_1",
      type = "UNPAIR_NOTICE",
      senderDeviceId = "dev_1",
      unpairNotice = true
    )
    val decoded = adapter.fromJson(adapter.toJson(pkt))
    assertNotNull(decoded)
    assertEquals("UNPAIR_NOTICE", decoded!!.type)
    assertTrue(decoded.unpairNotice)
  }

  @Test
  fun `intro video center crop matrix fills screen without black bars`() {
    val tallMatrix = com.example.ui.screens.computeCenterCropMatrix(
      viewWidth = 1080,
      viewHeight = 2400,
      videoWidth = 1080,
      videoHeight = 1920
    )
    val values = FloatArray(9)
    tallMatrix.getValues(values)
    assertEquals(1.25f, values[android.graphics.Matrix.MSCALE_X], 0.01f)
    assertEquals(1.0f, values[android.graphics.Matrix.MSCALE_Y], 0.01f)

    val wideMatrix = com.example.ui.screens.computeCenterCropMatrix(
      viewWidth = 1920,
      viewHeight = 1080,
      videoWidth = 1080,
      videoHeight = 1920
    )
    val wideVals = FloatArray(9)
    wideMatrix.getValues(wideVals)
    assertEquals(1.0f, wideVals[android.graphics.Matrix.MSCALE_X], 0.01f)
    assertTrue("Height should scale up to cover wide screen", wideVals[android.graphics.Matrix.MSCALE_Y] > 3.0f)
  }

  @Test
  fun `intro video playback speed is 1_50x and scales watchdog duration`() {
    assertEquals(1.50f, com.example.ui.screens.INTRO_PLAYBACK_SPEED, 0.001f)
    assertEquals(6_666, com.example.ui.screens.computeScaledVideoDurationMs(10_000))
    assertEquals(4_666, com.example.ui.screens.computeScaledVideoDurationMs(7_000))
  }

  @Test
  fun `baynanaDatabase migrates v1 and v2 to v3 cleanly`(): Unit = kotlinx.coroutines.runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val dbName = "test_migration_${System.nanoTime()}.db"
    val rawFile = context.getDatabasePath(dbName)
    rawFile.parentFile?.mkdirs()

    val sqlite = android.database.sqlite.SQLiteDatabase.openOrCreateDatabase(rawFile, null)
    sqlite.execSQL(
      "CREATE TABLE IF NOT EXISTS chat_messages (id TEXT NOT NULL PRIMARY KEY, senderId TEXT NOT NULL, msgType TEXT NOT NULL, text TEXT NOT NULL, stickerId TEXT, localFilePath TEXT, mediaName TEXT, replyToId TEXT, status TEXT NOT NULL, recalled INTEGER NOT NULL, isFavorite INTEGER NOT NULL, epochDay INTEGER NOT NULL, createdAt INTEGER NOT NULL)"
    )
    sqlite.execSQL(
      "CREATE TABLE IF NOT EXISTS love_letters (id TEXT NOT NULL PRIMARY KEY, senderId TEXT NOT NULL, senderName TEXT NOT NULL, title TEXT NOT NULL, body TEXT NOT NULL, stationeryId TEXT NOT NULL, musicTrackId TEXT NOT NULL, deliverAt INTEGER NOT NULL, isOpened INTEGER NOT NULL, createdAt INTEGER NOT NULL)"
    )
    sqlite.execSQL(
      "CREATE TABLE IF NOT EXISTS memory_photos (id TEXT NOT NULL PRIMARY KEY, storyDateEpochDay INTEGER NOT NULL, albumName TEXT NOT NULL, caption TEXT NOT NULL, localImagePath TEXT NOT NULL, createdAt INTEGER NOT NULL, updatedAt INTEGER NOT NULL)"
    )
    sqlite.execSQL(
      "CREATE TABLE IF NOT EXISTS shared_notes (id TEXT NOT NULL PRIMARY KEY, title TEXT NOT NULL, content TEXT NOT NULL, mode TEXT NOT NULL, authorId TEXT NOT NULL, displayEpochDay INTEGER NOT NULL, updatedAt INTEGER NOT NULL)"
    )
    sqlite.execSQL(
      "CREATE TABLE IF NOT EXISTS calendar_items (id TEXT NOT NULL PRIMARY KEY, kind TEXT NOT NULL, title TEXT NOT NULL, notes TEXT NOT NULL, epochDay INTEGER NOT NULL, timeMinutes INTEGER NOT NULL, countFromDayOne INTEGER NOT NULL, repeatAnnually INTEGER NOT NULL, showOnHome INTEGER NOT NULL, colorTag TEXT NOT NULL, updatedAt INTEGER NOT NULL)"
    )
    sqlite.execSQL(
      "CREATE TABLE IF NOT EXISTS activity_notifications (id TEXT NOT NULL PRIMARY KEY, kind TEXT NOT NULL, titleAr TEXT NOT NULL, titleEn TEXT NOT NULL, bodyAr TEXT NOT NULL, bodyEn TEXT NOT NULL, isRead INTEGER NOT NULL, createdAt INTEGER NOT NULL)"
    )
    sqlite.execSQL(
      "CREATE TABLE IF NOT EXISTS pending_sync_queue (id TEXT NOT NULL PRIMARY KEY, action TEXT NOT NULL, itemId TEXT NOT NULL, jsonBody TEXT NOT NULL, createdAt INTEGER NOT NULL)"
    )
    sqlite.execSQL(
      "INSERT INTO shared_notes (id, title, content, mode, authorId, displayEpochDay, updatedAt) VALUES ('n1', 'Hello', 'World', 'TOGETHER', 'ME', 100, 1000)"
    )
    sqlite.version = 1
    sqlite.close()

    val upgradedDb = androidx.room.Room.databaseBuilder(
      context,
      com.example.data.db.BaynanaDatabase::class.java,
      dbName
    )
      .allowMainThreadQueries()
      .addMigrations(
        com.example.data.db.BaynanaDatabase.MIGRATION_1_2,
        com.example.data.db.BaynanaDatabase.MIGRATION_2_3,
        com.example.data.db.BaynanaDatabase.MIGRATION_3_4,
        com.example.data.db.BaynanaDatabase.MIGRATION_4_5,
        com.example.data.db.BaynanaDatabase.MIGRATION_5_6
      )
      .fallbackToDestructiveMigration(dropAllTables = true)
      .build()

    val notes = upgradedDb.sharedNoteDao().getAllNotes()
    assertEquals(1, notes.size)
    assertEquals("n1", notes.first().id)

    // Verify v5 mediaItemsJson column works after migration
    upgradedDb.chatDao().upsert(
      com.example.data.db.ChatMessageEntity(
        id = "batch_mig_1",
        senderId = "ME",
        msgType = "MEDIA_BATCH",
        text = "Caption",
        mediaItemsJson = "[]",
        epochDay = 20500L,
        createdAt = 1234L
      )
    )
    assertEquals("[]", upgradedDb.chatDao().getById("batch_mig_1")?.mediaItemsJson)
    // Verify v6 memory_photos.addedBy column works after migration
    upgradedDb.memoryPhotoDao().upsert(
      com.example.data.db.MemoryPhotoEntity(
        id = "mem_mig_1",
        storyDateEpochDay = 20500L,
        albumName = "Photos",
        caption = "Test",
        localImagePath = "/tmp/test.jpg",
        addedBy = "PARTNER",
        createdAt = 1234L,
        updatedAt = 1234L
      )
    )
    assertEquals("PARTNER", upgradedDb.memoryPhotoDao().getAllMemories().firstOrNull { it.id == "mem_mig_1" }?.addedBy)
    upgradedDb.close()
    rawFile.delete()
  }

  @Test
  fun `mainActivity coldLaunch renders without crashing`() {
    val controller = org.robolectric.Robolectric.buildActivity(MainActivity::class.java).setup()
    org.robolectric.shadows.ShadowLooper.idleMainLooper()
    val activity = controller.get()
    assertNotNull(activity)
    assertFalse("MainActivity must remain active after launch", activity.isFinishing)
    assertFalse("MainActivity must not be destroyed after launch", activity.isDestroyed)
    controller.pause().stop().destroy()
  }

  @Test
  fun `walkthrough logo heart path builds expected non-empty bounds`() {
    val heart = com.example.ui.screens.buildBaynanaLogoHeartPath(width = 154f, height = 146f)
    val bounds = heart.getBounds()
    assertTrue("Heart path width must span canvas", bounds.width > 140f)
    assertTrue("Heart path height must span canvas", bounds.height > 135f)
  }

  @Test
  fun `web portal uses clean default port 7272 and builds valid qr svg`() {
    assertEquals(7272, LocalWebPortalServer.DEFAULT_WEB_PORT)
    val svg = QrCodeUtils.generateQrSvg("BAYNANA_WEB:abc123")
    assertTrue(svg.startsWith("<svg"))
    assertTrue(svg.contains("<rect"))
    assertTrue(svg.contains("<path"))
    assertTrue(svg.endsWith("</svg>"))
  }

  @Test
  fun `special day 24h anchor keeps days at 0 across midnight until full 24h elapsed`() {
    val tz = java.util.TimeZone.getDefault()
    val cal = java.util.Calendar.getInstance(tz).apply {
      clear()
      set(2026, java.util.Calendar.JUNE, 10, 23, 30, 0)
    }
    val pairedAtMs = cal.timeInMillis
    val epochDay = EpochDayUtils.millisToLocalEpochDay(pairedAtMs, tz)

    val afterMidnightMs = pairedAtMs + 35L * 60_000L // 00:05 next day
    val todayAfterMidnight = EpochDayUtils.millisToLocalEpochDay(afterMidnightMs, tz)
    val before24h = EpochDayUtils.computeSpecialDayCounter(
      epochDay = epochDay,
      countFromDayOne = true,
      repeatAnnually = false,
      todayEpochDay = todayAfterMidnight,
      anchorTimestampMs = pairedAtMs,
      nowMillis = afterMidnightMs
    )
    assertEquals(0L, before24h.days)
    assertFalse(before24h.isCountdown)

    val afterFullDayMs = pairedAtMs + EpochDayUtils.MILLIS_PER_DAY + 60_000L
    val todayAfterFullDay = EpochDayUtils.millisToLocalEpochDay(afterFullDayMs, tz)
    val at24h = EpochDayUtils.computeSpecialDayCounter(
      epochDay = epochDay,
      countFromDayOne = true,
      repeatAnnually = false,
      todayEpochDay = todayAfterFullDay,
      anchorTimestampMs = pairedAtMs,
      nowMillis = afterFullDayMs
    )
    assertEquals(1L, at24h.days)
    assertFalse(at24h.isCountdown)
  }

  @Test
  fun `holiday catalog provides Egypt holidays and Valentine dates only`() {
    assertEquals(listOf("EG"), HolidayCatalog.availableCountries.map { it.code })

    val eg = HolidayCatalog.holidaysForYear(2026, setOf("EG"))
    assertTrue(eg.any { it.titleEn.contains("Sham El-Nessim") })
    assertTrue(eg.any { it.titleEn.contains("Armed Forces Day") })
    assertTrue(eg.any { it.titleEn.contains("Global Valentine") })
    assertTrue(eg.any { it.titleEn.contains("Egyptian Valentine") })

    val eg2027 = HolidayCatalog.holidaysForYear(2027, setOf("EG"))
    assertTrue(eg2027.any { it.titleAr == "أحد السعف" })
    assertEquals(3, eg2027.count { it.titleAr == "البصخة المقدسة" })
    assertTrue(eg2027.any { it.titleAr == "خميس العهد" })
    assertTrue(eg2027.any { it.titleAr == "سبت النور" })
    assertFalse(eg2027.any { it.titleAr.contains("خميس الأسرار") || it.titleAr.contains("السبت المقدس") })

    val excluded = HolidayCatalog.holidaysForYear(2026, linkedSetOf("SA", "AE", "INTL"))
    assertTrue("SA, AE, and INTL holidays must not be present", excluded.isEmpty())
  }

  @Test
  fun `preferences store restricts holiday countries to Egypt and persists alert settings`(): Unit = kotlinx.coroutines.runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val prefs = AppPreferencesStore(context)
    prefs.clearAllData()

    prefs.toggleHolidayCountry("SA")
    prefs.toggleHolidayCountry("AE")
    val afterUnsupported = prefs.settingsFlow.first().holidayCountries
    assertEquals(setOf("EG"), afterUnsupported)

    prefs.toggleHolidayCountry("EG")
    assertTrue(prefs.settingsFlow.first().holidayCountries.isEmpty())

    prefs.toggleHolidayCountry("EG")
    assertEquals(setOf("EG"), prefs.settingsFlow.first().holidayCountries)

    prefs.setAlertSettings(
      notifyChat = false,
      notifyCalls = true,
      notifyCalendar = false,
      notifyHeartPulse = true,
      loginAlertEnabled = false
    )
    val settings = prefs.settingsFlow.first()
    assertFalse(settings.notifyChat)
    assertTrue(settings.notifyCalls)
    assertFalse(settings.notifyCalendar)
    assertTrue(settings.notifyHeartPulse)
    assertFalse(settings.loginAlertEnabled)
  }

  @Test
  fun `foreground notification includes browser portal url and screen sharing status`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val helper = BaynanaNotificationHelper(context)
    val webNotif = helper.buildForegroundServiceNotification(
      isArabic = true,
      webAccessEnabled = true,
      webUrl = "http://192.168.1.10:7272",
      isScreenSharing = false
    )
    val webTitle = webNotif.extras.getCharSequence(android.app.Notification.EXTRA_TITLE)?.toString().orEmpty()
    val webText = webNotif.extras.getCharSequence(android.app.Notification.EXTRA_TEXT)?.toString().orEmpty()
    assertTrue("Notification title should not be blank", webTitle.isNotBlank())
    assertTrue("Web server notification text should include active web URL", webText.contains("http://192.168.1.10:7272"))

    val shareNotif = helper.buildForegroundServiceNotification(
      isArabic = true,
      webAccessEnabled = false,
      webUrl = null,
      isScreenSharing = true
    )
    val shareTitle = shareNotif.extras.getCharSequence(android.app.Notification.EXTRA_TITLE)?.toString().orEmpty()
    assertTrue("Screen share notification title should mention screen sharing", shareTitle.contains("مشاركة الشاشة"))
  }

  @Test
  fun `voice call engine uses 24kHz HD wideband sample rate and 20ms frame size`() {
    assertEquals(24_000, com.example.core.audio.VoiceCallEngine.SAMPLE_RATE)
    assertEquals(960, com.example.core.audio.VoiceCallEngine.FRAME_BYTES)
  }

  @Test
  fun `epochDayUtils formats 12h AM-PM times zodiac signs and localizes locations`() {
    assertEquals("06:30 م", EpochDayUtils.formatTimeMinutes(18 * 60 + 30, isArabic = true))
    assertEquals("06:30 PM", EpochDayUtils.formatTimeMinutes(18 * 60 + 30, isArabic = false))
    assertEquals("12:05 ص", EpochDayUtils.formatTimeMinutes(5, isArabic = true))

    val libraDay = EpochDayUtils.ymdToEpochDay(1996, java.util.Calendar.OCTOBER, 10)
    val zodiac = EpochDayUtils.getZodiacSign(libraDay)
    assertNotNull(zodiac)
    assertEquals("libra", zodiac!!.id)
    assertEquals("الميزان", zodiac.nameAr)

    val locEn = com.example.core.weather.EgyptLocationsCatalog.localizeLocationLabel(
      rawLabel = "حلوان، القاهرة",
      isArabic = false
    )
    assertEquals("Helwan, Cairo", locEn)
  }

  @Test
  fun `baynanaDatabase separates call logs from chat and supports editMessageText`(): Unit = kotlinx.coroutines.runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val db = androidx.room.Room.inMemoryDatabaseBuilder(
      context,
      com.example.data.db.BaynanaDatabase::class.java
    ).allowMainThreadQueries().build()

    db.chatDao().upsert(
      com.example.data.db.ChatMessageEntity(
        id = "msg_1",
        senderId = "ME",
        msgType = "TEXT",
        text = "Original",
        epochDay = 20500L,
        createdAt = 1000L
      )
    )
    db.chatDao().upsert(
      com.example.data.db.ChatMessageEntity(
        id = "call_1",
        senderId = "ME",
        msgType = "CALL",
        text = "ANSWERED|02:10|VIDEO",
        epochDay = 20500L,
        createdAt = 2000L
      )
    )

    val chatOnly = db.chatDao().observeMessages().first()
    val callOnly = db.chatDao().observeCallLogs().first()
    assertEquals(1, chatOnly.size)
    assertEquals("msg_1", chatOnly.first().id)
    assertEquals(1, callOnly.size)
    assertEquals("call_1", callOnly.first().id)

    db.chatDao().editMessageText("msg_1", "Updated text", 3000L)
    val edited = db.chatDao().observeMessages().first().first()
    assertEquals("Updated text", edited.text)
    assertTrue(edited.isEdited)
    assertEquals(3000L, edited.editedAt)

    db.close()
  }

  @Test
  fun `baynanaBackgroundService enters foreground cleanly before stopping when web access is off`(): Unit = kotlinx.coroutines.runBlocking {
    val app = ApplicationProvider.getApplicationContext<BaynanaApplication>()
    app.container.prefsStore.clearAllData()
    app.container.prefsStore.setOnboardingCompleted(true)
    app.container.prefsStore.setWebAccessEnabled(false)
    // Wait briefly so container.settingsSnapshot catches up before onStartCommand
    kotlinx.coroutines.delay(150)

    val controller = org.robolectric.Robolectric.buildService(com.example.core.service.BaynanaBackgroundService::class.java)
    val service = controller.create().get()
    val startMode = service.onStartCommand(android.content.Intent(app, com.example.core.service.BaynanaBackgroundService::class.java), 0, 1)
    assertEquals(android.app.Service.START_NOT_STICKY, startMode)
    val shadowService = org.robolectric.Shadows.shadowOf(service as android.app.Service)
    assertNotNull("Service must post foreground notification immediately on start", shadowService.lastForegroundNotification)

    // Allow IO settings verification coroutine to post stopSelf() back on Main looper
    kotlinx.coroutines.delay(250)
    org.robolectric.shadows.ShadowLooper.idleMainLooper()
    assertTrue("Service should stop itself when web access and screen sharing are both disabled", shadowService.isStoppedBySelf)
    controller.destroy()
  }

  @Test
  fun `baynanaBackgroundService stays running when web access is enabled after onboarding`(): Unit = kotlinx.coroutines.runBlocking {
    val app = ApplicationProvider.getApplicationContext<BaynanaApplication>()
    app.container.prefsStore.clearAllData()
    app.container.prefsStore.setOnboardingCompleted(true)
    app.container.prefsStore.setWebAccessEnabled(true)
    kotlinx.coroutines.delay(200)

    val controller = org.robolectric.Robolectric.buildService(com.example.core.service.BaynanaBackgroundService::class.java)
    val service = controller.create().get()
    val startMode = service.onStartCommand(android.content.Intent(app, com.example.core.service.BaynanaBackgroundService::class.java), 0, 1)
    assertEquals(android.app.Service.START_STICKY, startMode)

    val shadowService = org.robolectric.Shadows.shadowOf(service as android.app.Service)
    assertNotNull("Foreground notification must be active for browser mode", shadowService.lastForegroundNotification)
    assertFalse("Service must stay alive while web portal is enabled", shadowService.isStoppedBySelf)
    app.container.webPortal.stop()
    controller.destroy()
  }

  @Test
  fun `mainActivity launch after profile setup does not crash or start background service when web access is off`(): Unit = kotlinx.coroutines.runBlocking {
    val app = ApplicationProvider.getApplicationContext<BaynanaApplication>()
    app.container.prefsStore.clearAllData()
    app.container.prefsStore.completeOnboardingProfile(
      myName = "Radwa",
      gender = "FEMALE",
      age = 26,
      birthdayEpochDay = null,
      governorate = "القاهرة",
      city = "مدينة نصر",
      avatarPath = null
    )
    kotlinx.coroutines.delay(150)

    val controller = org.robolectric.Robolectric.buildActivity(MainActivity::class.java).setup()
    org.robolectric.shadows.ShadowLooper.idleMainLooper()
    val activity = controller.get()
    assertNotNull(activity)
    assertFalse("MainActivity must stay open after profile setup", activity.isFinishing)
    assertFalse("MainActivity must not be destroyed after profile setup", activity.isDestroyed)

    val startedService = org.robolectric.Shadows.shadowOf(app).peekNextStartedService()
    assertFalse(
      "BaynanaBackgroundService must not be started when webAccessEnabled is false",
      startedService?.component?.className == com.example.core.service.BaynanaBackgroundService::class.java.name
    )
    controller.pause().stop().destroy()
  }

  @Test
  fun `media batch sends as single message and supports partial and full item deletion`(): Unit = kotlinx.coroutines.runBlocking {
    val app = ApplicationProvider.getApplicationContext<BaynanaApplication>()
    val container = app.container
    container.db.chatDao().clearAll()

    val f1 = java.io.File(app.filesDir, "test_batch_1.jpg").apply { writeBytes(byteArrayOf(1, 2, 3, 4)) }
    val f2 = java.io.File(app.filesDir, "test_batch_2.jpg").apply { writeBytes(byteArrayOf(5, 6, 7, 8)) }
    val f3 = java.io.File(app.filesDir, "test_batch_3.mp4").apply { writeBytes(byteArrayOf(9, 10, 11, 12)) }

    container.sendMediaBatchInChat(
      items = listOf(f1.absolutePath to false, f2.absolutePath to false, f3.absolutePath to true),
      caption = "  Our trip  "
    )
    kotlinx.coroutines.delay(250)

    val messages = container.db.chatDao().observeMessages().first()
    assertEquals(1, messages.size)
    val msg = messages.first()
    assertEquals("MEDIA_BATCH", msg.msgType)
    assertEquals("Our trip", msg.text)
    val attachments = com.example.core.chat.ChatMediaBatchUtils.parseAttachments(msg.mediaItemsJson)
    assertEquals(3, attachments.size)
    assertFalse(attachments[0].isVideo)
    assertTrue(attachments[2].isVideo)

    // Delete 1 item -> still MEDIA_BATCH with 2 items
    container.deleteBatchMediaItems(msg.id, setOf(attachments[0].id))
    kotlinx.coroutines.delay(200)
    val afterOneDelete = container.db.chatDao().getById(msg.id)
    assertNotNull(afterOneDelete)
    assertEquals("MEDIA_BATCH", afterOneDelete!!.msgType)
    val remainingTwo = com.example.core.chat.ChatMediaBatchUtils.parseAttachments(afterOneDelete.mediaItemsJson)
    assertEquals(2, remainingTwo.size)

    // Delete 2nd item -> collapses to single VIDEO message with surviving caption
    container.deleteBatchMediaItems(msg.id, setOf(remainingTwo[0].id))
    kotlinx.coroutines.delay(200)
    val collapsed = container.db.chatDao().getById(msg.id)
    assertNotNull(collapsed)
    assertEquals("VIDEO", collapsed!!.msgType)
    assertEquals(f3.absolutePath, collapsed.localFilePath)
    assertEquals("Our trip", collapsed.text)

    // Delete last item -> removes whole message
    container.deleteBatchMediaItems(msg.id, setOf(remainingTwo[1].id))
    kotlinx.coroutines.delay(200)
    assertEquals(0, container.db.chatDao().observeMessages().first().size)

    f1.delete()
    f2.delete()
    f3.delete()
  }

  @Test
  fun `large offline sync payload offloads to pending_sync file`(): Unit = kotlinx.coroutines.runBlocking {
    val app = ApplicationProvider.getApplicationContext<BaynanaApplication>()
    val container = app.container
    container.db.pendingSyncDao().clearAll()

    val hugeJson = "{\"data\":\"" + "a".repeat(510_000) + "\"}"
    container.p2p.sendEncryptedAction("CHAT", "huge_msg_1", hugeJson, enqueueIfOffline = true)
    kotlinx.coroutines.delay(250)

    val pending = container.db.pendingSyncDao().getPending()
    val entry = pending.firstOrNull { it.itemId == "huge_msg_1" }
    assertNotNull("Large payload must be queued in pending_sync", entry)
    assertTrue(
      "Large jsonBody should offload to @FILE: path",
      entry!!.jsonBody.startsWith("@FILE:")
    )
    val offloadedFile = java.io.File(entry.jsonBody.removePrefix("@FILE:"))
    assertTrue("Offloaded payload file must exist on disk", offloadedFile.exists())
    assertEquals(hugeJson.length.toLong(), offloadedFile.length())

    offloadedFile.delete()
    container.db.pendingSyncDao().clearAll()
  }

  @Test
  fun `partner online presence persists when backgrounded and read receipt requires foreground chat`(): Unit = kotlinx.coroutines.runBlocking {
    val backgroundState = com.example.core.p2p.P2pUiState(
      isConnected = true,
      isVerifiedSession = true,
      isPartnerForeground = false
    )
    assertTrue("Partner must remain online when connected even in background", backgroundState.isPartnerOnline)

    val app = ApplicationProvider.getApplicationContext<BaynanaApplication>()
    val container = app.container
    container.db.chatDao().clearAll()
    container.db.pendingSyncDao().clearAll()

    container.db.chatDao().upsert(
      com.example.data.db.ChatMessageEntity(
        id = "partner_msg_receipt_1",
        senderId = "PARTNER",
        msgType = "TEXT",
        text = "Miss you",
        status = "DELIVERED",
        epochDay = 20500L,
        createdAt = 5000L
      )
    )

    // App backgrounded even with chat route active -> must stay DELIVERED
    container.p2p.onAppBackgrounded()
    container.p2p.setChatScreenActive(true)
    kotlinx.coroutines.delay(150)
    assertEquals("DELIVERED", container.db.chatDao().getById("partner_msg_receipt_1")?.status)

    // App foregrounded on Home (chat inactive) -> must stay DELIVERED
    container.p2p.setChatScreenActive(false)
    container.p2p.onAppForegrounded()
    kotlinx.coroutines.delay(150)
    assertEquals("DELIVERED", container.db.chatDao().getById("partner_msg_receipt_1")?.status)

    // App foregrounded AND Chat active -> flushes READ receipt & queues READ ACK
    container.p2p.setChatScreenActive(true)
    kotlinx.coroutines.delay(250)
    assertEquals("READ", container.db.chatDao().getById("partner_msg_receipt_1")?.status)
    val ackPending = container.db.pendingSyncDao().getPending()
      .firstOrNull { it.action == com.example.core.p2p.P2pSessionManager.ACTION_ACK && it.itemId == "partner_msg_receipt_1" }
    assertNotNull("READ acknowledgement must be emitted when viewing chat in foreground", ackPending)
    assertTrue(ackPending!!.jsonBody.contains("READ"))

    container.p2p.setChatScreenActive(false)
    container.db.pendingSyncDao().clearAll()
    container.db.chatDao().clearAll()
  }

  @Test
  fun `zodiac drawables resolve cleanly for all 12 signs and all 3 theme variants`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val signIds = listOf(
      "aries", "taurus", "gemini", "cancer", "leo", "virgo",
      "libra", "scorpio", "sagittarius", "capricorn", "aquarius", "pisces"
    )
    for (variant in com.example.ui.theme.AppThemeVariant.entries) {
      val seenResIds = mutableSetOf<Int>()
      for (signId in signIds) {
        val resId = com.example.ui.components.resolveZodiacDrawableRes(signId, variant)
        assertTrue("Drawable resource must be valid for $signId / $variant", resId != 0)
        assertTrue("Drawable resource must be unique per sign/variant ($signId / $variant)", seenResIds.add(resId))
        val bytes = context.resources.openRawResource(resId).use { it.readBytes() }
        assertTrue("PNG resource must be non-empty for $signId / $variant", bytes.size > 1000)
      }
    }
  }

  @Test
  fun `preferences store roundtrips Burgundy theme mode`(): Unit = kotlinx.coroutines.runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val prefs = AppPreferencesStore(context)
    prefs.clearAllData()
    prefs.setThemeMode(com.example.ui.theme.ThemeMode.BURGUNDY)
    assertEquals(com.example.ui.theme.ThemeMode.BURGUNDY, prefs.settingsFlow.first().themeMode)
  }

  @Test
  fun `sticker catalog loads all 120 webp stickers in ar and en alongside legacy stickers`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val all = com.example.ui.stickers.RomanticStickerCatalog.ensureLoaded(context)
    val assetStickers = all.filter { it.assetPathAr != null && it.assetPathEn != null }
    assertEquals("Expected 120 Baynana WebP stickers", 120, assetStickers.size)

    val staticCount = assetStickers.count { it.packId == com.example.ui.stickers.RomanticStickerCatalog.PACK_BAYNANA_STATIC }
    val animCount = assetStickers.count { it.packId == com.example.ui.stickers.RomanticStickerCatalog.PACK_BAYNANA_ANIMATED }
    assertEquals(60, staticCount)
    assertEquals(60, animCount)

    // Verify every single ar and en WebP asset opens non-empty
    for (stk in assetStickers) {
      val arBytes = context.assets.open(stk.assetPathAr!!).use { it.readBytes() }
      val enBytes = context.assets.open(stk.assetPathEn!!).use { it.readBytes() }
      assertTrue("AR WebP missing or empty for ${stk.id}", arBytes.size > 100)
      assertTrue("EN WebP missing or empty for ${stk.id}", enBytes.size > 100)
    }

    // Legacy stickers preserved
    assertNotNull(com.example.ui.stickers.RomanticStickerCatalog.findById("stk_love_you"))
    assertNotNull(com.example.ui.stickers.RomanticStickerCatalog.findById("emo_beating_heart"))
    assertNotNull(com.example.ui.stickers.RomanticStickerCatalog.findById("001"))
    assertNotNull(com.example.ui.stickers.RomanticStickerCatalog.findById("120"))

    // Suggestions work in Arabic & English
    val arMatches = com.example.ui.stickers.RomanticStickerCatalog.suggestForInput("أهلاً")
    val enMatches = com.example.ui.stickers.RomanticStickerCatalog.suggestForInput("Hello")
    assertTrue("Arabic keyword should suggest asset sticker", arMatches.isNotEmpty())
    assertTrue("English keyword should suggest asset sticker", enMatches.isNotEmpty())
  }

  @Test
  fun `preferences store enables new Baynana sticker packs by default`(): Unit = kotlinx.coroutines.runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val prefs = AppPreferencesStore(context)
    prefs.clearAllData()
    val enabled = prefs.settingsFlow.first().enabledStickerPacks
    assertTrue(com.example.ui.stickers.RomanticStickerCatalog.PACK_BAYNANA_ANIMATED in enabled)
    assertTrue(com.example.ui.stickers.RomanticStickerCatalog.PACK_BAYNANA_STATIC in enabled)
    assertTrue("hearts" in enabled)
  }

  @Test
  fun `preferences store roundtrips Romantic Day theme mode and zodiac count matches 4 variants`(): Unit = kotlinx.coroutines.runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val prefs = AppPreferencesStore(context)
    prefs.clearAllData()
    prefs.setThemeMode(com.example.ui.theme.ThemeMode.ROMANTIC_DAY)
    assertEquals(com.example.ui.theme.ThemeMode.ROMANTIC_DAY, prefs.settingsFlow.first().themeMode)
    assertEquals(4, com.example.ui.theme.AppThemeVariant.entries.size)
  }

  @Test
  fun `chat url extractor detects http and www links and strips trailing punctuation`() {
    val text = "شوف الرابط ده https://example.com/path?a=1! وكمان www.baynana.app/hello)."
    val ranges = com.example.ui.screens.extractChatUrlRanges(text)
    assertEquals(2, ranges.size)
    assertEquals("https://example.com/path?a=1", ranges[0].second)
    assertEquals("https://example.com/path?a=1", ranges[0].third)
    assertEquals("www.baynana.app/hello", ranges[1].second)
    assertEquals("https://www.baynana.app/hello", ranges[1].third)
    assertEquals(
      "http://plain.example.org",
      com.example.ui.screens.normalizeExternalChatUrl("http://plain.example.org")
    )
  }

  @Test
  fun `egyptian holidays include both valentine dates and ics parser extracts vevents`() {
    val eg = HolidayCatalog.holidaysForYear(2026, setOf("EG"))
    assertTrue("EG holidays must include Feb 14 Valentine", eg.any { it.titleAr.contains("عيد الحب العالمي") })
    assertTrue("EG holidays must include Nov 4 Egyptian Valentine", eg.any { it.titleAr.contains("عيد الحب المصري") })

    val sampleIcs = """
      BEGIN:VCALENDAR
      VERSION:2.0
      BEGIN:VEVENT
      DTSTART;VALUE=DATE:20260723
      SUMMARY:عيد ثورة 23 يوليو
      END:VEVENT
      END:VCALENDAR
    """.trimIndent()
    val parsed = HolidayCatalog.parseGoogleCalendarIcs(sampleIcs)
    assertEquals(1, parsed.size)
    assertEquals("عيد ثورة 23 يوليو", parsed.first().second)
  }

  @Test
  fun `preferences store roundtrips Romantic Auto theme mode`(): Unit = kotlinx.coroutines.runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val prefs = AppPreferencesStore(context)
    prefs.clearAllData()
    prefs.setThemeMode(com.example.ui.theme.ThemeMode.ROMANTIC_AUTO)
    assertEquals(com.example.ui.theme.ThemeMode.ROMANTIC_AUTO, prefs.settingsFlow.first().themeMode)
  }

  @Test
  fun `private relay url validator accepts http-https and rejects unsafe schemes`() {
    assertEquals(
      "https://relay.example.com",
      com.example.core.p2p.PrivateRelayClient.normalizeAndValidateBaseUrl("  https://relay.example.com/ ")
    )
    assertEquals(
      "http://10.147.20.10:8787",
      com.example.core.p2p.PrivateRelayClient.normalizeAndValidateBaseUrl("http://10.147.20.10:8787///")
    )
    assertEquals(
      "http://100.64.12.5:8787",
      com.example.core.p2p.PrivateRelayClient.normalizeAndValidateBaseUrl("http://100.64.12.5:8787")
    )
    assertEquals(
      "http://[::1]:8787",
      com.example.core.p2p.PrivateRelayClient.normalizeAndValidateBaseUrl("http://[::1]:8787/")
    )
    assertEquals(null, com.example.core.p2p.PrivateRelayClient.normalizeAndValidateBaseUrl("http://relay.example.com"))
    assertEquals(null, com.example.core.p2p.PrivateRelayClient.normalizeAndValidateBaseUrl("https://user:pass@relay.example.com"))
    assertEquals(null, com.example.core.p2p.PrivateRelayClient.normalizeAndValidateBaseUrl("https://relay.example.com?token=abc"))
    assertEquals(null, com.example.core.p2p.PrivateRelayClient.normalizeAndValidateBaseUrl("https://relay.example.com#frag"))
    assertEquals(null, com.example.core.p2p.PrivateRelayClient.normalizeAndValidateBaseUrl("https://relay.example.com:99999"))
    assertEquals(null, com.example.core.p2p.PrivateRelayClient.normalizeAndValidateBaseUrl("https://relay.example.com/../admin"))
    assertEquals(null, com.example.core.p2p.PrivateRelayClient.normalizeAndValidateBaseUrl("http://010.0.0.1:8787"))
    assertEquals(null, com.example.core.p2p.PrivateRelayClient.normalizeAndValidateBaseUrl("https://relay.example.com\r\nEvil: 1"))
    assertEquals(null, com.example.core.p2p.PrivateRelayClient.normalizeAndValidateBaseUrl(""))
    assertEquals(null, com.example.core.p2p.PrivateRelayClient.normalizeAndValidateBaseUrl("javascript:alert(1)"))
    assertEquals(null, com.example.core.p2p.PrivateRelayClient.normalizeAndValidateBaseUrl("file:///etc/passwd"))
    assertEquals(null, com.example.core.p2p.PrivateRelayClient.normalizeAndValidateBaseUrl("ftp://example.com"))
    assertEquals(null, com.example.core.p2p.PrivateRelayClient.normalizeAndValidateBaseUrl("https://"))
  }

  @Test
  fun `private relay client blocks redirects rejects control char tokens and ships hardened script`() {
    val targetHit = java.util.concurrent.atomic.AtomicBoolean(false)
    val targetServer = java.net.ServerSocket(0, 5, java.net.InetAddress.getByName("127.0.0.1"))
    val redirectServer = java.net.ServerSocket(0, 5, java.net.InetAddress.getByName("127.0.0.1"))
    val running = java.util.concurrent.atomic.AtomicBoolean(true)

    val targetThread = Thread {
      while (running.get() && !targetServer.isClosed) {
        val sock = runCatching { targetServer.accept() }.getOrNull() ?: break
        targetHit.set(true)
        runCatching {
          sock.use {
            val resp = "HTTP/1.1 200 OK\r\nContent-Length: 11\r\nConnection: close\r\n\r\n{\"ok\":true}"
            it.getOutputStream().write(resp.toByteArray(Charsets.US_ASCII))
            it.getOutputStream().flush()
          }
        }
      }
    }
    val redirectThread = Thread {
      while (running.get() && !redirectServer.isClosed) {
        val sock = runCatching { redirectServer.accept() }.getOrNull() ?: break
        runCatching {
          sock.use {
            val loc = "http://127.0.0.1:${targetServer.localPort}/api/v1/relay/health"
            val resp = "HTTP/1.1 302 Found\r\nLocation: $loc\r\nContent-Length: 0\r\nConnection: close\r\n\r\n"
            it.getOutputStream().write(resp.toByteArray(Charsets.US_ASCII))
            it.getOutputStream().flush()
          }
        }
      }
    }
    targetThread.start()
    redirectThread.start()
    try {
      val baseUrl = "http://127.0.0.1:${redirectServer.localPort}"
      val redirectResult = com.example.core.p2p.PrivateRelayClient.checkHealth(baseUrl, "secret_tok")
      assertTrue(redirectResult.isFailure)
      assertTrue(redirectResult.exceptionOrNull()?.message.orEmpty().contains("Redirects blocked"))
      assertFalse("Relay client must not follow redirects and leak Bearer tokens", targetHit.get())

      val badTokenResult = com.example.core.p2p.PrivateRelayClient.checkHealth(baseUrl, "tok\r\nX-Injected: 1")
      assertTrue(badTokenResult.isFailure)

      val script = com.example.core.p2p.PrivateRelayClient.SELF_HOSTED_RELAY_REFERENCE_SCRIPT
      assertTrue(script.contains("crypto.timingSafeEqual"))
      assertTrue(script.contains("Object.create(null)"))
      assertTrue(script.contains("X-Content-Type-Options"))
      assertTrue(script.contains("Cache-Control"))
      assertTrue(script.contains("fs.renameSync(tmpFile, STORE_FILE)"))
      assertTrue(script.contains("MAX_PER_MAILBOX"))
    } finally {
      running.set(false)
      runCatching { redirectServer.close() }
      runCatching { targetServer.close() }
      redirectThread.join(1000)
      targetThread.join(1000)
    }
  }

  @Test
  fun `preferences store defaults private relay off and roundtrips keystore token and config`(): Unit =
    kotlinx.coroutines.runBlocking {
      val context = ApplicationProvider.getApplicationContext<Context>()
      val prefs = AppPreferencesStore(context)
      prefs.clearAllData()
      val initial = prefs.settingsFlow.first()
      assertFalse("Private relay must be disabled by default", initial.privateRelayEnabled)
      assertEquals("", initial.privateRelayUrl)

      prefs.setPrivateRelayConfig(enabled = true, url = "https://relay.example.com")
      val updated = prefs.settingsFlow.first()
      assertTrue(updated.privateRelayEnabled)
      assertEquals("https://relay.example.com", updated.privateRelayUrl)

      val crypto = CryptoManager(context)
      crypto.savePrivateRelayToken("super-secret-relay-token-123")
      assertEquals("super-secret-relay-token-123", crypto.getPrivateRelayToken())
      crypto.savePrivateRelayToken("")
      assertEquals("", crypto.getPrivateRelayToken())
    }

  @Test
  fun `reconnect backoff saves battery in background while staying responsive in foreground`() {
    // Connected background uses 75s instead of 15s
    assertEquals(
      75_000L,
      com.example.core.p2p.computeReconnectSleepMs(
        isConnected = true,
        isVerifiedSession = true,
        hasSasPrompt = false,
        hasSavedPartner = true,
        isAppForeground = false,
        isPairingUiActive = false,
        inCall = false,
        offlineLoopCount = 0
      )
    )
    // Connected in foreground stays 15s
    assertEquals(
      15_000L,
      com.example.core.p2p.computeReconnectSleepMs(
        isConnected = true,
        isVerifiedSession = true,
        hasSasPrompt = false,
        hasSavedPartner = true,
        isAppForeground = true,
        isPairingUiActive = false,
        inCall = false,
        offlineLoopCount = 0
      )
    )
    // Offline background scales up to 300s (5 minutes)
    assertEquals(
      20_000L,
      com.example.core.p2p.computeReconnectSleepMs(
        isConnected = false,
        isVerifiedSession = false,
        hasSasPrompt = false,
        hasSavedPartner = true,
        isAppForeground = false,
        isPairingUiActive = false,
        inCall = false,
        offlineLoopCount = 0
      )
    )
    assertEquals(
      300_000L,
      com.example.core.p2p.computeReconnectSleepMs(
        isConnected = false,
        isVerifiedSession = false,
        hasSasPrompt = false,
        hasSavedPartner = true,
        isAppForeground = false,
        isPairingUiActive = false,
        inCall = false,
        offlineLoopCount = 4
      )
    )
    // Active pairing UI stays responsive at 4s
    assertEquals(
      4_000L,
      com.example.core.p2p.computeReconnectSleepMs(
        isConnected = false,
        isVerifiedSession = false,
        hasSasPrompt = false,
        hasSavedPartner = true,
        isAppForeground = false,
        isPairingUiActive = true,
        inCall = false,
        offlineLoopCount = 4
      )
    )
  }

  @Test
  fun `private relay client performs e2ee push pull and ack without exposing plaintext`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val aliceCrypto = CryptoManager(context)
    val aliceKp = aliceCrypto.getOrCreateIdentityKeyPair()
    val aliceEcSpec = (aliceKp.public as java.security.interfaces.ECPublicKey).params
    val bobKp = java.security.KeyPairGenerator.getInstance("EC").apply {
      initialize(aliceEcSpec)
    }.generateKeyPair()
    val alicePub = aliceCrypto.getPublicKeyBase64()
    val bobPub = android.util.Base64.encodeToString(bobKp.public.encoded, android.util.Base64.NO_WRAP)

    val aliceSessionKey = aliceCrypto.deriveSharedSessionKey(bobPub)
    // Compute Bob's perspective shared key via ECDH
    val bobKa = javax.crypto.KeyAgreement.getInstance("ECDH").apply {
      init(bobKp.private)
      doPhase(
        java.security.KeyFactory.getInstance("EC").generatePublic(
          java.security.spec.X509EncodedKeySpec(android.util.Base64.decode(alicePub, android.util.Base64.NO_WRAP))
        ),
        true
      )
    }
    val bobRawSecret = bobKa.generateSecret()
    val aBytes = android.util.Base64.decode(alicePub, android.util.Base64.NO_WRAP)
    val bBytes = bobKp.public.encoded
    val ordered = if (alicePub <= bobPub) aBytes + bBytes else bBytes + aBytes
    val bobSessionKey = com.example.core.crypto.ParanoiaC4Cipher.hkdfSha512Expand(
      ikm = bobRawSecret,
      salt = "Baynana-C4-2048-E2EE-v2".toByteArray(Charsets.UTF_8),
      info = ordered,
      length = com.example.core.crypto.ParanoiaC4Cipher.MASTER_KEY_BYTES
    )

    val serverSocket = java.net.ServerSocket(0, 10, java.net.InetAddress.getByName("127.0.0.1"))
    val storedItems = java.util.concurrent.CopyOnWriteArrayList<org.json.JSONObject>()
    val expectedToken = "Bearer relay_secret_token"
    val running = java.util.concurrent.atomic.AtomicBoolean(true)

    val serverThread = Thread {
      while (running.get() && !serverSocket.isClosed) {
        val client = runCatching { serverSocket.accept() }.getOrNull() ?: break
        runCatching {
          client.use { sock ->
            val inp = sock.getInputStream()
            val reader = java.io.BufferedInputStream(inp)
            val headerBuf = java.io.ByteArrayOutputStream()
            var prev4 = 0
            while (true) {
              val b = reader.read()
              if (b == -1) break
              headerBuf.write(b)
              prev4 = ((prev4 shl 8) or (b and 0xFF))
              if (prev4 == 0x0D0A0D0A) break
            }
            val headerText = headerBuf.toString(Charsets.UTF_8.name())
            val lines = headerText.split("\r\n")
            val reqLine = lines.firstOrNull().orEmpty().split(" ")
            val method = reqLine.getOrNull(0).orEmpty()
            val pathWithQuery = reqLine.getOrNull(1).orEmpty()
            val headers = lines.drop(1).mapNotNull { line ->
              val idx = line.indexOf(':')
              if (idx > 0) line.substring(0, idx).trim().lowercase() to line.substring(idx + 1).trim() else null
            }.toMap()
            val contentLength = headers["content-length"]?.toIntOrNull() ?: 0
            val bodyBytes = ByteArray(contentLength)
            var off = 0
            while (off < contentLength) {
              val r = reader.read(bodyBytes, off, contentLength - off)
              if (r == -1) break
              off += r
            }
            val bodyStr = String(bodyBytes, 0, off, Charsets.UTF_8)
            val authOk = headers["authorization"] == expectedToken

            val (status, respJson) = if (!authOk) {
              "401 Unauthorized" to """{"error":"unauthorized"}"""
            } else if (method == "GET" && pathWithQuery.startsWith("/api/v1/relay/health")) {
              "200 OK" to """{"ok":true}"""
            } else if (method == "POST" && pathWithQuery == "/api/v1/relay/push") {
              storedItems.add(org.json.JSONObject(bodyStr))
              "200 OK" to """{"ok":true}"""
            } else if (method == "GET" && pathWithQuery.startsWith("/api/v1/relay/pull")) {
              val arr = org.json.JSONArray()
              storedItems.forEach { arr.put(it) }
              "200 OK" to org.json.JSONObject().put("items", arr).toString()
            } else if (method == "POST" && pathWithQuery == "/api/v1/relay/ack") {
              val ackObj = org.json.JSONObject(bodyStr)
              val ids = ackObj.getJSONArray("ids")
              val ackSet = (0 until ids.length()).map { ids.getString(it) }.toSet()
              storedItems.removeAll { it.getString("id") in ackSet }
              "200 OK" to """{"ok":true}"""
            } else {
              "404 Not Found" to """{"error":"not_found"}"""
            }

            val respBytes = respJson.toByteArray(Charsets.UTF_8)
            val respHeader = "HTTP/1.1 $status\r\nContent-Type: application/json\r\nContent-Length: ${respBytes.size}\r\nConnection: close\r\n\r\n"
            sock.getOutputStream().apply {
              write(respHeader.toByteArray(Charsets.US_ASCII))
              write(respBytes)
              flush()
            }
          }
        }
      }
    }
    serverThread.start()

    try {
      val baseUrl = "http://127.0.0.1:${serverSocket.localPort}"
      val token = "relay_secret_token"

      val healthFail = com.example.core.p2p.PrivateRelayClient.checkHealth(baseUrl, "wrong_token")
      assertTrue(healthFail.isFailure)

      val healthOk = com.example.core.p2p.PrivateRelayClient.checkHealth(baseUrl, token)
      assertTrue(healthOk.isSuccess)

      val mailboxId = aliceCrypto.computeRelayMailboxId(bobPub)
      val aliceTag = aliceCrypto.computeRelayTag(alicePub)
      val bobTag = aliceCrypto.computeRelayTag(bobPub)

      val secretMessage = "بحبك يا شريكي — رسالة سرية حتى والموبايل مقفول"
      val ciphertext = aliceCrypto.encryptString(secretMessage, aliceSessionKey)
      assertFalse("Ciphertext must never expose plaintext", ciphertext.contains("رسالة سرية"))

      val pushed = com.example.core.p2p.PrivateRelayClient.pushEnvelope(
        rawBaseUrl = baseUrl,
        authToken = token,
        envelope = com.example.core.p2p.RelayPushEnvelope(
          id = "env_1",
          mailboxId = mailboxId,
          senderTag = aliceTag,
          recipientTag = bobTag,
          encryptedPayload = ciphertext,
          createdAt = 1_700_000_000_000L
        )
      )
      assertTrue(pushed)
      assertEquals(1, storedItems.size)
      assertFalse("Relay store must not contain plaintext", storedItems.first().toString().contains("رسالة سرية"))

      val pulled = com.example.core.p2p.PrivateRelayClient.pullEnvelopes(
        rawBaseUrl = baseUrl,
        authToken = token,
        mailboxId = mailboxId,
        recipientTag = bobTag
      )
      assertEquals(1, pulled.size)
      val decrypted = String(
        com.example.core.crypto.ParanoiaC4Cipher.decryptC42048(
          android.util.Base64.decode(pulled.first().encryptedPayload, android.util.Base64.NO_WRAP),
          bobSessionKey
        ),
        Charsets.UTF_8
      )
      assertEquals(secretMessage, decrypted)

      val acked = com.example.core.p2p.PrivateRelayClient.ackEnvelopes(
        rawBaseUrl = baseUrl,
        authToken = token,
        mailboxId = mailboxId,
        recipientTag = bobTag,
        ids = listOf("env_1")
      )
      assertTrue(acked)
      assertTrue("Relay queue must be empty after ack", storedItems.isEmpty())
    } finally {
      running.set(false)
      runCatching { serverSocket.close() }
      serverThread.join(1000)
    }
  }

  @Test
  fun `encrypted app backup exports and restores complete chat history including media batches edits and settings`(): Unit = kotlinx.coroutines.runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val db = androidx.room.Room.inMemoryDatabaseBuilder(
      context,
      com.example.data.db.BaynanaDatabase::class.java
    ).allowMainThreadQueries().build()
    val prefs = AppPreferencesStore(context)
    prefs.clearAllData()
    val crypto = CryptoManager(context)
    val backupManager = com.example.data.backup.BackupAndTransferManager(context, db, prefs, crypto)

    val tempDir = java.io.File(context.cacheDir, "backup_test_${System.nanoTime()}").apply { mkdirs() }
    val backupFile = java.io.File(tempDir, "full_app.baynana")
    val coverFile = java.io.File(tempDir, "cover_src.jpg").apply { writeBytes(byteArrayOf(1, 2, 3, 4, 5)) }
    val batchPhotoFile = java.io.File(tempDir, "batch_photo.jpg").apply { writeBytes(byteArrayOf(10, 20, 30, 40)) }
    val batchVideoFile = java.io.File(tempDir, "batch_video.mp4").apply { writeBytes(byteArrayOf(50, 60, 70, 80)) }
    val memPhotoFile = java.io.File(tempDir, "memory_photo.jpg").apply { writeBytes(byteArrayOf(9, 8, 7, 6)) }

    try {
      prefs.updateMyProfile(
        displayName = "Omar",
        myNickname = "Omari",
        age = 27,
        governorate = "القاهرة",
        city = "المعادي",
        mood = "🥰",
        statusMessage = "مبسوط بوجودك",
        statusEmoji = "✨",
        gender = "M",
        partnerCustomNickname = "حبيبتي",
        weather = "☀️",
        locationLabel = "المعادي، القاهرة",
        birthdayEpochDay = 10000L,
        socialLinks = emptyList(),
        avatarPath = null
      )
      prefs.addHomeCoverEntry(
        com.example.data.prefs.HomeCoverEntry(id = "cov_1", path = coverFile.absolutePath, addedBy = "ME")
      )
      prefs.setFloatingHomeHearts(true)
      prefs.setSoundEffectsEnabled(false)

      db.chatDao().upsert(
        com.example.data.db.ChatMessageEntity(
          id = "msg_text_1",
          senderId = "ME",
          msgType = "TEXT",
          text = "Edited favorite text",
          isFavorite = true,
          isEdited = true,
          editedAt = 1_700_000_555_000L,
          status = "READ",
          epochDay = 20500L,
          createdAt = 1_700_000_000_000L
        )
      )
      val batchJson = com.example.core.chat.ChatMediaBatchUtils.serializeAttachments(
        listOf(
          com.example.core.chat.ChatMediaAttachment(
            id = "att_p1",
            localPath = batchPhotoFile.absolutePath,
            mediaName = "batch_photo.jpg",
            isVideo = false
          ),
          com.example.core.chat.ChatMediaAttachment(
            id = "att_v1",
            localPath = batchVideoFile.absolutePath,
            mediaName = "batch_video.mp4",
            isVideo = true
          )
        )
      )
      db.chatDao().upsert(
        com.example.data.db.ChatMessageEntity(
          id = "msg_batch_1",
          senderId = "PARTNER",
          msgType = "MEDIA_BATCH",
          text = "Trip shots",
          localFilePath = batchPhotoFile.absolutePath,
          mediaName = "batch_photo.jpg",
          mediaItemsJson = batchJson,
          isFavorite = true,
          status = "READ",
          epochDay = 20501L,
          createdAt = 1_700_000_100_000L
        )
      )
      db.memoryPhotoDao().upsert(
        com.example.data.db.MemoryPhotoEntity(
          id = "mem_1",
          storyDateEpochDay = 20501L,
          albumName = "Dates",
          caption = "Coffee together",
          localImagePath = memPhotoFile.absolutePath,
          isFavorite = true,
          createdAt = 1_700_000_200_000L,
          updatedAt = 1_700_000_200_000L
        )
      )
      db.albumDao().upsert(
        com.example.data.db.AlbumEntity(id = "alb_1", name = "Dates", coverPath = null, updatedAt = 1_700_000_200_000L)
      )
      db.loveLetterDao().upsert(
        com.example.data.db.LoveLetterEntity(
          id = "let_1",
          senderId = "ME",
          senderName = "Omar",
          title = "Always",
          body = "Forever yours",
          stationeryId = "rose",
          musicTrackId = "piano",
          deliverAt = 1_700_000_300_000L,
          isOpened = true,
          createdAt = 1_700_000_300_000L
        )
      )
      db.sharedNoteDao().upsert(
        com.example.data.db.SharedNoteEntity(
          id = "note_1",
          title = "Wish list",
          content = "Alexandria trip",
          mode = "TOGETHER",
          authorId = "ME",
          displayEpochDay = 20501L,
          isFavorite = true,
          updatedAt = 1_700_000_400_000L
        )
      )
      db.calendarDao().upsert(
        com.example.data.db.CalendarItemEntity(
          id = "cal_1",
          kind = "SPECIAL_DAY",
          title = "Anniversary",
          notes = "First day",
          epochDay = 20100L,
          showOnHome = true,
          updatedAt = 1_700_000_400_000L
        )
      )
      db.notificationDao().insert(
        com.example.data.db.ActivityNotificationEntity(
          id = "notif_1",
          kind = "HEART",
          titleAr = "نبضة حب",
          titleEn = "Heart pulse",
          bodyAr = "بعتلك قلب",
          bodyEn = "Sent you a heart",
          isRead = false,
          createdAt = 1_700_000_500_000L
        )
      )

      val backupUri = android.net.Uri.fromFile(backupFile)
      val exported = backupManager.exportEncryptedArchive(backupUri, "SecretPass#2026")
      assertTrue("Encrypted app archive export must succeed", exported)
      assertTrue("Backup archive file must be non-empty", backupFile.length() > 100L)

      // Wipe DB, preferences, and original media files before restoring
      db.clearAllTables()
      prefs.clearAllData()
      coverFile.delete()
      batchPhotoFile.delete()
      batchVideoFile.delete()
      memPhotoFile.delete()

      val wrongPassCount = backupManager.importEncryptedArchive(backupUri, "WrongPass")
      assertEquals(-1, wrongPassCount)

      val importedCount = backupManager.importEncryptedArchive(backupUri, "SecretPass#2026")
      assertEquals(8, importedCount) // 2 msgs + 1 mem + 1 album + 1 letter + 1 note + 1 cal + 1 notif

      val restoredSettings = prefs.settingsFlow.first()
      assertEquals("Omar", restoredSettings.myDisplayName)
      assertEquals("✨", restoredSettings.myStatusEmoji)
      assertEquals("حبيبتي", restoredSettings.partnerCustomNickname)
      assertTrue(restoredSettings.floatingHomeHeartsEnabled)
      assertFalse(restoredSettings.soundEffectsEnabled)
      assertEquals(1, restoredSettings.homeCoverGallery.size)
      assertTrue(java.io.File(restoredSettings.homeCoverGallery.first().path).exists())

      val restoredTextMsg = db.chatDao().getById("msg_text_1")
      assertNotNull(restoredTextMsg)
      assertEquals("Edited favorite text", restoredTextMsg!!.text)
      assertTrue(restoredTextMsg.isFavorite)
      assertTrue(restoredTextMsg.isEdited)
      assertEquals(1_700_000_555_000L, restoredTextMsg.editedAt)

      val restoredBatchMsg = db.chatDao().getById("msg_batch_1")
      assertNotNull(restoredBatchMsg)
      val restoredAtts = com.example.core.chat.ChatMediaBatchUtils.parseAttachments(restoredBatchMsg!!.mediaItemsJson)
      assertEquals(2, restoredAtts.size)
      assertFalse(restoredAtts[0].isVideo)
      assertTrue(restoredAtts[1].isVideo)
      assertEquals(byteArrayOf(10, 20, 30, 40).toList(), java.io.File(restoredAtts[0].localPath).readBytes().toList())
      assertEquals(byteArrayOf(50, 60, 70, 80).toList(), java.io.File(restoredAtts[1].localPath).readBytes().toList())

      val restoredNotifs = db.notificationDao().getAllNotifications()
      assertEquals(1, restoredNotifs.size)
      assertEquals("notif_1", restoredNotifs.first().id)

      val restoredMemories = db.memoryPhotoDao().getAllMemories()
      assertEquals(1, restoredMemories.size)
      assertTrue(java.io.File(restoredMemories.first().localImagePath).exists())
    } finally {
      db.close()
      tempDir.deleteRecursively()
    }
  }

  @Test
  fun `zerotier candidate ordering prefers tunnel IP away from home wifi and preserves both endpoints`(): Unit =
    kotlinx.coroutines.runBlocking {
      // Away from home Wi-Fi (different /24 subnet) with ZeroTier up -> ZeroTier IP comes first
      val remoteCandidates = com.example.core.p2p.WifiP2pTransport.orderCandidateHosts(
        discoveredPeerHost = null,
        lastPartnerHost = "192.168.1.50",
        lastPartnerZtHost = "10.147.20.42",
        myLocalIp = "192.168.43.12",
        myZtIp = "10.147.20.10"
      )
      assertEquals(listOf("10.147.20.42", "192.168.1.50"), remoteCandidates)

      // On cellular (no Wi-Fi local IP) with ZeroTier up -> ZeroTier IP comes first
      val cellularZtCandidates = com.example.core.p2p.WifiP2pTransport.orderCandidateHosts(
        discoveredPeerHost = null,
        lastPartnerHost = "192.168.1.50",
        lastPartnerZtHost = "10.147.20.42",
        myLocalIp = null,
        myZtIp = "10.147.20.10"
      )
      assertEquals(listOf("10.147.20.42", "192.168.1.50"), cellularZtCandidates)

      // Same Wi-Fi /24 -> LAN IP stays first, ZeroTier IP stays as fallback
      val sameLanCandidates = com.example.core.p2p.WifiP2pTransport.orderCandidateHosts(
        discoveredPeerHost = "192.168.1.50",
        lastPartnerHost = "192.168.1.50",
        lastPartnerZtHost = "10.147.20.42",
        myLocalIp = "192.168.1.12",
        myZtIp = "10.147.20.10"
      )
      assertEquals(listOf("192.168.1.50", "10.147.20.42"), sameLanCandidates)

      // Self IPs are always excluded
      val filteredSelf = com.example.core.p2p.WifiP2pTransport.orderCandidateHosts(
        discoveredPeerHost = null,
        lastPartnerHost = "192.168.1.12",
        lastPartnerZtHost = "10.147.20.10",
        myLocalIp = "192.168.1.12",
        myZtIp = "10.147.20.10"
      )
      assertTrue(filteredSelf.isEmpty())

      // ZeroTier subnet range checks & classification must not clobber LAN IP
      assertTrue(com.example.core.p2p.WifiP2pTransport.isZeroTierPreferredRange("10.147.20.42"))
      assertTrue(com.example.core.p2p.WifiP2pTransport.isZeroTierPreferredRange("100.64.10.5"))
      assertTrue(com.example.core.p2p.WifiP2pTransport.isZeroTierPreferredRange("172.24.0.9"))
      assertFalse(com.example.core.p2p.WifiP2pTransport.isZeroTierPreferredRange("192.168.1.50"))

      val (lanFromZtSession, ztFromZtSession) = com.example.core.p2p.P2pSessionManager.classifyPartnerEndpointUpdate(
        remoteIp = "10.147.20.42",
        reportedLocalIp = "192.168.1.50",
        reportedZtIp = "10.147.20.42",
        isRemoteZeroTier = true
      )
      assertEquals("192.168.1.50", lanFromZtSession)
      assertEquals("10.147.20.42", ztFromZtSession)

      // Saving a remote ZeroTier connect keeps stored LAN host intact
      val context = ApplicationProvider.getApplicationContext<Context>()
      val prefs = AppPreferencesStore(context)
      prefs.clearAllData()
      prefs.saveLastPartnerEndpoint("192.168.1.50", 45882, null)
      prefs.saveLastPartnerEndpoint(null, 45882, "10.147.20.42")
      val saved = prefs.settingsFlow.first()
      assertEquals("192.168.1.50", saved.lastPartnerHost)
      assertEquals("10.147.20.42", saved.lastPartnerZeroTierHost)
      assertEquals(45882, saved.lastPartnerPort)

      // EndpointSyncPayload Moshi roundtrip
      val moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
      val epAdapter = moshi.adapter(com.example.core.p2p.EndpointSyncPayload::class.java)
      val decodedEp = epAdapter.fromJson(
        epAdapter.toJson(com.example.core.p2p.EndpointSyncPayload("192.168.1.50", "10.147.20.42", 45882))
      )
      assertNotNull(decodedEp)
      assertEquals("192.168.1.50", decodedEp!!.localIp)
      assertEquals("10.147.20.42", decodedEp.zeroTierIp)
      assertEquals(45882, decodedEp.listeningPort)
    }

  @Test
  fun `backup archive writes BYN3 and seamlessly decrypts legacy BYN2 and BYN1 archives`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val crypto = CryptoManager(context)
    val payload = "{\"note\":\"بحبك يا روحي 💞 .baynana\"}".toByteArray(Charsets.UTF_8)
    val pass = "BaynanaStrongPass#2026"

    // New BYN3 archive
    val byn3 = crypto.encryptBackupWithPassword(payload, pass)
    assertEquals("BYN3", String(byn3.copyOfRange(0, 4), Charsets.US_ASCII))
    assertTrue(payload.contentEquals(crypto.decryptBackupWithPassword(byn3, pass)))
    assertTrue("Wrong password must fail BYN3", runCatching { crypto.decryptBackupWithPassword(byn3, "wrong") }.isFailure)

    // Craft legacy BYN2 archive and verify decryption still works
    val salt2 = ByteArray(24) { (it * 5 + 1).toByte() }
    val base2 = javax.crypto.SecretKeyFactory.getInstance("PBKDF2WithHmacSHA512")
      .generateSecret(javax.crypto.spec.PBEKeySpec(pass.toCharArray(), salt2, 120_000, 64 * 8)).encoded
    val key2 = com.example.core.crypto.ParanoiaC4Cipher.hkdfSha512Expand(
      base2,
      salt2,
      "Baynana-Backup-C4-2048".toByteArray(Charsets.UTF_8),
      com.example.core.crypto.ParanoiaC4Cipher.MASTER_KEY_BYTES
    )
    val enc2 = com.example.core.crypto.ParanoiaC4Cipher.encryptC42048(payload, key2)
    val byn2 = java.nio.ByteBuffer.allocate(4 + salt2.size + enc2.size)
      .put("BYN2".toByteArray(Charsets.US_ASCII))
      .put(salt2)
      .put(enc2)
      .array()
    assertTrue(payload.contentEquals(crypto.decryptBackupWithPassword(byn2, pass)))

    // Craft legacy BYN1 archive and verify decryption still works
    val salt1 = ByteArray(16) { (it * 3 + 2).toByte() }
    val key1 = javax.crypto.SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
      .generateSecret(javax.crypto.spec.PBEKeySpec(pass.toCharArray(), salt1, 80_000, 32 * 8)).encoded
    val iv1 = ByteArray(12) { (it + 9).toByte() }
    val gcm = javax.crypto.Cipher.getInstance("AES/GCM/NoPadding")
    gcm.init(javax.crypto.Cipher.ENCRYPT_MODE, javax.crypto.spec.SecretKeySpec(key1, "AES"), javax.crypto.spec.GCMParameterSpec(128, iv1))
    val enc1 = gcm.doFinal(payload)
    val byn1 = java.nio.ByteBuffer.allocate(4 + salt1.size + iv1.size + enc1.size)
      .put("BYN1".toByteArray(Charsets.US_ASCII))
      .put(salt1)
      .put(iv1)
      .put(enc1)
      .array()
    assertTrue(payload.contentEquals(crypto.decryptBackupWithPassword(byn1, pass)))
  }

  @Test
  fun `cryptoManager exposes hybrid PQ keys and signs-verifies handshake bundle`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val crypto = CryptoManager(context)
    val pubs = crypto.getMyHybridPublicKeys()
    assertTrue(pubs.ecdhPublicKeyBase64.isNotBlank())
    assertTrue(pubs.x25519PublicKeyBase64.isNotBlank())
    assertTrue(pubs.mlKemPublicKeyBase64.isNotBlank())
    assertTrue(pubs.ed25519PublicKeyBase64.isNotBlank())

    val ephem = com.example.core.crypto.HybridPostQuantumCrypto.generateX25519KeyPair()
    val ephemB64 = android.util.Base64.encodeToString(ephem.publicKey, android.util.Base64.NO_WRAP)
    val sig = crypto.signHandshakeBundle(
      deviceId = "dev_a",
      ecdhPubBase64 = pubs.ecdhPublicKeyBase64,
      x25519PubBase64 = pubs.x25519PublicKeyBase64,
      mlKemPubBase64 = pubs.mlKemPublicKeyBase64,
      ephemeralX25519PubBase64 = ephemB64
    )
    assertTrue(
      crypto.verifyHandshakeBundle(
        ed25519PubBase64 = pubs.ed25519PublicKeyBase64,
        signatureBase64 = sig,
        deviceId = "dev_a",
        ecdhPubBase64 = pubs.ecdhPublicKeyBase64,
        x25519PubBase64 = pubs.x25519PublicKeyBase64,
        mlKemPubBase64 = pubs.mlKemPublicKeyBase64,
        ephemeralX25519PubBase64 = ephemB64
      )
    )
    assertFalse(
      crypto.verifyHandshakeBundle(
        ed25519PubBase64 = pubs.ed25519PublicKeyBase64,
        signatureBase64 = sig,
        deviceId = "dev_b",
        ecdhPubBase64 = pubs.ecdhPublicKeyBase64,
        x25519PubBase64 = pubs.x25519PublicKeyBase64,
        mlKemPubBase64 = pubs.mlKemPublicKeyBase64,
        ephemeralX25519PubBase64 = ephemB64
      )
    )

    // Database key is stable 32 bytes and survives clearAllCryptoData(wipeDatabaseKey = false)
    val dbKey1 = crypto.getOrCreateDatabaseKey()
    assertEquals(32, dbKey1.size)
    crypto.clearAllCryptoData(preservePendingUnpairPartnerKey = null, wipeDatabaseKey = false)
    val dbKey2 = crypto.getOrCreateDatabaseKey()
    assertTrue(dbKey1.contentEquals(dbKey2))
  }
}


