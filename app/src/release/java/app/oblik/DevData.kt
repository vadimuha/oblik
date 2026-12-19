package app.oblik

import android.app.Activity
import android.content.Context
import android.view.View
import app.oblik.data.Db

/** У release перемикача наборів даних немає: лише справжня база. */
object DevData {
    fun dbName(ctx: Context) = "oblik.db"
    fun onOpen(ctx: Context, db: Db) {}
    fun wrap(activity: Activity, content: View): View = content
}
