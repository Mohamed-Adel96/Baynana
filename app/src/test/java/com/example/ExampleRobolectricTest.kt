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
}
