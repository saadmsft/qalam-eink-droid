package com.qalam.waraq

import com.qalam.waraq.network.WaraqClients
import com.qalam.waraq.ui.MermaidDiagramParser
import com.qalam.waraq.ui.ParsedMermaidDiagram
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WaraqEngineTest {

    @Test
    fun parsesHuggingFaceDailyPapersJson() {
        val sampleJson = """
            [
              {
                "title": "Test-Time Compute Scaling for Reasoning Agents",
                "paper": {
                  "id": "2612.01234",
                  "title": "Test-Time Compute Scaling for Reasoning Agents",
                  "ai_summary": "Demonstrates structured verification loops for multi-step agent architectures.",
                  "upvotes": 142,
                  "publishedAt": "2026-12-08T12:00:00.000Z",
                  "authors": [{"name": "A. Researcher"}, {"name": "B. Architect"}]
                }
              }
            ]
        """.trimIndent()

        val papers = WaraqClients.parseHuggingFaceDailyPapersJson(sampleJson)
        assertEquals(1, papers.size)
        assertEquals("2612.01234", papers[0].arxivId)
        assertEquals(142, papers[0].upvotes)
        assertEquals("https://arxiv.org/pdf/2612.01234.pdf", papers[0].pdfUrl)
    }

    @Test
    fun parsesMermaidFlowchartAndSequenceAndGitHubRawUrls() {
        val flowSrc = """
            flowchart TD
              Client[Boox E-Ink] -->|HTTPS| Gateway[API Gateway]
              Gateway --> Foundry[Foundry Agent]
        """.trimIndent()
        val parsedFlow = MermaidDiagramParser.parse(flowSrc) as ParsedMermaidDiagram.Flow
        assertEquals(3, parsedFlow.nodes.size)
        assertEquals(2, parsedFlow.edges.size)
        assertEquals("HTTPS", parsedFlow.edges[0].label)

        val seqSrc = """
            sequenceDiagram
              Client->>Agent: Query
              Agent-->>Client: Verified Brief
        """.trimIndent()
        val parsedSeq = MermaidDiagramParser.parse(seqSrc) as ParsedMermaidDiagram.Sequence
        assertEquals(2, parsedSeq.actors.size)
        assertEquals(2, parsedSeq.messages.size)
        assertTrue(parsedSeq.messages[1].dashed)

        assertEquals(
            "https://raw.githubusercontent.com/microsoft/semantic-kernel/main/README.md",
            WaraqClients.toRawGitHubUrl("https://github.com/microsoft/semantic-kernel/blob/main/README.md")
        )
    }
}
