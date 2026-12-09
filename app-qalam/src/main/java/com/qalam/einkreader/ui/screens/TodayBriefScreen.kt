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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qalam.einkreader.domain.DateFormatter
import com.qalam.einkreader.model.Article
import com.qalam.einkreader.model.DomainPillar
import com.qalam.core.eink.hardware.HardwarePageAction
import com.qalam.einkreader.ui.QalamUiState
import com.qalam.einkreader.ui.ArticleBriefCard
import com.qalam.core.eink.components.EInkButton
import com.qalam.core.eink.components.EInkChip
import com.qalam.core.eink.components.EInkDivider
import com.qalam.core.eink.components.EInkPaginationBar
import com.qalam.core.eink.components.HudBracketCard
import com.qalam.core.eink.components.QalamEmblem
import com.qalam.core.eink.components.SegmentedProgressBar
import com.qalam.core.eink.theme.LocalEInkColors
import kotlinx.coroutines.flow.SharedFlow

private val contemplativeQuotes = listOf(
    "\"Knowledge without action is madness, and action without knowledge is void.\" — Al-Ghazali",
    "\"The pen wrote what is to be; clarity of architecture mirrors clarity of thought.\" — Qalam Note",
    "\"What you seek is seeking you.\" — Jalal al-Din Rumi",
    "\"The universe is a great book; read it with both intellect and presence.\" — Ibn Arabi",
    "\"Simplicity is the hardest discipline in distributed systems and in the spiritual path.\" — Daily Note"
)

@Composable
fun TodayBriefScreen(
    state: QalamUiState,
    hardwareEvents: SharedFlow<HardwarePageAction>,
    onSync: () -> Unit,
    onRecurate: () -> Unit,
    onPrefetchOffline: () -> Unit,
    onCleanInk: () -> Unit,
    onOpenArticle: (Article) -> Unit,
    onToggleSave: (Article) -> Unit,
    onToggleRead: (Article) -> Unit
) {
    val c = LocalEInkColors.current
    var selectedPillar by remember { mutableStateOf<DomainPillar?>(null) }
    var unreadOnly by remember { mutableStateOf(false) }
    var currentPage by remember { mutableIntStateOf(0) }

    val filtered = remember(state.dailyBrief, selectedPillar, unreadOnly) {
        state.dailyBrief.filter { a ->
            (selectedPillar == null || a.domain == selectedPillar) &&
                (!unreadOnly || !a.isRead)
        }
    }

    val pageSize = 4
    val totalPages = ((filtered.size + pageSize - 1) / pageSize).coerceAtLeast(1)
    if (currentPage >= totalPages) currentPage = (totalPages - 1).coerceAtLeast(0)

    LaunchedEffect(hardwareEvents, totalPages) {
        hardwareEvents.collect { action ->
            when (action) {
                HardwarePageAction.NEXT -> if (currentPage < totalPages - 1) currentPage++
                HardwarePageAction.PREV -> if (currentPage > 0) currentPage--
            }
        }
    }

    val pageItems = remember(filtered, currentPage) {
        val from = (currentPage * pageSize).coerceAtMost(filtered.size)
        val to = (from + pageSize).coerceAtMost(filtered.size)
        filtered.subList(from, to)
    }

    val dailyQuote = remember(state.stats.dateKey) {
        val idx = kotlin.math.abs(state.stats.dateKey.hashCode()) % contemplativeQuotes.size
        contemplativeQuotes[idx]
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(c.paper)
    ) {
        // ---- TOP FUTURISTIC MASTHEAD ----
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(c.paper)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                QalamEmblem()
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "QALAM // DAILY BRIEF",
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 15.sp,
                        letterSpacing = 1.1.sp,
                        color = c.ink,
                        maxLines = 1
                    )
                    val dateLine = buildString {
                        append(state.stats.gregorianLabel)
                        if (state.stats.hijriLabel.isNotBlank()) {
                            append(" · ")
                            append(state.stats.hijriLabel)
                        }
                    }
                    Text(
                        text = dateLine,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 9.5.sp,
                        letterSpacing = 0.3.sp,
                        color = c.inkMuted,
                        maxLines = 1
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                EInkButton(
                    text = "◈",
                    onClick = onCleanInk,
                    compact = true
                )
                EInkButton(
                    text = if (state.syncProgress.isRunning) "SYNC..." else "↻ SYNC",
                    onClick = onSync,
                    inverted = !state.syncProgress.isRunning,
                    enabled = !state.syncProgress.isRunning,
                    compact = true
                )
            }
        }
        EInkDivider(thickness = 2.dp)

        // ---- MAIN BODY ----
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Telemetry & Sync HUD Card
            val progressFraction = if (state.stats.totalBrief > 0) {
                state.stats.completedBrief.toFloat() / state.stats.totalBrief.toFloat()
            } else 0f

            val lastSyncText = if (state.stats.lastSyncAt > 0L) {
                "SYNC ${DateFormatter.relativeAge(state.stats.lastSyncAt)}"
            } else {
                "NOT SYNCED"
            }

            HudBracketCard(
                label = "EDITION TELEMETRY // ${state.stats.enabledFeeds} FEEDS",
                rightLabel = "STREAK ${state.stats.streakDays}D · $lastSyncText"
            ) {
                if (state.syncProgress.isRunning) {
                    val syncFrac = if (state.syncProgress.total > 0) {
                        state.syncProgress.completed.toFloat() / state.syncProgress.total.toFloat()
                    } else 0f
                    Text(
                        text = "FETCHING [${state.syncProgress.completed}/${state.syncProgress.total}] · +${state.syncProgress.newArticles} NEW",
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        color = c.ink
                    )
                    Spacer(Modifier.height(4.dp))
                    SegmentedProgressBar(fraction = syncFrac, segments = 20)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = state.syncProgress.currentLabel,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp,
                        color = c.inkMuted,
                        maxLines = 1
                    )
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "READ %02d / %02d".format(state.stats.completedBrief, state.stats.totalBrief),
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            color = c.ink
                        )
                        Text(
                            text = "${state.stats.remainingMinutes} MIN LEFT · ${state.stats.healthyFeeds}/${state.stats.enabledFeeds} ONLINE",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.sp,
                            color = c.inkMuted
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    SegmentedProgressBar(fraction = progressFraction, segments = 18)
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        EInkButton(
                            text = "⟳ RE-CURATE",
                            onClick = onRecurate,
                            compact = true,
                            modifier = Modifier.weight(1f)
                        )
                        EInkButton(
                            text = "↓ OFFLINE",
                            onClick = onPrefetchOffline,
                            compact = true,
                            modifier = Modifier.weight(1f)
                        )
                        EInkButton(
                            text = if (unreadOnly) "● UNREAD" else "○ ALL",
                            onClick = {
                                unreadOnly = !unreadOnly
                                currentPage = 0
                            },
                            inverted = unreadOnly,
                            compact = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            if (state.hudBanner.isNotBlank()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(c.invertedBg)
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = "▸ ${state.hudBanner}",
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        color = c.invertedText
                    )
                }
            }

            // Domain filter chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                EInkChip(
                    text = "ALL (${state.dailyBrief.size})",
                    selected = selectedPillar == null,
                    onClick = {
                        selectedPillar = null
                        currentPage = 0
                    }
                )
                val pillars = listOf(
                    DomainPillar.MS_AZURE,
                    DomainPillar.AI_RESEARCH,
                    DomainPillar.ARCHITECTURE,
                    DomainPillar.ISLAM,
                    DomainPillar.SUFISM
                )
                for (pillar in pillars) {
                    val count = state.dailyBrief.count { it.domain == pillar }
                    EInkChip(
                        text = "${pillar.shortTag} ($count)",
                        selected = selectedPillar == pillar,
                        onClick = {
                            selectedPillar = if (selectedPillar == pillar) null else pillar
                            currentPage = 0
                        }
                    )
                }
            }

            // Daily Read Cards
            if (pageItems.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.5.dp, c.borderStrong)
                        .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = if (state.syncProgress.isRunning) {
                            "ASSEMBLING YOUR DAILY EDITION..."
                        } else if (state.dailyBrief.isEmpty()) {
                            "NO DAILY BRIEF YET"
                        } else {
                            "NO ITEMS IN THIS FILTER"
                        },
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        color = c.ink
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = if (state.syncProgress.isRunning) {
                            "Pulling fresh articles across Microsoft AI, Architecture, Islam & Sufism and curating your balanced Daily Brief."
                        } else if (state.dailyBrief.isEmpty()) {
                            "Connect to Wi-Fi and tap SYNC to fetch all 58 curated feeds across Microsoft AI, Architecture, Islam & Sufism."
                        } else {
                            "Switch filter to ALL or tap RE-CURATE for a fresh edition."
                        },
                        fontFamily = FontFamily.Serif,
                        fontSize = 14.sp,
                        color = c.inkSecondary
                    )
                    if (!state.syncProgress.isRunning && state.dailyBrief.isEmpty()) {
                        Spacer(Modifier.height(12.dp))
                        EInkButton(
                            text = "↻ FETCH ALL 58 FEEDS NOW",
                            onClick = onSync,
                            inverted = true
                        )
                    }
                }
            } else {
                pageItems.forEachIndexed { localIdx, article ->
                    val globalIndex = currentPage * pageSize + localIdx + 1
                    ArticleBriefCard(
                        article = article,
                        indexNumber = globalIndex,
                        onOpen = { onOpenArticle(article) },
                        onToggleSave = { onToggleSave(article) },
                        onToggleRead = { onToggleRead(article) }
                    )
                }
            }

            // Minimalist Contemplative Quote Strip
            Text(
                text = dailyQuote,
                fontFamily = FontFamily.Serif,
                fontStyle = FontStyle.Italic,
                fontSize = 12.sp,
                lineHeight = 16.sp,
                color = c.inkMuted,
                modifier = Modifier.padding(top = 4.dp, bottom = 6.dp)
            )
        }

        // Discrete E-Ink Pagination Footer
        EInkPaginationBar(
            currentPage = currentPage,
            totalPages = totalPages,
            onPrev = { if (currentPage > 0) currentPage-- },
            onNext = { if (currentPage < totalPages - 1) currentPage++ }
        )
    }
}
