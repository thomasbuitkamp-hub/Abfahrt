package de.buitkamp.abfahrt

import kotlin.math.cos
import kotlin.math.max

enum class Light { GREEN, YELLOW, RED }

data class SlotResult(
    val depart: Long,     // ms
    val arrive: Long,     // ms
    val light: Light,
    val rainMm: Double,   // erwartete Regenmenge während der Fahrt
    val maxRain: Double,  // stärkster Regen unterwegs, mm/h
    val headwind: Double, // km/h, positiv = Gegenwind, negativ = Rückenwind
    val maxGust: Double,  // km/h
    val temp: Double,     // °C
    val cost: Double
)

data class PlanResult(
    val slots: List<SlotResult>,
    val routeLenM: Double,
    val estimated: Boolean,
    val speed: Double
)

object Planner {
    const val WINDOW_MIN = 120
    const val STEP_MIN = 5

    fun evaluate(samples: List<Sample>, fc: List<PointForecast>, speedKmh: Double, nowMs: Long): List<SlotResult> {
        val v = max(speedKmh, 5.0) / 3.6 // m/s
        val start = (nowMs / 60000L) * 60000L
        val out = ArrayList<SlotResult>()
        var m = 0
        while (m <= WINDOW_MIN) {
            val dep = start + m * 60000L
            var rainMm = 0.0
            var maxRain = 0.0
            var hwSum = 0.0
            var lenSum = 0.0
            var gust = 0.0
            var tSum = 0.0
            for (i in samples.indices) {
                val s = samples[i]
                val w = fc[i].at(dep / 1000.0 + s.dist / v)
                rainMm += w.rate * (s.len / v / 3600.0)
                maxRain = max(maxRain, w.rate)
                hwSum += w.wind * cos(Math.toRadians(w.dir - s.heading)) * s.len
                lenSum += s.len
                gust = max(gust, w.gust)
                tSum += w.temp
            }
            val hw = if (lenSum > 0) hwSum / lenSum else 0.0
            val temp = if (samples.isEmpty()) 0.0 else tSum / samples.size
            val light = when {
                maxRain >= 1.0 || hw >= 25.0 || gust >= 60.0 -> Light.RED
                maxRain >= 0.1 || hw >= 15.0 || gust >= 45.0 -> Light.YELLOW
                else -> Light.GREEN
            }
            val cost = rainMm * 30.0 + maxRain * 3.0 + max(0.0, hw) * 0.2 +
                max(0.0, gust - 40.0) * 0.1 + m * 0.01
            out.add(SlotResult(dep, dep + (lenSum / v * 1000.0).toLong(), light, rainMm, maxRain, hw, gust, temp, cost))
            m += STEP_MIN
        }
        return out
    }

    /** Index der empfohlenen Abfahrt. */
    fun best(slots: List<SlotResult>): Int {
        if (slots.isEmpty()) return -1
        val now = slots[0]
        if (now.light == Light.GREEN) return 0
        val firstGreen = slots.indexOfFirst { it.light == Light.GREEN }
        if (firstGreen >= 0) return firstGreen
        var minIdx = 0
        for (i in slots.indices) if (slots[i].cost < slots[minIdx].cost) minIdx = i
        return if (slots[minIdx].cost >= now.cost - 0.5) 0 else minIdx
    }
}

object Engine {
    private val DEFAULT_HOME = LatLon(48.1790, 11.4110)
    private val DEFAULT_WORK = LatLon(48.1960, 11.5640)

    private fun place(prefs: Prefs, key: String, addr: String, fallback: LatLon): LatLon {
        prefs.coord(key)?.let { return it }
        return try {
            val ll = Api.geocode(addr)
            if (ll != null) {
                prefs.saveCoord(key, ll)
                ll
            } else fallback
        } catch (e: Exception) {
            fallback
        }
    }

    fun compute(prefs: Prefs, toWork: Boolean): PlanResult {
        val home = place(prefs, "home", prefs.homeAddr, DEFAULT_HOME)
        val work = place(prefs, "work", prefs.workAddr, DEFAULT_WORK)
        val from = if (toWork) home else work
        val to = if (toWork) work else home
        val key = if (toWork) "route_work" else "route_home"
        var estimated = false
        var route = prefs.route(key)
        if (route == null) {
            route = try {
                Api.bikeRoute(from, to).also { prefs.saveRoute(key, it) }
            } catch (e: Exception) {
                estimated = true
                Route(listOf(from, to))
            }
        }
        val samples = route.samples(6)
        val fc = Api.weather(samples.map { it.pos })
        val slots = Planner.evaluate(samples, fc, prefs.speed, System.currentTimeMillis())
        return PlanResult(slots, route.length, estimated, prefs.speed)
    }
}
