package com.qalam.einkreader.network

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.qalam.einkreader.model.OpdsAcquisitionLink
import com.qalam.einkreader.model.OpdsCatalog
import com.qalam.einkreader.model.OpdsEntry
import com.qalam.einkreader.model.OpdsPage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import org.jsoup.Jsoup
import org.jsoup.parser.Parser
import java.io.File
import java.net.URI
import java.net.URLEncoder

object OpdsClient {

    suspend fun fetchPage(
        url: String,
        catalog: OpdsCatalog
    ): Result<OpdsPage> = withContext(Dispatchers.IO) {
        runCatching {
            val accept = if (catalog.protocol.equals("OPDS2", ignoreCase = true)) {
                "application/opds+json, application/json, application/atom+xml;q=0.8, */*;q=0.5"
            } else {
                "application/atom+xml, application/opds+json;q=0.9, application/xml;q=0.8, */*;q=0.5"
            }

            val request = HttpClients.requestBuilder(
                url = url,
                accept = accept,
                username = catalog.username,
                password = catalog.password
            ).build()

            HttpClients.client.newCall(request).execute().use { response ->
                if (response.code == 401) {
                    error("HTTP 401: Catalog requires credentials (tap EDIT CREDENTIALS)")
                }
                if (!response.isSuccessful) {
                    error("HTTP ${response.code}: ${response.message}")
                }
                val body = response.body?.string().orEmpty()
                val finalUrl = response.request.url.toString()
                if (body.isBlank()) error("Empty catalog response")

                val trimmed = body.trimStart()
                val page = if (trimmed.startsWith("{")) {
                    parseOpds2Json(body, finalUrl)
                } else {
                    parseOpds1Xml(body, finalUrl)
                }

                // Resolve OpenSearch descriptor if search template points to an .xml OSD file
                val resolvedSearch = resolveSearchTemplate(page.searchTemplateUrl, catalog)
                page.copy(searchTemplateUrl = resolvedSearch)
            }
        }
    }

    fun buildSearchUrl(template: String, query: String): String {
        val encoded = URLEncoder.encode(query.trim(), "UTF-8")
        return when {
            template.contains("{searchTerms}") -> template.replace("{searchTerms}", encoded)
            template.contains("{query}") -> template.replace("{query}", encoded)
            template.contains("{?query}") -> template.replace("{?query}", "?query=$encoded")
            template.contains("?") -> "$template&query=$encoded"
            else -> "$template?query=$encoded"
        }
    }

    fun parseOpds1Xml(xml: String, baseUrl: String): OpdsPage {
        val doc = Jsoup.parse(xml, baseUrl, Parser.xmlParser())
        val feedTitle = doc.selectFirst("feed > title")?.text()?.trim().orEmpty().ifBlank { "OPDS Catalog" }

        var searchHref: String? = null
        var nextHref: String? = null
        for (link in doc.select("feed > link")) {
            val rel = link.attr("rel").lowercase()
            val href = link.attr("href").trim()
            if (href.isBlank()) continue
            if (rel == "search" && searchHref == null) {
                searchHref = resolveUrl(baseUrl, href)
            } else if (rel == "next" && nextHref == null) {
                nextHref = resolveUrl(baseUrl, href)
            }
        }

        val entries = doc.select("feed > entry").mapIndexed { index, entry ->
            val id = entry.selectFirst("id")?.text()?.trim().orEmpty().ifBlank { "entry_$index" }
            val title = Jsoup.parse(entry.selectFirst("title")?.text().orEmpty()).text().trim()
            val authors = entry.select("author > name").map { it.text().trim() }
                .filter { it.isNotEmpty() }
                .joinToString(", ")
            val summaryRaw = entry.selectFirst("summary")?.text()
                ?: entry.selectFirst("content")?.text()
                ?: ""
            val summary = HtmlFormatter.toExcerpt(summaryRaw, 220)
            val updated = entry.selectFirst("updated")?.text()?.trim().orEmpty()

            val acqLinks = mutableListOf<OpdsAcquisitionLink>()
            var navUrl = ""

            for (link in entry.select("link")) {
                val rel = link.attr("rel").lowercase()
                val type = link.attr("type").lowercase()
                val href = link.attr("href").trim()
                if (href.isBlank()) continue
                val resolved = resolveUrl(baseUrl, href)

                val isAcquisition = rel.contains("opds-spec.org/acquisition") ||
                    type.contains("epub") ||
                    type.contains("pdf") ||
                    type.contains("mobipocket")

                if (isAcquisition && !type.contains("atom+xml") && !type.contains("text/html")) {
                    acqLinks.add(
                        OpdsAcquisitionLink(
                            href = resolved,
                            mimeType = type.ifBlank { guessMimeFromUrl(resolved) },
                            label = formatLabel(type, resolved)
                        )
                    )
                } else if (navUrl.isEmpty() && (
                        rel == "subsection" ||
                            type.contains("opds-catalog") ||
                            type.contains("atom+xml")
                        ) && rel !in setOf("self", "up", "start", "alternate")
                ) {
                    navUrl = resolved
                }
            }

            OpdsEntry(
                id = id,
                title = title.ifBlank { "Untitled Entry" },
                authors = authors,
                summary = summary,
                updated = updated,
                isNavigation = acqLinks.isEmpty() && navUrl.isNotBlank(),
                navigationUrl = navUrl,
                acquisitionLinks = acqLinks
            )
        }

        return OpdsPage(
            title = feedTitle,
            selfUrl = baseUrl,
            searchTemplateUrl = searchHref,
            nextUrl = nextHref,
            entries = entries,
            protocolUsed = "OPDS 1.0"
        )
    }

    fun parseOpds2Json(jsonStr: String, baseUrl: String): OpdsPage {
        val root = JSONObject(jsonStr)
        val metadata = root.optJSONObject("metadata")
        val title = metadata?.optString("title").orEmpty().ifBlank { "OPDS 2.0 Catalog" }

        var searchHref: String? = null
        var nextHref: String? = null
        val links = root.optJSONArray("links")
        if (links != null) {
            for (i in 0 until links.length()) {
                val l = links.optJSONObject(i) ?: continue
                val rel = extractRel(l)
                val href = l.optString("href").trim()
                if (href.isBlank()) continue
                if (rel.contains("search") && searchHref == null) {
                    searchHref = resolveUrl(baseUrl, href)
                } else if (rel.contains("next") && nextHref == null) {
                    nextHref = resolveUrl(baseUrl, href)
                }
            }
        }

        val entries = mutableListOf<OpdsEntry>()

        // 1. Navigation items
        val navArray = root.optJSONArray("navigation")
        if (navArray != null) {
            for (i in 0 until navArray.length()) {
                val nav = navArray.optJSONObject(i) ?: continue
                val href = nav.optString("href").trim()
                val navTitle = nav.optString("title").trim()
                if (href.isNotBlank() && navTitle.isNotBlank()) {
                    entries.add(
                        OpdsEntry(
                            id = "nav_$i",
                            title = navTitle,
                            summary = "Catalog Section",
                            isNavigation = true,
                            navigationUrl = resolveUrl(baseUrl, href)
                        )
                    )
                }
            }
        }

        // 2. Top-level publications
        parseOpds2Publications(root.optJSONArray("publications"), baseUrl, entries)

        // 3. Groups (contain nested navigation and/or publications)
        val groups = root.optJSONArray("groups")
        if (groups != null) {
            for (g in 0 until groups.length()) {
                val grp = groups.optJSONObject(g) ?: continue
                val grpTitle = grp.optJSONObject("metadata")?.optString("title").orEmpty()
                val grpLinks = grp.optJSONArray("links")
                if (grpLinks != null) {
                    for (j in 0 until grpLinks.length()) {
                        val gl = grpLinks.optJSONObject(j) ?: continue
                        val href = gl.optString("href").trim()
                        if (href.isNotBlank() && grpTitle.isNotBlank()) {
                            entries.add(
                                OpdsEntry(
                                    id = "grp_${g}_$j",
                                    title = "▸ $grpTitle",
                                    summary = "Browse full collection",
                                    isNavigation = true,
                                    navigationUrl = resolveUrl(baseUrl, href)
                                )
                            )
                            break
                        }
                    }
                }
                parseOpds2Publications(grp.optJSONArray("publications"), baseUrl, entries)
                val grpNav = grp.optJSONArray("navigation")
                if (grpNav != null) {
                    for (j in 0 until grpNav.length()) {
                        val nav = grpNav.optJSONObject(j) ?: continue
                        val href = nav.optString("href").trim()
                        val t = nav.optString("title").trim()
                        if (href.isNotBlank() && t.isNotBlank()) {
                            entries.add(
                                OpdsEntry(
                                    id = "grpnav_${g}_$j",
                                    title = t,
                                    summary = grpTitle.ifBlank { "Section" },
                                    isNavigation = true,
                                    navigationUrl = resolveUrl(baseUrl, href)
                                )
                            )
                        }
                    }
                }
            }
        }

        return OpdsPage(
            title = title,
            selfUrl = baseUrl,
            searchTemplateUrl = searchHref,
            nextUrl = nextHref,
            entries = entries,
            protocolUsed = "OPDS 2.0"
        )
    }

    private fun parseOpds2Publications(
        pubs: JSONArray?,
        baseUrl: String,
        target: MutableList<OpdsEntry>
    ) {
        if (pubs == null) return
        for (i in 0 until pubs.length()) {
            val pub = pubs.optJSONObject(i) ?: continue
            val meta = pub.optJSONObject("metadata") ?: continue
            val title = meta.optString("title").trim()
            if (title.isBlank()) continue

            val authorField = meta.opt("author")
            val authors = when (authorField) {
                is String -> authorField
                is JSONObject -> authorField.optString("name")
                is JSONArray -> (0 until authorField.length()).mapNotNull { idx ->
                    val a = authorField.opt(idx)
                    when (a) {
                        is String -> a
                        is JSONObject -> a.optString("name")
                        else -> null
                    }
                }.joinToString(", ")
                else -> ""
            }

            val desc = meta.optString("description").trim()
            val acqLinks = mutableListOf<OpdsAcquisitionLink>()
            var detailNav = ""

            val links = pub.optJSONArray("links")
            if (links != null) {
                for (j in 0 until links.length()) {
                    val l = links.optJSONObject(j) ?: continue
                    val href = l.optString("href").trim()
                    val type = l.optString("type").lowercase()
                    val rel = extractRel(l)
                    if (href.isBlank()) continue
                    val resolved = resolveUrl(baseUrl, href)

                    if (rel.contains("acquisition") || type.contains("epub") || type.contains("pdf")) {
                        if (!type.contains("opds+json") && !type.contains("text/html")) {
                            acqLinks.add(
                                OpdsAcquisitionLink(
                                    href = resolved,
                                    mimeType = type.ifBlank { guessMimeFromUrl(resolved) },
                                    label = formatLabel(type, resolved)
                                )
                            )
                        }
                    } else if (detailNav.isEmpty() && (rel.contains("self") || type.contains("opds+json"))) {
                        detailNav = resolved
                    }
                }
            }

            target.add(
                OpdsEntry(
                    id = meta.optString("identifier").ifBlank { "pub_${target.size}" },
                    title = title,
                    authors = authors,
                    summary = HtmlFormatter.toExcerpt(desc, 200),
                    isNavigation = acqLinks.isEmpty() && detailNav.isNotBlank(),
                    navigationUrl = detailNav,
                    acquisitionLinks = acqLinks
                )
            )
        }
    }

    private fun extractRel(obj: JSONObject): String {
        val rel = obj.opt("rel") ?: return ""
        return when (rel) {
            is String -> rel.lowercase()
            is JSONArray -> (0 until rel.length()).mapNotNull { rel.optString(it) }
                .joinToString(" ").lowercase()
            else -> ""
        }
    }

    private fun resolveSearchTemplate(rawUrl: String?, catalog: OpdsCatalog): String? {
        if (rawUrl.isNullOrBlank()) return null
        if (rawUrl.contains("{searchTerms}") || rawUrl.contains("{query}") || rawUrl.contains("{?query}")) {
            return rawUrl
        }
        if (rawUrl.endsWith(".xml", ignoreCase = true) || rawUrl.contains("osd", ignoreCase = true)) {
            return runCatching {
                val req = HttpClients.requestBuilder(
                    url = rawUrl,
                    username = catalog.username,
                    password = catalog.password
                ).build()
                HttpClients.client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@runCatching rawUrl
                    val osd = Jsoup.parse(resp.body?.string().orEmpty(), rawUrl, Parser.xmlParser())
                    val urlEl = osd.select("Url").firstOrNull {
                        it.attr("type").contains("atom", ignoreCase = true) ||
                            it.attr("type").contains("opds", ignoreCase = true)
                    } ?: osd.selectFirst("Url")
                    urlEl?.attr("template")?.takeIf { it.isNotBlank() }?.let { resolveUrl(rawUrl, it) }
                        ?: rawUrl
                }
            }.getOrDefault(rawUrl)
        }
        return rawUrl
    }

    suspend fun downloadBook(
        context: Context,
        title: String,
        link: OpdsAcquisitionLink,
        catalog: OpdsCatalog
    ): Result<Pair<Uri, String>> = withContext(Dispatchers.IO) {
        runCatching {
            val ext = when {
                link.mimeType.contains("epub") || link.href.contains("epub", ignoreCase = true) -> "epub"
                link.mimeType.contains("pdf") || link.href.contains(".pdf", ignoreCase = true) -> "pdf"
                link.mimeType.contains("mobi") -> "mobi"
                else -> "epub"
            }
            val safeName = title.replace(Regex("[^A-Za-z0-9\\u0600-\\u06FF._ -]"), "")
                .trim()
                .take(64)
                .ifBlank { "qalam_book" } + ".$ext"

            val request = HttpClients.requestBuilder(
                url = link.href,
                accept = "${link.mimeType}, application/octet-stream, */*",
                username = catalog.username,
                password = catalog.password
            ).build()

            HttpClients.client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) error("Download failed: HTTP ${response.code}")
                val bytes = response.body?.bytes() ?: error("Empty book file")
                if (bytes.size < 256) error("Downloaded file is empty or blocked (${bytes.size} bytes)")

                val mime = if (ext == "pdf") "application/pdf" else "application/epub+zip"

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val values = ContentValues().apply {
                        put(MediaStore.Downloads.DISPLAY_NAME, safeName)
                        put(MediaStore.Downloads.MIME_TYPE, mime)
                        put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/QalamBooks")
                    }
                    val resolver = context.contentResolver
                    val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                        ?: error("Unable to create Downloads entry")
                    resolver.openOutputStream(uri)?.use { it.write(bytes) }
                        ?: error("Unable to write downloaded ebook")
                    uri to "Downloads/QalamBooks/$safeName"
                } else {
                    val dir = File(context.filesDir, "books").apply { mkdirs() }
                    val file = File(dir, safeName)
                    file.writeBytes(bytes)
                    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                    uri to file.absolutePath
                }
            }
        }
    }

    private fun resolveUrl(baseUrl: String, href: String): String {
        val cleanHref = href.replace("&amp;", "&").trim()
        if (cleanHref.startsWith("http://") || cleanHref.startsWith("https://")) return cleanHref
        return runCatching { URI(baseUrl).resolve(cleanHref).toString() }.getOrDefault(cleanHref)
    }

    private fun guessMimeFromUrl(url: String): String = when {
        url.contains("pdf", ignoreCase = true) -> "application/pdf"
        url.contains("epub", ignoreCase = true) -> "application/epub+zip"
        else -> "application/octet-stream"
    }

    private fun formatLabel(mimeType: String, url: String): String = when {
        mimeType.contains("epub") || url.contains("epub", ignoreCase = true) -> "EPUB"
        mimeType.contains("pdf") || url.contains(".pdf", ignoreCase = true) -> "PDF"
        mimeType.contains("mobi") || url.contains("kindle", ignoreCase = true) -> "MOBI"
        mimeType.contains("text/plain") -> "TXT"
        else -> "BOOK"
    }
}
