package com.eventstracker.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.eventstracker.ui.screens.add.AddEditEventScreen
import com.eventstracker.ui.screens.calendar.CalendarScreen
import com.eventstracker.ui.screens.favorites.FavoritesScreen
import com.eventstracker.ui.screens.home.MainScreen
import com.eventstracker.ui.screens.settings.SettingsScreen

sealed class Screen(val route: String) {
    data object Main : Screen("main")
    data object AddEvent : Screen("add_event")
    data object EditEvent : Screen("edit_event/{eventId}") {
        fun createRoute(eventId: Long) = "edit_event/$eventId"
    }
    data object Favorites : Screen("favorites")
    data object Calendar : Screen("calendar")
    data object Settings : Screen("settings")
}

@Composable
fun RemindlyNavHost(
    initialEventId: Long? = null,
    onInitialEventConsumed: () -> Unit = {}
) {
    val navController = rememberNavController()

    LaunchedEffect(initialEventId) {
        if (initialEventId != null && initialEventId > 0L) {
            navController.navigate(Screen.EditEvent.createRoute(initialEventId)) {
                launchSingleTop = true
            }
            onInitialEventConsumed()
        }
    }

    fun navigateToTopLevel(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    NavHost(
        navController = navController,
        startDestination = Screen.Main.route
    ) {
        composable(Screen.Main.route) {
            MainScreen(
                onNavigateToAddEvent = { navController.navigate(Screen.AddEvent.route) },
                onNavigateToEditEvent = { eventId ->
                    navController.navigate(Screen.EditEvent.createRoute(eventId))
                },
                onNavigateToFavorites = { navigateToTopLevel(Screen.Favorites.route) },
                onNavigateToCalendar = { navigateToTopLevel(Screen.Calendar.route) },
                onNavigateToSettings = { navigateToTopLevel(Screen.Settings.route) }
            )
        }

        composable(Screen.AddEvent.route) {
            AddEditEventScreen(
                eventId = null,
                onNavigateBack = { navController.popBackStack() }
            )
        }

        composable(
            route = Screen.EditEvent.route,
            arguments = listOf(navArgument("eventId") { type = NavType.LongType })
        ) { backStackEntry ->
            val eventId = backStackEntry.arguments?.getLong("eventId")
            AddEditEventScreen(
                eventId = eventId,
                onNavigateBack = { navController.popBackStack() }
            )
        }

        composable(Screen.Favorites.route) {
            FavoritesScreen(
                onNavigateToHome = { navigateToTopLevel(Screen.Main.route) },
                onNavigateToCalendar = { navigateToTopLevel(Screen.Calendar.route) },
                onNavigateToSettings = { navigateToTopLevel(Screen.Settings.route) },
                onNavigateToEditEvent = { eventId ->
                    navController.navigate(Screen.EditEvent.createRoute(eventId))
                }
            )
        }

        composable(Screen.Calendar.route) {
            CalendarScreen(
                onNavigateToHome = { navigateToTopLevel(Screen.Main.route) },
                onNavigateToFavorites = { navigateToTopLevel(Screen.Favorites.route) },
                onNavigateToSettings = { navigateToTopLevel(Screen.Settings.route) },
                onNavigateToEditEvent = { eventId ->
                    navController.navigate(Screen.EditEvent.createRoute(eventId))
                }
            )
        }

        composable(Screen.Settings.route) {
            SettingsScreen(
                onNavigateToHome = { navigateToTopLevel(Screen.Main.route) },
                onNavigateToFavorites = { navigateToTopLevel(Screen.Favorites.route) },
                onNavigateToCalendar = { navigateToTopLevel(Screen.Calendar.route) }
            )
        }
    }
}
