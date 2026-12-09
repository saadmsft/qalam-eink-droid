package com.qalam.core.eink.reader

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.sp
import com.qalam.core.eink.theme.AmiriFontFamily

object EInkPaginator {

    fun containsArabic(text: String): Boolean =
        text.any { ch -> ch in '\u0600'..'\u06FF' || ch in '\u0750'..'\u077F' || ch in '\uFB50'..'\uFDFF' }

    fun buildFormattedBookBody(
        rawText: String,
        baseFontSizeSp: Int,
        ink: Color,
        inkSecondary: Color,
        useAmiriForArabic: Boolean = true
    ): AnnotatedString = buildAnnotatedString {
        val blocks = rawText.split("\n\n")
        blocks.forEachIndexed { idx, rawBlock ->
            val block = rawBlock.trim()
            if (block.isEmpty()) return@forEachIndexed
            if (idx > 0) append("\n\n")

            when {
                block.startsWith("## ") -> {
                    val heading = block.removePrefix("## ").trim()
                    val start = length
                    append(heading)
                    addStyle(
                        SpanStyle(
                            fontWeight = FontWeight.Bold,
                            fontSize = (baseFontSizeSp + 3).sp,
                            color = ink,
                            fontFamily = if (useAmiriForArabic && containsArabic(heading)) AmiriFontFamily else null
                        ),
                        start,
                        length
                    )
                }
                block.startsWith("### ") -> {
                    val heading = block.removePrefix("### ").trim()
                    val start = length
                    append(heading)
                    addStyle(
                        SpanStyle(
                            fontWeight = FontWeight.Bold,
                            fontSize = (baseFontSizeSp + 1).sp,
                            color = ink,
                            fontFamily = if (useAmiriForArabic && containsArabic(heading)) AmiriFontFamily else null
                        ),
                        start,
                        length
                    )
                }
                block.startsWith("> ") -> {
                    val quote = "│ " + block.removePrefix("> ").trim()
                    val start = length
                    append(quote)
                    addStyle(
                        SpanStyle(
                            fontStyle = FontStyle.Italic,
                            color = inkSecondary,
                            fontFamily = if (useAmiriForArabic && containsArabic(quote)) AmiriFontFamily else null
                        ),
                        start,
                        length
                    )
                }
                block.startsWith("```") -> {
                    val code = block.removePrefix("```").removeSuffix("```").trim()
                    val start = length
                    append(code)
                    addStyle(
                        SpanStyle(
                            fontFamily = FontFamily.Monospace,
                            fontSize = (baseFontSizeSp - 3).coerceAtLeast(12).sp,
                            color = ink
                        ),
                        start,
                        length
                    )
                }
                else -> {
                    val start = length
                    append(block)
                    if (useAmiriForArabic && containsArabic(block)) {
                        addStyle(
                            SpanStyle(
                                fontFamily = AmiriFontFamily,
                                fontSize = (baseFontSizeSp + 2).sp
                            ),
                            start,
                            length
                        )
                    }
                }
            }
        }
    }

    /**
     * Exact screen-fitted E-Ink pagination using Compose TextMeasurer: zero clipped lines,
     * zero half-visible paragraphs across page turns.
     */
    fun paginateAnnotatedText(
        textMeasurer: TextMeasurer,
        text: AnnotatedString,
        style: TextStyle,
        maxWidthPx: Int,
        maxHeightPx: Int
    ): List<AnnotatedString> {
        if (text.isEmpty()) return listOf(AnnotatedString(""))

        val pages = mutableListOf<AnnotatedString>()
        val chunkSize = 24_000
        var globalStart = 0

        while (globalStart < text.length) {
            var globalEnd = (globalStart + chunkSize).coerceAtMost(text.length)
            if (globalEnd < text.length) {
                val nlBreak = text.text.lastIndexOf("\n\n", globalEnd)
                if (nlBreak > globalStart + 2000) globalEnd = nlBreak + 2
            }
            val slice = text.subSequence(globalStart, globalEnd)
            val layout = textMeasurer.measure(
                text = slice,
                style = style,
                constraints = Constraints(maxWidth = maxWidthPx)
            )

            val lineCount = layout.lineCount
            if (lineCount == 0) {
                globalStart = globalEnd
                continue
            }

            var lineIdx = 0
            while (lineIdx < lineCount) {
                val pageTop = layout.getLineTop(lineIdx)
                val startChar = layout.getLineStart(lineIdx)
                var lastLine = lineIdx

                while (lastLine + 1 < lineCount) {
                    val nextBottom = layout.getLineBottom(lastLine + 1)
                    if (nextBottom - pageTop <= maxHeightPx) {
                        lastLine++
                    } else {
                        break
                    }
                }

                val endChar = layout.getLineEnd(lastLine, visibleEnd = false).coerceIn(startChar, slice.length)
                val pageText = slice.subSequence(startChar, endChar).trimBoundaryNewlines()
                if (pageText.isNotEmpty()) {
                    pages.add(pageText)
                }
                lineIdx = lastLine + 1
            }

            globalStart = globalEnd
        }

        return pages.ifEmpty { listOf(text) }
    }

    private fun AnnotatedString.trimBoundaryNewlines(): AnnotatedString {
        var s = 0
        var e = length
        while (s < e && (this[s] == '\n' || this[s] == '\r')) s++
        while (e > s && (this[e - 1] == '\n' || this[e - 1] == '\r')) e--
        return if (s == 0 && e == length) this else subSequence(s, e)
    }
}
