package com.qalam.bayan

import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.view.KeyEvent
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
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.runtime.CompositionLocalProvider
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
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qalam.bayan.data.ArabicRootEntry
import com.qalam.bayan.data.ClassicalAnthology
import com.qalam.bayan.data.ClassicalWork
import com.qalam.bayan.data.QuranApiClient
import com.qalam.bayan.data.RootWeaveLexicon
import com.qalam.bayan.data.SurahMeta
import com.qalam.bayan.data.TafsirEdition
import com.qalam.bayan.data.UrduTranslationEdition
import com.qalam.bayan.data.VerseItem
import com.qalam.bayan.data.WordGloss
import com.qalam.bayan.ui.BayanPaperMode
import com.qalam.bayan.ui.BayanTab
import com.qalam.bayan.ui.BayanUiState
import com.qalam.bayan.ui.BayanViewModel
import com.qalam.core.eink.components.BayanEmblem
import com.qalam.core.eink.components.CleanInkFlashOverlay
import com.qalam.core.eink.components.EInkButton
import com.qalam.core.eink.components.EInkChip
import com.qalam.core.eink.components.EInkDivider
import com.qalam.core.eink.components.EInkInputRow
import com.qalam.core.eink.components.EInkPaginationBar
import com.qalam.core.eink.components.EInkTag
import com.qalam.core.eink.components.EmptyStateBox
import com.qalam.core.eink.components.HudBracketCard
import com.qalam.core.eink.hardware.BooxKeyDispatcher
import com.qalam.core.eink.hardware.HardwarePageAction
import com.qalam.core.eink.theme.AmiriFontFamily
import com.qalam.core.eink.theme.LocalEInkColors
import com.qalam.core.eink.theme.QalamEInkTheme
import com.qalam.core.eink.theme.UrduNastaliqFontFamily
import kotlinx.coroutines.flow.SharedFlow

class MainActivity : ComponentActivity() {

    private val viewModel: BayanViewModel by viewModels()

    private val localFilePicker = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            val name = resolveFileName(uri)
            val text = runCatching {
                contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            }.getOrNull().orEmpty()
            if (text.isNotBlank()) viewModel.importLocalText(name, text)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val state by viewModel.uiState.collectAsState()

            QalamEInkTheme(
                darkInk = state.paperMode == BayanPaperMode.OBSIDIAN,
                warmAmber = state.paperMode == BayanPaperMode.WARM
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(LocalEInkColors.current.paper)
                        .systemBarsPadding()
                ) {
                    when {
                        state.openedSurah != null -> {
                            BackHandler { viewModel.closeReader() }
                            SurahInterlinearReader(
                                surah = state.openedSurah!!,
                                verses = state.surahVerses,
                                initialAyah = state.initialVerseNumber,
                                isLoading = state.isLoadingSurah,
                                urduEdition = state.urduEdition,
                                tafsirEdition = state.tafsirEdition,
                                showUrdu = state.showUrdu,
                                showEnglish = state.showEnglish,
                                showTafsir = state.showTafsir,
                                inspectedWord = state.inspectedWord,
                                inspectedGloss = state.inspectedGloss,
                                inspectedRoot = state.inspectedRoot,
                                hardwareEvents = viewModel.hardwareEvents,
                                onBack = { viewModel.closeReader() },
                                onSelectUrduEdition = { viewModel.selectUrduEdition(it) },
                                onSelectTafsir = { viewModel.selectTafsirEdition(it) },
                                onToggleUrdu = { viewModel.toggleUrdu() },
                                onToggleEnglish = { viewModel.toggleEnglish() },
                                onToggleTafsir = { viewModel.toggleTafsir() },
                                onTapWord = { w, g -> viewModel.inspectArabicWord(w, g) },
                                onClearWord = { viewModel.clearInspectedWord() },
                                onJumpRef = { ref -> viewModel.jumpToVerseRef(ref) },
                                onSaveNote = { v, note -> viewModel.saveTadabburNote(v, note) },
                                onCleanInk = { viewModel.triggerCleanInkFlash() },
                                onTextFocus = { viewModel.setTextInputActive(it) }
                            )
                        }

                        state.openedWork != null -> {
                            BackHandler { viewModel.closeReader() }
                            ClassicalWorkReader(
                                work = state.openedWork!!,
                                inspectedWord = state.inspectedWord,
                                inspectedRoot = state.inspectedRoot,
                                onBack = { viewModel.closeReader() },
                                onTapWord = { viewModel.inspectArabicWord(it, null) },
                                onClearWord = { viewModel.clearInspectedWord() },
                                onJumpRef = { ref -> viewModel.jumpToVerseRef(ref) },
                                onCleanInk = { viewModel.triggerCleanInkFlash() }
                            )
                        }

                        else -> {
                            BayanHomeShell(
                                state = state,
                                hardwareEvents = viewModel.hardwareEvents,
                                onSelectTab = { viewModel.selectTab(it) },
                                onOpenSurah = { viewModel.openSurah(it) },
                                onJumpRef = { viewModel.jumpToVerseRef(it) },
                                onOpenWork = { viewModel.openWork(it) },
                                onImportLocalFile = {
                                    localFilePicker.launch(arrayOf("text/plain", "text/markdown", "*/*"))
                                },
                                onCyclePaper = { viewModel.cyclePaperMode() },
                                onCleanInk = { viewModel.triggerCleanInkFlash() },
                                onTextFocus = { viewModel.setTextInputActive(it) }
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

    private fun resolveFileName(uri: Uri): String {
        runCatching {
            contentResolver.query(uri, null, null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) return c.getString(idx)
                }
            }
        }
        return "Imported Text.md"
    }
}

@Composable
private fun BayanHomeShell(
    state: BayanUiState,
    hardwareEvents: SharedFlow<HardwarePageAction>,
    onSelectTab: (BayanTab) -> Unit,
    onOpenSurah: (SurahMeta) -> Unit,
    onJumpRef: (String) -> Unit,
    onOpenWork: (ClassicalWork) -> Unit,
    onImportLocalFile: () -> Unit,
    onCyclePaper: () -> Unit,
    onCleanInk: () -> Unit,
    onTextFocus: (Boolean) -> Unit
) {
    val c = LocalEInkColors.current
    var searchQuery by remember(state.activeTab) { mutableStateOf("") }
    var onlyEnrichedRoots by remember { mutableStateOf(false) }
    var currentPage by remember(state.activeTab) { mutableIntStateOf(0) }

    val filteredSurahs = remember(searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) ClassicalAnthology.all114Surahs
        else ClassicalAnthology.all114Surahs.filter {
            it.englishName.lowercase().contains(q) ||
                it.meaning.lowercase().contains(q) ||
                it.number.toString() == q ||
                it.arabicName.contains(q)
        }
    }

    val filteredRoots = remember(searchQuery, onlyEnrichedRoots, state.totalRootsCount) {
        RootWeaveLexicon.search(searchQuery, onlyEnriched = onlyEnrichedRoots)
    }

    val pageSize = when (state.activeTab) {
        BayanTab.QURAN -> 8
        BayanTab.CLASSICS -> 4
        BayanTab.ROOTS -> 6
        BayanTab.TADABBUR -> 4
    }
    val totalCount = when (state.activeTab) {
        BayanTab.QURAN -> filteredSurahs.size
        BayanTab.CLASSICS -> state.classicalWorks.size
        BayanTab.ROOTS -> filteredRoots.size
        BayanTab.TADABBUR -> state.annotatedVerses.size
    }
    val totalPages = ((totalCount + pageSize - 1) / pageSize).coerceAtLeast(1)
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
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                BayanEmblem()
                Spacer(Modifier.width(10.dp))
                Column {
                    Text(
                        text = "BAYAN // QUR'AN · اردو · ROOTS",
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 13.5.sp,
                        letterSpacing = 0.8.sp,
                        color = c.ink
                    )
                    Text(
                        text = "${state.cachedSurahs.size}/114 SURAHS · ${state.totalRootsCount} ROOTS · ${state.totalIndexedWords} WORDS",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 9.5.sp,
                        color = c.inkMuted
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                EInkButton(text = state.paperMode.label, onClick = onCyclePaper, compact = true)
                EInkButton(text = "◈", onClick = onCleanInk, compact = true)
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

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            when (state.activeTab) {
                BayanTab.QURAN -> {
                    EInkInputRow(
                        label = "",
                        value = searchQuery,
                        onValueChange = {
                            searchQuery = it
                            currentPage = 0
                        },
                        placeholder = "SEARCH 114 SURAHS (NAME, NUMBER, MEANING)...",
                        onTextInputFocus = onTextFocus
                    )

                    val from = (currentPage * pageSize).coerceAtMost(filteredSurahs.size)
                    val to = (from + pageSize).coerceAtMost(filteredSurahs.size)
                    filteredSurahs.subList(from, to).forEach { s ->
                        val isCached = s.number in state.cachedSurahs
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.5.dp, c.borderStrong)
                                .clickable { onOpenSurah(s) }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                EInkTag(text = "%03d".format(s.number), inverted = isCached)
                                Column {
                                    Text(
                                        text = s.englishName,
                                        fontFamily = FontFamily.Serif,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 16.sp,
                                        color = c.ink
                                    )
                                    Text(
                                        text = "${s.meaning} · ${s.verseCount} AYAT · ${s.place.uppercase()}",
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 10.sp,
                                        color = c.inkMuted
                                    )
                                }
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = s.arabicName,
                                    fontFamily = AmiriFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 20.sp,
                                    color = c.ink
                                )
                                Text(
                                    text = if (isCached) "UR + EN OFFLINE" else "TAP TO FETCH",
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 9.sp,
                                    color = c.inkMuted
                                )
                            }
                        }
                    }
                }

                BayanTab.CLASSICS -> {
                    EInkButton(
                        text = "+ IMPORT LOCAL .MD / .TXT CLASSICAL TEXT FROM BOOX",
                        onClick = onImportLocalFile,
                        inverted = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    val from = (currentPage * pageSize).coerceAtMost(state.classicalWorks.size)
                    val to = (from + pageSize).coerceAtMost(state.classicalWorks.size)
                    state.classicalWorks.subList(from, to).forEach { work ->
                        HudBracketCard(
                            label = work.author.uppercase(),
                            rightLabel = if (work.isLocalImport) "IMPORTED" else "ANTHOLOGY",
                            modifier = Modifier.clickable { onOpenWork(work) }
                        ) {
                            Text(
                                text = work.title,
                                fontFamily = FontFamily.Serif,
                                fontWeight = FontWeight.Bold,
                                fontSize = 17.sp,
                                color = c.ink
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = work.arabicExcerpt.take(150),
                                style = TextStyle(
                                    fontFamily = AmiriFontFamily,
                                    fontSize = 18.sp,
                                    lineHeight = 28.sp,
                                    color = c.ink,
                                    textAlign = TextAlign.End,
                                    textDirection = TextDirection.Rtl
                                ),
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(Modifier.height(6.dp))
                            EInkButton(
                                text = "OPEN PARALLEL & ROOT MICROSCOPE ▸",
                                onClick = { onOpenWork(work) },
                                inverted = true,
                                compact = true
                            )
                        }
                    }
                }

                BayanTab.ROOTS -> {
                    EInkInputRow(
                        label = "",
                        value = searchQuery,
                        onValueChange = {
                            searchQuery = it
                            currentPage = 0
                        },
                        placeholder = "SEARCH ALL ${state.totalRootsCount} ROOTS (ق-ل-ب, رحم, اردو, QALB)...",
                        onTextInputFocus = onTextFocus
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        EInkChip(
                            text = "ALL ROOTS (${state.totalRootsCount})",
                            selected = !onlyEnrichedRoots,
                            onClick = {
                                onlyEnrichedRoots = false
                                currentPage = 0
                            },
                            modifier = Modifier.weight(1f)
                        )
                        EInkChip(
                            text = "URDU + EN CORE",
                            selected = onlyEnrichedRoots,
                            onClick = {
                                onlyEnrichedRoots = true
                                currentPage = 0
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }

                    val from = (currentPage * pageSize).coerceAtMost(filteredRoots.size)
                    val to = (from + pageSize).coerceAtMost(filteredRoots.size)
                    if (from >= to) {
                        EmptyStateBox("NO ROOTS MATCHED", "Try Arabic letters (e.g. رحم), transliteration (r-h-m), or Urdu/English meaning.")
                    } else {
                        filteredRoots.subList(from, to).forEach { root ->
                            RootEntryCard(root = root, onJumpRef = onJumpRef)
                        }
                    }
                }

                BayanTab.TADABBUR -> {
                    if (state.annotatedVerses.isEmpty()) {
                        EmptyStateBox(
                            title = "NO TADABBUR NOTES YET",
                            subtitle = "Open any Surah, tap [✎ TADABBUR] on a verse, and your reflection will be archived here and exported to Documents/QalamVault/tadabbur/."
                        )
                    } else {
                        val from = (currentPage * pageSize).coerceAtMost(state.annotatedVerses.size)
                        val to = (from + pageSize).coerceAtMost(state.annotatedVerses.size)
                        state.annotatedVerses.subList(from, to).forEach { v ->
                            HudBracketCard(label = "TADABBUR // SURAH ${v.verseKey}") {
                                Text(
                                    text = v.arabicUthmani,
                                    style = TextStyle(
                                        fontFamily = AmiriFontFamily,
                                        fontSize = 20.sp,
                                        lineHeight = 32.sp,
                                        color = c.ink,
                                        textAlign = TextAlign.End,
                                        textDirection = TextDirection.Rtl
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                )
                                if (v.urduTranslation.isNotBlank()) {
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = v.urduTranslation,
                                        style = TextStyle(
                                            fontFamily = UrduNastaliqFontFamily,
                                            fontSize = 15.sp,
                                            lineHeight = 30.sp,
                                            color = c.inkSecondary,
                                            textAlign = TextAlign.End,
                                            textDirection = TextDirection.Rtl
                                        ),
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = v.tadabburNote,
                                    fontFamily = FontFamily.Serif,
                                    fontStyle = FontStyle.Italic,
                                    fontSize = 15.sp,
                                    color = c.ink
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

        EInkDivider(thickness = 2.dp)
        Row(modifier = Modifier.fillMaxWidth().background(c.paper)) {
            BayanTab.entries.forEachIndexed { idx, tab ->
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
                        fontSize = 11.sp,
                        color = if (sel) c.invertedText else c.ink
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SurahInterlinearReader(
    surah: SurahMeta,
    verses: List<VerseItem>,
    initialAyah: Int,
    isLoading: Boolean,
    urduEdition: UrduTranslationEdition,
    tafsirEdition: TafsirEdition,
    showUrdu: Boolean,
    showEnglish: Boolean,
    showTafsir: Boolean,
    inspectedWord: String,
    inspectedGloss: WordGloss?,
    inspectedRoot: ArabicRootEntry?,
    hardwareEvents: SharedFlow<HardwarePageAction>,
    onBack: () -> Unit,
    onSelectUrduEdition: (UrduTranslationEdition) -> Unit,
    onSelectTafsir: (TafsirEdition) -> Unit,
    onToggleUrdu: () -> Unit,
    onToggleEnglish: () -> Unit,
    onToggleTafsir: () -> Unit,
    onTapWord: (String, WordGloss?) -> Unit,
    onClearWord: () -> Unit,
    onJumpRef: (String) -> Unit,
    onSaveNote: (VerseItem, String) -> Unit,
    onCleanInk: () -> Unit,
    onTextFocus: (Boolean) -> Unit
) {
    val c = LocalEInkColors.current
    val versesPerPage = 2
    var currentPage by remember(surah.number, initialAyah) {
        mutableIntStateOf(((initialAyah - 1).coerceAtLeast(0)) / versesPerPage)
    }
    var showEditionsBar by remember { mutableStateOf(false) }
    var editingNoteFor by remember { mutableStateOf<VerseItem?>(null) }
    var noteDraft by remember { mutableStateOf("") }

    val totalPages = ((verses.size + versesPerPage - 1) / versesPerPage).coerceAtLeast(1)
    if (currentPage >= totalPages) currentPage = (totalPages - 1).coerceAtLeast(0)

    LaunchedEffect(hardwareEvents, totalPages) {
        hardwareEvents.collect { action ->
            if (editingNoteFor == null) {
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
        // Top HUD
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                EInkButton(text = "◂", onClick = onBack, compact = true)
                Text(
                    text = "${surah.number}. ${surah.englishName.uppercase()}",
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.5.sp,
                    color = c.ink
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                EInkButton(text = "اردو", onClick = onToggleUrdu, inverted = showUrdu, compact = true)
                EInkButton(text = "EN", onClick = onToggleEnglish, inverted = showEnglish, compact = true)
                EInkButton(text = "TAFSIR", onClick = onToggleTafsir, inverted = showTafsir, compact = true)
                EInkButton(text = "⚙", onClick = { showEditionsBar = !showEditionsBar }, inverted = showEditionsBar, compact = true)
                EInkButton(text = "◈", onClick = onCleanInk, compact = true)
            }
        }
        EInkDivider(thickness = 1.5.dp)

        // Collapsible Urdu Translation & Urdu/English Tafsir Edition Selector
        if (showEditionsBar) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(c.surfaceAlt)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "URDU TRANSLATION (اردو ترجمہ)",
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 10.sp,
                    color = c.inkMuted
                )
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    UrduTranslationEdition.entries.forEach { ed ->
                        EInkChip(
                            text = ed.shortLabel,
                            selected = urduEdition == ed,
                            onClick = { onSelectUrduEdition(ed) }
                        )
                    }
                }
                Text(
                    text = "TAFSIR EDITION (تفسیر — اردو / EN)",
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 10.sp,
                    color = c.inkMuted
                )
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    TafsirEdition.entries.forEach { ed ->
                        EInkChip(
                            text = ed.label,
                            selected = tafsirEdition == ed,
                            onClick = { onSelectTafsir(ed) }
                        )
                    }
                }
            }
            EInkDivider(thickness = 1.dp)
        }

        // Complete Root-Weave + Word-by-Word Urdu/English Inspector Banner!
        if (inspectedWord.isNotBlank()) {
            RootInspectorBanner(
                word = inspectedWord,
                gloss = inspectedGloss,
                root = inspectedRoot,
                onClear = onClearWord,
                onJumpRef = onJumpRef
            )
            EInkDivider(thickness = 1.dp)
        }

        // Inline Tadabbur Note Editor
        if (editingNoteFor != null) {
            val target = editingNoteFor!!
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(c.surfaceAlt)
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "TADABBUR REFLECTION // AYAH ${target.verseKey}",
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp,
                    color = c.ink
                )
                BasicTextField(
                    value = noteDraft,
                    onValueChange = { noteDraft = it },
                    cursorBrush = SolidColor(c.ink),
                    textStyle = TextStyle(fontFamily = FontFamily.Serif, fontSize = 15.sp, color = c.ink),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(84.dp)
                        .background(c.paper)
                        .border(1.5.dp, c.borderStrong)
                        .padding(8.dp)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    EInkButton(
                        text = "SAVE & EXPORT VAULT .MD",
                        onClick = {
                            onSaveNote(target, noteDraft)
                            editingNoteFor = null
                            onTextFocus(false)
                        },
                        inverted = true,
                        compact = true,
                        modifier = Modifier.weight(1f)
                    )
                    EInkButton(
                        text = "CANCEL",
                        onClick = {
                            editingNoteFor = null
                            onTextFocus(false)
                        },
                        compact = true
                    )
                }
            }
            EInkDivider(thickness = 1.dp)
        }

        // Paginated Verse Cards
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (isLoading && verses.isEmpty()) {
                Text(
                    text = "FETCHING SURAH ${surah.englishName.uppercase()} (URDU + EN + WORD GLOSSES + TAFSIR)...",
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.5.sp,
                    color = c.ink
                )
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "TAP ANY ARABIC WORD → ROOT + اردو MEANING",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 9.5.sp,
                        color = c.inkMuted
                    )
                    if (isLoading) {
                        EInkTag(text = "UPDATING...")
                    }
                }
                val from = (currentPage * versesPerPage).coerceAtMost(verses.size)
                val to = (from + versesPerPage).coerceAtMost(verses.size)
                verses.subList(from, to).forEach { v ->
                    val wordGlosses = remember(v.wordGlossesJson) { QuranApiClient.parseWordGlosses(v.wordGlossesJson) }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.5.dp, c.borderStrong)
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            EInkTag(text = "AYAH ${v.verseKey}", inverted = true)
                            EInkButton(
                                text = if (v.tadabburNote.isNotBlank()) "✎ EDIT NOTE" else "✎ TADABBUR",
                                onClick = {
                                    editingNoteFor = v
                                    noteDraft = v.tadabburNote
                                    onTextFocus(true)
                                },
                                inverted = v.tadabburNote.isNotBlank(),
                                compact = true
                            )
                        }

                        // Tappable RTL Arabic Word Chips rendered in Amiri!
                        val displayTokens = remember(v.arabicUthmani, wordGlosses) {
                            if (wordGlosses.isNotEmpty()) {
                                wordGlosses.map { it.arabic to it }
                            } else {
                                RootWeaveLexicon.tokenizeArabicWords(v.arabicUthmani).map { it to null }
                            }
                        }

                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                displayTokens.forEach { (word, gloss) ->
                                    val hasKnownRoot = remember(word) { RootWeaveLexicon.lookupWord(word) != null }
                                    Text(
                                        text = word,
                                        fontFamily = AmiriFontFamily,
                                        fontWeight = if (hasKnownRoot) FontWeight.Bold else FontWeight.Normal,
                                        fontSize = 25.sp,
                                        lineHeight = 38.sp,
                                        color = c.ink,
                                        modifier = Modifier
                                            .then(
                                                if (hasKnownRoot) Modifier.border(0.7.dp, c.borderSubtle) else Modifier
                                            )
                                            .clickable { onTapWord(word, gloss) }
                                            .padding(horizontal = 3.dp, vertical = 1.dp)
                                    )
                                }
                            }
                        }

                        // Authentic Nastaliq Urdu Translation!
                        if (showUrdu && v.urduTranslation.isNotBlank()) {
                            EInkDivider(subtle = true)
                            Text(
                                text = v.urduTranslation,
                                style = TextStyle(
                                    fontFamily = UrduNastaliqFontFamily,
                                    fontSize = 17.sp,
                                    lineHeight = 35.sp,
                                    color = c.ink,
                                    textAlign = TextAlign.End,
                                    textDirection = TextDirection.Rtl
                                ),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        // English Translation
                        if (showEnglish && v.englishTranslation.isNotBlank()) {
                            EInkDivider(subtle = true)
                            Text(
                                text = v.englishTranslation,
                                fontFamily = FontFamily.Serif,
                                fontSize = 15.sp,
                                lineHeight = 22.sp,
                                color = c.inkSecondary
                            )
                        }

                        // Urdu (Nastaliq) or English Tafsir
                        if (showTafsir && v.tafsirText.isNotBlank()) {
                            if (v.tafsirIsUrdu) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(c.surfaceAlt)
                                        .padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = "تفسیر (${tafsirEdition.label})",
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 9.5.sp,
                                        color = c.inkMuted
                                    )
                                    Text(
                                        text = v.tafsirText.take(750),
                                        style = TextStyle(
                                            fontFamily = UrduNastaliqFontFamily,
                                            fontSize = 15.sp,
                                            lineHeight = 32.sp,
                                            color = c.inkSecondary,
                                            textAlign = TextAlign.End,
                                            textDirection = TextDirection.Rtl
                                        ),
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            } else {
                                Text(
                                    text = "TAFSIR: ${v.tafsirText.take(650)}",
                                    fontFamily = FontFamily.SansSerif,
                                    fontSize = 13.sp,
                                    lineHeight = 19.sp,
                                    color = c.inkSecondary,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(c.surfaceAlt)
                                        .padding(8.dp)
                                )
                            }
                        }

                        if (v.tadabburNote.isNotBlank()) {
                            Text(
                                text = "✎ ${v.tadabburNote}",
                                fontFamily = FontFamily.Serif,
                                fontStyle = FontStyle.Italic,
                                fontSize = 13.sp,
                                color = c.ink
                            )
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
private fun RootInspectorBanner(
    word: String,
    gloss: WordGloss?,
    root: ArabicRootEntry?,
    onClear: () -> Unit,
    onJumpRef: (String) -> Unit
) {
    val c = LocalEInkColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(c.surfaceAlt)
            .border(1.5.dp, c.borderStrong)
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = word,
                    fontFamily = AmiriFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 21.sp,
                    color = c.ink
                )
                if (!gloss?.translit.isNullOrBlank()) {
                    EInkTag(text = gloss!!.translit)
                }
                if (root != null) {
                    EInkTag(text = "${root.occurrences}× IN QUR'AN", inverted = true)
                }
            }
            EInkButton(text = "✕", onClick = onClear, compact = true)
        }

        // Live Word-by-Word Urdu & English Gloss when available from Quran.com API!
        if (gloss != null && (gloss.urdu.isNotBlank() || gloss.english.isNotBlank())) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (gloss.english.isNotBlank()) {
                    Text(
                        text = "WORD: ${gloss.english}",
                        fontFamily = FontFamily.Serif,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.5.sp,
                        color = c.ink,
                        modifier = Modifier.weight(1f)
                    )
                }
                if (gloss.urdu.isNotBlank()) {
                    Text(
                        text = gloss.urdu,
                        style = TextStyle(
                            fontFamily = UrduNastaliqFontFamily,
                            fontSize = 15.sp,
                            lineHeight = 28.sp,
                            color = c.ink,
                            textDirection = TextDirection.Rtl
                        )
                    )
                }
            }
        }

        if (root != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "ROOT: ${root.rootTranslit.uppercase()}",
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 12.sp,
                    color = c.ink
                )
                Text(
                    text = root.rootArabic,
                    fontFamily = AmiriFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 22.sp,
                    color = c.ink
                )
            }
            if (root.urduMeaning.isNotBlank()) {
                Text(
                    text = root.urduMeaning,
                    style = TextStyle(
                        fontFamily = UrduNastaliqFontFamily,
                        fontSize = 15.sp,
                        lineHeight = 30.sp,
                        color = c.ink,
                        textAlign = TextAlign.End,
                        textDirection = TextDirection.Rtl
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            if (root.coreMeaning.isNotBlank()) {
                Text(
                    text = root.coreMeaning,
                    fontFamily = FontFamily.Serif,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.5.sp,
                    color = c.ink
                )
            }
            if (root.derivatives.isNotEmpty()) {
                Text(
                    text = root.derivatives.joinToString(" · "),
                    style = TextStyle(
                        fontFamily = AmiriFontFamily,
                        fontSize = 16.sp,
                        color = c.inkSecondary,
                        textAlign = TextAlign.End,
                        textDirection = TextDirection.Rtl
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            if (root.contemplativeNuance.isNotBlank()) {
                Text(
                    text = root.contemplativeNuance,
                    fontFamily = FontFamily.SansSerif,
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                    color = c.inkSecondary
                )
            }
            if (root.crossRefs.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    root.crossRefs.take(5).forEach { ref ->
                        EInkButton(text = "↗ $ref", onClick = { onJumpRef(ref) }, compact = true)
                    }
                }
            }
        } else {
            Text(
                text = "Particle / stem: ${RootWeaveLexicon.normalizeArabic(word)} (no triliteral root assigned)",
                fontFamily = FontFamily.Monospace,
                fontSize = 10.sp,
                color = c.inkMuted
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ClassicalWorkReader(
    work: ClassicalWork,
    inspectedWord: String,
    inspectedRoot: ArabicRootEntry?,
    onBack: () -> Unit,
    onTapWord: (String) -> Unit,
    onClearWord: () -> Unit,
    onJumpRef: (String) -> Unit,
    onCleanInk: () -> Unit
) {
    val c = LocalEInkColors.current
    Column(modifier = Modifier.fillMaxSize().background(c.paper)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 9.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            EInkButton(text = "◂ CLASSICS", onClick = onBack, compact = true)
            EInkButton(text = "◈", onClick = onCleanInk, compact = true)
        }
        EInkDivider(thickness = 2.dp)

        if (inspectedWord.isNotBlank()) {
            RootInspectorBanner(
                word = inspectedWord,
                gloss = null,
                root = inspectedRoot,
                onClear = onClearWord,
                onJumpRef = onJumpRef
            )
            EInkDivider(thickness = 1.dp)
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            EInkTag(text = work.author.uppercase(), inverted = true)
            Text(
                text = work.title,
                fontFamily = FontFamily.Serif,
                fontWeight = FontWeight.Bold,
                fontSize = 22.sp,
                color = c.ink
            )
            Text(
                text = work.era.uppercase(),
                fontFamily = FontFamily.Monospace,
                fontSize = 10.sp,
                color = c.inkMuted
            )
            EInkDivider()

            val tokens = remember(work.arabicExcerpt) { RootWeaveLexicon.tokenizeArabicWords(work.arabicExcerpt) }
            if (tokens.isNotEmpty()) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        tokens.forEach { w ->
                            val known = remember(w) { RootWeaveLexicon.lookupWord(w) != null }
                            Text(
                                text = w,
                                fontFamily = AmiriFontFamily,
                                fontWeight = if (known) FontWeight.Bold else FontWeight.Normal,
                                fontSize = 24.sp,
                                lineHeight = 38.sp,
                                color = c.ink,
                                modifier = Modifier
                                    .then(if (known) Modifier.border(0.7.dp, c.borderSubtle) else Modifier)
                                    .clickable { onTapWord(w) }
                                    .padding(horizontal = 3.dp)
                            )
                        }
                    }
                }
            }

            if (work.englishTranslation.isNotBlank()) {
                HudBracketCard(label = "ENGLISH TRANSLATION") {
                    Text(
                        text = work.englishTranslation,
                        fontFamily = FontFamily.Serif,
                        fontSize = 16.sp,
                        lineHeight = 25.sp,
                        color = c.ink
                    )
                }
            }

            if (work.commentary.isNotBlank()) {
                HudBracketCard(label = "SCHOLARLY COMMENTARY") {
                    Text(
                        text = work.commentary,
                        fontFamily = FontFamily.SansSerif,
                        fontSize = 14.sp,
                        lineHeight = 21.sp,
                        color = c.inkSecondary
                    )
                }
            }
        }
    }
}

@Composable
private fun RootEntryCard(
    root: ArabicRootEntry,
    onJumpRef: (String) -> Unit
) {
    val c = LocalEInkColors.current
    HudBracketCard(
        label = "${root.rootTranslit.uppercase()} · ${root.occurrences}× IN QUR'AN",
        rightLabel = root.crossRefs.take(3).joinToString(" · ")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = root.coreMeaning.ifBlank { "Qur'anic Arabic Root (${root.rootTranslit})" },
                fontFamily = FontFamily.Serif,
                fontWeight = FontWeight.Bold,
                fontSize = 14.5.sp,
                color = c.ink,
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = root.rootArabic,
                fontFamily = AmiriFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 23.sp,
                color = c.ink
            )
        }
        if (root.urduMeaning.isNotBlank()) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = root.urduMeaning,
                style = TextStyle(
                    fontFamily = UrduNastaliqFontFamily,
                    fontSize = 15.sp,
                    lineHeight = 30.sp,
                    color = c.ink,
                    textAlign = TextAlign.End,
                    textDirection = TextDirection.Rtl
                ),
                modifier = Modifier.fillMaxWidth()
            )
        }
        if (root.derivatives.isNotEmpty()) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = root.derivatives.joinToString(" · "),
                style = TextStyle(
                    fontFamily = AmiriFontFamily,
                    fontSize = 16.sp,
                    color = c.inkSecondary,
                    textAlign = TextAlign.End,
                    textDirection = TextDirection.Rtl
                ),
                modifier = Modifier.fillMaxWidth()
            )
        }
        if (root.contemplativeNuance.isNotBlank()) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = root.contemplativeNuance,
                fontFamily = FontFamily.SansSerif,
                fontSize = 12.sp,
                lineHeight = 17.sp,
                color = c.inkMuted
            )
        }
        if (root.crossRefs.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                root.crossRefs.take(5).forEach { ref ->
                    EInkButton(text = "↗ $ref", onClick = { onJumpRef(ref) }, compact = true)
                }
            }
        }
    }
}
