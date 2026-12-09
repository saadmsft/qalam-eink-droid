package com.qalam.kitab

import com.qalam.kitab.parser.EbookParsers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class KitabParserTest {

    @Test
    fun parsesValidEpubArchiveWithOpfSpineAndArabicContent() {
        val tmp = File.createTempFile("test_book_", ".epub")
        try {
            ZipOutputStream(tmp.outputStream()).use { zos ->
                fun add(name: String, content: String) {
                    zos.putNextEntry(ZipEntry(name))
                    zos.write(content.toByteArray(Charsets.UTF_8))
                    zos.closeEntry()
                }
                add(
                    "META-INF/container.xml",
                    """<?xml version="1.0"?><container version="1.0"><rootfiles><rootfile full-path="OEBPS/content.opf"/></rootfiles></container>"""
                )
                add(
                    "OEBPS/content.opf",
                    """<?xml version="1.0"?><package><metadata xmlns:dc="http://purl.org/dc/elements/1.1/"><dc:title>Alchemy of Happiness</dc:title><dc:creator>Al-Ghazali</dc:creator></metadata><manifest><item id="ch1" href="ch1.xhtml"/></manifest><spine><itemref idref="ch1"/></spine></package>"""
                )
                add(
                    "OEBPS/ch1.xhtml",
                    """<html><body><h1>Chapter One: Self-Knowledge</h1><p>Knowledge of the heart is the key to spiritual clarity. معرفة النفس مفتاح معرفة الحق.</p></body></html>"""
                )
            }
            val parsed = EbookParsers.parseEpub(tmp, "Fallback")
            assertEquals("EPUB", parsed.format)
            assertEquals("Alchemy of Happiness", parsed.title)
            assertEquals("Al-Ghazali", parsed.author)
            assertEquals(1, parsed.chapters.size)
            assertTrue(parsed.chapters[0].content.contains("معرفة النفس"))
        } finally {
            tmp.delete()
        }
    }

    @Test
    fun decompressesPalmDocLz77AndParsesMobiBinary() {
        // Compress "Hello World" using PalmDOC space-pair (0xC0 | 'W' -> space + 'W')
        val encoded = byteArrayOf('H'.code.toByte(), 'e'.code.toByte(), 'l'.code.toByte(), 'l'.code.toByte(), 'o'.code.toByte(), (0x80 or 'W'.code).toByte(), 'o'.code.toByte(), 'r'.code.toByte(), 'l'.code.toByte(), 'd'.code.toByte())
        val plain = String(EbookParsers.palmDocDecompress(encoded), Charsets.UTF_8)
        assertEquals("Hello World", plain)

        // Build minimal uncompressed MOBI PalmDB binary with 2 records (Record 0 header + Record 1 HTML)
        val htmlText = "<html><body><h1>Mobi Test</h1><p>This is a genuine DRM-free MOBI book parsed natively in Kotlin.</p></body></html>".toByteArray(Charsets.UTF_8)
        val rec0 = ByteArray(140)
        val r0Buf = ByteBuffer.wrap(rec0).order(ByteOrder.BIG_ENDIAN)
        r0Buf.putShort(0, 1) // uncompressed
        r0Buf.putShort(8, 1) // 1 text record
        r0Buf.putShort(12, 0) // no DRM
        "MOBI".toByteArray().copyInto(rec0, 16)
        r0Buf.putInt(28, 65001) // UTF-8

        val out = ByteArrayOutputStream()
        val header = ByteArray(78 + 2 * 8)
        "TestMobiBook".toByteArray().copyInto(header, 0)
        val hBuf = ByteBuffer.wrap(header).order(ByteOrder.BIG_ENDIAN)
        hBuf.putShort(76, 2) // 2 records
        val rec0Off = header.size
        val rec1Off = rec0Off + rec0.size
        hBuf.putInt(78, rec0Off)
        hBuf.putInt(86, rec1Off)
        out.write(header)
        out.write(rec0)
        out.write(htmlText)

        val parsed = EbookParsers.parseMobi(out.toByteArray(), "Fallback")
        assertEquals("MOBI", parsed.format)
        assertEquals("TestMobiBook", parsed.title)
        assertTrue(parsed.chapters.first().content.contains("DRM-free MOBI book"))
    }

    @Test
    fun parsesFb2XmlAndMarkdownChapters() {
        val fb2 = """
            <FictionBook>
              <description><title-info><book-title>Sufi Tales</book-title><author><first-name>Jalal</first-name><last-name>Rumi</last-name></author></title-info></description>
              <body><section><title><p>Book I</p></title><p>Listen to the reed flute as it tells a story of longing.</p></section></body>
            </FictionBook>
        """.trimIndent()
        val parsed = EbookParsers.parseFb2(fb2, "Fallback")
        assertEquals("FB2", parsed.format)
        assertEquals("Sufi Tales", parsed.title)
        assertEquals("Jalal Rumi", parsed.author)
        assertTrue(parsed.chapters[0].content.contains("reed flute"))
    }
}
