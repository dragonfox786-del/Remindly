package com.eventstracker.ui.navigation

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.eventstracker.ui.components.BottomNavigationBar
import com.eventstracker.ui.components.RemindlyMotion
import com.eventstracker.ui.components.rememberAnimationsEnabled
import com.eventstracker.ui.components.DockVisibility
import com.eventstracker.ui.components.LocalDockVisibility
import com.eventstracker.ui.screens.add.AddEditEventScreen
import com.eventstracker.ui.screens.calendar.CalendarScreen
import com.eventstracker.ui.screens.favorites.FavoritesScreen
import com.eventstracker.ui.screens.home.MainScreen
import com.eventstracker.ui.screens.importpreview.ImportPreviewScreen
import com.eventstracker.ui.screens.onboarding.OnboardingScreen
import com.eventstracker.ui.screens.settings.SettingsScreen
import com.eventstracker.ui.screens.splash.SplashScreen

sealed class Screen(val route: String) {
    data object Splash : Screen("splash")
    data object Onboarding : Screen("onboarding")
    data object Main : Screen("main")
    data object AddEvent : Screen("add_event?dateMillis={dateMillis}") {
        fun createRoute(dateMillis: Long? = null): String =
            if (dateMillis != null && dateMillis > 0L) {
                "add_event?dateMillis=$dateMillis"
            } else {
                "add_event"
            }
    }
    data object EditEvent : Screen("edit_event/{eventId}") {
        fun createRoute(eventId: Long) = "edit_event/$eventId"
    }
    data object Favorites : Screen("favorites")
    data object Calendar : Screen("calendar")
    data object Settings : Screen("settings")
    data object ImportPreview : Screen("import_preview/{source}") {
        fun createRoute(source: String) = "import_preview/$source"
    }
}

private val EmphasizedEasing = CubicBezierEasing(0.2f, 0f, 0f, 1f)
private val NavFade = tween<Float>(durationMillis = RemindlyMotion.Screen, easing = EmphasizedEasing)
private val NavSlide = tween<androidx.compose.ui.unit.IntOffset>(durationMillis = RemindlyMotion.Screen, easing = EmphasizedEasing)

private fun String?.isEditorRoute(): Boolean =
    this != null && (startsWith("add_event") || startsWith("edit_event"))

private fun String?.isTopLevelRoute(): Boolean =
    this == Screen.Main.route || this == Screen.Favorites.route ||
        this == Screen.Calendar.route || this == Screen.Settings.route

private fun AnimatedContentTransitionScope<NavBackStackEntry>.enterFor(
    pop: Boolean,
    animationsEnabled: Boolean
): EnterTransition {
    if (!animationsEnabled) return EnterTransition.None
    val from = initialState.destination.route
    val to = targetState.destination.route
    return when {
        from == Screen.Splash.route || from == Screen.Onboarding.route ->
            fadeIn(tween(RemindlyMotion.Screen))
        // Container-style editor: slides up (or reveals the screen underneath on pop).
        !pop && to.isEditorRoute() ->
            slideInVertically(NavSlide) { it / 8 } + fadeIn(NavFade) + scaleIn(tween(RemindlyMotion.Screen, easing = EmphasizedEasing), initialScale = 0.96f)
        pop && from.isEditorRoute() ->
            fadeIn(NavFade) + scaleIn(tween(RemindlyMotion.Screen, easing = EmphasizedEasing), initialScale = 0.98f)
        // Switching between dock destinations: plain cross-fade, no sideways travel.
        from.isTopLevelRoute() && to.isTopLevelRoute() -> fadeIn(tween(250))
        pop -> slideInHorizontally(NavSlide) { -it / 5 } + fadeIn(NavFade)
        else -> slideInHorizontally(NavSlide) { it / 5 } + fadeIn(NavFade)
    }
}

private fun AnimatedContentTransitionScope<NavBackStackEntry>.exitFor(
    pop: Boolean,
    animationsEnabled: Boolean
): ExitTransition {
    if (!animationsEnabled) return ExitTransition.None
    val from = initialState.destination.route
    val to = targetState.destination.route
    return when {
        from == Screen.Splash.route || from == Screen.Onboarding.route ->
            fadeOut(tween(RemindlyMotion.Screen))
        !pop && to.isEditorRoute() ->
            fadeOut(tween(RemindlyMotion.Screen / 2, easing = EmphasizedEasing)) + scaleOut(tween(RemindlyMotion.Screen, easing = EmphasizedEasing), targetScale = 0.98f)
        pop && from.isEditorRoute() ->
            slideOutVertically(NavSlide) { it / 8 } + fadeOut(tween(RemindlyMotion.Screen * 2 / 3, easing = EmphasizedEasing)) + scaleOut(tween(RemindlyMotion.Screen, easing = EmphasizedEasing), targetScale = 0.96f)
        from.isTopLevelRoute() && to.isTopLevelRoute() -> fadeOut(tween(200))
        pop -> slideOutHorizontally(NavSlide) { it / 5 } + fadeOut(NavFade)
        else -> slideOutHorizontally(NavSlide) { -it / 5 } + fadeOut(NavFade)
    }
}

@Composable
fun RemindlyNavHost(
    initialEventId: Long? = null,
    initialWishesEventId: Long? = null,
    onInitialEventConsumed: () -> Unit = {},
    onInitialWishesConsumed: () -> Unit = {}
) {
    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route
    val animationsEnabled = rememberAnimationsEnabled()

    // Always start at Splash so the onboarding check runs; pending deep links (below) are
    // forwarded once the user reaches a non-Splash/Onboarding destination.
    val startDestination = Screen.Splash.route

    fun navigateToTopLevel(route: String) {
        navController.navigate(route) {
            popUpTo(Screen.Main.route) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    LaunchedEffect(initialEventId, currentRoute) {
        if (initialEventId != null &&
            initialEventId > 0L &&
            currentRoute != null &&
            currentRoute != Screen.Splash.route &&
            currentRoute != Screen.Onboarding.route
        ) {
            navController.navigate(Screen.EditEvent.createRoute(initialEventId)) {
                launchSingleTop = true
            }
            onInitialEventConsumed()
        }
    }

    LaunchedEffect(initialWishesEventId, currentRoute) {
        if (initialWishesEventId != null &&
            initialWishesEventId > 0L &&
            currentRoute != null &&
            currentRoute != Screen.Splash.route &&
            currentRoute != Screen.Onboarding.route &&
            currentRoute != Screen.Main.route
        ) {
            navigateToTopLevel(Screen.Main.route)
        }
    }

    val dockVisibility = remember { DockVisibility() }
    // Bring the floating dock back whenever the destination changes.
    LaunchedEffect(currentRoute) { dockVisibility.visible = true }

    CompositionLocalProvider(LocalDockVisibility provides dockVisibility) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .nestedScroll(dockVisibility.connection)
        ) {
            NavHost(
                navController = navController,
                startDestination = startDestination,
                enterTransition = { enterFor(pop = false, animationsEnabled = animationsEnabled) },
                exitTransition = { exitFor(pop = false, animationsEnabled = animationsEnabled) },
                popEnterTransition = { enterFor(pop = true, animationsEnabled = animationsEnabled) },
                popExitTransition = { exitFor(pop = true, animationsEnabled = animationsEnabled) }
            ) {
                composable(Screen.Splash.route) {
                    SplashScreen(
                        onNavigateToMain = {
                            navController.navigate(Screen.Main.route) {
                                popUpTo(Screen.Splash.route) { inclusive = true }
                            }
                        },
                        onNavigateToOnboarding = {
                            navController.navigate(Screen.Onboarding.route) {
                                popUpTo(Screen.Splash.route) { inclusive = true }
                            }
                        }
                    )
                }

                composable(Screen.Onboarding.route) {
                    OnboardingScreen(
                        onComplete = {
                            navController.navigate(Screen.Main.route) {
                                popUpTo(Screen.Onboarding.route) { inclusive = true }
                            }
                        }
                    )
                }

                composable(Screen.Main.route) {
                    MainScreen(
                        onNavigateToAddEvent = { navController.navigate(Screen.AddEvent.createRoute()) },
                        onNavigateToEditEvent = { eventId ->
                            navController.navigate(Screen.EditEvent.createRoute(eventId))
                        },
                        onNavigateToFavorites = { navigateToTopLevel(Screen.Favorites.route) },
                        onNavigateToCalendar = { navigateToTopLevel(Screen.Calendar.route) },
                        onNavigateToSettings = { navigateToTopLevel(Screen.Settings.route) },
                        initialWishesEventId = initialWishesEventId,
                        onInitialWishesConsumed = onInitialWishesConsumed
                    )
                }

                composable(
                    route = Screen.AddEvent.route,
                    arguments = listOf(
                        navArgument("dateMillis") {
                            type = NavType.LongType
                            defaultValue = -1L
                        }
                    )
                ) { backStackEntry ->
                    val dateMillis = backStackEntry.arguments?.getLong("dateMillis")?.takeIf { it > 0L }
                    AddEditEventScreen(
                        eventId = null,
                        initialDateMillis = dateMillis,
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
                        },
                        onNavigateToAddEventWithDate = { dateMillis ->
                            navController.navigate(Screen.AddEvent.createRoute(dateMillis))
                        }
                    )
                }

                composable(Screen.Settings.route) {
                    SettingsScreen(
                        onNavigateToHome = { navigateToTopLevel(Screen.Main.route) },
                        onNavigateToFavorites = { navigateToTopLevel(Screen.Favorites.route) },
                        onNavigateToCalendar = { navigateToTopLevel(Screen.Calendar.route) },
                        onNavigateToImportPreview = { source ->
                            navController.navigate(Screen.ImportPreview.createRoute(source))
                        }
                    )
                }

                composable(
                    route = Screen.ImportPreview.route,
                    arguments = listOf(navArgument("source") { type = NavType.StringType })
                ) { backStackEntry ->
                    val source = backStackEntry.arguments?.getString("source") ?: "contacts"
                    ImportPreviewScreen(
                        source = source,
                        onNavigateBack = { navController.popBackStack() }
                    )
                }
            }

            // Single floating dock, drawn over the content on the four top-level routes only.
            val isTopLevel = currentRoute == Screen.Main.route ||
                currentRoute == Screen.Favorites.route ||
                currentRoute == Screen.Calendar.route ||
                currentRoute == Screen.Settings.route
            if (isTopLevel && currentRoute != null) {
                BottomNavigationBar(
                    currentRoute = currentRoute,
                    onNavigateToHome = { navigateToTopLevel(Screen.Main.route) },
                    onNavigateToFavorites = { navigateToTopLevel(Screen.Favorites.route) },
                    onNavigateToCalendar = { navigateToTopLevel(Screen.Calendar.route) },
                    onNavigateToSettings = { navigateToTopLevel(Screen.Settings.route) },
                    modifier = Modifier.align(Alignment.BottomCenter)
                )
            }
        }
    }
}
