package com.qalam.waraq.network

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.qalam.core.eink.net.CoreHttp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.jsoup.Jsoup
import org.jsoup.parser.Parser
import java.io.File
import java.net.URLEncoder

enum class DocumentOrigin(val tag: String) {
    HF_DAILY("HF·PAPER"),
    ARXIV("ARXIV"),
    GITHUB_SPEC("SPEC·MD")
}

data class TechnicalDocument(
    val id: String,
    val origin: DocumentOrigin,
    val title: String,
    val authors: String,
    val publishedLabel: String,
    val summary: String,
    val bodyMarkdown: String = "",
    val arxivId: String = "",
    val pdfUrl: String = "",
    val sourceUrl: String = "",
    val upvotes: Int = 0,
    val isReflowed: Boolean = false
)

object WaraqClients {

    val starterSpecs: List<TechnicalDocument> = listOf(
        TechnicalDocument(
            id = "spec_builtin_agent_ref",
            origin = DocumentOrigin.GITHUB_SPEC,
            title = "Enterprise AI Agent Reference Architecture (Offline Blueprint)",
            authors = "QALAM Architecture Blueprint",
            publishedLabel = "OFFLINE SPEC",
            summary = "Reference pattern for Microsoft Foundry hosted agents, MCP tool boundaries, identity isolation, evaluation loops, and Mermaid 1-bit E-Ink diagrams.",
            sourceUrl = "https://learn.microsoft.com/en-us/azure/architecture/",
            isReflowed = true,
            bodyMarkdown = """
## 1. Architectural Context

Modern enterprise AI deployments fail less from model capability and more from blurred trust boundaries, unmonitored tool latency, and missing evaluation gates. Separating the reasoning plane from deterministic enterprise data connectors keeps blast radius bounded and audits verifiable.

```mermaid
flowchart TD
  User[User / E-Ink Client] -->|Entra ID Token| Gateway[Azure API Gateway]
  Gateway -->|Rate Limit + Safety| Agent[Foundry Hosted Agent]
  Agent -->|MCP Protocol| ToolBus[Curated MCP Tool Registry]
  ToolBus -->|Managed Identity| Search[Azure AI Search RAG]
  ToolBus -->|Scoped RBAC| Data[Enterprise Data Plane]
  Agent -->|Telemetry| Evals[Continuous Eval & Tracing]
```

## 2. Execution & Identity Sequence

Every tool invocation should carry least-privilege identity without leaking raw user credentials into prompt context.

```mermaid
sequenceDiagram
  Client->>Gateway: Signed Request
  Gateway->>Agent: Scoped Session Context
  Agent->>MCPTool: Structured Tool Call
  MCPTool-->>Agent: Grounded Evidence JSON
  Agent-->>Client: Verified Citation Response
```

## 3. Core Production Trade-offs

• Latency vs Verification: Synchronous guardrail checks add 80–200ms but prevent irreversible side-effect execution.
• Context Window vs Retrieval Precision: Hybrid vector + lexical retrieval via Azure AI Search outperforms dumping uncurated documents into long context.
• Stateless Workers vs Durable Memory: Checkpoint agent state externally so retries remain idempotent across transient model 429s.
            """.trimIndent()
        ),
        TechnicalDocument(
            id = "spec_mcp",
            origin = DocumentOrigin.GITHUB_SPEC,
            title = "Model Context Protocol (MCP) — Specification README",
            authors = "modelcontextprotocol",
            publishedLabel = "GITHUB SPEC",
            summary = "Open protocol standardizing how LLM applications connect securely to external tools, prompts, and data resources.",
            sourceUrl = "https://raw.githubusercontent.com/modelcontextprotocol/modelcontextprotocol/main/README.md"
        ),
        TechnicalDocument(
            id = "spec_sk",
            origin = DocumentOrigin.GITHUB_SPEC,
            title = "Microsoft Semantic Kernel — Architecture & SDK Guide",
            authors = "microsoft/semantic-kernel",
            publishedLabel = "GITHUB SPEC",
            summary = "Enterprise SDK for integrating LLMs, plugins, and multi-agent orchestration pipelines in .NET, Python, and Java.",
            sourceUrl = "https://raw.githubusercontent.com/microsoft/semantic-kernel/main/README.md"
        ),
        TechnicalDocument(
            id = "spec_agents_beginners",
            origin = DocumentOrigin.GITHUB_SPEC,
            title = "Microsoft AI Agents for Beginners — Design Patterns",
            authors = "microsoft/ai-agents-for-beginners",
            publishedLabel = "GITHUB SPEC",
            summary = "Structured curriculum covering agentic tool use, RAG, planning, multi-agent systems, and production safety.",
            sourceUrl = "https://raw.githubusercontent.com/microsoft/ai-agents-for-beginners/main/README.md"
        )
    )

    /**
     * Fetches live Hugging Face Daily Papers (https://huggingface.co/api/daily_papers).
     */
    suspend fun fetchHuggingFaceDailyPapers(): Result<List<TechnicalDocument>> = withContext(Dispatchers.IO) {
        runCatching {
            val url = "https://huggingface.co/api/daily_papers?limit=30"
            val req = CoreHttp.requestBuilder(url, accept = "application/json").build()
            CoreHttp.client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("HF Papers HTTP ${resp.code}")
                parseHuggingFaceDailyPapersJson(resp.body?.string().orEmpty())
            }
        }
    }

    fun parseHuggingFaceDailyPapersJson(rawJson: String): List<TechnicalDocument> {
        if (rawJson.isBlank()) return emptyList()
        val arr = JSONArray(rawJson)
        val out = mutableListOf<TechnicalDocument>()
        for (i in 0 until arr.length()) {
            val item = arr.optJSONObject(i) ?: continue
            val paper = item.optJSONObject("paper") ?: item
            val arxivId = paper.optString("id").trim()
            val title = (item.optString("title").ifBlank { paper.optString("title") })
                .replace(Regex("\\s+"), " ").trim()
            if (title.isBlank()) continue

            val summary = (paper.optString("ai_summary").ifBlank {
                item.optString("summary").ifBlank { paper.optString("summary") }
            }).replace(Regex("\\s+"), " ").trim()

            val authorsArr = paper.optJSONArray("authors")
            val authors = buildList {
                if (authorsArr != null) {
                    for (j in 0 until authorsArr.length().coerceAtMost(4)) {
                        val name = authorsArr.optJSONObject(j)?.optString("name").orEmpty().trim()
                        if (name.isNotEmpty()) add(name)
                    }
                }
            }.joinToString(", ")

            val upvotes = paper.optInt("upvotes", item.optInt("upvotes", 0))
            val published = item.optString("publishedAt").ifBlank { paper.optString("publishedAt") }.take(10)
            val pdfUrl = if (arxivId.isNotBlank()) "https://arxiv.org/pdf/$arxivId.pdf" else ""
            val hfUrl = if (arxivId.isNotBlank()) "https://huggingface.co/papers/$arxivId" else "https://huggingface.co/papers"

            out.add(
                TechnicalDocument(
                    id = "hf_${arxivId.ifBlank { i.toString() }}",
                    origin = DocumentOrigin.HF_DAILY,
                    title = title,
                    authors = authors.ifBlank { "Hugging Face Community" },
                    publishedLabel = published.ifBlank { "TODAY" },
                    summary = summary,
                    bodyMarkdown = "## Abstract & HF Summary\n\n$summary",
                    arxivId = arxivId,
                    pdfUrl = pdfUrl,
                    sourceUrl = hfUrl,
                    upvotes = upvotes,
                    isReflowed = false
                )
            )
        }
        return out.sortedByDescending { it.upvotes }
    }

    /**
     * Fetches live arXiv papers by category or keyword search.
     */
    suspend fun fetchArxivPapers(
        category: String = "cs.AI",
        query: String = ""
    ): Result<List<TechnicalDocument>> = withContext(Dispatchers.IO) {
        runCatching {
            val searchExpr = if (query.isBlank()) {
                "cat:$category"
            } else {
                val clean = URLEncoder.encode(query.trim(), "UTF-8")
                "all:$clean"
            }
            val url = "https://export.arxiv.org/api/query?search_query=$searchExpr&sortBy=submittedDate&sortOrder=descending&max_results=20"
            val req = CoreHttp.requestBuilder(url, accept = "application/atom+xml, */*").build()
            CoreHttp.client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("arXiv HTTP ${resp.code}")
                parseArxivAtom(resp.body?.string().orEmpty())
            }
        }
    }

    fun parseArxivAtom(xml: String): List<TechnicalDocument> {
        val doc = Jsoup.parse(xml, "https://arxiv.org", Parser.xmlParser())
        return doc.select("feed > entry").mapNotNull { entry ->
            val rawId = entry.selectFirst("id")?.text()?.trim().orEmpty()
            val arxivId = rawId.substringAfter("/abs/").substringBefore("v").trim()
            val title = entry.selectFirst("title")?.text().orEmpty().replace(Regex("\\s+"), " ").trim()
            if (title.isBlank()) return@mapNotNull null
            val summary = entry.selectFirst("summary")?.text().orEmpty().replace(Regex("\\s+"), " ").trim()
            val authors = entry.select("author > name").take(4).map { it.text().trim() }.joinToString(", ")
            val published = entry.selectFirst("published")?.text().orEmpty().take(10)
            TechnicalDocument(
                id = "arxiv_${arxivId.ifBlank { title.hashCode().toString() }}",
                origin = DocumentOrigin.ARXIV,
                title = title,
                authors = authors,
                publishedLabel = published,
                summary = summary,
                bodyMarkdown = "## Abstract\n\n$summary",
                arxivId = arxivId,
                pdfUrl = if (arxivId.isNotBlank()) "https://arxiv.org/pdf/$arxivId.pdf" else "",
                sourceUrl = if (arxivId.isNotBlank()) "https://arxiv.org/abs/$arxivId" else rawId
            )
        }
    }

    /**
     * Reflows an arXiv/HF paper into crisp single-column E-Ink text via arxiv.org/html -> ar5iv fallback.
     */
    suspend fun reflowArxivPaper(doc: TechnicalDocument): Result<TechnicalDocument> = withContext(Dispatchers.IO) {
        runCatching {
            val id = doc.arxivId.ifBlank { error("No arXiv ID available for HTML reflow") }
            val candidates = listOf(
                "https://arxiv.org/html/$id",
                "https://ar5iv.labs.arxiv.org/html/$id"
            )
            var extracted = ""
            for (url in candidates) {
                runCatching {
                    val req = CoreHttp.requestBuilder(url, accept = "text/html,application/xhtml+xml,*/*").build()
                    CoreHttp.client.newCall(req).execute().use { resp ->
                        if (resp.isSuccessful) {
                            val html = resp.body?.string().orEmpty()
                            if (html.length > 1500) {
                                extracted = extractCleanPaperText(html, url)
                            }
                        }
                    }
                }
                if (extracted.length > 600) break
            }
            if (extracted.length < 300) {
                error("HTML edition unavailable for $id — tap [↓ PDF] to read in Boox NeoReader")
            }
            doc.copy(bodyMarkdown = extracted, isReflowed = true)
        }
    }

    /**
     * Downloads an official arXiv / HF Paper PDF into Downloads/QalamPapers/ for Boox NeoReader.
     */
    suspend fun downloadPaperPdf(
        context: Context,
        doc: TechnicalDocument
    ): Result<Pair<Uri, String>> = withContext(Dispatchers.IO) {
        runCatching {
            val url = doc.pdfUrl.ifBlank {
                if (doc.arxivId.isNotBlank()) "https://arxiv.org/pdf/${doc.arxivId}.pdf" else error("No PDF URL")
            }
            val safeSlug = doc.title.replace(Regex("[^A-Za-z0-9._ -]"), "").trim().take(48).replace(' ', '_')
            val prefix = doc.arxivId.ifBlank { "paper" }
            val fileName = "${prefix}_${safeSlug}.pdf"

            val req = CoreHttp.requestBuilder(url, accept = "application/pdf, */*").build()
            CoreHttp.client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("PDF HTTP ${resp.code}")
                val bytes = resp.body?.bytes() ?: error("Empty PDF body")
                if (bytes.size < 1024) error("Downloaded file is not a valid PDF (${bytes.size} bytes)")

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val values = ContentValues().apply {
                        put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                        put(MediaStore.Downloads.MIME_TYPE, "application/pdf")
                        put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/QalamPapers")
                    }
                    val resolver = context.contentResolver
                    val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                        ?: error("Could not create Downloads/QalamPapers entry")
                    resolver.openOutputStream(uri)?.use { it.write(bytes) }
                        ?: error("Unable to write PDF bytes")
                    uri to "Downloads/QalamPapers/$fileName"
                } else {
                    val dir = File(context.filesDir, "papers").apply { mkdirs() }
                    val file = File(dir, fileName)
                    file.writeBytes(bytes)
                    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                    uri to file.absolutePath
                }
            }
        }
    }

    /**
     * Fetches any GitHub Markdown / RFC / Azure Doc URL (auto-converting github.com/blob URLs to raw).
     */
    suspend fun fetchMarkdownSpec(
        rawOrGithubUrl: String,
        titleOverride: String = "",
        githubPat: String = ""
    ): Result<TechnicalDocument> = withContext(Dispatchers.IO) {
        runCatching {
            val rawUrl = toRawGitHubUrl(rawOrGithubUrl.trim())
            val reqBuilder = CoreHttp.requestBuilder(rawUrl, accept = "text/plain, text/markdown, */*")
            if (githubPat.isNotBlank() && rawUrl.contains("github", ignoreCase = true)) {
                reqBuilder.header("Authorization", "Bearer ${githubPat.trim()}")
            }
            CoreHttp.client.newCall(reqBuilder.build()).execute().use { resp ->
                if (!resp.isSuccessful) error("Spec HTTP ${resp.code}")
                val md = resp.body?.string().orEmpty()
                if (md.isBlank()) error("Empty specification document")
                val inferredTitle = titleOverride.ifBlank {
                    md.lineSequence().firstOrNull { it.trim().startsWith("# ") }?.removePrefix("# ")?.trim()
                        ?: rawUrl.substringAfterLast('/')
                }
                TechnicalDocument(
                    id = "spec_${rawUrl.hashCode()}",
                    origin = DocumentOrigin.GITHUB_SPEC,
                    title = inferredTitle,
                    authors = rawUrl.substringAfter("://").substringBefore("/"),
                    publishedLabel = "MARKDOWN SPEC",
                    summary = md.replace(Regex("[#*`>\\[\\]]"), "").replace(Regex("\\s+"), " ").trim().take(220),
                    bodyMarkdown = md,
                    sourceUrl = rawOrGithubUrl.trim(),
                    isReflowed = true
                )
            }
        }
    }

    fun toRawGitHubUrl(url: String): String {
        val trimmed = url.trim()
        if (trimmed.startsWith("https://github.com/") && trimmed.contains("/blob/")) {
            return trimmed
                .replace("https://github.com/", "https://raw.githubusercontent.com/")
                .replace("/blob/", "/")
        }
        return trimmed
    }

    private fun extractCleanPaperText(html: String, baseUrl: String): String {
        val doc = Jsoup.parse(html, baseUrl)
        doc.select("script, style, nav, header, footer, .ltx_page_footer, .ltx_bibliography, .ltx_role_refnum, figure figcaption").remove()
        val root = doc.selectFirst("article.ltx_document, article, main") ?: doc.body()
        val blocks = mutableListOf<String>()
        for (el in root.select("h1, h2, h3, h4, p, blockquote, pre")) {
            val txt = el.text().replace(Regex("\\s+"), " ").trim()
            if (txt.length < 15 && !el.normalName().startsWith("h")) continue
            val formatted = when (el.normalName()) {
                "h1", "h2" -> "## $txt"
                "h3", "h4" -> "### $txt"
                "blockquote" -> "> $txt"
                "pre" -> "```\n${el.wholeText().trim().take(1400)}\n```"
                else -> txt
            }
            if (blocks.lastOrNull() != formatted) blocks.add(formatted)
            if (blocks.size >= 160) break // Keep very large papers snappy on 7" E-Ink
        }
        return blocks.joinToString("\n\n")
    }
}
