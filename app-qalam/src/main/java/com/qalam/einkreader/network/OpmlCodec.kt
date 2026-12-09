package com.qalam.einkreader.network

import com.qalam.einkreader.model.DomainPillar
import com.qalam.einkreader.model.FeedSource
import org.jsoup.Jsoup
import org.jsoup.parser.Parser
import java.security.MessageDigest

object OpmlCodec {

    fun exportOpml(feeds: List<FeedSource>): String {
        val sb = StringBuilder()
        sb.appendLine("""<?xml version="1.0" encoding="UTF-8"?>""")
        sb.appendLine("""<opml version="2.0">""")
        sb.appendLine("""  <head><title>QALAM E-Ink Daily Brief Feeds</title></head>""")
        sb.appendLine("""  <body>""")
        val grouped = feeds.groupBy { it.domain }
        for ((pillar, list) in grouped) {
            sb.appendLine("""    <outline text="${esc(pillar.label)}" title="${esc(pillar.label)}">""")
            for (feed in list) {
                sb.appendLine(
                    """      <outline type="rss" text="${esc(feed.name)}" title="${esc(feed.name)}" xmlUrl="${esc(feed.feedUrl)}" htmlUrl="${esc(feed.website)}" />"""
                )
            }
            sb.appendLine("""    </outline>""")
        }
        sb.appendLine("""  </body>""")
        sb.appendLine("""</opml>""")
        return sb.toString()
    }

    fun parseOpml(opmlXml: String): List<FeedSource> {
        if (opmlXml.isBlank()) return emptyList()
        val doc = Jsoup.parse(opmlXml, "", Parser.xmlParser())
        val result = mutableListOf<FeedSource>()
        for (outline in doc.select("outline[xmlUrl]")) {
            val xmlUrl = outline.attr("xmlUrl").trim()
            if (xmlUrl.isBlank()) continue
            val name = outline.attr("title").ifBlank { outline.attr("text") }.ifBlank { xmlUrl }.trim()
            val htmlUrl = outline.attr("htmlUrl").trim().ifBlank { xmlUrl }
            val parentTitle = outline.parent()?.attr("text").orEmpty()
            val domain = inferDomain(parentTitle, name, xmlUrl)
            val id = "custom_" + MessageDigest.getInstance("SHA-256")
                .digest(xmlUrl.toByteArray())
                .take(8)
                .joinToString("") { "%02x".format(it) }
            result.add(
                FeedSource(
                    id = id,
                    name = name,
                    domain = domain,
                    categoryLabel = parentTitle.ifBlank { domain.label },
                    website = htmlUrl,
                    feedUrl = xmlUrl,
                    notes = "Imported via OPML",
                    highVolume = xmlUrl.contains("arxiv", ignoreCase = true),
                    enabled = true
                )
            )
        }
        return result
    }

    private fun inferDomain(group: String, name: String, url: String): DomainPillar {
        val text = "$group $name $url".lowercase()
        return when {
            listOf("sufi", "rumi", "ibn arabi", "shadhil", "masnavi", "tasawwuf").any { text.contains(it) } -> DomainPillar.SUFISM
            listOf("islam", "quran", "hadith", "seekers", "muslim", "ghazali", "yaqeen", "maydan").any { text.contains(it) } -> DomainPillar.ISLAM
            listOf("microsoft", "azure", "foundry", "dotnet", "semantic-kernel", "powershell").any { text.contains(it) } -> DomainPillar.MS_AZURE
            listOf("arxiv", "huggingface", "openai", "anthropic", "ai", "llm", "machine learning").any { text.contains(it) } -> DomainPillar.AI_RESEARCH
            listOf("ebook", "opds", "gutenberg", "book").any { text.contains(it) } -> DomainPillar.BOOKS
            else -> DomainPillar.ARCHITECTURE
        }
    }

    private fun esc(s: String): String = s
        .replace("&", "&amp;")
        .replace("\"", "&quot;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
}
