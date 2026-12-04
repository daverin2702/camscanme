package com.daverin.camscanme.util

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.media.ExifInterface
import android.net.Uri
import android.os.Looper
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import kotlin.coroutines.resume

/**
 * Lokasi untuk Stempel waktu.
 * - Koordinat: GPS / jaringan HP (LocationManager bawaan Android, tanpa layanan Google).
 * - Alamat: OpenStreetMap (Nominatim), bukan Google Maps.
 */
object GeoStamp {

    data class Place(val lat: Double, val lon: Double, val accuracy: Float?, val address: String?)

    fun hasPermission(c: Context) =
        ContextCompat.checkSelfPermission(c, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(c, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    @SuppressLint("MissingPermission")
    suspend fun currentLocation(context: Context, timeoutMs: Long = 20_000): Location? {
        if (!hasPermission(context)) return null
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val providers = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
            .filter { runCatching { lm.isProviderEnabled(it) }.getOrDefault(false) }
        val last = providers.mapNotNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }.maxByOrNull { it.time }
        if (last != null && System.currentTimeMillis() - last.time < 120_000 && last.accuracy < 100) return last
        if (providers.isEmpty()) return last
        val fresh = withTimeoutOrNull(timeoutMs) {
            suspendCancellableCoroutine<Location?> { cont ->
                val listener = object : LocationListener {
                    override fun onLocationChanged(loc: Location) {
                        runCatching { lm.removeUpdates(this) }
                        if (cont.isActive) cont.resume(loc)
                    }
                    @Deprecated("Deprecated in Java")
                    override fun onStatusChanged(provider: String?, status: Int, extras: android.os.Bundle?) {}
                    override fun onProviderEnabled(provider: String) {}
                    override fun onProviderDisabled(provider: String) {}
                }
                providers.forEach { p ->
                    runCatching { lm.requestLocationUpdates(p, 0L, 0f, listener, Looper.getMainLooper()) }
                }
                cont.invokeOnCancellation { runCatching { lm.removeUpdates(listener) } }
            }
        }
        return fresh ?: last
    }

    /** Koordinat dari EXIF foto galeri (jika ada). */
    fun exifLatLon(context: Context, uri: Uri): Pair<Double, Double>? = try {
        context.contentResolver.openInputStream(uri)?.use { s ->
            val arr = FloatArray(2)
            if (ExifInterface(s).getLatLong(arr)) arr[0].toDouble() to arr[1].toDouble() else null
        }
    } catch (e: Exception) { null }

    private val cache = HashMap<String, String>()

    /** Alamat dari OpenStreetMap Nominatim (butuh internet). Null jika gagal/offline. */
    suspend fun reverse(lat: Double, lon: Double): String? = withContext(Dispatchers.IO) {
        val key = String.format(Locale.US, "%.4f,%.4f", lat, lon)
        cache[key]?.let { return@withContext it }
        try {
            val url = URL(
                "https://nominatim.openstreetmap.org/reverse?format=jsonv2&zoom=18&addressdetails=1" +
                    "&accept-language=" + URLEncoder.encode("id,en", "UTF-8") +
                    String.format(Locale.US, "&lat=%.7f&lon=%.7f", lat, lon)
            )
            val con = url.openConnection() as HttpURLConnection
            con.connectTimeout = 10_000
            con.readTimeout = 10_000
            // Kebijakan Nominatim: wajib User-Agent yang jelas
            con.setRequestProperty("User-Agent", "CamScanMe/1.0 (Android; github.com/daverin2702/camscanme)")
            con.setRequestProperty("Accept", "application/json")
            val body = con.inputStream.bufferedReader().use { it.readText() }
            con.disconnect()
            val o = JSONObject(body)
            val a = o.optJSONObject("address")
            val text = if (a != null) formatAddress(a) else o.optString("display_name").ifBlank { null }
            text?.also { cache[key] = it }
        } catch (e: Exception) {
            null
        }
    }

    /** Susun alamat gaya Indonesia: jalan, kelurahan/desa, kecamatan, kota/kabupaten, provinsi, kode pos. */
    private fun formatAddress(a: JSONObject): String {
        fun g(vararg k: String) = k.firstNotNullOfOrNull { a.optString(it).takeIf { v -> v.isNotBlank() } }
        val road = listOfNotNull(g("road", "pedestrian", "footway", "path"), g("house_number")).joinToString(" ").ifBlank { null }
        val parts = listOfNotNull(
            g("amenity", "building", "shop", "office"),
            road,
            g("neighbourhood", "hamlet", "quarter"),
            g("village", "suburb"),
            g("city_district", "district", "subdistrict", "municipality"),
            g("city", "town", "county", "regency"),
            g("state", "province"),
            g("postcode"),
            g("country"),
        ).distinct()
        return parts.joinToString(", ")
    }

    fun coordText(lat: Double, lon: Double) =
        String.format(Locale.US, "Lat %.6f  Long %.6f", lat, lon)

    suspend fun place(context: Context): Place? {
        val loc = currentLocation(context) ?: return null
        return Place(loc.latitude, loc.longitude, if (loc.hasAccuracy()) loc.accuracy else null, reverse(loc.latitude, loc.longitude))
    }
}
