package app.oblik.data

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs

object Fmt {
    /** ₴124 500,50 — копійки показуються лише якщо вони не нульові. */
    fun money(kop: Long, cents: Boolean = true, sign: Boolean = false): String {
        val v = if (cents) kop else Math.round(kop / 100.0) * 100
        val a = abs(v)
        val whole = (a / 100).toString()
        val sb = StringBuilder()
        if (v < 0) sb.append('−') else if (sign && v > 0) sb.append('+')
        sb.append('₴')
        for (i in whole.indices) {
            if (i > 0 && (whole.length - i) % 3 == 0) sb.append('\u00A0')
            sb.append(whole[i])
        }
        val f = a % 100
        if (f != 0L) sb.append(',').append(if (f < 10) "0$f" else "$f")
        return sb.toString()
    }

    /** Значення для поля вводу: 1500 або 1500,50. */
    fun plain(kop: Long): String {
        val a = abs(kop)
        val f = a % 100
        return (if (kop < 0) "-" else "") + (a / 100) + (if (f == 0L) "" else "," + (if (f < 10) "0$f" else "$f"))
    }

    /** Розбирає «1 500,5» / «1500.50» у копійки; null — якщо некоректно. */
    fun parse(s: CharSequence): Long? {
        val t = s.toString().replace("\u00A0", "").replace(" ", "").replace(',', '.').replace('−', '-')
        if (t.isEmpty() || t == "-" || t == ".") return null
        return try {
            BigDecimal(t).setScale(2, RoundingMode.HALF_UP).movePointRight(2).longValueExact()
        } catch (e: Exception) {
            null
        }
    }
}

/** Місяць кодується одним числом: рік * 12 + місяць (0..11). */
object Dates {
    val MONTHS = arrayOf("Січень", "Лютий", "Березень", "Квітень", "Травень", "Червень", "Липень", "Серпень", "Вересень", "Жовтень", "Листопад", "Грудень")
    private val GEN = arrayOf("січня", "лютого", "березня", "квітня", "травня", "червня", "липня", "серпня", "вересня", "жовтня", "листопада", "грудня")
    val SHORT = arrayOf("Січ", "Лют", "Бер", "Кві", "Тра", "Чер", "Лип", "Сер", "Вер", "Жов", "Лис", "Гру")

    fun nowMonth(): Int {
        val c = Calendar.getInstance()
        return c.get(Calendar.YEAR) * 12 + c.get(Calendar.MONTH)
    }

    fun start(m: Int): Long {
        val c = Calendar.getInstance()
        c.clear()
        c.set(m / 12, m % 12, 1)
        return c.timeInMillis
    }

    fun monthTitle(m: Int) = "${MONTHS[m % 12]} ${m / 12}"

    private fun cal(ts: Long) = Calendar.getInstance().apply { timeInMillis = ts }
    private fun dayNo(c: Calendar) = c.get(Calendar.YEAR) * 1000 + c.get(Calendar.DAY_OF_YEAR)
    private fun yearSuffix(c: Calendar): String {
        val y = c.get(Calendar.YEAR)
        return if (y != Calendar.getInstance().get(Calendar.YEAR)) " $y" else ""
    }

    /** «Сьогодні» / «Вчора» / «Завтра» або null. */
    fun relative(ts: Long): String? {
        val d = dayNo(cal(ts))
        val today = Calendar.getInstance()
        if (d == dayNo(today)) return "Сьогодні"
        if (d == dayNo(Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -1) })) return "Вчора"
        if (d == dayNo(Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, 1) })) return "Завтра"
        return null
    }

    fun dayMonth(ts: Long): String {
        val c = cal(ts)
        return "${c.get(Calendar.DAY_OF_MONTH)} ${GEN[c.get(Calendar.MONTH)]}" + yearSuffix(c)
    }

    fun short(ts: Long): String {
        val c = cal(ts)
        return "${c.get(Calendar.DAY_OF_MONTH)} ${SHORT[c.get(Calendar.MONTH)].lowercase()}" + yearSuffix(c)
    }
}

object Export {
    fun csv(db: Db): String {
        val df = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
        val sb = StringBuilder("\uFEFF") // BOM, щоб Excel правильно відкрив кирилицю
        sb.append("Дата;Тип;Облік;Сума;Категорія;Рахунок;Коментар\r\n")
        for (r in db.txRows(0, Long.MAX_VALUE, null).asReversed()) {
            val t = r.tx
            sb.append(df.format(Date(t.ts))).append(';')
                .append(if (t.type == Type.INCOME) "Дохід" else "Витрата").append(';')
                .append(if (t.scope == Scope.BUSINESS) "Бізнес" else "Особисті").append(';')
                .append(Fmt.plain(t.amount)).append(';')
                .append(q(r.categoryName)).append(';')
                .append(q(r.accountName)).append(';')
                .append(q(t.note)).append("\r\n")
        }
        return sb.toString()
    }

    private fun q(s: String) = "\"" + s.replace("\"", "\"\"") + "\""
}
