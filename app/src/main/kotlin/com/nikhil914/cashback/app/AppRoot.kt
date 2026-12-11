package com.nikhil914.cashback.app

import android.net.Uri
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.Receipt
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.nikhil914.cashback.app.screens.AskScreen
import com.nikhil914.cashback.app.screens.BillsScreen
import com.nikhil914.cashback.app.screens.CardDetailScreen
import com.nikhil914.cashback.app.screens.CardEditScreen
import com.nikhil914.cashback.app.screens.CardsScreen
import com.nikhil914.cashback.app.screens.CatalogBrowserScreen
import com.nikhil914.cashback.app.screens.CatalogCardScreen
import com.nikhil914.cashback.app.screens.ConfirmRulesScreen
import com.nikhil914.cashback.app.screens.DesignGalleryScreen
import com.nikhil914.cashback.app.screens.NowScreen
import com.nikhil914.cashback.app.screens.OffersScreen
import com.nikhil914.cashback.app.screens.OnboardingScreen
import com.nikhil914.cashback.app.screens.PlanScreen
import com.nikhil914.cashback.app.screens.ReviewScreen
import com.nikhil914.cashback.app.screens.SettingsScreen
import com.nikhil914.cashback.app.screens.SpendScreen
import com.nikhil914.cashback.app.screens.TransactionEditScreen
import com.nikhil914.cashback.app.screens.WakeLogScreen
import com.nikhil914.cashback.app.screens.WhichCardSheet
import com.nikhil914.cashback.app.ui.LocalReduceMotion
import com.nikhil914.cashback.app.update.UpdatePrompt
import com.nikhil914.cashback.app.update.UpdateViewModel
import com.nikhil914.cashback.app.ui.design.Cb
import com.nikhil914.cashback.app.ui.design.CbType
import com.nikhil914.cashback.app.ui.design.ConfirmMoment
import com.nikhil914.cashback.app.ui.design.ConfirmState
import com.nikhil914.cashback.app.ui.design.LocalConfirm
import com.nikhil914.cashback.engine.model.Category

object Routes {
    const val HOME = "home"
    const val TXNS = "txns"
    const val BILLS = "bills"
    const val CARDS = "cards"
    const val CATALOG = "catalog"
    const val OFFERS = "offers"
    const val PLAN = "plan"
    const val ASK = "ask"
    const val SETTINGS = "settings"
    const val WAKES = "wakes"
    const val REVIEW = "review"
    const val ONBOARDING = "onboarding"
    const val GALLERY = "gallery"
    fun cardDetail(id: Long) = "card/$id"
    fun cardEdit(id: Long) = "cardedit/$id"
    fun catalogCard(id: String) = "catalog/$id"
    fun confirmRules(id: String) = "confirm/$id"
    fun txn(id: Long) = "txn/$id"
}

/** A request to show the Which card sheet. [fromApp] is false for the widget, tile and shortcuts. */
data class WhichRequest(val category: Category?, val fromApp: Boolean)

@Stable
class AppActions {
    var which by mutableStateOf<WhichRequest?>(null)
    var quickAdd by mutableStateOf(false)
    fun openWhich(category: Category?) {
        which = WhichRequest(category, fromApp = true)
    }
}

val LocalAppActions = staticCompositionLocalOf { AppActions() }

private data class Tab(val route: String, val label: Int, val icon: ImageVector)

private val tabs = listOf(
    Tab(Routes.HOME, R.string.tab_now, Icons.Filled.Bolt),
    Tab(Routes.TXNS, R.string.tab_spend, Icons.Filled.Receipt),
    Tab(Routes.BILLS, R.string.tab_bills, Icons.Filled.CalendarMonth),
    Tab(Routes.CARDS, R.string.tab_cards, Icons.Filled.CreditCard),
)

@Composable
fun AppRoot(
    link: Uri?,
    onLinkHandled: () -> Unit,
    vm: MainViewModel = hiltViewModel(),
    updates: UpdateViewModel = hiltViewModel(),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val nav = rememberNavController()
    val actions = remember { AppActions() }
    val confirm = remember { ConfirmState() }
    if (!state.loaded) return
    LaunchedEffect(state.onboarded) { if (state.onboarded) updates.checkOnOpen() }
    val start = remember { if (state.onboarded) Routes.HOME else Routes.ONBOARDING }
    val backStack by nav.currentBackStackEntryAsState()
    val route = backStack?.destination?.route

    LaunchedEffect(link, route != null) {
        val uri = link ?: return@LaunchedEffect
        if (route == null) return@LaunchedEffect
        if (uri.host == "update") updates.checkNow() else handleLink(uri, nav, actions)
        onLinkHandled()
    }

    val reduce = LocalReduceMotion.current
    val slide = with(LocalDensity.current) { 8.dp.roundToPx() }
    val enter: EnterTransition = if (reduce) EnterTransition.None else fadeIn(tween(200)) + slideInVertically(tween(200)) { slide }
    val exit: ExitTransition = if (reduce) ExitTransition.None else fadeOut(tween(120))

    CompositionLocalProvider(LocalAppActions provides actions, LocalConfirm provides confirm) {
        Scaffold(
            containerColor = Cb.colors.background,
            bottomBar = {
                if (route in tabs.map { it.route }) {
                    NavigationBar(containerColor = Cb.colors.surface1) {
                        tabs.forEach { t ->
                            NavigationBarItem(
                                selected = route == t.route,
                                onClick = { nav.navigateTab(t.route) },
                                icon = { Icon(t.icon, contentDescription = null) },
                                label = { Text(stringResource(t.label), style = CbType.label) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = Cb.colors.onAction,
                                    indicatorColor = Cb.colors.action,
                                    selectedTextColor = Cb.colors.textPrimary,
                                    unselectedIconColor = Cb.colors.textSecondary,
                                    unselectedTextColor = Cb.colors.textSecondary,
                                ),
                            )
                        }
                    }
                }
            },
        ) { padding ->
            Box(Modifier.fillMaxSize().padding(padding)) {
                NavHost(
                    nav,
                    startDestination = start,
                    enterTransition = { enter },
                    exitTransition = { exit },
                    popEnterTransition = { enter },
                    popExitTransition = { exit },
                ) {
                    composable(Routes.ONBOARDING) {
                        OnboardingScreen(onDone = {
                            if (nav.previousBackStackEntry != null) nav.popBackStack() else nav.navigate(Routes.HOME) { popUpTo(Routes.ONBOARDING) { inclusive = true } }
                        })
                    }
                    composable(Routes.HOME) { NowScreen(nav) }
                    composable(Routes.TXNS) { SpendScreen(nav) }
                    composable(Routes.BILLS) { BillsScreen(nav) }
                    composable(Routes.CARDS) { CardsScreen(nav) }
                    composable(Routes.CATALOG) { CatalogBrowserScreen(nav) }
                    composable(Routes.OFFERS) { OffersScreen(nav) }
                    composable(Routes.PLAN) { PlanScreen(nav) }
                    composable(Routes.ASK) { AskScreen(nav) }
                    composable(Routes.SETTINGS) { SettingsScreen(nav) }
                    composable(Routes.WAKES) { WakeLogScreen(nav) }
                    composable(Routes.REVIEW) { ReviewScreen(nav) }
                    composable(Routes.GALLERY) { DesignGalleryScreen() }
                    composable("card/{id}", arguments = listOf(navArgument("id") { type = NavType.LongType })) {
                        CardDetailScreen(nav, it.arguments?.getLong("id") ?: 0L)
                    }
                    composable("cardedit/{id}", arguments = listOf(navArgument("id") { type = NavType.LongType })) {
                        CardEditScreen(nav, it.arguments?.getLong("id") ?: 0L)
                    }
                    composable("catalog/{id}", arguments = listOf(navArgument("id") { type = NavType.StringType })) {
                        CatalogCardScreen(nav, it.arguments?.getString("id").orEmpty())
                    }
                    composable("confirm/{id}", arguments = listOf(navArgument("id") { type = NavType.StringType })) {
                        ConfirmRulesScreen(nav, it.arguments?.getString("id").orEmpty())
                    }
                    composable("txn/{id}", arguments = listOf(navArgument("id") { type = NavType.LongType })) {
                        TransactionEditScreen(nav, it.arguments?.getLong("id") ?: 0L)
                    }
                }
                ConfirmMoment(confirm, Modifier.align(Alignment.BottomCenter))
            }
        }
        UpdatePrompt(updates)
        actions.which?.let { req ->
            WhichCardSheet(req, nav, onDismiss = { actions.which = null })
        }
    }
}

private fun handleLink(uri: Uri, nav: NavHostController, actions: AppActions) {
    if (uri.scheme != "cashback") return
    when (uri.host) {
        "which" -> {
            val c = uri.getQueryParameter("category")?.let { runCatching { Category.valueOf(it) }.getOrNull() }
            actions.which = WhichRequest(c, fromApp = false)
        }
        "add" -> {
            nav.navigateTab(Routes.TXNS)
            actions.quickAdd = true
        }
        "bills" -> nav.navigateTab(Routes.BILLS)
        "spend" -> nav.navigateTab(Routes.TXNS)
        "cards" -> nav.navigateTab(Routes.CARDS)
        "plan" -> nav.navigate(Routes.PLAN) { launchSingleTop = true }
        "offers" -> nav.navigate(Routes.OFFERS) { launchSingleTop = true }
        "txn" -> uri.lastPathSegment?.toLongOrNull()?.let { nav.navigate(Routes.txn(it)) }
    }
}

fun NavHostController.navigateTab(route: String) {
    navigate(route) {
        popUpTo(Routes.HOME) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}
