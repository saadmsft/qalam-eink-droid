package com.qalam.bayan.data

import com.qalam.core.eink.net.CoreHttp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.jsoup.Jsoup

/**
 * Fetches full Uthmani Arabic, Clear Quran English translation (ID 131),
 * and selectable classical Tafsir from the public Quran.com API v4.
 */
object QuranApiClient {

    suspend fun fetchSurahWithTafsir(
        surahNumber: Int,
        tafsirEdition: TafsirEdition = TafsirEdition.IBN_KATHIR
    ): Result<List<VerseItem>> = withContext(Dispatchers.IO) {
        runCatching {
            val versesUrl =
                "https://api.quran.com/api/v4/verses/by_chapter/$surahNumber?language=en&words=false&translations=131&fields=text_uthmani&per_page=300"
            val req = CoreHttp.requestBuilder(versesUrl, accept = "application/json").build()
            val versesJson = CoreHttp.client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("Quran.com HTTP ${resp.code}")
                JSONObject(resp.body?.string().orEmpty())
            }

            // Optional Tafsir fetch (gracefully continues if unavailable for a given edition)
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
                                    tafsirMap[key] = Jsoup.parse(html).text().replace(Regex("\\s+"), " ").trim()
                                }
                            }
                        }
                    }
                }
            }

            val arr = versesJson.getJSONArray("verses")
            val out = mutableListOf<VerseItem>()
            for (i in 0 until arr.length()) {
                val v = arr.getJSONObject(i)
                val key = v.optString("verse_key")
                val num = v.optInt("verse_number", i + 1)
                val arabic = v.optString("text_uthmani")
                val transArr = v.optJSONArray("translations")
                val rawTrans = transArr?.optJSONObject(0)?.optString("text").orEmpty()
                val cleanTrans = Jsoup.parse(rawTrans).text().replace(Regex("\\s+"), " ").trim()
                out.add(
                    VerseItem(
                        surahNumber = surahNumber,
                        ayahNumber = num,
                        verseKey = key.ifBlank { "$surahNumber:$num" },
                        arabicUthmani = arabic,
                        englishTranslation = cleanTrans,
                        tafsirText = tafsirMap[key].orEmpty()
                    )
                )
            }
            out
        }
    }
}
