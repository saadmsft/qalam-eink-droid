package com.qalam.einkreader

import com.qalam.einkreader.domain.DailyBriefEngine
import com.qalam.einkreader.model.Article
import com.qalam.einkreader.model.DomainPillar
import com.qalam.einkreader.model.FeedSource
import com.qalam.einkreader.model.ReaderSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DailyBriefEngineTest {

    @Test
    fun balancesMultiDomainEditionAndCapsHighVolumeArxiv() {
        val now = 1_800_000_000_000L

        val feeds = listOf(
            FeedSource("f_ms", "Microsoft Foundry", DomainPillar.MS_AZURE, "", "", "", "", highVolume = false),
            FeedSource("f_arxiv", "arXiv cs.AI", DomainPillar.AI_RESEARCH, "", "", "", "", highVolume = true),
            FeedSource("f_hf", "Hugging Face", DomainPillar.AI_RESEARCH, "", "", "", "", highVolume = false),
            FeedSource("f_arch", "Martin Fowler", DomainPillar.ARCHITECTURE, "", "", "", "", highVolume = false),
            FeedSource("f_islam", "SeekersGuidance", DomainPillar.ISLAM, "", "", "", "", highVolume = false),
            FeedSource("f_sufi", "Threshold Society", DomainPillar.SUFISM, "", "", "", "", highVolume = false)
        ).associateBy { it.id }

        val articles = mutableListOf<Article>()
        // Flood 20 fresh arXiv preprints
        for (i in 1..20) {
            articles.add(
                Article(
                    id = "arxiv_$i",
                    feedId = "f_arxiv",
                    feedName = "arXiv cs.AI",
                    domain = DomainPillar.AI_RESEARCH,
                    title = "Agentic Reasoning Paper #$i on LLM Architecture",
                    link = "https://arxiv.org/$i",
                    publishedAt = now - i * 1000L,
                    readTimeMin = 8
                )
            )
        }
        // Add curated items across other pillars
        for (i in 1..3) {
            articles.add(
                Article(
                    id = "ms_$i",
                    feedId = "f_ms",
                    feedName = "Microsoft Foundry",
                    domain = DomainPillar.MS_AZURE,
                    title = "Foundry Agent Orchestration Pattern $i",
                    link = "https://devblogs.microsoft.com/$i",
                    publishedAt = now - i * 3600_000L,
                    readTimeMin = 6
                )
            )
            articles.add(
                Article(
                    id = "hf_$i",
                    feedId = "f_hf",
                    feedName = "Hugging Face",
                    domain = DomainPillar.AI_RESEARCH,
                    title = "Open Weights Inference Scaling $i",
                    link = "https://huggingface.co/$i",
                    publishedAt = now - i * 3600_000L,
                    readTimeMin = 7
                )
            )
            articles.add(
                Article(
                    id = "arch_$i",
                    feedId = "f_arch",
                    feedName = "Martin Fowler",
                    domain = DomainPillar.ARCHITECTURE,
                    title = "Distributed Architecture Evolutions $i",
                    link = "https://martinfowler.com/$i",
                    publishedAt = now - i * 3600_000L,
                    readTimeMin = 9
                )
            )
            articles.add(
                Article(
                    id = "islam_$i",
                    feedId = "f_islam",
                    feedName = "SeekersGuidance",
                    domain = DomainPillar.ISLAM,
                    title = "Al-Ghazali on Ethics and Knowledge $i",
                    link = "https://seekersguidance.org/$i",
                    publishedAt = now - i * 3600_000L,
                    readTimeMin = 6
                )
            )
            articles.add(
                Article(
                    id = "sufi_$i",
                    feedId = "f_sufi",
                    feedName = "Threshold Society",
                    domain = DomainPillar.SUFISM,
                    title = "Rumi and Contemplation of the Heart $i",
                    link = "https://sufism.org/$i",
                    publishedAt = now - i * 3600_000L,
                    readTimeMin = 5
                )
            )
        }

        val settings = ReaderSettings(
            dailyBriefCount = 10,
            msQuota = 2,
            aiQuota = 2,
            archQuota = 2,
            islamQuota = 2,
            sufismQuota = 2
        )

        val picks = DailyBriefEngine.curateDailyBrief(articles, feeds, settings, nowMillis = now)
        assertEquals(10, picks.size)

        val pickedById = picks.map { p -> articles.first { it.id == p.articleId } }
        val arxivCount = pickedById.count { it.feedId == "f_arxiv" }
        assertTrue("High-volume arXiv must be capped (got $arxivCount)", arxivCount <= 1)
        assertEquals(2, pickedById.count { it.domain == DomainPillar.MS_AZURE })
        assertEquals(2, pickedById.count { it.domain == DomainPillar.ISLAM })
        assertEquals(2, pickedById.count { it.domain == DomainPillar.SUFISM })
        assertEquals(2, pickedById.count { it.domain == DomainPillar.ARCHITECTURE })
    }
}
