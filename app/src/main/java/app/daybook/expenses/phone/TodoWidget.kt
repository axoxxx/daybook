package app.daybook.expenses.phone

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import androidx.compose.ui.graphics.toArgb
import app.daybook.expenses.DaybookApp
import app.daybook.expenses.MainActivity
import app.daybook.expenses.R
import app.daybook.expenses.data.Todo
import app.daybook.expenses.logic.Now
import app.daybook.expenses.ui.paletteFor
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Pinned reminders on the home screen, then whatever is due today, each with a circle to tick it off. */
class TodoWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val pending = goAsync()
        (context.applicationContext as DaybookApp).scope.launch { try { refresh(context) } finally { pending?.finish() } }
    }

    companion object {
        private const val ROWS = 5

        suspend fun refresh(context: Context) {
            val manager = AppWidgetManager.getInstance(context) ?: return
            val me = ComponentName(context, TodoWidget::class.java)
            if (manager.getAppWidgetIds(me).isEmpty()) return
            manager.updateAppWidget(me, views(context))
        }

        /** Pinned ones first, then overdue and today's. */
        fun pick(todos: List<Todo>, today: Long): List<Todo> = todos.filter { it.done == null && (it.pinned || (it.day != null && it.day <= today)) }.sortedByDescending { it.pinned }

        suspend fun views(context: Context): RemoteViews {
            val app = context.applicationContext as DaybookApp
            val today = Now.date()
            val rows = pick(app.database.dao().todos().first(), today.toEpochDay())
            fun open(route: String, code: Int) = PendingIntent.getActivity(
                context, code, Intent(context, MainActivity::class.java).setAction(MainActivity.OPEN).putExtra(MainActivity.ROUTE, route),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            return RemoteViews(context.packageName, R.layout.widget_todos).apply {
                setInt(R.id.back, "setColorFilter", paletteFor(app.settings.now.theme, false).heroMid.toArgb())
                setOnClickPendingIntent(R.id.root, open("todos", 21))
                setOnClickPendingIntent(R.id.add, open("todo/new", 22))
                removeAllViews(R.id.list)
                val hidden = app.settings.now.lock
                setViewVisibility(R.id.empty, if (rows.isEmpty() || hidden) View.VISIBLE else View.GONE)
                setTextViewText(R.id.empty, if (hidden && rows.isNotEmpty()) "Locked. Open to see ${rows.size}." else "Nothing pinned or due today")
                if (!hidden) for (t in rows.take(ROWS)) addView(
                    R.id.list,
                    RemoteViews(context.packageName, R.layout.widget_todo_row).apply {
                        setTextViewText(R.id.title, t.title)
                        val line = Reminders.line(t, today)
                        setTextViewText(R.id.detail, line)
                        setViewVisibility(R.id.detail, if (line.isEmpty()) View.GONE else View.VISIBLE)
                        setViewVisibility(R.id.pin, if (t.pinned) View.VISIBLE else View.GONE)
                        setContentDescription(R.id.tick, "Mark ${t.title} as done")
                        setOnClickPendingIntent(
                            R.id.tick,
                            PendingIntent.getBroadcast(
                                context, t.id.hashCode(), Intent(context, ReminderReceiver::class.java).setAction(ReminderReceiver.DONE).putExtra(ReminderReceiver.TODO, t.id),
                                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                            ),
                        )
                    },
                )
            }
        }
    }
}
