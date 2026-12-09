package com.qalam.einkreader.data

import android.content.Context
import com.qalam.einkreader.domain.DailyBriefEngine
import com.qalam.einkreader.domain.DateFormatter
import com.qalam.einkreader.domain.ExecutiveSummaryEngine
import com.qalam.einkreader.model.Article
import com.qalam.einkreader.model.DailyBriefStats
import com.qalam.einkreader.model.DomainPillar
import com.qalam.einkreader.model.FeedSource
import com.qalam.einkreader.model.OpdsCatalog
import com.qalam.einkreader.model.ReaderSettings
import com.qalam.einkreader.model.SyncProgress
import com.qalam.einkreader.model.WebPortal
import com.qalam.einkreader.network.ArticleExtractor
import com.qalam.einkreader.network.FeedParser
import com.qalam.einkreader.network.HttpClients
import com.qalam.einkreader.network.OpmlCodec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicInteger

class QalamRepository(
    private val context: Context,
    val db: QalamDatabase,
    val prefs: PreferencesStore
) {
    private val _syncProgress = MutableStateFlow(SyncProgress())
    val syncProgress: StateFlow<SyncProgress> = _syncProgress.asStateFlow()

    suspend fun ensureSeeded() = withContext(Dispatchers.IO) {
        if (!db.isSeeded()) {
            val bundled = CatalogSeeder.loadFromAssets(context)
            db.seedCatalog(bundled)
        }
    }

    suspend fun syncAllEnabledFeeds(
        forceRecuratedBrief: Boolean = false
    ): SyncProgress = withContext(Dispatchers.IO) {
        ensureSeeded()
        val enabledFeeds = db.getAllFeeds().filter { it.enabled }
        if (enabledFeeds.isEmpty()) {
            val done = SyncProgress(isRunning = false, statusBanner = "NO ENABLED FEEDS")
            _syncProgress.value = done
            return@withContext done
        }

        val total = enabledFeeds.size
        val completed = AtomicInteger(0)
        val newTotal = AtomicInteger(0)
        val failedTotal = AtomicInteger(0)

        _syncProgress.value = SyncProgress(
            isRunning = true,
            completed = 0,
            total = total,
            currentLabel = "INITIALIZING SYNC..."
        )

        val semaphore = Semaphore(permits = 8)
        val now = System.currentTimeMillis()

        coroutineScope {
            enabledFeeds.map { feed ->
                async(Dispatchers.IO) {
                    semaphore.withPermit {
                        val fetchResult = fetchSingleFeed(feed, now)
                        if (fetchResult.isSuccess) {
                            val articles = fetchResult.getOrDefault(emptyList())
                            val inserted = db.upsertFetchedArticles(articles)
                            newTotal.addAndGet(inserted)
                            db.updateFeedSyncResult(
                                feedId = feed.id,
                                status = "OK",
                                itemCount = articles.size,
                                syncedAt = now,
                                errorMsg = ""
                            )
                        } else {
                            failedTotal.incrementAndGet()
                            val msg = fetchResult.exceptionOrNull()?.message ?: "ERROR"
                            db.updateFeedSyncResult(
                                feedId = feed.id,
                                status = "ERR",
                                itemCount = 0,
                                syncedAt = now,
                                errorMsg = msg
                            )
                        }
                        val c = completed.incrementAndGet()
                        _syncProgress.value = SyncProgress(
                            isRunning = true,
                            completed = c,
                            total = total,
                            currentLabel = feed.name.uppercase(),
                            newArticles = newTotal.get(),
                            failedFeeds = failedTotal.get()
                        )
                    }
                }
            }.awaitAll()
        }

        // Prune very old unpinned articles (> 45 days) to keep e-reader storage ultra-lean
        db.pruneOldArticles(now - 45L * 24L * 3600L * 1000L)
        prefs.lastSyncAt = now

        // Build / refresh Today's Daily Brief
        val todayKey = DateFormatter.todayKey(now)
        val existingBrief = db.getDailyBriefArticles(todayKey)
        if (existingBrief.isEmpty() || forceRecuratedBrief || newTotal.get() > 0) {
            curateBriefForToday(incrementShuffle = false)
        }

        // Optionally prefetch full readable text for Today's Brief items for 100% offline reading
        val settings = prefs.loadSettings()
        if (settings.autoPrefetchOffline) {
            prefetchDailyBriefOffline(todayKey)
        }

        val banner = "SYNCED ${total - failedTotal.get()}/$total FEEDS · +${newTotal.get()} NEW"
        val finished = SyncProgress(
            isRunning = false,
            completed = total,
            total = total,
            currentLabel = "",
            newArticles = newTotal.get(),
            failedFeeds = failedTotal.get(),
            statusBanner = banner
        )
        _syncProgress.value = finished
        finished
    }

    private fun fetchSingleFeed(feed: FeedSource, nowMillis: Long): Result<List<Article>> {
        return runCatching {
            val req = HttpClients.requestBuilder(
                url = feed.feedUrl,
                accept = "application/rss+xml, application/atom+xml, application/xml, text/xml;q=0.9, */*;q=0.5"
            ).build()
            HttpClients.client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    error("HTTP ${resp.code}")
                }
                val body = resp.body?.string().orEmpty()
                if (body.isBlank()) error("Empty feed")
                FeedParser.parse(body, feed, nowMillis)
            }
        }
    }

    suspend fun curateBriefForToday(incrementShuffle: Boolean = false): List<Article> =
        withContext(Dispatchers.IO) {
            val todayKey = DateFormatter.todayKey()
            val settings = prefs.loadSettings()
            if (incrementShuffle) {
                prefs.shuffleSeed = prefs.shuffleSeed + 1
            }
            val feedsById = db.getAllFeeds().associateBy { it.id }
            val candidates = db.getRecentArticles(limit = 700)
            val picks = DailyBriefEngine.curateDailyBrief(
                articles = candidates,
                feedsById = feedsById,
                settings = settings,
                shuffleSeed = prefs.shuffleSeed
            )
            db.saveDailyBriefPicks(todayKey, picks)
            db.getDailyBriefArticles(todayKey)
        }

    suspend fun prefetchDailyBriefOffline(dateKey: String = DateFormatter.todayKey()) =
        withContext(Dispatchers.IO) {
            val briefItems = db.getDailyBriefArticles(dateKey)
                .filter { !it.isFullFetched && it.link.startsWith("http") }
            if (briefItems.isEmpty()) return@withContext

            val sem = Semaphore(permits = 4)
            val doneCount = AtomicInteger(0)
            coroutineScope {
                briefItems.map { article ->
                    async(Dispatchers.IO) {
                        sem.withPermit {
                            _syncProgress.value = _syncProgress.value.copy(
                                isRunning = true,
                                currentLabel = "OFFLINE CACHE: ${article.feedName.uppercase()} (${doneCount.get() + 1}/${briefItems.size})"
                            )
                            val extracted = ArticleExtractor.fetchReadableArticle(article.link).getOrNull()
                            if (extracted != null && extracted.bodyText.length > article.contentText.length) {
                                val readMin = ExecutiveSummaryEngine.estimateReadMinutes(extracted.bodyText)
                                db.saveFullText(article.id, extracted.bodyText, readMin)
                            }
                            doneCount.incrementAndGet()
                        }
                    }
                }.awaitAll()
            }
            _syncProgress.value = _syncProgress.value.copy(
                isRunning = false,
                currentLabel = "",
                statusBanner = "OFFLINE BRIEF READY (${briefItems.size} CACHED)"
            )
        }

    suspend fun fetchFullArticle(article: Article): Result<Article> = withContext(Dispatchers.IO) {
        if (article.link.isBlank()) return@withContext Result.failure(IllegalStateException("No URL"))
        ArticleExtractor.fetchReadableArticle(article.link).map { extracted ->
            val text = extracted.bodyText
            if (text.length < 80) error("Could not extract readable text from page")
            val readMin = ExecutiveSummaryEngine.estimateReadMinutes(text)
            db.saveFullText(article.id, text, readMin)
            db.getArticleById(article.id) ?: article.copy(
                fullText = text,
                isFullFetched = true,
                readTimeMin = readMin
            )
        }
    }

    suspend fun fetchWebPortalAsArticle(portal: WebPortal): Result<Article> = withContext(Dispatchers.IO) {
        ArticleExtractor.fetchReadableArticle(portal.url).map { extracted ->
            val body = extracted.bodyText.ifBlank { portal.notes }
            val readMin = ExecutiveSummaryEngine.estimateReadMinutes(body)
            Article(
                id = "portal_${portal.id}",
                feedId = "portal",
                feedName = portal.name,
                domain = portal.domain,
                title = extracted.title.ifBlank { portal.name },
                link = portal.url,
                author = portal.categoryLabel,
                publishedAt = System.currentTimeMillis(),
                summary = portal.notes,
                contentText = body,
                fullText = body,
                isFullFetched = true,
                readTimeMin = readMin
            )
        }
    }

    suspend fun loadStats(): DailyBriefStats = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val todayKey = DateFormatter.todayKey(now)
        val brief = db.getDailyBriefArticles(todayKey)
        val feeds = db.getAllFeeds()
        val enabled = feeds.count { it.enabled }
        val healthy = feeds.count { it.enabled && it.lastStatus == "OK" }
        val completed = brief.count { it.isRead }
        val remainingMin = brief.filter { !it.isRead }.sumOf { it.readTimeMin }
        DailyBriefStats(
            dateKey = todayKey,
            gregorianLabel = DateFormatter.gregorianHeader(now),
            hijriLabel = DateFormatter.hijriHeader(now),
            totalBrief = brief.size,
            completedBrief = completed,
            remainingMinutes = remainingMin,
            streakDays = prefs.readingStreakDays,
            totalArticles = db.countAllArticles(),
            enabledFeeds = enabled,
            healthyFeeds = healthy,
            lastSyncAt = prefs.lastSyncAt
        )
    }

    suspend fun addCustomFeed(name: String, feedUrl: String, domain: DomainPillar): FeedSource =
        withContext(Dispatchers.IO) {
            val cleanUrl = feedUrl.trim()
            val id = "custom_" + MessageDigest.getInstance("SHA-256")
                .digest(cleanUrl.toByteArray())
                .take(8)
                .joinToString("") { "%02x".format(it) }
            val feed = FeedSource(
                id = id,
                name = name.trim().ifBlank { cleanUrl },
                domain = domain,
                categoryLabel = domain.label,
                website = cleanUrl,
                feedUrl = cleanUrl,
                notes = "Custom user feed",
                highVolume = cleanUrl.contains("arxiv", ignoreCase = true),
                enabled = true
            )
            db.upsertFeed(feed)
            feed
        }

    suspend fun addCustomOpds(
        name: String,
        url: String,
        protocol: String,
        username: String,
        password: String
    ): OpdsCatalog = withContext(Dispatchers.IO) {
        val cleanUrl = url.trim()
        val id = "opds_custom_" + MessageDigest.getInstance("SHA-256")
            .digest(cleanUrl.toByteArray())
            .take(8)
            .joinToString("") { "%02x".format(it) }
        val catalog = OpdsCatalog(
            id = id,
            name = name.trim().ifBlank { cleanUrl },
            website = cleanUrl,
            url = cleanUrl,
            protocol = protocol,
            notes = "Custom OPDS catalog",
            requiresAuth = username.isNotBlank() || password.isNotBlank(),
            username = username.trim(),
            password = password,
            enabled = true
        )
        db.upsertOpdsCatalog(catalog)
        catalog
    }

    suspend fun importOpml(xml: String): Int = withContext(Dispatchers.IO) {
        val feeds = OpmlCodec.parseOpml(xml)
        db.insertFeedsIgnore(feeds)
    }

    suspend fun exportOpml(): String = withContext(Dispatchers.IO) {
        OpmlCodec.exportOpml(db.getAllFeeds())
    }

    /**
     * Clips any URL shared via Android Share-Sheet ("Send to QALAM") into local SQLite
     * as a starred offline paginated read.
     */
    suspend fun clipSharedUrl(sharedText: String): Result<Article> = withContext(Dispatchers.IO) {
        runCatching {
            val urlRegex = Regex("https?://[^\\s\"'<>]+")
            val url = urlRegex.find(sharedText)?.value ?: error("No http(s) URL found in shared text")
            val extracted = ArticleExtractor.fetchReadableArticle(url).getOrThrow()
            val body = extracted.bodyText.ifBlank { "Saved link: $url" }
            val host = runCatching { java.net.URI(url).host.orEmpty().removePrefix("www.") }.getOrDefault("CLIPPED")
            val readMin = ExecutiveSummaryEngine.estimateReadMinutes(body)
            val id = "clip_" + MessageDigest.getInstance("SHA-256")
                .digest(url.toByteArray())
                .take(10)
                .joinToString("") { "%02x".format(it) }

            val article = Article(
                id = id,
                feedId = "clipped",
                feedName = host.ifBlank { "CLIPPED" },
                domain = DomainPillar.AI_RESEARCH,
                title = extracted.title.ifBlank { host },
                link = url,
                author = "Shared Clip",
                publishedAt = System.currentTimeMillis(),
                summary = body.take(220),
                contentText = body,
                fullText = body,
                isFullFetched = true,
                readTimeMin = readMin,
                isSaved = true
            )
            db.upsertFetchedArticles(listOf(article))
            db.toggleSaved(article.id, true)
            db.saveFullText(article.id, body, readMin)
            db.getArticleById(article.id) ?: article
        }
    }

    suspend fun exportArticleToVault(article: Article, aiDigest: String = ""): Result<String> {
        val body = buildString {
            appendLine("> **Source:** ${article.feedName} (${article.domain.label})")
            if (article.author.isNotBlank()) appendLine("> **Author:** ${article.author}")
            appendLine()
            if (article.marginNote.isNotBlank()) {
                appendLine("## Margin Note")
                appendLine(article.marginNote)
                appendLine()
            }
            if (aiDigest.isNotBlank()) {
                appendLine("## Executive AI Digest")
                appendLine(aiDigest)
                appendLine()
            }
            appendLine("## Article Text")
            appendLine(article.bestBodyText)
        }
        return com.qalam.core.eink.vault.MarkdownVault.saveMarkdownNote(
            context = context,
            subFolder = "daily-brief",
            slug = article.title,
            title = article.title,
            tags = listOf("qalam", article.domain.code.lowercase()),
            sourceUrl = article.link,
            bodyMarkdown = body
        )
    }
}
