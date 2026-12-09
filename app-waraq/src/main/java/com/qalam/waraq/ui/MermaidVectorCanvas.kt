package com.qalam.waraq.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qalam.core.eink.theme.LocalEInkColors
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

sealed class ParsedMermaidDiagram {
    data class Flow(
        val nodes: List<FlowNode>,
        val edges: List<FlowEdge>
    ) : ParsedMermaidDiagram()

    data class Sequence(
        val actors: List<String>,
        val messages: List<SeqMessage>
    ) : ParsedMermaidDiagram()
}

data class FlowNode(val id: String, val label: String)
data class FlowEdge(val fromId: String, val toId: String, val label: String = "")
data class SeqMessage(val from: String, val to: String, val label: String, val dashed: Boolean)

object MermaidDiagramParser {

    private val mermaidBlockRegex = Regex("```mermaid\\s*([\\s\\S]*?)```", RegexOption.IGNORE_CASE)

    fun extractMermaidBlocks(markdown: String): List<String> =
        mermaidBlockRegex.findAll(markdown).map { it.groupValues[1].trim() }.filter { it.isNotEmpty() }.toList()

    fun stripMermaidBlocks(markdown: String): String =
        mermaidBlockRegex.replace(markdown, "\n\n[ ▸ 1-BIT VECTOR ARCHITECTURE DIAGRAM — OPEN DIAGRAMS TAB ABOVE ]\n\n")

    fun parse(code: String): ParsedMermaidDiagram {
        val lines = code.lines().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("%%") }
        val header = lines.firstOrNull()?.lowercase().orEmpty()
        return if (header.startsWith("sequencediagram")) {
            parseSequence(lines.drop(1))
        } else {
            parseFlow(lines.drop(1))
        }
    }

    private fun parseSequence(lines: List<String>): ParsedMermaidDiagram.Sequence {
        val actors = linkedSetOf<String>()
        val messages = mutableListOf<SeqMessage>()
        val msgRegex = Regex("^([A-Za-z0-9_ .-]+?)(-->>|->>|-->|->)([A-Za-z0-9_ .-]+?):(.*)$")

        for (line in lines) {
            if (line.startsWith("participant ", true) || line.startsWith("actor ", true)) {
                val name = line.substringAfter(" ").substringBefore(" as ").trim()
                if (name.isNotEmpty()) actors.add(name)
                continue
            }
            val m = msgRegex.find(line) ?: continue
            val from = m.groupValues[1].trim()
            val arrow = m.groupValues[2]
            val to = m.groupValues[3].trim()
            val label = m.groupValues[4].trim()
            actors.add(from)
            actors.add(to)
            messages.add(SeqMessage(from, to, label, dashed = arrow.contains("--")))
        }
        return ParsedMermaidDiagram.Sequence(actors.toList(), messages)
    }

    private fun parseFlow(lines: List<String>): ParsedMermaidDiagram.Flow {
        val nodeMap = linkedMapOf<String, String>()
        val edges = mutableListOf<FlowEdge>()
        val edgeRegex = Regex("^(.+?)(?:-->|---|==>)(?:\\|([^|]+)\\|)?\\s*(.+)$")

        fun parseNodeToken(raw: String): String {
            val token = raw.trim().trimEnd(';')
            val bracketIdx = token.indexOfFirst { it in charArrayOf('[', '(', '{') }
            return if (bracketIdx > 0) {
                val id = token.substring(0, bracketIdx).trim()
                val label = token.substring(bracketIdx)
                    .trim('[', ']', '(', ')', '{', '}', '"')
                    .trim()
                if (id.isNotEmpty()) nodeMap[id] = label.ifBlank { id }
                id
            } else {
                val id = token.replace(Regex("[^A-Za-z0-9_-]"), "").ifBlank { token }
                nodeMap.putIfAbsent(id, id)
                id
            }
        }

        for (line in lines) {
            if (line.startsWith("subgraph", true) || line.equals("end", true) || line.startsWith("style ", true)) continue
            val m = edgeRegex.find(line)
            if (m != null) {
                val fromId = parseNodeToken(m.groupValues[1])
                val edgeLabel = m.groupValues[2].trim()
                val toId = parseNodeToken(m.groupValues[3])
                if (fromId.isNotEmpty() && toId.isNotEmpty()) {
                    edges.add(FlowEdge(fromId, toId, edgeLabel))
                }
            }
        }

        val nodes = nodeMap.map { (id, label) -> FlowNode(id, label) }
        return ParsedMermaidDiagram.Flow(nodes, edges)
    }
}

/**
 * Native 1-bit E-Ink vector renderer for Mermaid flowcharts & sequence diagrams.
 * Crisp pure-black lines and labels on pure-white Carta glass with zero blurry bitmaps.
 */
@Composable
fun MermaidVectorCard(
    index: Int,
    mermaidSource: String,
    modifier: Modifier = Modifier
) {
    val c = LocalEInkColors.current
    val parsed = remember(mermaidSource) { MermaidDiagramParser.parse(mermaidSource) }
    val measurer = rememberTextMeasurer()

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(c.paper)
            .border(1.5.dp, c.borderStrong)
            .padding(10.dp)
    ) {
        val kindLabel = when (parsed) {
            is ParsedMermaidDiagram.Flow -> "FLOWCHART // ${parsed.nodes.size} NODES"
            is ParsedMermaidDiagram.Sequence -> "SEQUENCE // ${parsed.actors.size} ACTORS"
        }
        Text(
            text = "DIAGRAM %02d · %s".format(index + 1, kindLabel),
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            fontSize = 10.sp,
            color = c.ink
        )
        Spacer(Modifier.height(6.dp))

        when (parsed) {
            is ParsedMermaidDiagram.Flow -> {
                val rows = ((parsed.nodes.size + 1) / 2).coerceAtLeast(1)
                val canvasHeight = (rows * 94 + 36).coerceIn(180, 560).dp
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(canvasHeight)
                ) {
                    val nodes = parsed.nodes
                    if (nodes.isEmpty()) return@Canvas
                    val cols = if (nodes.size <= 3) 1 else 2
                    val boxW = if (cols == 1) size.width * 0.72f else size.width * 0.42f
                    val boxH = 54.dp.toPx()
                    val vGap = 32.dp.toPx()

                    val centers = mutableMapOf<String, Offset>()
                    val rects = mutableMapOf<String, Pair<Offset, Size>>()

                    nodes.forEachIndexed { idx, node ->
                        val col = idx % cols
                        val row = idx / cols
                        val x = if (cols == 1) {
                            (size.width - boxW) / 2f
                        } else {
                            if (col == 0) size.width * 0.04f else size.width * 0.54f
                        }
                        val y = 10.dp.toPx() + row * (boxH + vGap)
                        centers[node.id] = Offset(x + boxW / 2f, y + boxH / 2f)
                        rects[node.id] = Offset(x, y) to Size(boxW, boxH)
                    }

                    val labelStyle = TextStyle(
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.sp,
                        color = c.ink
                    )
                    val edgeStyle = TextStyle(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 8.5.sp,
                        color = c.inkMuted
                    )

                    // Draw edges first
                    for (edge in parsed.edges) {
                        val a = centers[edge.fromId] ?: continue
                        val b = centers[edge.toId] ?: continue
                        drawLine(c.ink, a, b, strokeWidth = 2.2f)
                        // Directional arrowhead near midpoint
                        val mx = a.x + (b.x - a.x) * 0.58f
                        val my = a.y + (b.y - a.y) * 0.58f
                        val ang = atan2((b.y - a.y).toDouble(), (b.x - a.x).toDouble())
                        val headLen = 11f
                        val p = Path().apply {
                            moveTo(mx, my)
                            lineTo((mx - headLen * cos(ang - 0.5)).toFloat(), (my - headLen * sin(ang - 0.5)).toFloat())
                            lineTo((mx - headLen * cos(ang + 0.5)).toFloat(), (my - headLen * sin(ang + 0.5)).toFloat())
                            close()
                        }
                        drawPath(p, color = c.ink)

                        if (edge.label.isNotBlank()) {
                            val measured = measurer.measure(edge.label.take(18), edgeStyle)
                            val lx = (mx - measured.size.width / 2f).coerceIn(2f, (size.width - measured.size.width - 2f).coerceAtLeast(2f))
                            val ly = (my - measured.size.height - 4f).coerceIn(2f, (size.height - measured.size.height - 2f).coerceAtLeast(2f))
                            drawRect(c.paper, Offset(lx - 2f, ly - 1f), Size(measured.size.width + 4f, measured.size.height + 2f))
                            drawText(measured, topLeft = Offset(lx, ly))
                        }
                    }

                    // Draw crisp architectural node boxes on top
                    for (node in nodes) {
                        val (tl, sz) = rects[node.id] ?: continue
                        drawRect(color = c.paper, topLeft = tl, size = sz)
                        drawRect(color = c.ink, topLeft = tl, size = sz, style = Stroke(width = 2.4f))
                        val measured = measurer.measure(
                            text = node.label.take(26),
                            style = labelStyle,
                            constraints = Constraints(maxWidth = (sz.width - 12f).toInt().coerceAtLeast(20))
                        )
                        drawText(
                            measured,
                            topLeft = Offset(
                                tl.x + (sz.width - measured.size.width) / 2f,
                                tl.y + (sz.height - measured.size.height) / 2f
                            )
                        )
                    }
                }
            }

            is ParsedMermaidDiagram.Sequence -> {
                val msgCount = parsed.messages.size.coerceAtLeast(1)
                val canvasHeight = (88 + msgCount * 48).coerceIn(180, 480).dp
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(canvasHeight)
                ) {
                    val actors = parsed.actors.take(4)
                    if (actors.isEmpty()) return@Canvas
                    val colW = size.width / actors.size
                    val actorX = mutableMapOf<String, Float>()
                    val headerH = 34.dp.toPx()
                    val dash = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)

                    val actorStyle = TextStyle(
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = 9.5.sp,
                        color = c.ink
                    )
                    val msgStyle = TextStyle(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 9.sp,
                        color = c.ink
                    )

                    actors.forEachIndexed { i, actor ->
                        val cx = colW * i + colW / 2f
                        actorX[actor] = cx
                        val boxW = (colW * 0.86f).coerceAtLeast(48f)
                        drawRect(c.paper, Offset(cx - boxW / 2f, 4f), Size(boxW, headerH))
                        drawRect(c.ink, Offset(cx - boxW / 2f, 4f), Size(boxW, headerH), style = Stroke(2.2f))
                        val m = measurer.measure(actor.take(12), actorStyle)
                        drawText(m, topLeft = Offset(cx - m.size.width / 2f, 4f + (headerH - m.size.height) / 2f))
                        drawLine(c.borderSubtle, Offset(cx, 4f + headerH), Offset(cx, size.height - 6f), 1.6f, pathEffect = dash)
                    }

                    parsed.messages.forEachIndexed { idx, msg ->
                        val x1 = actorX[msg.from] ?: return@forEachIndexed
                        val x2 = actorX[msg.to] ?: return@forEachIndexed
                        val y = headerH + 34.dp.toPx() + idx * 44.dp.toPx()
                        if (y > size.height - 8f) return@forEachIndexed

                        drawLine(
                            color = c.ink,
                            start = Offset(x1, y),
                            end = Offset(x2, y),
                            strokeWidth = 2.2f,
                            pathEffect = if (msg.dashed) dash else null
                        )
                        val dir = if (x2 >= x1) 1f else -1f
                        val arrow = Path().apply {
                            moveTo(x2, y)
                            lineTo(x2 - dir * 10f, y - 5f)
                            lineTo(x2 - dir * 10f, y + 5f)
                            close()
                        }
                        drawPath(arrow, color = c.ink)

                        val m = measurer.measure(msg.label.take(28), msgStyle)
                        val midX = ((x1 + x2) / 2f - m.size.width / 2f).coerceIn(4f, (size.width - m.size.width - 4f).coerceAtLeast(4f))
                        drawRect(c.paper, Offset(midX - 2f, y - m.size.height - 4f), Size(m.size.width + 4f, m.size.height + 2f))
                        drawText(m, topLeft = Offset(midX, y - m.size.height - 3f))
                    }
                }
            }
        }
    }
}
