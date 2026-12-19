package app.oblik.data

import java.math.BigDecimal
import java.math.RoundingMode

/**
 * Вираз калькулятора суми: числа з комою, дії + − × ÷ і відсоток.
 * Зберігається як рядок «1200,5+300×2» / «100−5%»; × і ÷ рахуються раніше за + і −.
 *
 * Відсоток — як на звичайному калькуляторі:
 *  100 + 5% = 105 і 100 − 5% = 95 (відсоток від того, що вже набралося зліва);
 *  200 × 5% = 10, 200 ÷ 5% = 4000; просто 5% = 0,05.
 */
class Calc {
    private val sb = StringBuilder()

    val isEmpty get() = sb.isEmpty()
    val text get() = sb.toString()

    /** Є що рахувати: дія між числами або відсоток. */
    val hasOp get() = '%' in sb || sb.indices.any { i -> isOp(sb[i]) && i < sb.length - 1 }

    fun set(s: String) {
        sb.setLength(0)
        sb.append(s)
    }

    fun clear() = sb.setLength(0)

    fun back() {
        if (sb.isNotEmpty()) sb.setLength(sb.length - 1)
    }

    private fun current(): String {
        var i = sb.length
        while (i > 0 && !isOp(sb[i - 1])) i--
        return sb.substring(i)
    }

    /** false — натискання відхилено (зайва цифра після коми, задовге число, цифра після %). */
    fun digit(ch: Char): Boolean {
        if (sb.length >= MAX_LEN) return false
        val cur = current()
        if (cur.endsWith('%')) return false
        val comma = cur.indexOf(',')
        if (comma >= 0 && cur.length - comma > 2) return false // вже дві цифри копійок
        if (comma < 0 && cur.length >= MAX_INT) return false
        if (cur == "0") sb.setLength(sb.length - 1) // «05» → «5»
        sb.append(ch)
        return true
    }

    fun comma(): Boolean {
        if (sb.length >= MAX_LEN) return false
        val cur = current()
        if (',' in cur || '%' in cur) return false
        if (cur.isEmpty()) sb.append('0')
        sb.append(',')
        return true
    }

    /** Позначити поточне число як відсоток. Лише після цифри і лише раз. */
    fun percent(): Boolean {
        if (sb.length >= MAX_LEN) return false
        val cur = current()
        if (cur.isEmpty() || '%' in cur) return false
        if (sb.last() == ',') sb.setLength(sb.length - 1)
        sb.append('%')
        return true
    }

    fun op(o: Char): Boolean {
        if (sb.isEmpty() || sb.length >= MAX_LEN) return false
        if (sb.last() == ',') sb.setLength(sb.length - 1)
        if (isOp(sb.last())) sb.setLength(sb.length - 1) // друга дія поспіль замінює першу
        sb.append(o)
        return true
    }

    private class Term(val v: BigDecimal, val pct: Boolean) {
        /** Значення відсотка як множника: 5% → 0,05. */
        fun plain(): BigDecimal = if (pct) v.movePointLeft(2) else v
    }

    /** Результат у копійках; null — порожньо або ділення на нуль. Дія в кінці ігнорується. */
    fun value(): Long? {
        var s = sb.toString()
        while (s.isNotEmpty() && (isOp(s.last()) || s.last() == ',')) s = s.dropLast(1)
        if (s.isEmpty()) return null
        val nums = ArrayList<Term>()
        val ops = ArrayList<Char>()
        var start = 0
        for (i in s.indices) {
            if (isOp(s[i])) {
                nums.add(term(s.substring(start, i)) ?: return null)
                ops.add(s[i])
                start = i + 1
            }
        }
        nums.add(term(s.substring(start)) ?: return null)

        // × і ÷: відсоток у добутку — просто множник (200 × 5% = 10)
        val terms = arrayListOf(nums[0])
        val addOps = ArrayList<Char>()
        for (k in ops.indices) {
            val b = nums[k + 1]
            val a = terms.last()
            when (ops[k]) {
                '×' -> terms[terms.size - 1] = Term(a.plain().multiply(b.plain()), false)
                '÷' -> {
                    val d = b.plain()
                    if (d.signum() == 0) return null
                    terms[terms.size - 1] = Term(a.plain().divide(d, 10, RoundingMode.HALF_UP), false)
                }
                else -> { addOps.add(ops[k]); terms.add(b) }
            }
        }

        // + і −: «+ 5%» — це 5% від уже набраного зліва (100 + 5% = 105)
        var r = terms[0].plain()
        for (k in addOps.indices) {
            val t = terms[k + 1]
            val delta = if (t.pct) r.multiply(t.v).movePointLeft(2) else t.v
            r = if (addOps[k] == '+') r.add(delta) else r.subtract(delta)
        }
        return try {
            r.setScale(2, RoundingMode.HALF_UP).movePointRight(2).longValueExact()
        } catch (e: ArithmeticException) {
            null
        }
    }

    /** Для показу: «1 200,5 + 300 × 2», «100 − 5%» з розрядами. */
    fun display(): String {
        val out = StringBuilder()
        var i = 0
        while (i < sb.length) {
            if (isOp(sb[i])) {
                out.append(' ').append(sb[i]).append(' ')
                i++
                continue
            }
            var j = i
            while (j < sb.length && !isOp(sb[j])) j++
            var token = sb.substring(i, j)
            val pct = token.endsWith('%')
            if (pct) token = token.dropLast(1)
            val comma = token.indexOf(',')
            val whole = if (comma >= 0) token.substring(0, comma) else token
            for (k in whole.indices) {
                if (k > 0 && (whole.length - k) % 3 == 0) out.append('\u00A0')
                out.append(whole[k])
            }
            if (comma >= 0) out.append(token.substring(comma))
            if (pct) out.append('%')
            i = j
        }
        return out.toString()
    }

    private fun term(s: String): Term? {
        val pct = s.endsWith('%')
        val n = if (pct) s.dropLast(1) else s
        if (n.isEmpty()) return null
        return try {
            Term(BigDecimal(n.replace(',', '.')), pct)
        } catch (e: NumberFormatException) {
            null
        }
    }

    companion object {
        const val MAX_LEN = 40
        const val MAX_INT = 10
        fun isOp(c: Char) = c == '+' || c == '−' || c == '×' || c == '÷'
    }
}
