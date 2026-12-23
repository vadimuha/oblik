package app.oblik.ui

import android.app.Activity
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Build
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import app.oblik.R
import app.oblik.data.TxRow
import app.oblik.data.Dates
import app.oblik.data.Fmt
import app.oblik.data.Scope
import app.oblik.data.Type

object C {
    val BG = 0xFFF4F5F7.toInt()
    val CARD = Color.WHITE
    val STROKE = 0xFFE7E9EE.toInt()
    val TEXT = 0xFF141B2D.toInt()
    val TEXT2 = 0xFF6B7280.toInt()
    val HINT = 0xFFA1A7B3.toInt()
    val GREEN = 0xFF1FAE7A.toInt()
    val RED = 0xFFE05252.toInt()
    val BLUE = 0xFF3B7BDB.toInt()
    val DARK = 0xFF141B2D.toInt()
    val SEG = 0xFFECEEF2.toInt()
    val TRACK = 0xFFEEF0F3.toInt()
}

val PALETTE = intArrayOf(
    0xFF3B7BDB.toInt(), 0xFF1FAE7A.toInt(), 0xFFE8893A.toInt(), 0xFF8E5BD9.toInt(), 0xFFE05252.toInt(),
    0xFF1FA2B5.toInt(), 0xFFD9548F.toInt(), 0xFF6B7280.toInt(), 0xFFC99A1E.toInt(), 0xFF4E5BD6.toInt(),
)

const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT

val MEDIUM: Typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)

fun Context.dp(v: Number): Int = (v.toFloat() * resources.displayMetrics.density + 0.5f).toInt()
fun Context.dpf(v: Number): Float = v.toFloat() * resources.displayMetrics.density
fun View.dp(v: Number): Int = context.dp(v)
fun View.dpf(v: Number): Float = context.dpf(v)

fun withAlpha(color: Int, a: Int) = (color and 0x00FFFFFF) or (a shl 24)

fun rounded(color: Int, radius: Float, strokeColor: Int = 0, strokeWidth: Int = 0) = GradientDrawable().apply {
    setColor(color)
    cornerRadius = radius
    if (strokeWidth > 0) setStroke(strokeWidth, strokeColor)
}

fun oval(color: Int, strokeColor: Int = 0, strokeWidth: Int = 0) = GradientDrawable().apply {
    shape = GradientDrawable.OVAL
    setColor(color)
    if (strokeWidth > 0) setStroke(strokeWidth, strokeColor)
}

private fun rippleColor(light: Boolean) = ColorStateList.valueOf(if (light) 0x33FFFFFF else 0x14000000)
fun ripple(bg: Drawable?, radius: Float, light: Boolean = false): Drawable = RippleDrawable(rippleColor(light), bg, rounded(Color.WHITE, radius))
fun rippleOval(bg: Drawable?, light: Boolean = false): Drawable = RippleDrawable(rippleColor(light), bg, oval(Color.WHITE))
fun rippleBorderless(): Drawable = RippleDrawable(rippleColor(false), null, null)

// ---------- Побудова View ----------

fun Context.text(s: CharSequence, size: Float = 14f, color: Int = C.TEXT, weight: Int = 0): TextView = TextView(this).apply {
    text = s
    textSize = size
    setTextColor(color)
    typeface = when (weight) {
        1 -> MEDIUM
        2 -> Typeface.DEFAULT_BOLD
        else -> Typeface.DEFAULT
    }
}

fun TextView.single(): TextView = apply { setSingleLine(true); ellipsize = TextUtils.TruncateAt.END }

/** Назви: до двох рядків, далі «…». */
fun TextView.twoLines(): TextView = apply { maxLines = 2; ellipsize = TextUtils.TruncateAt.END }

/**
 * Однорядковий текст, що зменшує шрифт, аби вміститися, замість обрізання «…».
 * Для сум (їх не можна обрізати) і коротких підписів у тісних місцях.
 */
class FitText(ctx: Context, private val sizeSp: Float, private val minRatio: Float = 0.45f) : TextView(ctx) {
    private val probe = Paint()

    /** Розмір, який вийшов би без обмеження [cap] (px). */
    var fitted = 0f
        private set

    /** Спільна межа розміру для групи підписів (px), щоб вони були однакові. */
    var cap = Float.MAX_VALUE
        set(v) {
            if (field != v) { field = v; requestLayout() }
        }

    init {
        setSingleLine(true)
        ellipsize = TextUtils.TruncateAt.END // лише крайній випадок, коли менше вже нікуди
        textSize = sizeSp
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        if (MeasureSpec.getMode(widthMeasureSpec) != MeasureSpec.UNSPECIFIED) {
            val avail = MeasureSpec.getSize(widthMeasureSpec) - compoundPaddingLeft - compoundPaddingRight
            val base = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, sizeSp, resources.displayMetrics)
            probe.set(paint)
            probe.textSize = base
            val tw = probe.measureText(text, 0, text.length)
            fitted = if (avail in 1 until tw.toInt() + 1) maxOf(base * avail / tw * 0.98f, base * minRatio) else base
            val target = minOf(fitted, cap)
            if (kotlin.math.abs(target - textSize) > 0.5f) setTextSize(TypedValue.COMPLEX_UNIT_PX, target)
        }
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
    }
}

fun Context.fit(s: CharSequence, size: Float, color: Int = C.TEXT, weight: Int = 0, minRatio: Float = 0.45f): FitText =
    FitText(this, size, minRatio).apply {
        text = s
        setTextColor(color)
        typeface = when (weight) {
            1 -> MEDIUM
            2 -> Typeface.DEFAULT_BOLD
            else -> Typeface.DEFAULT
        }
    }

inline fun Context.vbox(block: LinearLayout.() -> Unit = {}): LinearLayout =
    LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; block() }

inline fun Context.hbox(block: LinearLayout.() -> Unit = {}): LinearLayout =
    LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; block() }

fun lp(w: Int = MATCH, h: Int = WRAP, weight: Float = 0f, l: Int = 0, t: Int = 0, r: Int = 0, b: Int = 0) =
    LinearLayout.LayoutParams(w, h, weight).apply { setMargins(l, t, r, b) }

fun <T : View> ViewGroup.add(v: T, p: ViewGroup.LayoutParams? = null): T {
    if (p == null) addView(v) else addView(v, p)
    return v
}

fun Context.iconView(res: Int, color: Int, pad: Int = 0): ImageView = ImageView(this).apply {
    setImageResource(res)
    imageTintList = ColorStateList.valueOf(color)
    setPadding(pad, pad, pad, pad)
    scaleType = ImageView.ScaleType.FIT_CENTER
}

fun Context.toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()

fun Context.card(pad: Int = 16): LinearLayout = vbox {
    background = rounded(C.CARD, dpf(16), C.STROKE, dp(1))
    val p = dp(pad)
    setPadding(p, p, p, p)
}

fun Context.heading(s: String) = text(s, 24f, C.TEXT, 2)
fun Context.cardTitle(s: String) = text(s, 16f, C.TEXT, 2)
fun Context.sectionLabel(s: String) = text(s.uppercase(), 12f, C.TEXT2, 1).apply { letterSpacing = 0.05f }
fun Context.emptyText(s: String) = text(s, 13f, C.HINT).apply {
    gravity = Gravity.CENTER
    setPadding(0, dp(14), 0, dp(14))
}

fun Context.primaryButton(s: String, onClick: () -> Unit): TextView = text(s, 15f, Color.WHITE, 1).apply {
    gravity = Gravity.CENTER
    background = ripple(rounded(C.DARK, dpf(12)), dpf(12), light = true)
    minHeight = dp(52)
    setOnClickListener { onClick() }
}

fun Context.outlineButton(s: String, color: Int = C.TEXT, onClick: () -> Unit): TextView = text(s, 15f, color, 1).apply {
    gravity = Gravity.CENTER
    background = ripple(rounded(C.CARD, dpf(12), C.STROKE, dp(1)), dpf(12))
    minHeight = dp(48)
    setOnClickListener { onClick() }
}

fun Context.arrowBtn(res: Int, enabled: Boolean, onClick: () -> Unit): ImageView =
    iconView(res, if (enabled) C.TEXT else C.STROKE, dp(6)).apply {
        if (enabled) {
            background = rippleBorderless()
            setOnClickListener { onClick() }
        }
    }

fun Context.chevron() = iconView(R.drawable.ic_right, C.HINT)

fun Context.dot(color: Int) = View(this).apply { background = oval(color) }

/**
 * Перший видимий символ назви цілим: «👨‍👩‍👧» не розрізається на «👨»,
 * тон шкіри, варіант емодзі та діакритика лишаються при своїй літері.
 */
fun firstLetter(name: String): String {
    val t = name.trim()
    if (t.isEmpty()) return "?"
    var end = Character.charCount(t.codePointAt(0))
    while (end < t.length) {
        val cp = t.codePointAt(end)
        end += when {
            cp == 0x200D && end + 1 < t.length -> 1 + Character.charCount(t.codePointAt(end + 1)) // ZWJ + наступний
            cp == 0xFE0F || cp == 0xFE0E || cp in 0x1F3FB..0x1F3FF || cp == 0x20E3 -> Character.charCount(cp)
            Character.getType(cp) == Character.NON_SPACING_MARK.toInt() ||
                Character.getType(cp) == Character.ENCLOSING_MARK.toInt() -> Character.charCount(cp)
            else -> break
        }
    }
    return t.substring(0, end).uppercase()
}

fun Context.catBadge(name: String, color: Int, size: Int = 36): TextView = text(firstLetter(name), 15f, color, 2).apply {
    gravity = Gravity.CENTER
    background = rounded(withAlpha(color, 0x26), dpf(10))
    layoutParams = LinearLayout.LayoutParams(dp(size), dp(size))
}

fun Context.progress(frac: Float, color: Int): LinearLayout = hbox {
    background = rounded(C.TRACK, dpf(3))
    weightSum = 1f
    add(View(context).apply { background = rounded(color, dpf(3)) }, lp(0, MATCH, frac.coerceIn(0.02f, 1f)))
}

fun Context.txRow(r: TxRow, onLong: (() -> Unit)? = null, onClick: () -> Unit): LinearLayout = hbox {
    setPadding(dp(4), dp(8), dp(4), dp(8))
    background = ripple(null, dpf(10))
    setOnClickListener { onClick() }
    if (onLong != null) setOnLongClickListener { onLong(); true }
    add(catBadge(r.categoryName, r.categoryColor))
    val mid = add(vbox(), lp(0, WRAP, 1f, l = dp(12), r = dp(8)))
    mid.add(text(r.categoryName, 14f, C.TEXT, 1).single())
    val scope = if (r.tx.scope == Scope.BUSINESS) "Бізнес" else "Особисті"
    mid.add(text("${Dates.short(r.tx.ts)} · $scope · ${r.accountName}", 12f, C.TEXT2).single())
    if (r.tx.note.isNotEmpty()) mid.add(text(r.tx.note, 12f, C.HINT).single())
    val inc = r.tx.type == Type.INCOME
    add(text((if (inc) "+" else "−") + Fmt.money(r.tx.amount), 14f, if (inc) C.GREEN else C.RED, 2))
}

/** Сегментований перемикач: «Особисті | Бізнес». */
class Segmented(
    ctx: Context,
    labels: List<String>,
    icons: List<Int>? = null,
    small: Boolean = false,
    private val onChange: (Int) -> Unit,
) : LinearLayout(ctx) {
    private val items = ArrayList<LinearLayout>()
    private val tvs = ArrayList<TextView>()
    private val ivs = ArrayList<ImageView?>()
    private val radius = ctx.dpf(if (small) 9 else 11)
    var selected = 0
        private set

    init {
        orientation = HORIZONTAL
        background = rounded(C.SEG, ctx.dpf(if (small) 11 else 13))
        val p = ctx.dp(3)
        setPadding(p, p, p, p)
        labels.forEachIndexed { i, s ->
            val item = LinearLayout(ctx).apply {
                orientation = HORIZONTAL
                gravity = Gravity.CENTER
                setOnClickListener { if (selected != i) { select(i); onChange(i) } }
            }
            val res = icons?.getOrNull(i)
            val iv = if (res != null) ImageView(ctx).apply { setImageResource(res) } else null
            if (iv != null) item.addView(iv, LayoutParams(ctx.dp(16), ctx.dp(16)).apply { rightMargin = ctx.dp(6) })
            // Великий: рівні частки ширини, тож довгий підпис («Тиждень») зменшується, а не обрізається
            val tv = if (small) TextView(ctx).apply {
                text = s
                textSize = 12f
                typeface = MEDIUM
                setSingleLine(true)
            } else ctx.fit(s, 14f, C.TEXT, 1)
            item.addView(tv)
            if (small) {
                item.setPadding(ctx.dp(10), ctx.dp(4), ctx.dp(10), ctx.dp(4))
                addView(item, LayoutParams(WRAP, WRAP))
            } else {
                addView(item, LayoutParams(0, ctx.dp(38), 1f))
            }
            items += item; tvs += tv; ivs += iv
        }
        // Усі підписи — одного розміру: найменшого з тих, що вміщаються
        if (!small) addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
            val f = tvs.filterIsInstance<FitText>()
            val m = f.minOfOrNull { it.fitted } ?: 0f
            if (m > 0f) post { f.forEach { it.cap = m } }
        }
        select(0)
    }

    fun select(i: Int) {
        selected = i
        for (j in items.indices) {
            val on = j == i
            items[j].background = if (on) rounded(Color.WHITE, radius) else null
            items[j].elevation = if (on) context.dpf(1) else 0f
            tvs[j].setTextColor(if (on) C.TEXT else C.TEXT2)
            ivs[j]?.imageTintList = ColorStateList.valueOf(if (on) C.TEXT else C.TEXT2)
        }
    }
}

// ---------- Системні панелі ----------

class Bars(val l: Int, val t: Int, val r: Int, val b: Int)

@Suppress("DEPRECATION")
fun WindowInsets.bars(ime: Boolean = false): Bars = if (Build.VERSION.SDK_INT >= 30) {
    val type = WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout() or
        (if (ime) WindowInsets.Type.ime() else 0)
    val i = getInsets(type)
    Bars(i.left, i.top, i.right, i.bottom)
} else {
    Bars(systemWindowInsetLeft, systemWindowInsetTop, systemWindowInsetRight, systemWindowInsetBottom)
}

/** Малюємо під статус-баром і навігацією; відступи ставимо самі через insets. Викликати після setContentView. */
@Suppress("DEPRECATION")
fun Activity.edgeToEdge() {
    val w = window
    if (Build.VERSION.SDK_INT >= 29) {
        w.isNavigationBarContrastEnforced = false
        w.isStatusBarContrastEnforced = false
    }
    w.statusBarColor = Color.TRANSPARENT
    w.navigationBarColor = if (Build.VERSION.SDK_INT >= 26) Color.TRANSPARENT else 0x66000000
    if (Build.VERSION.SDK_INT >= 30) {
        w.setDecorFitsSystemWindows(false)
        val light = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
        w.insetsController?.setSystemBarsAppearance(light, light)
    } else {
        var f = View.SYSTEM_UI_FLAG_LAYOUT_STABLE or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
            View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
        if (Build.VERSION.SDK_INT >= 26) f = f or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        w.decorView.systemUiVisibility = f
    }
}
