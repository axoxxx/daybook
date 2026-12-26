package app.daybook.expenses

import android.app.Application
import app.daybook.expenses.backup.Backup
import app.daybook.expenses.data.DaybookDatabase
import app.daybook.expenses.data.Settings
import app.daybook.expenses.data.Types
import app.daybook.expenses.data.toType
import app.daybook.expenses.phone.Reminders
import app.daybook.expenses.phone.TodayWidget
import app.daybook.expenses.phone.TodoWidget
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.launch

class DaybookApp : Application() {
    val database by lazy { DaybookDatabase.open(this) }
    val settings by lazy { Settings(this) }
    val backup by lazy { Backup(this, database, settings) }
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @OptIn(FlowPreview::class)
    override fun onCreate() {
        super.onCreate()
        // Made here, on the main thread and before anything else runs. A screen that was already being drawn when
        // another thread made this list would not be allowed to read it, and the app would stop.
        Types.custom = emptyList()
        scope.launch { database.dao().customTypes().collect { list -> Types.custom = list.map { it.toType() } } }
        scope.launch { combine(database.dao().allDayTotals(), settings.state) { _, _ -> }.debounce(300).collect { TodayWidget.refresh(this@DaybookApp) } }
        scope.launch { combine(database.dao().todos(), settings.state) { _, _ -> }.debounce(300).collect { Reminders.plan(this@DaybookApp); Reminders.showPins(this@DaybookApp); TodoWidget.refresh(this@DaybookApp) } }
    }

    /** Draws the widgets and pinned reminders again and sets the next alarm. */
    suspend fun redraw() { Reminders.plan(this); Reminders.showPins(this); TodayWidget.refresh(this); TodoWidget.refresh(this) }
}
