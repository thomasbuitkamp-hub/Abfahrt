package de.buitkamp.abfahrt

import android.content.Context

class Prefs(ctx: Context) {
    private val p = ctx.getSharedPreferences("abfahrt", Context.MODE_PRIVATE)

    var homeAddr: String
        get() = p.getString("homeAddr", DEF_HOME) ?: DEF_HOME
        set(v) {
            p.edit().putString("homeAddr", v).apply()
        }

    var workAddr: String
        get() = p.getString("workAddr", DEF_WORK) ?: DEF_WORK
        set(v) {
            p.edit().putString("workAddr", v).apply()
        }

    var speed: Double
        get() = p.getFloat("speed", 20f).toDouble()
        set(v) {
            p.edit().putFloat("speed", v.toFloat()).apply()
        }

    fun coord(key: String): LatLon? {
        val s = p.getString("coord_$key", null) ?: return null
        val xy = s.split(",")
        if (xy.size != 2) return null
        val la = xy[0].toDoubleOrNull() ?: return null
        val lo = xy[1].toDoubleOrNull() ?: return null
        return LatLon(la, lo)
    }

    fun saveCoord(key: String, ll: LatLon) {
        p.edit().putString("coord_$key", "${ll.lat},${ll.lon}").apply()
    }

    fun route(key: String): Route? = p.getString(key, null)?.let { Route.decode(it) }

    fun saveRoute(key: String, r: Route) {
        p.edit().putString(key, r.encode()).apply()
    }

    /** Ort geändert: Koordinate und beide Routen neu bestimmen. */
    fun resetPlace(key: String) {
        p.edit().remove("coord_$key").remove("route_work").remove("route_home").apply()
    }

    companion object {
        const val DEF_HOME = "Vestastraße, 81249 München"
        const val DEF_WORK = "Schleißheimer Straße 422, 80809 München"
    }
}
