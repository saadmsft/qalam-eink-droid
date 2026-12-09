package com.qalam.einkreader

import com.qalam.einkreader.domain.ExecutiveSummaryEngine
import com.qalam.einkreader.model.DomainPillar
import com.qalam.einkreader.model.FeedSource
import com.qalam.einkreader.network.ArticleExtractor
import com.qalam.einkreader.network.OpdsClient
import com.qalam.einkreader.network.OpmlCodec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OpdsAndSummaryTest {

    @Test
    fun parsesOpds1XmlAndAcquisitionLinks() {
        val xml = """
            <?xml version="1.0" encoding="utf-8"?>
            <feed xmlns="http://www.w3.org/2005/Atom">
              <title>Project Gutenberg</title>
              <link rel="search" href="https://www.gutenberg.org/ebooks/search.opds/?query={searchTerms}" />
              <entry>
                <id>pg:1</id>
                <title>The Alchemy of Happiness</title>
                <author><name>Al-Ghazali</name></author>
                <summary>Classic spiritual treatise.</summary>
                <link rel="http://opds-spec.org/acquisition" type="application/epub+zip" href="/ebooks/1.epub.images" />
              </entry>
            </feed>
        """.trimIndent()

        val page = OpdsClient.parseOpds1Xml(xml, "https://www.gutenberg.org/ebooks/search.opds/")
        assertEquals("Project Gutenberg", page.title)
        assertEquals(1, page.entries.size)
        val book = page.entries.first()
        assertEquals("Al-Ghazali", book.authors)
        assertEquals(1, book.acquisitionLinks.size)
        assertEquals("EPUB", book.acquisitionLinks.first().label)
        assertEquals("https://www.gutenberg.org/ebooks/1.epub.images", book.acquisitionLinks.first().href)
    }

    @Test
    fun parsesOpds2JsonCatalog() {
        val json = """
            {
              "metadata": { "title": "Open Library OPDS 2.0" },
              "links": [
                { "rel": "search", "href": "https://openlibrary.org/opds/search{?query}" }
              ],
              "navigation": [
                { "title": "Islamic Philosophy", "href": "/opds/subjects/islamic_philosophy" }
              ],
              "publications": [
                {
                  "metadata": { "title": "Masnavi", "author": { "name": "Rumi" } },
                  "links": [
                    { "rel": "http://opds-spec.org/acquisition/open-access", "type": "application/epub+zip", "href": "https://archive.org/masnavi.epub" }
                  ]
                }
              ]
            }
        """.trimIndent()

        val page = OpdsClient.parseOpds2Json(json, "https://openlibrary.org/opds")
        assertEquals("OPDS 2.0", page.protocolUsed)
        assertEquals(2, page.entries.size)
        assertTrue(page.entries[0].isNavigation)
        assertEquals("Rumi", page.entries[1].authors)
        assertEquals("https://openlibrary.org/opds/search?query=rumi", OpdsClient.buildSearchUrl(page.searchTemplateUrl!!, "rumi"))
    }

    @Test
    fun extractsReadableArticleAndExecutiveSummaryAndOpmlRoundtrip() {
        val html = """
            <html><body>
              <nav>Home | About | Login</nav>
              <article>
                <h1>Building Multi-Agent Architectures on Microsoft Foundry</h1>
                <p>Modern enterprise AI architecture requires disciplined orchestration across tools and memory boundaries. Microsoft Foundry introduces deterministic evaluation pipelines and Model Context Protocol endpoints for safe deployment at scale.</p>
                <p>In practice, teams should separate reasoning control loops from deterministic data connectors so latency and security policies remain auditable under production load.</p>
                <p>Therefore, combining structured evaluation benchmarks with clear failure recovery guarantees yields reliable agent workflows across Azure Kubernetes and managed endpoints.</p>
              </article>
              <footer>Copyright 2026</footer>
            </body></html>
        """.trimIndent()

        val extracted = ArticleExtractor.extractFromHtml(html, "https://devblogs.microsoft.com/foundry/post")
        assertTrue(extracted.bodyText.contains("Microsoft Foundry"))
        assertTrue(!extracted.bodyText.contains("Home | About | Login"))

        val withBoilerplate = extracted.bodyText +
            "\n\n• Quickstart bullet item.\n\nThe post Building Multi-Agent Architectures appeared first on Microsoft Foundry Blog."
        val summary = ExecutiveSummaryEngine.analyze(extracted.title, withBoilerplate)
        assertTrue(summary.keyPoints.isNotEmpty())
        assertTrue(summary.keyPoints.none { it.contains("appeared first on", ignoreCase = true) })
        assertTrue(summary.keyPoints.none { it.startsWith("•") })
        assertTrue(summary.concepts.contains("FOUNDRY"))
        assertTrue(summary.concepts.contains("MCP"))

        val feeds = listOf(
            FeedSource("f1", "Microsoft Foundry Blog", DomainPillar.MS_AZURE, "MS", "https://devblogs.microsoft.com/foundry/", "https://devblogs.microsoft.com/foundry/feed/", "")
        )
        val opml = OpmlCodec.exportOpml(feeds)
        val parsed = OpmlCodec.parseOpml(opml)
        assertEquals(1, parsed.size)
        assertEquals("https://devblogs.microsoft.com/foundry/feed/", parsed[0].feedUrl)
        assertEquals(DomainPillar.MS_AZURE, parsed[0].domain)
    }
}
