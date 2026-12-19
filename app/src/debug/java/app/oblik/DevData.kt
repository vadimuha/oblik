package app.oblik

import android.app.Activity
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import app.oblik.data.Db
import app.oblik.ui.bars

/**
 * DEBUG ONLY (src/debug): перемикач наборів даних для перевірки UI.
 * Кожен набір — окрема база dev-<стан>.db; «Real» — справжня oblik.db, її не чіпаємо.
 * Тап — переключити; довгий тап на активному — перезаповнити набір заново.
 */
object DevData {
    private val STATES = listOf("real", "demo", "worst", "empty", "one", "1000")
    private val LABELS = listOf("Real", "Demo", "Worst", "Empty", "One", "1000")

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("dev_data", Context.MODE_PRIVATE)
    private fun state(ctx: Context) = prefs(ctx).getString("state", "real") ?: "real"

    fun dbName(ctx: Context): String = state(ctx).let { if (it == "real") "oblik.db" else "dev-$it.db" }

    fun onOpen(ctx: Context, db: Db) {
        val s = state(ctx)
        if (s == "real" || prefs(ctx).getBoolean("seeded-$s", false)) return
        Fixtures.seed(s, db)
        prefs(ctx).edit().putBoolean("seeded-$s", true).commit()
    }

    fun wrap(activity: Activity, content: View): View {
        val d = activity.resources.displayMetrics.density
        fun px(v: Int) = (v * d + 0.5f).toInt()
        val frame = FrameLayout(activity)
        frame.addView(content, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))

        val cur = state(activity)
        val bar = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            background = GradientDrawable().apply { setColor(0xFFE3E5E9.toInt()); cornerRadius = px(16).toFloat() }
            setPadding(px(3), px(3), px(3), px(3))
            elevation = px(6).toFloat()
        }
        STATES.forEachIndexed { i, s ->
            val on = s == cur
            bar.addView(TextView(activity).apply {
                text = LABELS[i]
                textSize = 11f
                setTextColor(if (on) 0xFF111111.toInt() else 0xFF6B6B6B.toInt())
                setPadding(px(8), px(5), px(8), px(5))
                if (on) background = GradientDrawable().apply { setColor(Color.WHITE); cornerRadius = px(13).toFloat() }
                setOnClickListener {
                    if (!on) {
                        prefs(activity).edit().putString("state", s).commit()
                        Db.reset()
                        activity.recreate()
                    }
                }
                setOnLongClickListener {
                    if (on && s != "real") {
                        Db.reset()
                        activity.deleteDatabase("dev-$s.db")
                        prefs(activity).edit().remove("seeded-$s").commit()
                        Toast.makeText(activity, "Набір «${LABELS[i]}» перезаповнено", Toast.LENGTH_SHORT).show()
                        activity.recreate()
                    }
                    true
                }
            })
        }
        frame.addView(bar, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
            Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL))
        bar.setOnApplyWindowInsetsListener { v, insets ->
            (v.layoutParams as ViewGroup.MarginLayoutParams).bottomMargin = insets.bars().b + px(74)
            v.requestLayout()
            insets
        }
        return frame
    }
}
