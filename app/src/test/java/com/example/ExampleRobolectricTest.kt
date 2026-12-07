package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.core.crypto.CryptoManager
import com.example.core.p2p.SyncPacket
import com.example.core.weather.EgyptWeatherService
import com.example.ui.components.SafeEmojiCatalog
import com.example.ui.screens.formatDetailedWeatherTemp
import com.example.ui.screens.formatHeaderWeatherRange
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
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
  fun `weather display shows only high during daytime and only low at night`() {
    val dayHeader = formatHeaderWeatherRange(tempC = 24.0, maxC = 29.0, minC = 14.0, unit = "C", isDaytime = true)
    assertEquals("↑29°C", dayHeader)

    val nightHeader = formatHeaderWeatherRange(tempC = 16.0, maxC = 29.0, minC = 14.0, unit = "C", isDaytime = false)
    assertEquals("↓14°C", nightHeader)

    val dayDetailed = formatDetailedWeatherTemp(
      tempC = 24.0,
      maxC = 29.0,
      minC = 14.0,
      unit = "C",
      isDaytime = true,
      isArabic = true
    )!!
    assertTrue(dayDetailed.contains("العظمى ↑29°C"))
    assertFalse("Daytime must not show Low simultaneously", dayDetailed.contains("الصغرى"))

    val nightDetailed = formatDetailedWeatherTemp(
      tempC = 16.0,
      maxC = 29.0,
      minC = 14.0,
      unit = "C",
      isDaytime = false,
      isArabic = true
    )!!
    assertTrue(nightDetailed.contains("الصغرى ↓14°C"))
    assertFalse("Nighttime must not show High simultaneously", nightDetailed.contains("العظمى"))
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
  fun `intro video playback speed is 1_25x and scales watchdog duration`() {
    assertEquals(1.25f, com.example.ui.screens.INTRO_PLAYBACK_SPEED, 0.001f)
    assertEquals(8_000, com.example.ui.screens.computeScaledVideoDurationMs(10_000))
    assertEquals(5_600, com.example.ui.screens.computeScaledVideoDurationMs(7_000))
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
        com.example.data.db.BaynanaDatabase.MIGRATION_2_3
      )
      .fallbackToDestructiveMigration(dropAllTables = true)
      .build()

    val notes = upgradedDb.sharedNoteDao().getAllNotes()
    assertEquals(1, notes.size)
    assertEquals("n1", notes.first().id)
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
}
