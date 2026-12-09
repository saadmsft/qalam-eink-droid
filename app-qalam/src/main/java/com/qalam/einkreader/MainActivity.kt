package com.qalam.einkreader

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.lifecycle.lifecycleScope
import com.qalam.core.eink.components.CleanInkFlashOverlay
import com.qalam.core.eink.components.EInkDivider
import com.qalam.core.eink.hardware.BooxKeyDispatcher
import com.qalam.core.eink.theme.LocalEInkColors
import com.qalam.core.eink.theme.QalamEInkTheme
import com.qalam.einkreader.model.Article
import com.qalam.einkreader.ui.DownloadedBookEvent
import com.qalam.einkreader.ui.MainTab
import com.qalam.einkreader.ui.MainViewModel
import com.qalam.einkreader.ui.screens.ArticleReaderScreen
import com.qalam.einkreader.ui.screens.SourcesConfigScreen
import com.qalam.einkreader.ui.screens.StreamScreen
import com.qalam.einkreader.ui.screens.TodayBriefScreen
import com.qalam.einkreader.ui.screens.VaultScreen
import kotlinx.coroutines.launch
import java.io.File

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    private val opmlPickerLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            }.getOrNull()?.let { xml ->
                viewModel.importOpmlXml(xml)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handleIncomingShareIntent(intent)

        setContent {
            val state by viewModel.uiState.collectAsState()

            QalamEInkTheme(darkInk = state.settings.darkInk) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(LocalEInkColors.current.paper)
                        .systemBarsPadding()
                ) {
                    val opened = state.openedArticle
                    if (opened != null) {
                        BackHandler { viewModel.closeArticle() }
                        val inBrief = state.dailyBrief.any { it.id == opened.id }
                        ArticleReaderScreen(
                            article = opened,
                            settings = state.settings,
                            isFetchingFull = state.isFetchingFullArticle,
                            fetchError = state.fullArticleError,
                            isPartOfDailyBrief = inBrief,
                            byoAiConfigured = state.byoAiConfig.isConfigured,
                            aiDigestText = state.aiDigestText,
                            isGeneratingAiDigest = state.isGeneratingAiDigest,
                            hardwareEvents = viewModel.hardwarePageEvents,
                            onBack = { viewModel.closeArticle() },
                            onFetchFull = { viewModel.fetchFullTextForOpenedArticle() },
                            onGenerateAiDigest = { viewModel.generateByoAiDigest() },
                            onExportToVault = { viewModel.exportOpenedArticleToVault() },
                            onToggleSave = { viewModel.toggleArticleSaved(opened.id, opened.isSaved) },
                            onCompleteAndNext = { viewModel.completeAndAdvanceBrief(opened.id) },
                            onMarkRead = { viewModel.markArticleRead(opened.id, true) },
                            onProgressChanged = { p -> viewModel.updateArticleProgress(opened.id, p) },
                            onSaveNote = { note -> viewModel.saveMarginNote(opened.id, note) },
                            onUpdateSettings = { viewModel.updateSettings(it) },
                            onOpenInBrowser = { url -> openExternalUrl(url) },
                            onShareArticle = { art -> shareArticle(art) },
                            onCleanInk = { viewModel.triggerCleanInkFlash() },
                            onTextInputFocus = { viewModel.setTextInputActive(it) }
                        )
                    } else {
                        if (state.activeTab == MainTab.VAULT && state.opdsState.activeCatalog != null) {
                            BackHandler { viewModel.popOpdsPage() }
                        }

                        Column(modifier = Modifier.fillMaxSize()) {
                            Box(modifier = Modifier.weight(1f)) {
                                when (state.activeTab) {
                                    MainTab.TODAY -> TodayBriefScreen(
                                        state = state,
                                        hardwareEvents = viewModel.hardwarePageEvents,
                                        onSync = { viewModel.syncAllFeeds() },
                                        onRecurate = { viewModel.recurateDailyBrief() },
                                        onPrefetchOffline = { viewModel.prefetchTodayOffline() },
                                        onCleanInk = { viewModel.triggerCleanInkFlash() },
                                        onOpenArticle = { viewModel.openArticle(it) },
                                        onToggleSave = { viewModel.toggleArticleSaved(it.id, it.isSaved) },
                                        onToggleRead = { viewModel.markArticleRead(it.id, !it.isRead) }
                                    )

                                    MainTab.STREAM -> StreamScreen(
                                        state = state,
                                        hardwareEvents = viewModel.hardwarePageEvents,
                                        onTextInputFocus = { viewModel.setTextInputActive(it) },
                                        onOpenArticle = { viewModel.openArticle(it) },
                                        onToggleSave = { viewModel.toggleArticleSaved(it.id, it.isSaved) },
                                        onToggleRead = { viewModel.markArticleRead(it.id, !it.isRead) },
                                        onSync = { viewModel.syncAllFeeds() }
                                    )

                                    MainTab.VAULT -> VaultScreen(
                                        state = state,
                                        hardwareEvents = viewModel.hardwarePageEvents,
                                        onTextInputFocus = { viewModel.setTextInputActive(it) },
                                        onOpenArticle = { viewModel.openArticle(it) },
                                        onToggleSave = { viewModel.toggleArticleSaved(it.id, it.isSaved) },
                                        onToggleRead = { viewModel.markArticleRead(it.id, !it.isRead) },
                                        onOpenOpdsCatalog = { viewModel.openOpdsCatalog(it) },
                                        onNavigateOpdsUrl = { viewModel.navigateOpdsUrl(it) },
                                        onSearchOpds = { viewModel.searchOpdsCatalog(it) },
                                        onPopOpds = { viewModel.popOpdsPage() },
                                        onCloseOpds = { viewModel.closeOpdsBrowser() },
                                        onDownloadOpdsBook = { title, link -> viewModel.downloadOpdsBook(title, link) },
                                        onOpenDownloadedBook = { dl -> openDownloadedBook(dl) },
                                        onAddCustomOpds = { n, u, p, usr, pwd -> viewModel.addCustomOpds(n, u, p, usr, pwd) },
                                        onUpdateOpdsCredentials = { id, usr, pwd -> viewModel.updateOpdsCredentials(id, usr, pwd) },
                                        onOpenPortalReader = { portal -> viewModel.openWebPortalInReader(portal) },
                                        onOpenUrlInBrowser = { url -> openExternalUrl(url) }
                                    )

                                    MainTab.SOURCES -> SourcesConfigScreen(
                                        state = state,
                                        hardwareEvents = viewModel.hardwarePageEvents,
                                        onTextInputFocus = { viewModel.setTextInputActive(it) },
                                        onToggleFeed = { id, en -> viewModel.toggleFeedEnabled(id, en) },
                                        onToggleDomain = { dom, en -> viewModel.toggleDomainEnabled(dom, en) },
                                        onAddCustomFeed = { n, u, d -> viewModel.addCustomFeed(n, u, d) },
                                        onDeleteFeed = { id -> viewModel.deleteFeed(id) },
                                        onImportOpmlClick = {
                                            opmlPickerLauncher.launch(arrayOf("text/xml", "application/xml", "text/x-opml", "*/*"))
                                        },
                                        onExportOpmlClick = { exportAndShareOpml() },
                                        onUpdateSettings = { viewModel.updateSettings(it) },
                                        onSaveByoAiConfig = { viewModel.updateByoAiConfig(it) },
                                        onRecurateBrief = {
                                            viewModel.recurateDailyBrief()
                                            viewModel.selectTab(MainTab.TODAY)
                                        },
                                        onSyncNow = { viewModel.syncAllFeeds() },
                                        onCleanInk = { viewModel.triggerCleanInkFlash() }
                                    )
                                }
                            }

                            QalamBottomDock(
                                activeTab = state.activeTab,
                                onSelectTab = { viewModel.selectTab(it) }
                            )
                        }
                    }

                    CleanInkFlashOverlay(phase = state.cleanInkPhase)
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingShareIntent(intent)
    }

    private fun handleIncomingShareIntent(intent: Intent?) {
        if (intent?.action == Intent.ACTION_SEND && intent.type == "text/plain") {
            val shared = intent.getStringExtra(Intent.EXTRA_TEXT)
            if (!shared.isNullOrBlank()) {
                viewModel.clipSharedText(shared)
            }
        }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val state = viewModel.uiState.value
        val consumed = BooxKeyDispatcher.handleKeyEvent(
            event = event,
            isTextInputActive = state.isTextInputActive,
            invertButtons = state.settings.invertHardwareButtons,
            onPageAction = { viewModel.emitHardwarePage(it) }
        )
        return if (consumed) true else super.dispatchKeyEvent(event)
    }

    private fun openExternalUrl(url: String) {
        runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
            .onFailure { viewModel.showBanner("NO BROWSER AVAILABLE FOR URL") }
    }

    private fun openDownloadedBook(dl: DownloadedBookEvent) {
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(dl.uri, dl.mimeType)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(Intent.createChooser(intent, "Open in NeoReader"))
        }.onFailure {
            viewModel.showBanner("SAVED IN ${dl.displayPath} — OPEN VIA BOOX LIBRARY")
        }
    }

    private fun shareArticle(article: Article) {
        val text = buildString {
            appendLine(article.title)
            appendLine("${article.feedName} — ${article.link}")
            if (article.marginNote.isNotBlank()) {
                appendLine()
                appendLine("Note: ${article.marginNote}")
            }
        }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, article.title)
            putExtra(Intent.EXTRA_TEXT, text)
        }
        startActivity(Intent.createChooser(intent, "Share Article"))
    }

    private fun exportAndShareOpml() {
        lifecycleScope.launch {
            runCatching {
                val opml = viewModel.exportOpmlXml()
                val exportDir = File(cacheDir, "exports").apply { mkdirs() }
                val file = File(exportDir, "qalam-feeds.opml")
                file.writeText(opml, Charsets.UTF_8)
                val uri = FileProvider.getUriForFile(this@MainActivity, "$packageName.fileprovider", file)
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/xml"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    putExtra(Intent.EXTRA_SUBJECT, "QALAM E-Ink Feeds OPML")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                startActivity(Intent.createChooser(intent, "Export OPML"))
            }.onFailure {
                viewModel.showBanner("OPML EXPORT ERROR: ${it.message}")
            }
        }
    }
}

@Composable
private fun QalamBottomDock(
    activeTab: MainTab,
    onSelectTab: (MainTab) -> Unit
) {
    val c = LocalEInkColors.current
    Column(modifier = Modifier.fillMaxWidth()) {
        EInkDivider(thickness = 2.dp)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(c.paper),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            MainTab.entries.forEachIndexed { idx, tab ->
                val selected = tab == activeTab
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .background(if (selected) c.invertedBg else c.paper)
                        .then(if (idx > 0) Modifier.border(0.5.dp, c.borderStrong) else Modifier)
                        .clickable { onSelectTab(tab) }
                        .padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "${tab.glyph} ${tab.label}",
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 12.sp,
                        letterSpacing = 0.8.sp,
                        color = if (selected) c.invertedText else c.ink
                    )
                }
            }
        }
    }
}
