package de.buitkamp.abfahrt

import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

data class LatLon(val lat: Double, val lon: Double)

object Geo {
    fun distM(a: LatLon, b: LatLon): Double {
        val r = 6371000.0
        val dLat = Math.toRadians(b.lat - a.lat)
        val dLon = Math.toRadians(b.lon - a.lon)
        val h = sin(dLat / 2) * sin(dLat / 2) +
            cos(Math.toRadians(a.lat)) * cos(Math.toRadians(b.lat)) * sin(dLon / 2) * sin(dLon / 2)
        return 2 * r * asin(sqrt(h))
    }

    /** Fahrtrichtung in Grad (0 = Nord, 90 = Ost). */
    fun bearing(a: LatLon, b: LatLon): Double {
        val p1 = Math.toRadians(a.lat)
        val p2 = Math.toRadians(b.lat)
        val dl = Math.toRadians(b.lon - a.lon)
        val y = sin(dl) * cos(p2)
        val x = cos(p1) * sin(p2) - sin(p1) * cos(p2) * cos(dl)
        return (Math.toDegrees(atan2(y, x)) + 360.0) % 360.0
    }
}

/** Ein Messpunkt auf der Strecke: Position, Entfernung vom Start, Fahrtrichtung, Länge des Abschnitts. */
data class Sample(val pos: LatLon, val dist: Double, val heading: Double, val len: Double)

class Route(val points: List<LatLon>) {
    private val cum = DoubleArray(points.size)

    init {
        for (i in 1 until points.size) cum[i] = cum[i - 1] + Geo.distM(points[i - 1], points[i])
    }

    val length: Double get() = if (cum.isEmpty()) 0.0 else cum[cum.size - 1]

    fun pointAt(d: Double): LatLon {
        if (points.size == 1) return points[0]
        val dd = d.coerceIn(0.0, length)
        var i = 1
        while (i < points.size - 1 && cum[i] < dd) i++
        val segLen = cum[i] - cum[i - 1]
        val t = if (segLen <= 0.0) 0.0 else (dd - cum[i - 1]) / segLen
        val a = points[i - 1]
        val b = points[i]
        return LatLon(a.lat + (b.lat - a.lat) * t, a.lon + (b.lon - a.lon) * t)
    }

    /** Teilt die Strecke in k gleich lange Abschnitte und liefert deren Mittelpunkte. */
    fun samples(k: Int): List<Sample> {
        val seg = length / k
        return (0 until k).map { j ->
            val d = seg * (j + 0.5)
            Sample(pointAt(d), d, Geo.bearing(pointAt(d - 250.0), pointAt(d + 250.0)), seg)
        }
    }

    fun encode(): String = points.joinToString(";") { "${it.lat},${it.lon}" }

    companion object {
        fun decode(s: String): Route? {
            val pts = s.split(";").mapNotNull { part ->
                val xy = part.split(",")
                if (xy.size != 2) null else {
                    val la = xy[0].toDoubleOrNull()
                    val lo = xy[1].toDoubleOrNull()
                    if (la == null || lo == null) null else LatLon(la, lo)
                }
            }
            return if (pts.size >= 2) Route(pts) else null
        }
    }
}
