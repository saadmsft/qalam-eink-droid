package com.qalam.einkreader.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qalam.einkreader.model.DomainPillar
import com.qalam.einkreader.model.ReaderSettings
import com.qalam.core.eink.hardware.HardwarePageAction
import com.qalam.einkreader.ui.QalamUiState
import com.qalam.core.eink.ai.ByoAiConfig
import com.qalam.core.eink.components.EInkButton
import com.qalam.core.eink.components.EInkChip
import com.qalam.core.eink.components.EInkDivider
import com.qalam.core.eink.components.EInkInputRow
import com.qalam.core.eink.components.EInkPaginationBar
import com.qalam.core.eink.components.EInkTag
import com.qalam.core.eink.components.HudBracketCard
import com.qalam.core.eink.theme.LocalEInkColors
import kotlinx.coroutines.flow.SharedFlow

private enum class ConfigSubTab(val label: String) {
    FEEDS("FEED MATRIX"),
    BOOX("BOOX & BRIEF")
}

@Composable
fun SourcesConfigScreen(
    state: QalamUiState,
    hardwareEvents: SharedFlow<HardwarePageAction>,
    onTextInputFocus: (Boolean) -> Unit,
    onToggleFeed: (String, Boolean) -> Unit,
    onToggleDomain: (DomainPillar, Boolean) -> Unit,
    onAddCustomFeed: (String, String, DomainPillar) -> Unit,
    onDeleteFeed: (String) -> Unit,
    onImportOpmlClick: () -> Unit,
    onExportOpmlClick: () -> Unit,
    onUpdateSettings: ((ReaderSettings) -> ReaderSettings) -> Unit,
    onSaveByoAiConfig: (ByoAiConfig) -> Unit,
    onRecurateBrief: () -> Unit,
    onSyncNow: () -> Unit,
    onCleanInk: () -> Unit
) {
    val c = LocalEInkColors.current
    var subTab by remember { mutableStateOf(ConfigSubTab.FEEDS) }
    var selectedPillar by remember { mutableStateOf<DomainPillar?>(null) }
    var currentPage by remember { mutableIntStateOf(0) }
    var showAddFeed by remember { mutableStateOf(false) }

    var newFeedName by remember { mutableStateOf("") }
    var newFeedUrl by remember { mutableStateOf("") }
    var newFeedPillar by remember { mutableStateOf(DomainPillar.AI_RESEARCH) }

    DisposableEffect(Unit) {
        onDispose { onTextInputFocus(false) }
    }

    val filteredFeeds = remember(state.feeds, selectedPillar) {
        if (selectedPillar == null) state.feeds else state.feeds.filter { it.domain == selectedPillar }
    }

    val pageSize = 7
    val totalPages = if (subTab == ConfigSubTab.FEEDS) {
        ((filteredFeeds.size + pageSize - 1) / pageSize).coerceAtLeast(1)
    } else 1
    if (currentPage >= totalPages) currentPage = (totalPages - 1).coerceAtLeast(0)

    LaunchedEffect(hardwareEvents, totalPages, subTab) {
        hardwareEvents.collect { action ->
            if (subTab == ConfigSubTab.FEEDS) {
                when (action) {
                    HardwarePageAction.NEXT -> if (currentPage < totalPages - 1) currentPage++
                    HardwarePageAction.PREV -> if (currentPage > 0) currentPage--
                }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(c.paper)
    ) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "CONFIG // FEEDS & BOOX OS",
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 15.sp,
                    letterSpacing = 1.sp,
                    color = c.ink
                )
                Text(
                    text = "${state.stats.enabledFeeds}/${state.feeds.size} FEEDS ENABLED · ${state.stats.healthyFeeds} HEALTHY",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp,
                    color = c.inkMuted
                )
            }
            EInkButton(
                text = if (showAddFeed) "✕ CLOSE" else "+ ADD FEED",
                onClick = {
                    subTab = ConfigSubTab.FEEDS
                    showAddFeed = !showAddFeed
                },
                inverted = !showAddFeed,
                compact = true
            )
        }
        EInkDivider(thickness = 2.dp)

        // Sub-tabs
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            ConfigSubTab.entries.forEach { tab ->
                EInkChip(
                    text = tab.label,
                    selected = subTab == tab,
                    onClick = { subTab = tab },
                    modifier = Modifier.weight(1f)
                )
            }
        }
        EInkDivider(thickness = 1.dp)

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            when (subTab) {
                ConfigSubTab.FEEDS -> {
                    if (showAddFeed) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(c.surfaceAlt)
                                .border(1.5.dp, c.borderStrong)
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "ADD CUSTOM RSS / ATOM FEED",
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp,
                                color = c.ink
                            )
                            EInkInputRow("NAME", newFeedName, { newFeedName = it }, "e.g. Azure Architecture Blog", onTextInputFocus)
                            EInkInputRow("FEED URL", newFeedUrl, { newFeedUrl = it }, "https://example.com/feed.xml", onTextInputFocus)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                DomainPillar.entries.forEach { p ->
                                    EInkChip(
                                        text = p.shortTag,
                                        selected = newFeedPillar == p,
                                        onClick = { newFeedPillar = p }
                                    )
                                }
                            }
                            EInkButton(
                                text = "ADD FEED",
                                onClick = {
                                    if (newFeedUrl.isNotBlank()) {
                                        onAddCustomFeed(newFeedName, newFeedUrl, newFeedPillar)
                                        newFeedName = ""
                                        newFeedUrl = ""
                                        showAddFeed = false
                                    }
                                },
                                inverted = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }

                    // OPML Tools
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        EInkButton(
                            text = "↑ IMPORT OPML",
                            onClick = onImportOpmlClick,
                            compact = true,
                            modifier = Modifier.weight(1f)
                        )
                        EInkButton(
                            text = "↓ EXPORT OPML",
                            onClick = onExportOpmlClick,
                            compact = true,
                            modifier = Modifier.weight(1f)
                        )
                        EInkButton(
                            text = "↻ SYNC ALL",
                            onClick = onSyncNow,
                            inverted = true,
                            enabled = !state.syncProgress.isRunning,
                            compact = true,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    // Pillar Filter + Quick Bulk Toggle
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        EInkChip(
                            text = "ALL (${state.feeds.size})",
                            selected = selectedPillar == null,
                            onClick = {
                                selectedPillar = null
                                currentPage = 0
                            }
                        )
                        DomainPillar.entries.forEach { p ->
                            val cnt = state.feeds.count { it.domain == p }
                            if (cnt > 0) {
                                EInkChip(
                                    text = "${p.shortTag} ($cnt)",
                                    selected = selectedPillar == p,
                                    onClick = {
                                        selectedPillar = if (selectedPillar == p) null else p
                                        currentPage = 0
                                    }
                                )
                            }
                        }
                    }

                    if (selectedPillar != null) {
                        val p = selectedPillar!!
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            EInkButton(
                                text = "ENABLE ALL ${p.shortTag}",
                                onClick = { onToggleDomain(p, true) },
                                compact = true,
                                modifier = Modifier.weight(1f)
                            )
                            EInkButton(
                                text = "PAUSE ALL ${p.shortTag}",
                                onClick = { onToggleDomain(p, false) },
                                compact = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    // Paginated Feed Rows
                    val from = (currentPage * pageSize).coerceAtMost(filteredFeeds.size)
                    val to = (from + pageSize).coerceAtMost(filteredFeeds.size)
                    val pageFeeds = filteredFeeds.subList(from, to)

                    pageFeeds.forEach { feed ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.2.dp, if (feed.enabled) c.borderStrong else c.borderSubtle)
                                .background(if (feed.enabled) c.paper else c.surfaceAlt)
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        EInkTag(text = feed.domain.shortTag, inverted = feed.enabled)
                                        if (feed.highVolume) EInkTag(text = "HIGH VOL")
                                        val healthLabel = when (feed.lastStatus) {
                                            "OK" -> "OK · ${feed.lastItemCount}"
                                            "ERR" -> "ERR"
                                            else -> "READY"
                                        }
                                        EInkTag(text = healthLabel)
                                    }
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = feed.name,
                                        fontFamily = FontFamily.Serif,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 15.sp,
                                        color = if (feed.enabled) c.ink else c.inkMuted
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    EInkButton(
                                        text = if (feed.enabled) "ON" else "OFF",
                                        onClick = { onToggleFeed(feed.id, !feed.enabled) },
                                        inverted = feed.enabled,
                                        compact = true
                                    )
                                    if (feed.id.startsWith("custom_")) {
                                        EInkButton(
                                            text = "✕",
                                            onClick = { onDeleteFeed(feed.id) },
                                            compact = true
                                        )
                                    }
                                }
                            }
                            Text(
                                text = feed.feedUrl,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 10.sp,
                                color = c.inkMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (feed.lastError.isNotBlank()) {
                                Text(
                                    text = "LAST ERROR: ${feed.lastError}",
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 10.sp,
                                    color = c.inkSecondary
                                )
                            }
                        }
                    }
                }

                ConfigSubTab.BOOX -> {
                    val s = state.settings

                    // 1. Daily Brief Curation Engine Controls
                    HudBracketCard(label = "DAILY BRIEF CURATION QUOTAS") {
                        Text(
                            text = "TARGET DAILY EDITION SIZE: ${s.dailyBriefCount} ARTICLES",
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                            color = c.ink
                        )
                        Spacer(Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(8, 12, 16, 20).forEach { count ->
                                EInkChip(
                                    text = "$count",
                                    selected = s.dailyBriefCount == count,
                                    onClick = { onUpdateSettings { it.copy(dailyBriefCount = count) } },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                        Spacer(Modifier.height(10.dp))

                        QuotaRow("MICROSOFT & AZURE AI", s.msQuota) { v ->
                            onUpdateSettings { it.copy(msQuota = v) }
                        }
                        QuotaRow("AI ENGINEERING & PAPERS", s.aiQuota) { v ->
                            onUpdateSettings { it.copy(aiQuota = v) }
                        }
                        QuotaRow("SYSTEMS & ARCHITECTURE", s.archQuota) { v ->
                            onUpdateSettings { it.copy(archQuota = v) }
                        }
                        QuotaRow("ISLAM & SCHOLARSHIP", s.islamQuota) { v ->
                            onUpdateSettings { it.copy(islamQuota = v) }
                        }
                        QuotaRow("SUFISM & SPIRITUALITY", s.sufismQuota) { v ->
                            onUpdateSettings { it.copy(sufismQuota = v) }
                        }

                        Spacer(Modifier.height(8.dp))
                        EInkButton(
                            text = "APPLY QUOTAS & RE-CURATE TODAY",
                            onClick = onRecurateBrief,
                            inverted = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    // 2. Boox Go 7 Hardware & E-Ink Display
                    HudBracketCard(label = "BOOX GO 7 // E-INK HARDWARE") {
                        SettingToggleRow(
                            title = "INK DISPLAY MODE",
                            detail = if (s.darkInk) "Obsidian Dark (night frontlight)" else "Pure Paper White (Carta optimal)",
                            valueLabel = if (s.darkInk) "OBSIDIAN" else "PAPER",
                            active = s.darkInk
                        ) { onUpdateSettings { it.copy(darkInk = !it.darkInk) } }

                        SettingToggleRow(
                            title = "INVERT PAGE-TURN BUTTONS",
                            detail = "Swap top/bottom side buttons for left-handed grip",
                            valueLabel = if (s.invertHardwareButtons) "INVERTED" else "STANDARD",
                            active = s.invertHardwareButtons
                        ) { onUpdateSettings { it.copy(invertHardwareButtons = !it.invertHardwareButtons) } }

                        SettingToggleRow(
                            title = "TOUCH TAP-ZONE PAGING",
                            detail = "Left 30% Prev · Center HUD · Right 30% Next",
                            valueLabel = if (s.enableTapZones) "ON" else "OFF",
                            active = s.enableTapZones
                        ) { onUpdateSettings { it.copy(enableTapZones = !it.enableTapZones) } }

                        SettingToggleRow(
                            title = "EXECUTIVE BRIEF COVER PAGE",
                            detail = "Show 3 offline key takeaways before Page 1",
                            valueLabel = if (s.showExecutiveDigest) "ON" else "OFF",
                            active = s.showExecutiveDigest
                        ) { onUpdateSettings { it.copy(showExecutiveDigest = !it.showExecutiveDigest) } }

                        SettingToggleRow(
                            title = "AUTO CLEAN-INK GHOST PURGE",
                            detail = "Full-screen flash sweep every N reader page turns",
                            valueLabel = if (s.autoCleanEveryPages == 0) "OFF" else "EVERY ${s.autoCleanEveryPages} PG",
                            active = s.autoCleanEveryPages > 0
                        ) {
                            val next = when (s.autoCleanEveryPages) {
                                0 -> 5
                                5 -> 8
                                8 -> 12
                                else -> 0
                            }
                            onUpdateSettings { it.copy(autoCleanEveryPages = next) }
                        }

                        Spacer(Modifier.height(6.dp))
                        EInkButton(
                            text = "◈ TRIGGER FULL E-INK REFRESH NOW",
                            onClick = onCleanInk,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    // 3. Offline & Background Sync
                    HudBracketCard(label = "OFFLINE & AUTOMATION") {
                        SettingToggleRow(
                            title = "AUTO-PREFETCH BRIEF FULL TEXT",
                            detail = "Download clean article text after sync for offline flights",
                            valueLabel = if (s.autoPrefetchOffline) "ON" else "OFF",
                            active = s.autoPrefetchOffline
                        ) { onUpdateSettings { it.copy(autoPrefetchOffline = !it.autoPrefetchOffline) } }

                        SettingToggleRow(
                            title = "BACKGROUND 12H SYNC",
                            detail = "Quietly refreshes Daily Brief when Wi-Fi is connected",
                            valueLabel = if (s.backgroundSyncEnabled) "ON" else "OFF",
                            active = s.backgroundSyncEnabled
                        ) { onUpdateSettings { it.copy(backgroundSyncEnabled = !it.backgroundSyncEnabled) } }
                    }

                    // 4. Optional BYO Microsoft Foundry / Azure OpenAI Config
                    var aiEnabled by remember(state.byoAiConfig) { mutableStateOf(state.byoAiConfig.enabled) }
                    var aiEndpoint by remember(state.byoAiConfig) { mutableStateOf(state.byoAiConfig.endpointUrl) }
                    var aiModel by remember(state.byoAiConfig) { mutableStateOf(state.byoAiConfig.modelOrDeployment) }
                    var aiKey by remember(state.byoAiConfig) { mutableStateOf(state.byoAiConfig.apiKey) }

                    HudBracketCard(label = "BYO MICROSOFT FOUNDRY / AZURE AI (OPTIONAL)") {
                        SettingToggleRow(
                            title = "ENABLE BYO AI BRIEFING",
                            detail = "Keys stay strictly local on your Boox. Offline brief remains default.",
                            valueLabel = if (aiEnabled) "ENABLED" else "OFF",
                            active = aiEnabled
                        ) { aiEnabled = !aiEnabled }

                        Spacer(Modifier.height(6.dp))
                        EInkInputRow(
                            label = "ENDPOINT URL",
                            value = aiEndpoint,
                            onValueChange = { aiEndpoint = it },
                            placeholder = "https://<project>.services.ai.azure.com",
                            onTextInputFocus = onTextInputFocus
                        )
                        Spacer(Modifier.height(6.dp))
                        EInkInputRow(
                            label = "MODEL OR DEPLOYMENT",
                            value = aiModel,
                            onValueChange = { aiModel = it },
                            placeholder = "gpt-4o-mini / gpt-5 / deployment",
                            onTextInputFocus = onTextInputFocus
                        )
                        Spacer(Modifier.height(6.dp))
                        EInkInputRow(
                            label = "API KEY (LOCAL DEVICE ONLY)",
                            value = aiKey,
                            onValueChange = { aiKey = it },
                            placeholder = "Paste Azure / Foundry key",
                            onTextInputFocus = onTextInputFocus
                        )
                        Spacer(Modifier.height(8.dp))
                        EInkButton(
                            text = "SAVE BYO AI CONFIG",
                            onClick = {
                                onSaveByoAiConfig(
                                    ByoAiConfig(
                                        enabled = aiEnabled,
                                        endpointUrl = aiEndpoint,
                                        modelOrDeployment = aiModel,
                                        apiKey = aiKey
                                    )
                                )
                            },
                            inverted = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    // Boox setup tip
                    Text(
                        text = "BOOX GO 7 TIP: In Boox E-Ink Center for QALAM, set Refresh Mode to 'Regal' or 'Normal' and Side Buttons to 'Page Turn' or 'Volume' — QALAM intercepts both automatically.",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp,
                        lineHeight = 14.sp,
                        color = c.inkMuted
                    )
                }
            }
        }

        if (subTab == ConfigSubTab.FEEDS) {
            EInkPaginationBar(
                currentPage = currentPage,
                totalPages = totalPages,
                onPrev = { if (currentPage > 0) currentPage-- },
                onNext = { if (currentPage < totalPages - 1) currentPage++ }
            )
        }
    }
}

@Composable
private fun QuotaRow(label: String, value: Int, onChange: (Int) -> Unit) {
    val c = LocalEInkColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            fontFamily = FontFamily.Monospace,
            fontSize = 11.sp,
            color = c.ink
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            EInkButton(
                text = "−",
                onClick = { onChange((value - 1).coerceAtLeast(0)) },
                compact = true
            )
            Text(
                text = "%02d".format(value),
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp,
                color = c.ink
            )
            EInkButton(
                text = "+",
                onClick = { onChange((value + 1).coerceAtMost(8)) },
                compact = true
            )
        }
    }
}

@Composable
private fun SettingToggleRow(
    title: String,
    detail: String,
    valueLabel: String,
    active: Boolean,
    onClick: () -> Unit
) {
    val c = LocalEInkColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
            Text(
                text = title,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                fontSize = 11.sp,
                color = c.ink
            )
            Text(
                text = detail,
                fontFamily = FontFamily.SansSerif,
                fontSize = 12.sp,
                color = c.inkMuted
            )
        }
        EInkButton(
            text = valueLabel,
            onClick = onClick,
            inverted = active,
            compact = true
        )
    }
}
