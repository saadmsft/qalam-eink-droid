package com.qalam.waraq

import android.content.Intent
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qalam.core.eink.ai.ByoAiConfig
import com.qalam.core.eink.components.CleanInkFlashOverlay
import com.qalam.core.eink.components.EInkButton
import com.qalam.core.eink.components.EInkChip
import com.qalam.core.eink.components.EInkDivider
import com.qalam.core.eink.components.EInkInputRow
import com.qalam.core.eink.components.EInkPaginationBar
import com.qalam.core.eink.components.EInkTag
import com.qalam.core.eink.components.EmptyStateBox
import com.qalam.core.eink.components.HudBracketCard
import com.qalam.core.eink.components.SegmentedProgressBar
import com.qalam.core.eink.components.WaraqEmblem
import com.qalam.core.eink.hardware.BooxKeyDispatcher
import com.qalam.core.eink.hardware.HardwarePageAction
import com.qalam.core.eink.reader.EInkPaginator
import com.qalam.core.eink.theme.LocalEInkColors
import com.qalam.core.eink.theme.QalamEInkTheme
import com.qalam.waraq.network.TechnicalDocument
import com.qalam.waraq.ui.DownloadedPdfInfo
import com.qalam.waraq.ui.MermaidDiagramParser
import com.qalam.waraq.ui.MermaidVectorCard
import com.qalam.waraq.ui.WaraqTab
import com.qalam.waraq.ui.WaraqUiState
import com.qalam.waraq.ui.WaraqViewModel
import kotlinx.coroutines.flow.SharedFlow

class MainActivity : ComponentActivity() {

    private val viewModel: WaraqViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val state by viewModel.uiState.collectAsState()

            QalamEInkTheme(darkInk = state.darkInk) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(LocalEInkColors.current.paper)
                        .systemBarsPadding()
                ) {
                    val opened = state.openedDoc
                    if (opened != null) {
                        BackHandler { viewModel.closeDocument() }
                        MonographPaperReader(
                            doc = opened,
                            fontSizeSp = state.fontSizeSp,
                            isReflowing = state.isReflowing,
                            isDownloadingPdf = state.isDownloadingPdf,
                            lastPdf = state.lastDownloadedPdf,
                            byoAiConfigured = state.byoAiConfig.isConfigured,
                            aiCritique = state.aiCritique,
                            isGeneratingAi = state.isGeneratingAi,
                            hardwareEvents = viewModel.hardwareEvents,
                            onBack = { viewModel.closeDocument() },
                            onReflow = { viewModel.reflowOpenedArxivPaper() },
                            onDownloadPdf = { viewModel.downloadPdf(opened) },
                            onOpenPdf = { openPdfInNeoReader(it) },
                            onAiCritique = { viewModel.generateFoundryCritique() },
                            onSaveVault = { note -> viewModel.exportToMarkdownVault(note) },
                            onAdjustFont = { viewModel.adjustFontSize(it) },
                            onCleanInk = { viewModel.triggerCleanInkFlash() },
                            onTextFocus = { viewModel.setTextInputActive(it) }
                        )
                    } else {
                        WaraqHomeShell(
                            state = state,
                            hardwareEvents = viewModel.hardwareEvents,
                            onSelectTab = { viewModel.selectTab(it) },
                            onRefreshHf = { viewModel.loadHuggingFacePapers() },
                            onLoadArxiv = { cat, q -> viewModel.loadArxiv(cat, q) },
                            onOpenDoc = { viewModel.openDocument(it) },
                            onDownloadPdf = { viewModel.downloadPdf(it) },
                            onOpenPdf = { openPdfInNeoReader(it) },
                            onAddSpecUrl = { url, title -> viewModel.loadSpecUrl(url, title, openImmediately = true) },
                            onSaveConfig = { pat, ai -> viewModel.saveConfig(pat, ai) },
                            onToggleDarkInk = { viewModel.toggleDarkInk() },
                            onCleanInk = { viewModel.triggerCleanInkFlash() },
                            onTextFocus = { viewModel.setTextInputActive(it) }
                        )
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

    private fun openPdfInNeoReader(pdf: DownloadedPdfInfo) {
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(pdf.uri, "application/pdf")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(Intent.createChooser(intent, "Open PDF in Boox NeoReader"))
        }.onFailure {
            viewModel.showBanner("SAVED AT ${pdf.displayPath} — OPEN VIA BOOX LIBRARY")
        }
    }
}

@Composable
private fun WaraqHomeShell(
    state: WaraqUiState,
    hardwareEvents: SharedFlow<HardwarePageAction>,
    onSelectTab: (WaraqTab) -> Unit,
    onRefreshHf: () -> Unit,
    onLoadArxiv: (String, String) -> Unit,
    onOpenDoc: (TechnicalDocument) -> Unit,
    onDownloadPdf: (TechnicalDocument) -> Unit,
    onOpenPdf: (DownloadedPdfInfo) -> Unit,
    onAddSpecUrl: (String, String) -> Unit,
    onSaveConfig: (String, ByoAiConfig) -> Unit,
    onToggleDarkInk: () -> Unit,
    onCleanInk: () -> Unit,
    onTextFocus: (Boolean) -> Unit
) {
    val c = LocalEInkColors.current
    var currentPage by remember(state.activeTab) { mutableIntStateOf(0) }
    var arxivQuery by remember { mutableStateOf("") }
    var specUrl by remember { mutableStateOf("") }
    var specTitle by remember { mutableStateOf("") }

    val activeList: List<TechnicalDocument> = when (state.activeTab) {
        WaraqTab.HF_PAPERS -> state.hfPapers
        WaraqTab.ARXIV -> state.arxivPapers
        WaraqTab.SPECS -> state.specs
        WaraqTab.CONFIG -> emptyList()
    }

    val pageSize = 4
    val totalPages = if (state.activeTab == WaraqTab.CONFIG) 1 else ((activeList.size + pageSize - 1) / pageSize).coerceAtLeast(1)
    if (currentPage >= totalPages) currentPage = (totalPages - 1).coerceAtLeast(0)

    LaunchedEffect(hardwareEvents, totalPages, state.activeTab) {
        hardwareEvents.collect { action ->
            if (state.activeTab != WaraqTab.CONFIG) {
                when (action) {
                    HardwarePageAction.NEXT -> if (currentPage < totalPages - 1) currentPage++
                    HardwarePageAction.PREV -> if (currentPage > 0) currentPage--
                }
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize().background(c.paper)) {
        // Masthead
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                WaraqEmblem()
                Spacer(Modifier.width(10.dp))
                Column {
                    Text(
                        text = "WARAQ // PAPERS & SPECS",
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 14.sp,
                        letterSpacing = 1.sp,
                        color = c.ink
                    )
                    Text(
                        text = "HF DAILY PAPERS · ARXIV REFLOW · 1-BIT DIAGRAMS",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 9.5.sp,
                        color = c.inkMuted
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                EInkButton(text = "◈", onClick = onCleanInk, compact = true)
                if (state.activeTab == WaraqTab.HF_PAPERS) {
                    EInkButton(text = "↻", onClick = onRefreshHf, inverted = true, compact = true)
                }
            }
        }
        EInkDivider(thickness = 2.dp)

        if (state.banner.isNotBlank()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(c.invertedBg)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "▸ ${state.banner}",
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 10.sp,
                    color = c.invertedText,
                    modifier = Modifier.weight(1f)
                )
                state.lastDownloadedPdf?.let { pdf ->
                    if (state.banner.startsWith("PDF SAVED")) {
                        EInkButton(text = "OPEN PDF ▸", onClick = { onOpenPdf(pdf) }, compact = true)
                    }
                }
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            when (state.activeTab) {
                WaraqTab.HF_PAPERS -> {
                    if (state.isLoadingList && state.hfPapers.isEmpty()) {
                        Text(
                            text = "FETCHING HUGGING FACE DAILY PAPERS...",
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            color = c.ink
                        )
                    } else if (state.hfPapers.isEmpty()) {
                        EmptyStateBox(
                            title = "NO HUGGING FACE PAPERS LOADED",
                            subtitle = "Ensure Wi-Fi is connected on your Boox Go 7 and tap ↻ to fetch today's trending Hugging Face Daily Papers."
                        )
                    } else {
                        val from = (currentPage * pageSize).coerceAtMost(state.hfPapers.size)
                        val to = (from + pageSize).coerceAtMost(state.hfPapers.size)
                        state.hfPapers.subList(from, to).forEach { paper ->
                            PaperListCard(
                                doc = paper,
                                isDownloadingPdf = state.isDownloadingPdf,
                                onReadReflow = { onOpenDoc(paper) },
                                onDownloadPdf = { onDownloadPdf(paper) }
                            )
                        }
                    }
                }

                WaraqTab.ARXIV -> {
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf("cs.AI", "cs.CL", "cs.LG", "cs.DC", "cs.SE").forEach { cat ->
                            EInkChip(
                                text = cat.uppercase(),
                                selected = state.arxivCategory == cat,
                                onClick = {
                                    currentPage = 0
                                    onLoadArxiv(cat, "")
                                }
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.Bottom
                    ) {
                        EInkInputRow(
                            label = "",
                            value = arxivQuery,
                            onValueChange = { arxivQuery = it },
                            placeholder = "SEARCH ARXIV (E.G. MCP, AGENTS, REASONING)...",
                            onTextInputFocus = onTextFocus,
                            modifier = Modifier.weight(1f)
                        )
                        EInkButton(
                            text = "GO",
                            onClick = {
                                currentPage = 0
                                onLoadArxiv(state.arxivCategory, arxivQuery)
                            },
                            inverted = true,
                            compact = true
                        )
                    }

                    if (state.isLoadingList && state.arxivPapers.isEmpty()) {
                        Text("QUERYING ARXIV...", fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 12.sp, color = c.ink)
                    } else {
                        val from = (currentPage * pageSize).coerceAtMost(state.arxivPapers.size)
                        val to = (from + pageSize).coerceAtMost(state.arxivPapers.size)
                        state.arxivPapers.subList(from, to).forEach { paper ->
                            PaperListCard(
                                doc = paper,
                                isDownloadingPdf = state.isDownloadingPdf,
                                onReadReflow = { onOpenDoc(paper) },
                                onDownloadPdf = { onDownloadPdf(paper) }
                            )
                        }
                    }
                }

                WaraqTab.SPECS -> {
                    HudBracketCard(label = "LOAD ANY GITHUB MARKDOWN / RFC / AZURE DOC") {
                        EInkInputRow("GITHUB / RAW MARKDOWN URL", specUrl, { specUrl = it }, "https://github.com/owner/repo/blob/main/README.md", onTextFocus)
                        Spacer(Modifier.height(6.dp))
                        EInkInputRow("TITLE (OPTIONAL)", specTitle, { specTitle = it }, "Auto-detected from # Heading", onTextFocus)
                        Spacer(Modifier.height(8.dp))
                        EInkButton(
                            text = "FETCH & OPEN SPEC ▸",
                            onClick = {
                                if (specUrl.isNotBlank()) {
                                    onAddSpecUrl(specUrl, specTitle)
                                    specUrl = ""
                                    specTitle = ""
                                }
                            },
                            inverted = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    val from = (currentPage * pageSize).coerceAtMost(state.specs.size)
                    val to = (from + pageSize).coerceAtMost(state.specs.size)
                    state.specs.subList(from, to).forEach { spec ->
                        PaperListCard(
                            doc = spec,
                            isDownloadingPdf = false,
                            onReadReflow = { onOpenDoc(spec) },
                            onDownloadPdf = null
                        )
                    }
                }

                WaraqTab.CONFIG -> {
                    var pat by remember(state.githubPat) { mutableStateOf(state.githubPat) }
                    var aiEn by remember(state.byoAiConfig) { mutableStateOf(state.byoAiConfig.enabled) }
                    var aiEp by remember(state.byoAiConfig) { mutableStateOf(state.byoAiConfig.endpointUrl) }
                    var aiMod by remember(state.byoAiConfig) { mutableStateOf(state.byoAiConfig.modelOrDeployment) }
                    var aiKey by remember(state.byoAiConfig) { mutableStateOf(state.byoAiConfig.apiKey) }

                    HudBracketCard(label = "E-INK DISPLAY") {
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
                    }

                    HudBracketCard(label = "GITHUB PRIVATE REPOS & BYO FOUNDRY AI") {
                        EInkInputRow("GITHUB PAT (OPTIONAL FOR PRIVATE SPECS)", pat, { pat = it }, "github_pat_...", onTextFocus)
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("ENABLE BYO FOUNDRY AI CRITIQUE", fontFamily = FontFamily.Monospace, fontSize = 11.sp, color = c.ink)
                            EInkButton(text = if (aiEn) "ON" else "OFF", onClick = { aiEn = !aiEn }, inverted = aiEn, compact = true)
                        }
                        Spacer(Modifier.height(6.dp))
                        EInkInputRow("FOUNDRY / AZURE AI ENDPOINT", aiEp, { aiEp = it }, "https://<project>.services.ai.azure.com", onTextFocus)
                        Spacer(Modifier.height(6.dp))
                        EInkInputRow("MODEL / DEPLOYMENT", aiMod, { aiMod = it }, "gpt-5 / gpt-4o", onTextFocus)
                        Spacer(Modifier.height(6.dp))
                        EInkInputRow("API KEY (LOCAL ONLY)", aiKey, { aiKey = it }, "Local device only", onTextFocus)
                        Spacer(Modifier.height(8.dp))
                        EInkButton(
                            text = "SAVE CONFIGURATION",
                            onClick = { onSaveConfig(pat, ByoAiConfig(aiEn, aiEp, aiMod, aiKey)) },
                            inverted = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }

        if (state.activeTab != WaraqTab.CONFIG) {
            EInkPaginationBar(
                currentPage = currentPage,
                totalPages = totalPages,
                onPrev = { if (currentPage > 0) currentPage-- },
                onNext = { if (currentPage < totalPages - 1) currentPage++ }
            )
        }

        EInkDivider(thickness = 2.dp)
        Row(modifier = Modifier.fillMaxWidth().background(c.paper)) {
            WaraqTab.entries.forEachIndexed { idx, tab ->
                val sel = state.activeTab == tab
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .background(if (sel) c.invertedBg else c.paper)
                        .then(if (idx > 0) Modifier.border(0.5.dp, c.borderStrong) else Modifier)
                        .clickable { onSelectTab(tab) }
                        .padding(vertical = 11.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "${tab.glyph} ${tab.label}",
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 10.5.sp,
                        color = if (sel) c.invertedText else c.ink
                    )
                }
            }
        }
    }
}

@Composable
private fun PaperListCard(
    doc: TechnicalDocument,
    isDownloadingPdf: Boolean,
    onReadReflow: () -> Unit,
    onDownloadPdf: (() -> Unit)?
) {
    val c = LocalEInkColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .border(1.5.dp, c.borderStrong)
            .clickable(onClick = onReadReflow)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                EInkTag(text = doc.origin.tag, inverted = true)
                if (doc.upvotes > 0) EInkTag(text = "▲ ${doc.upvotes}")
                if (doc.arxivId.isNotBlank()) EInkTag(text = doc.arxivId)
            }
            Text(
                text = doc.publishedLabel,
                fontFamily = FontFamily.Monospace,
                fontSize = 10.sp,
                color = c.inkMuted
            )
        }

        Text(
            text = doc.title,
            fontFamily = FontFamily.Serif,
            fontWeight = FontWeight.Bold,
            fontSize = 16.sp,
            lineHeight = 22.sp,
            color = c.ink,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )

        if (doc.authors.isNotBlank()) {
            Text(
                text = doc.authors.uppercase(),
                fontFamily = FontFamily.Monospace,
                fontSize = 10.sp,
                color = c.inkMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (doc.summary.isNotBlank()) {
            Text(
                text = doc.summary,
                fontFamily = FontFamily.SansSerif,
                fontSize = 13.sp,
                lineHeight = 18.sp,
                color = c.inkSecondary,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            EInkButton(
                text = "READ REFLOW ▸",
                onClick = onReadReflow,
                inverted = true,
                compact = true
            )
            if (onDownloadPdf != null && doc.pdfUrl.isNotBlank()) {
                EInkButton(
                    text = if (isDownloadingPdf) "PDF..." else "↓ DOWNLOAD PDF",
                    onClick = onDownloadPdf,
                    enabled = !isDownloadingPdf,
                    compact = true
                )
            }
        }
    }
}

@Composable
private fun MonographPaperReader(
    doc: TechnicalDocument,
    fontSizeSp: Int,
    isReflowing: Boolean,
    isDownloadingPdf: Boolean,
    lastPdf: DownloadedPdfInfo?,
    byoAiConfigured: Boolean,
    aiCritique: String,
    isGeneratingAi: Boolean,
    hardwareEvents: SharedFlow<HardwarePageAction>,
    onBack: () -> Unit,
    onReflow: () -> Unit,
    onDownloadPdf: () -> Unit,
    onOpenPdf: (DownloadedPdfInfo) -> Unit,
    onAiCritique: () -> Unit,
    onSaveVault: (String) -> Unit,
    onAdjustFont: (Int) -> Unit,
    onCleanInk: () -> Unit,
    onTextFocus: (Boolean) -> Unit
) {
    val c = LocalEInkColors.current
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()

    val mermaidBlocks = remember(doc.bodyMarkdown) { MermaidDiagramParser.extractMermaidBlocks(doc.bodyMarkdown) }
    val proseText = remember(doc.bodyMarkdown, doc.summary) {
        val raw = doc.bodyMarkdown.ifBlank { doc.summary }
        MermaidDiagramParser.stripMermaidBlocks(raw)
    }

    var viewMode by remember(doc.id) { mutableStateOf("READ") } // READ | DIAGRAMS | NOTE
    var currentPage by remember(doc.id) { mutableIntStateOf(0) }
    var knownTotalPages by remember(doc.id) { mutableIntStateOf(1) }
    var noteDraft by remember(doc.id) { mutableStateOf("") }

    val style = remember(fontSizeSp, c.ink) {
        TextStyle(
            fontFamily = FontFamily.Serif,
            fontSize = fontSizeSp.sp,
            lineHeight = (fontSizeSp * 1.5f).sp,
            color = c.ink
        )
    }
    val annotated = remember(proseText, fontSizeSp, c.ink, c.inkSecondary) {
        EInkPaginator.buildFormattedBookBody(proseText, fontSizeSp, c.ink, c.inkSecondary)
    }

    Column(modifier = Modifier.fillMaxSize().background(c.paper)) {
        // Top HUD
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                EInkButton(text = "◂ BACK", onClick = onBack, compact = true)
                EInkTag(text = doc.origin.tag, inverted = true)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                EInkButton(text = "A-", onClick = { onAdjustFont(-2) }, compact = true)
                EInkButton(text = "A+", onClick = { onAdjustFont(+2) }, compact = true)
                if (mermaidBlocks.isNotEmpty()) {
                    EInkButton(
                        text = if (viewMode == "DIAGRAMS") "TEXT" else "DIAGRAMS (${mermaidBlocks.size})",
                        onClick = { viewMode = if (viewMode == "DIAGRAMS") "READ" else "DIAGRAMS" },
                        inverted = viewMode == "DIAGRAMS",
                        compact = true
                    )
                }
                EInkButton(
                    text = "✎",
                    onClick = {
                        viewMode = if (viewMode == "NOTE") "READ" else "NOTE"
                        onTextFocus(viewMode == "NOTE")
                    },
                    inverted = viewMode == "NOTE",
                    compact = true
                )
                EInkButton(text = "◈", onClick = onCleanInk, compact = true)
            }
        }
        EInkDivider(thickness = 1.5.dp)

        when (viewMode) {
            "DIAGRAMS" -> {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "1-BIT E-INK ARCHITECTURE DIAGRAMS (${mermaidBlocks.size})",
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        color = c.ink
                    )
                    mermaidBlocks.forEachIndexed { idx, src ->
                        MermaidVectorCard(index = idx, mermaidSource = src)
                    }
                }
            }

            "NOTE" -> {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "ARCHITECT REVIEW NOTE // EXPORT TO QALAMVAULT/PAPERS",
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        color = c.ink
                    )
                    BasicTextField(
                        value = noteDraft,
                        onValueChange = { noteDraft = it },
                        cursorBrush = SolidColor(c.ink),
                        textStyle = TextStyle(fontFamily = FontFamily.Serif, fontSize = 15.sp, lineHeight = 22.sp, color = c.ink),
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .border(1.5.dp, c.borderStrong)
                            .padding(10.dp)
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        EInkButton(
                            text = "↓ SAVE TO QALAMVAULT .MD",
                            onClick = {
                                onSaveVault(noteDraft)
                                viewMode = "READ"
                                onTextFocus(false)
                            },
                            inverted = true,
                            modifier = Modifier.weight(1f)
                        )
                        EInkButton(
                            text = "BACK TO PAPER",
                            onClick = {
                                viewMode = "READ"
                                onTextFocus(false)
                            }
                        )
                    }
                }
            }

            else -> {
                BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    val hPad = with(density) { 18.dp.roundToPx() }
                    val vPad = with(density) { 14.dp.roundToPx() }
                    val maxW = (constraints.maxWidth - hPad * 2).coerceAtLeast(160)
                    val maxH = (constraints.maxHeight - vPad * 2).coerceAtLeast(180)

                    val pages = remember(annotated, style, maxW, maxH) {
                        EInkPaginator.paginateAnnotatedText(measurer, annotated, style, maxW, maxH)
                    }
                    val total = 1 + pages.size // Page 0 = Architect Review Cover
                    knownTotalPages = total
                    val safePage = currentPage.coerceIn(0, total - 1)
                    if (safePage != currentPage) currentPage = safePage

                    LaunchedEffect(hardwareEvents, total) {
                        hardwareEvents.collect { action ->
                            when (action) {
                                HardwarePageAction.NEXT -> if (currentPage < total - 1) currentPage++
                                HardwarePageAction.PREV -> if (currentPage > 0) currentPage--
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(total) {
                                detectTapGestures { pos ->
                                    val r = pos.x / size.width.coerceAtLeast(1)
                                    when {
                                        r < 0.30f -> if (currentPage > 0) currentPage--
                                        r > 0.70f -> if (currentPage < total - 1) currentPage++
                                    }
                                }
                            }
                            .padding(horizontal = 18.dp, vertical = 14.dp)
                    ) {
                        if (safePage == 0) {
                            Column(
                                modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    if (doc.arxivId.isNotBlank()) EInkTag(text = "ARXIV ${doc.arxivId}", inverted = true)
                                    if (doc.upvotes > 0) EInkTag(text = "HF ▲ ${doc.upvotes}")
                                    if (mermaidBlocks.isNotEmpty()) EInkTag(text = "${mermaidBlocks.size} VECTOR DIAGRAMS")
                                }
                                Text(
                                    text = doc.title,
                                    fontFamily = FontFamily.Serif,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 22.sp,
                                    lineHeight = 29.sp,
                                    color = c.ink
                                )
                                Text(
                                    text = "${doc.authors.uppercase()} · ${doc.publishedLabel}",
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 10.sp,
                                    color = c.inkMuted
                                )
                                EInkDivider(thickness = 2.dp)

                                HudBracketCard(
                                    label = "ARCHITECT REVIEW COVER",
                                    rightLabel = if (isReflowing) "REFLOWING..." else "${pages.size} REFLOW PAGES"
                                ) {
                                    Text(
                                        text = doc.summary.ifBlank { "Turn page to read the full reflowed specification." },
                                        fontFamily = FontFamily.SansSerif,
                                        fontSize = 14.sp,
                                        lineHeight = 20.sp,
                                        color = c.inkSecondary
                                    )
                                }

                                if (mermaidBlocks.isNotEmpty()) {
                                    MermaidVectorCard(index = 0, mermaidSource = mermaidBlocks.first())
                                }

                                if (aiCritique.isNotBlank() || isGeneratingAi) {
                                    HudBracketCard(label = "BYO FOUNDRY AI // ARCHITECT CRITIQUE") {
                                        Text(
                                            text = if (isGeneratingAi) "GENERATING ARCHITECTURAL CRITIQUE..." else aiCritique,
                                            fontFamily = FontFamily.SansSerif,
                                            fontSize = 13.sp,
                                            lineHeight = 19.sp,
                                            color = c.ink
                                        )
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    EInkButton(
                                        text = "BEGIN REFLOW ▸",
                                        onClick = { if (total > 1) currentPage = 1 },
                                        inverted = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (doc.pdfUrl.isNotBlank()) {
                                        EInkButton(
                                            text = if (isDownloadingPdf) "PDF..." else "↓ PDF",
                                            onClick = onDownloadPdf,
                                            enabled = !isDownloadingPdf
                                        )
                                    }
                                    if (doc.arxivId.isNotBlank() && !doc.isReflowed) {
                                        EInkButton(text = "↻ HTML", onClick = onReflow, enabled = !isReflowing)
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    if (byoAiConfigured) {
                                        EInkButton(
                                            text = if (isGeneratingAi) "AI..." else "⚡ FOUNDRY CRITIQUE",
                                            onClick = onAiCritique,
                                            enabled = !isGeneratingAi,
                                            compact = true,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                    if (lastPdf != null && lastPdf.title == doc.title) {
                                        EInkButton(
                                            text = "OPEN IN NEOREADER ▸",
                                            onClick = { onOpenPdf(lastPdf) },
                                            inverted = true,
                                            compact = true,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                            }
                        } else {
                            val slice = pages.getOrElse(safePage - 1) { AnnotatedString("") }
                            Text(text = slice, style = style, modifier = Modifier.fillMaxWidth())
                        }
                    }
                }
            }
        }

        // Bottom Reader Telemetry
        if (viewMode == "READ") {
            val safeTotal = knownTotalPages.coerceAtLeast(1)
            val safeIdx = currentPage.coerceIn(0, safeTotal - 1)
            val frac = (safeIdx + 1).toFloat() / safeTotal.toFloat()
            EInkDivider(thickness = 1.dp)
            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 7.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "◂ PREV",
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.sp,
                        color = if (safeIdx > 0) c.ink else c.inkMuted,
                        modifier = Modifier.clickable(enabled = safeIdx > 0) { currentPage-- }
                    )
                    Text(
                        text = "PG %02d / %02d · BOOX KEYS".format(safeIdx + 1, safeTotal),
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.5.sp,
                        color = c.ink
                    )
                    Text(
                        text = "NEXT ▸",
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.sp,
                        color = if (safeIdx < safeTotal - 1) c.ink else c.inkMuted,
                        modifier = Modifier.clickable(enabled = safeIdx < safeTotal - 1) { currentPage++ }
                    )
                }
                Spacer(Modifier.height(4.dp))
                SegmentedProgressBar(fraction = frac, segments = 22)
            }
        }
    }
}
