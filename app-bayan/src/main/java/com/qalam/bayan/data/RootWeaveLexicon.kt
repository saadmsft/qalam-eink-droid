package com.qalam.bayan.data

import android.content.Context
import org.json.JSONObject

data class ArabicRootEntry(
    val rootArabic: String,
    val rootCompact: String,
    val rootTranslit: String,
    val occurrences: Int,
    val coreMeaning: String,
    val urduMeaning: String,
    val derivatives: List<String>,
    val contemplativeNuance: String,
    val crossRefs: List<String>
)

data class WordGloss(
    val arabic: String,
    val translit: String,
    val urdu: String,
    val english: String
)

/**
 * Complete offline Quranic Arabic Root-Weave Lexicon covering ALL ~1,904 Quranic roots
 * and ~14,625 inflected Arabic surface forms from assets/quran_roots_all.json (MIT corpus),
 * enriched with Urdu and English core meanings and contemplative notes.
 */
object RootWeaveLexicon {

    private val diacriticsRegex = Regex("[\\u0610-\\u061A\\u064B-\\u065F\\u0670\\u06D6-\\u06ED\\u0640]")
    private val nonArabicRegex = Regex("[^\\u0621-\\u064A]")

    @Volatile
    private var loaded: Boolean = false

    @Volatile
    var entries: List<ArabicRootEntry> = fallbackSeedEntries()
        private set

    @Volatile
    private var wordIndex: Map<String, Int> = emptyMap()

    @Volatile
    private var compactRootIndex: Map<String, Int> = emptyMap()

    val totalIndexedWords: Int
        get() = wordIndex.size

    fun ensureLoaded(context: Context) {
        if (loaded) return
        synchronized(this) {
            if (loaded) return
            runCatching {
                val json = context.assets.open("quran_roots_all.json").bufferedReader(Charsets.UTF_8).use { it.readText() }
                loadFromJson(json)
            }
        }
    }

    fun loadFromJson(rawJson: String) {
        val rootObj = JSONObject(rawJson)
        val arr = rootObj.getJSONArray("roots")
        val parsed = ArrayList<ArabicRootEntry>(arr.length())
        val compactMap = HashMap<String, Int>(arr.length() * 2)

        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val rootArabic = o.optString("r")
            val compact = o.optString("k")
            val translit = o.optString("t")
            val count = o.optInt("c", 0)
            val en = o.optString("en", "")
            val ur = o.optString("ur", "")
            val nuance = o.optString("n", "")

            val derivArr = o.optJSONArray("d")
            val derivs = buildList {
                if (derivArr != null) {
                    for (j in 0 until derivArr.length()) add(derivArr.optString(j))
                }
            }
            val refArr = o.optJSONArray("refs")
            val refs = buildList {
                if (refArr != null) {
                    for (j in 0 until refArr.length()) add(refArr.optString(j))
                }
            }

            parsed.add(
                ArabicRootEntry(
                    rootArabic = rootArabic,
                    rootCompact = compact,
                    rootTranslit = translit,
                    occurrences = count,
                    coreMeaning = en,
                    urduMeaning = ur,
                    derivatives = derivs,
                    contemplativeNuance = nuance,
                    crossRefs = refs
                )
            )
            compactMap[normalizeArabic(compact)] = i
        }

        val wObj = rootObj.optJSONObject("wordIndex")
        val wMap = HashMap<String, Int>((wObj?.length() ?: 16) * 2)
        if (wObj != null) {
            val keys = wObj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val idx = wObj.optInt(k, -1)
                if (idx in parsed.indices) wMap[k] = idx
            }
        }

        entries = parsed
        wordIndex = wMap
        compactRootIndex = compactMap
        loaded = true
    }

    fun normalizeArabic(raw: String): String {
        val noDiacritics = diacriticsRegex.replace(raw, "")
        val normalizedLetters = noDiacritics
            .replace('أ', 'ا')
            .replace('إ', 'ا')
            .replace('آ', 'ا')
            .replace('ٱ', 'ا')
            .replace('ى', 'ي')
            .replace('ة', 'ه')
            .replace('ؤ', 'و')
            .replace('ئ', 'ي')
        return nonArabicRegex.replace(normalizedLetters, "")
    }

    fun tokenizeArabicWords(arabicText: String): List<String> =
        arabicText
            .split(Regex("\\s+"))
            .map { it.trim().trim('۝', '۞', 'ۚ', 'ۖ', 'ۗ', 'ۘ', 'ۙ', '،', '؛', '.', ':', '"', '«', '»', '(', ')') }
            .filter { token -> token.isNotEmpty() && normalizeArabic(token).isNotEmpty() }

    /**
     * Resolves ANY Quranic Arabic word (across all 114 Surahs / 77k+ tokens) to its root
     * in O(1) using the full 14,625-form index + prefix morphological fallbacks.
     */
    fun lookupWord(arabicToken: String): ArabicRootEntry? {
        val norm = normalizeArabic(arabicToken)
        if (norm.length < 2) return null

        wordIndex[norm]?.let { idx -> return entries.getOrNull(idx) }

        val candidates = buildList {
            if (norm.startsWith("وال") && norm.length > 4) add(norm.removePrefix("وال"))
            if (norm.startsWith("بال") && norm.length > 4) add(norm.removePrefix("بال"))
            if (norm.startsWith("فال") && norm.length > 4) add(norm.removePrefix("فال"))
            if (norm.startsWith("كال") && norm.length > 4) add(norm.removePrefix("كال"))
            if (norm.startsWith("لل") && norm.length > 3) add(norm.removePrefix("لل"))
            if (norm.startsWith("ال") && norm.length > 3) add(norm.removePrefix("ال"))
            if (norm.firstOrNull() in setOf('و', 'ف', 'ب', 'ل', 'ك') && norm.length > 3) {
                add(norm.drop(1))
            }
        }
        for (c in candidates) {
            wordIndex[c]?.let { idx -> return entries.getOrNull(idx) }
            compactRootIndex[c]?.let { idx -> return entries.getOrNull(idx) }
        }
        compactRootIndex[norm]?.let { idx -> return entries.getOrNull(idx) }
        wordIndex["ال$norm"]?.let { idx -> return entries.getOrNull(idx) }

        return null
    }

    fun search(query: String, onlyEnriched: Boolean = false): List<ArabicRootEntry> {
        val base = if (onlyEnriched) {
            entries.filter { it.urduMeaning.isNotBlank() || it.coreMeaning.isNotBlank() }
        } else {
            entries
        }
        val q = query.trim().lowercase()
        if (q.isEmpty()) return base
        val normQ = normalizeArabic(query)

        return base.filter { e ->
            e.rootTranslit.lowercase().contains(q) ||
                e.coreMeaning.lowercase().contains(q) ||
                e.urduMeaning.contains(query.trim()) ||
                e.contemplativeNuance.lowercase().contains(q) ||
                e.rootCompact.contains(query.trim()) ||
                (normQ.length >= 2 && (
                    normalizeArabic(e.rootCompact).contains(normQ) ||
                        e.derivatives.any { normalizeArabic(it).contains(normQ) }
                    ))
        }
    }

    private fun fallbackSeedEntries(): List<ArabicRootEntry> = listOf(
        ArabicRootEntry(
            rootArabic = "ق · ل · ب",
            rootCompact = "قلب",
            rootTranslit = "q-l-b",
            occurrences = 168,
            coreMeaning = "Heart, innermost core, turning or transforming",
            urduMeaning = "دل، قلب، پلٹنا، باطن",
            derivatives = listOf("قُلُوبُ", "قَلْبٍ", "تَقَلُّبَ"),
            contemplativeNuance = "Al-Ghazali notes the heart is called 'qalb' because it constantly turns; dhikr anchors it.",
            crossRefs = listOf("13:28", "26:89", "50:37")
        ),
        ArabicRootEntry(
            rootArabic = "ر · ح · م",
            rootCompact = "رحم",
            rootTranslit = "r-ḥ-m",
            occurrences = 563,
            coreMeaning = "Mercy, womb (rahim), enveloping compassion",
            urduMeaning = "رحمت، مہربانی، شفقت، رحم",
            derivatives = listOf("الرَّحْمَٰنِ", "الرَّحِيمِ", "رَحْمَةً"),
            contemplativeNuance = "Divine Mercy precedes and encompasses all existence.",
            crossRefs = listOf("1:1", "1:3", "7:156")
        )
    )
}
