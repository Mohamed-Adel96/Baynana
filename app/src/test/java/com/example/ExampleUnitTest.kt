package com.example

import com.example.core.audio.AppSoundEffect
import com.example.core.audio.BaynanaSoundEffects
import com.example.core.p2p.HomeCoverSyncPayload
import com.example.core.p2p.P2pUiState
import com.example.core.time.EpochDayUtils
import com.example.core.weather.EgyptLocationsCatalog
import com.example.data.prefs.AppSettings
import com.example.ui.components.SafeEmojiCatalog
import com.example.ui.i18n.EgyptianArabicStrings
import com.example.ui.i18n.EnglishStrings
import com.example.ui.stickers.RomanticStickerCatalog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class ExampleUnitTest {
    @Test
    fun epochDayCounter_doesNotJumpOneDayAheadAcrossLocalMidnightAndOffsets() {
        val zones = listOf("Africa/Cairo", "UTC", "America/Los_Angeles", "Asia/Tokyo")
        for (zoneId in zones) {
            val tz = TimeZone.getTimeZone(zoneId)
            val calStart = Calendar.getInstance(tz).apply {
                set(2026, Calendar.DECEMBER, 5, 0, 5, 0)
                set(Calendar.MILLISECOND, 0)
            }
            val calLate = Calendar.getInstance(tz).apply {
                set(2026, Calendar.DECEMBER, 5, 23, 55, 0)
                set(Calendar.MILLISECOND, 0)
            }
            val dayStart = EpochDayUtils.millisToLocalEpochDay(calStart.timeInMillis, tz)
            val dayLate = EpochDayUtils.millisToLocalEpochDay(calLate.timeInMillis, tz)
            assertEquals("Same local calendar day at 00:05 and 23:55 in $zoneId", dayStart, dayLate)
            assertEquals(
                "Count from Day 1 must stay 1 all day on $zoneId",
                1L,
                EpochDayUtils.computeElapsedDays(dayStart, countFromDayOne = true, todayEpochDay = dayLate)
            )
            assertEquals(
                "Count from Day 0 must stay 0 all day on $zoneId",
                0L,
                EpochDayUtils.computeElapsedDays(dayStart, countFromDayOne = false, todayEpochDay = dayLate)
            )
        }
    }

    @Test
    fun specialDayCounter_handlesFutureCountdownPastCountUpAndAnnualRepeat() {
        val today = EpochDayUtils.ymdToEpochDay(2026, Calendar.DECEMBER, 6)

        // Future non-repeating special day counts down instead of clamping to 1
        val futureState = EpochDayUtils.computeSpecialDayCounter(
            epochDay = today + 30L,
            countFromDayOne = true,
            repeatAnnually = false,
            todayEpochDay = today
        )
        assertTrue(futureState.isCountdown)
        assertFalse(futureState.isToday)
        assertEquals(30L, futureState.days)

        // Past special day respects countFromDayOne = true vs false
        val pastDayOne = EpochDayUtils.computeSpecialDayCounter(
            epochDay = today - 9L,
            countFromDayOne = true,
            repeatAnnually = false,
            todayEpochDay = today
        )
        assertFalse(pastDayOne.isCountdown)
        assertEquals(10L, pastDayOne.days)

        val pastDayZero = EpochDayUtils.computeSpecialDayCounter(
            epochDay = today - 9L,
            countFromDayOne = false,
            repeatAnnually = false,
            todayEpochDay = today
        )
        assertFalse(pastDayZero.isCountdown)
        assertEquals(9L, pastDayZero.days)

        // Annual repeat on exact anniversary month/day shows today
        val anniversaryToday = EpochDayUtils.ymdToEpochDay(2022, Calendar.DECEMBER, 6)
        val annualToday = EpochDayUtils.computeSpecialDayCounter(
            epochDay = anniversaryToday,
            countFromDayOne = false,
            repeatAnnually = true,
            todayEpochDay = today
        )
        assertTrue(annualToday.isCountdown)
        assertTrue(annualToday.isToday)
        assertEquals(0L, annualToday.days)

        // Annual repeat 10 days ahead counts down 10 days
        val anniversaryFuture = EpochDayUtils.ymdToEpochDay(2022, Calendar.DECEMBER, 16)
        val annualTenDays = EpochDayUtils.computeSpecialDayCounter(
            epochDay = anniversaryFuture,
            countFromDayOne = false,
            repeatAnnually = true,
            todayEpochDay = today
        )
        assertTrue(annualTenDays.isCountdown)
        assertFalse(annualTenDays.isToday)
        assertEquals(10L, annualTenDays.days)
    }

    @Test
    fun stickerSuggestions_matchArabicEnglishEmojiAndRespectEnabledPacks() {
        assertTrue(RomanticStickerCatalog.suggestForInput("بحبك").any { it.id == "stk_love_you" })
        assertTrue(RomanticStickerCatalog.suggestForInput("good morning").any { it.id == "stk_morning_rose" })
        assertTrue(RomanticStickerCatalog.suggestForInput("❤").isNotEmpty())
        assertTrue(RomanticStickerCatalog.suggestForInput("😘").any { it.id == "stk_kiss" })
        assertTrue(RomanticStickerCatalog.suggestForInput("سلامتك").any { it.id == "stk_cat_get_well" })

        val bearsOnly = RomanticStickerCatalog.suggestForInput("اسف", enabledPacks = setOf("bears"))
        assertTrue(bearsOnly.all { it.packId == "bears" })
        assertTrue(bearsOnly.any { it.id == "stk_bear_sorry" })

        assertTrue(RomanticStickerCatalog.suggestForInput("a").isEmpty())
    }

    @Test
    fun weatherDayNightSwitch_matchesExpectedHours() {
        val tz = TimeZone.getTimeZone("Africa/Cairo")
        val noon = Calendar.getInstance(tz).apply {
            set(2026, Calendar.DECEMBER, 6, 13, 0, 0)
        }.timeInMillis
        val night = Calendar.getInstance(tz).apply {
            set(2026, Calendar.DECEMBER, 6, 21, 0, 0)
        }.timeInMillis
        assertTrue(EpochDayUtils.isDaytimeLocalHour(tz, noon))
        assertFalse(EpochDayUtils.isDaytimeLocalHour(tz, night))
    }

    @Test
    fun safeEmojiCatalog_excludesForbiddenFlags() {
        val allEmojis = SafeEmojiCatalog.categories.flatMap { it.emojis }.toSet()
        assertTrue("Catalog should have categorized emojis", allEmojis.size > 150)
        SafeEmojiCatalog.FORBIDDEN_EMOJIS.forEach { forbidden ->
            assertFalse("Forbidden emoji must not appear: $forbidden", forbidden in allEmojis)
        }
    }

    @Test
    fun homeCoverSyncAndPresenceAndEmptyPrompt_behaveAsExpected() {
        val syncPayload = HomeCoverSyncPayload(
            actionType = "FLOATING_HEARTS",
            floatingHeartsEnabled = true
        )
        assertEquals("FLOATING_HEARTS", syncPayload.actionType)
        assertEquals(true, syncPayload.floatingHeartsEnabled)

        val offlineState = P2pUiState(isConnected = false, isVerifiedSession = true)
        val connectedUnverified = P2pUiState(
            isConnected = true,
            isVerifiedSession = false
        )
        val connectedPartnerBackground = P2pUiState(
            isConnected = true,
            isVerifiedSession = true,
            isPartnerForeground = false
        )
        assertFalse(offlineState.isPartnerOnline)
        assertFalse(connectedUnverified.isPartnerOnline)
        assertTrue(connectedPartnerBackground.isPartnerOnline)

        assertFalse("Arabic empty cover prompt should not contain 💞", EgyptianArabicStrings.emptyHomeCoverPrompt.contains("💞"))
        assertFalse("English empty cover prompt should not contain 💞", EnglishStrings.emptyHomeCoverPrompt.contains("💞"))
    }

    @Test
    fun soundEffectsEngine_synthesizesNonEmptyPcmAndDefaultsDisabled() {
        val settings = AppSettings()
        assertFalse("Sound effects should default to disabled", settings.soundEffectsEnabled)

        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val engine = BaynanaSoundEffects(scope = scope, isEnabled = { true })
        for (effect in AppSoundEffect.entries) {
            val samples = engine.synthesizeEffect(effect)
            assertTrue("Effect $effect should produce non-empty PCM samples", samples.isNotEmpty())
            assertTrue("Effect $effect should have audible amplitude", samples.any { it.toInt() != 0 })
        }
    }

    @Test
    fun hundredDayMilestoneAndLocationsCatalog_behaveAsExpected() {
        val dayMs = 86_400_000L
        val start = 1_700_000_000_000L
        assertNull(EpochDayUtils.computeCurrent100DayMilestone(0L, start))
        assertNull(EpochDayUtils.computeCurrent100DayMilestone(start, start + 0L))
        assertNull(EpochDayUtils.computeCurrent100DayMilestone(start, start + 1L * dayMs))
        assertNull(EpochDayUtils.computeCurrent100DayMilestone(start, start + 99L * dayMs))
        assertEquals(100L, EpochDayUtils.computeCurrent100DayMilestone(start, start + 100L * dayMs))
        assertEquals(100L, EpochDayUtils.computeCurrent100DayMilestone(start, start + 199L * dayMs))
        assertEquals(200L, EpochDayUtils.computeCurrent100DayMilestone(start, start + 200L * dayMs))
        assertEquals(300L, EpochDayUtils.computeCurrent100DayMilestone(start, start + 350L * dayMs))

        assertTrue(EgyptianArabicStrings.togetherOneDayLabel.isNotBlank())
        assertTrue(EnglishStrings.togetherOneDayLabel.isNotBlank())
        assertEquals(27, EgyptLocationsCatalog.governorates.size)
        assertTrue(EgyptLocationsCatalog.governorates.all { it.cities.isNotEmpty() })
    }
}
