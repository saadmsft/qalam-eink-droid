package com.qalam.einkreader.network

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jsoup.Jsoup
import org.jsoup.nodes.Element

object ArticleExtractor {

    data class ExtractedPage(
        val title: String,
        val bodyText: String
    )

    suspend fun fetchReadableArticle(url: String): Result<ExtractedPage> = withContext(Dispatchers.IO) {
        runCatching {
            val request = HttpClients.requestBuilder(
                url = url,
                accept = "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8"
            ).build()

            HttpClients.client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    error("HTTP ${response.code}")
                }
                val html = response.body?.string().orEmpty()
                if (html.isBlank()) error("Empty response body")
                extractFromHtml(html, url)
            }
        }
    }

    fun extractFromHtml(html: String, baseUrl: String): ExtractedPage {
        val doc = Jsoup.parse(html, baseUrl)
        val pageTitle = doc.selectFirst("meta[property=og:title]")?.attr("content")?.trim()
            ?.takeIf { it.isNotBlank() }
            ?: doc.selectFirst("article h1, main h1, h1")?.text()?.trim()
                ?.takeIf { it.isNotBlank() }
            ?: doc.title().trim()

        // Strip chrome, ads, nav, comments, scripts
        doc.select(
            "script, style, noscript, iframe, svg, nav, footer, header, aside, form, " +
                ".sidebar, .nav, .navigation, .menu, .comments, #comments, .share, .social, " +
                ".cookie, .newsletter, .related, .advertisement, [role=navigation], [role=banner], [role=complementary]"
        ).remove()

        val preferredSelectors = listOf(
            "article",
            "main article",
            "[role=main]",
            "main",
            ".entry-content",
            ".post-content",
            ".article-content",
            ".article-body",
            ".prose",
            "#content"
        )

        var bestCandidate: Element? = null
        var bestScore = 0.0

        for (selector in preferredSelectors) {
            val el = doc.selectFirst(selector) ?: continue
            val score = scoreContainer(el)
            if (score > bestScore) {
                bestScore = score
                bestCandidate = el
            }
        }

        if (bestScore < 260.0) {
            for (div in doc.select("div, section")) {
                val score = scoreContainer(div)
                if (score > bestScore) {
                    bestScore = score
                    bestCandidate = div
                }
            }
        }

        val target = bestCandidate ?: doc.body()
        val structured = HtmlFormatter.extractStructuredFromElement(target)
        return ExtractedPage(
            title = pageTitle,
            bodyText = structured
        )
    }

    private fun scoreContainer(el: Element): Double {
        val paragraphs = el.select("p")
        val pTextLen = paragraphs.sumOf { it.text().trim().length }
        val totalTextLen = el.text().trim().length
        if (totalTextLen < 120) return 0.0
        val linkTextLen = el.select("a").sumOf { it.text().trim().length }
        val linkDensity = linkTextLen.toDouble() / totalTextLen.coerceAtLeast(1)
        if (linkDensity > 0.55) return 0.0
        return (pTextLen * 1.4 + totalTextLen * 0.3) * (1.0 - linkDensity)
    }
}
