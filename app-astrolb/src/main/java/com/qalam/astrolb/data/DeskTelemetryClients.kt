package com.qalam.astrolb.data

import com.qalam.core.eink.net.CoreHttp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import org.jsoup.Jsoup
import org.jsoup.parser.Parser
import kotlin.math.roundToInt

data class WeatherSnapshot(
    val tempC: Int,
    val feelsLikeC: Int,
    val windKmh: Int,
    val conditionLabel: String
)

data class TickerItem(
    val sourceTag: String,
    val title: String,
    val meta: String
)

object DeskTelemetryClients {

    /**
     * Zero-key Open-Meteo current weather using detected coordinates.
     */
    suspend fun fetchWeather(lat: Double, lon: Double): Result<WeatherSnapshot> = withContext(Dispatchers.IO) {
        runCatching {
            val url = "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon&current=temperature_2m,apparent_temperature,weather_code,wind_speed_10m"
            val req = CoreHttp.requestBuilder(url, accept = "application/json").build()
            CoreHttp.client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("Weather HTTP ${resp.code}")
                val current = JSONObject(resp.body?.string().orEmpty()).getJSONObject("current")
                val temp = current.optDouble("temperature_2m", 0.0).roundToInt()
                val feels = current.optDouble("apparent_temperature", temp.toDouble()).roundToInt()
                val wind = current.optDouble("wind_speed_10m", 0.0).roundToInt()
                val code = current.optInt("weather_code", 0)
                WeatherSnapshot(temp, feels, wind, wmoCodeLabel(code))
            }
        }
    }

    /**
     * Fetches unread GitHub notifications & open PRs using an optional local-only PAT.
     */
    suspend fun fetchGitHubTicker(pat: String): Result<List<TickerItem>> = withContext(Dispatchers.IO) {
        runCatching {
            if (pat.isBlank()) return@runCatching emptyList()
            val req = CoreHttp.requestBuilder(
                "https://api.github.com/notifications?per_page=6",
                accept = "application/vnd.github+json"
            )
                .header("Authorization", "Bearer ${pat.trim()}")
                .header("X-GitHub-Api-Version", "2022-11-28")
                .build()

            CoreHttp.client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("GitHub HTTP ${resp.code}")
                val arr = JSONArray(resp.body?.string().orEmpty())
                val items = mutableListOf<TickerItem>()
                for (i in 0 until arr.length().coerceAtMost(6)) {
                    val obj = arr.getJSONObject(i)
                    val subj = obj.optJSONObject("subject")
                    val repo = obj.optJSONObject("repository")?.optString("full_name").orEmpty()
                    val type = subj?.optString("type").orEmpty().uppercase().take(6)
                    val title = subj?.optString("title").orEmpty()
                    if (title.isNotBlank()) {
                        items.add(
                            TickerItem(
                                sourceTag = if (type.isNotBlank()) "GH·$type" else "GITHUB",
                                title = title,
                                meta = repo.substringAfterLast('/')
                            )
                        )
                    }
                }
                items
            }
        }
    }

    /**
     * Fetches official Azure Status RSS feed (or any custom user RSS/Atom status URL).
     */
    suspend fun fetchStatusFeed(feedUrl: String): Result<List<TickerItem>> = withContext(Dispatchers.IO) {
        runCatching {
            val target = feedUrl.trim().ifBlank { "https://azurestatuscdn.azureedge.net/en-us/status/feed/" }
            val req = CoreHttp.requestBuilder(target, accept = "application/rss+xml, application/xml, */*").build()
            CoreHttp.client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("Status HTTP ${resp.code}")
                val xml = resp.body?.string().orEmpty()
                val doc = Jsoup.parse(xml, target, Parser.xmlParser())
                val entries = doc.select("item").ifEmpty { doc.select("entry") }
                if (entries.isEmpty()) {
                    return@runCatching listOf(
                        TickerItem("AZURE", "All monitored services operating normally", "HEALTHY")
                    )
                }
                entries.take(4).map { el ->
                    val title = Jsoup.parse(el.selectFirst("title")?.text().orEmpty()).text().trim()
                    val pub = el.selectFirst("pubDate, updated")?.text().orEmpty().take(16)
                    TickerItem("STATUS", title.ifBlank { "Service Notice" }, pub)
                }
            }
        }
    }

    private fun wmoCodeLabel(code: Int): String = when (code) {
        0 -> "CLEAR SKY"
        1, 2 -> "PARTLY CLOUDY"
        3 -> "OVERCAST"
        45, 48 -> "FOG / HAZE"
        51, 53, 55 -> "DRIZZLE"
        61, 63, 65 -> "RAIN"
        71, 73, 75 -> "SNOW"
        80, 81, 82 -> "SHOWERS"
        95, 96, 99 -> "THUNDERSTORM"
        else -> "CLEAR"
    }
}
