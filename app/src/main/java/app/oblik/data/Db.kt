package app.oblik.data

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import app.oblik.DevData
import java.util.Arrays

object Type { const val EXPENSE = 0; const val INCOME = 1 }
object Scope { const val PERSONAL = 0; const val BUSINESS = 1 }

/** Суми зберігаються в копійках (Long). */
data class Account(val id: Long, val name: String, val initial: Long, val sys: String?, val balance: Long)
/** kind: тип операцій (Type або -1 = усі); scope: облік (Scope або -1 = усі). */
data class Category(val id: Long, val name: String, val color: Int, val sys: String?, val kind: Int, val scope: Int) {
    fun fits(type: Int, scope: Int) = (kind < 0 || kind == type) && (this.scope < 0 || this.scope == scope)
}
data class Tx(
    val id: Long, val type: Int, val scope: Int, val amount: Long,
    val accountId: Long, val categoryId: Long, val ts: Long, val note: String,
)
class TxRow(val tx: Tx, val accountName: String, val categoryName: String, val categoryColor: Int)
class CatSum(val cat: Category, val sum: Long)
class Totals(val income: Long, val expense: Long)
class Series(val inc: LongArray, val exp: LongArray)

class Db private constructor(ctx: Context, name: String) : SQLiteOpenHelper(ctx, name, null, 3) {

    companion object {
        @Volatile private var inst: Db? = null
        fun get(ctx: Context): Db = inst ?: synchronized(this) {
            inst ?: Db(ctx.applicationContext, DevData.dbName(ctx)).also {
                inst = it
                DevData.onOpen(ctx.applicationContext, it)
            }
        }

        /** Лише для debug-перемикача наборів даних. */
        fun reset() = synchronized(this) {
            inst?.close()
            inst = null
        }

        const val ACC_CARD = "card"
        const val CAT_SALES = "sales"
        const val CAT_PERSONAL = "personal"
        const val CAT_PURCHASE = "purchase"
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE account(id INTEGER PRIMARY KEY AUTOINCREMENT,name TEXT NOT NULL,initial INTEGER NOT NULL DEFAULT 0,sys TEXT,archived INTEGER NOT NULL DEFAULT 0,pos INTEGER NOT NULL DEFAULT 0)")
        db.execSQL("CREATE TABLE category(id INTEGER PRIMARY KEY AUTOINCREMENT,name TEXT NOT NULL,color INTEGER NOT NULL,sys TEXT,archived INTEGER NOT NULL DEFAULT 0,pos INTEGER NOT NULL DEFAULT 0,kind INTEGER NOT NULL DEFAULT -1,scope INTEGER NOT NULL DEFAULT -1)")
        db.execSQL("CREATE TABLE tx(id INTEGER PRIMARY KEY AUTOINCREMENT,type INTEGER NOT NULL,scope INTEGER NOT NULL,amount INTEGER NOT NULL,account_id INTEGER NOT NULL,category_id INTEGER NOT NULL,ts INTEGER NOT NULL,note TEXT NOT NULL DEFAULT '')")
        db.execSQL("CREATE INDEX tx_ts ON tx(ts)")

        val accounts = arrayOf("Рахунок ФОП" to "fop", "Особиста картка" to ACC_CARD, "Готівка" to "cash")
        accounts.forEachIndexed { i, (name, sys) ->
            db.insert("account", null, ContentValues().apply { put("name", name); put("sys", sys); put("pos", i) })
        }
        class Seed(val name: String, val sys: String?, val color: Long, val kind: Int, val scope: Int)
        val cats = arrayOf(
            Seed("Продажі", CAT_SALES, 0xFF1FAE7A, Type.INCOME, Scope.BUSINESS),
            Seed("Оренда", null, 0xFF3B7BDB, Type.EXPENSE, Scope.BUSINESS),
            Seed("Закупка товару", CAT_PURCHASE, 0xFFE8893A, Type.EXPENSE, Scope.BUSINESS),
            Seed("Зарплата", null, 0xFF8E5BD9, Type.INCOME, Scope.PERSONAL),
            Seed("Особисті витрати", CAT_PERSONAL, 0xFFD9548F, Type.EXPENSE, Scope.PERSONAL),
        )
        cats.forEachIndexed { i, c ->
            db.insert("category", null, ContentValues().apply {
                put("name", c.name); put("sys", c.sys); put("color", c.color.toInt()); put("pos", i)
                put("kind", c.kind); put("scope", c.scope)
            })
        }
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            db.execSQL("ALTER TABLE category ADD COLUMN kind INTEGER NOT NULL DEFAULT -1")
            db.execSQL("ALTER TABLE category ADD COLUMN scope INTEGER NOT NULL DEFAULT -1")
            db.execSQL("UPDATE category SET kind=1,scope=1 WHERE sys='$CAT_SALES'")
            db.execSQL("UPDATE category SET kind=0,scope=0 WHERE sys='$CAT_PERSONAL'")
            db.execSQL("UPDATE category SET kind=0,scope=1 WHERE sys IS NULL AND name IN ('Оренда','Закупка товару')")
            db.execSQL("UPDATE category SET kind=1,scope=0 WHERE sys IS NULL AND name='Зарплата'")
        }
        if (oldVersion < 3) {
            db.execSQL("UPDATE category SET sys='$CAT_PURCHASE' WHERE sys IS NULL AND name='Закупка товару'")
        }
    }

    private fun rd(sql: String, vararg args: Any): Cursor =
        readableDatabase.rawQuery(sql, args.map { it.toString() }.toTypedArray())

    private inline fun <T> Cursor.list(f: (Cursor) -> T): List<T> = use { c ->
        val out = ArrayList<T>(c.count)
        while (c.moveToNext()) out.add(f(c))
        out
    }

    private fun scopeSql(scope: Int?) = if (scope == null) "" else " AND t.scope=$scope"

    private fun nextPos(table: String) = rd("SELECT IFNULL(MAX(pos),0)+1 FROM $table").use { it.moveToFirst(); it.getInt(0) }

    private fun used(column: String, id: Long) = rd("SELECT 1 FROM tx WHERE $column=? LIMIT 1", id).use { it.moveToFirst() }

    // ---------- Рахунки ----------

    fun accounts(): List<Account> = rd(
        "SELECT a.id,a.name,a.initial,a.sys,a.initial+IFNULL((SELECT SUM(CASE WHEN type=1 THEN amount ELSE -amount END) FROM tx WHERE account_id=a.id),0) " +
            "FROM account a WHERE a.archived=0 ORDER BY a.pos,a.id"
    ).list { Account(it.getLong(0), it.getString(1), it.getLong(2), it.getString(3), it.getLong(4)) }

    fun defaultAccount(): Account? = accounts().let { l -> l.firstOrNull { it.sys == ACC_CARD } ?: l.firstOrNull() }

    fun saveAccount(id: Long, name: String, initial: Long): Long {
        val cv = ContentValues().apply { put("name", name); put("initial", initial) }
        return if (id > 0) {
            writableDatabase.update("account", cv, "id=?", arrayOf("$id")); id
        } else {
            cv.put("pos", nextPos("account")); writableDatabase.insert("account", null, cv)
        }
    }

    /** Якщо по рахунку є операції — ховаємо його, щоб історія не зламалась. */
    fun deleteAccount(id: Long) {
        if (used("account_id", id)) {
            writableDatabase.update("account", ContentValues().apply { put("archived", 1) }, "id=?", arrayOf("$id"))
        } else {
            writableDatabase.delete("account", "id=?", arrayOf("$id"))
        }
    }

    // ---------- Категорії ----------

    private fun cat(c: Cursor, o: Int = 0) =
        Category(c.getLong(o), c.getString(o + 1), c.getInt(o + 2), c.getString(o + 3), c.getInt(o + 4), c.getInt(o + 5))

    fun categories(): List<Category> = rd("SELECT id,name,color,sys,kind,scope FROM category WHERE archived=0 ORDER BY pos,id")
        .list { cat(it) }

    /** Категорії, доступні для операції цього типу в цьому обліку. */
    fun categoriesFor(type: Int, scope: Int): List<Category> = categories().filter { it.fits(type, scope) }

    /**
     * За замовчуванням: дохід — «Продажі», бізнесові витрати — «Закупка товару»,
     * особисті витрати — «Особисті витрати». Якщо недоступна — перша доступна.
     */
    fun defaultCategory(type: Int, scope: Int): Category? = categoriesFor(type, scope).let { l ->
        val key = when {
            type == Type.INCOME -> CAT_SALES
            scope == Scope.BUSINESS -> CAT_PURCHASE
            else -> CAT_PERSONAL
        }
        l.firstOrNull { it.sys == key } ?: l.firstOrNull()
    }

    fun saveCategory(id: Long, name: String, color: Int, kind: Int, scope: Int): Long {
        val cv = ContentValues().apply { put("name", name); put("color", color); put("kind", kind); put("scope", scope) }
        return if (id > 0) {
            writableDatabase.update("category", cv, "id=?", arrayOf("$id")); id
        } else {
            cv.put("pos", nextPos("category")); writableDatabase.insert("category", null, cv)
        }
    }

    /**
     * Категорію перевели в інший облік (лише особисті ↔ лише бізнес) — переносимо туди
     * і всі її операції, щоб звіти й баланси обліків збігалися з категоріями.
     * Для «Усі» операції лишаються, де були. Повертає кількість перенесених операцій.
     */
    fun moveCategoryTx(id: Long, scope: Int): Int {
        if (scope != Scope.PERSONAL && scope != Scope.BUSINESS) return 0
        return writableDatabase.update("tx", ContentValues().apply { put("scope", scope) },
            "category_id=? AND scope<>?", arrayOf("$id", "$scope"))
    }

    fun deleteCategory(id: Long) {
        if (used("category_id", id)) {
            writableDatabase.update("category", ContentValues().apply { put("archived", 1) }, "id=?", arrayOf("$id"))
        } else {
            writableDatabase.delete("category", "id=?", arrayOf("$id"))
        }
    }

    // ---------- Операції ----------

    fun saveTx(t: Tx): Long {
        val cv = ContentValues().apply {
            put("type", t.type); put("scope", t.scope); put("amount", t.amount)
            put("account_id", t.accountId); put("category_id", t.categoryId)
            put("ts", t.ts); put("note", t.note)
        }
        return if (t.id > 0) {
            writableDatabase.update("tx", cv, "id=?", arrayOf("${t.id}")); t.id
        } else {
            writableDatabase.insert("tx", null, cv)
        }
    }

    fun deleteTx(id: Long) {
        writableDatabase.delete("tx", "id=?", arrayOf("$id"))
    }

    private val txSelect =
        "SELECT t.id,t.type,t.scope,t.amount,t.account_id,t.category_id,t.ts,t.note,a.name,c.name,c.color " +
            "FROM tx t JOIN account a ON a.id=t.account_id JOIN category c ON c.id=t.category_id"

    private fun row(c: Cursor) = TxRow(
        Tx(c.getLong(0), c.getInt(1), c.getInt(2), c.getLong(3), c.getLong(4), c.getLong(5), c.getLong(6), c.getString(7) ?: ""),
        c.getString(8), c.getString(9), c.getInt(10),
    )

    fun txRow(id: Long): TxRow? = rd("$txSelect WHERE t.id=?", id).list { row(it) }.firstOrNull()

    fun txRows(from: Long, to: Long, scope: Int?, limit: Int = 0): List<TxRow> = rd(
        "$txSelect WHERE t.ts>=? AND t.ts<?${scopeSql(scope)} ORDER BY t.ts DESC,t.id DESC" +
            (if (limit > 0) " LIMIT $limit" else ""),
        from, to,
    ).list { row(it) }

    fun totals(from: Long, to: Long, scope: Int?): Totals = rd(
        "SELECT IFNULL(SUM(CASE WHEN t.type=1 THEN t.amount END),0),IFNULL(SUM(CASE WHEN t.type=0 THEN t.amount END),0) " +
            "FROM tx t WHERE t.ts>=? AND t.ts<?${scopeSql(scope)}",
        from, to,
    ).use { it.moveToFirst(); Totals(it.getLong(0), it.getLong(1)) }

    /** Доходи/витрати по місяцях, починаючи з [fromMonth] (рік*12+місяць), [count] місяців. */
    fun monthly(fromMonth: Int, count: Int, scope: Int?): Series =
        series(LongArray(count + 1) { Dates.start(fromMonth + it) }, scope)

    /** Доходи/витрати по проміжках [bounds[i], bounds[i+1]) — дні або місяці. */
    fun series(bounds: LongArray, scope: Int?): Series {
        val count = bounds.size - 1
        val inc = LongArray(count)
        val exp = LongArray(count)
        rd("SELECT t.ts,t.type,t.amount FROM tx t WHERE t.ts>=? AND t.ts<?${scopeSql(scope)}", bounds[0], bounds[count]).use { c ->
            while (c.moveToNext()) {
                var i = Arrays.binarySearch(bounds, c.getLong(0))
                if (i < 0) i = -i - 2
                if (i in 0 until count) {
                    if (c.getInt(1) == Type.INCOME) inc[i] += c.getLong(2) else exp[i] += c.getLong(2)
                }
            }
        }
        return Series(inc, exp)
    }

    fun byCategory(from: Long, to: Long, scope: Int?, type: Int): List<CatSum> = rd(
        "SELECT c.id,c.name,c.color,c.sys,c.kind,c.scope,SUM(t.amount) s FROM tx t JOIN category c ON c.id=t.category_id " +
            "WHERE t.type=$type AND t.ts>=? AND t.ts<?${scopeSql(scope)} GROUP BY c.id ORDER BY s DESC",
        from, to,
    ).list { CatSum(cat(it), it.getLong(6)) }
}
