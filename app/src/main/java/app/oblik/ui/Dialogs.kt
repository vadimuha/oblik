package app.oblik.ui

import android.app.Activity
import android.app.AlertDialog
import android.text.InputFilter
import android.text.InputType
import android.text.method.DigitsKeyListener
import android.view.View
import android.widget.EditText
import app.oblik.data.Account
import app.oblik.data.Category
import app.oblik.data.Db
import app.oblik.data.Fmt
import app.oblik.data.Scope

fun Activity.dialog(): AlertDialog.Builder = AlertDialog.Builder(this, android.R.style.Theme_Material_Light_Dialog_Alert)

/** Найдовша назва категорії чи рахунку. */
const val NAME_MAX = 50

fun Activity.input(hint: String, value: String, type: Int, max: Int = 0): EditText = EditText(this).apply {
    this.hint = hint
    setSingleLine(true)
    inputType = type
    if (max > 0) filters = arrayOf(InputFilter.LengthFilter(max))
    setText(value)
    setSelection(text.length)
}

fun Activity.confirm(title: String, msg: String?, okLabel: String = "Видалити", onOk: () -> Unit) {
    dialog().setTitle(title).setMessage(msg)
        .setPositiveButton(okLabel) { _, _ -> onOk() }
        .setNegativeButton("Скасувати", null)
        .show()
}

/** Створення / редагування категорії. onDone отримує id (0 — якщо видалено). */
fun Activity.editCategoryDialog(cat: Category?, presetKind: Int = -1, presetScope: Int = -1, onDone: (Long) -> Unit) {
    val db = Db.get(this)
    var color = cat?.color ?: db.categories().map { it.color }.toSet().let { used ->
        PALETTE.firstOrNull { it !in used } ?: PALETTE[db.categories().size % PALETTE.size]
    }
    val box = vbox { setPadding(dp(24), dp(8), dp(24), 0) }
    val name = input("Назва категорії", cat?.name ?: "", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES, NAME_MAX)
    box.add(name)
    // Індекс 2 = «Усі» (-1 у БД)
    var kind = cat?.kind ?: presetKind
    var scope = cat?.scope ?: presetScope
    box.add(text("Показувати в", 13f, C.TEXT2), lp(t = dp(16), b = dp(8)))
    box.add(Segmented(this, listOf("Витрати", "Доходи", "Усі")) { kind = if (it == 2) -1 else it }
        .apply { select(if (kind < 0) 2 else kind) })
    box.add(Segmented(this, listOf("Особисті", "Бізнес", "Усі")) { scope = if (it == 2) -1 else it }
        .apply { select(if (scope < 0) 2 else scope) }, lp(t = dp(8)))
    box.add(text("Колір", 13f, C.TEXT2), lp(t = dp(16), b = dp(8)))
    val swatches = ArrayList<View>()
    fun paint() {
        swatches.forEachIndexed { i, v ->
            v.background = if (PALETTE[i] == color) oval(PALETTE[i], C.DARK, dp(3)) else oval(PALETTE[i])
        }
    }
    PALETTE.toList().chunked(5).forEach { rowColors ->
        val row = box.add(hbox(), lp(b = dp(10)))
        rowColors.forEach { c ->
            val v = row.add(View(this), lp(dp(30), dp(30), r = dp(12)))
            v.setOnClickListener { color = c; paint() }
            swatches.add(v)
        }
    }
    paint()

    val b = dialog()
        .setTitle(if (cat == null) "Нова категорія" else "Категорія")
        .setView(box)
        .setPositiveButton("Зберегти", null)
        .setNegativeButton("Скасувати", null)
    if (cat != null && cat.sys == null) {
        b.setNeutralButton("Видалити") { _, _ ->
            confirm("Видалити «${cat.name}»?", "Операції з цією категорією залишаться в історії.") {
                db.deleteCategory(cat.id); onDone(0)
            }
        }
    }
    val d = b.create()
    d.setOnShowListener {
        d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            val n = name.text.toString().trim()
            if (n.isEmpty()) {
                name.error = "Введіть назву"
            } else {
                val id = db.saveCategory(cat?.id ?: 0L, n, color, kind, scope)
                if (cat != null && scope != cat.scope) {
                    val moved = db.moveCategoryTx(id, scope)
                    if (moved > 0) toast("Перенесено в «${if (scope == Scope.BUSINESS) "Бізнес" else "Особисті"}»: $moved ${txWord(moved)}")
                }
                d.dismiss()
                onDone(id)
            }
        }
    }
    d.show()
}

fun Activity.editAccountDialog(acc: Account?, onDone: () -> Unit) {
    val db = Db.get(this)
    val box = vbox { setPadding(dp(24), dp(8), dp(24), 0) }
    val name = input("Назва рахунку", acc?.name ?: "", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES, NAME_MAX)
    box.add(name)
    box.add(text("Початковий баланс", 13f, C.TEXT2), lp(t = dp(16)))
    val initial = input("0", if (acc == null || acc.initial == 0L) "" else Fmt.plain(acc.initial), InputType.TYPE_CLASS_NUMBER).apply {
        keyListener = DigitsKeyListener.getInstance("-0123456789.,")
        setRawInputType(InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL or InputType.TYPE_NUMBER_FLAG_SIGNED)
    }
    box.add(initial)
    if (acc != null) box.add(text("Поточний баланс: ${Fmt.money(acc.balance)}", 13f, C.TEXT2), lp(t = dp(8)))

    val b = dialog()
        .setTitle(if (acc == null) "Новий рахунок" else "Рахунок")
        .setView(box)
        .setPositiveButton("Зберегти", null)
        .setNegativeButton("Скасувати", null)
    if (acc != null && acc.sys != Db.ACC_CARD) {
        b.setNeutralButton("Видалити") { _, _ ->
            confirm("Видалити «${acc.name}»?", "Якщо по рахунку є операції, його буде приховано, а історія збережеться.") {
                db.deleteAccount(acc.id); onDone()
            }
        }
    }
    val d = b.create()
    d.setOnShowListener {
        d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            val n = name.text.toString().trim()
            val init = if (initial.text.isBlank()) 0L else Fmt.parse(initial.text)
            when {
                n.isEmpty() -> name.error = "Введіть назву"
                init == null -> initial.error = "Некоректна сума"
                else -> {
                    db.saveAccount(acc?.id ?: 0L, n, init)
                    d.dismiss()
                    onDone()
                }
            }
        }
    }
    d.show()
}

/** 1 операцію, 2 операції, 5 операцій, 21 операцію, 12 операцій. */
private fun txWord(n: Int): String {
    val d = n % 10; val h = n % 100
    return when {
        h in 11..14 -> "операцій"
        d == 1 -> "операцію"
        d in 2..4 -> "операції"
        else -> "операцій"
    }
}
