package de.buitkamp.abfahrt

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.min

object C {
    val BG = 0xFF101317.toInt()
    val CARD = 0xFF1B2027.toInt()
    val SUB = 0xFFA9B1BC.toInt()
    val FAINT = 0xFF6B7480.toInt()
    val GREEN = 0xFF2ECC71.toInt()
    val YELLOW = 0xFFF1C40F.toInt()
    val RED = 0xFFE74C3C.toInt()

    fun of(l: Light): Int = when (l) {
        Light.GREEN -> GREEN
        Light.YELLOW -> YELLOW
        Light.RED -> RED
    }

    fun dim(c: Int, f: Float = 0.25f): Int =
        Color.rgb((Color.red(c) * f).toInt(), (Color.green(c) * f).toInt(), (Color.blue(c) * f).toInt())
}

class TrafficLightView(ctx: Context) : View(ctx) {
    var light: Light? = null
        set(v) {
            field = v
            invalidate()
        }

    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()

    override fun onDraw(c: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        p.color = 0xFF0B0D10.toInt()
        rect.set(0f, 0f, w, h)
        c.drawRoundRect(rect, w * 0.3f, w * 0.3f, p)
        val r = min(w * 0.34f, h / 7f)
        val cx = w / 2f
        val order = listOf(Light.RED, Light.YELLOW, Light.GREEN)
        for (i in order.indices) {
            val l = order[i]
            val cy = h * (i * 2 + 1) / 6f
            val on = light == l
            if (on) {
                p.color = C.of(l)
                p.alpha = 60
                c.drawCircle(cx, cy, r * 1.3f, p)
            }
            p.color = if (on) C.of(l) else C.dim(C.of(l))
            c.drawCircle(cx, cy, r, p)
        }
    }
}

class TimelineView(ctx: Context) : View(ctx) {
    var onSelect: ((Int) -> Unit)? = null

    private var slots: List<SlotResult> = emptyList()
    private var selected = -1
    private var best = -1
    private val d = resources.displayMetrics.density
    private val bar = Paint(Paint.ANTI_ALIAS_FLAG)
    private val outline = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2f * d
        color = Color.WHITE
    }
    private val label = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = C.SUB
        textSize = 11f * resources.displayMetrics.scaledDensity
    }
    private val star = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = 12f * resources.displayMetrics.scaledDensity
        textAlign = Paint.Align.CENTER
    }
    private val hm = SimpleDateFormat("HH:mm", Locale.GERMANY)
    private val rect = RectF()

    fun setData(s: List<SlotResult>, bestIdx: Int) {
        slots = s
        best = bestIdx
        selected = bestIdx
        invalidate()
    }

    override fun onDraw(c: Canvas) {
        if (slots.isEmpty()) return
        val n = slots.size
        val bw = width.toFloat() / n
        val gap = min(1.5f * d, bw * 0.15f)
        val top = 18f * d
        val bottom = height - 20f * d
        val r = 3f * d
        for (i in 0 until n) {
            val x = i * bw
            bar.color = C.of(slots[i].light)
            bar.alpha = if (i == selected) 255 else 170
            rect.set(x + gap, top, x + bw - gap, bottom)
            c.drawRoundRect(rect, r, r, bar)
            if (i == selected) c.drawRoundRect(rect, r, r, outline)
        }
        if (best >= 0) c.drawText("★", best * bw + bw / 2f, top - 5f * d, star)
        var i = 0
        while (i < n) {
            val t = if (i == 0) "jetzt" else hm.format(Date(slots[i].depart))
            label.textAlign = if (i == 0) Paint.Align.LEFT else Paint.Align.CENTER
            val x = if (i == 0) 0f else i * bw + bw / 2f
            c.drawText(t, x, height - 4f * d, label)
            i += 6
        }
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (slots.isEmpty()) return false
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                parent?.requestDisallowInterceptTouchEvent(true)
                val i = (e.x / (width.toFloat() / slots.size)).toInt().coerceIn(0, slots.size - 1)
                if (i != selected) {
                    selected = i
                    invalidate()
                    onSelect?.invoke(i)
                }
            }
            MotionEvent.ACTION_UP -> performClick()
        }
        return true
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }
}
