package com.qalam.core.eink.astro

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import androidx.core.content.ContextCompat
import com.qalam.core.eink.net.CoreHttp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.util.Locale

data class ResolvedLocation(
    val city: String,
    val countryCode: String,
    val latitude: Double,
    val longitude: Double,
    val method: PrayerCalcMethod,
    val source: String, // "DEVICE", "NETWORK_IP", "MANUAL", "DEFAULT"
    val isManualOverride: Boolean = false
)

/**
 * Boox-smart 3-tier location resolver:
 * 1) Respects manual override if explicitly enabled.
 * 2) Reads Android LocationManager (Network/Fused/Passive/GPS) + Geocoder when available.
 * 3) Falls back to zero-key Wi-Fi IP geolocation (critical for Wi-Fi-only Boox Go 7 indoors!).
 * Auto-infers the appropriate regional Islamic prayer calculation method.
 */
class LocationResolver(private val context: Context) {

    private val prefs = context.getSharedPreferences("qalam_core_location", Context.MODE_PRIVATE)

    fun loadCached(): ResolvedLocation {
        val manual = prefs.getBoolean("manual_override", false)
        val city = prefs.getString("city", "Riyadh") ?: "Riyadh"
        val cc = prefs.getString("country_code", "SA") ?: "SA"
        val lat = prefs.getFloat("lat", 24.7136f).toDouble()
        val lon = prefs.getFloat("lon", 46.6753f).toDouble()
        val methodCode = prefs.getString("method", null)
        val method = if (methodCode != null) {
            PrayerCalcMethod.fromCode(methodCode)
        } else {
            PrayerCalcMethod.inferForLocation(cc, lat, lon)
        }
        val source = prefs.getString("source", "DEFAULT") ?: "DEFAULT"
        return ResolvedLocation(city, cc, lat, lon, method, source, manual)
    }

    fun saveManual(
        city: String,
        latitude: Double,
        longitude: Double,
        method: PrayerCalcMethod? = null,
        countryCode: String = ""
    ): ResolvedLocation {
        val chosenMethod = method ?: PrayerCalcMethod.inferForLocation(countryCode, latitude, longitude)
        val loc = ResolvedLocation(
            city = city.trim().ifBlank { "%.2f, %.2f".format(Locale.US, latitude, longitude) },
            countryCode = countryCode.uppercase(Locale.US),
            latitude = latitude,
            longitude = longitude,
            method = chosenMethod,
            source = "MANUAL",
            isManualOverride = true
        )
        persist(loc)
        return loc
    }

    fun updateMethodOnly(method: PrayerCalcMethod): ResolvedLocation {
        val current = loadCached().copy(method = method)
        prefs.edit().putString("method", method.code).apply()
        return current
    }

    fun clearManualOverride() {
        prefs.edit().putBoolean("manual_override", false).apply()
    }

    suspend fun detectNow(forceRefresh: Boolean = false): ResolvedLocation = withContext(Dispatchers.IO) {
        val cached = loadCached()
        if (cached.isManualOverride && !forceRefresh) return@withContext cached

        // Tier 1: Android native LocationManager (if permission granted)
        val deviceLoc = tryDeviceLocation()
        if (deviceLoc != null) {
            persist(deviceLoc)
            return@withContext deviceLoc
        }

        // Tier 2: Zero-key Wi-Fi IP geolocation (works cleanly on Wi-Fi-only Boox Go 7)
        val ipLoc = tryIpGeolocation()
        if (ipLoc != null) {
            persist(ipLoc)
            return@withContext ipLoc
        }

        cached
    }

    @SuppressLint("MissingPermission")
    private fun tryDeviceLocation(): ResolvedLocation? {
        val hasCoarse = ContextCompat.checkSelfPermission(
            context, Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val hasFine = ContextCompat.checkSelfPermission(
            context, Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasCoarse && !hasFine) return null

        val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null
        val providers = listOf("fused", LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER, LocationManager.PASSIVE_PROVIDER)
        var best: Location? = null
        for (p in providers) {
            val loc = runCatching { lm.getLastKnownLocation(p) }.getOrNull() ?: continue
            if (best == null || loc.time > best.time) best = loc
        }
        val fix = best ?: return null

        var city = "%.2f, %.2f".format(Locale.US, fix.latitude, fix.longitude)
        var countryCode = ""
        runCatching {
            @Suppress("DEPRECATION")
            val addrs = Geocoder(context, Locale.US).getFromLocation(fix.latitude, fix.longitude, 1)
            val a = addrs?.firstOrNull()
            if (a != null) {
                city = a.locality ?: a.subAdminArea ?: a.adminArea ?: city
                countryCode = a.countryCode.orEmpty()
            }
        }
        val method = PrayerCalcMethod.inferForLocation(countryCode, fix.latitude, fix.longitude)
        return ResolvedLocation(
            city = city,
            countryCode = countryCode,
            latitude = fix.latitude,
            longitude = fix.longitude,
            method = method,
            source = "DEVICE",
            isManualOverride = false
        )
    }

    private fun tryIpGeolocation(): ResolvedLocation? {
        // Primary: geojs.io (fast, zero API key, HTTPS)
        runCatching {
            val req = CoreHttp.requestBuilder("https://get.geojs.io/v1/ip/geo.json", accept = "application/json").build()
            CoreHttp.client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching
                val obj = JSONObject(resp.body?.string().orEmpty())
                val lat = obj.optString("latitude").toDoubleOrNull() ?: return@runCatching
                val lon = obj.optString("longitude").toDoubleOrNull() ?: return@runCatching
                val city = obj.optString("city").ifBlank { obj.optString("region").ifBlank { obj.optString("country") } }
                val cc = obj.optString("country_code")
                return ResolvedLocation(
                    city = city.ifBlank { "%.2f, %.2f".format(Locale.US, lat, lon) },
                    countryCode = cc,
                    latitude = lat,
                    longitude = lon,
                    method = PrayerCalcMethod.inferForLocation(cc, lat, lon),
                    source = "NETWORK_IP",
                    isManualOverride = false
                )
            }
        }

        // Secondary: ipwho.is
        runCatching {
            val req = CoreHttp.requestBuilder("https://ipwho.is/", accept = "application/json").build()
            CoreHttp.client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching
                val obj = JSONObject(resp.body?.string().orEmpty())
                if (!obj.optBoolean("success", true)) return@runCatching
                val lat = obj.optDouble("latitude", Double.NaN)
                val lon = obj.optDouble("longitude", Double.NaN)
                if (lat.isNaN() || lon.isNaN()) return@runCatching
                val city = obj.optString("city").ifBlank { obj.optString("country") }
                val cc = obj.optString("country_code")
                return ResolvedLocation(
                    city = city.ifBlank { "%.2f, %.2f".format(Locale.US, lat, lon) },
                    countryCode = cc,
                    latitude = lat,
                    longitude = lon,
                    method = PrayerCalcMethod.inferForLocation(cc, lat, lon),
                    source = "NETWORK_IP",
                    isManualOverride = false
                )
            }
        }

        return null
    }

    private fun persist(loc: ResolvedLocation) {
        prefs.edit()
            .putString("city", loc.city)
            .putString("country_code", loc.countryCode)
            .putFloat("lat", loc.latitude.toFloat())
            .putFloat("lon", loc.longitude.toFloat())
            .putString("method", loc.method.code)
            .putString("source", loc.source)
            .putBoolean("manual_override", loc.isManualOverride)
            .apply()
    }
}
