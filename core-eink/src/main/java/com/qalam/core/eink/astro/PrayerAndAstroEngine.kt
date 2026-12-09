package com.qalam.core.eink.astro

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.tan

enum class PrayerCalcMethod(
    val code: String,
    val label: String,
    val fajrAngle: Double,
    val ishaAngle: Double?,
    val ishaOffsetMinutes: Int?
) {
    UMM_AL_QURA("UMM_AL_QURA", "Umm al-Qura", 18.5, null, 90),
    MWL("MWL", "Muslim World League", 18.0, 17.0, null),
    ISNA("ISNA", "ISNA (North America)", 15.0, 15.0, null),
    EGYPT("EGYPT", "Egyptian Authority", 19.5, 17.5, null),
    KARACHI("KARACHI", "Karachi (Univ. Islamic Sci.)", 18.0, 18.0, null);

    companion object {
        fun fromCode(code: String?): PrayerCalcMethod =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: UMM_AL_QURA

        /**
         * Automatically selects the most accurate regional calculation method from
         * country code or geographic bounding box.
         */
        fun inferForLocation(countryCode: String?, latitude: Double, longitude: Double): PrayerCalcMethod {
            val cc = countryCode?.uppercase(Locale.US).orEmpty()
            return when {
                cc in setOf("SA", "AE", "QA", "KW", "BH", "OM", "YE") -> UMM_AL_QURA
                cc in setOf("US", "CA", "MX") -> ISNA
                cc in setOf("EG", "SD", "LY", "DZ", "MA", "TN", "SY", "LB", "JO", "IQ", "PS") -> EGYPT
                cc in setOf("PK", "IN", "BD", "AF") -> KARACHI
                cc.isNotEmpty() -> MWL
                // Coordinate-based fallback if country code unavailable
                latitude in 12.0..32.0 && longitude in 34.0..60.0 -> UMM_AL_QURA
                latitude in 24.0..60.0 && longitude in -140.0..-52.0 -> ISNA
                latitude in 5.0..37.0 && longitude in 60.0..95.0 -> KARACHI
                else -> MWL
            }
        }
    }
}

enum class AsrJuristic(val label: String, val shadowFactor: Int) {
    SHAFI("Standard (Shafi/Maliki/Hanbali)", 1),
    HANAFI("Hanafi", 2)
}

data class PrayerSchedule(
    val date: LocalDate,
    val method: PrayerCalcMethod,
    val fajrHours: Double,
    val sunriseHours: Double,
    val dhuhrHours: Double,
    val asrHours: Double,
    val maghribHours: Double,
    val ishaHours: Double
) {
    fun orderedEntries(): List<Pair<String, Double>> = listOf(
        "FAJR" to fajrHours,
        "SUNRISE" to sunriseHours,
        "DHUHR" to dhuhrHours,
        "ASR" to asrHours,
        "MAGHRIB" to maghribHours,
        "ISHA" to ishaHours
    )
}

data class NextPrayerInfo(
    val name: String,
    val timeFormatted: String,
    val countdownFormatted: String,
    val remainingMinutes: Int,
    val progressFraction: Float,
    val currentPeriodName: String
)

data class MoonPhaseInfo(
    val ageDays: Double,
    val illuminationPercent: Int,
    val phaseFraction: Double, // 0.0 = new, 0.5 = full, 1.0 = new
    val phaseName: String
)

data class SolarSnapshot(
    val altitudeDeg: Double,
    val dayProgress: Float, // 0.0 at sunrise .. 1.0 at sunset, <0 or >1 at night
    val isDaylight: Boolean
)

/**
 * Pure offline astronomical calculator for Islamic prayer times, Qibla bearing,
 * live solar altitude/arc, and lunar phase. Zero API keys or network required.
 */
object PrayerAndAstroEngine {

    private const val KAABA_LAT = 21.422487
    private const val KAABA_LON = 39.826206

    fun calculatePrayers(
        date: LocalDate,
        latitude: Double,
        longitude: Double,
        timezoneHours: Double,
        method: PrayerCalcMethod = PrayerCalcMethod.UMM_AL_QURA,
        asrJuristic: AsrJuristic = AsrJuristic.SHAFI
    ): PrayerSchedule {
        val jd = julianDate(date.year, date.monthValue, date.dayOfMonth) - longitude / (15.0 * 24.0)
        val (decl, eqTime) = sunPosition(jd + 0.5)

        val dhuhr = fixHour(12.0 + timezoneHours - longitude / 15.0 - eqTime)
        val sunrise = dhuhr - hourAngle(0.833, latitude, decl)
        val sunset = dhuhr + hourAngle(0.833, latitude, decl)
        val fajr = dhuhr - hourAngle(method.fajrAngle, latitude, decl)
        val asr = dhuhr + asrTimeOffset(asrJuristic.shadowFactor, latitude, decl)
        val maghrib = sunset
        val isha = when {
            method.ishaOffsetMinutes != null -> maghrib + method.ishaOffsetMinutes / 60.0
            method.ishaAngle != null -> dhuhr + hourAngle(method.ishaAngle, latitude, decl)
            else -> maghrib + 1.5
        }

        return PrayerSchedule(
            date = date,
            method = method,
            fajrHours = fixHour(fajr),
            sunriseHours = fixHour(sunrise),
            dhuhrHours = fixHour(dhuhr),
            asrHours = fixHour(asr),
            maghribHours = fixHour(maghrib),
            ishaHours = fixHour(isha)
        )
    }

    fun calculateForNow(
        latitude: Double,
        longitude: Double,
        method: PrayerCalcMethod,
        asrJuristic: AsrJuristic = AsrJuristic.SHAFI,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): PrayerSchedule {
        val zdt = Instant.ofEpochMilli(nowMillis).atZone(zoneId)
        val tzHours = zdt.offset.totalSeconds / 3600.0
        return calculatePrayers(zdt.toLocalDate(), latitude, longitude, tzHours, method, asrJuristic)
    }

    fun nextPrayer(
        schedule: PrayerSchedule,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): NextPrayerInfo {
        val zdt = Instant.ofEpochMilli(nowMillis).atZone(zoneId)
        val nowHours = zdt.hour + zdt.minute / 60.0 + zdt.second / 3600.0

        val slots = listOf(
            "FAJR" to schedule.fajrHours,
            "SUNRISE" to schedule.sunriseHours,
            "DHUHR" to schedule.dhuhrHours,
            "ASR" to schedule.asrHours,
            "MAGHRIB" to schedule.maghribHours,
            "ISHA" to schedule.ishaHours
        )

        var nextIdx = slots.indexOfFirst { it.second > nowHours }
        val prevHours: Double
        val nextHours: Double
        val nextName: String
        val currentPeriod: String

        if (nextIdx == -1) {
            // After Isha -> next is tomorrow's Fajr
            nextName = "FAJR"
            prevHours = schedule.ishaHours
            nextHours = schedule.fajrHours + 24.0
            currentPeriod = "ISHA"
        } else if (nextIdx == 0) {
            nextName = slots[0].first
            prevHours = schedule.ishaHours - 24.0
            nextHours = slots[0].second
            currentPeriod = "TAHAJJUD"
        } else {
            nextName = slots[nextIdx].first
            prevHours = slots[nextIdx - 1].second
            nextHours = slots[nextIdx].second
            currentPeriod = slots[nextIdx - 1].first
        }

        val span = (nextHours - prevHours).coerceAtLeast(0.1)
        val elapsed = (nowHours - prevHours).coerceIn(0.0, span)
        val remHours = (nextHours - nowHours).coerceAtLeast(0.0)
        val remMinutes = (remHours * 60.0).toInt()
        val h = remMinutes / 60
        val m = remMinutes % 60
        val countdown = if (h > 0) "${h}H %02dM".format(Locale.US, m) else "${m}M"

        return NextPrayerInfo(
            name = nextName,
            timeFormatted = formatHours(nextHours % 24.0),
            countdownFormatted = countdown,
            remainingMinutes = remMinutes,
            progressFraction = (elapsed / span).toFloat(),
            currentPeriodName = currentPeriod
        )
    }

    fun solarSnapshot(
        schedule: PrayerSchedule,
        latitude: Double,
        longitude: Double,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): SolarSnapshot {
        val zdt = Instant.ofEpochMilli(nowMillis).atZone(zoneId)
        val nowHours = zdt.hour + zdt.minute / 60.0 + zdt.second / 3600.0
        val dayLen = (schedule.maghribHours - schedule.sunriseHours).coerceAtLeast(1.0)
        val dayProgress = ((nowHours - schedule.sunriseHours) / dayLen).toFloat()

        val tzHours = zdt.offset.totalSeconds / 3600.0
        val jd = julianDate(zdt.year, zdt.monthValue, zdt.dayOfMonth) + (nowHours - tzHours) / 24.0
        val (decl, eqTime) = sunPosition(jd)
        val solarTime = nowHours + eqTime + longitude / 15.0 - tzHours
        val ha = (solarTime - 12.0) * 15.0
        val sinAlt = sin(deg2rad(latitude)) * sin(deg2rad(decl)) +
            cos(deg2rad(latitude)) * cos(deg2rad(decl)) * cos(deg2rad(ha))
        val alt = rad2deg(asin(sinAlt.coerceIn(-1.0, 1.0)))

        return SolarSnapshot(
            altitudeDeg = alt,
            dayProgress = dayProgress,
            isDaylight = nowHours in schedule.sunriseHours..schedule.maghribHours
        )
    }

    fun moonPhase(nowMillis: Long = System.currentTimeMillis()): MoonPhaseInfo {
        // Known New Moon reference: 2000-01-06 18:14 UTC (JD 2451550.259722)
        val synodicMonth = 29.53058867
        val refMillis = 947182440000L
        val daysSince = (nowMillis - refMillis) / 86_400_000.0
        var age = daysSince % synodicMonth
        if (age < 0) age += synodicMonth
        val fraction = age / synodicMonth
        val illum = ((1.0 - cos(2.0 * Math.PI * fraction)) * 50.0).toInt().coerceIn(0, 100)
        val name = when {
            age < 1.8 -> "NEW MOON"
            age < 5.5 -> "WAXING CRESCENT"
            age < 9.2 -> "FIRST QUARTER"
            age < 13.0 -> "WAXING GIBBOUS"
            age < 16.6 -> "FULL MOON"
            age < 20.3 -> "WANING GIBBOUS"
            age < 24.0 -> "LAST QUARTER"
            age < 27.7 -> "WANING CRESCENT"
            else -> "NEW MOON"
        }
        return MoonPhaseInfo(age, illum, fraction, name)
    }

    /**
     * Great-circle Qibla bearing in degrees clockwise from True North (0..360).
     */
    fun qiblaBearingDegrees(latitude: Double, longitude: Double): Double {
        val phi1 = deg2rad(latitude)
        val phi2 = deg2rad(KAABA_LAT)
        val dLambda = deg2rad(KAABA_LON - longitude)
        val y = sin(dLambda)
        val x = cos(phi1) * tan(phi2) - sin(phi1) * cos(dLambda)
        val deg = rad2deg(atan2(y, x))
        return (deg + 360.0) % 360.0
    }

    fun formatHours(hours: Double): String {
        if (hours.isNaN() || hours.isInfinite()) return "--:--"
        val normalized = fixHour(hours + 0.5 / 60.0)
        val h = floor(normalized).toInt()
        val m = floor((normalized - h) * 60.0).toInt()
        return "%02d:%02d".format(Locale.US, h % 24, m % 60)
    }

    private fun julianDate(year: Int, month: Int, day: Int): Double {
        var y = year
        var m = month
        if (m <= 2) {
            y -= 1
            m += 12
        }
        val a = floor(y / 100.0)
        val b = 2.0 - a + floor(a / 4.0)
        return floor(365.25 * (y + 4716)) + floor(30.6001 * (m + 1)) + day + b - 1524.5
    }

    private fun sunPosition(jd: Double): Pair<Double, Double> {
        val d = jd - 2451545.0
        val g = fixAngle(357.529 + 0.98560028 * d)
        val q = fixAngle(280.459 + 0.98564736 * d)
        val l = fixAngle(q + 1.915 * sin(deg2rad(g)) + 0.020 * sin(deg2rad(2.0 * g)))
        val e = 23.439 - 0.00000036 * d
        val ra = rad2deg(atan2(cos(deg2rad(e)) * sin(deg2rad(l)), cos(deg2rad(l)))) / 15.0
        val eqTime = q / 15.0 - fixHour(ra)
        val decl = rad2deg(asin(sin(deg2rad(e)) * sin(deg2rad(l))))
        return decl to eqTime
    }

    private fun hourAngle(angleDeg: Double, latitude: Double, decl: Double): Double {
        val num = -sin(deg2rad(angleDeg)) - sin(deg2rad(latitude)) * sin(deg2rad(decl))
        val den = cos(deg2rad(latitude)) * cos(deg2rad(decl))
        val ratio = (num / den).coerceIn(-0.999, 0.999)
        return rad2deg(acos(ratio)) / 15.0
    }

    private fun asrTimeOffset(shadowFactor: Int, latitude: Double, decl: Double): Double {
        val angle = -rad2deg(atan(1.0 / (shadowFactor + tan(deg2rad(kotlin.math.abs(latitude - decl))))))
        return hourAngle(angle, latitude, decl)
    }

    private fun deg2rad(d: Double) = d * Math.PI / 180.0
    private fun rad2deg(r: Double) = r * 180.0 / Math.PI
    private fun fixAngle(a: Double): Double {
        var res = a - 360.0 * floor(a / 360.0)
        if (res < 0) res += 360.0
        return res
    }

    private fun fixHour(h: Double): Double {
        var res = h - 24.0 * floor(h / 24.0)
        if (res < 0) res += 24.0
        return res
    }
}
