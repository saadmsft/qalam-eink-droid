package com.qalam.astrolb

import android.Manifest
import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qalam.astrolb.data.DailyWisdomItem
import com.qalam.astrolb.ui.AstrolabeSolarCanvas
import com.qalam.astrolb.ui.AstrolbUiState
import com.qalam.astrolb.ui.AstrolbViewModel
import com.qalam.astrolb.ui.DeskLayout
import com.qalam.core.eink.ai.ByoAiConfig
import com.qalam.core.eink.astro.PrayerAndAstroEngine
import com.qalam.core.eink.astro.PrayerCalcMethod
import com.qalam.core.eink.components.AstrolbEmblem
import com.qalam.core.eink.components.CleanInkFlashOverlay
import com.qalam.core.eink.components.EInkButton
import com.qalam.core.eink.components.EInkChip
import com.qalam.core.eink.components.EInkDivider
import com.qalam.core.eink.components.EInkInputRow
import com.qalam.core.eink.components.EInkTag
import com.qalam.core.eink.components.HudBracketCard
import com.qalam.core.eink.components.SegmentedProgressBar
import com.qalam.core.eink.hardware.BooxKeyDispatcher
import com.qalam.core.eink.hardware.HardwarePageAction
import com.qalam.core.eink.theme.AmiriFontFamily
import com.qalam.core.eink.theme.LocalEInkColors
import com.qalam.core.eink.theme.QalamEInkTheme

class MainActivity : ComponentActivity() {

    private val viewModel: AstrolbViewModel by viewModels()

    private val locationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        viewModel.detectLocationAndRefreshTelemetry(forceRefresh = true)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {
            val state by viewModel.uiState.collectAsState()

            LaunchedEffect(state.keepScreenAwake) {
                if (state.keepScreenAwake) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
            }

            // Physical Boox Go 7 side buttons switch layouts on Desk HUD or browse Ayah/Hadith inside Deep Dive
            LaunchedEffect(Unit) {
                viewModel.hardwareEvents.collect { action ->
                    val delta = if (action == HardwarePageAction.NEXT) +1 else -1
                    if (viewModel.uiState.value.openedWisdom != null) {
                        viewModel.shiftWisdomDay(delta)
                    } else if (!viewModel.uiState.value.showConfig) {
                        viewModel.cycleLayout(delta)
                    }
                }
            }

            QalamEInkTheme(darkInk = state.darkInk) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(LocalEInkColors.current.paper)
                        .systemBarsPadding()
                ) {
                    when {
                        state.openedWisdom != null -> {
                            BackHandler { viewModel.closeWisdom() }
                            WisdomDeepDiveScreen(
                                item = state.openedWisdom!!,
                                aiReflection = state.aiReflection,
                                isGeneratingAi = state.isGeneratingAi,
                                byoAiConfigured = state.byoAiConfig.isConfigured,
                                onBack = { viewModel.closeWisdom() },
                                onPrev = { viewModel.shiftWisdomDay(-1) },
                                onNext = { viewModel.shiftWisdomDay(+1) },
                                onSaveVault = { viewModel.saveWisdomToVault(state.openedWisdom!!) },
                                onAiReflect = { viewModel.generateAiContemplation(state.openedWisdom!!) },
                                onCleanInk = { viewModel.triggerCleanInkFlash() }
                            )
                        }

                        state.showConfig -> {
                            BackHandler { viewModel.toggleConfig(false) }
                            AstrolbConfigScreen(
                                state = state,
                                onClose = { viewModel.toggleConfig(false) },
                                onAutoLocate = {
                                    locationPermissionLauncher.launch(
                                        arrayOf(
                                            Manifest.permission.ACCESS_COARSE_LOCATION,
                                            Manifest.permission.ACCESS_FINE_LOCATION
                                        )
                                    )
                                },
                                onSaveManualLoc = { city, lat, lon, m -> viewModel.setManualLocation(city, lat, lon, m) },
                                onSetMethod = { viewModel.setCalcMethod(it) },
                                onToggleAsr = { viewModel.toggleAsrJuristic() },
                                onSaveOps = { pat, url -> viewModel.saveOpsConfig(pat, url) },
                                onSaveByoAi = { viewModel.saveByoAi(it) },
                                onToggleKeepAwake = { viewModel.toggleKeepAwake() },
                                onToggleDarkInk = { viewModel.toggleDarkInk() },
                                onCycleRefresh = { viewModel.cycleRefreshInterval() },
                                onTextFocus = { viewModel.setTextInputActive(it) }
                            )
                        }

                        else -> {
                            AstrolbMainDeskScreen(
                                state = state,
                                onSelectLayout = { viewModel.selectLayout(it) },
                                onOpenConfig = { viewModel.toggleConfig(true) },
                                onRefresh = { viewModel.detectLocationAndRefreshTelemetry(forceRefresh = false) },
                                onCleanInk = { viewModel.triggerCleanInkFlash() },
                                onOpenWisdom = { viewModel.openWisdom(it) },
                                onShiftWisdom = { viewModel.shiftWisdomDay(it) },
                                onSetFocusMin = { viewModel.setFocusPreset(it) },
                                onToggleFocus = { viewModel.toggleFocusTimer() },
                                onResetFocus = { viewModel.resetFocusTimer() }
                            )
                        }
                    }

                    CleanInkFlashOverlay(phase = state.cleanInkPhase)
                }
            }
        }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val consumed = BooxKeyDispatcher.handleKeyEvent(
            event = event,
            isTextInputActive = viewModel.uiState.value.isTextInputActive,
            invertButtons = false,
            onPageAction = { viewModel.emitHardwarePage(it) }
        )
        return if (consumed) true else super.dispatchKeyEvent(event)
    }
}

@Composable
private fun AstrolbMainDeskScreen(
    state: AstrolbUiState,
    onSelectLayout: (DeskLayout) -> Unit,
    onOpenConfig: () -> Unit,
    onRefresh: () -> Unit,
    onCleanInk: () -> Unit,
    onOpenWisdom: (DailyWisdomItem) -> Unit,
    onShiftWisdom: (Int) -> Unit,
    onSetFocusMin: (Int) -> Unit,
    onToggleFocus: () -> Unit,
    onResetFocus: () -> Unit
) {
    val c = LocalEInkColors.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(c.paper)
    ) {
        // ---- TOP MASTHEAD ----
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 9.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                AstrolbEmblem()
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "ASTROLB // ${state.location.city.uppercase()}",
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 14.sp,
                        letterSpacing = 1.sp,
                        color = c.ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${state.gregorianLabel} · ${state.hijriLabel}",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 9.5.sp,
                        color = c.inkMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                EInkButton(text = "◈", onClick = onCleanInk, compact = true)
                EInkButton(text = "↻", onClick = onRefresh, compact = true)
                EInkButton(text = "⚙", onClick = onOpenConfig, compact = true)
            }
        }
        EInkDivider(thickness = 2.dp)

        if (state.banner.isNotBlank()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(c.invertedBg)
                    .padding(horizontal = 12.dp, vertical = 5.dp)
            ) {
                Text(
                    text = "▸ ${state.banner}",
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 10.sp,
                    color = c.invertedText
                )
            }
        }

        // ---- MAIN BODY ----
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Swiss Clock + Next Prayer + Weather Hero Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.5.dp, c.borderStrong)
                    .padding(12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = state.clockLabel,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 44.sp,
                        letterSpacing = 2.sp,
                        color = c.ink
                    )
                    state.weather?.let { w ->
                        Text(
                            text = "${w.tempC}°C · ${w.conditionLabel} · WIND ${w.windKmh}KM/H",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.sp,
                            color = c.inkMuted
                        )
                    } ?: Text(
                        text = "${state.location.source} LOC · ${state.location.method.label.uppercase()}",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp,
                        color = c.inkMuted
                    )
                }

                Column(horizontalAlignment = Alignment.End) {
                    EInkTag(text = "NEXT: ${state.nextPrayer.name}", inverted = true)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = state.nextPrayer.timeFormatted,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 22.sp,
                        color = c.ink
                    )
                    Text(
                        text = "IN ${state.nextPrayer.countdownFormatted}",
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        color = c.inkSecondary
                    )
                }
            }

            // Layout-specific central panels
            when (state.layout) {
                DeskLayout.ASTROLABE -> {
                    AstrolabeSolarCanvas(
                        schedule = state.schedule,
                        solar = state.solar,
                        moon = state.moon,
                        qiblaDeg = state.qiblaDeg
                    )

                    // 6 Prayer Times Bar
                    PrayerStripGrid(state = state)

                    // Appended Ayah of the Day & Hadith of the Day Cards (tap for Deeper Meaning!)
                    DailyWisdomCard(
                        item = state.ayahOfDay,
                        onOpen = { onOpenWisdom(state.ayahOfDay) },
                        onPrev = { onShiftWisdom(-1) },
                        onNext = { onShiftWisdom(+1) }
                    )
                    DailyWisdomCard(
                        item = state.hadithOfDay,
                        onOpen = { onOpenWisdom(state.hadithOfDay) },
                        onPrev = { onShiftWisdom(-1) },
                        onNext = { onShiftWisdom(+1) }
                    )
                }

                DeskLayout.ARCHITECT -> {
                    // Focus / Muraqabah Timer
                    val mins = state.focusRemainingSec / 60
                    val secs = state.focusRemainingSec % 60
                    val frac = 1f - (state.focusRemainingSec.toFloat() / (state.focusDurationMin * 60).coerceAtLeast(1).toFloat())
                    HudBracketCard(
                        label = "DEEP WORK / MURAQABAH TIMER",
                        rightLabel = if (state.focusRunning) "RUNNING" else "STANDBY"
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "%02d:%02d".format(mins, secs),
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 30.sp,
                                color = c.ink
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                listOf(25, 50, 90).forEach { m ->
                                    EInkChip(
                                        text = "${m}M",
                                        selected = state.focusDurationMin == m,
                                        onClick = { onSetFocusMin(m) }
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        SegmentedProgressBar(fraction = frac, segments = 20)
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            EInkButton(
                                text = if (state.focusRunning) "❚❚ PAUSE" else "▸ START BLOCK",
                                onClick = onToggleFocus,
                                inverted = !state.focusRunning,
                                compact = true,
                                modifier = Modifier.weight(1f)
                            )
                            EInkButton(text = "↺ RESET", onClick = onResetFocus, compact = true)
                        }
                    }

                    // Azure Service Health / Custom Status Feed
                    HudBracketCard(label = "AZURE & SERVICE HEALTH FEED") {
                        if (state.statusTicker.isEmpty()) {
                            Text(
                                text = "TAP ↻ TO FETCH LIVE AZURE STATUS",
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.sp,
                                color = c.inkMuted
                            )
                        } else {
                            state.statusTicker.forEach { t ->
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    EInkTag(text = t.sourceTag, inverted = true)
                                    Text(
                                        text = t.title,
                                        fontFamily = FontFamily.SansSerif,
                                        fontSize = 13.sp,
                                        color = c.ink,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }

                    // GitHub PRs / Notifications Ticker
                    HudBracketCard(
                        label = "GITHUB PRS & NOTIFICATIONS",
                        rightLabel = if (state.githubPat.isBlank()) "ADD PAT IN ⚙" else "CONNECTED"
                    ) {
                        if (state.githubPat.isBlank()) {
                            Text(
                                text = "Add a read-only GitHub token in ⚙ Settings (kept strictly local on your Boox) to display live PRs & review pings here.",
                                fontFamily = FontFamily.Serif,
                                fontSize = 13.sp,
                                color = c.inkSecondary
                            )
                        } else if (state.githubTicker.isEmpty()) {
                            Text(
                                text = "INBOX ZERO — NO UNREAD GITHUB NOTIFICATIONS",
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.sp,
                                color = c.inkMuted
                            )
                        } else {
                            state.githubTicker.forEach { t ->
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    EInkTag(text = t.sourceTag)
                                    Text(
                                        text = t.title,
                                        fontFamily = FontFamily.SansSerif,
                                        fontSize = 13.sp,
                                        color = c.ink,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = t.meta,
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 9.sp,
                                        color = c.inkMuted
                                    )
                                }
                            }
                        }
                    }

                    DailyWisdomCard(
                        item = state.ayahOfDay,
                        onOpen = { onOpenWisdom(state.ayahOfDay) },
                        onPrev = { onShiftWisdom(-1) },
                        onNext = { onShiftWisdom(+1) }
                    )
                }

                DeskLayout.SANCTUARY -> {
                    PrayerStripGrid(state = state)

                    // Generous calligraphic Sanctuary Poster view of Ayah + Hadith with full reflection
                    SanctuaryWisdomPoster(
                        item = state.ayahOfDay,
                        onOpenDeepDive = { onOpenWisdom(state.ayahOfDay) }
                    )
                    SanctuaryWisdomPoster(
                        item = state.hadithOfDay,
                        onOpenDeepDive = { onOpenWisdom(state.hadithOfDay) }
                    )
                }
            }
        }

        // ---- BOTTOM LAYOUT SWITCHER DOCK ----
        EInkDivider(thickness = 2.dp)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(c.paper),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            DeskLayout.entries.forEachIndexed { idx, tab ->
                val selected = state.layout == tab
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .background(if (selected) c.invertedBg else c.paper)
                        .then(if (idx > 0) Modifier.border(0.5.dp, c.borderStrong) else Modifier)
                        .clickable { onSelectLayout(tab) }
                        .padding(vertical = 11.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = tab.label,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 11.sp,
                        letterSpacing = 0.7.sp,
                        color = if (selected) c.invertedText else c.ink
                    )
                }
            }
        }
    }
}

@Composable
private fun PrayerStripGrid(state: AstrolbUiState) {
    val c = LocalEInkColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .border(1.5.dp, c.borderStrong),
        horizontalArrangement = Arrangement.SpaceEvenly
    ) {
        state.schedule.orderedEntries().forEachIndexed { idx, (name, hrs) ->
            val isNext = state.nextPrayer.name == name
            Column(
                modifier = Modifier
                    .weight(1f)
                    .background(if (isNext) c.invertedBg else c.paper)
                    .then(if (idx > 0) Modifier.border(0.5.dp, c.borderStrong) else Modifier)
                    .padding(vertical = 7.dp, horizontal = 2.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = name.take(4),
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 9.sp,
                    color = if (isNext) c.invertedText else c.inkMuted
                )
                Text(
                    text = PrayerAndAstroEngine.formatHours(hrs),
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 11.sp,
                    color = if (isNext) c.invertedText else c.ink
                )
            }
        }
    }
}

@Composable
private fun DailyWisdomCard(
    item: DailyWisdomItem,
    onOpen: () -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit
) {
    val c = LocalEInkColors.current
    HudBracketCard(
        label = item.kind.label,
        rightLabel = item.reference.uppercase(),
        modifier = Modifier.clickable(onClick = onOpen)
    ) {
        Text(
            text = item.arabic,
            style = TextStyle(
                fontFamily = AmiriFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 21.sp,
                lineHeight = 32.sp,
                color = c.ink,
                textAlign = TextAlign.End,
                textDirection = TextDirection.Rtl
            ),
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = "“${item.translation}”",
            fontFamily = FontFamily.Serif,
            fontWeight = FontWeight.Bold,
            fontSize = 15.sp,
            lineHeight = 21.sp,
            color = c.ink
        )
        Spacer(Modifier.height(5.dp))
        Text(
            text = item.deeperMeaning,
            fontFamily = FontFamily.SansSerif,
            fontSize = 13.sp,
            lineHeight = 18.sp,
            color = c.inkSecondary,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            EInkButton(
                text = "DEEPER MEANING & REFLECTION ▸",
                onClick = onOpen,
                inverted = true,
                compact = true
            )
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                EInkButton(text = "◂", onClick = onPrev, compact = true)
                EInkButton(text = "▸", onClick = onNext, compact = true)
            }
        }
    }
}

@Composable
private fun SanctuaryWisdomPoster(
    item: DailyWisdomItem,
    onOpenDeepDive: () -> Unit
) {
    val c = LocalEInkColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .border(1.8.dp, c.borderStrong)
            .clickable(onClick = onOpenDeepDive)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            EInkTag(text = item.kind.label, inverted = true)
            Text(
                text = item.reference.uppercase(),
                fontFamily = FontFamily.Monospace,
                fontSize = 10.sp,
                color = c.inkMuted
            )
        }
        Text(
            text = item.arabic,
            style = TextStyle(
                fontFamily = AmiriFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 24.sp,
                lineHeight = 38.sp,
                color = c.ink,
                textAlign = TextAlign.Center,
                textDirection = TextDirection.Rtl
            ),
            modifier = Modifier.fillMaxWidth()
        )
        Text(
            text = "“${item.translation}”",
            fontFamily = FontFamily.Serif,
            fontStyle = FontStyle.Italic,
            fontSize = 16.sp,
            lineHeight = 23.sp,
            color = c.ink,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
        EInkDivider(subtle = true)
        Text(
            text = "PRACTICE: ${item.dailyPractice}",
            fontFamily = FontFamily.SansSerif,
            fontSize = 13.sp,
            lineHeight = 19.sp,
            color = c.inkSecondary
        )
    }
}

@Composable
private fun WisdomDeepDiveScreen(
    item: DailyWisdomItem,
    aiReflection: String,
    isGeneratingAi: Boolean,
    byoAiConfigured: Boolean,
    onBack: () -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onSaveVault: () -> Unit,
    onAiReflect: () -> Unit,
    onCleanInk: () -> Unit
) {
    val c = LocalEInkColors.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(c.paper)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 9.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                EInkButton(text = "◂ DESK", onClick = onBack, compact = true)
                EInkTag(text = item.kind.label, inverted = true)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                EInkButton(text = "↓ VAULT", onClick = onSaveVault, compact = true)
                EInkButton(text = "◈", onClick = onCleanInk, compact = true)
            }
        }
        EInkDivider(thickness = 2.dp)

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = item.reference.uppercase(),
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp,
                color = c.inkMuted
            )

            Text(
                text = item.arabic,
                style = TextStyle(
                    fontFamily = AmiriFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 27.sp,
                    lineHeight = 44.sp,
                    color = c.ink,
                    textAlign = TextAlign.End,
                    textDirection = TextDirection.Rtl
                ),
                modifier = Modifier.fillMaxWidth()
            )

            Text(
                text = "“${item.translation}”",
                fontFamily = FontFamily.Serif,
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp,
                lineHeight = 26.sp,
                color = c.ink
            )

            if (item.keyRoots.isNotEmpty()) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    item.keyRoots.forEach { EInkTag(text = it) }
                }
            }

            HudBracketCard(label = "DEEPER MEANING // CLASSICAL TAFSIR & SHARH") {
                Text(
                    text = item.deeperMeaning,
                    fontFamily = FontFamily.Serif,
                    fontSize = 16.sp,
                    lineHeight = 24.sp,
                    color = c.ink
                )
            }

            HudBracketCard(label = "CONTEMPLATIVE & SPIRITUAL LENS") {
                Text(
                    text = item.contemplativeLens,
                    fontFamily = FontFamily.Serif,
                    fontSize = 16.sp,
                    lineHeight = 24.sp,
                    color = c.ink
                )
            }

            HudBracketCard(label = "ACTIONABLE DAILY PRACTICE") {
                Text(
                    text = item.dailyPractice,
                    fontFamily = FontFamily.SansSerif,
                    fontWeight = FontWeight.Medium,
                    fontSize = 15.sp,
                    lineHeight = 22.sp,
                    color = c.ink
                )
            }

            if (aiReflection.isNotBlank() || isGeneratingAi) {
                HudBracketCard(label = "BYO FOUNDRY AI // EXTENDED STUDY") {
                    Text(
                        text = if (isGeneratingAi) "GENERATING DEEPER REFLECTION..." else aiReflection,
                        fontFamily = FontFamily.Serif,
                        fontSize = 15.sp,
                        lineHeight = 22.sp,
                        color = c.ink
                    )
                }
            } else if (byoAiConfigured) {
                EInkButton(
                    text = "⚡ GENERATE EXTENDED FOUNDRY AI REFLECTION",
                    onClick = onAiReflect,
                    inverted = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        EInkDivider(thickness = 1.5.dp)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            EInkButton(text = "◂ PREV ENTRY", onClick = onPrev, compact = true)
            Text(
                text = "BOOX KEYS BROWSE",
                fontFamily = FontFamily.Monospace,
                fontSize = 10.sp,
                color = c.inkMuted
            )
            EInkButton(text = "NEXT ENTRY ▸", onClick = onNext, compact = true)
        }
    }
}

@Composable
private fun AstrolbConfigScreen(
    state: AstrolbUiState,
    onClose: () -> Unit,
    onAutoLocate: () -> Unit,
    onSaveManualLoc: (String, Double, Double, PrayerCalcMethod) -> Unit,
    onSetMethod: (PrayerCalcMethod) -> Unit,
    onToggleAsr: () -> Unit,
    onSaveOps: (String, String) -> Unit,
    onSaveByoAi: (ByoAiConfig) -> Unit,
    onToggleKeepAwake: () -> Unit,
    onToggleDarkInk: () -> Unit,
    onCycleRefresh: () -> Unit,
    onTextFocus: (Boolean) -> Unit
) {
    val c = LocalEInkColors.current
    var city by remember(state.location) { mutableStateOf(state.location.city) }
    var latStr by remember(state.location) { mutableStateOf("%.4f".format(state.location.latitude)) }
    var lonStr by remember(state.location) { mutableStateOf("%.4f".format(state.location.longitude)) }
    var pat by remember(state.githubPat) { mutableStateOf(state.githubPat) }
    var statusUrl by remember(state.statusFeedUrl) { mutableStateOf(state.statusFeedUrl) }

    var aiEnabled by remember(state.byoAiConfig) { mutableStateOf(state.byoAiConfig.enabled) }
    var aiEndpoint by remember(state.byoAiConfig) { mutableStateOf(state.byoAiConfig.endpointUrl) }
    var aiModel by remember(state.byoAiConfig) { mutableStateOf(state.byoAiConfig.modelOrDeployment) }
    var aiKey by remember(state.byoAiConfig) { mutableStateOf(state.byoAiConfig.apiKey) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(c.paper)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "ASTROLB // LOCATION & DESK CONFIG",
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 14.sp,
                color = c.ink
            )
            EInkButton(text = "✕ DONE", onClick = onClose, inverted = true, compact = true)
        }
        EInkDivider(thickness = 2.dp)

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            HudBracketCard(
                label = "LOCATION & PRAYER CALCULATIONS",
                rightLabel = state.location.source
            ) {
                EInkButton(
                    text = "◎ AUTO-DETECT MY LOCATION & METHOD",
                    onClick = onAutoLocate,
                    inverted = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "CALCULATION METHOD (AUTO-INFERRED FROM LOCATION)",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp,
                    color = c.inkMuted
                )
                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    PrayerCalcMethod.entries.forEach { m ->
                        EInkChip(
                            text = m.label.uppercase(),
                            selected = state.location.method == m,
                            onClick = { onSetMethod(m) }
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("ASR JURISTIC METHOD", fontFamily = FontFamily.Monospace, fontSize = 11.sp, color = c.ink)
                    EInkButton(text = state.asrJuristic.name, onClick = onToggleAsr, compact = true)
                }
                Spacer(Modifier.height(8.dp))
                EInkInputRow("MANUAL CITY OVERRIDE", city, { city = it }, "e.g. Riyadh / Redmond / London", onTextFocus)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    EInkInputRow("LATITUDE", latStr, { latStr = it }, "24.7136", onTextFocus, Modifier.weight(1f))
                    EInkInputRow("LONGITUDE", lonStr, { lonStr = it }, "46.6753", onTextFocus, Modifier.weight(1f))
                }
                Spacer(Modifier.height(8.dp))
                EInkButton(
                    text = "APPLY MANUAL OVERRIDE",
                    onClick = {
                        val la = latStr.toDoubleOrNull()
                        val lo = lonStr.toDoubleOrNull()
                        if (la != null && lo != null) {
                            onSaveManualLoc(city, la, lo, state.location.method)
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }

            HudBracketCard(label = "E-INK DESK DISPLAY") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("KEEP SCREEN AWAKE (DESK STAND)", fontFamily = FontFamily.Monospace, fontSize = 11.sp, color = c.ink)
                    EInkButton(
                        text = if (state.keepScreenAwake) "ON" else "OFF",
                        onClick = onToggleKeepAwake,
                        inverted = state.keepScreenAwake,
                        compact = true
                    )
                }
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("INK POLARITY", fontFamily = FontFamily.Monospace, fontSize = 11.sp, color = c.ink)
                    EInkButton(
                        text = if (state.darkInk) "OBSIDIAN" else "PAPER",
                        onClick = onToggleDarkInk,
                        inverted = state.darkInk,
                        compact = true
                    )
                }
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("TELEMETRY CADENCE", fontFamily = FontFamily.Monospace, fontSize = 11.sp, color = c.ink)
                    EInkButton(text = "EVERY ${state.refreshMinutes}M", onClick = onCycleRefresh, compact = true)
                }
            }

            HudBracketCard(label = "ARCHITECT OPS TELEMETRY (LOCAL ONLY)") {
                EInkInputRow("GITHUB READ-ONLY PAT (OPTIONAL)", pat, { pat = it }, "github_pat_...", onTextFocus)
                Spacer(Modifier.height(6.dp))
                EInkInputRow("STATUS RSS / ATOM FEED", statusUrl, { statusUrl = it }, "https://azurestatuscdn.azureedge.net/en-us/status/feed/", onTextFocus)
                Spacer(Modifier.height(8.dp))
                EInkButton(
                    text = "SAVE OPS CONFIG",
                    onClick = { onSaveOps(pat, statusUrl) },
                    inverted = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            HudBracketCard(label = "BYO MICROSOFT FOUNDRY AI (OPTIONAL)") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("ENABLE EXTENDED REFLECTIONS", fontFamily = FontFamily.Monospace, fontSize = 11.sp, color = c.ink)
                    EInkButton(
                        text = if (aiEnabled) "ON" else "OFF",
                        onClick = { aiEnabled = !aiEnabled },
                        inverted = aiEnabled,
                        compact = true
                    )
                }
                Spacer(Modifier.height(6.dp))
                EInkInputRow("ENDPOINT URL", aiEndpoint, { aiEndpoint = it }, "https://<project>.services.ai.azure.com", onTextFocus)
                Spacer(Modifier.height(6.dp))
                EInkInputRow("MODEL / DEPLOYMENT", aiModel, { aiModel = it }, "gpt-4o-mini / gpt-5", onTextFocus)
                Spacer(Modifier.height(6.dp))
                EInkInputRow("API KEY", aiKey, { aiKey = it }, "Local device only", onTextFocus)
                Spacer(Modifier.height(8.dp))
                EInkButton(
                    text = "SAVE BYO AI",
                    onClick = { onSaveByoAi(ByoAiConfig(aiEnabled, aiEndpoint, aiModel, aiKey)) },
                    inverted = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}
