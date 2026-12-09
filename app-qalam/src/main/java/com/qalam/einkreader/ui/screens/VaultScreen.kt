package com.qalam.einkreader.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qalam.einkreader.model.Article
import com.qalam.einkreader.model.DomainPillar
import com.qalam.einkreader.model.OpdsAcquisitionLink
import com.qalam.einkreader.model.OpdsCatalog
import com.qalam.einkreader.model.WebPortal
import com.qalam.einkreader.ui.DownloadedBookEvent
import com.qalam.core.eink.hardware.HardwarePageAction
import com.qalam.einkreader.ui.QalamUiState
import com.qalam.einkreader.ui.ArticleBriefCard
import com.qalam.core.eink.components.EInkButton
import com.qalam.core.eink.components.EInkChip
import com.qalam.core.eink.components.EInkDivider
import com.qalam.core.eink.components.EInkInputRow
import com.qalam.core.eink.components.EInkPaginationBar
import com.qalam.core.eink.components.EInkTag
import com.qalam.core.eink.theme.LocalEInkColors
import kotlinx.coroutines.flow.SharedFlow

private enum class VaultSubTab(val label: String) {
    SAVED("SAVED"),
    OPDS("OPDS BOOKS"),
    PORTALS("PORTALS")
}

@Composable
fun VaultScreen(
    state: QalamUiState,
    hardwareEvents: SharedFlow<HardwarePageAction>,
    onTextInputFocus: (Boolean) -> Unit,
    onOpenArticle: (Article) -> Unit,
    onToggleSave: (Article) -> Unit,
    onToggleRead: (Article) -> Unit,
    onOpenOpdsCatalog: (OpdsCatalog) -> Unit,
    onNavigateOpdsUrl: (String) -> Unit,
    onSearchOpds: (String) -> Unit,
    onPopOpds: () -> Unit,
    onCloseOpds: () -> Unit,
    onDownloadOpdsBook: (String, OpdsAcquisitionLink) -> Unit,
    onOpenDownloadedBook: (DownloadedBookEvent) -> Unit,
    onAddCustomOpds: (String, String, String, String, String) -> Unit,
    onUpdateOpdsCredentials: (String, String, String) -> Unit,
    onOpenPortalReader: (WebPortal) -> Unit,
    onOpenUrlInBrowser: (String) -> Unit
) {
    val c = LocalEInkColors.current
    var subTab by remember { mutableStateOf(VaultSubTab.SAVED) }
    var currentPage by remember { mutableIntStateOf(0) }
    var portalQuery by remember { mutableStateOf("") }
    var portalPillar by remember { mutableStateOf<DomainPillar?>(null) }
    var opdsSearchQuery by remember { mutableStateOf("") }
    var showAddOpdsForm by remember { mutableStateOf(false) }
    var credTargetCatalog by remember { mutableStateOf<OpdsCatalog?>(null) }

    DisposableEffect(Unit) {
        onDispose { onTextInputFocus(false) }
    }

    // Reset page when switching subtabs or OPDS page stack changes
    LaunchedEffect(subTab, state.opdsState.pageStack.size) {
        currentPage = 0
    }

    // Determine active list size for pagination
    val filteredPortals = remember(state.webPortals, portalQuery, portalPillar) {
        val q = portalQuery.trim().lowercase()
        state.webPortals.filter { p ->
            (portalPillar == null || p.domain == portalPillar) &&
                (q.isEmpty() || p.name.lowercase().contains(q) || p.notes.lowercase().contains(q) || p.categoryLabel.lowercase().contains(q))
        }
    }

    val pageSize = when (subTab) {
        VaultSubTab.SAVED -> 4
        VaultSubTab.OPDS -> if (state.opdsState.activeCatalog != null) 6 else 6
        VaultSubTab.PORTALS -> 6
    }

    val totalItems = when (subTab) {
        VaultSubTab.SAVED -> state.savedArticles.size
        VaultSubTab.OPDS -> state.opdsState.currentPage?.entries?.size ?: state.opdsCatalogs.size
        VaultSubTab.PORTALS -> filteredPortals.size
    }
    val totalPages = ((totalItems + pageSize - 1) / pageSize).coerceAtLeast(1)
    if (currentPage >= totalPages) currentPage = (totalPages - 1).coerceAtLeast(0)

    LaunchedEffect(hardwareEvents, totalPages) {
        hardwareEvents.collect { action ->
            when (action) {
                HardwarePageAction.NEXT -> if (currentPage < totalPages - 1) currentPage++
                HardwarePageAction.PREV -> if (currentPage > 0) currentPage--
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
                    text = "VAULT // LIBRARY & OPDS",
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 15.sp,
                    letterSpacing = 1.sp,
                    color = c.ink
                )
                Text(
                    text = "${state.savedArticles.size} SAVED · ${state.opdsCatalogs.size} OPDS · ${state.webPortals.size} PORTALS",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp,
                    color = c.inkMuted
                )
            }
            if (subTab == VaultSubTab.OPDS && state.opdsState.activeCatalog == null) {
                EInkButton(
                    text = if (showAddOpdsForm) "✕ CLOSE" else "+ ADD OPDS",
                    onClick = { showAddOpdsForm = !showAddOpdsForm },
                    inverted = !showAddOpdsForm,
                    compact = true
                )
            }
        }
        EInkDivider(thickness = 2.dp)

        // Sub-tabs
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            VaultSubTab.entries.forEach { tab ->
                val count = when (tab) {
                    VaultSubTab.SAVED -> state.savedArticles.size
                    VaultSubTab.OPDS -> state.opdsCatalogs.size
                    VaultSubTab.PORTALS -> state.webPortals.size
                }
                EInkChip(
                    text = "${tab.label} ($count)",
                    selected = subTab == tab,
                    onClick = { subTab = tab },
                    modifier = Modifier.weight(1f)
                )
            }
        }
        EInkDivider(thickness = 1.dp)

        // Body
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            when (subTab) {
                VaultSubTab.SAVED -> {
                    val slice = state.savedArticles.slicePage(currentPage, pageSize)
                    if (slice.isEmpty()) {
                        EmptyVaultBox(
                            title = "VAULT IS EMPTY",
                            subtitle = "Star any article (☆ SAVE) or write a margin note while reading to keep it permanently offline here."
                        )
                    } else {
                        slice.forEach { article ->
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                ArticleBriefCard(
                                    article = article,
                                    onOpen = { onOpenArticle(article) },
                                    onToggleSave = { onToggleSave(article) },
                                    onToggleRead = { onToggleRead(article) }
                                )
                                if (article.marginNote.isNotBlank()) {
                                    Text(
                                        text = "✎ NOTE: ${article.marginNote}",
                                        fontFamily = FontFamily.Serif,
                                        fontStyle = FontStyle.Italic,
                                        fontSize = 13.sp,
                                        color = c.inkSecondary,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(c.surfaceAlt)
                                            .border(1.dp, c.borderStrong)
                                            .padding(8.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                VaultSubTab.OPDS -> {
                    val opds = state.opdsState
                    if (opds.activeCatalog == null) {
                        // ---- OPDS CATALOG LIST ----
                        if (showAddOpdsForm) {
                            AddOpdsForm(
                                onTextInputFocus = onTextInputFocus,
                                onAdd = { name, url, proto, user, pass ->
                                    onAddCustomOpds(name, url, proto, user, pass)
                                    showAddOpdsForm = false
                                }
                            )
                        }
                        if (credTargetCatalog != null) {
                            val target = credTargetCatalog!!
                            OpdsCredentialsBox(
                                catalog = target,
                                onTextInputFocus = onTextInputFocus,
                                onSave = { u, p ->
                                    onUpdateOpdsCredentials(target.id, u, p)
                                    credTargetCatalog = null
                                },
                                onCancel = { credTargetCatalog = null }
                            )
                        }

                        val slice = state.opdsCatalogs.slicePage(currentPage, pageSize)
                        slice.forEach { cat ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(1.5.dp, c.borderStrong)
                                    .background(c.paper)
                                    .clickable { onOpenOpdsCatalog(cat) }
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = cat.name,
                                        fontFamily = FontFamily.Serif,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 17.sp,
                                        color = c.ink,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        EInkTag(text = cat.protocol, inverted = true)
                                        if (cat.requiresAuth) {
                                            EInkTag(
                                                text = if (cat.username.isNotBlank()) "AUTH SET" else "LOGIN REQ"
                                            )
                                        }
                                    }
                                }
                                Text(
                                    text = cat.url,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 10.sp,
                                    color = c.inkMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (cat.notes.isNotBlank()) {
                                    Text(
                                        text = cat.notes,
                                        fontFamily = FontFamily.SansSerif,
                                        fontSize = 13.sp,
                                        color = c.inkSecondary
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    EInkButton(
                                        text = "BROWSE CATALOG ▸",
                                        onClick = { onOpenOpdsCatalog(cat) },
                                        inverted = true,
                                        compact = true
                                    )
                                    EInkButton(
                                        text = "CREDENTIALS",
                                        onClick = { credTargetCatalog = cat },
                                        compact = true
                                    )
                                }
                            }
                        }
                    } else {
                        // ---- ACTIVE OPDS CATALOG BROWSER ----
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                EInkButton(text = "◂ BACK", onClick = onPopOpds, compact = true)
                                Column {
                                    Text(
                                        text = opds.currentPage?.title ?: opds.activeCatalog.name,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp,
                                        color = c.ink,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${opds.currentPage?.protocolUsed ?: opds.activeCatalog.protocol} · DEPTH ${opds.pageStack.size}",
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 10.sp,
                                        color = c.inkMuted
                                    )
                                }
                            }
                            EInkButton(text = "CATALOGS", onClick = onCloseOpds, compact = true)
                        }

                        // Download status / open in Boox NeoReader banner
                        if (opds.downloadBanner.isNotBlank()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(c.invertedBg)
                                    .padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = opds.downloadBanner,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.sp,
                                    color = c.invertedText
                                )
                                opds.lastDownload?.let { dl ->
                                    EInkButton(
                                        text = "OPEN IN BOOX NEOREADER ▸",
                                        onClick = { onOpenDownloadedBook(dl) },
                                        compact = true
                                    )
                                }
                            }
                        }

                        // Catalog search bar if OPDS feed supports search
                        if (!opds.currentPage?.searchTemplateUrl.isNullOrBlank()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                BasicTextField(
                                    value = opdsSearchQuery,
                                    onValueChange = { opdsSearchQuery = it },
                                    singleLine = true,
                                    cursorBrush = SolidColor(c.ink),
                                    textStyle = TextStyle(
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 13.sp,
                                        color = c.ink
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .border(1.5.dp, c.borderStrong)
                                        .padding(horizontal = 10.dp, vertical = 8.dp)
                                        .onFocusChanged { onTextInputFocus(it.isFocused) },
                                    decorationBox = { inner ->
                                        if (opdsSearchQuery.isEmpty()) {
                                            Text(
                                                text = "SEARCH BOOKS (E.G. RUMI, GHAZALI, AI)...",
                                                fontFamily = FontFamily.Monospace,
                                                fontSize = 11.sp,
                                                color = c.inkMuted
                                            )
                                        }
                                        inner()
                                    }
                                )
                                EInkButton(
                                    text = "SEARCH",
                                    onClick = { onSearchOpds(opdsSearchQuery) },
                                    inverted = true,
                                    compact = true
                                )
                            }
                        }

                        if (opds.isLoading) {
                            Text(
                                text = "LOADING OPDS CATALOG...",
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                color = c.ink,
                                modifier = Modifier.padding(16.dp)
                            )
                        } else if (opds.error.isNotBlank()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(1.5.dp, c.borderStrong)
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "CATALOG ERROR: ${opds.error}",
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 11.sp,
                                    color = c.ink
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    EInkButton(
                                        text = "RETRY",
                                        onClick = { onOpenOpdsCatalog(opds.activeCatalog) },
                                        inverted = true,
                                        compact = true
                                    )
                                    EInkButton(
                                        text = "OPEN WEBSITE",
                                        onClick = { onOpenUrlInBrowser(opds.activeCatalog.website) },
                                        compact = true
                                    )
                                }
                            }
                        } else {
                            val entries = opds.currentPage?.entries.orEmpty()
                            val slice = entries.slicePage(currentPage, pageSize)
                            if (slice.isEmpty()) {
                                EmptyVaultBox("NO ENTRIES", "This catalog page returned zero entries.")
                            } else {
                                slice.forEach { entry ->
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .border(1.5.dp, c.borderStrong)
                                            .background(c.paper)
                                            .clickable(enabled = entry.navigationUrl.isNotBlank()) {
                                                onNavigateOpdsUrl(entry.navigationUrl)
                                            }
                                            .padding(11.dp),
                                        verticalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Text(
                                            text = entry.title,
                                            fontFamily = FontFamily.Serif,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 16.sp,
                                            color = c.ink
                                        )
                                        if (entry.authors.isNotBlank()) {
                                            Text(
                                                text = entry.authors.uppercase(),
                                                fontFamily = FontFamily.Monospace,
                                                fontSize = 10.sp,
                                                color = c.inkMuted
                                            )
                                        }
                                        if (entry.summary.isNotBlank()) {
                                            Text(
                                                text = entry.summary,
                                                fontFamily = FontFamily.SansSerif,
                                                fontSize = 13.sp,
                                                color = c.inkSecondary,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            if (entry.acquisitionLinks.isNotEmpty()) {
                                                entry.acquisitionLinks.take(3).forEach { acq ->
                                                    EInkButton(
                                                        text = "↓ ${acq.label}",
                                                        onClick = { onDownloadOpdsBook(entry.title, acq) },
                                                        inverted = true,
                                                        compact = true
                                                    )
                                                }
                                            }
                                            if (entry.navigationUrl.isNotBlank()) {
                                                EInkButton(
                                                    text = "OPEN ▸",
                                                    onClick = { onNavigateOpdsUrl(entry.navigationUrl) },
                                                    inverted = entry.acquisitionLinks.isEmpty(),
                                                    compact = true
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            val nextCatalogUrl = opds.currentPage?.nextUrl
                            if (!nextCatalogUrl.isNullOrBlank()) {
                                EInkButton(
                                    text = "LOAD NEXT REMOTE CATALOG PAGE ▸",
                                    onClick = { onNavigateOpdsUrl(nextCatalogUrl) },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                }

                VaultSubTab.PORTALS -> {
                    // Search + pillar filter for the 69 curated reference websites
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.5.dp, c.borderStrong)
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        BasicTextField(
                            value = portalQuery,
                            onValueChange = {
                                portalQuery = it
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
                                if (portalQuery.isEmpty()) {
                                    Text(
                                        text = "FILTER 69 PORTALS (AZURE, QURAN, GHAZALI, OPENITI)...",
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 11.sp,
                                        color = c.inkMuted
                                    )
                                }
                                inner()
                            }
                        )
                        if (portalQuery.isNotEmpty()) {
                            EInkButton(text = "✕", onClick = { portalQuery = "" }, compact = true)
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        EInkChip(
                            text = "ALL (${state.webPortals.size})",
                            selected = portalPillar == null,
                            onClick = {
                                portalPillar = null
                                currentPage = 0
                            }
                        )
                        listOf(
                            DomainPillar.MS_AZURE,
                            DomainPillar.AI_RESEARCH,
                            DomainPillar.ISLAM,
                            DomainPillar.SUFISM,
                            DomainPillar.ARCHITECTURE
                        ).forEach { p ->
                            EInkChip(
                                text = p.shortTag,
                                selected = portalPillar == p,
                                onClick = {
                                    portalPillar = if (portalPillar == p) null else p
                                    currentPage = 0
                                }
                            )
                        }
                    }

                    val slice = filteredPortals.slicePage(currentPage, pageSize)
                    slice.forEach { portal ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.5.dp, c.borderStrong)
                                .background(c.paper)
                                .padding(11.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = portal.name,
                                    fontFamily = FontFamily.Serif,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 16.sp,
                                    color = c.ink,
                                    modifier = Modifier.weight(1f)
                                )
                                EInkTag(text = portal.domain.shortTag, inverted = true)
                            }
                            Text(
                                text = portal.notes,
                                fontFamily = FontFamily.SansSerif,
                                fontSize = 13.sp,
                                color = c.inkSecondary
                            )
                            Text(
                                text = portal.url,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 10.sp,
                                color = c.inkMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                EInkButton(
                                    text = "READER VIEW ▸",
                                    onClick = { onOpenPortalReader(portal) },
                                    inverted = true,
                                    compact = true
                                )
                                EInkButton(
                                    text = "OPEN BROWSER ↗",
                                    onClick = { onOpenUrlInBrowser(portal.url) },
                                    compact = true
                                )
                            }
                        }
                    }
                }
            }
        }

        EInkPaginationBar(
            currentPage = currentPage,
            totalPages = totalPages,
            onPrev = { if (currentPage > 0) currentPage-- },
            onNext = { if (currentPage < totalPages - 1) currentPage++ }
        )
    }
}

@Composable
private fun EmptyVaultBox(title: String, subtitle: String) {
    val c = LocalEInkColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .border(1.5.dp, c.borderStrong)
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = title,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            fontSize = 13.sp,
            color = c.ink
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = subtitle,
            fontFamily = FontFamily.Serif,
            fontSize = 14.sp,
            color = c.inkSecondary
        )
    }
}

@Composable
private fun AddOpdsForm(
    onTextInputFocus: (Boolean) -> Unit,
    onAdd: (String, String, String, String, String) -> Unit
) {
    val c = LocalEInkColors.current
    var name by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    var protocol by remember { mutableStateOf("OPDS1") }
    var user by remember { mutableStateOf("") }
    var pass by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(c.surfaceAlt)
            .border(1.5.dp, c.borderStrong)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = "ADD CUSTOM OPDS SERVER (CALIBRE / KAVITA / PATRON)",
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            fontSize = 11.sp,
            color = c.ink
        )
        EInkInputRow("NAME", name, { name = it }, "e.g. Home Calibre", onTextInputFocus)
        EInkInputRow("OPDS URL", url, { url = it }, "https://... or http://192.168.1.x:8080/opds", onTextInputFocus)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            EInkChip("OPDS 1.0 XML", protocol == "OPDS1", { protocol = "OPDS1" }, Modifier.weight(1f))
            EInkChip("OPDS 2.0 JSON", protocol == "OPDS2", { protocol = "OPDS2" }, Modifier.weight(1f))
        }
        EInkInputRow("USER (OPTIONAL)", user, { user = it }, "Email or username", onTextInputFocus)
        EInkInputRow("PASS (OPTIONAL)", pass, { pass = it }, "Password (blank for Standard Ebooks)", onTextInputFocus)
        EInkButton(
            text = "SAVE OPDS CATALOG",
            onClick = { if (url.isNotBlank()) onAdd(name, url, protocol, user, pass) },
            inverted = true,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun OpdsCredentialsBox(
    catalog: OpdsCatalog,
    onTextInputFocus: (Boolean) -> Unit,
    onSave: (String, String) -> Unit,
    onCancel: () -> Unit
) {
    val c = LocalEInkColors.current
    var user by remember(catalog.id) { mutableStateOf(catalog.username) }
    var pass by remember(catalog.id) { mutableStateOf(catalog.password) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(c.surfaceAlt)
            .border(1.5.dp, c.borderStrong)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = "AUTH CREDENTIALS // ${catalog.name.uppercase()}",
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            fontSize = 11.sp,
            color = c.ink
        )
        EInkInputRow("USERNAME / EMAIL", user, { user = it }, "Patron email or Calibre user", onTextInputFocus)
        EInkInputRow("PASSWORD", pass, { pass = it }, "Leave blank if token/email-only", onTextInputFocus)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            EInkButton("SAVE", { onSave(user, pass) }, inverted = true, compact = true, modifier = Modifier.weight(1f))
            EInkButton("CANCEL", onCancel, compact = true, modifier = Modifier.weight(1f))
        }
    }
}

private fun <T> List<T>.slicePage(page: Int, size: Int): List<T> {
    if (isEmpty()) return emptyList()
    val from = (page * size).coerceAtMost(this.size)
    val to = (from + size).coerceAtMost(this.size)
    return subList(from, to)
}
