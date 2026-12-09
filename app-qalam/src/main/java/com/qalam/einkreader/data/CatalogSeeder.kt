package com.qalam.einkreader.data

import android.content.Context
import com.qalam.einkreader.model.DomainPillar
import com.qalam.einkreader.model.FeedSource
import com.qalam.einkreader.model.OpdsCatalog
import com.qalam.einkreader.model.WebPortal
import org.json.JSONObject

data class BundledCatalog(
    val rssFeeds: List<FeedSource>,
    val opdsCatalogs: List<OpdsCatalog>,
    val webPortals: List<WebPortal>
)

object CatalogSeeder {

    fun loadFromAssets(context: Context): BundledCatalog {
        val rawJson = context.assets.open("sources_catalog.json").bufferedReader().use { it.readText() }
        return parseCatalogJson(rawJson)
    }

    fun parseCatalogJson(rawJson: String): BundledCatalog {
        val root = JSONObject(rawJson)

        val feeds = mutableListOf<FeedSource>()
        val rssArr = root.optJSONArray("rssFeeds")
        if (rssArr != null) {
            for (i in 0 until rssArr.length()) {
                val obj = rssArr.getJSONObject(i)
                feeds.add(
                    FeedSource(
                        id = obj.getString("id"),
                        name = obj.getString("name"),
                        domain = DomainPillar.fromCode(obj.optString("domain")),
                        categoryLabel = obj.optString("categoryLabel"),
                        website = obj.optString("website"),
                        feedUrl = obj.getString("feedUrl"),
                        notes = obj.optString("notes"),
                        highVolume = obj.optBoolean("highVolume", false),
                        enabled = obj.optBoolean("enabled", true)
                    )
                )
            }
        }

        val opds = mutableListOf<OpdsCatalog>()
        val opdsArr = root.optJSONArray("opdsCatalogs")
        if (opdsArr != null) {
            for (i in 0 until opdsArr.length()) {
                val obj = opdsArr.getJSONObject(i)
                opds.add(
                    OpdsCatalog(
                        id = obj.getString("id"),
                        name = obj.getString("name"),
                        website = obj.optString("website"),
                        url = obj.getString("url"),
                        protocol = obj.optString("protocol", "OPDS1"),
                        notes = obj.optString("notes"),
                        requiresAuth = obj.optBoolean("requiresAuth", false),
                        enabled = obj.optBoolean("enabled", true)
                    )
                )
            }
        }

        val portals = mutableListOf<WebPortal>()
        val portalArr = root.optJSONArray("webPortals")
        if (portalArr != null) {
            for (i in 0 until portalArr.length()) {
                val obj = portalArr.getJSONObject(i)
                portals.add(
                    WebPortal(
                        id = obj.getString("id"),
                        name = obj.getString("name"),
                        domain = DomainPillar.fromCode(obj.optString("domain")),
                        categoryLabel = obj.optString("categoryLabel"),
                        url = obj.getString("url"),
                        notes = obj.optString("notes")
                    )
                )
            }
        }

        return BundledCatalog(feeds, opds, portals)
    }
}
