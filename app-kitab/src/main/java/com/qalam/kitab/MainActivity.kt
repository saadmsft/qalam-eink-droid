package com.qalam.kitab

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.Image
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qalam.core.eink.components.CleanInkFlashOverlay
import com.qalam.core.eink.components.EInkButton
import com.qalam.core.eink.components.EInkDivider
import com.qalam.core.eink.components.EInkPaginationBar
import com.qalam.core.eink.components.EInkTag
import com.qalam.core.eink.components.EmptyStateBox
import com.qalam.core.eink.components.KitabEmblem
import com.qalam.core.eink.components.SegmentedProgressBar
import com.qalam.core.eink.hardware.BooxKeyDispatcher
import com.qalam.core.eink.hardware.HardwarePageAction
import com.qalam.core.eink.reader.EInkPaginator
import com.qalam.core.eink.theme.AmiriFontFamily
import com.qalam.core.eink.theme.LocalEInkColors
import com.qalam.core.eink.theme.QalamEInkTheme
import com.qalam.kitab.data.LibraryBook
import com.qalam.kitab.parser.ParsedBook
import com.qalam.kitab.ui.KitabFont
import com.qalam.kitab.ui.KitabPaperMode
import com.qalam.kitab.ui.KitabUiState
import com.qalam.kitab.ui.KitabViewModel
import kotlinx.coroutines.flow.SharedFlow

class MainActivity : ComponentActivity() {

    private val viewModel: KitabViewModel by viewModels()

    private val bookPicker = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) viewModel.importFromUri(uri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handleViewIntent(intent)

        setContent {
            val state by viewModel.uiState.collectAsState()

            QalamEInkTheme(
                darkInk = state.paperMode == KitabPaperMode.OBSIDIAN,
                warmAmber = state.paperMode == KitabPaperMode.WARM
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(LocalEInkColors.current.paper)
                        .systemBarsPadding()
                ) {
                    val book = state.openedBook
                    val parsed = state.parsedBook
                    if (book != null && parsed != null) {
                        BackHandler { viewModel.closeBook() }
                        if (parsed.isPdf) {
                            PdfReaderScreen(
                                book = book,
                                state = state,
                                hardwareEvents = viewModel.hardwareEvents,
                                onBack = { viewModel.closeBook() },
                                onTurnPage = { viewModel.turnPdfPage(it) },
                                onCycleCrop = { viewModel.cyclePdfCrop() },
                                onCyclePaper = { viewModel.cyclePaperMode() },
                                onSaveNote = { viewModel.saveBookNote(it) },
                                onCleanInk = { viewModel.triggerCleanInkFlash() },
                                onTextFocus = { viewModel.setTextInputActive(it) }
                            )
                        } else {
                            TextBookReaderScreen(
                                book = book,
                                parsed = parsed,
                                state = state,
                                hardwareEvents = viewModel.hardwareEvents,
                                onBack = { viewModel.closeBook() },
                                onSaveProgress = { ch, pg, f -> viewModel.saveTextProgress(ch, pg, f) },
                                onSaveNote = { viewModel.saveBookNote(it) },
                                onCyclePaper = { viewModel.cyclePaperMode() },
                                onCycleFont = { viewModel.cycleFont() },
                                onAdjustSize = { viewModel.adjustFontSize(it) },
                                onCleanInk = { viewModel.triggerCleanInkFlash() },
                                onTextFocus = { viewModel.setTextInputActive(it) }
                            )
                        }
                    } else {
                        KitabShelfScreen(
                            state = state,
                            hardwareEvents = viewModel.hardwareEvents,
                            onImportBook = { bookPicker.launch(arrayOf("*/*")) },
                            onOpenBook = { viewModel.openBook(it) },
                            onDeleteBook = { viewModel.deleteBook(it) },
                            onCyclePaper = { viewModel.cyclePaperMode() },
                            onCleanInk = { viewModel.triggerCleanInkFlash() }
                        )
                    }

                    CleanInkFlashOverlay(phase = state.cleanInkPhase)
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleViewIntent(intent)
    }

    private fun handleViewIntent(intent: Intent?) {
        if (intent?.action == Intent.ACTION_VIEW) {
            intent.data?.let { uri -> viewModel.importFromUri(uri) }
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
private fun KitabShelfScreen(
    state: KitabUiState,
    hardwareEvents: SharedFlow<HardwarePageAction>,
    onImportBook: () -> Unit,
    onOpenBook: (LibraryBook) -> Unit,
    onDeleteBook: (LibraryBook) -> Unit,
    onCyclePaper: () -> Unit,
    onCleanInk: () -> Unit
) {
    val c = LocalEInkColors.current
    var currentPage by remember { mutableIntStateOf(0) }
    val pageSize = 5
    val totalPages = ((state.books.size + pageSize - 1) / pageSize).coerceAtLeast(1)
    if (currentPage >= totalPages) currentPage = (totalPages - 1).coerceAtLeast(0)

    LaunchedEffect(hardwareEvents, totalPages) {
        hardwareEvents.collect { action ->
            when (action) {
                HardwarePageAction.NEXT -> if (currentPage < totalPages - 1) currentPage++
                HardwarePageAction.PREV -> if (currentPage > 0) currentPage--
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize().background(c.paper)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                KitabEmblem()
                Spacer(Modifier.width(10.dp))
                Column {
                    Text(
                        text = "KITAB // E-BOOK READER",
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 14.sp,
                        letterSpacing = 1.sp,
                        color = c.ink
                    )
                    Text(
                        text = "EPUB · PDF · MOBI · AZW · FB2 · MD · TXT",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 9.5.sp,
                        color = c.inkMuted
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                EInkButton(text = state.paperMode.label, onClick = onCyclePaper, compact = true)
                EInkButton(text = "◈", onClick = onCleanInk, compact = true)
                EInkButton(text = "+ BOOK", onClick = onImportBook, inverted = true, compact = true)
            }
        }
        EInkDivider(thickness = 2.dp)

        if (state.banner.isNotBlank()) {
            Row(modifier = Modifier.fillMaxWidth().background(c.invertedBg).padding(horizontal = 12.dp, vertical = 5.dp)) {
                Text("▸ ${state.banner}", fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 10.sp, color = c.invertedText)
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (state.isOpening) {
                Text("OPENING BOOK...", fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 12.sp, color = c.ink)
            } else if (state.books.isEmpty()) {
                EmptyStateBox(
                    title = "KITAB LIBRARY EMPTY",
                    subtitle = "Tap [+ BOOK] to import any EPUB, PDF, MOBI, PRC, AZW, FB2, HTML, Markdown, or TXT file."
                )
            } else {
                val from = (currentPage * pageSize).coerceAtMost(state.books.size)
                val to = (from + pageSize).coerceAtMost(state.books.size)
                state.books.subList(from, to).forEach { b ->
                    val pct = (b.progressFraction * 100).toInt().coerceIn(0, 100)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.5.dp, c.borderStrong)
                            .clickable { onOpenBook(b) }
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                EInkTag(text = b.format, inverted = true)
                                EInkTag(text = "$pct% READ")
                                if (b.marginNote.isNotBlank()) EInkTag(text = "NOTE")
                            }
                            if (b.id != "kitab_welcome_guide") {
                                EInkButton(text = "✕", onClick = { onDeleteBook(b) }, compact = true)
                            }
                        }
                        Text(
                            text = b.title,
                            fontFamily = FontFamily.Serif,
                            fontWeight = FontWeight.Bold,
                            fontSize = 17.sp,
                            color = c.ink,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = b.author.uppercase(),
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.sp,
                            color = c.inkMuted
                        )
                        SegmentedProgressBar(fraction = b.progressFraction, segments = 18)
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
private fun TextBookReaderScreen(
    book: LibraryBook,
    parsed: ParsedBook,
    state: KitabUiState,
    hardwareEvents: SharedFlow<HardwarePageAction>,
    onBack: () -> Unit,
    onSaveProgress: (Int, Int, Float) -> Unit,
    onSaveNote: (String) -> Unit,
    onCyclePaper: () -> Unit,
    onCycleFont: () -> Unit,
    onAdjustSize: (Int) -> Unit,
    onCleanInk: () -> Unit,
    onTextFocus: (Boolean) -> Unit
) {
    val c = LocalEInkColors.current
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()

    var chapterIdx by remember(book.id) { mutableIntStateOf(book.chapterIdx.coerceIn(0, (parsed.chapters.size - 1).coerceAtLeast(0))) }
    var pageIdx by remember(book.id) { mutableIntStateOf(book.pageIdx.coerceAtLeast(0)) }
    var knownTotalPages by remember(book.id, chapterIdx) { mutableIntStateOf(1) }
    var showToc by remember { mutableStateOf(false) }
    var showNote by remember { mutableStateOf(false) }
    var noteDraft by remember(book.id, book.marginNote) { mutableStateOf(book.marginNote) }

    val fontFamily = when (state.fontFamily) {
        KitabFont.SERIF -> FontFamily.Serif
        KitabFont.SANS -> FontFamily.SansSerif
        KitabFont.MONO -> FontFamily.Monospace
        KitabFont.AMIRI -> AmiriFontFamily
    }
    val textStyle = remember(state.fontFamily, state.fontSizeSp, c.ink) {
        TextStyle(
            fontFamily = fontFamily,
            fontSize = state.fontSizeSp.sp,
            lineHeight = (state.fontSizeSp * 1.55f).sp,
            color = c.ink,
            textDirection = TextDirection.Content
        )
    }

    val chapter = parsed.chapters.getOrNull(chapterIdx)
    val annotated = remember(chapter, state.fontSizeSp, c.ink, c.inkSecondary) {
        EInkPaginator.buildFormattedBookBody(chapter?.content.orEmpty(), state.fontSizeSp, c.ink, c.inkSecondary)
    }

    Column(modifier = Modifier.fillMaxSize().background(c.paper)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 7.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                EInkButton(text = "◂", onClick = onBack, compact = true)
                EInkButton(text = "TOC", onClick = { showToc = !showToc; showNote = false }, inverted = showToc, compact = true)
                EInkButton(text = state.paperMode.label, onClick = onCyclePaper, compact = true)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                EInkButton(text = "A-", onClick = { onAdjustSize(-2) }, compact = true)
                EInkButton(text = "A+", onClick = { onAdjustSize(+2) }, compact = true)
                EInkButton(text = state.fontFamily.label, onClick = onCycleFont, compact = true)
                EInkButton(text = "✎", onClick = { showNote = !showNote; showToc = false; onTextFocus(showNote) }, inverted = showNote, compact = true)
                EInkButton(text = "◈", onClick = onCleanInk, compact = true)
            }
        }
        EInkDivider(thickness = 1.5.dp)

        if (showToc) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(260.dp)
                    .background(c.surfaceAlt)
                    .verticalScroll(rememberScrollState())
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text("CHAPTERS (${parsed.chapters.size})", fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 11.sp, color = c.ink)
                parsed.chapters.forEachIndexed { idx, ch ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(if (idx == chapterIdx) c.invertedBg else c.paper)
                            .border(1.dp, c.borderStrong)
                            .clickable {
                                chapterIdx = idx
                                pageIdx = 0
                                showToc = false
                            }
                            .padding(8.dp)
                    ) {
                        Text(
                            text = "%02d. %s".format(idx + 1, ch.title),
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            color = if (idx == chapterIdx) c.invertedText else c.ink,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
            EInkDivider(thickness = 1.5.dp)
        }

        if (showNote) {
            Column(
                modifier = Modifier.fillMaxWidth().background(c.surfaceAlt).padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text("BOOK REFLECTION -> QALAMVAULT/BOOKS", fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 10.sp, color = c.ink)
                BasicTextField(
                    value = noteDraft,
                    onValueChange = { noteDraft = it },
                    cursorBrush = SolidColor(c.ink),
                    textStyle = TextStyle(fontFamily = FontFamily.Serif, fontSize = 15.sp, color = c.ink),
                    modifier = Modifier.fillMaxWidth().height(84.dp).background(c.paper).border(1.5.dp, c.borderStrong).padding(8.dp)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    EInkButton("SAVE NOTE", { onSaveNote(noteDraft); showNote = false; onTextFocus(false) }, inverted = true, compact = true, modifier = Modifier.weight(1f))
                    EInkButton("CLOSE", { showNote = false; onTextFocus(false) }, compact = true)
                }
            }
            EInkDivider(thickness = 1.5.dp)
        }

        BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
            val hPad = with(density) { 18.dp.roundToPx() }
            val vPad = with(density) { 14.dp.roundToPx() }
            val maxW = (constraints.maxWidth - hPad * 2).coerceAtLeast(160)
            val maxH = (constraints.maxHeight - vPad * 2).coerceAtLeast(180)

            val pages = remember(annotated, textStyle, maxW, maxH) {
                EInkPaginator.paginateAnnotatedText(measurer, annotated, textStyle, maxW, maxH)
            }
            val total = pages.size.coerceAtLeast(1)
            knownTotalPages = total
            val safePg = pageIdx.coerceIn(0, total - 1)
            if (safePg != pageIdx) pageIdx = safePg

            fun turn(delta: Int) {
                val next = pageIdx + delta
                when {
                    next in 0 until total -> pageIdx = next
                    delta > 0 && chapterIdx < parsed.chapters.size - 1 -> {
                        chapterIdx++
                        pageIdx = 0
                    }
                    delta < 0 && chapterIdx > 0 -> {
                        chapterIdx--
                        pageIdx = 0
                    }
                }
            }

            LaunchedEffect(chapterIdx, safePg, total) {
                val overall = ((chapterIdx.toFloat() + (safePg + 1f) / total.toFloat()) / parsed.chapters.size.coerceAtLeast(1)).coerceIn(0f, 1f)
                onSaveProgress(chapterIdx, safePg, overall)
            }

            LaunchedEffect(hardwareEvents, total, chapterIdx) {
                hardwareEvents.collect { act ->
                    if (!showNote) turn(if (act == HardwarePageAction.NEXT) +1 else -1)
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(total, chapterIdx) {
                        detectTapGestures { off ->
                            val r = off.x / size.width.coerceAtLeast(1)
                            if (r < 0.30f) turn(-1) else if (r > 0.70f) turn(+1)
                        }
                    }
                    .padding(horizontal = 18.dp, vertical = 14.dp)
            ) {
                Text(
                    text = pages.getOrElse(safePg) { AnnotatedString("") },
                    style = textStyle,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        EInkDivider(thickness = 1.dp)
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                    text = "CH %02d/%02d · %s".format(chapterIdx + 1, parsed.chapters.size, chapter?.title?.take(22).orEmpty().uppercase()),
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp,
                    color = c.inkMuted
                )
                Text(
                    text = "PG %02d / %02d".format(pageIdx + 1, knownTotalPages),
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 10.5.sp,
                    color = c.ink
                )
            }
            Spacer(Modifier.height(4.dp))
            val frac = ((chapterIdx.toFloat() + (pageIdx + 1f) / knownTotalPages.coerceAtLeast(1)) / parsed.chapters.size.coerceAtLeast(1)).coerceIn(0f, 1f)
            SegmentedProgressBar(fraction = frac, segments = 22)
        }
    }
}

@Composable
private fun PdfReaderScreen(
    book: LibraryBook,
    state: KitabUiState,
    hardwareEvents: SharedFlow<HardwarePageAction>,
    onBack: () -> Unit,
    onTurnPage: (Int) -> Unit,
    onCycleCrop: () -> Unit,
    onCyclePaper: () -> Unit,
    onSaveNote: (String) -> Unit,
    onCleanInk: () -> Unit,
    onTextFocus: (Boolean) -> Unit
) {
    val c = LocalEInkColors.current
    var showNote by remember { mutableStateOf(false) }
    var noteDraft by remember(book.id, book.marginNote) { mutableStateOf(book.marginNote) }

    LaunchedEffect(hardwareEvents) {
        hardwareEvents.collect { act ->
            if (!showNote) onTurnPage(if (act == HardwarePageAction.NEXT) +1 else -1)
        }
    }

    Column(modifier = Modifier.fillMaxSize().background(c.paper)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 7.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                EInkButton(text = "◂ SHELF", onClick = onBack, compact = true)
                EInkTag(text = "PDF", inverted = true)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                EInkButton(text = if (state.pdfCropPercent == 0) "FIT" else "CROP ${state.pdfCropPercent}%", onClick = onCycleCrop, compact = true)
                EInkButton(text = state.paperMode.label, onClick = onCyclePaper, compact = true)
                EInkButton(text = "✎", onClick = { showNote = !showNote; onTextFocus(showNote) }, inverted = showNote, compact = true)
                EInkButton(text = "◈", onClick = onCleanInk, compact = true)
            }
        }
        EInkDivider(thickness = 1.5.dp)

        if (showNote) {
            Column(modifier = Modifier.fillMaxWidth().background(c.surfaceAlt).padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                BasicTextField(
                    value = noteDraft,
                    onValueChange = { noteDraft = it },
                    cursorBrush = SolidColor(c.ink),
                    textStyle = TextStyle(fontFamily = FontFamily.Serif, fontSize = 15.sp, color = c.ink),
                    modifier = Modifier.fillMaxWidth().height(80.dp).background(c.paper).border(1.5.dp, c.borderStrong).padding(8.dp)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    EInkButton("SAVE NOTE", { onSaveNote(noteDraft); showNote = false; onTextFocus(false) }, inverted = true, compact = true, modifier = Modifier.weight(1f))
                    EInkButton("CLOSE", { showNote = false; onTextFocus(false) }, compact = true)
                }
            }
            EInkDivider(thickness = 1.dp)
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .pointerInput(Unit) {
                    detectTapGestures { off ->
                        val r = off.x / size.width.coerceAtLeast(1)
                        if (r < 0.30f) onTurnPage(-1) else if (r > 0.70f) onTurnPage(+1)
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            val bmp = state.pdfBitmap
            if (bmp != null) {
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = "PDF Page ${state.pdfCurrentPage + 1}",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize().padding(4.dp)
                )
            } else {
                Text("RENDERING PDF PAGE...", fontFamily = FontFamily.Monospace, fontSize = 12.sp, color = c.ink)
            }
        }

        EInkPaginationBar(
            currentPage = state.pdfCurrentPage,
            totalPages = state.pdfPageCount.coerceAtLeast(1),
            onPrev = { onTurnPage(-1) },
            onNext = { onTurnPage(+1) }
        )
    }
}
