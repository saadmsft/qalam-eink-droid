package com.qalam.einkreader.network

import com.qalam.einkreader.domain.DateFormatter
import com.qalam.einkreader.domain.ExecutiveSummaryEngine
import com.qalam.einkreader.model.Article
import com.qalam.einkreader.model.FeedSource
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import org.jsoup.parser.Parser
import java.security.MessageDigest

object FeedParser {

    private const val MAX_ITEMS_PER_FEED = 25

    fun parse(xmlPayload: String, feed: FeedSource, nowMillis: Long = System.currentTimeMillis()): List<Article> {
        if (xmlPayload.isBlank()) return emptyList()
        val doc = Jsoup.parse(xmlPayload, feed.feedUrl, Parser.xmlParser())

        val atomEntries = doc.select("feed > entry")
        if (atomEntries.isNotEmpty()) {
            return atomEntries.take(MAX_ITEMS_PER_FEED).mapNotNull { entry ->
                parseAtomEntry(entry, feed, nowMillis)
            }
        }

        val rssItems = doc.select("channel > item").ifEmpty { doc.select("item") }
        if (rssItems.isNotEmpty()) {
            return rssItems.take(MAX_ITEMS_PER_FEED).mapNotNull { item ->
                parseRssItem(item, feed, nowMillis)
            }
        }

        return emptyList()
    }

    private fun parseRssItem(item: Element, feed: FeedSource, nowMillis: Long): Article? {
        val title = cleanInlineText(firstChildText(item, "title"))
        if (title.isBlank()) return null

        val link = firstChildText(item, "link").ifBlank {
            firstChildText(item, "guid").takeIf { it.startsWith("http") } ?: ""
        }.trim()

        val guid = firstChildText(item, "guid").ifBlank { link.ifBlank { title } }

        val author = cleanInlineText(
            firstChildText(item, "dc:creator", "creator", "author")
        )

        val dateRaw = firstChildText(item, "pubDate", "dc:date", "date", "published", "updated")
        val publishedAt = DateFormatter.parseFeedDate(dateRaw).takeIf { it > 0L } ?: nowMillis

        val encodedHtml = firstChildText(item, "content:encoded", "encoded")
        val descHtml = firstChildText(item, "description", "summary")

        val bestHtml = if (encodedHtml.length >= descHtml.length) encodedHtml else descHtml
        val contentText = HtmlFormatter.toStructuredText(bestHtml)
        val summaryText = HtmlFormatter.toExcerpt(descHtml.ifBlank { encodedHtml })

        val readTime = ExecutiveSummaryEngine.estimateReadMinutes(
            contentText.ifBlank { summaryText }
        )

        return Article(
            id = stableId(feed.id, guid),
            feedId = feed.id,
            feedName = feed.name,
            domain = feed.domain,
            title = title,
            link = resolveUrl(feed.website.ifBlank { feed.feedUrl }, link),
            author = author,
            publishedAt = publishedAt,
            summary = summaryText,
            contentText = contentText,
            fullText = "",
            isFullFetched = contentText.length >= 1600,
            readTimeMin = readTime
        )
    }

    private fun parseAtomEntry(entry: Element, feed: FeedSource, nowMillis: Long): Article? {
        val title = cleanInlineText(firstChildText(entry, "title"))
        if (title.isBlank()) return null

        val link = entry.children()
            .filter { it.tagName().equals("link", ignoreCase = true) }
            .sortedBy {
                val rel = it.attr("rel").lowercase()
                when {
                    rel == "alternate" || rel.isBlank() -> 0
                    rel == "enclosure" -> 1
                    else -> 2
                }
            }
            .firstOrNull { it.attr("href").isNotBlank() }
            ?.attr("href")
            ?.trim()
            ?: ""

        val guid = firstChildText(entry, "id").ifBlank { link.ifBlank { title } }

        val author = cleanInlineText(
            entry.select("author > name").text().ifBlank { firstChildText(entry, "author") }
        )

        val dateRaw = firstChildText(entry, "published", "updated", "dc:date")
        val publishedAt = DateFormatter.parseFeedDate(dateRaw).takeIf { it > 0L } ?: nowMillis

        val contentHtml = firstChildText(entry, "content")
        val summaryHtml = firstChildText(entry, "summary")

        val bestHtml = if (contentHtml.length >= summaryHtml.length) contentHtml else summaryHtml
        val contentText = HtmlFormatter.toStructuredText(bestHtml)
        val summaryText = HtmlFormatter.toExcerpt(summaryHtml.ifBlank { contentHtml })

        val readTime = ExecutiveSummaryEngine.estimateReadMinutes(
            contentText.ifBlank { summaryText }
        )

        return Article(
            id = stableId(feed.id, guid),
            feedId = feed.id,
            feedName = feed.name,
            domain = feed.domain,
            title = title,
            link = resolveUrl(feed.website.ifBlank { feed.feedUrl }, link),
            author = author,
            publishedAt = publishedAt,
            summary = summaryText,
            contentText = contentText,
            fullText = "",
            isFullFetched = contentText.length >= 1600,
            readTimeMin = readTime
        )
    }

    private fun firstChildText(parent: Element, vararg tagNames: String): String {
        for (name in tagNames) {
            val match = parent.children().firstOrNull {
                it.tagName().equals(name, ignoreCase = true) ||
                    it.normalName().equals(name, ignoreCase = true)
            }
            if (match != null) {
                val text = match.text().trim()
                if (text.isNotEmpty()) return text
                val raw = match.wholeText().trim()
                if (raw.isNotEmpty()) return raw
            }
        }
        return ""
    }

    private fun cleanInlineText(raw: String): String {
        if (raw.isBlank()) return ""
        val decoded = Jsoup.parse(raw).text()
        return decoded.replace(Regex("\\s+"), " ").trim()
    }

    private fun resolveUrl(baseUrl: String, href: String): String {
        if (href.isBlank()) return baseUrl
        if (href.startsWith("http://") || href.startsWith("https://")) return href
        return runCatching { java.net.URI(baseUrl).resolve(href).toString() }.getOrDefault(href)
    }

    fun stableId(feedId: String, uniqueKey: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest("$feedId|$uniqueKey".toByteArray(Charsets.UTF_8))
        return digest.take(12).joinToString("") { "%02x".format(it) }
    }
}

object HtmlFormatter {

    fun toExcerpt(html: String, maxChars: Int = 240): String {
        if (html.isBlank()) return ""
        val doc = Jsoup.parseBodyFragment(html)
        doc.select("script, style, nav, footer, iframe, figure figcaption").remove()
        val text = doc.text().replace(Regex("\\s+"), " ").trim()
        return if (text.length <= maxChars) text else text.take(maxChars - 1).trimEnd() + "…"
    }

    fun toStructuredText(html: String): String {
        if (html.isBlank()) return ""
        val doc = Jsoup.parseBodyFragment(html)
        doc.select("script, style, noscript, iframe, svg, button, form, nav").remove()
        return extractStructuredFromElement(doc.body())
    }

    fun extractStructuredFromElement(root: Element): String {
        val blocks = mutableListOf<String>()

        fun emitBlock(text: String) {
            val cleaned = text.replace(Regex("[ \\t\\x0B\\f\\r]+"), " ")
                .replace(Regex(" *\\n *"), "\n")
                .trim()
            val low = cleaned.lowercase()
            val isWordpressFooter = low.startsWith("the post ") && low.contains("appeared first on")
            if (cleaned.isNotEmpty() && !isWordpressFooter) {
                if (blocks.lastOrNull() != cleaned) {
                    blocks.add(cleaned)
                }
            }
        }

        fun walk(el: Element) {
            for (child in el.children()) {
                when (child.normalName()) {
                    "script", "style", "noscript", "nav", "footer", "aside", "form", "svg", "button" -> Unit
                    "h1", "h2" -> {
                        val t = child.text().trim()
                        if (t.length >= 2) emitBlock("## $t")
                    }
                    "h3", "h4", "h5" -> {
                        val t = child.text().trim()
                        if (t.length >= 2) emitBlock("### $t")
                    }
                    "blockquote" -> {
                        val t = child.text().trim()
                        if (t.length >= 5) emitBlock("> $t")
                    }
                    "pre" -> {
                        val code = child.wholeText().trim()
                        if (code.isNotEmpty()) emitBlock("```\n${code.take(2000)}\n```")
                    }
                    "ul", "ol" -> {
                        val items = child.select("> li").mapNotNull { li ->
                            val t = li.text().trim()
                            if (t.isNotEmpty()) "• $t" else null
                        }
                        if (items.isNotEmpty()) emitBlock(items.joinToString("\n"))
                    }
                    "p" -> {
                        val t = child.text().trim()
                        if (t.isNotEmpty()) emitBlock(t)
                    }
                    "li" -> {
                        val t = child.text().trim()
                        if (t.isNotEmpty()) emitBlock("• $t")
                    }
                    "table" -> {
                        val rows = child.select("tr").take(20).mapNotNull { tr ->
                            val cells = tr.select("th, td").map { it.text().trim() }.filter { it.isNotEmpty() }
                            if (cells.isNotEmpty()) cells.joinToString(" | ") else null
                        }
                        if (rows.isNotEmpty()) emitBlock(rows.joinToString("\n"))
                    }
                    else -> {
                        val hasBlockChildren = child.children().any {
                            it.normalName() in setOf("p", "div", "article", "section", "h1", "h2", "h3", "ul", "ol", "blockquote", "pre", "table")
                        }
                        if (hasBlockChildren) {
                            walk(child)
                        } else {
                            val t = child.text().trim()
                            if (t.length >= 30) emitBlock(t)
                        }
                    }
                }
            }
        }

        walk(root)
        if (blocks.isEmpty()) {
            val fallback = root.text().replace(Regex("\\s+"), " ").trim()
            if (fallback.isNotEmpty()) blocks.add(fallback)
        }
        return blocks.joinToString("\n\n")
    }
}
