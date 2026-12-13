package de.buitkamp.abfahrt

import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import kotlin.math.min

/** Wetter an einem Punkt, in 15-Minuten-Schritten (Open-Meteo, DWD ICON-D2). */
class PointForecast(
    private val times: LongArray,
    private val precip: DoubleArray,
    private val wind: DoubleArray,
    private val dir: DoubleArray,
    private val gust: DoubleArray,
    private val temp: DoubleArray
) {
    /** rate = Niederschlag in mm/h, Wind/Böen in km/h, dir = woher der Wind kommt (Grad). */
    data class W(val rate: Double, val wind: Double, val dir: Double, val gust: Double, val temp: Double)

    fun at(t: Double): W {
        val n = times.size
        if (n == 0) return W(0.0, 0.0, 0.0, 0.0, 10.0)
        var i = 0
        while (i < n - 2 && times[i + 1] <= t) i++
        val j = min(i + 1, n - 1)
        val t0 = times[i].toDouble()
        val t1 = times[j].toDouble()
        val f = if (t1 > t0) ((t - t0) / (t1 - t0)).coerceIn(0.0, 1.0) else 0.0
        // Niederschlag bei times[j] ist die Summe der 15 Minuten davor -> deckt [t0, t1] ab
        val rate = precip[j] * 4.0
        val d = if (f < 0.5) dir[i] else dir[j]
        return W(
            rate,
            wind[i] + (wind[j] - wind[i]) * f,
            d,
            gust[i] + (gust[j] - gust[i]) * f,
            temp[i] + (temp[j] - temp[i]) * f
        )
    }
}

object Api {
    private const val UA = "Abfahrt-App/1.0 (private Android-App, github.com/thomasbuitkamp-hub/abfahrt)"

    private fun get(url: String): String {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 15000
        c.readTimeout = 20000
        c.setRequestProperty("User-Agent", UA)
        c.setRequestProperty("Accept-Language", "de")
        try {
            val code = c.responseCode
            if (code !in 200..299) throw IOException("Server antwortet mit $code")
            return c.inputStream.bufferedReader().use { it.readText() }
        } finally {
            c.disconnect()
        }
    }

    fun geocode(query: String): LatLon? {
        val url = "https://nominatim.openstreetmap.org/search?format=jsonv2&limit=1&countrycodes=de&q=" +
            URLEncoder.encode(query, "UTF-8")
        val arr = JSONArray(get(url))
        if (arr.length() == 0) return null
        val o = arr.getJSONObject(0)
        return LatLon(o.getString("lat").toDouble(), o.getString("lon").toDouble())
    }

    fun bikeRoute(a: LatLon, b: LatLon): Route {
        val url = String.format(
            Locale.US,
            "https://routing.openstreetmap.de/routed-bike/route/v1/driving/%.6f,%.6f;%.6f,%.6f?overview=full&geometries=geojson",
            a.lon, a.lat, b.lon, b.lat
        )
        val o = JSONObject(get(url))
        val coords = o.getJSONArray("routes").getJSONObject(0)
            .getJSONObject("geometry").getJSONArray("coordinates")
        val pts = (0 until coords.length()).map {
            val p = coords.getJSONArray(it)
            LatLon(p.getDouble(1), p.getDouble(0))
        }
        if (pts.size < 2) throw IOException("Keine Route gefunden")
        return Route(pts)
    }

    fun weather(pts: List<LatLon>): List<PointForecast> {
        val lats = pts.joinToString(",") { String.format(Locale.US, "%.4f", it.lat) }
        val lons = pts.joinToString(",") { String.format(Locale.US, "%.4f", it.lon) }
        val url = "https://api.open-meteo.com/v1/forecast?latitude=$lats&longitude=$lons" +
            "&minutely_15=precipitation,wind_speed_10m,wind_direction_10m,wind_gusts_10m,temperature_2m" +
            "&past_minutely_15=2&forecast_minutely_15=20&wind_speed_unit=kmh&timeformat=unixtime&timezone=GMT"
        val body = get(url).trim()
        val objs: List<JSONObject> = if (body.startsWith("[")) {
            val a = JSONArray(body)
            (0 until a.length()).map { a.getJSONObject(it) }
        } else {
            listOf(JSONObject(body))
        }
        if (objs.size != pts.size) throw IOException("Wetterdaten unvollständig")
        return objs.map { o ->
            val m = o.getJSONObject("minutely_15")
            val t = m.getJSONArray("time")
            val n = t.length()
            PointForecast(
                LongArray(n) { t.getLong(it) },
                arr(m, "precipitation", n),
                arr(m, "wind_speed_10m", n),
                arr(m, "wind_direction_10m", n),
                arr(m, "wind_gusts_10m", n),
                arr(m, "temperature_2m", n)
            )
        }
    }

    private fun arr(m: JSONObject, key: String, n: Int): DoubleArray {
        val a = m.optJSONArray(key)
        return DoubleArray(n) { i ->
            if (a == null || i >= a.length() || a.isNull(i)) 0.0 else a.optDouble(i, 0.0)
        }
    }
}
