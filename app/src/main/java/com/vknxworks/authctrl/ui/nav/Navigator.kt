package com.vknxworks.authctrl.ui.nav

import androidx.lifecycle.Lifecycle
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
        if (shouldPop(nav.previousBackStackEntry != null, nav.currentBackStackEntry?.lifecycle?.currentState == Lifecycle.State.RESUMED)) nav.popBackStack()
    }

    companion object {
        /**
         * Whether Back may pop: there is a screen under this one, and this one has finished arriving. A second tap
         * while the previous screen still animates out popped the root and left an empty, blank tab.
         */
        fun shouldPop(hasPrevious: Boolean, currentResumed: Boolean): Boolean = hasPrevious && currentResumed
    }

    /** Back to the Codes tab, closing everything opened on top of it. */
    fun home() {
        if (!nav.popBackStack(CodesRoute, inclusive = false)) nav.navigate(CodesRoute) { launchSingleTop = true }
    }
}

val LocalNavigator = staticCompositionLocalOf<Navigator> { error("No navigator") }
