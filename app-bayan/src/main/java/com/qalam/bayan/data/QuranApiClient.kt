package com.qalam.bayan.data

import com.qalam.core.eink.net.CoreHttp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import org.jsoup.Jsoup

/**
 * Fetches full Uthmani Arabic, English (85 — Abdel Haleem), selectable Urdu Translation
 * (Jalandhari 234 / Dr. Israr 158 / Maududi 97 / Junagarhi 54), word-by-word Urdu & English glosses,
 * and selectable Urdu or English classical Tafsir from Quran.com API v4.
 */
object QuranApiClient {

    private const val ENGLISH_TRANSLATION_ID = 85

    suspend fun fetchSurahWithUrduAndTafsir(
        surahNumber: Int,
        urduEdition: UrduTranslationEdition = UrduTranslationEdition.JALANDHARI,
        tafsirEdition: TafsirEdition = TafsirEdition.IBN_KATHIR_UR
    ): Result<List<VerseItem>> = withContext(Dispatchers.IO) {
        runCatching {
            val primaryUrl =
                "https://api.quran.com/api/v4/verses/by_chapter/$surahNumber?language=ur&words=true&translations=$ENGLISH_TRANSLATION_ID,${urduEdition.id}&fields=text_uthmani&word_fields=text_uthmani,location&per_page=300"
            val req = CoreHttp.requestBuilder(primaryUrl, accept = "application/json").build()
            val primaryJson = CoreHttp.client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("Quran.com HTTP ${resp.code}")
                JSONObject(resp.body?.string().orEmpty())
            }

            // Optional English word-by-word glosses
            val enWordMap = mutableMapOf<String, String>()
            runCatching {
                val enUrl =
                    "https://api.quran.com/api/v4/verses/by_chapter/$surahNumber?language=en&words=true&word_fields=location&per_page=300"
                val enReq = CoreHttp.requestBuilder(enUrl, accept = "application/json").build()
                CoreHttp.client.newCall(enReq).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val vArr = JSONObject(resp.body?.string().orEmpty()).optJSONArray("verses")
                        if (vArr != null) {
                            for (i in 0 until vArr.length()) {
                                val words = vArr.optJSONObject(i)?.optJSONArray("words") ?: continue
                                for (j in 0 until words.length()) {
                                    val w = words.optJSONObject(j) ?: continue
                                    val loc = w.optString("location")
                                    val tr = w.optJSONObject("translation")?.optString("text").orEmpty()
                                    if (loc.isNotBlank() && tr.isNotBlank()) enWordMap[loc] = tr
                                }
                            }
                        }
                    }
                }
            }

            // Selected Tafsir (Urdu or English)
            val tafsirMap = mutableMapOf<String, String>()
            runCatching {
                val tafsirUrl =
                    "https://api.quran.com/api/v4/tafsirs/${tafsirEdition.id}/by_chapter/$surahNumber?per_page=300"
                val tReq = CoreHttp.requestBuilder(tafsirUrl, accept = "application/json").build()
                CoreHttp.client.newCall(tReq).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val tArr = JSONObject(resp.body?.string().orEmpty()).optJSONArray("tafsirs")
                        if (tArr != null) {
                            for (i in 0 until tArr.length()) {
                                val tObj = tArr.optJSONObject(i) ?: continue
                                val key = tObj.optString("verse_key")
                                val html = tObj.optString("text")
                                if (key.isNotBlank() && html.isNotBlank()) {
                                    tafsirMap[key] = cleanHtml(html)
                                }
                            }
                        }
                    }
                }
            }

            val arr = primaryJson.getJSONArray("verses")
            val out = mutableListOf<VerseItem>()
            for (i in 0 until arr.length()) {
                val v = arr.getJSONObject(i)
                val key = v.optString("verse_key").ifBlank { "$surahNumber:${i + 1}" }
                val num = v.optInt("verse_number", i + 1)
                val arabic = v.optString("text_uthmani")

                var enTrans = ""
                var urTrans = ""
                val transArr = v.optJSONArray("translations")
                if (transArr != null) {
                    for (tIdx in 0 until transArr.length()) {
                        val tObj = transArr.optJSONObject(tIdx) ?: continue
                        val rid = tObj.optInt("resource_id", -1)
                        val clean = cleanHtml(tObj.optString("text"))
                        if (rid == ENGLISH_TRANSLATION_ID) enTrans = clean
                        else if (rid == urduEdition.id) urTrans = clean
                    }
                }

                val wordsJson = JSONArray()
                val wArr = v.optJSONArray("words")
                if (wArr != null) {
                    for (wIdx in 0 until wArr.length()) {
                        val w = wArr.optJSONObject(wIdx) ?: continue
                        if (w.optString("char_type_name") != "word") continue
                        val loc = w.optString("location")
                        val arWord = w.optString("text_uthmani").ifBlank { w.optString("text") }
                        val urWord = w.optJSONObject("translation")?.optString("text").orEmpty()
                        val trWord = w.optJSONObject("transliteration")?.optString("text").orEmpty()
                        val enWord = enWordMap[loc].orEmpty()
                        wordsJson.put(
                            JSONObject().apply {
                                put("a", arWord)
                                put("t", trWord)
                                put("u", urWord)
                                put("e", enWord)
                            }
                        )
                    }
                }

                out.add(
                    VerseItem(
                        surahNumber = surahNumber,
                        ayahNumber = num,
                        verseKey = key,
                        arabicUthmani = arabic,
                        englishTranslation = enTrans,
                        urduTranslation = urTrans,
                        tafsirText = tafsirMap[key].orEmpty(),
                        tafsirIsUrdu = tafsirEdition.isUrdu,
                        wordGlossesJson = if (wordsJson.length() > 0) wordsJson.toString() else ""
                    )
                )
            }
            out
        }
    }

    fun parseWordGlosses(json: String): List<WordGloss> {
        if (json.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(json)
            buildList(arr.length()) {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    add(
                        WordGloss(
                            arabic = o.optString("a"),
                            translit = o.optString("t"),
                            urdu = o.optString("u"),
                            english = o.optString("e")
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun cleanHtml(raw: String): String {
        if (raw.isBlank()) return ""
        val doc = Jsoup.parseBodyFragment(raw)
        doc.select("sup").remove()
        return doc.text().replace(Regex("\\s+"), " ").trim()
    }
}
