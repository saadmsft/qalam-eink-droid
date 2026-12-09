package com.qalam.einkreader.data

import android.content.Context
import com.qalam.einkreader.domain.DateFormatter
import com.qalam.einkreader.model.ReaderFontFamily
import com.qalam.einkreader.model.ReaderSettings

class PreferencesStore(context: Context) {

    private val prefs = context.getSharedPreferences("qalam_eink_prefs", Context.MODE_PRIVATE)

    fun loadSettings(): ReaderSettings {
        val fontName = prefs.getString("font_family", ReaderFontFamily.SERIF.name) ?: ReaderFontFamily.SERIF.name
        val font = runCatching { ReaderFontFamily.valueOf(fontName) }.getOrDefault(ReaderFontFamily.SERIF)
        return ReaderSettings(
            fontFamily = font,
            fontSizeSp = prefs.getInt("font_size_sp", 19),
            lineSpacing = prefs.getFloat("line_spacing", 1.55f),
            marginDp = prefs.getInt("margin_dp", 20),
            darkInk = prefs.getBoolean("dark_ink", false),
            invertHardwareButtons = prefs.getBoolean("invert_hw_buttons", false),
            enableTapZones = prefs.getBoolean("enable_tap_zones", true),
            autoCleanEveryPages = prefs.getInt("auto_clean_pages", 8),
            dailyBriefCount = prefs.getInt("daily_brief_count", 12),
            autoPrefetchOffline = prefs.getBoolean("auto_prefetch_offline", true),
            backgroundSyncEnabled = prefs.getBoolean("bg_sync_enabled", true),
            showExecutiveDigest = prefs.getBoolean("show_exec_digest", true),
            msQuota = prefs.getInt("quota_ms", 3),
            aiQuota = prefs.getInt("quota_ai", 3),
            archQuota = prefs.getInt("quota_arch", 2),
            islamQuota = prefs.getInt("quota_islam", 2),
            sufismQuota = prefs.getInt("quota_sufism", 2)
        )
    }

    fun saveSettings(s: ReaderSettings) {
        prefs.edit()
            .putString("font_family", s.fontFamily.name)
            .putInt("font_size_sp", s.fontSizeSp)
            .putFloat("line_spacing", s.lineSpacing)
            .putInt("margin_dp", s.marginDp)
            .putBoolean("dark_ink", s.darkInk)
            .putBoolean("invert_hw_buttons", s.invertHardwareButtons)
            .putBoolean("enable_tap_zones", s.enableTapZones)
            .putInt("auto_clean_pages", s.autoCleanEveryPages)
            .putInt("daily_brief_count", s.dailyBriefCount)
            .putBoolean("auto_prefetch_offline", s.autoPrefetchOffline)
            .putBoolean("bg_sync_enabled", s.backgroundSyncEnabled)
            .putBoolean("show_exec_digest", s.showExecutiveDigest)
            .putInt("quota_ms", s.msQuota)
            .putInt("quota_ai", s.aiQuota)
            .putInt("quota_arch", s.archQuota)
            .putInt("quota_islam", s.islamQuota)
            .putInt("quota_sufism", s.sufismQuota)
            .apply()
    }

    var lastSyncAt: Long
        get() = prefs.getLong("last_sync_at", 0L)
        set(value) = prefs.edit().putLong("last_sync_at", value).apply()

    var shuffleSeed: Int
        get() = prefs.getInt("brief_shuffle_seed", 0)
        set(value) = prefs.edit().putInt("brief_shuffle_seed", value).apply()

    var readingStreakDays: Int
        get() = prefs.getInt("reading_streak_days", 0)
        private set(value) = prefs.edit().putInt("reading_streak_days", value).apply()

    fun recordReadingActivityToday() {
        val today = DateFormatter.todayKey()
        val lastDay = prefs.getString("last_read_day", "") ?: ""
        if (lastDay == today) return
        val yesterday = DateFormatter.yesterdayKey()
        val nextStreak = if (lastDay == yesterday) readingStreakDays + 1 else 1
        prefs.edit()
            .putString("last_read_day", today)
            .putInt("reading_streak_days", nextStreak)
            .apply()
    }
}
