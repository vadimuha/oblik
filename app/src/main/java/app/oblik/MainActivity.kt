package app.oblik

import android.app.Activity
import android.app.StatusBarManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Bundle

import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.window.OnBackInvokedCallback
import android.window.OnBackInvokedDispatcher
import app.oblik.data.Db
import app.oblik.data.Export
import app.oblik.ui.AnalyticsScreen
import app.oblik.ui.Bars
import app.oblik.ui.C
import app.oblik.ui.CategoriesScreen
import app.oblik.ui.HomeScreen
import app.oblik.ui.MATCH
import app.oblik.ui.Screen
import app.oblik.ui.SettingsScreen
import app.oblik.ui.WRAP
import app.oblik.ui.add
import app.oblik.ui.bars
import app.oblik.ui.dp
import app.oblik.ui.dpf
import app.oblik.ui.confirm
import app.oblik.ui.edgeToEdge
import app.oblik.ui.hbox
import app.oblik.ui.lp
import app.oblik.ui.oval
import app.oblik.ui.rippleBorderless
import app.oblik.ui.rippleOval
import app.oblik.ui.FitText
import app.oblik.ui.fit
import app.oblik.ui.text
import app.oblik.ui.toast
import app.oblik.ui.vbox
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : Activity() {
    private lateinit var content: FrameLayout
    private val screens = arrayOfNulls<Screen>(4)
    private val navIcons = arrayOfNulls<ImageView>(4)
    private val navLabels = arrayOfNulls<FitText>(4)
    private var tab = 0
    private var backCb: Any? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = vbox { setBackgroundColor(C.BG) }
        content = root.add(FrameLayout(this), lp(MATCH, 0, 1f))
        root.add(View(this).apply { setBackgroundColor(C.STROKE) }, lp(MATCH, dp(1)))
        val nav = root.add(buildNav(), lp(MATCH, WRAP))
        root.setOnApplyWindowInsetsListener { _, insets ->
            val b: Bars = insets.bars()
            content.setPadding(b.l, b.t, b.r, 0)
            nav.setPadding(b.l, 0, b.r, b.b)
            insets
        }
        setContentView(DevData.wrap(this, root))
        edgeToEdge()
        show(savedInstanceState?.getInt("tab") ?: 0, refresh = false)
    }

    override fun onResume() {
        super.onResume()
        screens[tab]?.refresh()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt("tab", tab)
    }

    private fun buildNav(): LinearLayout = hbox {
        setBackgroundColor(Color.WHITE)
        val defs = listOf(
            Triple(R.drawable.ic_home, "Головна", 0),
            Triple(R.drawable.ic_chart, "Аналітика", 1),
            Triple(0, "", -1),
            Triple(R.drawable.ic_grid, "Категорії", 2),
            Triple(R.drawable.ic_settings, "Налаштування", 3),
        )
        for ((res, label, idx) in defs) {
            if (idx < 0) {
                val cell = add(FrameLayout(context), lp(0, dp(64), 1f))
                cell.addView(ImageView(context).apply {
                    setImageResource(R.drawable.ic_add)
                    imageTintList = ColorStateList.valueOf(Color.WHITE)
                    scaleType = ImageView.ScaleType.CENTER
                    background = rippleOval(oval(C.DARK), light = true)
                    elevation = dpf(3)
                    contentDescription = getString(R.string.add_label)
                    setOnClickListener { openAdd() }
                }, FrameLayout.LayoutParams(dp(48), dp(48), Gravity.CENTER))
            } else {
                val cell = add(vbox {
                    gravity = Gravity.CENTER
                    background = rippleBorderless()
                    setOnClickListener { show(idx) }
                }, lp(0, dp(64), 1f))
                navIcons[idx] = cell.add(ImageView(context).apply { setImageResource(res) }, lp(dp(24), dp(24)))
                navLabels[idx] = cell.add(fit(label, 10f, C.TEXT2, 1, minRatio = 0.4f).apply {
                    gravity = Gravity.CENTER
                    setPadding(dp(2), 0, dp(2), 0)
                }, lp(MATCH, WRAP, t = dp(3)))
            }
        }
        // Усі підписи меню — одного розміру: найменшого з тих, що вміщаються
        addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
            val labels = navLabels.filterNotNull()
            val m = labels.minOfOrNull { it.fitted } ?: return@addOnLayoutChangeListener
            if (m > 0f) post { labels.forEach { it.cap = m } }
        }
    }

    fun show(i: Int, refresh: Boolean = true) {
        tab = i
        val sc = screens[i] ?: when (i) {
            0 -> HomeScreen(this)
            1 -> AnalyticsScreen(this)
            2 -> CategoriesScreen(this)
            else -> SettingsScreen(this)
        }.also { screens[i] = it }
        content.removeAllViews()
        content.addView(sc.view)
        if (refresh) sc.refresh()
        for (j in 0 until 4) {
            val color = if (j == i) C.TEXT else C.HINT
            navIcons[j]?.imageTintList = ColorStateList.valueOf(color)
            navLabels[j]?.setTextColor(color)
        }
        updateBack()
    }

    /** «Назад»: спершу всередині екрана (день → тиждень/місяць), далі — на Головну. */
    private fun goBack() {
        if (screens[tab]?.back() != true) show(0)
    }

    private fun updateBack() {
        if (Build.VERSION.SDK_INT < 33) return
        val cb = backCb as OnBackInvokedCallback?
        if (tab != 0 && cb == null) {
            val n = OnBackInvokedCallback { goBack() }
            onBackInvokedDispatcher.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT, n)
            backCb = n
        } else if (tab == 0 && cb != null) {
            onBackInvokedDispatcher.unregisterOnBackInvokedCallback(cb)
            backCb = null
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (tab != 0) goBack() else super.onBackPressed()
    }

    /** Довгий тап на операції в списку: підтвердити й видалити. */
    fun deleteTx(r: app.oblik.data.TxRow) {
        val sign = if (r.tx.type == app.oblik.data.Type.INCOME) "+" else "−"
        val what = "$sign${app.oblik.data.Fmt.money(r.tx.amount)} · ${r.categoryName} · ${app.oblik.data.Dates.dayMonth(r.tx.ts)}"
        confirm("Видалити операцію?", "$what\n\nЦю дію не можна скасувати.") {
            Db.get(this).deleteTx(r.tx.id)
            toast("Операцію видалено")
            screens[tab]?.refresh()
        }
    }

    fun openAdd(id: Long = 0L) {
        startActivity(Intent(this, AddTransactionActivity::class.java).putExtra(AddTransactionActivity.EXTRA_ID, id))
    }

    fun requestTile() {
        if (Build.VERSION.SDK_INT < 33) return
        val sbm = getSystemService(StatusBarManager::class.java) ?: return
        sbm.requestAddTileService(
            ComponentName(this, QuickAddTile::class.java),
            getString(R.string.tile_label),
            Icon.createWithResource(this, R.drawable.ic_tile),
            mainExecutor,
        ) { r ->
            toast(
                when (r) {
                    StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED -> "Плитку додано в шторку"
                    StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED -> "Плитка вже є у шторці"
                    StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_NOT_ADDED -> "Плитку не додано"
                    else -> "Не вдалося додати плитку — додайте її вручну"
                }
            )
        }
    }

    fun exportCsv() {
        val name = "oblik-" + SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()) + ".csv"
        val i = Intent(Intent.ACTION_CREATE_DOCUMENT)
            .addCategory(Intent.CATEGORY_OPENABLE)
            .setType("text/csv")
            .putExtra(Intent.EXTRA_TITLE, name)
        try {
            @Suppress("DEPRECATION")
            startActivityForResult(i, REQ_EXPORT)
        } catch (e: ActivityNotFoundException) {
            toast("Немає застосунку для збереження файлів")
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION")
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != REQ_EXPORT || resultCode != RESULT_OK) return
        val uri = data?.data ?: return
        try {
            contentResolver.openOutputStream(uri)?.use { it.write(Export.csv(Db.get(this)).toByteArray()) }
            toast("Файл збережено")
        } catch (e: Exception) {
            toast("Помилка експорту")
        }
    }

    @Suppress("DEPRECATION")
    fun versionName(): String = try {
        packageManager.getPackageInfo(packageName, 0).versionName ?: ""
    } catch (e: Exception) {
        ""
    }

    companion object {
        private const val REQ_EXPORT = 1
    }
}
