package app.daybook.expenses.ui

import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.runtime.staticCompositionLocalOf

/** Pages are named by short paths such as "home", "expense/new" or "tour/<id>". */
@Stable
class Nav(val stack: SnapshotStateList<String>) {
    /** Anything opened over the page, drawn as a sheet of glass at the bottom. */
    var sheet by mutableStateOf<(@Composable () -> Unit)?>(null)

    val top get() = stack.last()
    val tab get() = stack.first()

    fun go(route: String) { if (top != route) stack.add(route) }
    fun back() { if (stack.size > 1) stack.removeAt(stack.lastIndex) else if (tab != "home") stack[0] = "home" }
    fun swap(route: String) { stack[stack.lastIndex] = route }
    fun tab(route: String) { while (stack.size > 1) stack.removeAt(stack.lastIndex); stack[0] = route }
    val canGoBack get() = stack.size > 1 || tab != "home"

    fun person(name: String) = go("person/" + Uri.encode(name))
}

val TABS = listOf("home", "history", "insights", "people", "tours")

@Composable
fun rememberNav(): Nav {
    val stack = rememberSaveable(saver = listSaver(save = { it.toList() }, restore = { it.toMutableStateList() })) { mutableStateListOf("home") }
    return androidx.compose.runtime.remember(stack) { Nav(stack) }
}

private fun List<String>.toMutableStateList() = mutableStateListOf<String>().also { it.addAll(this) }

val LocalNav = staticCompositionLocalOf<Nav> { error("No navigation") }
