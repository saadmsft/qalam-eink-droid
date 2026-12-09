package com.qalam.core.eink.astro

import java.text.SimpleDateFormat
import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.chrono.HijrahDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoField
import java.util.Locale
import java.util.TimeZone

object HijriCalendar {

    private val hijriMonths = arrayOf(
        "MUHARRAM", "SAFAR", "RABI I", "RABI II",
        "JUMADA I", "JUMADA II", "RAJAB", "SHABAN",
        "RAMADAN", "SHAWWAL", "DHU AL-QADAH", "DHU AL-HIJJAH"
    )

    fun todayKey(nowMillis: Long = System.currentTimeMillis()): String {
        val localDate = Instant.ofEpochMilli(nowMillis)
            .atZone(ZoneId.systemDefault())
            .toLocalDate()
        return localDate.format(DateTimeFormatter.ISO_LOCAL_DATE)
    }

    fun yesterdayKey(nowMillis: Long = System.currentTimeMillis()): String {
        val localDate = Instant.ofEpochMilli(nowMillis)
            .atZone(ZoneId.systemDefault())
            .toLocalDate()
            .minusDays(1)
        return localDate.format(DateTimeFormatter.ISO_LOCAL_DATE)
    }

    fun gregorianHeader(nowMillis: Long = System.currentTimeMillis()): String {
        val fmt = DateTimeFormatter.ofPattern("EEE dd MMM yyyy", Locale.US)
        return Instant.ofEpochMilli(nowMillis)
            .atZone(ZoneId.systemDefault())
            .format(fmt)
            .uppercase(Locale.US)
    }

    fun hijriHeader(nowMillis: Long = System.currentTimeMillis()): String {
        return try {
            val localDate = Instant.ofEpochMilli(nowMillis)
                .atZone(ZoneId.systemDefault())
                .toLocalDate()
            val hijrah = HijrahDate.from(localDate)
            val day = hijrah.get(ChronoField.DAY_OF_MONTH)
            val monthIdx = (hijrah.get(ChronoField.MONTH_OF_YEAR) - 1).coerceIn(0, 11)
            val year = hijrah.get(ChronoField.YEAR)
            "%02d %s %d AH".format(Locale.US, day, hijriMonths[monthIdx], year)
        } catch (_: Throwable) {
            ""
        }
    }

    fun clock24(nowMillis: Long = System.currentTimeMillis()): String {
        val fmt = DateTimeFormatter.ofPattern("HH:mm", Locale.US)
        return Instant.ofEpochMilli(nowMillis)
            .atZone(ZoneId.systemDefault())
            .format(fmt)
    }

    fun relativeAge(timestampMillis: Long, nowMillis: Long = System.currentTimeMillis()): String {
        if (timestampMillis <= 0L) return "UNDATED"
        val diff = (nowMillis - timestampMillis).coerceAtLeast(0L)
        val mins = diff / 60_000L
        val hours = mins / 60L
        val days = hours / 24L
        return when {
            mins < 5 -> "NOW"
            mins < 60 -> "${mins}M AGO"
            hours < 24 -> "${hours}H AGO"
            days < 14 -> "${days}D AGO"
            else -> {
                val fmt = DateTimeFormatter.ofPattern("dd MMM", Locale.US)
                Instant.ofEpochMilli(timestampMillis)
                    .atZone(ZoneId.systemDefault())
                    .format(fmt)
                    .uppercase(Locale.US)
            }
        }
    }

    fun shortDate(timestampMillis: Long): String {
        if (timestampMillis <= 0L) return ""
        val fmt = DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.US)
        return Instant.ofEpochMilli(timestampMillis)
            .atZone(ZoneId.systemDefault())
            .format(fmt)
            .uppercase(Locale.US)
    }

    fun parseFeedDate(raw: String?): Long {
        if (raw.isNullOrBlank()) return 0L
        val trimmed = raw.trim()

        runCatching { return Instant.parse(trimmed).toEpochMilli() }
        runCatching { return OffsetDateTime.parse(trimmed).toInstant().toEpochMilli() }
        runCatching { return ZonedDateTime.parse(trimmed, DateTimeFormatter.RFC_1123_DATE_TIME).toInstant().toEpochMilli() }
        runCatching {
            val ld = LocalDate.parse(trimmed.take(10), DateTimeFormatter.ISO_LOCAL_DATE)
            return ld.atStartOfDay(ZoneId.of("UTC")).toInstant().toEpochMilli()
        }

        val patterns = listOf(
            "EEE, dd MMM yyyy HH:mm:ss Z",
            "EEE, dd MMM yyyy HH:mm:ss zzz",
            "EEE, d MMM yyyy HH:mm:ss Z",
            "EEE, d MMM yyyy HH:mm:ss zzz",
            "dd MMM yyyy HH:mm:ss Z",
            "yyyy-MM-dd'T'HH:mm:ssXXX",
            "yyyy-MM-dd'T'HH:mm:ss.SSSXXX",
            "yyyy-MM-dd'T'HH:mm:ss'Z'",
            "yyyy-MM-dd HH:mm:ss",
            "EEE MMM dd HH:mm:ss zzz yyyy"
        )
        for (pattern in patterns) {
            runCatching {
                val sdf = SimpleDateFormat(pattern, Locale.US)
                sdf.timeZone = TimeZone.getTimeZone("UTC")
                val parsed = sdf.parse(trimmed)
                if (parsed != null) return parsed.time
            }
        }
        return 0L
    }
}
