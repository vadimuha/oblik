package app.oblik.ui

import android.app.DatePickerDialog
import android.content.Context
import android.graphics.Color
import android.os.Build
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TableLayout
import android.widget.TableRow
import app.oblik.MainActivity
import app.oblik.R
import app.oblik.data.CatSum
import app.oblik.data.Dates
import app.oblik.data.Db
import app.oblik.data.Fmt
import app.oblik.data.Scope
import app.oblik.data.TxRow
import app.oblik.data.Type
import java.util.Calendar

/** Екран — це просто ScrollView, який повністю перебудовується в refresh(). Дешево і без фрагментів. */
abstract class Screen(val act: MainActivity) {
    protected val col: LinearLayout = act.vbox {
        val p = act.dp(16)
        setPadding(p, act.dp(8), p, act.dp(24))
    }
    val view: View = ScrollView(act).apply {
        isVerticalScrollBarEnabled = false
        addView(col, FrameLayout.LayoutParams(MATCH, WRAP))
    }

    fun refresh() {
        col.removeAllViews()
        build()
    }

    protected abstract fun build()

    /** «Назад» усередині екрана; false — екрану нікуди повертатися. */
    open fun back(): Boolean = false
}

// ======================= Головна =======================

class HomeScreen(a: MainActivity) : Screen(a) {
    private var scope = Scope.PERSONAL
    private var mode = 0
    private var month = Dates.nowMonth()

    override fun build() {
        with(act) {
            val db = Db.get(this)
            val now = Dates.nowMonth()
            if (month > now) month = now
            val mn = Dates.MONTHS[now % 12].lowercase()
            val ms = Dates.start(now)
            val me = Dates.start(now + 1)

            // Заголовок
            val header = col.add(hbox(), lp(t = dp(8), b = dp(16)))
            header.add(text("₴", 20f, Color.WHITE, 2).apply {
                gravity = Gravity.CENTER
                background = oval(C.DARK)
            }, lp(dp(44), dp(44)))
            val hv = header.add(vbox(), lp(0, WRAP, 1f, l = dp(12)))
            hv.add(text(greeting(), 13f, C.TEXT2))
            hv.add(text("Баланс", 22f, C.TEXT, 2))

            col.add(
                Segmented(this, listOf("Особисті", "Бізнес"), listOf(R.drawable.ic_person, R.drawable.ic_work)) {
                    scope = it; refresh()
                }.apply { select(scope) },
                lp(b = dp(12)),
            )

            // Загальний баланс
            val accounts = db.accounts()
            val totals = db.totals(ms, me, scope)
            val bal = col.add(card(), lp(b = dp(12)))
            bal.add(text("Загальний баланс", 13f, C.TEXT2))
            bal.add(fit(Fmt.money(accounts.sumOf { it.balance }), 30f, C.TEXT, 2), lp(t = dp(4)))
            val sr = bal.add(hbox(), lp(t = dp(14)))
            // Знак лише біля ненульової суми: «₴0», а не «−₴0»
            sr.add(stat(R.drawable.ic_up, C.GREEN, (if (totals.income > 0) "+" else "") + Fmt.money(totals.income), "Доходи за $mn"), lp(0, WRAP, 1f))
            sr.add(stat(R.drawable.ic_down, C.RED, (if (totals.expense > 0) "−" else "") + Fmt.money(totals.expense), "Витрати за $mn"), lp(0, WRAP, 1f, l = dp(8)))

            // Графік
            val ch = col.add(card(), lp(b = dp(12)))
            val chh = ch.add(hbox())
            chh.add(cardTitle("Аналітика"), lp(0, WRAP, 1f))
            chh.add(Segmented(this, listOf("6 міс.", "Рік"), small = true) { mode = it; refresh() }.apply { select(mode) })
            val n = if (mode == 0) 6 else 12
            val from = now - n + 1
            val series = db.monthly(from, n, scope)
            ch.add(LineChart(this).apply {
                set(List(n) { Dates.SHORT[(from + it) % 12] }, series.inc, series.exp)
            }, lp(MATCH, dp(170), t = dp(12)))
            val lg = ch.add(hbox(), lp(t = dp(8)))
            lg.add(dot(C.GREEN), lp(dp(8), dp(8)))
            lg.add(text("Доходи: " + Fmt.money(series.inc.sum(), false), 12f, C.TEXT2), lp(WRAP, WRAP, l = dp(6), r = dp(16)))
            lg.add(dot(C.RED), lp(dp(8), dp(8)))
            lg.add(text("Витрати: " + Fmt.money(series.exp.sum(), false), 12f, C.TEXT2), lp(WRAP, WRAP, l = dp(6)))

            // Розподіл Особисті vs Бізнес
            val pe = db.totals(ms, me, Scope.PERSONAL).expense
            val be = db.totals(ms, me, Scope.BUSINESS).expense
            val sp = col.add(card(), lp(b = dp(12)))
            sp.add(cardTitle("Розподіл: Особисті vs Бізнес"))
            sp.add(text("Витрати за $mn", 12f, C.TEXT2), lp(t = dp(2)))
            if (pe + be == 0L) {
                sp.add(emptyText("Цього місяця витрат ще немає"))
            } else {
                val bar = sp.add(hbox(), lp(MATCH, dp(8), t = dp(14)))
                if (pe > 0) bar.add(View(this).apply { background = rounded(C.GREEN, dpf(4)) }, lp(0, MATCH, pe.toFloat()))
                if (pe > 0 && be > 0) bar.add(View(this), lp(dp(3), MATCH))
                if (be > 0) bar.add(View(this).apply { background = rounded(C.BLUE, dpf(4)) }, lp(0, MATCH, be.toFloat()))
                val pp = Math.round(pe * 100.0 / (pe + be)).toInt()
                val lr = sp.add(hbox(), lp(t = dp(8)))
                lr.add(text("$pp% Особисті", 12f, C.GREEN, 1), lp(0, WRAP, 1f))
                lr.add(text("${100 - pp}% Бізнес", 12f, C.BLUE, 1))
                val ar = sp.add(hbox(), lp(t = dp(2)))
                ar.add(text(Fmt.money(pe), 12f, C.TEXT2), lp(0, WRAP, 1f))
                ar.add(text(Fmt.money(be), 12f, C.TEXT2))
            }

            // Рахунки
            val ac = col.add(card(), lp(b = dp(12)))
            val ach = ac.add(hbox())
            ach.add(cardTitle("Рахунки"), lp(0, WRAP, 1f))
            ach.add(text("Керувати", 13f, C.BLUE, 1).apply { setOnClickListener { show(3) } })
            for (acc in accounts) {
                val r = ac.add(hbox(), lp(t = dp(10)))
                r.add(text(acc.name, 14f, C.TEXT).single(), lp(0, WRAP, 1f, r = dp(12)))
                r.add(text(Fmt.money(acc.balance), 14f, if (acc.balance < 0) C.RED else C.TEXT, 1))
            }

            // Помісячний розбір по категоріях
            val bd = col.add(card(), lp(b = dp(12)))
            bd.add(cardTitle("Помісячний розбір"))
            val nav = bd.add(hbox { gravity = Gravity.CENTER }, lp(t = dp(8)))
            nav.add(arrowBtn(R.drawable.ic_left, true) { month--; refresh() }, lp(dp(32), dp(32)))
            nav.add(text(Dates.monthTitle(month), 14f, C.TEXT, 1).apply {
                gravity = Gravity.CENTER
                minWidth = dp(150)
                setPadding(dp(8), 0, dp(8), 0)
            }.single(), lp(WRAP, WRAP))
            nav.add(arrowBtn(R.drawable.ic_right, month < now) { month++; refresh() }, lp(dp(32), dp(32)))
            val bs = Dates.start(month)
            val bEnd = Dates.start(month + 1)
            val ex = db.byCategory(bs, bEnd, scope, Type.EXPENSE)
            val inc = db.byCategory(bs, bEnd, scope, Type.INCOME)
            if (ex.isEmpty() && inc.isEmpty()) bd.add(emptyText("Немає операцій за цей місяць"))
            catSection(bd, "Витрати", ex, C.RED)
            catSection(bd, "Доходи", inc, C.GREEN)

            // Останні операції
            val rc = col.add(card(12))
            val rch = rc.add(hbox(), lp(b = dp(4)))
            rch.add(cardTitle("Останні операції"), lp(0, WRAP, 1f, l = dp(4)))
            rch.add(text("Усі", 13f, C.BLUE, 1).apply { setOnClickListener { show(1) } }, lp(WRAP, WRAP, r = dp(4)))
            val rows = db.txRows(0, Long.MAX_VALUE, null, 5)
            if (rows.isEmpty()) rc.add(emptyText("Натисніть «+», щоб додати першу операцію"))
            for (row in rows) rc.add(txRow(row, { deleteTx(row) }) { openAdd(row.tx.id) })
        }
    }

    private fun Context.stat(res: Int, color: Int, value: String, label: String): LinearLayout = hbox {
        add(iconView(res, color, dp(7)).apply { background = rounded(withAlpha(color, 0x1F), dpf(8)) }, lp(dp(32), dp(32)))
        val v = add(vbox(), lp(0, WRAP, 1f, l = dp(8)))
        v.add(fit(value, 14f, color, 2))
        v.add(text(label, 11f, C.TEXT2).single())
    }

    private fun Context.catSection(box: LinearLayout, label: String, list: List<CatSum>, color: Int) {
        if (list.isEmpty()) return
        val h = box.add(hbox(), lp(t = dp(14)))
        h.add(text(label, 13f, C.TEXT2, 1), lp(0, WRAP, 1f))
        h.add(text(Fmt.money(list.sumOf { it.sum }), 13f, color, 1))
        val max = list.maxOf { it.sum }.coerceAtLeast(1L)
        for (cs in list) {
            val r = box.add(hbox(), lp(t = dp(10)))
            r.add(catBadge(cs.cat.name, cs.cat.color))
            val v = r.add(vbox(), lp(0, WRAP, 1f, l = dp(12)))
            val top = v.add(hbox())
            top.add(text(cs.cat.name, 14f, C.TEXT, 1).single(), lp(0, WRAP, 1f, r = dp(12)))
            top.add(text(Fmt.money(cs.sum), 14f, C.TEXT, 1))
            v.add(progress(cs.sum.toFloat() / max, cs.cat.color), lp(MATCH, dp(6), t = dp(6)))
        }
    }

    private fun greeting(): String = when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
        in 5..11 -> "Доброго ранку!"
        in 12..17 -> "Добрий день!"
        in 18..22 -> "Добрий вечір!"
        else -> "Доброї ночі!"
    }
}

// ======================= Аналітика =======================

class AnalyticsScreen(a: MainActivity) : Screen(a) {
    private var scope: Int? = null
    private var mode = Dates.MONTH
    /** Будь-яка мить усередині вибраного періоду; спільна для всіх режимів, тож День ↔ Тиждень ↔ Місяць не губить місце. */
    private var anchor = System.currentTimeMillis()
    /** Звідки відкрили день (тиждень, місяць чи рік) — туди повертає «Назад». */
    private var from: Int? = null
    private var catType = Type.EXPENSE
    private var catYear = false

    override fun build() {
        val today = System.currentTimeMillis()
        if (anchor > today) anchor = today
        with(act) {
            val db = Db.get(this)
            col.add(heading("Аналітика"), lp(t = dp(8), b = dp(16)))
            col.add(
                Segmented(this, listOf("День", "Тиждень", "Місяць", "Рік")) { mode = it; from = null; refresh() }.apply { select(mode) },
                lp(b = dp(8)),
            )
            col.add(
                Segmented(this, listOf("Усі", "Особисті", "Бізнес")) {
                    scope = if (it == 0) null else it - 1; refresh()
                }.apply { select((scope ?: -1) + 1) },
                lp(b = dp(12)),
            )

            val start = Dates.startOf(mode, anchor)
            val next = Dates.shift(mode, start, 1)
            val nav = col.add(hbox { gravity = Gravity.CENTER_VERTICAL }, lp(b = dp(12)))
            nav.add(arrowBtn(R.drawable.ic_left, true) { go(Dates.shift(mode, start, -1)) }.apply { contentDescription = "Попередній період" }, lp(dp(40), dp(40)))
            // Натискання на назву періоду — календар, щоб перейти до потрібної дати одразу
            val title = nav.add(hbox {
                gravity = Gravity.CENTER
                minimumHeight = dp(40)
                if (mode != Dates.YEAR) {
                    background = ripple(null, dpf(10))
                    setOnClickListener { pickDate() }
                    add(iconView(R.drawable.ic_calendar, C.TEXT2), lp(dp(18), dp(18), r = dp(8)))
                }
            }, lp(0, WRAP, 1f))
            title.add(fit(Dates.periodTitle(mode, start), 17f, C.TEXT, 2), lp(WRAP, WRAP))
            nav.add(arrowBtn(R.drawable.ic_right, next <= today) { go(next) }.apply { contentDescription = "Наступний період" }, lp(dp(40), dp(40)))

            if (mode == Dates.YEAR) buildYear(db) else buildPeriod(db, start, next, today)
        }
    }

    /** Перейти до періоду, що починається в [ts]; якщо це поточний період — стати на сьогодні. */
    private fun go(ts: Long) {
        val now = System.currentTimeMillis()
        anchor = if (Dates.startOf(mode, now) == Dates.startOf(mode, ts)) now else ts
        refresh()
    }

    override fun back(): Boolean {
        mode = from ?: return false
        from = null
        refresh()
        view.scrollTo(0, 0)
        return true
    }

    private fun openDay(ts: Long) {
        from = mode
        mode = Dates.DAY
        anchor = ts
        refresh()
        view.scrollTo(0, 0)
    }

    private fun pickDate() {
        val c = Calendar.getInstance().apply { timeInMillis = anchor }
        DatePickerDialog(act, { _, y, m, d ->
            c.set(y, m, d)
            go(c.timeInMillis)
        }, c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH)).apply {
            datePicker.maxDate = System.currentTimeMillis()
        }.show()
    }

    // ---------- День / Тиждень / Місяць ----------

    private fun buildPeriod(db: Db, start: Long, end: Long, today: Long) = with(act) {
        val rows = db.txRows(start, end, scope)
        val t = db.totals(start, end, scope)
        val sumCard = summaryCard(t.income, t.expense)
        if (rows.isNotEmpty()) {
            var info = "${rows.size} ${Fmt.plural(rows.size, "операція", "операції", "операцій")}"
            if (mode != Dates.DAY && t.expense > 0) {
                // Ділимо на дні, що вже минули (разом із сьогоднішнім), а не на весь період
                var days = 0
                var d = start
                while (d < end && d <= today) { days++; d = Dates.shift(Dates.DAY, d, 1) }
                info += " · ≈ ${Fmt.money(t.expense / days.coerceAtLeast(1), false)} витрат на день"
            }
            sumCard.add(text(info, 12f, C.TEXT2), lp(t = dp(12)))
        }

        if (mode != Dates.DAY && rows.isNotEmpty()) {
            val b = ArrayList<Long>()
            var d = start
            while (d < end) { b += d; d = Dates.shift(Dates.DAY, d, 1) }
            b += end
            val s = db.series(b.toLongArray(), scope)
            val n = b.size - 1
            val bc = col.add(card(), lp(b = dp(12)))
            bc.add(cardTitle("По днях"))
            bc.add(text("Натисніть на день, щоб відкрити його", 12f, C.HINT), lp(t = dp(2)))
            bc.add(BarChart(this).apply {
                val labels = List(n) { if (mode == Dates.WEEK) Dates.WEEKDAYS_SHORT[it] else "${it + 1}" }
                set(labels, s.inc, s.exp, b.indexOf(Dates.startOf(Dates.DAY, today)))
                onSelect = { if (b[it] <= today) openDay(b[it]) }
            }, lp(MATCH, dp(160), t = dp(12)))
        }

        // За день операцій небагато — вони важливіші за діаграму
        if (mode == Dates.DAY) operationsCard("Операції", rows, byDay = false)
        if (rows.isNotEmpty()) categoryCard(db, start, end, null)
        if (mode != Dates.DAY) operationsCard("Операції", rows, byDay = true)
    }

    // ---------- Рік ----------

    private fun buildYear(db: Db) = with(act) {
        val now = Dates.nowMonth()
        val m0 = Dates.monthOf(anchor)
        val first = m0 / 12 * 12
        val sel = m0 % 12
        val last = if (first == now / 12 * 12) now % 12 else 11
        fun select(m: Int) {
            anchor = if (first + m == now) System.currentTimeMillis() else Dates.start(first + m)
            refresh()
        }
        val s = db.monthly(first, 12, scope)
        summaryCard(s.inc.sum(), s.exp.sum())

        val bc = col.add(card(), lp(b = dp(12)))
        bc.add(cardTitle("Доходи та витрати"))
        bc.add(BarChart(this).apply {
            set(Dates.SHORT.toList(), s.inc, s.exp, sel)
            onSelect = { if (it <= last) select(it) }
        }, lp(MATCH, dp(160), t = dp(12)))

        if (catYear) categoryCard(db, Dates.start(first), Dates.start(first + 12), "За ${first / 12} рік")
        else categoryCard(db, Dates.start(m0), Dates.start(m0 + 1), Dates.monthTitle(m0))

        val tb = col.add(card(10), lp(b = dp(12)))
        tb.add(cardTitle("Помісячний розбір"), lp(l = dp(6), b = dp(6)))
        // Колонки за шириною вмісту; якщо не вміщаються — таблиця гортається вбік, суми не обрізаються
        val table = TableLayout(this).apply { isStretchAllColumns = true }
        tb.add(HorizontalScrollView(this).apply {
            isFillViewport = true
            isHorizontalScrollBarEnabled = false
            isHorizontalFadingEdgeEnabled = true // край тьмяніє — видно, що таблиця гортається
            setFadingEdgeLength(dp(24))
            addView(table)
        })
        table.addView(tableRow("Місяць", "Доходи", "Витрати", "Різниця", header = true))
        for (m in 0..last) {
            val net = s.inc[m] - s.exp[m]
            val row = tableRow(Dates.MONTHS[m], Fmt.money(s.inc[m]), Fmt.money(s.exp[m]), Fmt.money(net, sign = true), net = net)
            row.background = if (m == sel) rounded(C.SEG, dpf(8)) else ripple(null, dpf(8))
            row.setOnClickListener { select(m) }
            table.addView(row)
        }

        operationsCard("Операції · ${Dates.monthTitle(m0)}", db.txRows(Dates.start(m0), Dates.start(m0 + 1), scope), byDay = true)
    }

    // ---------- Спільні картки ----------

    private fun summaryCard(inc: Long, exp: Long): LinearLayout = with(act) {
        val c = col.add(card(), lp(b = dp(12)))
        val r = c.add(hbox())
        r.add(summaryCol("Доходи", Fmt.money(inc), C.GREEN), lp(0, WRAP, 1f, r = dp(10)))
        r.add(summaryCol("Витрати", Fmt.money(exp), C.RED), lp(0, WRAP, 1f, r = dp(10)))
        r.add(summaryCol("Різниця", Fmt.money(inc - exp, sign = true), if (inc - exp < 0) C.RED else C.TEXT), lp(0, WRAP, 1f))
        c
    }

    /** Кругова діаграма й легенда. [yearLabel] — лише в режимі «Рік»: підпис і перемикач Місяць/Рік. */
    private fun categoryCard(db: Db, from: Long, to: Long, yearLabel: String?) = with(act) {
        val cc = col.add(card(), lp(b = dp(12)))
        cc.add(cardTitle("По категоріях"))
        cc.add(Segmented(this, listOf("Витрати", "Доходи"), small = true) {
            catType = if (it == 0) Type.EXPENSE else Type.INCOME; refresh()
        }.apply { select(if (catType == Type.EXPENSE) 0 else 1) }, lp(t = dp(12)))
        if (yearLabel != null) {
            val cp = cc.add(hbox(), lp(t = dp(8)))
            cp.add(text(yearLabel, 13f, C.TEXT2), lp(0, WRAP, 1f, r = dp(8)))
            cp.add(Segmented(this, listOf("Місяць", "Рік"), small = true) { catYear = it == 1; refresh() }
                .apply { select(if (catYear) 1 else 0) })
        }
        val cats = db.byCategory(from, to, scope, catType)
        if (cats.isEmpty()) {
            cc.add(emptyText(if (catType == Type.EXPENSE) "Витрат за цей період немає" else "Доходів за цей період немає"))
            return@with
        }
        val sum = cats.sumOf { it.sum }
        // Частки менше 3% на діаграмі зливаються в сірий сектор «Інше» — інакше це невидимі смужки
        val small = cats.filter { it.sum * 100 < sum * 3 }
        val merge = small.size >= 2
        val big = if (merge) cats - small.toSet() else cats
        cc.add(PieChart(this).apply {
            set(big.map { PieChart.Item(it.sum, it.cat.color) } +
                (if (merge) listOf(PieChart.Item(small.sumOf { it.sum }, OTHER)) else emptyList()))
        }, lp(t = dp(16), b = dp(8)))
        // Легенда: колір на діаграмі · категорія · сума · частка
        for (cs in cats) {
            val r = cc.add(hbox(), lp(t = dp(10)))
            r.add(dot(if (merge && cs in small) OTHER else cs.cat.color), lp(dp(10), dp(10)))
            r.add(text(cs.cat.name, 14f, C.TEXT).single(), lp(0, WRAP, 1f, l = dp(10), r = dp(8)))
            r.add(text(Fmt.money(cs.sum), 14f, C.TEXT, 1))
            r.add(text(pct(cs.sum, sum), 13f, C.TEXT2).apply { gravity = Gravity.END; minWidth = dp(40) }.single(), lp(WRAP, WRAP, l = dp(8)))
        }
        if (merge) cc.add(text("Сірим на діаграмі — «Інше»: категорії з часткою менше 3%", 12f, C.HINT), lp(t = dp(8)))
        cc.add(View(this).apply { setBackgroundColor(C.STROKE) }, lp(MATCH, dp(1), t = dp(12)))
        val tr = cc.add(hbox(), lp(t = dp(10)))
        tr.add(text("Разом", 14f, C.TEXT, 2), lp(0, WRAP, 1f))
        tr.add(text(Fmt.money(sum), 14f, C.TEXT, 2), lp(WRAP, WRAP, r = dp(48)))
    }

    /** Список операцій; [byDay] — із заголовком і підсумком кожного дня (натискання відкриває день). */
    private fun operationsCard(title: String, rows: List<TxRow>, byDay: Boolean) = with(act) {
        val c = col.add(card(12), lp(b = dp(12)))
        c.add(cardTitle(title), lp(l = dp(4)))
        if (rows.isEmpty()) {
            c.add(emptyText("Немає операцій"))
            return@with
        }
        c.add(text("Натисніть, щоб змінити; утримуйте, щоб видалити", 12f, C.HINT), lp(l = dp(4), t = dp(2), b = dp(4)))
        // Підсумок дня рахуємо за всіма його операціями, навіть якщо частина ще за кнопкою «Показати ще»
        val nets = if (byDay) LinkedHashMap<Long, Long>().also { m ->
            for (r in rows) {
                val k = Dates.startOf(Dates.DAY, r.tx.ts)
                m[k] = (m[k] ?: 0L) + if (r.tx.type == Type.INCOME) r.tx.amount else -r.tx.amount
            }
        } else null
        showRows(c, rows, 0, nets)
    }

    /** Додає до 50 операцій, далі — кнопка «Показати ще», що дописує наступні 50 на місці. */
    private fun MainActivity.showRows(box: LinearLayout, rows: List<TxRow>, from: Int, nets: Map<Long, Long>?) {
        val to = minOf(rows.size, from + PAGE)
        var prev = if (from > 0) Dates.startOf(Dates.DAY, rows[from - 1].tx.ts) else Long.MIN_VALUE
        for (i in from until to) {
            val row = rows[i]
            if (nets != null) {
                val day = Dates.startOf(Dates.DAY, row.tx.ts)
                if (day != prev) box.add(dayHeader(day, nets[day] ?: 0L), lp(t = dp(if (i == 0) 4 else 10)))
                prev = day
            }
            box.add(txRow(row, { deleteTx(row) }) { openAdd(row.tx.id) })
        }
        if (to < rows.size) {
            val left = rows.size - to
            box.add(outlineButton("Показати ще ${minOf(PAGE, left)} · залишилось $left") {}.apply {
                setOnClickListener {
                    box.removeView(this)
                    showRows(box, rows, to, nets)
                }
            }, lp(t = dp(8), l = dp(4), r = dp(4), b = dp(4)))
        }
    }

    private fun Context.dayHeader(day: Long, net: Long): LinearLayout = hbox {
        gravity = Gravity.CENTER_VERTICAL
        background = ripple(rounded(C.BG, dpf(8)), dpf(8))
        setPadding(dp(10), dp(7), dp(10), dp(7))
        add(text(Dates.dayTitle(day), 13f, C.TEXT2, 1).single(), lp(0, WRAP, 1f, r = dp(8)))
        add(text(Fmt.money(net, sign = true), 13f, if (net < 0) C.RED else if (net > 0) C.GREEN else C.TEXT2, 1))
        setOnClickListener { openDay(day) }
    }

    private fun Context.summaryCol(label: String, value: String, color: Int) = vbox {
        add(text(label, 12f, C.TEXT2).single())
        add(fit(value, 15f, color, 2), lp(t = dp(4)))
    }

    private fun Context.tableRow(m: String, a: String, b: String, c: String, header: Boolean = false, net: Long = 0): TableRow =
        TableRow(this).apply {
            // Відступи — у клітинках, не в рядку: TableLayout рахує ширину колонок без padding рядка
            fun cell(s: String, color: Int, right: Boolean, last: Boolean = false) {
                addView(text(s, 12f, if (header) C.TEXT2 else color, if (header) 1 else 0).apply {
                    maxLines = 1
                    gravity = if (right) Gravity.END else Gravity.START
                    setPadding(if (right) dp(12) else dp(6), dp(9), if (last) dp(6) else 0, dp(9))
                }, TableRow.LayoutParams(WRAP, WRAP))
            }
            cell(m, C.TEXT, false)
            cell(a, C.GREEN, true)
            cell(b, C.RED, true)
            cell(c, if (net < 0) C.RED else C.TEXT, true, last = true)
        }

    private fun pct(v: Long, total: Long): String {
        if (total <= 0) return ""
        val p = v * 100.0 / total
        return if (p > 0 && p < 1) "<1%" else "${Math.round(p)}%"
    }

    private companion object {
        const val PAGE = 50
        val OTHER = 0xFFC4C9D2.toInt()
    }
}

// ======================= Категорії =======================

class CategoriesScreen(a: MainActivity) : Screen(a) {
    override fun build() {
        with(act) {
            val db = Db.get(this)
            col.add(heading("Категорії"), lp(t = dp(8), b = dp(8)))
            col.add(
                text("Кожна категорія показується лише там, де вона потрібна: у доходах чи витратах, в особистому обліку чи в бізнесі. Натисніть на категорію, щоб змінити це.", 13f, C.TEXT2),
                lp(b = dp(16)),
            )
            val c = col.add(card(8), lp(b = dp(12)))
            for (cat in db.categories()) {
                val r = c.add(hbox {
                    setPadding(dp(8), dp(8), dp(8), dp(8))
                    background = ripple(null, dpf(10))
                })
                r.setOnClickListener { editCategoryDialog(cat) { refresh() } }
                r.add(catBadge(cat.name, cat.color))
                val v = r.add(vbox(), lp(0, WRAP, 1f, l = dp(12)))
                v.add(text(cat.name, 15f, C.TEXT, 1).twoLines())
                val k = when (cat.kind) { Type.INCOME -> "Доходи"; Type.EXPENSE -> "Витрати"; else -> "Доходи й витрати" }
                val s = when (cat.scope) { Scope.PERSONAL -> "Особисті"; Scope.BUSINESS -> "Бізнес"; else -> "Особисті й бізнес" }
                val def = if (cat.sys != null) " · за замовчуванням" else ""
                v.add(text("$k · $s$def", 12f, C.TEXT2).single())
                r.add(chevron(), lp(dp(20), dp(20)))
            }
            col.add(outlineButton("+ Додати категорію") { editCategoryDialog(null) { refresh() } })
        }
    }
}

// ======================= Налаштування =======================

class SettingsScreen(a: MainActivity) : Screen(a) {
    override fun build() {
        with(act) {
            val db = Db.get(this)
            col.add(heading("Налаштування"), lp(t = dp(8), b = dp(16)))

            col.add(sectionLabel("Рахунки"), lp(l = dp(4), b = dp(8)))
            val c = col.add(card(8), lp(b = dp(12)))
            for (acc in db.accounts()) {
                val r = c.add(hbox {
                    setPadding(dp(8), dp(10), dp(8), dp(10))
                    background = ripple(null, dpf(10))
                })
                r.setOnClickListener { editAccountDialog(acc) { refresh() } }
                r.add(iconView(R.drawable.ic_wallet, C.TEXT2, dp(8)).apply { background = rounded(C.SEG, dpf(10)) }, lp(dp(36), dp(36)))
                val v = r.add(vbox(), lp(0, WRAP, 1f, l = dp(12), r = dp(8)))
                v.add(text(acc.name, 15f, C.TEXT, 1).twoLines())
                if (acc.sys == Db.ACC_CARD) v.add(text("За замовчуванням", 12f, C.TEXT2))
                r.add(text(Fmt.money(acc.balance), 14f, if (acc.balance < 0) C.RED else C.TEXT, 1), lp(WRAP, WRAP, r = dp(4)))
                r.add(chevron(), lp(dp(20), dp(20)))
            }
            col.add(outlineButton("+ Додати рахунок") { editAccountDialog(null) { refresh() } }, lp(b = dp(24)))

            col.add(sectionLabel("Швидкий доступ"), lp(l = dp(4), b = dp(8)))
            val q = col.add(card(), lp(b = dp(24)))
            q.add(text("Плитка «Зробити транзакцію» у шторці дозволяє записати дохід чи витрату з будь-якого екрана, не відкриваючи застосунок.", 14f, C.TEXT))
            if (Build.VERSION.SDK_INT >= 33) {
                q.add(primaryButton("Додати плитку в шторку") { requestTile() }, lp(t = dp(14)))
            }
            q.add(
                text("Вручну: опустіть шторку повністю → ✎ «Редагувати» → перетягніть плитку «Зробити транзакцію» нагору.\nТакож можна утримувати іконку застосунку → «Додати транзакцію».", 12f, C.TEXT2),
                lp(t = dp(12)),
            )

            col.add(sectionLabel("Дані"), lp(l = dp(4), b = dp(8)))
            val d = col.add(card(), lp(b = dp(24)))
            d.add(text("Вивантажте всі операції у файл CSV — відкривається в Excel чи Google Таблицях.", 14f, C.TEXT))
            d.add(outlineButton("Експорт у CSV") { exportCsv() }, lp(t = dp(14)))

            col.add(text("Облік · версія ${versionName()}", 12f, C.HINT).apply { gravity = Gravity.CENTER })
        }
    }
}
