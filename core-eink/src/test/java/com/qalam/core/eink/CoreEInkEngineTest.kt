package com.qalam.core.eink

import com.qalam.core.eink.ai.FoundryAiClient
import com.qalam.core.eink.astro.HijriCalendar
import com.qalam.core.eink.astro.PrayerAndAstroEngine
import com.qalam.core.eink.astro.PrayerCalcMethod
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class CoreEInkEngineTest {

    @Test
    fun calculatesAccurateOrderedPrayerTimesForRiyadh() {
        val schedule = PrayerAndAstroEngine.calculatePrayers(
            date = LocalDate.of(2026, 12, 9),
            latitude = 24.7136,
            longitude = 46.6753,
            timezoneHours = 3.0,
            method = PrayerCalcMethod.UMM_AL_QURA
        )
        assertTrue(schedule.fajrHours in 4.5..5.6)
        assertTrue(schedule.sunriseHours in 6.0..7.0)
        assertTrue(schedule.dhuhrHours in 11.4..12.3)
        assertTrue(schedule.asrHours in 14.3..15.6)
        assertTrue(schedule.maghribHours in 16.8..17.6)
        assertTrue(schedule.ishaHours in 18.2..19.2)
        // Strictly chronological order
        assertTrue(schedule.fajrHours < schedule.sunriseHours)
        assertTrue(schedule.sunriseHours < schedule.dhuhrHours)
        assertTrue(schedule.dhuhrHours < schedule.asrHours)
        assertTrue(schedule.asrHours < schedule.maghribHours)
        assertTrue(schedule.maghribHours < schedule.ishaHours)
    }

    @Test
    fun infersRegionalCalculationMethodsAndQibla() {
        assertEquals(PrayerCalcMethod.UMM_AL_QURA, PrayerCalcMethod.inferForLocation("SA", 24.7, 46.7))
        assertEquals(PrayerCalcMethod.ISNA, PrayerCalcMethod.inferForLocation("US", 47.6, -122.3))
        assertEquals(PrayerCalcMethod.MWL, PrayerCalcMethod.inferForLocation("GB", 51.5, -0.1))
        assertEquals(PrayerCalcMethod.KARACHI, PrayerCalcMethod.inferForLocation("PK", 31.5, 74.3))

        // Riyadh to Makkah is roughly WSW (~244 deg)
        val qiblaRiyadh = PrayerAndAstroEngine.qiblaBearingDegrees(24.7136, 46.6753)
        assertTrue("Expected ~244 deg, got $qiblaRiyadh", qiblaRiyadh in 235.0..255.0)
    }

    @Test
    fun calculatesMoonPhaseAndHijriDateAndFoundryUrls() {
        val moon = PrayerAndAstroEngine.moonPhase(1_765_238_400_000L)
        assertTrue(moon.illuminationPercent in 0..100)
        assertTrue(moon.phaseName.isNotBlank())

        val hijri = HijriCalendar.hijriHeader(1_765_238_400_000L)
        assertTrue("Hijri header should end with AH: $hijri", hijri.endsWith("AH"))

        val foundryUrl = FoundryAiClient.normalizeEndpointUrl(
            "https://my-project.services.ai.azure.com",
            "gpt-5"
        )
        assertTrue(foundryUrl.contains("/models/chat/completions"))

        val aoaiUrl = FoundryAiClient.normalizeEndpointUrl(
            "https://my-aoai.openai.azure.com",
            "gpt-4o"
        )
        assertTrue(aoaiUrl.contains("/openai/deployments/gpt-4o/chat/completions"))
    }
}
