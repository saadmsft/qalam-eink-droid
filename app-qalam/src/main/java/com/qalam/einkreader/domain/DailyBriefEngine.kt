package com.qalam.einkreader.domain

import com.qalam.einkreader.model.Article
import com.qalam.einkreader.model.DomainPillar
import com.qalam.einkreader.model.FeedSource
import com.qalam.einkreader.model.ReaderSettings
import kotlin.math.abs

object DailyBriefEngine {

    private val aiArchKeywords = listOf(
        "foundry" to 10.0,
        "agent" to 8.0,
        "agents" to 8.0,
        "mcp" to 9.0,
        "model context protocol" to 10.0,
        "azure" to 7.0,
        "architecture" to 8.0,
        "distributed" to 6.0,
        "rag" to 7.0,
        "retrieval" to 5.0,
        "reasoning" to 6.0,
        "evaluation" to 6.0,
        "evals" to 6.0,
        "semantic kernel" to 9.0,
        "orchestration" to 7.0,
        "inference" to 6.0,
        "kubernetes" to 5.0,
        "security" to 5.0,
        "copilot" to 6.0,
        "llm" to 6.0,
        "memory" to 5.0,
        "production" to 5.0
    )

    private val islamSufismKeywords = listOf(
        "ibn arabi" to 10.0,
        "rumi" to 9.0,
        "ghazali" to 10.0,
        "tasawwuf" to 10.0,
        "sufi" to 8.0,
        "sufism" to 8.0,
        "quran" to 7.0,
        "qur'an" to 7.0,
        "tafsir" to 8.0,
        "hadith" to 7.0,
        "ihsan" to 9.0,
        "dhikr" to 8.0,
        "spirituality" to 6.0,
        "heart" to 5.0,
        "wisdom" to 5.0,
        "ethics" to 6.0,
        "prophetic" to 7.0,
        "mercy" to 5.0,
        "masnavi" to 9.0,
        "shadhili" to 8.0,
        "contemplation" to 7.0,
        "theology" to 6.0,
        "knowledge" to 5.0
    )

    data class CuratedPick(
        val articleId: String,
        val rank: Int,
        val score: Double,
        val reason: String
    )

    /**
     * Builds a balanced daily reading edition spanning Microsoft & Azure AI, AI Engineering,
     * Architecture, Islam, and Sufism so high-volume feeds (e.g. arXiv) never overwhelm
     * curated blogs or spiritual scholarship.
     */
    fun curateDailyBrief(
        articles: List<Article>,
        feedsById: Map<String, FeedSource>,
        settings: ReaderSettings,
        nowMillis: Long = System.currentTimeMillis(),
        shuffleSeed: Int = 0
    ): List<CuratedPick> {
        if (articles.isEmpty()) return emptyList()

        val targetCount = settings.dailyBriefCount.coerceIn(4, 30)

        // Keep only articles from enabled feeds (or feeds unknown/custom)
        val eligible = articles.filter { article ->
            val feed = feedsById[article.feedId]
            feed == null || feed.enabled
        }
        if (eligible.isEmpty()) return emptyList()

        data class ScoredArticle(
            val article: Article,
            val score: Double,
            val reason: String,
            val isHighVolume: Boolean
        )

        val scored = eligible.map { article ->
            val feed = feedsById[article.feedId]
            val highVol = feed?.highVolume == true
            val (score, reason) = scoreArticle(article, highVol, nowMillis, shuffleSeed)
            ScoredArticle(article, score, reason, highVol)
        }.sortedByDescending { it.score }

        val selected = mutableListOf<ScoredArticle>()
        val selectedIds = mutableSetOf<String>()
        val countPerFeed = mutableMapOf<String, Int>()
        val normalizedTitles = mutableSetOf<String>()

        fun canSelect(candidate: ScoredArticle, relaxFeedCap: Boolean = false): Boolean {
            if (candidate.article.id in selectedIds) return false
            val normTitle = candidate.article.title.lowercase().replace(Regex("[^a-z0-9\\u0600-\\u06FF]+"), "").take(48)
            if (normTitle.length >= 16 && normTitle in normalizedTitles) return false
            val maxFromFeed = when {
                candidate.isHighVolume -> if (relaxFeedCap) 2 else 1
                else -> if (relaxFeedCap) 3 else 2
            }
            if ((countPerFeed[candidate.article.feedId] ?: 0) >= maxFromFeed) return false
            return true
        }

        fun pick(candidate: ScoredArticle) {
            selected.add(candidate)
            selectedIds.add(candidate.article.id)
            countPerFeed[candidate.article.feedId] = (countPerFeed[candidate.article.feedId] ?: 0) + 1
            val normTitle = candidate.article.title.lowercase().replace(Regex("[^a-z0-9\\u0600-\\u06FF]+"), "").take(48)
            if (normTitle.length >= 16) normalizedTitles.add(normTitle)
        }

        // Phase 1: Fill balanced domain quotas (ensuring every interest pillar is represented)
        val pillarOrder = listOf(
            DomainPillar.MS_AZURE,
            DomainPillar.AI_RESEARCH,
            DomainPillar.ISLAM,
            DomainPillar.SUFISM,
            DomainPillar.ARCHITECTURE
        )

        val byPillar = scored.groupBy { it.article.domain }
        val pillarBuckets = mutableMapOf<DomainPillar, MutableList<ScoredArticle>>()

        for (pillar in pillarOrder) {
            val quota = settings.quotaFor(pillar).coerceAtLeast(0)
            val bucket = mutableListOf<ScoredArticle>()
            val candidates = byPillar[pillar].orEmpty()
            for (cand in candidates) {
                if (bucket.size >= quota || selected.size >= targetCount) break
                if (canSelect(cand)) {
                    pick(cand)
                    bucket.add(cand)
                }
            }
            pillarBuckets[pillar] = bucket
        }

        // Phase 2: Fill any remaining slots up to targetCount from top-scored leftovers
        if (selected.size < targetCount) {
            for (cand in scored) {
                if (selected.size >= targetCount) break
                if (canSelect(cand, relaxFeedCap = false)) {
                    pick(cand)
                    pillarBuckets.getOrPut(cand.article.domain) { mutableListOf() }.add(cand)
                }
            }
        }
        // Fallback pass if very few distinct feeds exist yet
        if (selected.size < targetCount) {
            for (cand in scored) {
                if (selected.size >= targetCount) break
                if (canSelect(cand, relaxFeedCap = true)) {
                    pick(cand)
                    pillarBuckets.getOrPut(cand.article.domain) { mutableListOf() }.add(cand)
                }
            }
        }

        // Phase 3: Interleave domains cleanly so reading feels like a curated multi-disciplinary journal
        val interleaved = mutableListOf<ScoredArticle>()
        val interleaveCycle = listOf(
            DomainPillar.MS_AZURE,
            DomainPillar.ISLAM,
            DomainPillar.AI_RESEARCH,
            DomainPillar.SUFISM,
            DomainPillar.ARCHITECTURE,
            DomainPillar.BOOKS
        )
        var addedAny = true
        while (addedAny && interleaved.size < selected.size) {
            addedAny = false
            for (pillar in interleaveCycle) {
                val list = pillarBuckets[pillar]
                if (!list.isNullOrEmpty()) {
                    interleaved.add(list.removeAt(0))
                    addedAny = true
                }
            }
        }

        return interleaved.mapIndexed { index, item ->
            CuratedPick(
                articleId = item.article.id,
                rank = index + 1,
                score = item.score,
                reason = item.reason
            )
        }
    }

    private fun scoreArticle(
        article: Article,
        highVolume: Boolean,
        nowMillis: Long,
        shuffleSeed: Int
    ): Pair<Double, String> {
        var score = 0.0
        val tags = mutableListOf<String>()

        // 1. Freshness curve
        val ageHours = if (article.publishedAt > 0L) {
            ((nowMillis - article.publishedAt).coerceAtLeast(0L)) / 3_600_000.0
        } else {
            96.0
        }
        when {
            ageHours <= 18.0 -> {
                score += 46.0
                tags.add("NEW TODAY")
            }
            ageHours <= 48.0 -> {
                score += 34.0
                tags.add("FRESH")
            }
            ageHours <= 120.0 -> {
                score += 22.0
                tags.add("THIS WEEK")
            }
            ageHours <= 336.0 -> {
                score += 12.0
            }
            else -> {
                score += 4.0
            }
        }

        // 2. Unread priority
        if (!article.isRead) {
            score += 32.0
        } else {
            score -= 25.0
        }

        // 3. Reading depth sweet-spot (3 to 18 minutes)
        when {
            article.readTimeMin in 3..15 -> {
                score += 10.0
                if (article.readTimeMin >= 6) tags.add("DEEP READ")
            }
            article.readTimeMin in 16..30 -> {
                score += 7.0
                tags.add("LONGFORM")
            }
            article.summary.length >= 120 -> score += 4.0
        }

        // 4. Signal keywords tailored to AI Architect + Islam & Sufism
        val haystack = "${article.title} ${article.summary}".lowercase()
        var keywordBoost = 0.0
        var matchedConcept = ""
        val lexicon = when (article.domain) {
            DomainPillar.ISLAM, DomainPillar.SUFISM -> islamSufismKeywords
            else -> aiArchKeywords
        }
        for ((kw, weight) in lexicon) {
            if (haystack.contains(kw)) {
                keywordBoost += weight
                if (matchedConcept.isEmpty()) matchedConcept = kw.uppercase()
            }
        }
        score += keywordBoost.coerceAtMost(26.0)
        if (matchedConcept.isNotEmpty() && tags.size < 2) {
            tags.add(matchedConcept)
        }

        // 5. Dampen high-volume preprint feeds slightly so curated essays shine
        if (highVolume) {
            score -= 9.0
            if (tags.size < 2) tags.add("PREPRINT")
        }

        // 6. Optional deterministic tie-breaker when user taps "RE-CURATE"
        if (shuffleSeed > 0) {
            val jitter = (abs((article.id.hashCode() * 31 + shuffleSeed * 997)) % 180) / 10.0
            score += jitter
        }

        val reason = tags.take(2).joinToString(" · ").ifBlank { article.domain.shortTag }
        return score to reason
    }
}
