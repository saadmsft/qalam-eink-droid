package com.qalam.bayan.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.qalam.bayan.data.ArabicRootEntry
import com.qalam.bayan.data.BayanDatabase
import com.qalam.bayan.data.ClassicalAnthology
import com.qalam.bayan.data.ClassicalWork
import com.qalam.bayan.data.QuranApiClient
import com.qalam.bayan.data.RootWeaveLexicon
import com.qalam.bayan.data.SurahMeta
import com.qalam.bayan.data.TafsirEdition
import com.qalam.bayan.data.VerseItem
import com.qalam.core.eink.hardware.HardwarePageAction
import com.qalam.core.eink.reader.EInkPaginator
import com.qalam.core.eink.vault.MarkdownVault
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class BayanTab(val label: String, val glyph: String) {
    QURAN("QUR'AN", "◈"),
    CLASSICS("CLASSICS", "▣"),
    ROOTS("ROOTS", "❖"),
    TADABBUR("NOTES", "✎")
}

data class BayanUiState(
    val activeTab: BayanTab = BayanTab.QURAN,
    val cachedSurahs: Set<Int> = emptySet(),
    val openedSurah: SurahMeta? = null,
    val surahVerses: List<VerseItem> = emptyList(),
    val isLoadingSurah: Boolean = false,
    val tafsirEdition: TafsirEdition = TafsirEdition.IBN_KATHIR,
    val showTranslation: Boolean = true,
    val showTafsir: Boolean = true,
    val classicalWorks: List<ClassicalWork> = ClassicalAnthology.classicalWorks,
    val openedWork: ClassicalWork? = null,
    val inspectedWord: String = "",
    val inspectedRoot: ArabicRootEntry? = null,
    val annotatedVerses: List<VerseItem> = emptyList(),
    val darkInk: Boolean = false,
    val cleanInkPhase: Int = 0,
    val banner: String = "",
    val isTextInputActive: Boolean = false
)

class BayanViewModel(application: Application) : AndroidViewModel(application) {

    private val db = BayanDatabase(application)

    private val _uiState = MutableStateFlow(BayanUiState())
    val uiState: StateFlow<BayanUiState> = _uiState.asStateFlow()

    private val _hardwareEvents = MutableSharedFlow<HardwarePageAction>(extraBufferCapacity = 4)
    val hardwareEvents: SharedFlow<HardwarePageAction> = _hardwareEvents.asSharedFlow()

    init {
        viewModelScope.launch(Dispatchers.IO) {
            db.seedOfflineSurahsIfNeeded()
            refreshLocal()
        }
    }

    private suspend fun refreshLocal() {
        val cached = db.getCachedSurahNumbers()
        val notes = db.getAnnotatedVerses()
        val locals = db.getLocalWorks()
        _uiState.update {
            it.copy(
                cachedSurahs = cached,
                annotatedVerses = notes,
                classicalWorks = ClassicalAnthology.classicalWorks + locals
            )
        }
    }

    fun selectTab(tab: BayanTab) {
        _uiState.update {
            it.copy(
                activeTab = tab,
                openedSurah = null,
                openedWork = null,
                inspectedWord = "",
                inspectedRoot = null
            )
        }
    }

    fun openSurah(meta: SurahMeta, forceRemoteRefresh: Boolean = false) {
        _uiState.update {
            it.copy(
                openedSurah = meta,
                openedWork = null,
                inspectedWord = "",
                inspectedRoot = null
            )
        }
        viewModelScope.launch {
            val local = withContext(Dispatchers.IO) { db.getSurahVerses(meta.number) }
            if (local.isNotEmpty() && !forceRemoteRefresh) {
                _uiState.update { it.copy(surahVerses = local, isLoadingSurah = false) }
                return@launch
            }
            _uiState.update { it.copy(surahVerses = local, isLoadingSurah = true) }
            val res = QuranApiClient.fetchSurahWithTafsir(meta.number, _uiState.value.tafsirEdition)
            if (res.isSuccess) {
                val fetched = res.getOrThrow()
                withContext(Dispatchers.IO) {
                    db.upsertSurahVerses(fetched)
                    refreshLocal()
                }
                val reloaded = withContext(Dispatchers.IO) { db.getSurahVerses(meta.number) }
                _uiState.update { it.copy(surahVerses = reloaded, isLoadingSurah = false) }
                showBanner("CACHED SURAH ${meta.englishName.uppercase()} OFFLINE")
            } else {
                _uiState.update { it.copy(isLoadingSurah = false) }
                showBanner("ONLINE FETCH FAILED: ${res.exceptionOrNull()?.message ?: "OFFLINE"}")
            }
        }
    }

    fun selectTafsirEdition(edition: TafsirEdition) {
        _uiState.update { it.copy(tafsirEdition = edition) }
        val current = _uiState.value.openedSurah ?: return
        openSurah(current, forceRemoteRefresh = true)
    }

    fun closeReader() {
        _uiState.update {
            it.copy(openedSurah = null, openedWork = null, inspectedWord = "", inspectedRoot = null)
        }
    }

    fun openWork(work: ClassicalWork) {
        _uiState.update {
            it.copy(openedWork = work, openedSurah = null, inspectedWord = "", inspectedRoot = null)
        }
    }

    fun inspectArabicWord(word: String) {
        val root = RootWeaveLexicon.lookupWord(word)
        _uiState.update { it.copy(inspectedWord = word, inspectedRoot = root) }
    }

    fun clearInspectedWord() {
        _uiState.update { it.copy(inspectedWord = "", inspectedRoot = null) }
    }

    fun toggleTranslation() = _uiState.update { it.copy(showTranslation = !it.showTranslation) }
    fun toggleTafsir() = _uiState.update { it.copy(showTafsir = !it.showTafsir) }
    fun toggleDarkInk() = _uiState.update { it.copy(darkInk = !it.darkInk) }
    fun setTextInputActive(active: Boolean) = _uiState.update { it.copy(isTextInputActive = active) }
    fun emitHardwarePage(action: HardwarePageAction) { _hardwareEvents.tryEmit(action) }

    fun saveTadabburNote(verse: VerseItem, note: String) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                db.saveTadabburNote(verse.verseKey, note)
                refreshLocal()
            }
            val surah = _uiState.value.openedSurah
            if (surah != null) {
                val updated = withContext(Dispatchers.IO) { db.getSurahVerses(surah.number) }
                _uiState.update { it.copy(surahVerses = updated) }
            }
            if (note.isNotBlank()) {
                val md = buildString {
                    appendLine("> **Verse:** ${verse.verseKey}")
                    appendLine()
                    appendLine("## Arabic")
                    appendLine(verse.arabicUthmani)
                    appendLine()
                    appendLine("## Translation")
                    appendLine(verse.englishTranslation)
                    if (verse.tafsirText.isNotBlank()) {
                        appendLine()
                        appendLine("## Tafsir")
                        appendLine(verse.tafsirText)
                    }
                    appendLine()
                    appendLine("## Tadabbur Reflection")
                    appendLine(note.trim())
                }
                val res = MarkdownVault.saveMarkdownNote(
                    context = getApplication(),
                    subFolder = "tadabbur",
                    slug = "surah-${verse.verseKey.replace(':', '-')}",
                    title = "Tadabbur ${verse.verseKey}",
                    tags = listOf("bayan", "tadabbur", "quran"),
                    bodyMarkdown = md
                )
                showBanner(if (res.isSuccess) "NOTE EXPORTED TO ${res.getOrThrow()}" else "NOTE SAVED LOCALLY")
            }
        }
    }

    fun importLocalText(fileName: String, rawText: String) {
        if (rawText.isBlank()) return
        viewModelScope.launch {
            val cleanTitle = fileName.substringBeforeLast('.').ifBlank { "Imported Classical Text" }
            val lines = rawText.split("\n\n").map { it.trim() }.filter { it.isNotEmpty() }
            val arabicPart = lines.filter { EInkPaginator.containsArabic(it) }.joinToString("\n\n")
            val englishPart = lines.filterNot { EInkPaginator.containsArabic(it) }.joinToString("\n\n")
            val work = ClassicalWork(
                id = "local_${System.currentTimeMillis()}",
                author = "Local Boox Import",
                title = cleanTitle,
                era = "Imported File",
                arabicExcerpt = arabicPart.ifBlank { rawText.take(4000) },
                englishTranslation = englishPart,
                commentary = "Imported from local storage. Tap any Arabic word to inspect its triliteral root.",
                isLocalImport = true
            )
            withContext(Dispatchers.IO) {
                db.saveLocalWork(work)
                refreshLocal()
            }
            openWork(work)
            showBanner("IMPORTED: ${cleanTitle.uppercase()}")
        }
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
