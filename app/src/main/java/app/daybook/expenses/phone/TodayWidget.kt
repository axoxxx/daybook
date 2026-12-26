package app.daybook.expenses.phone

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import app.daybook.expenses.DaybookApp
import app.daybook.expenses.MainActivity
import app.daybook.expenses.R
import app.daybook.expenses.ui.paletteFor
import androidx.compose.ui.graphics.toArgb
import app.daybook.expenses.logic.MONTH
import app.daybook.expenses.logic.Money
import app.daybook.expenses.logic.Now
import kotlinx.coroutines.launch

/** Today's total and an Add button on the home screen. */
class TodayWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val pending = goAsync()
        (context.applicationContext as DaybookApp).scope.launch { try { refresh(context) } finally { pending?.finish() } }
    }

    companion object {
        suspend fun refresh(context: Context) {
            val manager = AppWidgetManager.getInstance(context) ?: return
            val me = ComponentName(context, TodayWidget::class.java)
            if (manager.getAppWidgetIds(me).isEmpty()) return
            manager.updateAppWidget(me, views(context))
        }

        suspend fun views(context: Context): RemoteViews {
            val app = context.applicationContext as DaybookApp
            val s = app.settings.now
            val today = Now.date()
            val month = app.database.dao().between(today.withDayOfMonth(1).toEpochDay(), today.toEpochDay() + 1)
            fun open(route: String, code: Int) = PendingIntent.getActivity(
                context, code, Intent(context, MainActivity::class.java).setAction(MainActivity.OPEN).putExtra(MainActivity.ROUTE, route),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            return RemoteViews(context.packageName, R.layout.widget_today).apply {
                setInt(R.id.back, "setColorFilter", paletteFor(s.theme, false).heroMid.toArgb())
                // With the app lock on, the home screen shows no amounts.
                setTextViewText(R.id.amount, if (s.lock) "Locked" else Money.full(month.filter { it.day == today.toEpochDay() }.sumOf { it.amount }, s.currency))
                setTextViewText(R.id.month, if (s.lock) "Open to see" else Money.rounded(month.sumOf { it.amount }, s.currency) + " in " + today.format(MONTH))
                setOnClickPendingIntent(R.id.root, open("home", 11))
                setOnClickPendingIntent(R.id.add, open("expense/new", 12))
            }
        }
    }
}
