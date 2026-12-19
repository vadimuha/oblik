package app.oblik

import android.animation.ObjectAnimator
import android.app.Activity
import android.app.DatePickerDialog
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.text.InputType
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.RelativeSizeSpan
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.KeyEvent
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.window.OnBackInvokedDispatcher
import app.oblik.data.Calc
import app.oblik.data.Dates
import app.oblik.data.Db
import app.oblik.data.Fmt
import app.oblik.data.Scope
import app.oblik.data.Tx
import app.oblik.data.Type
import app.oblik.ui.C
import app.oblik.ui.MATCH
import app.oblik.ui.Segmented
import app.oblik.ui.WRAP
import app.oblik.ui.add
import app.oblik.ui.bars
import app.oblik.ui.confirm
import app.oblik.ui.dialog
import app.oblik.ui.dp
import app.oblik.ui.dpf
import app.oblik.ui.edgeToEdge
import app.oblik.ui.editCategoryDialog
import app.oblik.ui.fit
import app.oblik.ui.hbox
import app.oblik.ui.iconView
import app.oblik.ui.lp
import app.oblik.ui.primaryButton
import app.oblik.ui.ripple
import app.oblik.ui.rippleBorderless
import app.oblik.ui.rounded
import app.oblik.ui.single
import app.oblik.ui.text
import app.oblik.ui.twoLines
import app.oblik.ui.toast
import app.oblik.ui.vbox
import app.oblik.ui.withAlpha
import java.util.Calendar

/**
 * Нижня шторка «Додати транзакцію». Відкривається з плитки в шторці Android,
 * ярлика на іконці або кнопки «+» у застосунку.
 */
class AddTransactionActivity : Activity() {
    companion object {
        const val EXTRA_ID = "id"
    }

    private lateinit var db: Db
    private var editId = 0L
    private var type = Type.INCOME
    private var scope = Scope.PERSONAL
    private var ts = System.currentTimeMillis()
    private var accId = 0L
    private var accName = ""
    private var catId = 0L
    private var catName = ""
    private var catPicked = false
    private var closing = false

    private lateinit var root: FrameLayout
    private lateinit var scrim: View
    private lateinit var sheet: ScrollView
    private lateinit var inner: LinearLayout
    private lateinit var incBtn: TypeBtn
    private lateinit var expBtn: TypeBtn
    private val calc = Calc()
    private lateinit var amount: TextView
    private lateinit var amountRow: View
    private lateinit var preview: TextView
    private lateinit var keypad: LinearLayout
    private lateinit var catVal: TextView
    private lateinit var dateLbl: TextView
    private lateinit var dateVal: TextView
    private lateinit var accVal: TextView
    private lateinit var balHint: TextView
    private lateinit var note: EditText

    private class TypeBtn(val box: LinearLayout, val icon: ImageView, val label: TextView)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        db = Db.get(this)
        editId = intent.getLongExtra(EXTRA_ID, 0L)
        val row = if (editId > 0) db.txRow(editId) else null
        if (row != null) {
            val t = row.tx
            type = t.type; scope = t.scope; ts = t.ts
            accId = t.accountId; accName = row.accountName
            catId = t.categoryId; catName = row.categoryName
            catPicked = true
        } else {
            editId = 0
            db.defaultAccount()?.let { accId = it.id; accName = it.name }
            ensureCategory()
        }

        buildUi()
        setContentView(root)
        edgeToEdge()
        if (row != null) {
            calc.set(Fmt.plain(row.tx.amount))
            note.setText(row.tx.note)
        }
        updateAll()
        renderAmount()
        animateIn()

        if (Build.VERSION.SDK_INT >= 33) {
            onBackInvokedDispatcher.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT) { close() }
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() = close()

    /** Категорія має пасувати до типу й обліку; якщо ні (або її не обирали вручну) — ставимо за замовчуванням. */
    private fun ensureCategory() {
        if (catPicked && db.categoriesFor(type, scope).any { it.id == catId }) return
        val d = db.defaultCategory(type, scope)
        catId = d?.id ?: 0L
        catName = d?.name ?: ""
        catPicked = false
    }

    // ---------------- UI ----------------

    private fun buildUi() {
        root = FrameLayout(this)
        scrim = root.add(View(this).apply {
            setBackgroundColor(0x80000000.toInt())
            alpha = 0f
            setOnClickListener { close() }
        }, FrameLayout.LayoutParams(MATCH, MATCH))

        inner = vbox()
        sheet = root.add(ScrollView(this).apply {
            isVerticalScrollBarEnabled = false
            val r = dpf(24)
            background = GradientDrawable().apply {
                setColor(Color.WHITE)
                cornerRadii = floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f)
            }
            isClickable = true
            addView(inner)
        }, FrameLayout.LayoutParams(MATCH, WRAP, Gravity.BOTTOM))

        root.setOnApplyWindowInsetsListener { _, insets ->
            val b = insets.bars(ime = true)
            root.setPadding(b.l, b.t + dp(24), b.r, 0)
            inner.setPadding(dp(20), dp(10), dp(20), dp(20) + b.b)
            insets
        }

        // Ручка
        inner.add(View(this).apply { background = rounded(0xFFD5D8DE.toInt(), dpf(2)) },
            lp(dp(36), dp(4), b = dp(14)).apply { gravity = Gravity.CENTER_HORIZONTAL })

        // Заголовок
        val header = inner.add(hbox())
        header.add(text(if (editId > 0) "Редагувати транзакцію" else "Додати транзакцію", 19f, C.TEXT, 2), lp(0, WRAP, 1f))
        header.add(iconView(R.drawable.ic_close, C.TEXT2, dp(4)).apply {
            background = rippleBorderless()
            contentDescription = "Закрити"
            setOnClickListener { close() }
        }, lp(dp(32), dp(32)))

        // Дохід / Витрати
        val types = inner.add(hbox(), lp(t = dp(16)))
        incBtn = typeBtn("Дохід", R.drawable.ic_up) { setType(Type.INCOME) }
        expBtn = typeBtn("Витрати", R.drawable.ic_down) { setType(Type.EXPENSE) }
        types.add(incBtn.box, lp(0, dp(48), 1f))
        types.add(expBtn.box, lp(0, dp(48), 1f, l = dp(12)))

        // Особисті / Бізнес
        inner.add(
            Segmented(this, listOf("Особисті", "Бізнес"), listOf(R.drawable.ic_person, R.drawable.ic_work)) { scope = it; ensureCategory(); updateAll() }
                .apply { select(scope) },
            lp(t = dp(12)),
        )

        // Сума
        // Сума: показ виразу калькулятора (без системної клавіатури)
        amountRow = inner.add(hbox {
            gravity = Gravity.CENTER
            setOnClickListener { focusAmount() }
        }, lp(t = dp(14)))
        val ar = amountRow as LinearLayout
        ar.add(text("₴", 34f, C.TEXT, 2))
        amount = ar.add(fit("", 40f, C.TEXT, 2, minRatio = 0.4f).apply { setPadding(dp(6), 0, 0, 0) }, lp(WRAP, WRAP))
        // «Введіть суму» / «= ₴1 250» (тап — порахувати)
        preview = inner.add(text("", 13f, C.TEXT2).apply {
            gravity = Gravity.CENTER
            setPadding(dp(12), dp(3), dp(12), dp(3))
            setOnClickListener { equals() }
        }, lp(WRAP, WRAP).apply { gravity = Gravity.CENTER_HORIZONTAL })
        balHint = inner.add(text("", 13f, C.TEXT).apply { gravity = Gravity.CENTER }, lp(t = dp(2)))

        // Категорія
        val (catBox, _, cv) = field("Категорія:", 0, true) { pickCategory() }
        catVal = cv
        inner.add(catBox, lp(t = dp(18)))

        // Дата + рахунок
        val row = inner.add(hbox(), lp(t = dp(12)))
        val (dateBox, dl, dv) = field("", R.drawable.ic_calendar, false) { pickDate() }
        dateLbl = dl; dateVal = dv
        row.add(dateBox, lp(0, WRAP, 1f))
        val (accBox, _, av) = field("Рахунок:", 0, false) { pickAccount() }
        accVal = av
        row.add(accBox, lp(0, WRAP, 1f, l = dp(12)))

        // Коментар
        note = inner.add(EditText(this).apply {
            hint = "Коментар / опис…"
            setHintTextColor(C.HINT)
            setTextColor(C.TEXT)
            textSize = 15f
            setSingleLine(true)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            imeOptions = EditorInfo.IME_ACTION_DONE
            setOnEditorActionListener { _, id, e -> onDone(id, e) }
            background = rounded(Color.WHITE, dpf(12), C.STROKE, dp(1))
            setPadding(dp(14), dp(14), dp(14), dp(14))
            // Коли пишемо коментар, відкривається системна клавіатура — калькулятор ховаємо
            setOnFocusChangeListener { _, has -> keypad.visibility = if (has) View.GONE else View.VISIBLE }
        }, lp(t = dp(12)))

        keypad = inner.add(buildKeypad(), lp(t = dp(12)))

        inner.add(primaryButton(if (editId > 0) "Зберегти зміни" else "Зберегти транзакцію") { save() }, lp(t = dp(12)))

        if (editId > 0) {
            inner.add(text("Видалити транзакцію", 15f, C.RED, 1).apply {
                gravity = Gravity.CENTER
                minHeight = dp(48)
                background = ripple(null, dpf(12))
                setOnClickListener { delete() }
            }, lp(t = dp(6)))
        }
    }

    /** «Готово» на екранній клавіатурі або Enter на фізичній — зберегти. */
    private fun onDone(id: Int, e: KeyEvent?): Boolean {
        val enter = e != null && e.keyCode == KeyEvent.KEYCODE_ENTER
        if (id == EditorInfo.IME_ACTION_DONE || (enter && e.action == KeyEvent.ACTION_UP)) save()
        return id == EditorInfo.IME_ACTION_DONE || enter
    }

    // ---------------- Калькулятор ----------------

    /**
     * Ліворуч сітка 4×4 (цифри, кома, 00, дії), праворуч колонка: ⌫, % і високе «=».
     *   7  8  9  ÷ | ⌫
     *   4  5  6  × | %
     *   1  2  3  − | =
     *   ,  0  00 + | =
     */
    private fun buildKeypad(): LinearLayout {
        val keys = listOf(
            listOf("7", "8", "9", "÷"),
            listOf("4", "5", "6", "×"),
            listOf("1", "2", "3", "−"),
            listOf(",", "0", "00", "+"),
        )
        val pad = hbox { gravity = Gravity.TOP }
        val grid = pad.add(vbox(), lp(0, WRAP, 4f))
        for ((ri, rowKeys) in keys.withIndex()) {
            val r = grid.add(hbox(), lp(t = if (ri == 0) 0 else dp(6)))
            for ((ci, k) in rowKeys.withIndex()) {
                val op = Calc.isOp(k[0])
                r.add(key(k, if (op) 0xFFE6E9EE.toInt() else 0xFFF3F4F7.toInt()), lp(0, dp(50), 1f, l = if (ci == 0) 0 else dp(6)))
            }
        }
        val side = pad.add(vbox(), lp(0, MATCH, 1f, l = dp(6)))
        side.add(key("⌫", 0xFFE6E9EE.toInt()), lp(MATCH, dp(50)))
        side.add(key("%", 0xFFE6E9EE.toInt()), lp(MATCH, dp(50), t = dp(6)))
        side.add(key("=", withAlpha(C.BLUE, 0x24)), lp(MATCH, 0, 1f, t = dp(6)))
        return pad
    }

    private fun key(k: String, bg: Int): View {
        val v: View = if (k == "⌫") {
            iconView(R.drawable.ic_backspace, C.TEXT, dp(14)).apply {
                contentDescription = "Стерти"
                setOnLongClickListener { tap(this); calc.clear(); renderAmount(); true }
            }
        } else {
            val op = Calc.isOp(k[0]) || k == "=" || k == "%"
            text(k, if (op) 24f else 22f, if (k == "=") C.BLUE else C.TEXT, if (k == "=") 2 else if (op) 0 else 1).apply {
                gravity = Gravity.CENTER
                if (k == "=") contentDescription = "Дорівнює"
            }
        }
        v.background = ripple(rounded(bg, dpf(12)), dpf(12))
        v.setOnClickListener { tap(it); press(k) }
        return v
    }

    private fun tap(v: View) {
        v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
    }

    private fun press(k: String) {
        focusAmount()
        if (k == "=") { equals(); return }
        val ok = when {
            k == "⌫" -> { calc.back(); true }
            k == "00" -> calc.digit('0').also { if (it) calc.digit('0') }
            k == "%" -> calc.percent()
            k == "," -> calc.comma()
            Calc.isOp(k[0]) -> calc.op(k[0])
            else -> calc.digit(k[0])
        }
        if (!ok) shake()
        renderAmount()
    }

    /** «=»: замінити вираз на результат. */
    private fun equals() {
        if (!calc.hasOp) return
        val v = calc.value()
        if (v == null || v < 0) { shake(); return }
        calc.set(Fmt.plain(v))
        renderAmount()
    }

    private fun focusAmount() {
        if (note.hasFocus()) {
            note.clearFocus()
            (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager).hideSoftInputFromWindow(note.windowToken, 0)
        }
    }

    private fun renderAmount() {
        val color = if (type == Type.INCOME) C.GREEN else C.RED
        if (calc.isEmpty) {
            amount.text = "0"
            amount.setTextColor(C.HINT)
        } else {
            amount.text = calc.display()
            amount.setTextColor(color)
        }
        amount.requestLayout()
        val v = calc.value()
        when {
            calc.isEmpty -> preview("Введіть суму", false)
            !calc.hasOp -> preview(" ", false)
            v == null -> preview("Ділення на нуль", false)
            else -> preview("= ${Fmt.money(v)}", true)
        }
    }

    private fun preview(s: String, button: Boolean) {
        preview.text = s
        preview.setTextColor(if (button) C.TEXT else C.TEXT2)
        preview.background = if (button) ripple(rounded(C.SEG, dpf(12)), dpf(12)) else null
        preview.isClickable = button
    }

    private fun shake() {
        amountRow.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        ObjectAnimator.ofFloat(amountRow, View.TRANSLATION_X, 0f, 18f, -18f, 12f, -12f, 6f, -6f, 0f).setDuration(350).start()
    }

    /** Фізична клавіатура (і adb): цифри, кома/крапка, + - * /, =, Backspace, Enter — зберегти. */
    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (note.hasFocus()) return super.onKeyDown(keyCode, event)
        when (keyCode) {
            KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER -> { save(); return true }
            KeyEvent.KEYCODE_DEL -> { press("⌫"); return true }
        }
        val k = when (val ch = event.unicodeChar.toChar()) {
            in '0'..'9' -> ch.toString()
            ',', '.' -> ","
            '+' -> "+"
            '-' -> "−"
            '*' -> "×"
            '/' -> "÷"
            '%' -> "%"
            '=' -> { equals(); return true }
            else -> return super.onKeyDown(keyCode, event)
        }
        press(k)
        return true
    }

    private fun typeBtn(label: String, res: Int, onClick: () -> Unit): TypeBtn {
        val box = hbox { gravity = Gravity.CENTER; setOnClickListener { onClick() } }
        val iv = box.add(ImageView(this).apply { setImageResource(res) }, lp(dp(20), dp(20), r = dp(8)))
        val tv = box.add(text(label, 15f, C.TEXT, 1))
        return TypeBtn(box, iv, tv)
    }

    private fun field(label: String, iconRes: Int, chevron: Boolean, onClick: () -> Unit): Triple<View, TextView, TextView> {
        val box = hbox {
            background = ripple(rounded(Color.WHITE, dpf(12), C.STROKE, dp(1)), dpf(12))
            setPadding(dp(14), dp(10), dp(12), dp(10))
            minimumHeight = dp(58)
            setOnClickListener { onClick() }
        }
        if (iconRes != 0) box.add(iconView(iconRes, C.TEXT2), lp(dp(22), dp(22), r = dp(10)))
        val v = box.add(vbox(), lp(0, WRAP, 1f))
        val l = v.add(text(label, 12f, C.TEXT2).single())
        val value = v.add(text("", 15f, C.TEXT, 1).twoLines(), lp(t = dp(2)))
        if (chevron) box.add(iconView(R.drawable.ic_right, C.TEXT2), lp(dp(20), dp(20)))
        return Triple(box, l, value)
    }

    private fun styleType(b: TypeBtn, color: Int, on: Boolean) {
        val fg = if (on) Color.WHITE else color
        b.box.background = ripple(
            rounded(if (on) color else Color.WHITE, dpf(12), color, if (on) 0 else dp(1.5f)),
            dpf(12), light = on,
        )
        b.label.setTextColor(fg)
        b.icon.imageTintList = android.content.res.ColorStateList.valueOf(fg)
    }

    private fun setType(t: Int) {
        if (type == t) return
        type = t
        ensureCategory()
        updateAll()
    }

    private fun updateAll() {
        styleType(incBtn, C.GREEN, type == Type.INCOME)
        styleType(expBtn, C.RED, type == Type.EXPENSE)
        renderAmount()
        catVal.text = if (catId == 0L) "Оберіть категорію" else catName
        accVal.text = accName
        val rel = Dates.relative(ts)
        dateLbl.text = if (rel != null) "$rel," else "Дата:"
        dateVal.text = Dates.dayMonth(ts)
        val bal = db.accounts().firstOrNull { it.id == accId }?.balance
        balHint.text = if (bal != null) "Баланс рахунку: ${Fmt.money(bal)}" else ""
    }

    // ---------------- Вибір ----------------

    private fun pickCategory() {
        val cats = db.categoriesFor(type, scope)
        val items = (cats.map { it.name } + "+ Нова категорія").toTypedArray()
        dialog().setTitle("Категорія").setItems(items) { _, i ->
            if (i == cats.size) {
                editCategoryDialog(null, type, scope) { id ->
                    db.categoriesFor(type, scope).firstOrNull { it.id == id }?.let { catId = it.id; catName = it.name; catPicked = true; updateAll() }
                }
            } else {
                catId = cats[i].id; catName = cats[i].name; catPicked = true; updateAll()
            }
        }.show()
    }

    private fun pickAccount() {
        val accs = db.accounts()
        // Назва, а під нею — баланс (сірим, мінус — червоним)
        val items = accs.map {
            SpannableStringBuilder(it.name).apply {
                append('\n')
                val s = length
                append(Fmt.money(it.balance))
                setSpan(RelativeSizeSpan(0.85f), s, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                setSpan(ForegroundColorSpan(if (it.balance < 0) C.RED else C.TEXT2), s, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
        }.toTypedArray<CharSequence>()
        dialog().setTitle("Рахунок").setItems(items) { _, i ->
            accId = accs[i].id; accName = accs[i].name; updateAll()
        }.show()
    }

    private fun pickDate() {
        val c = Calendar.getInstance().apply { timeInMillis = ts }
        DatePickerDialog(this, { _, y, m, d ->
            c.set(y, m, d)
            ts = minOf(c.timeInMillis, System.currentTimeMillis())
            updateAll()
        }, c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH)).apply {
            datePicker.maxDate = System.currentTimeMillis() // майбутні дати недоступні
        }.show()
    }

    // ---------------- Дії ----------------

    private fun save() {
        if (closing) return // Enter з клавіатури може прийти двічі (подія + дія IME) — зберігаємо один раз
        val v = calc.value()
        if (v == null || v <= 0) {
            shake()
            toast(if (calc.isEmpty) "Введіть суму" else "Сума має бути більшою за нуль")
            return
        }
        if (accId == 0L || catId == 0L) {
            toast("Оберіть рахунок і категорію")
            return
        }
        db.saveTx(Tx(editId, type, scope, v, accId, catId, ts, note.text.toString().trim()))
        val sign = if (type == Type.INCOME) "+" else "−"
        toast(if (editId > 0) "Зміни збережено" else "Збережено: $sign${Fmt.money(v)} · $catName")
        close()
    }

    private fun delete() {
        confirm("Видалити транзакцію?", "Цю дію не можна скасувати.") {
            db.deleteTx(editId)
            close()
        }
    }

    private fun animateIn() {
        sheet.translationY = resources.displayMetrics.heightPixels.toFloat()
        root.post {
            scrim.animate().alpha(1f).setDuration(220).start()
            sheet.animate().translationY(0f).setDuration(260).setInterpolator(DecelerateInterpolator(2f)).start()
        }
    }

    private fun close() {
        if (closing) return
        closing = true
        (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager).hideSoftInputFromWindow(root.windowToken, 0)
        scrim.animate().alpha(0f).setDuration(180).start()
        sheet.animate().translationY(sheet.height.toFloat()).setDuration(180)
            .withEndAction { finish() }.start()
    }
}
