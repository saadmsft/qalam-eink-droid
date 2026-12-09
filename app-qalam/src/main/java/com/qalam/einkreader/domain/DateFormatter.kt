package com.qalam.einkreader.domain

import com.qalam.core.eink.astro.HijriCalendar

/** Delegates to shared :core-eink HijriCalendar. */
object DateFormatter {
    fun todayKey(nowMillis: Long = System.currentTimeMillis()) = HijriCalendar.todayKey(nowMillis)
    fun yesterdayKey(nowMillis: Long = System.currentTimeMillis()) = HijriCalendar.yesterdayKey(nowMillis)
    fun gregorianHeader(nowMillis: Long = System.currentTimeMillis()) = HijriCalendar.gregorianHeader(nowMillis)
    fun hijriHeader(nowMillis: Long = System.currentTimeMillis()) = HijriCalendar.hijriHeader(nowMillis)
    fun relativeAge(timestampMillis: Long, nowMillis: Long = System.currentTimeMillis()) =
        HijriCalendar.relativeAge(timestampMillis, nowMillis)
    fun shortDate(timestampMillis: Long) = HijriCalendar.shortDate(timestampMillis)
    fun parseFeedDate(raw: String?) = HijriCalendar.parseFeedDate(raw)
}
