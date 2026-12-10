package com.nikhil914.cashback.app

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.nikhil914.cashback.app.screens.BillsScreen
import com.nikhil914.cashback.app.screens.CardEditScreen
import com.nikhil914.cashback.app.screens.CardsScreen
import com.nikhil914.cashback.app.screens.CatalogCardScreen
import com.nikhil914.cashback.app.screens.ConfirmRulesScreen
import com.nikhil914.cashback.app.screens.HomeScreen
import com.nikhil914.cashback.app.screens.MoreScreen
import com.nikhil914.cashback.app.screens.OffersScreen
import com.nikhil914.cashback.app.screens.OnboardingScreen
import com.nikhil914.cashback.app.screens.PlanScreen
import com.nikhil914.cashback.app.screens.ReviewScreen
import com.nikhil914.cashback.app.screens.SettingsScreen
import com.nikhil914.cashback.app.screens.TransactionEditScreen
import com.nikhil914.cashback.app.screens.TransactionsScreen
import com.nikhil914.cashback.app.screens.WakeLogScreen
import com.nikhil914.cashback.app.screens.WhichCardScreen

object Routes {
    const val HOME = "home"
    const val WHICH = "which"
    const val TXNS = "txns"
    const val BILLS = "bills"
    const val MORE = "more"
    const val CARDS = "cards"
    const val OFFERS = "offers"
    const val PLAN = "plan"
    const val SETTINGS = "settings"
    const val WAKES = "wakes"
    const val REVIEW = "review"
    const val ONBOARDING = "onboarding"
    fun cardEdit(id: Long) = "card/$id"
    fun catalogCard(id: String) = "catalog/$id"
    fun confirmRules(id: String) = "confirm/$id"
    fun txn(id: Long) = "txn/$id"
}

private data class Tab(val route: String, val label: Int, val icon: ImageVector)

private val tabs = listOf(
    Tab(Routes.HOME, R.string.tab_home, Icons.Filled.Home),
    Tab(Routes.WHICH, R.string.tab_which, Icons.Filled.Search),
    Tab(Routes.TXNS, R.string.tab_transactions, Icons.AutoMirrored.Filled.List),
    Tab(Routes.BILLS, R.string.tab_bills, Icons.Filled.DateRange),
    Tab(Routes.MORE, R.string.tab_more, Icons.Filled.Menu),
)

@Composable
fun AppRoot(vm: MainViewModel = hiltViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    val nav = rememberNavController()
    if (!state.loaded) return
    val start = remember { if (state.onboarded) Routes.HOME else Routes.ONBOARDING }
    val backStack by nav.currentBackStackEntryAsState()
    val route = backStack?.destination?.route
    Scaffold(
        bottomBar = {
            if (route in tabs.map { it.route }) {
                NavigationBar {
                    tabs.forEach { t ->
                        NavigationBarItem(
                            selected = route == t.route,
                            onClick = { nav.navigateTab(t.route) },
                            icon = { Icon(t.icon, contentDescription = null) },
                            label = { Text(stringResource(t.label)) },
                        )
                    }
                }
            }
        },
    ) { padding ->
        NavHost(nav, startDestination = start, modifier = Modifier.padding(padding)) {
            composable(Routes.ONBOARDING) {
                OnboardingScreen(onDone = { nav.navigate(Routes.HOME) { popUpTo(Routes.ONBOARDING) { inclusive = true } } })
            }
            composable(Routes.HOME) { HomeScreen(nav) }
            composable(Routes.WHICH) { WhichCardScreen() }
            composable(Routes.TXNS) { TransactionsScreen(nav) }
            composable(Routes.BILLS) { BillsScreen(nav) }
            composable(Routes.MORE) { MoreScreen(nav) }
            composable(Routes.CARDS) { CardsScreen(nav) }
            composable(Routes.OFFERS) { OffersScreen(nav) }
            composable(Routes.PLAN) { PlanScreen(nav) }
            composable(Routes.SETTINGS) { SettingsScreen(nav) }
            composable(Routes.WAKES) { WakeLogScreen(nav) }
            composable(Routes.REVIEW) { ReviewScreen(nav) }
            composable("card/{id}", arguments = listOf(navArgument("id") { type = NavType.LongType })) {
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
    }
}

fun NavHostController.navigateTab(route: String) {
    navigate(route) {
        popUpTo(Routes.HOME) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}
