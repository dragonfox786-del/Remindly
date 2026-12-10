@file:OptIn(
    androidx.compose.foundation.ExperimentalFoundationApi::class,
    androidx.compose.material3.ExperimentalMaterial3Api::class
)

package com.eventstracker.ui.screens.home

import com.eventstracker.security.rememberSensitiveAction
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.eventstracker.ui.components.ScallopShape
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.eventstracker.domain.model.Event
import com.eventstracker.domain.util.EventDateUtils
import com.eventstracker.domain.util.SmartSuggestion
import com.eventstracker.domain.util.SuggestionGroup
import com.eventstracker.domain.util.SuggestionAction
import androidx.compose.animation.animateColorAsState
import com.eventstracker.domain.model.EventCategory
import com.eventstracker.ui.components.BlobCharacter
import com.eventstracker.ui.components.ParticleStyle
import com.eventstracker.ui.components.celebrate
import com.eventstracker.ui.components.isEventToday
import com.eventstracker.ui.components.livingGradient
import com.eventstracker.ui.components.rememberCategoryPalette
import com.eventstracker.ui.components.softGlowRing
import com.eventstracker.ui.components.AccentTile
import com.eventstracker.ui.components.CategoryColor
import com.eventstracker.ui.components.DockClearance
import com.eventstracker.ui.components.AnimatedFavoriteIcon
import com.eventstracker.ui.components.EventCard
import com.eventstracker.ui.components.RemovableItem
import com.eventstracker.ui.components.rememberRemovalState
import com.eventstracker.ui.components.HeaderIconButton
import com.eventstracker.ui.components.InsetCardAccent
import com.eventstracker.ui.components.LiveCountdown
import com.eventstracker.ui.components.MetaPill
import com.eventstracker.ui.components.RollingText
import com.eventstracker.ui.components.pressScale
import com.eventstracker.ui.components.rememberHaptics
import com.eventstracker.ui.components.rememberAnimationsEnabled
import com.eventstracker.ui.components.pastelWash
import com.eventstracker.ui.components.PageHeader
import com.eventstracker.ui.components.SectionHeading
import com.eventstracker.ui.components.TimeFilterChips
import com.eventstracker.ui.components.staggeredAppear
import com.eventstracker.ui.components.WishGeneratorDialog
import com.eventstracker.ui.navigation.Screen
import com.eventstracker.ui.permissions.PermissionHelper
import com.eventstracker.ui.theme.FavoriteGold
import com.eventstracker.ui.theme.PastelBlush
import com.eventstracker.ui.theme.PastelInk
import com.eventstracker.ui.theme.PastelLavender
import com.eventstracker.ui.theme.PastelLime
import com.eventstracker.ui.theme.PastelSky
import com.eventstracker.ui.util.TimeOfDay
import com.eventstracker.ui.util.rememberToday
import com.eventstracker.ui.util.timeOfDayTint
import androidx.compose.animation.core.Animatable
import androidx.compose.ui.graphics.luminance
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun MainScreen(
    onNavigateToAddEvent: () -> Unit,
    onNavigateToEditEvent: (Long) -> Unit,
    onNavigateToFavorites: () -> Unit,
    onNavigateToCalendar: () -> Unit,
    onNavigateToSettings: () -> Unit,
    initialWishesEventId: Long? = null,
    onInitialWishesConsumed: () -> Unit = {},
    viewModel: HomeViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val missedReminders by viewModel.missedReminders.collectAsState()
    var showMissedSheet by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val animationsEnabled = rememberAnimationsEnabled()
    var hasPromptedNotificationPermission by rememberSaveable { mutableStateOf(false) }
    var isSearchActive by rememberSaveable { mutableStateOf(false) }
    val today by rememberToday()
    val timeOfDay = remember(uiState.greeting) { TimeOfDay.fromHour(java.time.LocalTime.now().hour) }
    val headerFade = remember { Animatable(0f) }
    LaunchedEffect(uiState.greeting, animationsEnabled) {
        if (animationsEnabled) {
            headerFade.snapTo(0f)
            headerFade.animateTo(1f, tween(durationMillis = 900))
        } else {
            headerFade.snapTo(1f)
        }
    }
    val todayFormatter = remember { DateTimeFormatter.ofPattern("EEEE · d MMMM", Locale.getDefault()) }

    var canScheduleExact by remember { mutableStateOf(PermissionHelper.canScheduleExactAlarms(context)) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { }

    LaunchedEffect(Unit) {
        val notificationPermission = PermissionHelper.notificationPermission
        if (!hasPromptedNotificationPermission &&
            notificationPermission != null &&
            !PermissionHelper.hasNotificationPermission(context)
        ) {
            hasPromptedNotificationPermission = true
            notificationPermissionLauncher.launch(notificationPermission)
        }
    }

    LaunchedEffect(initialWishesEventId) {
        if (initialWishesEventId != null && initialWishesEventId > 0L) {
            viewModel.openWishesForEventId(initialWishesEventId)
            onInitialWishesConsumed()
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.updateGreeting()
                canScheduleExact = PermissionHelper.canScheduleExactAlarms(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val authorize = rememberSensitiveAction()
    val removal = rememberRemovalState()
    uiState.pendingDeleteEvent?.takeIf { it.id != removal.removingId }?.let { eventToDelete ->
        AlertDialog(
            onDismissRequest = { viewModel.dismissDeleteEvent() },
            title = { Text("Delete Event") },
            text = { Text("Are you sure you want to delete \"${eventToDelete.title}\"?") },
            confirmButton = {
                TextButton(onClick = {
                    authorize("Delete event") {
                        removal.remove(eventToDelete.id) { viewModel.confirmDeleteEvent() }
                    }
                }) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.dismissDeleteEvent() }) {
                    Text("Cancel")
                }
            }
        )
    }

    uiState.wishesTargetEvent?.let { targetEvent ->
        WishGeneratorDialog(
            event = targetEvent,
            onDismiss = { viewModel.dismissWishes() }
        )
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .padding(horizontal = 20.dp)
        ) {
            Spacer(modifier = Modifier.height(10.dp))

            PageHeader(
                modifier = Modifier.graphicsLayer {
                    alpha = headerFade.value
                    translationY = (1f - headerFade.value) * 8.dp.toPx()
                },
                eyebrow = today.format(todayFormatter),
                title = uiState.greeting,
                subtitle = if (!uiState.isLoading) {
                    homeHeaderSubtitle(
                        filter = uiState.selectedFilter,
                        events = uiState.events,
                        nextCountdown = uiState.events.firstOrNull()
                            ?.let { EventDateUtils.getCountdownText(it, today) }
                    )
                } else {
                    null
                },
                trailing = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        HeaderIconButton(
                            icon = if (isSearchActive) Icons.Default.Close else Icons.Default.Search,
                            contentDescription = if (isSearchActive) "Close search" else "Search events",
                            onClick = {
                                if (isSearchActive) {
                                    isSearchActive = false
                                    viewModel.updateSearchQuery("")
                                } else {
                                    isSearchActive = true
                                }
                            }
                        )
                        HeaderIconButton(
                            icon = Icons.Default.Add,
                            contentDescription = "Add Event",
                            onClick = onNavigateToAddEvent,
                            tint = MaterialTheme.colorScheme.onPrimary,
                            containerColor = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            )

            if (!canScheduleExact) {
                Spacer(modifier = Modifier.height(12.dp))
                ExactAlarmBanner(
                    onAllowClick = {
                        runCatching {
                            context.startActivity(PermissionHelper.createExactAlarmSettingsIntent(context))
                        }
                    }
                )
            }

            AnimatedVisibility(visible = isSearchActive || uiState.searchQuery.isNotEmpty()) {
                Column {
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedTextField(
                        value = uiState.searchQuery,
                        onValueChange = { viewModel.updateSearchQuery(it) },
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = { Text("Search by title, notes, or category") },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.Search,
                                contentDescription = null
                            )
                        },
                        trailingIcon = {
                            if (uiState.searchQuery.isNotEmpty()) {
                                IconButton(onClick = { viewModel.updateSearchQuery("") }) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Clear search"
                                    )
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(20.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = MaterialTheme.colorScheme.surface,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                        )
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            TimeFilterChips(
                selectedFilter = uiState.selectedFilter,
                onFilterSelected = { viewModel.selectFilter(it) }
            )

            // 2dp here + 14dp list top padding = same 16dp gap, but the hero's glow/border
            // now has room above it instead of being clipped by the list's top edge.
            Spacer(modifier = Modifier.height(2.dp))

            if (uiState.isLoading) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator()
                }
            } else {
                val clearSearch = {
                    viewModel.updateSearchQuery("")
                    isSearchActive = false
                }
                val homeListState = rememberLazyListState()
                val hasMissed = missedReminders.isNotEmpty()
                // The banner is inserted above the first item; LazyColumn keeps its anchor item in place,
                // so without this the banner would appear off-screen above a list that sits at the top.
                LaunchedEffect(hasMissed) {
                    if (hasMissed && homeListState.firstVisibleItemIndex <= 1) {
                        homeListState.animateScrollToItem(0)
                    }
                }
                LazyColumn(
                    state = homeListState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    contentPadding = PaddingValues(top = 14.dp, bottom = DockClearance)
                ) {
                    if (missedReminders.isNotEmpty() && uiState.searchQuery.isBlank()) {
                        item(key = "missed_reminders_banner") {
                            MissedRemindersBanner(
                                count = missedReminders.size,
                                onClick = { showMissedSheet = true }
                            )
                        }
                    }

                    item(key = "upcoming_moments_hero") {
                        UpcomingMomentsHero(
                            timeOfDay = timeOfDay,
                            events = uiState.events,
                            searchQuery = uiState.searchQuery,
                            onNextEventClick = { event -> onNavigateToEditEvent(event.id) },
                            onAddClick = onNavigateToAddEvent,
                            onClearSearchClick = clearSearch
                        )
                    }

                    if (uiState.favoriteHighlights.isNotEmpty() && uiState.searchQuery.isBlank()) {
                        item(key = "favorite_highlights_section") {
                            FavoriteHighlightsSection(
                                favorites = uiState.favoriteHighlights,
                                onFavoriteClick = { event -> onNavigateToEditEvent(event.id) },
                                onSeeAllClick = onNavigateToFavorites
                            )
                        }
                    }

                    if (uiState.suggestionGroups.isNotEmpty()) {
                        item(key = "smart_suggestions") {
                            SmartSuggestionsRow(
                                groups = uiState.suggestionGroups,
                                suggestionsFor = { it.suggestions },
                                onActionClick = { viewModel.applySuggestion(it) },
                                onDismissClick = { viewModel.dismissSuggestionGroup(it) }
                            )
                        }
                    }

                    if (uiState.events.isNotEmpty()) {
                        item(key = "coming_up_heading") {
                            SectionHeading(
                                title = "Coming up",
                                subtitle = homeSubtitle(uiState.selectedFilter, uiState.events.size)
                            )
                        }

                        itemsIndexed(uiState.events, key = { _, item -> item.id }) { index, event ->
                            RemovableItem(
                                visible = removal.removingId != event.id,
                                modifier = Modifier.animateItemPlacement()
                            ) {
                                EventCard(
                                    modifier = Modifier.staggeredAppear(index),
                                    event = event,
                                    onClick = { onNavigateToEditEvent(event.id) },
                                    onFavoriteClick = { viewModel.toggleFavorite(event) },
                                    onDeleteClick = { viewModel.requestDeleteEvent(event) },
                                    onSendWishesClick = { viewModel.openWishes(event) }
                                )
                            }
                        }
                    }
                }

                if (showMissedSheet && missedReminders.isNotEmpty()) {
                    MissedRemindersSheet(
                        items = missedReminders,
                        onDismissRequest = { showMissedSheet = false },
                        onDone = { viewModel.markMissedDone(it) },
                        onSnooze = { item, trigger -> viewModel.snoozeMissed(item, trigger) },
                        onDismissItem = { viewModel.dismissMissed(it) },
                        onClearAll = { viewModel.clearAllMissed() }
                    )
                }
            }
        }
    }
}

/**
 * Prominent upcoming-moments summary: the next event in the current filter/search view,
 * plus live counts computed from that same list. When the view is empty the panel
 * itself carries the call to action, so Home never falls into a giant blank area.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun UpcomingMomentsHero(
    timeOfDay: TimeOfDay,
    events: List<Event>,
    searchQuery: String,
    onNextEventClick: (Event) -> Unit,
    onAddClick: () -> Unit,
    onClearSearchClick: () -> Unit
) {
    val favoritesInView = events.count { it.isFavorite }
    val nextDateFormatter = remember { DateTimeFormatter.ofPattern("EEE, d MMM", Locale.getDefault()) }
    val pages = remember(events) { events.take(HERO_MAX_PAGES) }

    // Pager state lives here so the blobs can parallax against the swipe and the
    // background can follow the category of the page in view.
    val pagerState = rememberPagerState(pageCount = { pages.size })
    val currentEvent = pages.getOrNull(pagerState.currentPage)
    val heroPalette = rememberCategoryPalette(currentEvent?.category ?: EventCategory.ANNIVERSARY)
    val heroSoft by animateColorAsState(heroPalette.soft, tween(700), label = "heroSoft")
    val heroStrong by animateColorAsState(
        CategoryColor(currentEvent?.category ?: EventCategory.ANNIVERSARY, currentEvent?.color),
        tween(700),
        label = "heroStrong"
    )
    val todayHero = currentEvent != null && isEventToday(currentEvent)
    val darkTheme = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val dayTint by animateColorAsState(
        timeOfDayTint(timeOfDay, darkTheme),
        tween(900),
        label = "heroTimeOfDay"
    )

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .softGlowRing(active = todayHero, color = heroStrong, cornerRadius = 28.dp),
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
        shadowElevation = 1.dp
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .livingGradient(primary = heroSoft, secondary = dayTint, wash = dayTint)
                .celebrate(
                    active = todayHero,
                    style = ParticleStyle.Hearts,
                    loop = true,
                    particleCount = 22,
                    durationMillis = 7_000
                )
        ) {
            val pagerPosition = { pagerState.currentPage + pagerState.currentPageOffsetFraction }

            // Soft organic pastel blobs, clipped to the panel corners. Each one slowly
            // rotates, floats, and drifts at its own depth when the carousel is swiped.
            AnimatedHeroBlob(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(end = 24.dp),
                size = 132.dp,
                shape = ScallopShape(lobes = 14, amplitude = 0.07f),
                color = pastelWash(dayTint, 0.6f),
                rotationMillis = 38_000,
                clockwise = true,
                floatDistance = 6.dp,
                floatMillis = 5_200,
                parallaxPerPage = (-10).dp,
                pagerPosition = pagerPosition
            )
            AnimatedHeroBlob(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 84.dp, bottom = 14.dp),
                size = 66.dp,
                shape = PetalShape(petals = 4, depth = 0.34f),
                color = pastelWash(PastelLime, 0.45f),
                rotationMillis = 26_000,
                clockwise = false,
                floatDistance = 8.dp,
                floatMillis = 4_100,
                parallaxPerPage = (-18).dp,
                pagerPosition = pagerPosition
            )
            AnimatedHeroBlob(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 12.dp, bottom = 8.dp),
                size = 44.dp,
                shape = PetalShape(petals = 6, depth = 0.24f),
                color = pastelWash(PastelBlush, 0.5f),
                rotationMillis = 20_000,
                clockwise = true,
                floatDistance = 5.dp,
                floatMillis = 3_600,
                parallaxPerPage = 12.dp,
                pagerPosition = pagerPosition
            )

            if (pages.isEmpty()) {
                HeroPageContent(
                    nextEvent = null,
                    events = events,
                    favoritesInView = favoritesInView,
                    nextDateFormatter = nextDateFormatter,
                    searchQuery = searchQuery,
                    buttonLabel = "Open next moment",
                    onNextEventClick = onNextEventClick,
                    onAddClick = onAddClick,
                    onClearSearchClick = onClearSearchClick
                )
            } else {
                Column(modifier = Modifier.fillMaxWidth()) {
                    HorizontalPager(
                        state = pagerState,
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Top
                    ) { page ->
                        HeroPageContent(
                            nextEvent = pages.getOrNull(page),
                            events = events,
                            favoritesInView = favoritesInView,
                            nextDateFormatter = nextDateFormatter,
                            searchQuery = searchQuery,
                            buttonLabel = if (page == 0) "Open next moment" else "Open moment",
                            onNextEventClick = onNextEventClick,
                            onAddClick = onAddClick,
                            onClearSearchClick = onClearSearchClick
                        )
                    }
                    if (pages.size > 1) {
                        HeroPageDots(pagerState = pagerState, count = pages.size)
                    }
                }
            }
        }
    }
}

private const val HERO_MAX_PAGES = 5

/**
 * Decorative hero blob with ambient motion. All motion is applied in graphicsLayer
 * (draw phase only), so it never recomposes or re-measures the hero; the infinite
 * transition stops on its own when the hero leaves composition or the app is hidden.
 */
@Composable
private fun AnimatedHeroBlob(
    modifier: Modifier,
    size: Dp,
    shape: Shape,
    color: Color,
    rotationMillis: Int,
    clockwise: Boolean,
    floatDistance: Dp,
    floatMillis: Int,
    parallaxPerPage: Dp,
    pagerPosition: () -> Float
) {
    val animationsOn = rememberAnimationsEnabled()
    val transition = if (animationsOn) rememberInfiniteTransition(label = "heroBlob") else null
    val rotation = transition?.animateFloat(
        initialValue = 0f,
        targetValue = if (clockwise) 360f else -360f,
        animationSpec = infiniteRepeatable(tween(rotationMillis, easing = LinearEasing)),
        label = "heroBlobRotation"
    )?.value ?: 0f
    val drift = transition?.animateFloat(
        initialValue = -1f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            tween(floatMillis, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "heroBlobFloat"
    )?.value ?: 0f
    val density = LocalDensity.current
    val floatPx = with(density) { floatDistance.toPx() }
    val parallaxPx = with(density) { parallaxPerPage.toPx() }
    Box(
        modifier = modifier
            .size(size)
            .graphicsLayer {
                rotationZ = rotation
                translationY = drift * floatPx
                translationX = pagerPosition() * parallaxPx
            }
            .clip(shape)
            .background(color)
    )
}

/**
 * Clover/flower outline: [petals] rounded petals meeting in soft inner notches.
 * [depth] is how far the notches cut toward the centre (0 = circle).
 */
private class PetalShape(
    private val petals: Int,
    private val depth: Float
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density
    ): Outline {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val base = minOf(size.width, size.height) / 2f
        val steps = 160
        val path = Path()
        for (i in 0..steps) {
            val t = (i.toFloat() / steps) * (2f * PI.toFloat())
            val petal = abs(cos(petals * t / 2f))
            // sqrt rounds the petal tips; notches stay soft rather than spiky.
            val r = base * (1f - depth * (1f - sqrt(petal)))
            val x = cx + r * cos(t)
            val y = cy + r * sin(t)
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        return Outline.Generic(path)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HeroPageDots(pagerState: PagerState, count: Int) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 16.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        val dotColor = MaterialTheme.colorScheme.onPrimaryContainer
        repeat(count) { index ->
            val active = pagerState.currentPage == index
            val dotWidth by animateDpAsState(
                targetValue = if (active) 20.dp else 6.dp,
                label = "heroDotWidth"
            )
            Box(
                modifier = Modifier
                    .padding(horizontal = 3.dp)
                    .height(6.dp)
                    .width(dotWidth)
                    .clip(CircleShape)
                    .background(dotColor.copy(alpha = if (active) 0.9f else 0.3f))
            )
        }
    }
}

@Composable
private fun HeroPageContent(
    nextEvent: Event?,
    events: List<Event>,
    favoritesInView: Int,
    nextDateFormatter: DateTimeFormatter,
    searchQuery: String,
    buttonLabel: String,
    onNextEventClick: (Event) -> Unit,
    onAddClick: () -> Unit,
    onClearSearchClick: () -> Unit
) {
    val haptics = rememberHaptics()
    Column(
        modifier = Modifier.padding(horizontal = 20.dp, vertical = 20.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .width(26.dp)
                            .height(3.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(MaterialTheme.colorScheme.onPrimaryContainer)
                    )
                    Text(
                        text = "UPCOMING MOMENTS",
                        style = MaterialTheme.typography.labelMedium.copy(
                            letterSpacing = 1.4.sp
                        ),
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        maxLines = 1
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                if (nextEvent != null) {
                    Text(
                        text = nextEvent.displayTitle(),
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "${EventDateUtils.nextOccurrenceDate(nextEvent).format(nextDateFormatter)} • ${nextEvent.effectiveCategoryLabel()}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    LiveCountdown(nextEvent) { countdownText ->
                        MetaPill(
                            text = countdownText,
                            accentColor = CategoryColor(nextEvent.category, nextEvent.color)
                        )
                    }
                } else {
                    Text(
                        text = "Nothing in this view",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        maxLines = 2
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = if (searchQuery.isNotBlank()) {
                            "No moments match your search. Try different words, or clear the search."
                        } else {
                            "No moments in this window yet. Pick another window above, or add one now."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }

            if (nextEvent == null) {
                // Soft pastel mascot so it reads friendly on the dark hero too.
                BlobCharacter(
                    color = PastelLavender,
                    eyeColor = PastelInk,
                    size = 76.dp
                )
            } else Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f)
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    RollingText(
                        text = events.size.toString(),
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "in view",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Favorite,
                            contentDescription = "Favorites in view",
                            tint = FavoriteGold,
                            modifier = Modifier.size(14.dp)
                        )
                        RollingText(
                            text = favoritesInView.toString(),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        if (nextEvent != null) {
            Button(
                onClick = { haptics.tick(); onNextEventClick(nextEvent) },
                modifier = Modifier.pressScale().height(46.dp),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    contentColor = MaterialTheme.colorScheme.onSurface
                )
            ) {
                Text(buttonLabel, style = MaterialTheme.typography.labelLarge)
                Spacer(modifier = Modifier.width(4.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
            }
        } else if (searchQuery.isNotBlank()) {
            OutlinedButton(
                onClick = { haptics.tick(); onClearSearchClick() },
                modifier = Modifier.pressScale().height(46.dp),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.55f)),
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                )
            ) {
                Text("Clear search", style = MaterialTheme.typography.labelLarge)
            }
        } else {
            Button(
                onClick = { haptics.tick(); onAddClick() },
                modifier = Modifier.pressScale().height(46.dp),
                shape = RoundedCornerShape(16.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("Add a moment", style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
private fun FavoriteHighlightsSection(
    favorites: List<Event>,
    onFavoriteClick: (Event) -> Unit,
    onSeeAllClick: () -> Unit
) {
    val dateFormatter = remember { DateTimeFormatter.ofPattern("EEE, d MMM", Locale.getDefault()) }
    Column(modifier = Modifier.fillMaxWidth()) {
        SectionHeading(
            title = "Favorite moments",
            actionLabel = "See all",
            onActionClick = onSeeAllClick
        )

        Spacer(modifier = Modifier.height(10.dp))

        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(vertical = 2.dp)
        ) {
            items(favorites, key = { "fav_highlight_${it.id}" }) { event ->
                val accentColor = CategoryColor(event.category, event.color)
                Card(
                    onClick = { onFavoriteClick(event) },
                    modifier = Modifier
                        .animateItemPlacement()
                        .pressScale()
                        .width(176.dp),
                    shape = RoundedCornerShape(26.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    ),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.75f)),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        InsetCardAccent(color = accentColor)
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 14.dp, end = 14.dp, bottom = 14.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                AccentTile(
                                    emoji = event.effectiveIcon(),
                                    accentColor = accentColor,
                                    size = 42.dp,
                                    corner = 14.dp
                                )
                                Spacer(modifier = Modifier.weight(1f))
                                AnimatedFavoriteIcon(
                                    isFavorite = event.isFavorite,
                                    activeTint = FavoriteGold,
                                    inactiveTint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    size = 18.dp,
                                    contentDescription = "Favorite"
                                )
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            Text(
                                text = event.displayTitle(),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                // Always reserve two lines so every card in the row has the same height.
                                minLines = 2,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )

                            Spacer(modifier = Modifier.height(3.dp))

                            Text(
                                text = EventDateUtils.nextOccurrenceDate(event).format(dateFormatter),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )

                            Spacer(modifier = Modifier.height(8.dp))

                            LiveCountdown(event) { countdownText ->
                                MetaPill(
                                    text = countdownText,
                                    accentColor = accentColor
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ExactAlarmBanner(onAllowClick: () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.errorContainer
    ) {
        Row(
            modifier = Modifier.padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Reminders may arrive late",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onErrorContainer,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            TextButton(
                onClick = onAllowClick,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
            ) {
                Text(
                    text = "Allow exact alarms",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

/** Compact, one card per event (at most 2), horizontally scrollable so the list stays above the fold. */
@Composable
private fun SmartSuggestionsRow(
    groups: List<SuggestionGroup>,
    suggestionsFor: (SuggestionGroup) -> List<SmartSuggestion>,
    onActionClick: (SmartSuggestion) -> Unit,
    onDismissClick: (SuggestionGroup) -> Unit
) {
    val animationsEnabled = rememberAnimationsEnabled()
    Column(modifier = Modifier.fillMaxWidth()) {
        SectionHeading(title = "Gentle suggestions")

        Spacer(modifier = Modifier.height(10.dp))

        val pagerState = rememberPagerState(pageCount = { groups.size })
        val haptics = rememberHaptics()
        LaunchedEffect(pagerState) {
            var last = pagerState.currentPage
            snapshotFlow { pagerState.currentPage }.collect { page ->
                if (page != last) haptics.tick()
                last = page
            }
        }
        HorizontalPager(
            state = pagerState,
            // Bleed past the screen's 20dp gutter so cards slide off the real screen edge
            // instead of being cut by a hard line at the margin.
            modifier = Modifier.layout { measurable, constraints ->
                val bleed = 20.dp.roundToPx()
                val placeable = measurable.measure(
                    constraints.copy(
                        minWidth = constraints.maxWidth + bleed * 2,
                        maxWidth = constraints.maxWidth + bleed * 2
                    )
                )
                layout(constraints.maxWidth, placeable.height) {
                    placeable.place(-bleed, 0)
                }
            },
            // Content stays aligned with the gutter; the next card peeks in from the right.
            contentPadding = PaddingValues(
                start = 20.dp,
                end = if (groups.size > 1) 64.dp else 20.dp
            ),
            pageSpacing = 12.dp,
            key = { index -> "suggestion_group_${groups.getOrNull(index)?.eventId ?: index}" }
        ) { page ->
            val group = groups.getOrNull(page) ?: return@HorizontalPager
            Box(modifier = Modifier.fillMaxWidth()) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .graphicsLayer {
                            // Depth swipe: the card leaving shrinks, tilts and fades a little
                            // while the incoming one settles to full size.
                            val signed = (pagerState.currentPage - page) + pagerState.currentPageOffsetFraction
                            val distance = abs(signed).coerceIn(0f, 1f)
                            val scale = if (animationsEnabled) 1f - 0.12f * distance else 1f
                            scaleX = scale
                            scaleY = scale
                            alpha = if (animationsEnabled) 1f - 0.45f * distance else 1f
                            rotationY = if (animationsEnabled) (signed.coerceIn(-1f, 1f)) * 18f else 0f
                            cameraDistance = 14f * density
                            transformOrigin = androidx.compose.ui.graphics.TransformOrigin(
                                if (signed > 0f) 1f else 0f, 0.5f
                            )
                        },
                    shape = RoundedCornerShape(26.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer
                    ),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
                ) {
                    Column(modifier = Modifier.padding(start = 14.dp, top = 10.dp, end = 8.dp, bottom = 12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            AccentTile(
                                icon = Icons.Default.AutoAwesome,
                                size = 34.dp,
                                corner = 12.dp
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = group.eventTitle,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = { onDismissClick(group) },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Dismiss suggestions for ${group.eventTitle}",
                                    modifier = Modifier.size(16.dp),
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(end = 6.dp)
                        ) {
                            suggestionsFor(group).forEach { suggestion ->
                                val label = when (suggestion.actionType) {
                                    SuggestionAction.SEND_WISHES -> "Send wishes"
                                    SuggestionAction.ENABLE_COUNTDOWN -> "Pin"
                                    SuggestionAction.UPGRADE_REMINDER -> "Boost"
                                }
                                AssistChip(
                                    onClick = { onActionClick(suggestion) },
                                    label = { Text(label, style = MaterialTheme.typography.labelMedium) },
                                    colors = AssistChipDefaults.assistChipColors(
                                        containerColor = MaterialTheme.colorScheme.surface
                                    )
                                )
                            }
                        }
                    }
                }
            }
        }

        if (groups.size > 1) {
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center
            ) {
                repeat(groups.size) { index ->
                    val selected = index == pagerState.currentPage
                    val dotWidth by animateDpAsState(
                        targetValue = if (selected) 18.dp else 6.dp,
                        animationSpec = if (animationsEnabled) spring(dampingRatio = 0.7f, stiffness = 400f) else tween(0),
                        label = "suggestionDot"
                    )
                    Box(
                        modifier = Modifier
                            .padding(horizontal = 3.dp)
                            .height(6.dp)
                            .width(dotWidth)
                            .background(
                                color = if (selected) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.outlineVariant,
                                shape = CircleShape
                            )
                    )
                }
            }
        }
    }
}
