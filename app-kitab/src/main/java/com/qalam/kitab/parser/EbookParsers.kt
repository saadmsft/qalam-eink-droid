package com.qalam.kitab.parser

import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import org.jsoup.parser.Parser
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.Charset
import java.util.zip.ZipFile

data class BookChapter(
    val title: String,
    val content: String
)

data class ParsedBook(
    val format: String,
    val title: String,
    val author: String,
    val chapters: List<BookChapter>,
    val isPdf: Boolean = false
)

/**
 * Pure-Kotlin multi-format E-Book parser supporting:
 * - EPUB (.epub) via ZipFile + Jsoup OPF/spine/XHTML extraction
 * - MOBI / PRC / AZW (.mobi, .prc, .azw, .azw3 DRM-free) via PalmDB + PalmDOC LZ77 decompressor
 * - FB2 (.fb2 FictionBook XML)
 * - HTML / XHTML, Markdown (.md), Plain Text (.txt)
 * - PDF (.pdf) handled natively via Android PdfRenderer
 */
object EbookParsers {

    fun parseFile(file: File, displayFileName: String = file.name): ParsedBook {
        val ext = displayFileName.substringAfterLast('.', "").lowercase()
        val fallbackTitle = displayFileName.substringBeforeLast('.')
            .replace(Regex("[_-]+"), " ")
            .trim()
            .ifBlank { "Untitled Book" }

        return when (ext) {
            "pdf" -> ParsedBook(
                format = "PDF",
                title = fallbackTitle,
                author = "PDF Document",
                chapters = emptyList(),
                isPdf = true
            )
            "epub" -> parseEpub(file, fallbackTitle)
            "mobi", "prc", "azw", "azw3" -> parseMobi(file.readBytes(), fallbackTitle)
            "fb2" -> parseFb2(file.readText(Charsets.UTF_8), fallbackTitle)
            "html", "htm", "xhtml" -> {
                val structured = htmlToStructuredBlocks(file.readText(Charsets.UTF_8))
                ParsedBook("HTML", fallbackTitle, "HTML Document", splitTextIntoChapters(structured))
            }
            else -> parseMarkdownOrText(file.readText(Charsets.UTF_8), fallbackTitle, ext.ifBlank { "TXT" })
        }
    }

    // ---------- 1. EPUB Parser ----------

    fun parseEpub(file: File, fallbackTitle: String): ParsedBook {
        ZipFile(file).use { zip ->
            fun readEntryText(path: String): String {
                val clean = path.trimStart('/')
                val entry = zip.getEntry(clean)
                    ?: zip.entries().asSequence().firstOrNull { it.name.equals(clean, ignoreCase = true) }
                    ?: return ""
                return zip.getInputStream(entry).bufferedReader(Charsets.UTF_8).use { it.readText() }
            }

            val containerXml = readEntryText("META-INF/container.xml")
            val containerDoc = Jsoup.parse(containerXml, "", Parser.xmlParser())
            val opfPath = containerDoc.selectFirst("rootfile")?.attr("full-path").orEmpty()
            if (opfPath.isBlank()) error("Invalid EPUB: missing META-INF/container.xml rootfile")

            val opfDir = if (opfPath.contains('/')) opfPath.substringBeforeLast('/') + "/" else ""
            val opfXml = readEntryText(opfPath)
            val opfDoc = Jsoup.parse(opfXml, "", Parser.xmlParser())

            val title = opfDoc.selectFirst("metadata > dc|title, metadata > title")?.text()?.trim()
                ?.takeIf { it.isNotBlank() } ?: fallbackTitle
            val author = opfDoc.selectFirst("metadata > dc|creator, metadata > creator")?.text()?.trim()
                ?.takeIf { it.isNotBlank() } ?: "EPUB Edition"

            val manifest = mutableMapOf<String, String>()
            for (item in opfDoc.select("manifest > item")) {
                val id = item.attr("id")
                val href = item.attr("href")
                if (id.isNotBlank() && href.isNotBlank()) manifest[id] = href
            }

            val spineRefs = opfDoc.select("spine > itemref").mapNotNull { it.attr("idref").takeIf(String::isNotBlank) }
            val chapters = mutableListOf<BookChapter>()

            for (idref in spineRefs) {
                val href = manifest[idref] ?: continue
                val fullPath = resolveZipPath(opfDir, href)
                val html = readEntryText(fullPath)
                if (html.length < 20) continue
                val body = htmlToStructuredBlocks(html)
                if (body.length < 20) continue
                val heading = Regex("^##+\\s+(.+)$", RegexOption.MULTILINE).find(body)?.groupValues?.get(1)?.trim()
                chapters.add(
                    BookChapter(
                        title = heading?.take(64) ?: "Section ${chapters.size + 1}",
                        content = body
                    )
                )
            }

            if (chapters.isEmpty()) {
                error("No readable text chapters found in EPUB (may be image-only or DRM-locked).")
            }

            return ParsedBook(format = "EPUB", title = title, author = author, chapters = chapters)
        }
    }

    private fun resolveZipPath(baseDir: String, href: String): String {
        val clean = href.substringBefore('#').trim()
        val decoded = runCatching { java.net.URLDecoder.decode(clean, "UTF-8") }.getOrDefault(clean)
        val stack = ArrayDeque<String>()
        for (part in baseDir.split('/').filter { it.isNotBlank() }) stack.addLast(part)
        for (part in decoded.split('/')) {
            when {
                part.isBlank() || part == "." -> Unit
                part == ".." -> if (stack.isNotEmpty()) stack.removeLast()
                else -> stack.addLast(part)
            }
        }
        return stack.joinToString("/")
    }

    // ---------- 2. MOBI / PRC / AZW (DRM-Free PalmDB + PalmDOC LZ77) ----------

    fun parseMobi(bytes: ByteArray, fallbackTitle: String): ParsedBook {
        if (bytes.size < 100) error("File too small to be a valid MOBI/PRC ebook")
        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.BIG_ENDIAN)

        val rawDbName = String(bytes, 0, 32, Charsets.ISO_8859_1).substringBefore('\u0000').trim()
        val numRecords = buf.getShort(76).toInt() and 0xFFFF
        if (numRecords < 2 || 78 + numRecords * 8 > bytes.size) {
            error("Invalid PalmDB record table in MOBI file")
        }

        val offsets = IntArray(numRecords + 1)
        for (i in 0 until numRecords) {
            offsets[i] = buf.getInt(78 + i * 8)
        }
        offsets[numRecords] = bytes.size

        val r0Start = offsets[0]
        val r0End = offsets[1].coerceAtMost(bytes.size)
        if (r0Start >= r0End || r0End - r0Start < 16) error("Invalid MOBI Record 0 header")
        val r0 = bytes.copyOfRange(r0Start, r0End)
        val r0Buf = ByteBuffer.wrap(r0).order(ByteOrder.BIG_ENDIAN)

        val compression = r0Buf.getShort(0).toInt() and 0xFFFF
        val textRecordCount = r0Buf.getShort(8).toInt() and 0xFFFF
        val encryptionType = r0Buf.getShort(12).toInt() and 0xFFFF

        if (encryptionType != 0) {
            error("DRM-encrypted MOBI/AZW detected. KITAB supports DRM-free MOBI/PRC/AZW ebooks.")
        }
        if (compression != 1 && compression != 2) {
            error("Unsupported MOBI compression ($compression). PalmDOC (2) & uncompressed (1) are supported.")
        }

        var encoding = 65001
        var title = rawDbName.ifBlank { fallbackTitle }
        var extraFlags = 0

        if (r0.size >= 132) {
            val magic = String(r0, 16, 4, Charsets.ISO_8859_1)
            if (magic == "MOBI") {
                val mobiHeaderLen = r0Buf.getInt(20)
                encoding = r0Buf.getInt(28)
                val fullNameOffset = r0Buf.getInt(84)
                val fullNameLen = r0Buf.getInt(88)
                if (fullNameOffset > 0 && fullNameLen > 0 && fullNameOffset + fullNameLen <= r0.size) {
                    val cs = if (encoding == 65001) Charsets.UTF_8 else Charset.forName("windows-1252")
                    val candidate = String(r0, fullNameOffset, fullNameLen, cs).trim()
                    if (candidate.isNotBlank()) title = candidate
                }
                if (mobiHeaderLen >= 228 && r0.size >= 244) {
                    extraFlags = r0Buf.getShort(242).toInt() and 0xFFFF
                }
            }
        }

        val combined = ByteArrayOutputStream()
        val maxRec = minOf(textRecordCount, numRecords - 1)
        for (r in 1..maxRec) {
            val s = offsets[r].coerceIn(0, bytes.size)
            val e = offsets[r + 1].coerceIn(s, bytes.size)
            var slice = bytes.copyOfRange(s, e)
            if (extraFlags != 0) slice = stripMobiExtraFlags(slice, extraFlags)
            val plain = if (compression == 2) palmDocDecompress(slice) else slice
            combined.write(plain)
        }

        val charset = if (encoding == 65001) Charsets.UTF_8 else Charset.forName("windows-1252")
        val rawHtml = String(combined.toByteArray(), charset)

        val splitSections = rawHtml
            .split(Regex("<mbp:pagebreak\\s*/?>", RegexOption.IGNORE_CASE))
            .map { htmlToStructuredBlocks(it) }
            .filter { it.length > 20 }

        val chapters = if (splitSections.isNotEmpty()) {
            splitSections.mapIndexed { idx, txt ->
                val h = Regex("^##+\\s+(.+)$", RegexOption.MULTILINE).find(txt)?.groupValues?.get(1)?.trim()
                BookChapter(title = h?.take(64) ?: "Chapter ${idx + 1}", content = txt)
            }
        } else {
            splitTextIntoChapters(htmlToStructuredBlocks(rawHtml))
        }

        return ParsedBook(format = "MOBI", title = title, author = "MOBI Edition", chapters = chapters)
    }

    fun palmDocDecompress(src: ByteArray): ByteArray {
        val out = ByteArrayOutputStream(src.size * 2)
        val acc = ArrayList<Byte>(src.size * 2)
        var i = 0
        while (i < src.size) {
            val b = src[i++].toInt() and 0xFF
            when {
                b == 0x00 || b in 0x09..0x7F -> {
                    val v = b.toByte()
                    out.write(b)
                    acc.add(v)
                }
                b in 0x01..0x08 -> {
                    var k = 0
                    while (k < b && i < src.size) {
                        val v = src[i++]
                        out.write(v.toInt() and 0xFF)
                        acc.add(v)
                        k++
                    }
                }
                b in 0x80..0xBF -> {
                    if (i >= src.size) break
                    val b2 = src[i++].toInt() and 0xFF
                    val pair = ((b shl 8) or b2) and 0x3FFF
                    val distance = pair ushr 3
                    val length = (pair and 0x07) + 3
                    if (distance in 1..acc.size) {
                        for (k in 0 until length) {
                            val v = acc[acc.size - distance]
                            out.write(v.toInt() and 0xFF)
                            acc.add(v)
                        }
                    }
                }
                else -> {
                    // 0xC0..0xFF -> space + (b ^ 0x80)
                    out.write(0x20)
                    acc.add(0x20.toByte())
                    val ch = (b xor 0x80)
                    out.write(ch)
                    acc.add(ch.toByte())
                }
            }
        }
        return out.toByteArray()
    }

    private fun stripMobiExtraFlags(rec: ByteArray, extraFlags: Int): ByteArray {
        var end = rec.size
        for (bit in 1 until 16) {
            if ((extraFlags and (1 shl bit)) != 0 && end > 0) {
                var size = 0
                var shift = 0
                var p = end - 1
                while (p >= 0 && shift < 28) {
                    val v = rec[p--].toInt() and 0xFF
                    size = size or ((v and 0x7F) shl shift)
                    shift += 7
                    if ((v and 0x80) != 0) break
                }
                if (size in 1..end) end -= size
            }
        }
        if ((extraFlags and 1) != 0 && end > 0) {
            val overlap = ((rec[end - 1].toInt() and 0x03) + 1)
            if (overlap <= end) end -= overlap
        }
        return if (end == rec.size) rec else rec.copyOfRange(0, end)
    }

    // ---------- 3. FB2, HTML, Markdown & Plain Text ----------

    fun parseFb2(xml: String, fallbackTitle: String): ParsedBook {
        val doc = Jsoup.parse(xml, "", Parser.xmlParser())
        val title = doc.selectFirst("book-title")?.text()?.trim()?.takeIf(String::isNotBlank) ?: fallbackTitle
        val first = doc.selectFirst("author > first-name")?.text()?.trim().orEmpty()
        val last = doc.selectFirst("author > last-name")?.text()?.trim().orEmpty()
        val author = "$first $last".trim().ifBlank { "FictionBook" }

        val sections = doc.select("body > section")
        val chapters = sections.mapIndexedNotNull { idx, sec ->
            val chTitle = sec.selectFirst("> title")?.text()?.replace(Regex("\\s+"), " ")?.trim()
                ?.takeIf(String::isNotBlank) ?: "Chapter ${idx + 1}"
            val body = sec.select("p, subtitle, cite")
                .map { it.text().replace(Regex("\\s+"), " ").trim() }
                .filter { it.isNotEmpty() }
                .joinToString("\n\n")
            if (body.length > 10) BookChapter(chTitle, body) else null
        }

        return ParsedBook(
            format = "FB2",
            title = title,
            author = author,
            chapters = chapters.ifEmpty { splitTextIntoChapters(doc.text()) }
        )
    }

    fun parseMarkdownOrText(raw: String, fallbackTitle: String, ext: String): ParsedBook {
        val clean = raw.replace("\r\n", "\n").trim()
        val title = Regex("^#\\s+(.+)$", RegexOption.MULTILINE).find(clean)?.groupValues?.get(1)?.trim()
            ?: fallbackTitle
        val parts = clean.split(Regex("\n(?=#{1,2}\\s+)"))
        val chapters = if (parts.size > 1) {
            parts.mapIndexedNotNull { idx, p ->
                val trimmed = p.trim()
                if (trimmed.isEmpty()) return@mapIndexedNotNull null
                val h = Regex("^#{1,2}\\s+(.+)$", RegexOption.MULTILINE).find(trimmed)?.groupValues?.get(1)?.trim()
                BookChapter(
                    title = h?.take(64) ?: "Section ${idx + 1}",
                    content = trimmed.replaceFirst(Regex("^#\\s+"), "## ")
                )
            }
        } else {
            splitTextIntoChapters(clean)
        }
        return ParsedBook(format = ext.uppercase(), title = title, author = "Local Document", chapters = chapters)
    }

    private fun htmlToStructuredBlocks(html: String): String {
        val doc = Jsoup.parse(html)
        doc.select("script, style, noscript, nav, svg").remove()
        val blocks = mutableListOf<String>()

        fun emit(s: String) {
            val clean = s.replace(Regex("[ \\t\\x0B\\f\\r]+"), " ").replace(Regex(" *\\n *"), "\n").trim()
            if (clean.isNotEmpty() && blocks.lastOrNull() != clean) blocks.add(clean)
        }

        fun walk(el: Element) {
            for (c in el.children()) {
                when (c.normalName()) {
                    "script", "style", "nav", "svg" -> Unit
                    "h1", "h2" -> emit("## ${c.text().trim()}")
                    "h3", "h4" -> emit("### ${c.text().trim()}")
                    "blockquote" -> emit("> ${c.text().trim()}")
                    "pre" -> emit("```\n${c.wholeText().trim().take(2000)}\n```")
                    "p" -> emit(c.text().trim())
                    "li" -> emit("• ${c.text().trim()}")
                    else -> {
                        if (c.children().isNotEmpty()) walk(c)
                        else {
                            val t = c.text().trim()
                            if (t.length >= 25) emit(t)
                        }
                    }
                }
            }
        }
        walk(doc.body())
        if (blocks.isEmpty()) emit(doc.body().text())
        return blocks.joinToString("\n\n")
    }

    private fun splitTextIntoChapters(text: String, chunkSize: Int = 9000): List<BookChapter> {
        val clean = text.trim()
        if (clean.isEmpty()) return listOf(BookChapter("Empty", "No readable text found."))
        val out = mutableListOf<BookChapter>()
        var start = 0
        while (start < clean.length) {
            var end = (start + chunkSize).coerceAtMost(clean.length)
            if (end < clean.length) {
                val brk = clean.lastIndexOf("\n\n", end)
                if (brk > start + 1800) end = brk
            }
            out.add(BookChapter("Part ${out.size + 1}", clean.substring(start, end).trim()))
            start = end
        }
        return out
    }
}
