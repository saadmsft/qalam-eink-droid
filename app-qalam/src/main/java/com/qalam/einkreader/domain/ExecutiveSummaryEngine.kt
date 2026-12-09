package com.qalam.einkreader.domain

import com.qalam.einkreader.model.ExecutiveSummary

/**
 * Purely offline, instant executive-brief extractor for longform technical and spiritual articles.
 * Produces 3 high-signal key takeaways, detected topic concepts, and reading metrics.
 */
object ExecutiveSummaryEngine {

    private val stopWords = setOf(
        "the", "and", "for", "that", "this", "with", "from", "have", "were", "their",
        "about", "which", "into", "more", "will", "would", "there", "what", "when",
        "your", "they", "been", "also", "than", "some", "other", "such", "only",
        "over", "most", "very", "just", "through", "where", "while", "because"
    )

    private val signalCueWords = listOf(
        "architecture", "key", "important", "therefore", "means", "allows", "enables",
        "introduces", "principle", "summary", "takeaway", "conclusion", "practice",
        "however", "instead", "designed", "requires", "heart", "spiritual", "knowledge",
        "wisdom", "tradition", "insight", "proves", "shows", "demonstrates", "scale",
        "latency", "security", "agent", "model", "evaluation"
    )

    private val conceptLexicon = listOf(
        "Foundry" to "FOUNDRY",
        "Azure" to "AZURE",
        "Agent" to "AGENTS",
        "MCP" to "MCP",
        "Model Context Protocol" to "MCP",
        "RAG" to "RAG",
        "LLM" to "LLM",
        "Semantic Kernel" to "SEMANTIC KERNEL",
        "Kubernetes" to "K8S",
        "Distributed" to "DISTRIBUTED",
        "Security" to "SECURITY",
        "Evaluation" to "EVALS",
        "Inference" to "INFERENCE",
        "OpenAI" to "OPENAI",
        "Anthropic" to "ANTHROPIC",
        "Hugging Face" to "OPEN MODELS",
        "Ibn Arabi" to "IBN ARABI",
        "Rumi" to "RUMI",
        "Ghazali" to "AL-GHAZALI",
        "Tasawwuf" to "TASAWWUF",
        "Sufi" to "SUFISM",
        "Quran" to "QURAN",
        "Qur'an" to "QURAN",
        "Hadith" to "HADITH",
        "Tafsir" to "TAFSIR",
        "Dhikr" to "DHIKR",
        "Ihsan" to "IHSAN",
        "Fiqh" to "FIQH",
        "Ethics" to "ETHICS"
    )

    private val boilerplatePhrases = listOf(
        "appeared first on",
        "continue reading",
        "read the full article",
        "subscribe to our newsletter",
        "sign up for",
        "all rights reserved",
        "click here to",
        "share this article"
    )

    fun analyze(title: String, bodyText: String): ExecutiveSummary {
        val cleanBody = bodyText.replace(Regex("\\s+"), " ").trim()
        val words = if (cleanBody.isEmpty()) 0 else cleanBody.split(Regex("\\s+")).size
        val readTime = (words / 210).coerceAtLeast(1)

        val haystack = "$title $cleanBody".lowercase()
        val concepts = conceptLexicon
            .filter { (needle, _) -> haystack.contains(needle.lowercase()) }
            .map { it.second }
            .distinct()
            .take(5)

        if (words < 35) {
            return ExecutiveSummary(
                keyPoints = if (cleanBody.isNotBlank()) listOf(cleanBody.take(240)) else emptyList(),
                concepts = concepts,
                wordCount = words,
                readTimeMin = readTime
            )
        }

        val titleTokens = title.lowercase()
            .split(Regex("[^a-z0-9\\u0600-\\u06FF]+"))
            .filter { it.length >= 4 && it !in stopWords }
            .toSet()

        // Split into candidate prose sentences (excluding headings, bullet lists, code, and RSS boilerplate)
        val sentences = bodyText
            .replace("\r\n", "\n")
            .split(Regex("(?<=[.!?؟])\\s+|\\n{2,}"))
            .map { it.replace(Regex("\\s+"), " ").trim() }
            .filter { it.length in 55..280 }
            .filterNot { s ->
                val low = s.lowercase()
                s.startsWith("http", ignoreCase = true) ||
                    s.startsWith("```") ||
                    s.startsWith("##") ||
                    s.startsWith("•") ||
                    s.contains(" • ") ||
                    boilerplatePhrases.any { low.contains(it) }
            }
            .distinct()

        if (sentences.isEmpty()) {
            return ExecutiveSummary(
                keyPoints = listOf(cleanBody.take(220)),
                concepts = concepts,
                wordCount = words,
                readTimeMin = readTime
            )
        }

        val scored = sentences.mapIndexed { idx, sentence ->
            val lower = sentence.lowercase()
            var score = 0.0
            if (idx == 0) score += 4.0
            if (idx in 1..3) score += 2.5
            for (token in titleTokens) {
                if (lower.contains(token)) score += 2.0
            }
            for (cue in signalCueWords) {
                if (lower.contains(cue)) score += 1.2
            }
            if (sentence.length in 90..200) score += 1.5
            Triple(idx, sentence, score)
        }

        val picked = mutableListOf<Triple<Int, String, Double>>()
        for (candidate in scored.sortedByDescending { it.third }) {
            if (picked.size >= 3) break
            val tokens = candidate.second.lowercase().split(Regex("\\W+")).filter { it.length >= 4 }.toSet()
            val redundant = picked.any { existing ->
                val exTokens = existing.second.lowercase().split(Regex("\\W+")).filter { it.length >= 4 }.toSet()
                val overlap = tokens.intersect(exTokens).size
                tokens.isNotEmpty() && overlap.toDouble() / tokens.size > 0.55
            }
            if (!redundant) picked.add(candidate)
        }

        val orderedPoints = picked.sortedBy { it.first }.map { it.second }
        return ExecutiveSummary(
            keyPoints = orderedPoints,
            concepts = concepts,
            wordCount = words,
            readTimeMin = readTime
        )
    }

    fun estimateReadMinutes(text: String): Int {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return 1
        val count = trimmed.split(Regex("\\s+")).size
        return (count / 210).coerceAtLeast(1)
    }
}
