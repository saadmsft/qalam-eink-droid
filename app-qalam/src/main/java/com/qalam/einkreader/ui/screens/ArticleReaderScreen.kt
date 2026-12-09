package com.qalam.einkreader.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qalam.einkreader.domain.DateFormatter
import com.qalam.einkreader.domain.ExecutiveSummaryEngine
import com.qalam.einkreader.model.Article
import com.qalam.einkreader.model.ReaderFontFamily
import com.qalam.einkreader.model.ReaderSettings
import com.qalam.core.eink.hardware.HardwarePageAction
import com.qalam.core.eink.reader.EInkPaginator
import com.qalam.core.eink.theme.AmiriFontFamily
import com.qalam.core.eink.components.EInkButton
import com.qalam.core.eink.components.EInkChip
import com.qalam.core.eink.components.EInkDivider
import com.qalam.core.eink.components.EInkTag
import com.qalam.core.eink.components.HudBracketCard
import com.qalam.core.eink.components.SegmentedProgressBar
import com.qalam.core.eink.theme.LocalEInkColors
import kotlinx.coroutines.flow.SharedFlow

/**
 * True E-Ink Monograph Reader built for Boox Go 7:
 * - Page 0: Title Cover + Offline Executive Brief (3 key points + concepts + margin note)
 * - Pages 1..N: Exact screen-fitted paginated text computed via Compose TextMeasurer
 *   (zero clipped lines, zero kinetic scrolling, instant Boox hardware button & tap-zone page turns)
 */
@Composable
fun ArticleReaderScreen(
    article: Article,
    settings: ReaderSettings,
    isFetchingFull: Boolean,
    fetchError: String,
    isPartOfDailyBrief: Boolean,
    byoAiConfigured: Boolean,
    aiDigestText: String,
    isGeneratingAiDigest: Boolean,
    hardwareEvents: SharedFlow<HardwarePageAction>,
    onBack: () -> Unit,
    onFetchFull: () -> Unit,
    onGenerateAiDigest: () -> Unit,
    onExportToVault: () -> Unit,
    onToggleSave: () -> Unit,
    onCompleteAndNext: () -> Unit,
    onMarkRead: () -> Unit,
    onProgressChanged: (Float) -> Unit,
    onSaveNote: (String) -> Unit,
    onUpdateSettings: ((ReaderSettings) -> ReaderSettings) -> Unit,
    onOpenInBrowser: (String) -> Unit,
    onShareArticle: (Article) -> Unit,
    onCleanInk: () -> Unit,
    onTextInputFocus: (Boolean) -> Unit
) {
    val c = LocalEInkColors.current
    val density = LocalDensity.current
    val textMeasurer = rememberTextMeasurer()

    var showChrome by remember { mutableStateOf(true) }
    var showTypographyPanel by remember { mutableStateOf(false) }
    var showNoteEditor by remember { mutableStateOf(false) }
    var noteDraft by remember(article.id, article.marginNote) { mutableStateOf(article.marginNote) }
    var pageTurnCounter by remember(article.id) { mutableIntStateOf(0) }

    DisposableEffect(showNoteEditor) {
        onTextInputFocus(showNoteEditor)
        onDispose { onTextInputFocus(false) }
    }

    val bodyText = remember(article.id, article.fullText, article.contentText, article.summary) {
        article.bestBodyText.ifBlank { "No article body was provided in the feed. Tap [FULL TEXT] above to fetch the clean webpage." }
    }

    val executiveSummary = remember(article.id, bodyText) {
        ExecutiveSummaryEngine.analyze(article.title, bodyText)
    }

    val composeFontFamily = when (settings.fontFamily) {
        ReaderFontFamily.SERIF -> FontFamily.Serif
        ReaderFontFamily.SANS -> FontFamily.SansSerif
        ReaderFontFamily.MONO -> FontFamily.Monospace
        ReaderFontFamily.AMIRI -> AmiriFontFamily
    }

    val baseTextStyle = remember(settings.fontFamily, settings.fontSizeSp, settings.lineSpacing, c.ink) {
        TextStyle(
            fontFamily = composeFontFamily,
            fontSize = settings.fontSizeSp.sp,
            lineHeight = (settings.fontSizeSp * settings.lineSpacing).sp,
            color = c.ink,
            textDirection = TextDirection.Content
        )
    }

    val formattedAnnotated = remember(bodyText, settings.fontSizeSp, c.ink, c.inkSecondary) {
        EInkPaginator.buildFormattedBookBody(bodyText, settings.fontSizeSp, c.ink, c.inkSecondary, useAmiriForArabic = true)
    }

    // Track current page index: 0 = Cover & Executive Brief (when enabled), 1..K = text pages
    val hasCoverPage = settings.showExecutiveDigest
    var currentPageIndex by remember(article.id, hasCoverPage) {
        mutableIntStateOf(0)
    }
    var knownTotalPages by remember(article.id, hasCoverPage) {
        mutableIntStateOf(1)
    }
    var restoredProgressForId by remember(article.id) { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(c.paper)
    ) {
        // ---- TOP READER HUD BAR ----
        if (showChrome) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(c.paper)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    EInkButton(text = "◂ BACK", onClick = onBack, compact = true)
                    EInkTag(text = article.domain.shortTag, inverted = true)
                    Text(
                        text = article.feedName.uppercase(),
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        color = c.ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    EInkButton(
                        text = if (isFetchingFull) "..." else "FULL",
                        onClick = onFetchFull,
                        enabled = !isFetchingFull && article.link.startsWith("http"),
                        compact = true
                    )
                    EInkButton(
                        text = if (article.isSaved) "★" else "☆",
                        onClick = onToggleSave,
                        inverted = article.isSaved,
                        compact = true
                    )
                    EInkButton(
                        text = "Aa",
                        onClick = {
                            showTypographyPanel = !showTypographyPanel
                            showNoteEditor = false
                        },
                        inverted = showTypographyPanel,
                        compact = true
                    )
                    EInkButton(
                        text = "✎",
                        onClick = {
                            showNoteEditor = !showNoteEditor
                            showTypographyPanel = false
                        },
                        inverted = showNoteEditor || article.marginNote.isNotBlank(),
                        compact = true
                    )
                    EInkButton(text = "◈", onClick = onCleanInk, compact = true)
                }
            }
            EInkDivider(thickness = 1.5.dp)

            if (fetchError.isNotBlank()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(c.surfaceAlt)
                        .padding(horizontal = 12.dp, vertical = 5.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = fetchError,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp,
                        color = c.ink,
                        modifier = Modifier.weight(1f)
                    )
                    if (article.link.startsWith("http")) {
                        EInkButton(
                            text = "BROWSER",
                            onClick = { onOpenInBrowser(article.link) },
                            compact = true
                        )
                    }
                }
                EInkDivider(thickness = 1.dp)
            }
        }

        // ---- INLINE TYPOGRAPHY DRAWER ----
        if (showTypographyPanel) {
            TypographyControlBar(
                settings = settings,
                onUpdate = onUpdateSettings,
                onOpenBrowser = { if (article.link.startsWith("http")) onOpenInBrowser(article.link) },
                onShare = { onShareArticle(article) },
                onClose = { showTypographyPanel = false }
            )
            EInkDivider(thickness = 1.5.dp)
        }

        // ---- INLINE MARGIN NOTE EDITOR ----
        if (showNoteEditor) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(c.surfaceAlt)
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "MARGIN NOTE // ARCHITECTURAL OR SPIRITUAL REFLECTION",
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp,
                    color = c.ink
                )
                BasicTextField(
                    value = noteDraft,
                    onValueChange = { noteDraft = it },
                    cursorBrush = SolidColor(c.ink),
                    textStyle = TextStyle(
                        fontFamily = FontFamily.Serif,
                        fontSize = 15.sp,
                        lineHeight = 22.sp,
                        color = c.ink
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(92.dp)
                        .background(c.paper)
                        .border(1.5.dp, c.borderStrong)
                        .padding(10.dp),
                    decorationBox = { inner ->
                        if (noteDraft.isEmpty()) {
                            Text(
                                text = "Write a takeaway, architectural pattern, or reflection...",
                                fontFamily = FontFamily.Serif,
                                fontStyle = FontStyle.Italic,
                                fontSize = 14.sp,
                                color = c.inkMuted
                            )
                        }
                        inner()
                    }
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    EInkButton(
                        text = "SAVE NOTE",
                        onClick = {
                            onSaveNote(noteDraft)
                            showNoteEditor = false
                        },
                        inverted = true,
                        compact = true,
                        modifier = Modifier.weight(1f)
                    )
                    EInkButton(
                        text = "CLOSE",
                        onClick = { showNoteEditor = false },
                        compact = true,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            EInkDivider(thickness = 1.5.dp)
        }

        // ---- MAIN PAGINATED BOOK VIEWPORT ----
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(c.paper)
        ) {
            val horizontalPadPx = with(density) { settings.marginDp.dp.roundToPx() }
            val verticalPadPx = with(density) { 16.dp.roundToPx() }
            val textWidthPx = (constraints.maxWidth - horizontalPadPx * 2).coerceAtLeast(160)
            val textHeightPx = (constraints.maxHeight - verticalPadPx * 2).coerceAtLeast(180)

            // Compute exact non-clipping text pages via TextMeasurer
            val textPages = remember(formattedAnnotated, baseTextStyle, textWidthPx, textHeightPx) {
                EInkPaginator.paginateAnnotatedText(
                    textMeasurer = textMeasurer,
                    text = formattedAnnotated,
                    style = baseTextStyle,
                    maxWidthPx = textWidthPx,
                    maxHeightPx = textHeightPx
                )
            }

            val totalPages = (if (hasCoverPage) 1 else 0) + textPages.size
            knownTotalPages = totalPages.coerceAtLeast(1)
            val clampedPage = currentPageIndex.coerceIn(0, (totalPages - 1).coerceAtLeast(0))
            if (clampedPage != currentPageIndex) currentPageIndex = clampedPage

            // Restore saved reading progress once pages are computed
            LaunchedEffect(article.id, totalPages) {
                if (!restoredProgressForId && totalPages > 1 && article.readProgress in 0.05f..0.95f) {
                    val target = (article.readProgress * (totalPages - 1)).toInt()
                        .coerceIn(0, totalPages - 1)
                    currentPageIndex = target
                }
                restoredProgressForId = true
            }

            // Persist reading progress on page change & auto clean ink every N turns
            LaunchedEffect(clampedPage, totalPages) {
                if (totalPages > 0) {
                    val frac = if (totalPages == 1) 1f else clampedPage.toFloat() / (totalPages - 1).toFloat()
                    onProgressChanged(frac)
                }
            }

            fun turnPage(delta: Int) {
                val target = (currentPageIndex + delta).coerceIn(0, (totalPages - 1).coerceAtLeast(0))
                if (target != currentPageIndex) {
                    currentPageIndex = target
                    pageTurnCounter++
                    if (settings.autoCleanEveryPages > 0 && pageTurnCounter % settings.autoCleanEveryPages == 0) {
                        onCleanInk()
                    }
                }
            }

            // Bind Boox Go 7 physical page-turn hardware buttons directly to book pages!
            LaunchedEffect(hardwareEvents, totalPages) {
                hardwareEvents.collect { action ->
                    if (!showNoteEditor) {
                        when (action) {
                            HardwarePageAction.NEXT -> turnPage(+1)
                            HardwarePageAction.PREV -> turnPage(-1)
                        }
                    }
                }
            }

            // Tap-zone gesture surface: Left 32% = Prev, Right 32% = Next, Center 36% = Toggle HUD
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(settings.enableTapZones, totalPages, showTypographyPanel, showNoteEditor) {
                        detectTapGestures { offset ->
                            if (showNoteEditor) return@detectTapGestures
                            if (showTypographyPanel) {
                                showTypographyPanel = false
                                return@detectTapGestures
                            }
                            if (!settings.enableTapZones) {
                                showChrome = !showChrome
                                return@detectTapGestures
                            }
                            val xRatio = offset.x / size.width.coerceAtLeast(1)
                            when {
                                xRatio < 0.30f -> turnPage(-1)
                                xRatio > 0.70f -> turnPage(+1)
                                else -> showChrome = !showChrome
                            }
                        }
                    }
                    .padding(horizontal = settings.marginDp.dp, vertical = 14.dp)
            ) {
                if (hasCoverPage && clampedPage == 0) {
                    // ---- PAGE 0: MONOGRAPH COVER + EXECUTIVE BRIEF ----
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                EInkTag(text = article.domain.label.uppercase(), inverted = true)
                                if (article.isFullFetched) EInkTag(text = "FULL TEXT")
                            }
                            Text(
                                text = DateFormatter.shortDate(article.publishedAt),
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.sp,
                                color = c.inkMuted
                            )
                        }

                        Text(
                            text = article.title,
                            style = TextStyle(
                                fontFamily = FontFamily.Serif,
                                fontWeight = FontWeight.Bold,
                                fontSize = (settings.fontSizeSp + 6).coerceAtMost(30).sp,
                                lineHeight = ((settings.fontSizeSp + 6).coerceAtMost(30) * 1.25f).sp,
                                color = c.ink,
                                textDirection = TextDirection.Content
                            )
                        )

                        val byline = buildString {
                            append(article.feedName.uppercase())
                            if (article.author.isNotBlank()) append(" · BY ${article.author.uppercase()}")
                            append(" · ${executiveSummary.wordCount} WORDS · ${executiveSummary.readTimeMin} MIN")
                        }
                        Text(
                            text = byline,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            color = c.inkMuted
                        )

                        EInkDivider(thickness = 2.dp)

                        // Executive Digest Box
                        HudBracketCard(
                            label = "EXECUTIVE BRIEF // OFFLINE SYNTHESIS",
                            rightLabel = "${textPages.size} TEXT PAGES"
                        ) {
                            if (executiveSummary.concepts.isNotEmpty()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    executiveSummary.concepts.take(4).forEach { tag ->
                                        EInkTag(text = tag)
                                    }
                                }
                                Spacer(Modifier.height(10.dp))
                            }

                            if (executiveSummary.keyPoints.isEmpty()) {
                                Text(
                                    text = article.summary.ifBlank { "Turn page to begin reading." },
                                    fontFamily = FontFamily.Serif,
                                    fontSize = 15.sp,
                                    lineHeight = 22.sp,
                                    color = c.inkSecondary
                                )
                            } else {
                                executiveSummary.keyPoints.forEachIndexed { idx, pt ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(bottom = 8.dp),
                                        verticalAlignment = Alignment.Top
                                    ) {
                                        Text(
                                            text = "0${idx + 1}▸ ",
                                            fontFamily = FontFamily.Monospace,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 12.sp,
                                            color = c.ink
                                        )
                                        Text(
                                            text = pt,
                                            style = TextStyle(
                                                fontFamily = FontFamily.SansSerif,
                                                fontSize = 14.sp,
                                                lineHeight = 20.sp,
                                                color = c.inkSecondary,
                                                textDirection = TextDirection.Content
                                            )
                                        )
                                    }
                                }
                            }
                        }

                        // Optional BYO Microsoft Foundry / Azure OpenAI synthesis card
                        if (aiDigestText.isNotBlank() || isGeneratingAiDigest) {
                            HudBracketCard(label = "BYO FOUNDRY AI // DEEP BRIEF") {
                                Text(
                                    text = if (isGeneratingAiDigest) "SYNTHESIZING VIA YOUR FOUNDRY ENDPOINT..." else aiDigestText,
                                    style = TextStyle(
                                        fontFamily = FontFamily.SansSerif,
                                        fontSize = 14.sp,
                                        lineHeight = 20.sp,
                                        color = c.ink,
                                        textDirection = TextDirection.Content
                                    )
                                )
                            }
                        }

                        if (article.marginNote.isNotBlank()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(1.5.dp, c.borderStrong)
                                    .background(c.surfaceAlt)
                                    .padding(10.dp)
                            ) {
                                Text(
                                    text = "YOUR MARGIN NOTE",
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 10.sp,
                                    color = c.ink
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = article.marginNote,
                                    fontFamily = FontFamily.Serif,
                                    fontStyle = FontStyle.Italic,
                                    fontSize = 14.sp,
                                    color = c.inkSecondary
                                )
                            }
                        }

                        Spacer(Modifier.height(4.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            EInkButton(
                                text = "BEGIN READING ▸",
                                onClick = { turnPage(+1) },
                                inverted = true,
                                modifier = Modifier.weight(1f)
                            )
                            if (byoAiConfigured) {
                                EInkButton(
                                    text = if (isGeneratingAiDigest) "AI..." else "⚡ AI BRIEF",
                                    onClick = onGenerateAiDigest,
                                    enabled = !isGeneratingAiDigest
                                )
                            }
                            EInkButton(
                                text = "↓ VAULT .MD",
                                onClick = onExportToVault
                            )
                        }
                    }
                } else {
                    // ---- PURE PAGINATED E-INK BOOK PAGE ----
                    val textPageIdx = (clampedPage - if (hasCoverPage) 1 else 0)
                        .coerceIn(0, (textPages.size - 1).coerceAtLeast(0))
                    val pageSlice = textPages.getOrElse(textPageIdx) { AnnotatedString("") }

                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = pageSlice,
                            style = baseTextStyle,
                            modifier = Modifier.fillMaxWidth()
                        )

                        // On the final page, show clean completion action!
                        if (clampedPage == totalPages - 1) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                EInkDivider(thickness = 1.dp, subtle = true)
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    if (isPartOfDailyBrief) {
                                        EInkButton(
                                            text = "✓ COMPLETE & NEXT DAILY READ ▸",
                                            onClick = onCompleteAndNext,
                                            inverted = true,
                                            modifier = Modifier.weight(1f)
                                        )
                                    } else {
                                        EInkButton(
                                            text = "✓ MARK READ & RETURN",
                                            onClick = {
                                                onMarkRead()
                                                onBack()
                                            },
                                            inverted = true,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                    if (article.link.startsWith("http")) {
                                        EInkButton(
                                            text = "SOURCE ↗",
                                            onClick = { onOpenInBrowser(article.link) }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // ---- BOTTOM TELEMETRY FOOTER (always crisp, ultra-compact) ----
        EInkDivider(thickness = 1.dp)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(c.paper)
                .padding(horizontal = 14.dp, vertical = 7.dp)
        ) {
            val safeTotal = knownTotalPages.coerceAtLeast(1)
            val safeIdx = currentPageIndex.coerceIn(0, safeTotal - 1)
            val liveFrac = if (safeTotal <= 1) 1f else (safeIdx + 1).toFloat() / safeTotal.toFloat()
            val pct = (liveFrac * 100).toInt().coerceIn(0, 100)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "◂ PREV PAGE",
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 10.sp,
                    color = if (safeIdx > 0) c.ink else c.inkMuted,
                    modifier = Modifier.clickable(enabled = safeIdx > 0) {
                        currentPageIndex = (safeIdx - 1).coerceAtLeast(0)
                    }
                )
                Text(
                    text = "PG %02d / %02d · %d%% · %dM".format(safeIdx + 1, safeTotal, pct, article.readTimeMin),
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp,
                    color = c.ink,
                    modifier = Modifier.clickable { showChrome = !showChrome }
                )
                Text(
                    text = "NEXT PAGE ▸",
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 10.sp,
                    color = if (safeIdx < safeTotal - 1) c.ink else c.inkMuted,
                    modifier = Modifier.clickable(enabled = safeIdx < safeTotal - 1) {
                        currentPageIndex = (safeIdx + 1).coerceAtMost(safeTotal - 1)
                    }
                )
            }
            Spacer(Modifier.height(4.dp))
            SegmentedProgressBar(
                fraction = liveFrac,
                segments = 24
            )
        }
    }
}

@Composable
private fun TypographyControlBar(
    settings: ReaderSettings,
    onUpdate: ((ReaderSettings) -> ReaderSettings) -> Unit,
    onOpenBrowser: () -> Unit,
    onShare: () -> Unit,
    onClose: () -> Unit
) {
    val c = LocalEInkColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(c.surfaceAlt)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "TYPOGRAPHY & E-INK",
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                fontSize = 11.sp,
                color = c.ink
            )
            EInkButton(text = "✕ DONE", onClick = onClose, compact = true)
        }

        // Font family + Theme
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            for (ff in ReaderFontFamily.entries) {
                EInkChip(
                    text = ff.label,
                    selected = settings.fontFamily == ff,
                    onClick = { onUpdate { it.copy(fontFamily = ff) } },
                    modifier = Modifier.weight(1f)
                )
            }
            EInkChip(
                text = if (settings.darkInk) "OBSIDIAN" else "PAPER",
                selected = settings.darkInk,
                onClick = { onUpdate { it.copy(darkInk = !it.darkInk) } },
                modifier = Modifier.weight(1.2f)
            )
        }

        // Size & Line Spacing & Margins
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            EInkButton(
                text = "A-",
                onClick = { onUpdate { it.copy(fontSizeSp = (it.fontSizeSp - 2).coerceAtLeast(14)) } },
                compact = true
            )
            Text(
                text = "${settings.fontSizeSp}SP",
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                fontSize = 11.sp,
                color = c.ink
            )
            EInkButton(
                text = "A+",
                onClick = { onUpdate { it.copy(fontSizeSp = (it.fontSizeSp + 2).coerceAtMost(28)) } },
                compact = true
            )
            Spacer(Modifier.width(6.dp))
            EInkButton(
                text = "LINE ${"%.2f".format(settings.lineSpacing)}",
                onClick = {
                    val next = when {
                        settings.lineSpacing < 1.4f -> 1.55f
                        settings.lineSpacing < 1.7f -> 1.80f
                        else -> 1.30f
                    }
                    onUpdate { it.copy(lineSpacing = next) }
                },
                compact = true,
                modifier = Modifier.weight(1f)
            )
            EInkButton(
                text = "PAD ${settings.marginDp}",
                onClick = {
                    val next = when (settings.marginDp) {
                        12 -> 20
                        20 -> 30
                        else -> 12
                    }
                    onUpdate { it.copy(marginDp = next) }
                },
                compact = true
            )
        }

        // Utility actions
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            EInkButton(
                text = if (settings.showExecutiveDigest) "BRIEF COVER: ON" else "BRIEF COVER: OFF",
                onClick = { onUpdate { it.copy(showExecutiveDigest = !it.showExecutiveDigest) } },
                compact = true,
                modifier = Modifier.weight(1.3f)
            )
            EInkButton(text = "BROWSER ↗", onClick = onOpenBrowser, compact = true)
            EInkButton(text = "SHARE", onClick = onShare, compact = true)
        }
    }
}

private fun buildFormattedBody(
    rawText: String,
    baseFontSizeSp: Int,
    ink: androidx.compose.ui.graphics.Color,
    inkSecondary: androidx.compose.ui.graphics.Color
): AnnotatedString = buildAnnotatedString {
    val blocks = rawText.split("\n\n")
    blocks.forEachIndexed { idx, rawBlock ->
        val block = rawBlock.trim()
        if (block.isEmpty()) return@forEachIndexed
        if (idx > 0) append("\n\n")

        when {
            block.startsWith("## ") -> {
                val heading = block.removePrefix("## ").trim()
                val start = length
                append(heading)
                addStyle(
                    SpanStyle(
                        fontWeight = FontWeight.Bold,
                        fontSize = (baseFontSizeSp + 3).sp,
                        color = ink
                    ),
                    start,
                    length
                )
            }
            block.startsWith("### ") -> {
                val heading = block.removePrefix("### ").trim()
                val start = length
                append(heading)
                addStyle(
                    SpanStyle(
                        fontWeight = FontWeight.Bold,
                        fontSize = (baseFontSizeSp + 1).sp,
                        color = ink
                    ),
                    start,
                    length
                )
            }
            block.startsWith("> ") -> {
                val quote = "│ " + block.removePrefix("> ").trim()
                val start = length
                append(quote)
                addStyle(
                    SpanStyle(
                        fontStyle = FontStyle.Italic,
                        color = inkSecondary
                    ),
                    start,
                    length
                )
            }
            block.startsWith("```") -> {
                val code = block.removePrefix("```").removeSuffix("```").trim()
                val start = length
                append(code)
                addStyle(
                    SpanStyle(
                        fontFamily = FontFamily.Monospace,
                        fontSize = (baseFontSizeSp - 3).coerceAtLeast(12).sp,
                        color = ink
                    ),
                    start,
                    length
                )
            }
            else -> {
                append(block)
            }
        }
    }
}

/**
 * Splits an AnnotatedString into exact viewport-fitting pages using TextMeasurer so
 * not a single line of text is ever clipped across page boundaries on E-Ink!
 */
private fun paginateAnnotatedText(
    textMeasurer: androidx.compose.ui.text.TextMeasurer,
    text: AnnotatedString,
    style: TextStyle,
    maxWidthPx: Int,
    maxHeightPx: Int
): List<AnnotatedString> {
    if (text.isEmpty()) return listOf(AnnotatedString(""))

    // For extraordinarily long books/articles (>40,000 chars), chunk measurements cleanly
    val pages = mutableListOf<AnnotatedString>()
    val chunkSize = 24_000
    var globalStart = 0

    while (globalStart < text.length) {
        var globalEnd = (globalStart + chunkSize).coerceAtMost(text.length)
        if (globalEnd < text.length) {
            val nlBreak = text.text.lastIndexOf("\n\n", globalEnd)
            if (nlBreak > globalStart + 2000) globalEnd = nlBreak + 2
        }
        val slice = text.subSequence(globalStart, globalEnd)
        val layout = textMeasurer.measure(
            text = slice,
            style = style,
            constraints = Constraints(maxWidth = maxWidthPx)
        )

        val lineCount = layout.lineCount
        if (lineCount == 0) {
            globalStart = globalEnd
            continue
        }

        var lineIdx = 0
        while (lineIdx < lineCount) {
            val pageTop = layout.getLineTop(lineIdx)
            val startChar = layout.getLineStart(lineIdx)
            var lastLine = lineIdx

            while (lastLine + 1 < lineCount) {
                val nextBottom = layout.getLineBottom(lastLine + 1)
                if (nextBottom - pageTop <= maxHeightPx) {
                    lastLine++
                } else {
                    break
                }
            }

            val endChar = layout.getLineEnd(lastLine, visibleEnd = false).coerceIn(startChar, slice.length)
            val pageText = slice.subSequence(startChar, endChar).trimEndNewlines()
            if (pageText.isNotEmpty()) {
                pages.add(pageText)
            }
            lineIdx = lastLine + 1
        }

        globalStart = globalEnd
    }

    return pages.ifEmpty { listOf(text) }
}

private fun AnnotatedString.trimEndNewlines(): AnnotatedString {
    var s = 0
    var e = length
    while (s < e && (this[s] == '\n' || this[s] == '\r')) s++
    while (e > s && (this[e - 1] == '\n' || this[e - 1] == '\r')) e--
    return if (s == 0 && e == length) this else subSequence(s, e)
}
