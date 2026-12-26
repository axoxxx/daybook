package app.daybook.expenses.phone

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.compose.ui.graphics.toArgb
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.edit
import app.daybook.expenses.DaybookApp
import app.daybook.expenses.MainActivity
import app.daybook.expenses.R
import app.daybook.expenses.data.SettingsState
import app.daybook.expenses.data.Todo
import app.daybook.expenses.data.newId
import app.daybook.expenses.logic.Money
import app.daybook.expenses.logic.Now
import app.daybook.expenses.logic.TIME
import app.daybook.expenses.logic.complete
import app.daybook.expenses.logic.dueName
import app.daybook.expenses.logic.loans
import app.daybook.expenses.logic.named
import app.daybook.expenses.ui.paletteFor
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * One alarm is set at a time, for whatever comes next: a to-do or the daily reminder. When it rings,
 * everything that has come due since the last check is shown and the next alarm is set, so nothing is
 * lost if the phone was off.
 */
object Reminders {
    private const val CHANNEL = "reminders"
    private const val PINNED = "pinned"
    private const val PINS = "pin"
    private const val DAILY_ID = 1
    const val BACKUP_AFTER_DAYS = 30L

    fun allowed(context: Context) = NotificationManagerCompat.from(context).areNotificationsEnabled() &&
        (Build.VERSION.SDK_INT < 33 || context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED)

    fun at(todo: Todo): LocalDateTime? {
        val day = todo.day ?: return null
        val minute = todo.minute ?: return null
        val before = todo.before ?: return null
        return LocalDate.ofEpochDay(day).atStartOfDay().plusMinutes((minute - before).toLong())
    }

    fun dailyMinute(s: SettingsState): Int? = if (s.dailyAt >= 0) s.dailyAt else if (s.backupReminder) 20 * 60 else null

    /** The first moment after [now] when something should be shown, or null. */
    fun next(now: LocalDateTime, todos: List<Todo>, s: SettingsState): LocalDateTime? {
        val daily = dailyMinute(s)?.let { m ->
            val today = now.toLocalDate().atStartOfDay().plusMinutes(m.toLong())
            if (today > now) today else today.plusDays(1)
        }
        return (todos.mapNotNull(::at).filter { it > now } + listOfNotNull(daily)).minOrNull()
    }

    suspend fun plan(context: Context) {
        val app = context.applicationContext as DaybookApp
        val alarms = context.getSystemService(AlarmManager::class.java)
        val ring = PendingIntent.getBroadcast(
            context, 0, Intent(context, ReminderReceiver::class.java).setAction(ReminderReceiver.RING),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val next = next(Now.dateTime(), app.database.dao().withReminder(), app.settings.now)
        if (next == null) return alarms.cancel(ring)
        val time = next.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        if (Build.VERSION.SDK_INT < 31 || alarms.canScheduleExactAlarms()) alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, time, ring)
        else alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, time, ring)
    }

    /** Shows everything that came due between the last check and now. */
    suspend fun ring(context: Context) {
        val app = context.applicationContext as DaybookApp
        val store = context.getSharedPreferences("reminders", Context.MODE_PRIVATE)
        val now = Now.dateTime()
        val last = store.getString("checked", null)?.let(LocalDateTime::parse)?.takeIf { it > now.minusDays(7) && it <= now } ?: now.minusMinutes(10)
        store.edit { putString("checked", now.toString()) }

        for (todo in app.database.dao().withReminder()) {
            val at = at(todo) ?: continue
            if (at > last && at <= now) showTodo(context, todo)
        }
        dailyMinute(app.settings.now)?.let { m ->
            val at = now.toLocalDate().atStartOfDay().plusMinutes(m.toLong())
            if (at > last && at <= now) dailyLines(app, now.toLocalDate()).takeIf { it.isNotEmpty() }?.let { showDaily(context, it) }
        }
        plan(context)
    }

    /** What the daily reminder says. Amounts are left out while the app is locked. */
    suspend fun dailyLines(app: DaybookApp, today: LocalDate): List<String> {
        val s = app.settings.now
        val dao = app.database.dao()
        return buildList {
            if (s.dailyAt >= 0) {
                val spent = dao.between(today.toEpochDay(), today.toEpochDay() + 1)
                add(
                    when {
                        spent.isEmpty() -> "Nothing recorded today. Add what you spent."
                        s.lock -> "${spent.size} recorded today. Anything missing?"
                        else -> "${Money.full(spent.sumOf { it.amount }, s.currency)} recorded today. Anything missing?"
                    },
                )
                for (loan in loans(dao.tabs().first())) {
                    val due = loan.entry.due?.let(LocalDate::ofEpochDay) ?: continue
                    if (loan.settled || due > today.plusDays(1)) continue
                    val sum = if (s.lock) "A loan" else Money.full(loan.left, s.currency)
                    add(if (loan.lent) "$sum from ${loan.entry.person} is due ${dueName(due, today)}." else "$sum to ${loan.entry.person} is due ${dueName(due, today)}.")
                }
            }
            if (s.backupReminder && app.backup.count() > 0 && System.currentTimeMillis() - s.lastBackup > BACKUP_AFTER_DAYS * 86_400_000L) {
                add(if (s.lastBackup == 0L) "You have not made a backup yet." else "Your last backup is over $BACKUP_AFTER_DAYS days old.")
            }
        }
    }

    private fun eventLine(e: Todo) = listOfNotNull(
        e.minute?.let { LocalDate.ofEpochDay(e.day!!).atStartOfDay().plusMinutes(it.toLong()).format(TIME) }, e.person.takeIf { it.isNotBlank() }?.let { "with ${named(it)}" }, e.place.takeIf { it.isNotBlank() }?.let { "at $it" },
    ).joinToString(", ")

    private fun builder(context: Context): NotificationCompat.Builder {
        context.getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel(CHANNEL, "Reminders", NotificationManager.IMPORTANCE_HIGH))
        return NotificationCompat.Builder(context, CHANNEL).setSmallIcon(R.drawable.ic_notification).setColor(paletteFor((context.applicationContext as DaybookApp).settings.now.theme, false).actionEnd.toArgb()).setAutoCancel(true)
    }

    private fun open(context: Context, route: String, code: Int) = PendingIntent.getActivity(
        context, code, Intent(context, MainActivity::class.java).setAction(MainActivity.OPEN).putExtra(MainActivity.ROUTE, route),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun showTodo(context: Context, todo: Todo) {
        val done = PendingIntent.getBroadcast(
            context, todo.id.hashCode(),
            Intent(context, ReminderReceiver::class.java).setAction(ReminderReceiver.DONE).putExtra(ReminderReceiver.TODO, todo.id),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        post(
            context, todo.id.hashCode(),
            builder(context).setContentTitle(todo.title).setContentText(if (todo.event) eventLine(todo) else todo.note.ifBlank { "To-do" })
                .setCategory(NotificationCompat.CATEGORY_REMINDER).setContentIntent(open(context, "todos", todo.id.hashCode()))
                .addAction(0, "Done", done),
        )
    }

    private fun act(context: Context, action: String, todo: Todo) = PendingIntent.getBroadcast(
        context, todo.id.hashCode(), Intent(context, ReminderReceiver::class.java).setAction(action).putExtra(ReminderReceiver.TODO, todo.id),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    /** When and with whom, in one line: "Tomorrow, 9:00 AM, with Rafi". */
    fun line(t: Todo, today: LocalDate) = listOfNotNull(
        t.day?.let { dueName(LocalDate.ofEpochDay(it), today).replaceFirstChar { c -> c.uppercase() } }, t.minute?.let { LocalTime.of(it / 60, it % 60).format(TIME) },
        t.person.takeIf { it.isNotBlank() }?.let { "with ${named(it)}" }, t.place.takeIf { it.isNotBlank() }?.let { "at $it" },
    ).joinToString(", ")

    /**
     * Keeps one quiet notification up for every pinned to-do, and takes down the rest. Newer versions of
     * Android let you swipe even these away, so a swipe calls [ReminderReceiver.PINS] and it comes back;
     * Unpin and Done are what remove it.
     */
    suspend fun showPins(context: Context) {
        val app = context.applicationContext as DaybookApp
        val center = NotificationManagerCompat.from(context)
        val pins = app.database.dao().pinned()
        val ids = pins.map { it.id.hashCode() }.toSet()
        context.getSystemService(NotificationManager::class.java).activeNotifications.filter { it.tag == PINS && it.id !in ids }.forEach { center.cancel(PINS, it.id) }
        if (pins.isEmpty() || !allowed(context)) return
        // Default importance keeps it on the lock screen; without a sound it never interrupts.
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(PINNED, "Pinned reminders", NotificationManager.IMPORTANCE_DEFAULT).apply { setSound(null, null); enableVibration(false); setShowBadge(false) },
        )
        val today = Now.date()
        val locked = app.settings.now.lock
        for (t in pins) {
            val text = listOf(line(t, today), t.note).filter { it.isNotBlank() }
            val n = NotificationCompat.Builder(context, PINNED).setSmallIcon(R.drawable.ic_notification).setColor(paletteFor(app.settings.now.theme, false).actionEnd.toArgb())
                .setContentTitle(t.title).setContentText(text.firstOrNull() ?: "Pinned").setStyle(NotificationCompat.BigTextStyle().bigText(text.joinToString("\n").ifEmpty { "Pinned" }))
                .setOngoing(true).setAutoCancel(false).setOnlyAlertOnce(true).setShowWhen(false).setCategory(NotificationCompat.CATEGORY_REMINDER)
                .setVisibility(if (locked) NotificationCompat.VISIBILITY_PRIVATE else NotificationCompat.VISIBILITY_PUBLIC)
                .setContentIntent(open(context, "todos", t.id.hashCode())).setDeleteIntent(act(context, ReminderReceiver.PINS, t))
                .addAction(0, "Done", act(context, ReminderReceiver.DONE, t)).addAction(0, "Unpin", act(context, ReminderReceiver.UNPIN, t))
            try { center.notify(PINS, t.id.hashCode(), n.build()) } catch (_: SecurityException) { }
        }
    }

    private fun showDaily(context: Context, lines: List<String>) = post(
        context, DAILY_ID,
        builder(context).setContentTitle("Daybook").setContentText(lines.first())
            .setStyle(NotificationCompat.BigTextStyle().bigText(lines.joinToString("\n"))).setContentIntent(open(context, "home", DAILY_ID)),
    )

    private fun post(context: Context, id: Int, n: NotificationCompat.Builder) {
        if (!allowed(context)) return
        try { NotificationManagerCompat.from(context).notify(id, n.build()) } catch (_: SecurityException) { }
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as DaybookApp
        val pending = goAsync()
        app.scope.launch {
            try {
                val id = intent.getStringExtra(TODO).orEmpty()
                if (intent.action == DONE) {
                    app.database.dao().todo(id)?.takeIf { it.done == null }?.let { t ->
                        complete(t, System.currentTimeMillis(), Now.date(), ::newId).forEach { app.database.dao().save(it) }
                    }
                    NotificationManagerCompat.from(context).cancel(id.hashCode())
                } else if (intent.action == UNPIN) app.database.dao().todo(id)?.let { app.database.dao().save(it.copy(pinned = false)) }
                else if (intent.action != PINS) Reminders.ring(context) // the alarm, a restart, a new time zone or an app update
                Reminders.showPins(context)
                TodoWidget.refresh(context)
            } finally {
                pending?.finish()
            }
        }
    }

    companion object {
        const val RING = "app.daybook.expenses.RING"
        const val DONE = "app.daybook.expenses.DONE"
        const val UNPIN = "app.daybook.expenses.UNPIN"
        const val PINS = "app.daybook.expenses.PINS"
        const val TODO = "todo"
    }
}
