package com.qalam.einkreader

import com.qalam.einkreader.data.CatalogSeeder
import com.qalam.einkreader.model.DomainPillar
import com.qalam.einkreader.model.FeedSource
import com.qalam.einkreader.network.FeedParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class FeedParserTest {

    @Test
    fun parsesRss2WithEncodedHtmlAndArabicText() {
        val xml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <rss version="2.0" xmlns:content="http://purl.org/rss/1.0/modules/content/" xmlns:dc="http://purl.org/dc/elements/1.1/">
              <channel>
                <title>SeekersGuidance</title>
                <item>
                  <title>The Path of Ihsan and Presence of Heart</title>
                  <link>https://seekersguidance.org/articles/ihsan</link>
                  <guid>https://seekersguidance.org/?p=42</guid>
                  <dc:creator>Shaykh Faraz</dc:creator>
                  <pubDate>Tue, 08 Dec 2026 10:00:00 +0000</pubDate>
                  <description><![CDATA[<p>Short intro on <b>tasawwuf</b> and mindfulness.</p>]]></description>
                  <content:encoded><![CDATA[
                    <h2>Spiritual Architecture</h2>
                    <p>Al-Ghazali explains that sincerity is the root of inner clarity. الإحسان أن تعبد الله كأنك تراه.</p>
                    <blockquote>Know thyself to know thy Lord.</blockquote>
                  ]]></content:encoded>
                </item>
              </channel>
            </rss>
        """.trimIndent()

        val feed = FeedSource(
            id = "rss_seekers",
            name = "SeekersGuidance",
            domain = DomainPillar.ISLAM,
            categoryLabel = "Islam",
            website = "https://seekersguidance.org/",
            feedUrl = "https://seekersguidance.org/feed/",
            notes = ""
        )

        val articles = FeedParser.parse(xml, feed)
        assertEquals(1, articles.size)
        val a = articles.first()
        assertEquals("The Path of Ihsan and Presence of Heart", a.title)
        assertEquals("Shaykh Faraz", a.author)
        assertTrue(a.contentText.contains("## Spiritual Architecture"))
        assertTrue(a.contentText.contains("> Know thyself to know thy Lord."))
        assertTrue(a.contentText.contains("الإحسان"))
        assertTrue(a.publishedAt > 0L)
    }

    @Test
    fun parsesAtomFeedWithCodeBlocksAndAlternateLinks() {
        val xml = """
            <?xml version="1.0" encoding="utf-8"?>
            <feed xmlns="http://www.w3.org/2005/Atom">
              <title>Simon Willison</title>
              <entry>
                <id>tag:simonwillison.net,2026:123</id>
                <title>MCP Agents in Production</title>
                <link rel="alternate" href="https://simonwillison.net/2026/Dec/08/mcp/" />
                <published>2026-12-08T15:30:00Z</published>
                <author><name>Simon Willison</name></author>
                <summary>Practical patterns for MCP tool registries.</summary>
                <content type="html">&lt;p&gt;MCP standardizes tool boundaries.&lt;/p&gt;&lt;pre&gt;mcp-server --port 8080&lt;/pre&gt;</content>
              </entry>
            </feed>
        """.trimIndent()

        val feed = FeedSource(
            id = "rss_simon",
            name = "Simon Willison",
            domain = DomainPillar.AI_RESEARCH,
            categoryLabel = "AI",
            website = "https://simonwillison.net/",
            feedUrl = "https://simonwillison.net/atom/everything/",
            notes = ""
        )

        val articles = FeedParser.parse(xml, feed)
        assertEquals(1, articles.size)
        assertEquals("https://simonwillison.net/2026/Dec/08/mcp/", articles[0].link)
        assertTrue(articles[0].contentText.contains("mcp-server --port 8080"))
    }

    @Test
    fun bundledCatalogAssetContainsAllCuratedSources() {
        val assetFile = File("src/main/assets/sources_catalog.json")
        assertTrue("Bundled sources_catalog.json must exist", assetFile.exists())
        val catalog = CatalogSeeder.parseCatalogJson(assetFile.readText())
        assertTrue("Expected at least 55 RSS feeds, got ${catalog.rssFeeds.size}", catalog.rssFeeds.size >= 55)
        assertEquals(12, catalog.opdsCatalogs.size)
        assertTrue("Expected >= 65 portals, got ${catalog.webPortals.size}", catalog.webPortals.size >= 65)
    }
}
