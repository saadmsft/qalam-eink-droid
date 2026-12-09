package com.qalam.waraq.ui

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.qalam.core.eink.ai.ByoAiConfig
import com.qalam.core.eink.ai.ByoAiConfigStore
import com.qalam.core.eink.ai.FoundryAiClient
import com.qalam.core.eink.hardware.HardwarePageAction
import com.qalam.core.eink.vault.MarkdownVault
import com.qalam.waraq.network.TechnicalDocument
import com.qalam.waraq.network.WaraqClients
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class WaraqTab(val label: String, val glyph: String) {
    HF_PAPERS("HF PAPERS", "◈"),
    ARXIV("ARXIV", "≡"),
    SPECS("SPECS", "▣"),
    CONFIG("CONFIG", "⚙")
}

data class DownloadedPdfInfo(
    val uri: Uri,
    val displayPath: String,
    val title: String
)

data class WaraqUiState(
    val activeTab: WaraqTab = WaraqTab.HF_PAPERS,
    val hfPapers: List<TechnicalDocument> = emptyList(),
    val arxivPapers: List<TechnicalDocument> = emptyList(),
    val arxivCategory: String = "cs.AI",
    val specs: List<TechnicalDocument> = WaraqClients.starterSpecs,
    val openedDoc: TechnicalDocument? = null,
    val isLoadingList: Boolean = false,
    val isReflowing: Boolean = false,
    val isDownloadingPdf: Boolean = false,
    val lastDownloadedPdf: DownloadedPdfInfo? = null,
    val aiCritique: String = "",
    val isGeneratingAi: Boolean = false,
    val reviewNote: String = "",
    val githubPat: String = "",
    val byoAiConfig: ByoAiConfig = ByoAiConfig(),
    val darkInk: Boolean = false,
    val fontSizeSp: Int = 18,
    val cleanInkPhase: Int = 0,
    val banner: String = "",
    val isTextInputActive: Boolean = false
)

class WaraqViewModel(application: Application) : AndroidViewModel(application) {

    private val prefs = application.getSharedPreferences("waraq_prefs", Context.MODE_PRIVATE)
    private val aiStore = ByoAiConfigStore(application)

    private val _uiState = MutableStateFlow(
        WaraqUiState(
            githubPat = prefs.getString("github_pat", "") ?: "",
            byoAiConfig = aiStore.load(),
            darkInk = prefs.getBoolean("dark_ink", false),
            fontSizeSp = prefs.getInt("font_size", 18)
        )
    )
    val uiState: StateFlow<WaraqUiState> = _uiState.asStateFlow()

    private val _hardwareEvents = MutableSharedFlow<HardwarePageAction>(extraBufferCapacity = 4)
    val hardwareEvents: SharedFlow<HardwarePageAction> = _hardwareEvents.asSharedFlow()

    init {
        loadHuggingFacePapers()
    }

    fun selectTab(tab: WaraqTab) {
        _uiState.update { it.copy(activeTab = tab, openedDoc = null, aiCritique = "") }
        if (tab == WaraqTab.ARXIV && _uiState.value.arxivPapers.isEmpty()) {
            loadArxiv(_uiState.value.arxivCategory, "")
        } else if (tab == WaraqTab.HF_PAPERS && _uiState.value.hfPapers.isEmpty()) {
            loadHuggingFacePapers()
        }
    }

    fun loadHuggingFacePapers() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingList = true) }
            val res = WaraqClients.fetchHuggingFaceDailyPapers()
            _uiState.update {
                if (res.isSuccess) {
                    it.copy(hfPapers = res.getOrThrow(), isLoadingList = false)
                } else {
                    it.copy(isLoadingList = false, banner = "HF PAPERS: ${res.exceptionOrNull()?.message}")
                }
            }
        }
    }

    fun loadArxiv(category: String, query: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(arxivCategory = category, isLoadingList = true) }
            val res = WaraqClients.fetchArxivPapers(category, query)
            _uiState.update {
                if (res.isSuccess) {
                    it.copy(arxivPapers = res.getOrThrow(), isLoadingList = false)
                } else {
                    it.copy(isLoadingList = false, banner = "ARXIV: ${res.exceptionOrNull()?.message}")
                }
            }
        }
    }

    fun openDocument(doc: TechnicalDocument) {
        _uiState.update {
            it.copy(
                openedDoc = doc,
                isReflowing = false,
                aiCritique = "",
                reviewNote = ""
            )
        }
        if (!doc.isReflowed) {
            if (doc.arxivId.isNotBlank()) {
                reflowOpenedArxivPaper()
            } else if (doc.sourceUrl.startsWith("http")) {
                loadSpecUrl(doc.sourceUrl, doc.title, openImmediately = true)
            }
        }
    }

    fun closeDocument() {
        _uiState.update { it.copy(openedDoc = null, aiCritique = "", isReflowing = false) }
    }

    fun reflowOpenedArxivPaper() {
        val doc = _uiState.value.openedDoc ?: return
        if (doc.arxivId.isBlank()) return
        viewModelScope.launch {
            _uiState.update { it.copy(isReflowing = true) }
            val res = WaraqClients.reflowArxivPaper(doc)
            if (res.isSuccess) {
                val updated = res.getOrThrow()
                _uiState.update { it.copy(openedDoc = updated, isReflowing = false) }
                showBanner("REFLOWED FULL HTML PAPER FOR E-INK")
            } else {
                _uiState.update { it.copy(isReflowing = false) }
                showBanner(res.exceptionOrNull()?.message ?: "HTML REFLOW UNAVAILABLE — USE PDF")
            }
        }
    }

    fun downloadPdf(doc: TechnicalDocument) {
        viewModelScope.launch {
            _uiState.update { it.copy(isDownloadingPdf = true, banner = "DOWNLOADING PDF: ${doc.arxivId}...") }
            val res = WaraqClients.downloadPaperPdf(getApplication(), doc)
            if (res.isSuccess) {
                val (uri, path) = res.getOrThrow()
                _uiState.update {
                    it.copy(
                        isDownloadingPdf = false,
                        lastDownloadedPdf = DownloadedPdfInfo(uri, path, doc.title),
                        banner = "PDF SAVED: $path"
                    )
                }
            } else {
                _uiState.update {
                    it.copy(isDownloadingPdf = false, banner = "PDF ERROR: ${res.exceptionOrNull()?.message}")
                }
            }
        }
    }

    fun loadSpecUrl(url: String, title: String = "", openImmediately: Boolean = true) {
        if (url.isBlank()) return
        viewModelScope.launch {
            _uiState.update { it.copy(isReflowing = true) }
            val res = WaraqClients.fetchMarkdownSpec(url, title, _uiState.value.githubPat)
            if (res.isSuccess) {
                val fetched = res.getOrThrow()
                _uiState.update { state ->
                    val mergedSpecs = (listOf(fetched) + state.specs.filterNot { it.sourceUrl == fetched.sourceUrl })
                    state.copy(
                        specs = mergedSpecs,
                        openedDoc = if (openImmediately) fetched else state.openedDoc,
                        isReflowing = false
                    )
                }
                showBanner("SPEC LOADED: ${fetched.title.uppercase().take(32)}")
            } else {
                _uiState.update { it.copy(isReflowing = false) }
                showBanner("SPEC ERROR: ${res.exceptionOrNull()?.message}")
            }
        }
    }

    fun generateFoundryCritique() {
        val doc = _uiState.value.openedDoc ?: return
        val cfg = _uiState.value.byoAiConfig
        if (!cfg.isConfigured) {
            showBanner("CONFIGURE BYO FOUNDRY AI IN CONFIG TAB")
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isGeneratingAi = true, aiCritique = "") }
            val res = FoundryAiClient.chatCompletion(
                config = cfg,
                systemPrompt = "You are a principal AI Systems Architect at Microsoft. Provide a sharp, structured architectural critique of this paper/spec with 4 headings: PROBLEM, CORE MECHANISM, PRODUCTION TRADE-OFFS, and AZURE/FOUNDRY APPLICABILITY.",
                userPrompt = "Title: ${doc.title}\nAuthors: ${doc.authors}\n\n${doc.bodyMarkdown.ifBlank { doc.summary }}"
            )
            _uiState.update {
                if (res.isSuccess) it.copy(isGeneratingAi = false, aiCritique = res.getOrThrow())
                else it.copy(isGeneratingAi = false, banner = "AI CRITIQUE: ${res.exceptionOrNull()?.message}")
            }
        }
    }

    fun exportToMarkdownVault(note: String) {
        val doc = _uiState.value.openedDoc ?: return
        viewModelScope.launch {
            val md = buildString {
                appendLine("> **Authors:** ${doc.authors}")
                if (doc.arxivId.isNotBlank()) appendLine("> **arXiv ID:** ${doc.arxivId}")
                if (doc.pdfUrl.isNotBlank()) appendLine("> **PDF:** ${doc.pdfUrl}")
                appendLine()
                if (note.isNotBlank()) {
                    appendLine("## Architect Review Note")
                    appendLine(note.trim())
                    appendLine()
                }
                if (_uiState.value.aiCritique.isNotBlank()) {
                    appendLine("## Foundry AI Critique")
                    appendLine(_uiState.value.aiCritique)
                    appendLine()
                }
                appendLine("## Summary")
                appendLine(doc.summary)
            }
            val res = MarkdownVault.saveMarkdownNote(
                context = getApplication(),
                subFolder = "papers",
                slug = doc.arxivId.ifBlank { doc.title },
                title = doc.title,
                tags = listOf("waraq", doc.origin.name.lowercase()),
                sourceUrl = doc.sourceUrl,
                bodyMarkdown = md
            )
            _uiState.update { it.copy(reviewNote = note) }
            showBanner(if (res.isSuccess) "SAVED TO ${res.getOrThrow()}" else "VAULT ERROR")
        }
    }

    fun saveConfig(pat: String, aiCfg: ByoAiConfig) {
        prefs.edit().putString("github_pat", pat.trim()).apply()
        aiStore.save(aiCfg)
        _uiState.update { it.copy(githubPat = pat.trim(), byoAiConfig = aiCfg) }
        showBanner("WARAQ CONFIG SAVED")
    }

    fun adjustFontSize(delta: Int) {
        val next = (_uiState.value.fontSizeSp + delta).coerceIn(14, 26)
        prefs.edit().putInt("font_size", next).apply()
        _uiState.update { it.copy(fontSizeSp = next) }
    }

    fun toggleDarkInk() {
        val next = !_uiState.value.darkInk
        prefs.edit().putBoolean("dark_ink", next).apply()
        _uiState.update { it.copy(darkInk = next) }
    }

    fun setTextInputActive(active: Boolean) = _uiState.update { it.copy(isTextInputActive = active) }
    fun emitHardwarePage(action: HardwarePageAction) { _hardwareEvents.tryEmit(action) }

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
            delay(4500)
            _uiState.update { if (it.banner == msg) it.copy(banner = "") else it }
        }
    }
}
