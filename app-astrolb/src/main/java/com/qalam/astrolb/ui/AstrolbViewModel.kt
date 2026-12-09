package com.qalam.astrolb.ui

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.qalam.astrolb.data.DailyWisdomAnthology
import com.qalam.astrolb.data.DailyWisdomItem
import com.qalam.astrolb.data.DeskTelemetryClients
import com.qalam.astrolb.data.TickerItem
import com.qalam.astrolb.data.WeatherSnapshot
import com.qalam.core.eink.ai.ByoAiConfig
import com.qalam.core.eink.ai.ByoAiConfigStore
import com.qalam.core.eink.ai.FoundryAiClient
import com.qalam.core.eink.astro.AsrJuristic
import com.qalam.core.eink.astro.HijriCalendar
import com.qalam.core.eink.astro.LocationResolver
import com.qalam.core.eink.astro.MoonPhaseInfo
import com.qalam.core.eink.astro.NextPrayerInfo
import com.qalam.core.eink.astro.PrayerAndAstroEngine
import com.qalam.core.eink.astro.PrayerCalcMethod
import com.qalam.core.eink.astro.PrayerSchedule
import com.qalam.core.eink.astro.ResolvedLocation
import com.qalam.core.eink.astro.SolarSnapshot
import com.qalam.core.eink.hardware.HardwarePageAction
import com.qalam.core.eink.vault.MarkdownVault
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.time.LocalDate

enum class DeskLayout(val label: String) {
    ASTROLABE("ASTROLABE"),
    ARCHITECT("ARCHITECT OPS"),
    SANCTUARY("SANCTUARY")
}

data class AstrolbUiState(
    val layout: DeskLayout = DeskLayout.ASTROLABE,
    val showConfig: Boolean = false,
    val openedWisdom: DailyWisdomItem? = null,
    val wisdomOffset: Int = 0,
    val ayahOfDay: DailyWisdomItem = DailyWisdomAnthology.ayahForDate(),
    val hadithOfDay: DailyWisdomItem = DailyWisdomAnthology.hadithForDate(),
    val aiReflection: String = "",
    val isGeneratingAi: Boolean = false,
    val clockLabel: String = HijriCalendar.clock24(),
    val gregorianLabel: String = HijriCalendar.gregorianHeader(),
    val hijriLabel: String = HijriCalendar.hijriHeader(),
    val location: ResolvedLocation = ResolvedLocation("Riyadh", "SA", 24.7136, 46.6753, PrayerCalcMethod.UMM_AL_QURA, "DEFAULT"),
    val asrJuristic: AsrJuristic = AsrJuristic.SHAFI,
    val schedule: PrayerSchedule = PrayerAndAstroEngine.calculateForNow(24.7136, 46.6753, PrayerCalcMethod.UMM_AL_QURA),
    val nextPrayer: NextPrayerInfo = PrayerAndAstroEngine.nextPrayer(
        PrayerAndAstroEngine.calculateForNow(24.7136, 46.6753, PrayerCalcMethod.UMM_AL_QURA)
    ),
    val solar: SolarSnapshot = SolarSnapshot(30.0, 0.5f, true),
    val moon: MoonPhaseInfo = PrayerAndAstroEngine.moonPhase(),
    val qiblaDeg: Double = 244.0,
    val weather: WeatherSnapshot? = null,
    val githubTicker: List<TickerItem> = emptyList(),
    val statusTicker: List<TickerItem> = emptyList(),
    val githubPat: String = "",
    val statusFeedUrl: String = "https://azurestatuscdn.azureedge.net/en-us/status/feed/",
    val focusDurationMin: Int = 25,
    val focusRemainingSec: Int = 25 * 60,
    val focusRunning: Boolean = false,
    val keepScreenAwake: Boolean = true,
    val darkInk: Boolean = false,
    val refreshMinutes: Int = 1,
    val byoAiConfig: ByoAiConfig = ByoAiConfig(),
    val cleanInkPhase: Int = 0,
    val banner: String = "",
    val isTextInputActive: Boolean = false
)

class AstrolbViewModel(application: Application) : AndroidViewModel(application) {

    private val prefs = application.getSharedPreferences("astrolb_prefs", Context.MODE_PRIVATE)
    private val locationResolver = LocationResolver(application)
    private val aiStore = ByoAiConfigStore(application)

    private val _uiState = MutableStateFlow(loadInitialState())
    val uiState: StateFlow<AstrolbUiState> = _uiState.asStateFlow()

    private val _hardwareEvents = MutableSharedFlow<HardwarePageAction>(extraBufferCapacity = 4)
    val hardwareEvents: SharedFlow<HardwarePageAction> = _hardwareEvents.asSharedFlow()

    init {
        recomputeAstronomicalState()
        detectLocationAndRefreshTelemetry(forceRefresh = false)
        startCalmClockLoop()
        startFocusTimerLoop()
    }

    private fun loadInitialState(): AstrolbUiState {
        val loc = locationResolver.loadCached()
        val asr = if (prefs.getString("asr", "SHAFI") == "HANAFI") AsrJuristic.HANAFI else AsrJuristic.SHAFI
        val pat = prefs.getString("github_pat", "") ?: ""
        val statusUrl = prefs.getString("status_url", "https://azurestatuscdn.azureedge.net/en-us/status/feed/") ?: ""
        val keepAwake = prefs.getBoolean("keep_awake", true)
        val darkInk = prefs.getBoolean("dark_ink", false)
        val refreshMin = prefs.getInt("refresh_min", 1)
        val focusMin = prefs.getInt("focus_min", 25)
        return AstrolbUiState(
            location = loc,
            asrJuristic = asr,
            githubPat = pat,
            statusFeedUrl = statusUrl,
            keepScreenAwake = keepAwake,
            darkInk = darkInk,
            refreshMinutes = refreshMin,
            focusDurationMin = focusMin,
            focusRemainingSec = focusMin * 60,
            byoAiConfig = aiStore.load()
        )
    }

    private fun startCalmClockLoop() {
        viewModelScope.launch {
            var tickCount = 0
            while (isActive) {
                recomputeAstronomicalState()
                tickCount++
                val refreshEvery = _uiState.value.refreshMinutes.coerceAtLeast(1)
                if (tickCount % (refreshEvery * 15).coerceAtLeast(15) == 0) {
                    refreshTelemetry()
                }
                delay(30_000L) // Calm E-Ink 30s heartbeat — no per-second redraw flicker!
            }
        }
    }

    private fun startFocusTimerLoop() {
        viewModelScope.launch {
            while (isActive) {
                delay(15_000L) // Calm 15s focus ticks to preserve E-Ink clarity & battery
                val s = _uiState.value
                if (s.focusRunning) {
                    val next = (s.focusRemainingSec - 15).coerceAtLeast(0)
                    if (next == 0) {
                        _uiState.update { it.copy(focusRunning = false, focusRemainingSec = 0) }
                        triggerCleanInkFlash()
                        showBanner("FOCUS BLOCK COMPLETE — ALHAMDULILLAH")
                    } else {
                        _uiState.update { it.copy(focusRemainingSec = next) }
                    }
                }
            }
        }
    }

    fun recomputeAstronomicalState() {
        val now = System.currentTimeMillis()
        val s = _uiState.value
        val loc = s.location
        val sched = PrayerAndAstroEngine.calculateForNow(loc.latitude, loc.longitude, loc.method, s.asrJuristic, now)
        val next = PrayerAndAstroEngine.nextPrayer(sched, now)
        val solar = PrayerAndAstroEngine.solarSnapshot(sched, loc.latitude, loc.longitude, now)
        val moon = PrayerAndAstroEngine.moonPhase(now)
        val qibla = PrayerAndAstroEngine.qiblaBearingDegrees(loc.latitude, loc.longitude)
        val today = LocalDate.now()

        _uiState.update {
            it.copy(
                clockLabel = HijriCalendar.clock24(now),
                gregorianLabel = HijriCalendar.gregorianHeader(now),
                hijriLabel = HijriCalendar.hijriHeader(now),
                schedule = sched,
                nextPrayer = next,
                solar = solar,
                moon = moon,
                qiblaDeg = qibla,
                ayahOfDay = DailyWisdomAnthology.ayahForDate(today, it.wisdomOffset),
                hadithOfDay = DailyWisdomAnthology.hadithForDate(today, it.wisdomOffset)
            )
        }
    }

    fun detectLocationAndRefreshTelemetry(forceRefresh: Boolean = true) {
        viewModelScope.launch {
            if (forceRefresh) {
                locationResolver.clearManualOverride()
                showBanner("DETECTING LOCATION & REGIONAL PRAYER METHOD...")
            }
            val loc = locationResolver.detectNow(forceRefresh = forceRefresh)
            _uiState.update { it.copy(location = loc) }
            recomputeAstronomicalState()
            refreshTelemetry()
            if (forceRefresh) {
                showBanner("LOCATED: ${loc.city.uppercase()} (${loc.method.label.uppercase()})")
            }
        }
    }

    fun refreshTelemetry() {
        viewModelScope.launch {
            val s = _uiState.value
            val weatherRes = DeskTelemetryClients.fetchWeather(s.location.latitude, s.location.longitude).getOrNull()
            val statusRes = DeskTelemetryClients.fetchStatusFeed(s.statusFeedUrl).getOrDefault(emptyList())
            val ghRes = if (s.githubPat.isNotBlank()) {
                DeskTelemetryClients.fetchGitHubTicker(s.githubPat).getOrDefault(emptyList())
            } else emptyList()

            _uiState.update {
                it.copy(
                    weather = weatherRes ?: it.weather,
                    statusTicker = statusRes.ifEmpty { it.statusTicker },
                    githubTicker = ghRes
                )
            }
        }
    }

    fun selectLayout(layout: DeskLayout) {
        _uiState.update { it.copy(layout = layout, openedWisdom = null, showConfig = false) }
    }

    fun cycleLayout(delta: Int) {
        val all = DeskLayout.entries
        val idx = (all.indexOf(_uiState.value.layout) + delta + all.size) % all.size
        selectLayout(all[idx])
    }

    fun openWisdom(item: DailyWisdomItem) {
        _uiState.update { it.copy(openedWisdom = item, aiReflection = "", isGeneratingAi = false) }
    }

    fun closeWisdom() {
        _uiState.update { it.copy(openedWisdom = null, aiReflection = "") }
    }

    fun shiftWisdomDay(delta: Int) {
        _uiState.update { it.copy(wisdomOffset = it.wisdomOffset + delta) }
        recomputeAstronomicalState()
        val opened = _uiState.value.openedWisdom
        if (opened != null) {
            val replacement = if (opened.kind.name == "AYAH") _uiState.value.ayahOfDay else _uiState.value.hadithOfDay
            _uiState.update { it.copy(openedWisdom = replacement, aiReflection = "") }
        }
    }

    fun saveWisdomToVault(item: DailyWisdomItem) {
        viewModelScope.launch {
            val body = buildString {
                appendLine("> ${item.reference}")
                appendLine()
                appendLine("## Arabic")
                appendLine(item.arabic)
                appendLine()
                appendLine("## Translation")
                appendLine(item.translation)
                appendLine()
                appendLine("## Deeper Meaning & Classical Context")
                appendLine(item.deeperMeaning)
                appendLine()
                appendLine("## Contemplative Reflection")
                appendLine(item.contemplativeLens)
                appendLine()
                appendLine("## Daily Practice")
                appendLine(item.dailyPractice)
                if (_uiState.value.aiReflection.isNotBlank()) {
                    appendLine()
                    appendLine("## Extended AI Contemplation")
                    appendLine(_uiState.value.aiReflection)
                }
            }
            val res = MarkdownVault.saveMarkdownNote(
                context = getApplication(),
                subFolder = "tadabbur",
                slug = item.reference,
                title = "${item.kind.label}: ${item.reference}",
                tags = listOf("astrolb", item.kind.name.lowercase()),
                bodyMarkdown = body
            )
            showBanner(if (res.isSuccess) "SAVED TO ${res.getOrThrow()}" else "VAULT ERROR")
        }
    }

    fun generateAiContemplation(item: DailyWisdomItem) {
        val cfg = _uiState.value.byoAiConfig
        if (!cfg.isConfigured) {
            showBanner("CONFIGURE BYO FOUNDRY AI IN ⚙ SETTINGS FIRST")
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isGeneratingAi = true, aiReflection = "") }
            val res = FoundryAiClient.chatCompletion(
                config = cfg,
                systemPrompt = "You are a respectful classical Islamic scholarship assistant. Provide a concise, grounded 3-part deeper reflection: (1) linguistic nuance of key Arabic words, (2) classical tafsir/sharh perspective, and (3) practical reflection for a technology leader. Keep it dignified and concise.",
                userPrompt = "${item.kind.label} (${item.reference})\nArabic: ${item.arabic}\nTranslation: ${item.translation}"
            )
            _uiState.update {
                if (res.isSuccess) it.copy(isGeneratingAi = false, aiReflection = res.getOrThrow())
                else it.copy(isGeneratingAi = false, banner = "AI: ${res.exceptionOrNull()?.message}")
            }
        }
    }

    // ---- Focus Timer ----

    fun setFocusPreset(minutes: Int) {
        prefs.edit().putInt("focus_min", minutes).apply()
        _uiState.update {
            it.copy(focusDurationMin = minutes, focusRemainingSec = minutes * 60, focusRunning = false)
        }
    }

    fun toggleFocusTimer() {
        _uiState.update {
            val rem = if (it.focusRemainingSec <= 0) it.focusDurationMin * 60 else it.focusRemainingSec
            it.copy(focusRunning = !it.focusRunning, focusRemainingSec = rem)
        }
    }

    fun resetFocusTimer() {
        _uiState.update { it.copy(focusRunning = false, focusRemainingSec = it.focusDurationMin * 60) }
    }

    // ---- Settings & Overrides ----

    fun toggleConfig(open: Boolean) {
        _uiState.update { it.copy(showConfig = open) }
    }

    fun setManualLocation(city: String, lat: Double, lon: Double, method: PrayerCalcMethod) {
        val saved = locationResolver.saveManual(city, lat, lon, method)
        _uiState.update { it.copy(location = saved) }
        recomputeAstronomicalState()
        refreshTelemetry()
        showBanner("LOCATION SET: ${saved.city.uppercase()}")
    }

    fun setCalcMethod(method: PrayerCalcMethod) {
        val updated = locationResolver.updateMethodOnly(method)
        _uiState.update { it.copy(location = updated) }
        recomputeAstronomicalState()
    }

    fun toggleAsrJuristic() {
        val next = if (_uiState.value.asrJuristic == AsrJuristic.SHAFI) AsrJuristic.HANAFI else AsrJuristic.SHAFI
        prefs.edit().putString("asr", next.name).apply()
        _uiState.update { it.copy(asrJuristic = next) }
        recomputeAstronomicalState()
    }

    fun saveOpsConfig(pat: String, statusUrl: String) {
        prefs.edit()
            .putString("github_pat", pat.trim())
            .putString("status_url", statusUrl.trim())
            .apply()
        _uiState.update { it.copy(githubPat = pat.trim(), statusFeedUrl = statusUrl.trim()) }
        refreshTelemetry()
        showBanner("OPS TELEMETRY UPDATED")
    }

    fun saveByoAi(cfg: ByoAiConfig) {
        aiStore.save(cfg)
        _uiState.update { it.copy(byoAiConfig = cfg) }
        showBanner("BYO FOUNDRY AI SAVED")
    }

    fun toggleKeepAwake() {
        val next = !_uiState.value.keepScreenAwake
        prefs.edit().putBoolean("keep_awake", next).apply()
        _uiState.update { it.copy(keepScreenAwake = next) }
    }

    fun toggleDarkInk() {
        val next = !_uiState.value.darkInk
        prefs.edit().putBoolean("dark_ink", next).apply()
        _uiState.update { it.copy(darkInk = next) }
    }

    fun cycleRefreshInterval() {
        val next = when (_uiState.value.refreshMinutes) {
            1 -> 5
            5 -> 15
            else -> 1
        }
        prefs.edit().putInt("refresh_min", next).apply()
        _uiState.update { it.copy(refreshMinutes = next) }
    }

    fun setTextInputActive(active: Boolean) {
        _uiState.update { it.copy(isTextInputActive = active) }
    }

    fun emitHardwarePage(action: HardwarePageAction) {
        _hardwareEvents.tryEmit(action)
    }

    fun triggerCleanInkFlash() {
        viewModelScope.launch {
            _uiState.update { it.copy(cleanInkPhase = 1) }
            delay(130)
            _uiState.update { it.copy(cleanInkPhase = 2) }
            delay(80)
            _uiState.update { it.copy(cleanInkPhase = 0) }
        }
    }

    fun showBanner(msg: String) {
        _uiState.update { it.copy(banner = msg) }
        viewModelScope.launch {
            delay(4000)
            _uiState.update { if (it.banner == msg) it.copy(banner = "") else it }
        }
    }
}
