package app.oblik

import app.oblik.data.Db
import app.oblik.data.Scope
import app.oblik.data.Tx
import app.oblik.data.Type
import app.oblik.ui.PALETTE
import java.util.Calendar
import kotlin.random.Random

/**
 * DEBUG ONLY. Набори даних заходять через ті самі методи Db, що й введення користувача.
 * Worst — правдоподібні значення для ФОП: довгі назви з банківських виписок, емодзі,
 * дублікати, мільйонні суми, копійка, від'ємний баланс кредитки, торішня та майбутня дата.
 */
internal object Fixtures {
    private const val E = Type.EXPENSE
    private const val I = Type.INCOME
    private const val P = Scope.PERSONAL
    private const val B = Scope.BUSINESS

    fun seed(state: String, db: Db) {
        val w = db.writableDatabase
        w.beginTransaction()
        try {
            when (state) {
                "demo" -> demo(db)
                "worst" -> worst(db)
                "one" -> one(db)
                "1000" -> thousand(db)
            }
            w.setTransactionSuccessful()
        } finally {
            w.endTransaction()
        }
    }

    /** monthsAgo місяців тому, день day (у поточному місяці — не пізніше сьогодні). */
    private fun ts(monthsAgo: Int, day: Int, hour: Int = 12): Long = Calendar.getInstance().run {
        val today = get(Calendar.DAY_OF_MONTH)
        add(Calendar.MONTH, -monthsAgo)
        val max = getActualMaximum(Calendar.DAY_OF_MONTH)
        set(Calendar.DAY_OF_MONTH, if (monthsAgo == 0) minOf(day, today) else minOf(day, max))
        set(Calendar.HOUR_OF_DAY, hour); set(Calendar.MINUTE, 0)
        timeInMillis
    }

    private class Ids(db: Db) {
        val acc = db.accounts().associate { (it.sys ?: it.name) to it.id }
        val cat = db.categories().associate { it.name to it.id }
    }

    private fun Db.tx(type: Int, scope: Int, kop: Long, acc: Long, cat: Long, ts: Long, note: String = "") {
        saveTx(Tx(0, type, scope, kop, acc, cat, ts, note))
    }

    // ---------------- Demo: «добрі» дані, як у макеті ----------------

    private fun demo(db: Db) {
        val ids = Ids(db)
        val fop = ids.acc.getValue("fop"); val card = ids.acc.getValue("card"); val cash = ids.acc.getValue("cash")
        db.saveAccount(fop, "Рахунок ФОП", 5_000_000)
        db.saveAccount(card, "Особиста картка", 1_200_000)
        db.saveAccount(cash, "Готівка", 300_000)
        val sales = ids.cat.getValue("Продажі"); val rent = ids.cat.getValue("Оренда")
        val buy = ids.cat.getValue("Закупка товару"); val pay = ids.cat.getValue("Зарплата")
        val pers = ids.cat.getValue("Особисті витрати")
        val r = Random(7)
        for (m in 5 downTo 0) {
            for (k in 0 until 4) db.tx(I, B, (1_500_000 + r.nextInt(2_500_000)).toLong(), fop, sales, ts(m, 3 + k * 6))
            db.tx(E, B, (800_000 + r.nextInt(700_000)).toLong(), fop, buy, ts(m, 5))
            db.tx(E, B, 800_000, fop, rent, ts(m, 1))
            db.tx(I, P, 3_500_000, card, pay, ts(m, 10))
            for (k in 0 until 3) db.tx(E, P, (50_000 + r.nextInt(250_000)).toLong(), card, pers, ts(m, 4 + k * 7))
        }
    }

    // ---------------- Worst case ----------------

    private fun worst(db: Db) {
        val ids = Ids(db)
        val fop = ids.acc.getValue("fop"); val card = ids.acc.getValue("card"); val cash = ids.acc.getValue("cash")
        db.saveAccount(fop, "Рахунок ФОП у ПриватБанку (UAH) — основний для розрахунків з клієнтами", 124_783_560)
        db.saveAccount(cash, "Готівка в сейфі офісу на Хрещатику, 22", 0)
        val credit = db.saveAccount(0, "Кредитка ПУМБ «Всеосяжна»", -4_825_000)
        db.saveAccount(0, "Monobank €", 0)

        val sales = ids.cat.getValue("Продажі"); val rent = ids.cat.getValue("Оренда")
        val buy = ids.cat.getValue("Закупка товару"); val pay = ids.cat.getValue("Зарплата")
        val pers = ids.cat.getValue("Особисті витрати")
        val util = db.saveCategory(0, "Комунальні послуги (електроенергія, вода, опалення) — офіс", PALETTE[0], E, B)
        val food = db.saveCategory(0, "🍕 Їжа та доставка", PALETTE[4], E, P)
        val tax = db.saveCategory(0, "Єдиний податок + ЄСВ", PALETTE[7], E, B)
        val it = db.saveCategory(0, "IT", PALETTE[5], -1, -1)
        val refund = db.saveCategory(0, "Повернення від постачальника ТОВ «Альфа-Трейд Україна»", PALETTE[1], I, B)
        val rent2 = db.saveCategory(0, "Оренда", PALETTE[3], E, P) // дублікат назви
        val gifts = db.saveCategory(0, "Подарунки \"на день народження\"; родина", PALETTE[6], E, P)
        val family = db.saveCategory(0, "👨‍👩‍👧 Сім'я", PALETTE[2], E, P)
        val car = db.saveCategory(0, "Ремонт авто", PALETTE[8], E, P)

        // Поточний місяць
        db.tx(I, B, 245_000_075, fop, sales, ts(0, 18, 9),
            "Оплата за рахунком-фактурою № СФ-000123 від 18.12.2026 згідно договору поставки № 45/2026, без ПДВ")
        db.tx(E, B, 187_342_010, fop, buy, ts(0, 17))
        db.tx(E, B, 1_287_044, fop, util, ts(0, 15))
        db.tx(E, B, 190_234, fop, tax, ts(0, 14))
        db.tx(I, B, 735_000, fop, refund, ts(0, 13))
        db.tx(E, B, 120_000, fop, it, ts(0, 12))
        db.tx(I, P, 4_500_000, card, pay, ts(0, 10))
        db.tx(E, P, 38_990, card, food, ts(0, 19, 20))
        db.tx(E, P, 1, cash, pers, ts(0, 19, 21), "Округлення")
        db.tx(E, P, 200_000, card, gifts, ts(0, 16), "Квіти; торт \"Київський\" — для мами")
        db.tx(E, P, 1_500_000, card, family, ts(0, 11))
        db.tx(E, P, 845_000, credit, car, ts(0, 9))
        db.tx(E, P, 1_800_000, card, rent2, ts(0, 2))
        // Майбутня дата: оренда на 1-ше число наступного місяця
        val next = Calendar.getInstance().apply { add(Calendar.MONTH, 1); set(Calendar.DAY_OF_MONTH, 1); set(Calendar.HOUR_OF_DAY, 10) }.timeInMillis
        db.tx(E, B, 3_500_000, fop, rent, next, "Передоплата оренди")
        // Торік, 31 грудня
        val lastYear = Calendar.getInstance().apply {
            add(Calendar.YEAR, -1); set(Calendar.MONTH, Calendar.DECEMBER); set(Calendar.DAY_OF_MONTH, 31); set(Calendar.HOUR_OF_DAY, 23)
        }.timeInMillis
        db.tx(I, B, 112_050_000, fop, sales, lastYear)
        // Попередні 11 місяців: великі обороти, один місяць у мінусі
        val r = Random(13)
        for (m in 1..11) {
            val s = 60_000_000L + r.nextInt(130_000_000)
            db.tx(I, B, s, fop, sales, ts(m, 20))
            val b = if (m == 4) s + 41_250_000 else 40_000_000L + r.nextInt(100_000_000)
            db.tx(E, B, b, fop, buy, ts(m, 8))
            db.tx(E, B, 3_500_000, fop, rent, ts(m, 1))
            db.tx(I, P, 4_500_000, card, pay, ts(m, 10))
            db.tx(E, P, (300_000 + r.nextInt(2_000_000)).toLong(), card, pers, ts(m, 14))
        }
    }

    // ---------------- One: рівно одна операція на ₴1 ----------------

    private fun one(db: Db) {
        val ids = Ids(db)
        db.tx(I, B, 100, ids.acc.getValue("fop"), ids.cat.getValue("Продажі"), ts(0, 31))
    }

    // ---------------- 1000 продажів за місяць (магазин: ~35 чеків на день) ----------------

    private fun thousand(db: Db) {
        val ids = Ids(db)
        val fop = ids.acc.getValue("fop"); val cash = ids.acc.getValue("cash")
        val sales = ids.cat.getValue("Продажі"); val buy = ids.cat.getValue("Закупка товару")
        val r = Random(42)
        val today = Calendar.getInstance().get(Calendar.DAY_OF_MONTH)
        for (k in 0 until 1000) {
            db.tx(I, B, (15_000 + r.nextInt(335_000)).toLong(), if (k % 3 == 0) cash else fop, sales,
                ts(0, 1 + k % today, 9 + k % 12), if (k % 10 == 0) "Чек № ${10_000 + k}" else "")
        }
        for (k in 0 until 40) db.tx(E, B, (500_000 + r.nextInt(4_000_000)).toLong(), fop, buy, ts(0, 1 + k % today))
    }
}
