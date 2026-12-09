package com.qalam.einkreader.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.qalam.core.eink.ai.ByoAiConfig
import com.qalam.core.eink.ai.ByoAiConfigStore
import com.qalam.core.eink.ai.FoundryAiClient
import com.qalam.core.eink.hardware.HardwarePageAction
import com.qalam.einkreader.QalamApplication
import com.qalam.einkreader.domain.DateFormatter
import com.qalam.einkreader.model.Article
import com.qalam.einkreader.model.DailyBriefStats
import com.qalam.einkreader.model.DomainPillar
import com.qalam.einkreader.model.FeedSource
import com.qalam.einkreader.model.OpdsAcquisitionLink
import com.qalam.einkreader.model.OpdsCatalog
import com.qalam.einkreader.model.OpdsPage
import com.qalam.einkreader.model.ReaderSettings
import com.qalam.einkreader.model.SyncProgress
import com.qalam.einkreader.model.WebPortal
import com.qalam.einkreader.network.OpdsClient
import com.qalam.einkreader.worker.DailySyncWorker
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

enum class MainTab(val label: String, val glyph: String) {
    TODAY("TODAY", "◈"),
    STREAM("STREAM", "≡"),
    VAULT("VAULT", "▣"),
    SOURCES("CONFIG", "⚙")
}

data class DownloadedBookEvent(
    val uri: Uri,
    val mimeType: String,
    val displayPath: String,
    val title: String
)

data class OpdsBrowserState(
    val activeCatalog: OpdsCatalog? = null,
    val pageStack: List<OpdsPage> = emptyList(),
    val isLoading: Boolean = false,
    val error: String = "",
    val downloadBanner: String = "",
    val lastDownload: DownloadedBookEvent? = null
) {
    val currentPage: OpdsPage? get() = pageStack.lastOrNull()
}

data class QalamUiState(
    val activeTab: MainTab = MainTab.TODAY,
    val openedArticle: Article? = null,
    val isFetchingFullArticle: Boolean = false,
    val fullArticleError: String = "",
    val aiDigestText: String = "",
    val isGeneratingAiDigest: Boolean = false,
    val dailyBrief: List<Article> = emptyList(),
    val streamArticles: List<Article> = emptyList(),
    val savedArticles: List<Article> = emptyList(),
    val feeds: List<FeedSource> = emptyList(),
    val opdsCatalogs: List<OpdsCatalog> = emptyList(),
    val webPortals: List<WebPortal> = emptyList(),
    val stats: DailyBriefStats = DailyBriefStats(),
    val settings: ReaderSettings = ReaderSettings(),
    val byoAiConfig: ByoAiConfig = ByoAiConfig(),
    val syncProgress: SyncProgress = SyncProgress(),
    val opdsState: OpdsBrowserState = OpdsBrowserState(),
    val cleanInkPhase: Int = 0,
    val hudBanner: String = "",
    val isTextInputActive: Boolean = false
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as QalamApplication
    private val repo = app.repository
    private val db = app.database
    private val prefs = app.preferences
    private val aiStore = ByoAiConfigStore(application)

    private val _uiState = MutableStateFlow(
        QalamUiState(
            settings = prefs.loadSettings(),
            byoAiConfig = aiStore.load()
        )
    )
    val uiState: StateFlow<QalamUiState> = _uiState.asStateFlow()

    private val _hardwarePageEvents = MutableSharedFlow<HardwarePageAction>(extraBufferCapacity = 4)
    val hardwarePageEvents: SharedFlow<HardwarePageAction> = _hardwarePageEvents.asSharedFlow()

    init {
        viewModelScope.launch {
            repo.syncProgress.collect { progress ->
                _uiState.update { it.copy(syncProgress = progress) }
            }
        }
        bootstrap()
    }

    private fun bootstrap() {
        viewModelScope.launch {
            repo.ensureSeeded()
            refreshLocalData()
            if (_uiState.value.stats.totalArticles == 0) {
                syncAllFeeds(forceRecurate = true)
            } else if (_uiState.value.dailyBrief.isEmpty()) {
                repo.curateBriefForToday()
                refreshLocalData()
            }
        }
    }

    fun refreshLocalData() {
        viewModelScope.launch {
            val todayKey = DateFormatter.todayKey()
            val (brief, stream, saved, feeds, opds, portals, stats) = withContext(Dispatchers.IO) {
                Septuple(
                    db.getDailyBriefArticles(todayKey),
                    db.getRecentArticles(limit = 500),
                    db.getSavedArticles(),
                    db.getAllFeeds(),
                    db.getAllOpdsCatalogs(),
                    db.getAllWebPortals(),
                    repo.loadStats()
                )
            }
            _uiState.update { current ->
                val refreshedOpened = current.openedArticle?.let { open ->
                    if (open.id.startsWith("portal_")) open
                    else brief.firstOrNull { it.id == open.id }
                        ?: stream.firstOrNull { it.id == open.id }
                        ?: saved.firstOrNull { it.id == open.id }
                        ?: open
                }
                current.copy(
                    dailyBrief = brief,
                    streamArticles = stream,
                    savedArticles = saved,
                    feeds = feeds,
                    opdsCatalogs = opds,
                    webPortals = portals,
                    stats = stats,
                    openedArticle = refreshedOpened
                )
            }
        }
    }

    fun selectTab(tab: MainTab) {
        _uiState.update { it.copy(activeTab = tab, openedArticle = null, aiDigestText = "") }
    }

    fun setTextInputActive(active: Boolean) {
        _uiState.update { it.copy(isTextInputActive = active) }
    }

    fun emitHardwarePage(action: HardwarePageAction) {
        _hardwarePageEvents.tryEmit(action)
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

    fun showBanner(message: String) {
        _uiState.update { it.copy(hudBanner = message) }
        viewModelScope.launch {
            delay(4500)
            _uiState.update { if (it.hudBanner == message) it.copy(hudBanner = "") else it }
        }
    }

    // ---- Share-Sheet Clipper ----

    fun clipSharedText(sharedText: String) {
        viewModelScope.launch {
            showBanner("CLIPPING SHARED LINK FOR E-INK...")
            val res = repo.clipSharedUrl(sharedText)
            if (res.isSuccess) {
                val article = res.getOrThrow()
                refreshLocalData()
                openArticle(article)
                showBanner("CLIPPED & STARRED OFFLINE")
            } else {
                showBanner("CLIP FAILED: ${res.exceptionOrNull()?.message ?: "INVALID URL"}")
            }
        }
    }

    // ---- Markdown Vault & BYO Foundry AI ----

    fun exportOpenedArticleToVault() {
        val article = _uiState.value.openedArticle ?: return
        val digest = _uiState.value.aiDigestText
        viewModelScope.launch {
            val res = repo.exportArticleToVault(article, digest)
            if (res.isSuccess) {
                showBanner("VAULT SAVED: ${res.getOrThrow()}")
            } else {
                showBanner("VAULT ERROR: ${res.exceptionOrNull()?.message}")
            }
        }
    }

    fun updateByoAiConfig(config: ByoAiConfig) {
        aiStore.save(config)
        _uiState.update { it.copy(byoAiConfig = config) }
        showBanner(if (config.isConfigured) "BYO FOUNDRY AI SAVED" else "BYO AI CONFIG UPDATED")
    }

    fun generateByoAiDigest() {
        val article = _uiState.value.openedArticle ?: return
        val cfg = _uiState.value.byoAiConfig
        if (!cfg.isConfigured) {
            showBanner("CONFIGURE BYO FOUNDRY AI IN CONFIG → BOOX & BRIEF")
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isGeneratingAiDigest = true, aiDigestText = "") }
            val res = FoundryAiClient.chatCompletion(
                config = cfg,
                systemPrompt = "You are a concise briefing assistant for a Microsoft AI Architect interested in Islam and Sufism. Summarize the article in 4 crisp bullet points: core insight, practical implication, and subtle nuance. Plain text only.",
                userPrompt = "Title: ${article.title}\nSource: ${article.feedName}\n\n${article.bestBodyText}"
            )
            _uiState.update {
                if (res.isSuccess) {
                    it.copy(isGeneratingAiDigest = false, aiDigestText = res.getOrThrow())
                } else {
                    it.copy(
                        isGeneratingAiDigest = false,
                        fullArticleError = "AI DIGEST: ${res.exceptionOrNull()?.message}"
                    )
                }
            }
        }
    }

    // ---- Sync & Daily Brief ----

    fun syncAllFeeds(forceRecurate: Boolean = false) {
        if (_uiState.value.syncProgress.isRunning) return
        viewModelScope.launch {
            val result = repo.syncAllEnabledFeeds(forceRecuratedBrief = forceRecurate)
            refreshLocalData()
            if (result.statusBanner.isNotBlank()) showBanner(result.statusBanner)
        }
    }

    fun recurateDailyBrief() {
        viewModelScope.launch {
            repo.curateBriefForToday(incrementShuffle = true)
            refreshLocalData()
            showBanner("FRESH DAILY EDITION CURATED")
            if (_uiState.value.settings.autoPrefetchOffline) {
                repo.prefetchDailyBriefOffline()
                refreshLocalData()
            }
        }
    }

    fun prefetchTodayOffline() {
        if (_uiState.value.syncProgress.isRunning) return
        viewModelScope.launch {
            repo.prefetchDailyBriefOffline()
            refreshLocalData()
            showBanner("TODAY'S BRIEF CACHED FOR OFFLINE E-INK READING")
        }
    }

    // ---- Article Reader & Actions ----

    fun openArticle(article: Article) {
        _uiState.update {
            it.copy(
                openedArticle = article,
                fullArticleError = "",
                isFetchingFullArticle = false,
                aiDigestText = "",
                isGeneratingAiDigest = false
            )
        }
        if (!article.isFullFetched && article.bestBodyText.length < 950 && article.link.startsWith("http")) {
            fetchFullTextForOpenedArticle()
        }
    }

    fun closeArticle() {
        _uiState.update {
            it.copy(
                openedArticle = null,
                fullArticleError = "",
                isFetchingFullArticle = false,
                aiDigestText = ""
            )
        }
        refreshLocalData()
    }

    fun fetchFullTextForOpenedArticle() {
        val current = _uiState.value.openedArticle ?: return
        if (current.id.startsWith("portal_")) return
        viewModelScope.launch {
            _uiState.update { it.copy(isFetchingFullArticle = true, fullArticleError = "") }
            val result = repo.fetchFullArticle(current)
            if (result.isSuccess) {
                val updated = result.getOrThrow()
                _uiState.update {
                    it.copy(openedArticle = updated, isFetchingFullArticle = false, fullArticleError = "")
                }
                refreshLocalData()
            } else {
                _uiState.update {
                    it.copy(
                        isFetchingFullArticle = false,
                        fullArticleError = "READER FETCH: ${result.exceptionOrNull()?.message ?: "UNAVAILABLE"}"
                    )
                }
            }
        }
    }

    fun openWebPortalInReader(portal: WebPortal) {
        viewModelScope.launch {
            showBanner("EXTRACTING ${portal.name.uppercase()}...")
            val result = repo.fetchWebPortalAsArticle(portal)
            if (result.isSuccess) {
                _uiState.update {
                    it.copy(openedArticle = result.getOrThrow(), isFetchingFullArticle = false, fullArticleError = "")
                }
            } else {
                showBanner("EXTRACT FAILED: ${result.exceptionOrNull()?.message ?: "ERROR"} — TRY BROWSER")
            }
        }
    }

    fun markArticleRead(articleId: String, isRead: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            if (!articleId.startsWith("portal_")) {
                db.markRead(articleId, isRead)
                if (isRead) prefs.recordReadingActivityToday()
            }
            refreshLocalData()
        }
    }

    fun toggleArticleSaved(articleId: String, currentSaved: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            if (!articleId.startsWith("portal_")) {
                db.toggleSaved(articleId, !currentSaved)
            }
            refreshLocalData()
        }
    }

    fun updateArticleProgress(articleId: String, progress: Float) {
        if (articleId.startsWith("portal_")) return
        viewModelScope.launch(Dispatchers.IO) {
            db.updateReadProgress(articleId, progress)
            if (progress >= 0.92f) prefs.recordReadingActivityToday()
        }
    }

    fun saveMarginNote(articleId: String, note: String) {
        if (articleId.startsWith("portal_")) return
        viewModelScope.launch(Dispatchers.IO) {
            db.updateMarginNote(articleId, note)
            val updated = db.getArticleById(articleId)
            if (updated != null && note.isNotBlank()) {
                repo.exportArticleToVault(updated, _uiState.value.aiDigestText)
            }
            withContext(Dispatchers.Main) {
                _uiState.update { state ->
                    state.copy(
                        openedArticle = if (state.openedArticle?.id == articleId) updated else state.openedArticle
                    )
                }
            }
            refreshLocalData()
            showBanner("NOTE SAVED & EXPORTED TO QALAMVAULT")
        }
    }

    fun completeAndAdvanceBrief(currentArticleId: String) {
        val brief = _uiState.value.dailyBrief
        val idx = brief.indexOfFirst { it.id == currentArticleId }
        markArticleRead(currentArticleId, true)
        val nextUnread = if (idx >= 0) {
            brief.drop(idx + 1).firstOrNull { !it.isRead }
                ?: brief.firstOrNull { !it.isRead && it.id != currentArticleId }
        } else {
            brief.firstOrNull { !it.isRead && it.id != currentArticleId }
        }
        if (nextUnread != null) openArticle(nextUnread)
        else {
            closeArticle()
            showBanner("DAILY BRIEF COMPLETE — BARAKALLAHU FIK")
        }
    }

    fun updateSettings(transform: (ReaderSettings) -> ReaderSettings) {
        val next = transform(_uiState.value.settings)
        prefs.saveSettings(next)
        DailySyncWorker.schedule(app, next.backgroundSyncEnabled)
        _uiState.update { it.copy(settings = next) }
    }

    fun toggleFeedEnabled(feedId: String, enabled: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            db.setFeedEnabled(feedId, enabled)
            refreshLocalData()
        }
    }

    fun toggleDomainEnabled(domain: DomainPillar, enabled: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            db.setDomainFeedsEnabled(domain, enabled)
            refreshLocalData()
        }
    }

    fun addCustomFeed(name: String, feedUrl: String, domain: DomainPillar) {
        if (feedUrl.isBlank()) return
        viewModelScope.launch {
            repo.addCustomFeed(name, feedUrl, domain)
            refreshLocalData()
            showBanner("FEED ADDED: ${name.ifBlank { feedUrl }.uppercase()}")
        }
    }

    fun deleteFeed(feedId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            db.deleteFeed(feedId)
            refreshLocalData()
        }
    }

    fun importOpmlXml(xml: String) {
        viewModelScope.launch {
            val added = repo.importOpml(xml)
            refreshLocalData()
            showBanner("OPML IMPORTED: +$added NEW FEEDS")
        }
    }

    suspend fun exportOpmlXml(): String = repo.exportOpml()

    // ---- OPDS Browser ----

    fun openOpdsCatalog(catalog: OpdsCatalog) {
        _uiState.update {
            it.copy(opdsState = OpdsBrowserState(activeCatalog = catalog, isLoading = true))
        }
        viewModelScope.launch {
            val result = OpdsClient.fetchPage(catalog.url, catalog)
            _uiState.update { state ->
                if (result.isSuccess) {
                    state.copy(opdsState = state.opdsState.copy(pageStack = listOf(result.getOrThrow()), isLoading = false, error = ""))
                } else {
                    state.copy(opdsState = state.opdsState.copy(isLoading = false, error = result.exceptionOrNull()?.message ?: "OPDS error"))
                }
            }
        }
    }

    fun navigateOpdsUrl(url: String) {
        val catalog = _uiState.value.opdsState.activeCatalog ?: return
        _uiState.update { it.copy(opdsState = it.opdsState.copy(isLoading = true, error = "")) }
        viewModelScope.launch {
            val result = OpdsClient.fetchPage(url, catalog)
            _uiState.update { state ->
                if (result.isSuccess) {
                    state.copy(opdsState = state.opdsState.copy(pageStack = state.opdsState.pageStack + result.getOrThrow(), isLoading = false))
                } else {
                    state.copy(opdsState = state.opdsState.copy(isLoading = false, error = result.exceptionOrNull()?.message ?: "Navigation failed"))
                }
            }
        }
    }

    fun searchOpdsCatalog(query: String) {
        val template = _uiState.value.opdsState.currentPage?.searchTemplateUrl ?: return
        if (query.isBlank()) return
        navigateOpdsUrl(OpdsClient.buildSearchUrl(template, query))
    }

    fun popOpdsPage() {
        _uiState.update { state ->
            val stack = state.opdsState.pageStack
            if (stack.size <= 1) state.copy(opdsState = OpdsBrowserState())
            else state.copy(opdsState = state.opdsState.copy(pageStack = stack.dropLast(1), error = ""))
        }
    }

    fun closeOpdsBrowser() {
        _uiState.update { it.copy(opdsState = OpdsBrowserState()) }
    }

    fun downloadOpdsBook(title: String, link: OpdsAcquisitionLink) {
        val catalog = _uiState.value.opdsState.activeCatalog ?: return
        _uiState.update { it.copy(opdsState = it.opdsState.copy(downloadBanner = "DOWNLOADING ${link.label}...")) }
        viewModelScope.launch {
            val res = OpdsClient.downloadBook(app, title, link, catalog)
            if (res.isSuccess) {
                val (uri, path) = res.getOrThrow()
                val mime = if (path.endsWith(".pdf", true)) "application/pdf" else "application/epub+zip"
                _uiState.update {
                    it.copy(
                        opdsState = it.opdsState.copy(
                            downloadBanner = "SAVED: $path",
                            lastDownload = DownloadedBookEvent(uri, mime, path, title)
                        )
                    )
                }
            } else {
                _uiState.update {
                    it.copy(opdsState = it.opdsState.copy(downloadBanner = "ERROR: ${res.exceptionOrNull()?.message}"))
                }
            }
        }
    }

    fun addCustomOpds(name: String, url: String, protocol: String, username: String, password: String) {
        if (url.isBlank()) return
        viewModelScope.launch {
            repo.addCustomOpds(name, url, protocol, username, password)
            refreshLocalData()
            showBanner("OPDS CATALOG ADDED")
        }
    }

    fun updateOpdsCredentials(catalogId: String, username: String, password: String) {
        viewModelScope.launch(Dispatchers.IO) {
            db.updateOpdsCredentials(catalogId, username, password)
            refreshLocalData()
            showBanner("OPDS CREDENTIALS UPDATED")
        }
    }
}

private data class Septuple<A, B, C, D, E, F, G>(
    val a: A, val b: B, val c: C, val d: D, val e: E, val f: F, val g: G
)
