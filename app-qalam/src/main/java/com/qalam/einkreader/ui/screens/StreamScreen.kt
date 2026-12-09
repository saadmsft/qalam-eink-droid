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
import androidx.compose.foundation.text.BasicTextField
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qalam.einkreader.model.Article
import com.qalam.einkreader.model.DomainPillar
import com.qalam.core.eink.hardware.HardwarePageAction
import com.qalam.einkreader.ui.QalamUiState
import com.qalam.einkreader.ui.ArticleBriefCard
import com.qalam.core.eink.components.EInkButton
import com.qalam.core.eink.components.EInkChip
import com.qalam.core.eink.components.EInkDivider
import com.qalam.core.eink.components.EInkPaginationBar
import com.qalam.core.eink.theme.LocalEInkColors
import kotlinx.coroutines.flow.SharedFlow

@Composable
fun StreamScreen(
    state: QalamUiState,
    hardwareEvents: SharedFlow<HardwarePageAction>,
    onTextInputFocus: (Boolean) -> Unit,
    onOpenArticle: (Article) -> Unit,
    onToggleSave: (Article) -> Unit,
    onToggleRead: (Article) -> Unit,
    onSync: () -> Unit
) {
    val c = LocalEInkColors.current
    var query by remember { mutableStateOf("") }
    var selectedPillar by remember { mutableStateOf<DomainPillar?>(null) }
    var unreadOnly by remember { mutableStateOf(false) }
    var currentPage by remember { mutableIntStateOf(0) }

    DisposableEffect(Unit) {
        onDispose { onTextInputFocus(false) }
    }

    val filtered = remember(state.streamArticles, query, selectedPillar, unreadOnly) {
        val q = query.trim().lowercase()
        state.streamArticles.filter { a ->
            (selectedPillar == null || a.domain == selectedPillar) &&
                (!unreadOnly || !a.isRead) &&
                (q.isEmpty() ||
                    a.title.lowercase().contains(q) ||
                    a.feedName.lowercase().contains(q) ||
                    a.summary.lowercase().contains(q))
        }
    }

    val pageSize = 5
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
                    text = "STREAM // ALL FEEDS",
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 15.sp,
                    letterSpacing = 1.sp,
                    color = c.ink
                )
                Text(
                    text = "${filtered.size} MATCHING · ${state.stats.totalArticles} CACHED LOCALLY",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp,
                    color = c.inkMuted
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                EInkButton(
                    text = if (unreadOnly) "● UNREAD" else "○ ALL",
                    onClick = {
                        unreadOnly = !unreadOnly
                        currentPage = 0
                    },
                    inverted = unreadOnly,
                    compact = true
                )
                EInkButton(
                    text = "↻ SYNC",
                    onClick = onSync,
                    enabled = !state.syncProgress.isRunning,
                    compact = true
                )
            }
        }
        EInkDivider(thickness = 2.dp)

        // Search bar + filter chips
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.5.dp, c.borderStrong)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                BasicTextField(
                    value = query,
                    onValueChange = {
                        query = it
                        currentPage = 0
                    },
                    singleLine = true,
                    cursorBrush = SolidColor(c.ink),
                    textStyle = TextStyle(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 13.sp,
                        color = c.ink
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .onFocusChanged { onTextInputFocus(it.isFocused) },
                    decorationBox = { inner ->
                        if (query.isEmpty()) {
                            Text(
                                text = "SEARCH HEADLINES, SOURCES, TOPICS...",
                                fontFamily = FontFamily.Monospace,
                                fontSize = 12.sp,
                                color = c.inkMuted
                            )
                        }
                        inner()
                    }
                )
                if (query.isNotEmpty()) {
                    EInkButton(
                        text = "✕",
                        onClick = {
                            query = ""
                            currentPage = 0
                        },
                        compact = true
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                EInkChip(
                    text = "ALL",
                    selected = selectedPillar == null,
                    onClick = {
                        selectedPillar = null
                        currentPage = 0
                    }
                )
                for (p in DomainPillar.entries) {
                    EInkChip(
                        text = p.shortTag,
                        selected = selectedPillar == p,
                        onClick = {
                            selectedPillar = if (selectedPillar == p) null else p
                            currentPage = 0
                        }
                    )
                }
            }
        }

        EInkDivider(thickness = 1.dp)

        // Article cards
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (pageItems.isEmpty()) {
                Text(
                    text = "NO ARTICLES FOUND. TRY CLEARING FILTERS OR SYNCING FEEDS.",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 12.sp,
                    color = c.inkMuted,
                    modifier = Modifier.padding(16.dp)
                )
            } else {
                pageItems.forEach { article ->
                    ArticleBriefCard(
                        article = article,
                        onOpen = { onOpenArticle(article) },
                        onToggleSave = { onToggleSave(article) },
                        onToggleRead = { onToggleRead(article) }
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
        }

        EInkPaginationBar(
            currentPage = currentPage,
            totalPages = totalPages,
            onPrev = { if (currentPage > 0) currentPage-- },
            onNext = { if (currentPage < totalPages - 1) currentPage++ }
        )
    }
}
