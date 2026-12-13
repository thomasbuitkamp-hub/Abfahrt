package de.buitkamp.abfahrt

import android.app.Activity
import android.app.AlertDialog
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

class MainActivity : Activity() {
    private lateinit var prefs: Prefs
    private lateinit var lightView: TrafficLightView
    private lateinit var headline: TextView
    private lateinit var subline: TextView
    private lateinit var timeline: TimelineView
    private lateinit var detail: TextView
    private lateinit var routeInfo: TextView
    private lateinit var status: TextView
    private lateinit var btnWork: TextView
    private lateinit var btnHome: TextView

    private var toWork = true
    private var slots: List<SlotResult> = emptyList()
    private var lastLoad = 0L
    private var loading = false
    private var reloadAfter = false
    private val hm = SimpleDateFormat("HH:mm", Locale.GERMANY)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)
        toWork = Calendar.getInstance().get(Calendar.HOUR_OF_DAY) < 12
        setContentView(buildUi())
        updateDirButtons()
    }

    override fun onResume() {
        super.onResume()
        if (System.currentTimeMillis() - lastLoad > 5 * 60_000L) load()
    }

    // ---------- Oberfläche ----------

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).roundToInt()

    private fun text(s: String, size: Float, color: Int, bold: Boolean = false): TextView =
        TextView(this).apply {
            text = s
            textSize = size
            setTextColor(color)
            if (bold) typeface = Typeface.DEFAULT_BOLD
        }

    private fun bg(color: Int, radius: Int): GradientDrawable =
        GradientDrawable().apply {
            setColor(color)
            cornerRadius = dp(radius).toFloat()
        }

    private fun card(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = bg(C.CARD, 18)
        setPadding(dp(18), dp(16), dp(18), dp(16))
    }

    private fun lp(w: Int, h: Int, weight: Float = 0f, top: Int = 0): LinearLayout.LayoutParams =
        LinearLayout.LayoutParams(w, h, weight).apply { topMargin = dp(top) }

    private val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
    private val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT

    private fun chip(label: String, onClick: () -> Unit): TextView =
        text(label, 16f, Color.WHITE, true).apply {
            gravity = Gravity.CENTER
            setPadding(dp(8), dp(12), dp(8), dp(12))
            setOnClickListener { onClick() }
        }

    private fun buildUi(): View {
        val scroll = ScrollView(this)
        scroll.setBackgroundColor(C.BG)
        scroll.isFillViewport = true
        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.setPadding(dp(18), dp(20), dp(18), dp(28))
        scroll.addView(root)

        // Kopfzeile
        val header = LinearLayout(this)
        header.orientation = LinearLayout.HORIZONTAL
        header.gravity = Gravity.CENTER_VERTICAL
        header.addView(text("Abfahrt", 28f, Color.WHITE, true), lp(0, WRAP, 1f))
        val refresh = text("⟳", 26f, Color.WHITE).apply {
            setPadding(dp(12), dp(4), dp(12), dp(4))
            setOnClickListener { load() }
        }
        val settings = text("⚙", 24f, Color.WHITE).apply {
            setPadding(dp(12), dp(4), dp(4), dp(4))
            setOnClickListener { showSettings() }
        }
        header.addView(refresh)
        header.addView(settings)
        root.addView(header)

        // Richtung
        val dirRow = LinearLayout(this)
        dirRow.orientation = LinearLayout.HORIZONTAL
        btnWork = chip("Zur Arbeit") {
            if (!toWork) {
                toWork = true
                updateDirButtons()
                load()
            }
        }
        btnHome = chip("Nach Hause") {
            if (toWork) {
                toWork = false
                updateDirButtons()
                load()
            }
        }
        dirRow.addView(btnWork, lp(0, WRAP, 1f).apply { marginEnd = dp(6) })
        dirRow.addView(btnHome, lp(0, WRAP, 1f).apply { marginStart = dp(6) })
        root.addView(dirRow, lp(MATCH, WRAP, top = 14))

        // Ampel + Empfehlung
        val main = card()
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER_VERTICAL
        lightView = TrafficLightView(this)
        row.addView(lightView, LinearLayout.LayoutParams(dp(74), dp(186)))
        val texts = LinearLayout(this)
        texts.orientation = LinearLayout.VERTICAL
        texts.setPadding(dp(18), 0, 0, 0)
        headline = text("Lade …", 26f, Color.WHITE, true)
        subline = text("", 15f, C.SUB)
        texts.addView(headline)
        texts.addView(subline, lp(MATCH, WRAP, top = 8))
        row.addView(texts, lp(0, WRAP, 1f))
        main.addView(row)
        root.addView(main, lp(MATCH, WRAP, top = 16))

        // Zeitleiste
        val tl = card()
        tl.addView(text("Abfahrt in den nächsten 2 Stunden – antippen für Details", 13f, C.SUB))
        timeline = TimelineView(this)
        timeline.onSelect = { showDetail(it) }
        tl.addView(timeline, lp(MATCH, dp(92), top = 10))
        detail = text("", 15f, Color.WHITE)
        detail.setLineSpacing(dp(3).toFloat(), 1f)
        tl.addView(detail, lp(MATCH, WRAP, top = 12))
        root.addView(tl, lp(MATCH, WRAP, top = 16))

        routeInfo = text("", 13f, C.SUB)
        root.addView(routeInfo, lp(MATCH, WRAP, top = 16))
        status = text("", 12f, C.SUB)
        root.addView(status, lp(MATCH, WRAP, top = 4))
        root.addView(
            text("Wetter: Open-Meteo.com (DWD ICON-D2) · Route & Adressen: © OpenStreetMap-Mitwirkende", 11f, C.FAINT),
            lp(MATCH, WRAP, top = 14)
        )
        return scroll
    }

    private fun updateDirButtons() {
        btnWork.background = bg(if (toWork) 0xFF2B6E4A.toInt() else C.CARD, 14)
        btnHome.background = bg(if (!toWork) 0xFF2B6E4A.toInt() else C.CARD, 14)
        btnWork.setTextColor(if (toWork) Color.WHITE else C.SUB)
        btnHome.setTextColor(if (!toWork) Color.WHITE else C.SUB)
    }

    // ---------- Daten ----------

    private fun load() {
        if (loading) {
            reloadAfter = true
            return
        }
        loading = true
        reloadAfter = false
        status.text = "Lade Wetter …"
        val dir = toWork
        Thread {
            try {
                val res = Engine.compute(prefs, dir)
                runOnUiThread {
                    loading = false
                    if (dir != toWork || reloadAfter) load() else show(res)
                }
            } catch (e: Exception) {
                runOnUiThread {
                    loading = false
                    status.text = "Fehler: ${e.message ?: e.javaClass.simpleName}"
                    if (slots.isEmpty()) {
                        headline.text = "Keine Daten"
                        subline.text = "Internetverbindung prüfen und ⟳ antippen."
                    }
                    if (reloadAfter) load()
                }
            }
        }.start()
    }

    private fun show(r: PlanResult) {
        slots = r.slots
        if (slots.isEmpty()) return
        lastLoad = System.currentTimeMillis()
        val now = slots[0]
        val bestIdx = Planner.best(slots)
        val best = slots[bestIdx]
        lightView.light = now.light

        if (bestIdx == 0) {
            headline.text = when (now.light) {
                Light.GREEN -> "Jetzt los!"
                Light.YELLOW -> "Jetzt los –\nbesser wird's nicht"
                Light.RED -> "Ungemütlich –\nbleibt so"
            }
            subline.text = shortInfo(now)
        } else {
            val mins = ((best.depart - now.depart) / 60000L).toInt()
            headline.text = "In $mins Min. los"
            subline.text = "Abfahrt ${hm.format(Date(best.depart))}\n" + shortInfo(best) +
                "\n\nJetzt: " + shortInfo(now)
        }

        timeline.setData(slots, bestIdx)
        showDetail(bestIdx)

        val km = r.routeLenM / 1000.0
        val minutes = (r.routeLenM / (r.speed / 3.6) / 60.0).roundToInt()
        val from = if (toWork) place(prefs.homeAddr) else place(prefs.workAddr)
        val to = if (toWork) place(prefs.workAddr) else place(prefs.homeAddr)
        routeInfo.text = "$from → $to\n" +
            String.format(Locale.GERMANY, "%.1f km · ca. %d Min. bei %.0f km/h", km, minutes, r.speed) +
            if (r.estimated) "\n(Luftlinie – Radroute gerade nicht abrufbar)" else ""
        status.text = "Stand ${hm.format(Date(lastLoad))}"
    }

    private fun place(addr: String): String = addr.substringBefore(",").trim()

    private fun rainText(s: SlotResult): String =
        if (s.rainMm < 0.05 && s.maxRain < 0.1) "trocken"
        else String.format(Locale.GERMANY, "%.1f mm Regen (bis %.1f mm/h)", s.rainMm, s.maxRain)

    private fun windText(s: SlotResult): String {
        val hw = s.headwind.roundToInt()
        return when {
            hw >= 2 -> "$hw km/h Gegenwind"
            hw <= -2 -> "${abs(hw)} km/h Rückenwind"
            else -> "kaum Wind"
        }
    }

    private fun shortInfo(s: SlotResult): String = rainText(s) + ", " + windText(s)

    private fun showDetail(i: Int) {
        if (i !in slots.indices) return
        val s = slots[i]
        val sb = StringBuilder()
        sb.append("Abfahrt ${hm.format(Date(s.depart))}  →  Ankunft ${hm.format(Date(s.arrive))}\n")
        sb.append("☔  ").append(rainText(s)).append('\n')
        sb.append("💨  ").append(windText(s)).append(" · Böen bis ${s.maxGust.roundToInt()} km/h\n")
        sb.append("🌡  ${s.temp.roundToInt()} °C")
        if (s.temp <= 1.0) sb.append("  ·  ⚠ Glätte möglich")
        detail.text = sb.toString()
    }

    // ---------- Einstellungen ----------

    private fun showSettings() {
        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        box.setPadding(dp(22), dp(8), dp(22), 0)

        fun field(label: String, value: String, type: Int): EditText {
            box.addView(TextView(this).apply {
                text = label
                setPadding(0, dp(12), 0, 0)
            })
            val e = EditText(this)
            e.setText(value)
            e.inputType = type
            box.addView(e)
            return e
        }

        val addrType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_POSTAL_ADDRESS
        val home = field("Zuhause (Adresse)", prefs.homeAddr, addrType)
        val work = field("Arbeit (Adresse)", prefs.workAddr, addrType)
        val speed = field(
            "Durchschnittstempo in km/h",
            String.format(Locale.GERMANY, "%.0f", prefs.speed),
            InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
        )

        AlertDialog.Builder(this)
            .setTitle("Einstellungen")
            .setView(box)
            .setPositiveButton("Speichern") { _, _ ->
                val h = home.text.toString().trim()
                val w = work.text.toString().trim()
                if (h.isNotEmpty() && h != prefs.homeAddr) {
                    prefs.homeAddr = h
                    prefs.resetPlace("home")
                }
                if (w.isNotEmpty() && w != prefs.workAddr) {
                    prefs.workAddr = w
                    prefs.resetPlace("work")
                }
                val v = speed.text.toString().replace(',', '.').toDoubleOrNull()
                if (v != null && v in 5.0..60.0) prefs.speed = v
                load()
            }
            .setNegativeButton("Abbrechen", null)
            .show()
    }
}
