package com.vknxworks.authctrl.ui.nav

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController

/** One place that knows where things open. */
class Navigator(val nav: NavHostController) {

    fun navigate(route: Any) = nav.navigate(route) { launchSingleTop = true }

    /** Switches to a tab ([CodesRoute] or [VaultRoute]) the way the tab bar does. */
    fun tab(route: Any) = nav.navigate(route) {
        popUpTo(nav.graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }

    fun back() {
        nav.popBackStack()
    }

    /** Back to the Codes tab, closing everything opened on top of it. */
    fun home() {
        if (!nav.popBackStack(CodesRoute, inclusive = false)) nav.navigate(CodesRoute) { launchSingleTop = true }
    }
}

val LocalNavigator = staticCompositionLocalOf<Navigator> { error("No navigator") }
