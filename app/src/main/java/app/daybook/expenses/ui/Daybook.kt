package app.daybook.expenses.ui

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.daybook.expenses.R
import kotlinx.coroutines.flow.collectLatest

private class Tab(val route: String, val label: String, @param:DrawableRes val icon: Int, @param:DrawableRes val on: Int)

private val tabs = listOf(
    Tab("home", "Home", R.drawable.ic_nav_home, R.drawable.ic_nav_home_on),
    Tab("history", "History", R.drawable.ic_nav_history, R.drawable.ic_nav_history_on),
    Tab("insights", "Insights", R.drawable.ic_nav_insights, R.drawable.ic_nav_insights_on),
    Tab("people", "People", R.drawable.ic_nav_people, R.drawable.ic_nav_people_on),
    Tab("tours", "Tours", R.drawable.ic_nav_tours, R.drawable.ic_nav_tours_on),
)

/** The whole app. [requests] are pages asked for from outside: the widget, a reminder or a shortcut. */
@Composable
fun Daybook(vm: DaybookViewModel, requests: String?, onRequestDone: () -> Unit) {
    val p = LocalPalette.current
    val nav = rememberNav()
    val snackbar = remember { SnackbarHostState() }
    val pages = rememberSaveableStateHolder()
    val backdrop = rememberBackdrop()
    KeepGlassFresh()
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current

    LaunchedEffect(requests) {
        if (requests == null) return@LaunchedEffect
        nav.sheet = null
        if (requests in TABS) nav.tab(requests) else { nav.tab("home"); nav.go(requests) }
        onRequestDone()
    }
    LaunchedEffect(Unit) {
        vm.messages.collectLatest { m ->
            val result = snackbar.showSnackbar(m.text, m.action, duration = if (m.action == null && m.text.length < 60) SnackbarDuration.Short else SnackbarDuration.Long)
            if (result == SnackbarResult.ActionPerformed) m.onAction()
        }
    }
    // A message left over from the last page must not cover the Save button of this one.
    LaunchedEffect(nav.top) { if (nav.top.isForm()) snackbar.currentSnackbarData?.dismiss() }
    // A closed page forgets what was typed in it.
    val opened = remember { HashSet<String>() }
    LaunchedEffect(nav.stack.toList()) {
        val live = nav.stack.mapIndexed { i, r -> "$i:$r" }.toSet() + TABS.map { "0:$it" }
        (opened - live).forEach { pages.removeState(it); opened.remove(it) }
        opened.addAll(live)
    }

    val busy = vm.refreshing.collectAsStateWithLifecycle()
    val settings = vm.settings.collectAsStateWithLifecycle()
    val refresh = remember(vm) { Refresh(busy, derivedStateOf { settings.value.currency.symbol.trim() }, vm::refresh) }
    CompositionLocalProvider(LocalNav provides nav, LocalBackdrop provides backdrop, LocalRefresh provides refresh) {
        Box(Modifier.fillMaxSize().background(p.page)) {
            Box(Modifier.fillMaxSize().then(if (nav.sheet != null) Modifier.clearAndSetSemantics { } else Modifier)) {
                Box(Modifier.fillMaxSize().backdropSource(backdrop).background(p.page)) {
                    AnimatedContent(
                        nav.stack.size to nav.top, label = "page",
                        transitionSpec = {
                            val deeper = targetState.first - initialState.first
                            when {
                                deeper > 0 && targetState.second.isForm() -> (slideInVertically(tween(300)) { it / 8 } + fadeIn(tween(200))) togetherWith fadeOut(tween(140))
                                deeper > 0 -> (slideInHorizontally(tween(300)) { it / 6 } + fadeIn(tween(200))) togetherWith fadeOut(tween(140))
                                deeper < 0 && initialState.second.isForm() -> fadeIn(tween(200)) togetherWith (slideOutVertically(tween(240)) { it / 8 } + fadeOut(tween(160)))
                                deeper < 0 -> fadeIn(tween(200)) togetherWith (slideOutHorizontally(tween(240)) { it / 6 } + fadeOut(tween(160)))
                                else -> fadeIn(tween(200)) togetherWith fadeOut(tween(120))
                            }
                        },
                    ) { (depth, route) -> pages.SaveableStateProvider("${depth - 1}:$route") { Route(vm, route) } }
                }
                if (!nav.top.isForm()) TabBar(nav)
                Box(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = if (nav.top.isForm()) 76.dp else 88.dp)) {
                    SnackbarHost(snackbar) { Snackbar(it, Modifier.padding(horizontal = 14.dp), shape = CardShape) }
                }
            }
            Sheet(nav)
        }
    }
    LaunchedEffect(nav.top, nav.sheet) { focus.clearFocus(); keyboard?.hide() }

    val filter by vm.filter.collectAsStateWithLifecycle()
    BackHandler(nav.canGoBack) { nav.back() }
    BackHandler(nav.top == "history" && filter.active) { vm.setFilter { Filter() } }
    BackHandler(nav.sheet != null) { nav.sheet = null }
}

/** Pages with a Save button at the bottom, where the tab bar steps aside. */
private fun String.isForm() = endsWith("/edit") || contains("/new") || startsWith("expense/") || startsWith("income/") || startsWith("todo/") || startsWith("event/") || startsWith("tourcost/")

@Composable
private fun Route(vm: DaybookViewModel, route: String) {
    val parts = route.split('/')
    val id = parts.getOrNull(1).orEmpty()
    val third = parts.getOrNull(2)
    when (parts[0]) {
        "home" -> HomeScreen(vm)
        "history" -> HistoryScreen(vm)
        "insights" -> InsightsScreen(vm)
        "people" -> PeopleScreen(vm)
        "tours" -> ToursScreen(vm)
        "expense" -> ExpenseEntry(vm, id.takeIf { it != "new" }, third)
        "income" -> IncomeEntry(vm, id.takeIf { it != "new" })
        "incomes" -> IncomesScreen(vm)
        "person" -> PersonScreen(vm, Uri.decode(id))
        "balance" -> BalanceScreen(vm)
        "budgets" -> BudgetsScreen(vm)
        "loans" -> LoansScreen(vm)
        "loan" -> if (id == "new") LoanEntry(vm, lent = third == "lent", person = parts.getOrNull(3)?.let(Uri::decode).orEmpty()) else LoanScreen(vm, id)
        "goals" -> GoalsScreen(vm)
        "goal" -> if (id == "new") GoalEntry(vm) else GoalScreen(vm, id)
        "investments" -> InvestmentsScreen(vm)
        "investment" -> if (id == "new") InvestmentEntry(vm) else InvestmentScreen(vm, id)
        "family" -> FamilyScreen(vm)
        "todos" -> TodosScreen(vm)
        "todo" -> TodoEntry(vm, id.takeIf { it != "new" }, third?.toLongOrNull(), false, "")
        "event" -> if (third == "card") CardScreen(vm, id) else TodoEntry(vm, id.takeIf { it != "new" }, third?.toLongOrNull(), true, parts.getOrNull(3)?.let(Uri::decode).orEmpty())
        "tour" -> if (id == "new" || third == "edit") TourEntry(vm, id.takeIf { it != "new" }) else TourScreen(vm, id)
        "tourcost" -> if (third != null) TourCostEntry(vm, tourId = id, personal = parts.getOrNull(3) == "personal", id = null) else TourCostEntry(vm, null, false, id)
        "settings" -> SettingsScreen(vm)
        "backup" -> BackupScreen(vm)
        "types" -> TypesScreen(vm)
        else -> HomeScreen(vm)
    }
}

/** Floating glass, with a lens that slides under the tab you are on. */
@Composable
private fun BoxScope.TabBar(nav: Nav) {
    val p = LocalPalette.current
    val narrow = LocalConfiguration.current.run { screenWidthDp / fontScale } < 340
    Row(
        Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().padding(start = 14.dp, end = 14.dp, bottom = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(9.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        BoxWithConstraints(Modifier.weight(1f).height(66.dp).glass(33.dp)) {
            val each = (maxWidth - 10.dp) / tabs.size
            val at by animateDpAsState(5.dp + each * tabs.indexOfFirst { it.route == nav.tab }.coerceAtLeast(0), spring(dampingRatio = .72f, stiffness = 420f), label = "lens")
            Box(
                Modifier.offset(x = at, y = 5.dp).size(each, 56.dp).clip(CircleShape).background(if (p.dark) Color.White.copy(alpha = .13f) else p.actionTop.copy(alpha = .13f))
                    .drawBehind { polish(size.height / 2, p, .7f) },
            )
            Row(Modifier.fillMaxSize().padding(horizontal = 5.dp)) {
                tabs.forEach { t ->
                    val on = nav.tab == t.route
                    val color = if (on) p.accent else p.ink.copy(alpha = .78f)
                    Column(
                        Modifier.weight(1f).fillMaxHeight().clip(CircleShape).selectable(on, remember { MutableInteractionSource() }, null, role = Role.Tab) { nav.tab(t.route) }.semantics { if (narrow) contentDescription = t.label },
                        verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically), horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Glyph(if (on) t.on else t.icon, color, if (narrow) 25.dp else 23.dp)
                        if (!narrow) BasicText(t.label, style = Type.tick.copy(color = color), maxLines = 1, softWrap = false, autoSize = TextAutoSize.StepBased(8.sp, 11.sp, .5.sp))
                    }
                }
            }
        }
        Box(
            Modifier.size(66.dp).press(sink = .92f, label = "Add expense") { nav.go("expense/new") }.glass(33.dp, body = p.actionEnd.copy(alpha = .84f))
                .background(Brush.verticalGradient(listOf(p.actionTop.copy(alpha = .75f), Color.Transparent)), CircleShape),
            contentAlignment = Alignment.Center,
        ) { Glyph(R.drawable.ic_plus, Color.White, 27.dp, "Add expense") }
    }
}

@Composable
private fun BoxScope.Sheet(nav: Nav) {
    val p = LocalPalette.current
    val open = nav.sheet != null
    // Keeps the last content while it slides away.
    var shown by remember { mutableStateOf<(@Composable () -> Unit)?>(null) }
    LaunchedEffect(nav.sheet) { nav.sheet?.let { shown = it } }
    val up by animateFloatAsState(if (open) 1f else 0f, spring(dampingRatio = .9f, stiffness = 420f), label = "sheet") { if (it == 0f) shown = null }
    if (up == 0f && !open) return
    var pulled by remember(open) { mutableFloatStateOf(0f) }
    Box(Modifier.fillMaxSize().graphicsLayer { alpha = up.coerceIn(0f, 1f) }.background(Color.Black.copy(alpha = if (p.dark) .5f else .28f)).clickable(remember { MutableInteractionSource() }, null, onClickLabel = "Close") { nav.sheet = null })
    Column(
        Modifier.align(Alignment.BottomCenter).imePadding().navigationBarsPadding().padding(horizontal = 10.dp, vertical = 10.dp).fillMaxWidth()
            .graphicsLayer { translationY = (1f - up) * (size.height + 80.dp.toPx()) + pulled }
            .glass(34.dp, body = p.sheet.copy(alpha = if (p.dark) .84f else .90f), blur = 22.dp)
            .clickable(remember { MutableInteractionSource() }, null) { }
            .draggable(
                rememberDraggableState { pulled = (pulled + it).coerceAtLeast(0f) }, Orientation.Vertical,
                onDragStopped = { v -> if (pulled > 260f || v > 1600f) nav.sheet = null else pulled = 0f },
            ),
    ) {
        Box(Modifier.align(Alignment.CenterHorizontally).padding(top = 9.dp, bottom = 12.dp).size(38.dp, 5.dp).clip(CircleShape).background(p.ink3.copy(alpha = .6f)))
        (nav.sheet ?: shown)?.invoke()
        Spacer(Modifier.height(18.dp))
    }
}
