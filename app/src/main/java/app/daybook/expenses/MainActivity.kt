package app.daybook.expenses

import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.toArgb
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.daybook.expenses.data.Look
import app.daybook.expenses.phone.Lock
import app.daybook.expenses.ui.DarkPalette
import app.daybook.expenses.ui.Daybook
import app.daybook.expenses.ui.DaybookTheme
import app.daybook.expenses.ui.DaybookViewModel
import app.daybook.expenses.ui.LightPalette
import app.daybook.expenses.ui.LockedScreen

class MainActivity : ComponentActivity() {
    private val vm by viewModels<DaybookViewModel> { viewModelFactory { initializer { DaybookViewModel(application) } } }
    private var request by mutableStateOf<String?>(null)
    private var locked by mutableStateOf(false)
    private var leftAt = 0L
    private val unlockScreen = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { if (it.resultCode == RESULT_OK) locked = false }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val settings = (application as DaybookApp).settings
        locked = settings.now.lock && Lock.available(this)
        if (savedInstanceState == null) handle(intent)
        setContent {
            val s by settings.state.collectAsStateWithLifecycle()
            val dark = when (s.look) { Look.LIGHT -> false; Look.DARK -> true; Look.PHONE -> isSystemInDarkTheme() }
            LaunchedEffect(dark) {
                val style = if (dark) SystemBarStyle.dark(Color.TRANSPARENT) else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                // The red light runs up behind the status bar; each page says when its icons should turn dark.
                enableEdgeToEdge(SystemBarStyle.dark(Color.TRANSPARENT), style)
                window.setBackgroundDrawable(ColorDrawable((if (dark) DarkPalette else LightPalette).page.toArgb()))
            }
            LaunchedEffect(s.lock) { if (Build.VERSION.SDK_INT >= 33) setRecentsScreenshotEnabled(!s.lock) }
            DaybookTheme(dark, s.theme) {
                if (locked) LockedScreen { unlock() } else Daybook(vm, request) { request = null }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        // Coming back within a minute, from the camera or an email, does not ask again.
        val settings = (application as DaybookApp).settings.now
        if (settings.lock && Lock.available(this) && leftAt > 0 && SystemClock.elapsedRealtime() - leftAt > 60_000) locked = true
    }

    override fun onResume() {
        super.onResume()
        if (locked) unlock()
    }

    override fun onStop() {
        super.onStop()
        leftAt = SystemClock.elapsedRealtime()
    }

    private fun unlock() = Lock.ask(this, unlockScreen::launch) { locked = false }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    private fun handle(intent: Intent?) {
        request = when (intent?.action) {
            "app.daybook.expenses.ADD" -> "expense/new"
            "app.daybook.expenses.ADD_TODO" -> "todo/new"
            OPEN -> intent.getStringExtra(ROUTE)?.takeIf { it in setOf("home", "todos", "expense/new", "todo/new") } ?: "home"
            else -> return
        }
    }

    companion object {
        const val OPEN = "app.daybook.expenses.OPEN"
        const val ROUTE = "route"
    }
}
