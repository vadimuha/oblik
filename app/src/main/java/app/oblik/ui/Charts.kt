package app.oblik.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.util.TypedValue
import android.view.MotionEvent
import android.view.View
import kotlin.math.max
import kotlin.math.min

private fun View.sp(v: Float) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, v, resources.displayMetrics)

/** Через скільки підписів малювати, щоб сусідні не злипались (великий шрифт, вузький екран). */
private fun labelStep(labels: List<String>, p: Paint, slot: Float, gap: Float): Int {
    if (slot <= 0f) return 1
    var w = 0f
    for (s in labels) w = max(w, p.measureText(s))
    return max(1, kotlin.math.ceil((w + gap) / slot).toInt())
}

/** Плавний лінійний графік доходів (зелений) і витрат (червоний). */
class LineChart(ctx: Context) : View(ctx) {
    private val d = ctx.resources.displayMetrics.density
    private var labels: List<String> = emptyList()
    private var a = LongArray(0)
    private var b = LongArray(0)

    private val grid = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFE8EAEE.toInt(); style = Paint.Style.STROKE; strokeWidth = d
        pathEffect = DashPathEffect(floatArrayOf(4 * d, 4 * d), 0f)
    }
    private val lineA = line(C.GREEN)
    private val lineB = line(C.RED)
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val white = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
    private val label = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = C.TEXT2; textAlign = Paint.Align.CENTER }
    private val pa = Path()
    private val pb = Path()
    private val pf = Path()
    private var l = 0f
    private var r = 0f
    private var t = 0f
    private var bot = 0f
    private var mx = 1f
    private var n = 0

    private fun line(c: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = c; style = Paint.Style.STROKE; strokeWidth = 2.5f * d
        strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
    }

    fun set(labels: List<String>, inc: LongArray, exp: LongArray) {
        this.labels = labels
        a = inc
        b = exp
        label.textSize = sp(if (labels.size > 8) 10f else 11f)
        invalidate()
    }

    private fun x(i: Int) = if (n <= 1) (l + r) / 2 else l + (r - l) * i / (n - 1)
    private fun y(v: Long) = bot - (bot - t) * (v / mx)

    private fun path(p: Path, v: LongArray) {
        p.reset()
        p.moveTo(x(0), y(v[0]))
        for (i in 1 until n) {
            val x0 = x(i - 1)
            val x1 = x(i)
            val m = (x0 + x1) / 2
            p.cubicTo(m, y(v[i - 1]), m, y(v[i]), x1, y(v[i]))
        }
    }

    override fun onDraw(c: Canvas) {
        n = labels.size
        if (n == 0 || a.size < n || b.size < n) return
        l = 14 * d; r = width - 14 * d; t = 8 * d; bot = height - 24 * d
        for (i in 0..3) {
            val yy = t + (bot - t) * i / 3f
            c.drawLine(l, yy, r, yy, grid)
        }
        var maxV = 1L
        for (i in 0 until n) maxV = maxOf(maxV, a[i], b[i])
        mx = maxV * 1.12f
        path(pa, a)
        path(pb, b)
        area(c, pb, C.RED, 0x22)
        area(c, pa, C.GREEN, 0x44)
        c.drawPath(pb, lineB)
        c.drawPath(pa, lineA)
        endDot(c, x(n - 1), y(b[n - 1]), lineB)
        endDot(c, x(n - 1), y(a[n - 1]), lineA)
        // Підписи: проріджені, якщо не вміщаються; поточний (останній) місяць — завжди; крайні не виходять за картку
        val step = labelStep(labels, label, if (n > 1) (r - l) / (n - 1) else width.toFloat(), 4 * d)
        for (i in 0 until n) {
            if ((n - 1 - i) % step != 0) continue
            val half = label.measureText(labels[i]) / 2
            c.drawText(labels[i], x(i).coerceIn(half, max(half, width - half)), height - 6 * d, label)
        }
    }

    private fun area(c: Canvas, p: Path, color: Int, al: Int) {
        pf.set(p)
        pf.lineTo(x(n - 1), bot)
        pf.lineTo(x(0), bot)
        pf.close()
        fill.shader = LinearGradient(0f, t, 0f, bot, withAlpha(color, al), withAlpha(color, 0), Shader.TileMode.CLAMP)
        c.drawPath(pf, fill)
    }

    private fun endDot(c: Canvas, cx: Float, cy: Float, p: Paint) {
        c.drawCircle(cx, cy, 4.5f * d, white)
        c.drawCircle(cx, cy, 4.5f * d, p)
    }
}

/** Стовпчики по місяцях або днях; [set] виділяє один із них, натискання — [onSelect]. */
class BarChart(ctx: Context) : View(ctx) {
    var onSelect: ((Int) -> Unit)? = null
    private val d = ctx.resources.displayMetrics.density
    private var labels: List<String> = emptyList()
    private var a = LongArray(0)
    private var b = LongArray(0)
    private var sel = -1
    private val pa = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = C.GREEN }
    private val pb = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = C.RED }
    private val hl = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = C.SEG }
    private val label = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val rect = RectF()

    fun set(labels: List<String>, inc: LongArray, exp: LongArray, selected: Int) {
        this.labels = labels
        a = inc
        b = exp
        sel = selected
        label.textSize = sp(10f)
        invalidate()
    }

    override fun onDraw(c: Canvas) {
        val n = labels.size
        if (n == 0 || a.size < n || b.size < n) return
        val left = 4 * d
        val top = 6 * d
        val bottom = height - 22 * d
        val gw = (width - 8 * d) / n
        val bw = min(gw * 0.3f, 10 * d)
        val gap = 2 * d
        var maxV = 1L
        for (i in 0 until n) maxV = maxOf(maxV, a[i], b[i])
        val mx = maxV * 1.08f
        if (sel in 0 until n) {
            rect.set(left + gw * sel + d, 0f, left + gw * (sel + 1) - d, height.toFloat())
            c.drawRoundRect(rect, 8 * d, 8 * d, hl)
        }
        label.typeface = Typeface.DEFAULT_BOLD
        val step = labelStep(labels, label, gw, 3 * d)
        for (i in 0 until n) {
            val cx = left + gw * (i + 0.5f)
            bar(c, cx - gap / 2 - bw, cx - gap / 2, bottom - h(a[i], mx, bottom - top), bottom, pa)
            bar(c, cx + gap / 2, cx + gap / 2 + bw, bottom - h(b[i], mx, bottom - top), bottom, pb)
            // Виділений стовпчик підписаний завжди; решта — через step, щоб не злипались з ним і між собою
            if (i != sel && (i % step != 0 || (sel >= 0 && kotlin.math.abs(i - sel) < step))) continue
            label.color = if (i == sel) C.TEXT else C.TEXT2
            label.typeface = if (i == sel) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            val half = label.measureText(labels[i]) / 2
            c.drawText(labels[i], cx.coerceIn(half, max(half, width - half)), height - 7 * d, label)
        }
    }

    private fun h(v: Long, mx: Float, full: Float) = if (v <= 0) 0f else max(full * v / mx, 2 * d)

    private fun bar(c: Canvas, l: Float, r: Float, t: Float, b: Float, p: Paint) {
        if (b - t <= 0f) return
        rect.set(l, t, r, b)
        val rr = min((r - l) / 2, b - t)
        c.drawRoundRect(rect, rr, rr, p)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (labels.isEmpty()) return false
        if (e.action == MotionEvent.ACTION_UP) {
            val gw = (width - 8 * d) / labels.size
            val i = ((e.x - 4 * d) / gw).toInt().coerceIn(0, labels.size - 1)
            post { onSelect?.invoke(i) }
        }
        return true
    }
}

/** Кругова діаграма: сектори кольорами категорій, відсотки на великих секторах. */
class PieChart(ctx: Context) : View(ctx) {
    class Item(val value: Long, val color: Int)

    private val d = ctx.resources.displayMetrics.density
    private var items: List<Item> = emptyList()
    private var total = 1L
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val sep = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE; style = Paint.Style.STROKE; strokeWidth = 2 * d; strokeJoin = Paint.Join.ROUND
    }
    private val pct = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE; textAlign = Paint.Align.CENTER; typeface = Typeface.DEFAULT_BOLD; textSize = sp(12f)
    }
    private val rect = RectF()

    fun set(list: List<Item>) {
        items = list.filter { it.value > 0 }
        total = items.sumOf { it.value }.coerceAtLeast(1L)
        invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), (200 * d).toInt())
    }

    override fun onDraw(c: Canvas) {
        if (items.isEmpty()) return
        val r = min(width, height) / 2f - 2 * d
        val cx = width / 2f
        val cy = height / 2f
        rect.set(cx - r, cy - r, cx + r, cy + r)
        if (items.size == 1) {
            fill.color = items[0].color
            c.drawCircle(cx, cy, r, fill)
            c.drawText("100%", cx, cy - (pct.descent() + pct.ascent()) / 2, pct)
            return
        }
        var start = -90f
        for (it in items) {
            val sweep = 360f * it.value / total
            fill.color = it.color
            c.drawArc(rect, start, sweep, true, fill)
            start += sweep
        }
        // Білі розділювачі між секторами
        start = -90f
        for (it in items) {
            val sweep = 360f * it.value / total
            c.drawArc(rect, start, sweep, true, sep)
            start += sweep
        }
        // Відсотки всередині секторів, де вистачає місця
        start = -90f
        for (it in items) {
            val sweep = 360f * it.value / total
            if (sweep >= 24f) {
                val a = Math.toRadians((start + sweep / 2).toDouble())
                val tx = cx + (r * 0.62f) * Math.cos(a).toFloat()
                val ty = cy + (r * 0.62f) * Math.sin(a).toFloat()
                val p = Math.round(it.value * 100.0 / total)
                c.drawText("$p%", tx, ty - (pct.descent() + pct.ascent()) / 2, pct)
            }
            start += sweep
        }
    }
}
