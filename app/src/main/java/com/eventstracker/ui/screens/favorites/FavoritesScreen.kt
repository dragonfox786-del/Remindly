@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.eventstracker.ui.screens.favorites

import com.eventstracker.security.rememberSensitiveAction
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.eventstracker.domain.model.Event
import com.eventstracker.domain.util.EventDateUtils
import com.eventstracker.ui.components.AccentTile
import com.eventstracker.ui.components.CategoryColor
import com.eventstracker.ui.components.DockClearance
import com.eventstracker.ui.components.EmptyState
import com.eventstracker.ui.components.EventCard
import com.eventstracker.ui.components.RemovableItem
import com.eventstracker.ui.components.rememberRemovalState
import com.eventstracker.ui.components.staggeredAppear
import com.eventstracker.ui.components.LiveCountdown
import com.eventstracker.ui.components.MetaPill
import com.eventstracker.ui.components.OrganicBlob
import com.eventstracker.ui.components.pastelWash
import com.eventstracker.ui.components.PageHeader
import com.eventstracker.ui.components.rememberAnimationsEnabled
import com.eventstracker.ui.components.ScallopBadge
import com.eventstracker.ui.components.SectionHeading
import com.eventstracker.ui.components.WishGeneratorDialog
import com.eventstracker.ui.navigation.Screen
import com.eventstracker.ui.theme.FavoriteGold
import com.eventstracker.ui.theme.PastelBlush
import com.eventstracker.ui.theme.PastelLime
import com.eventstracker.ui.util.rememberToday
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

@Composable
fun FavoritesScreen(
    onNavigateToHome: () -> Unit,
    onNavigateToCalendar: () -> Unit,
    onNavigateToSettings: () -> Unit,
    onNavigateToEditEvent: (Long) -> Unit,
    viewModel: FavoritesViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val animationsEnabled = rememberAnimationsEnabled()
    val authorize = rememberSensitiveAction()
    var eventToDelete by remember { mutableStateOf<Event?>(null) }
    val removal = rememberRemovalState()
    var wishesTargetEvent by remember { mutableStateOf<Event?>(null) }

    eventToDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { eventToDelete = null },
            title = { Text("Delete Event") },
            text = { Text("Are you sure you want to delete \"${target.displayTitle()}\"?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        authorize("Delete event") {
                            eventToDelete = null
                            removal.remove(target.id) { viewModel.deleteEvent(target) }
                        }
                    }
                ) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { eventToDelete = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    wishesTargetEvent?.let { target ->
        WishGeneratorDialog(
            event = target,
            onDismiss = { wishesTargetEvent = null }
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
                eyebrow = "The people closest to you",
                title = "Favorites",
                subtitle = if (uiState.isLoading) {
                    null
                } else if (uiState.events.isEmpty()) {
                    "Mark the moments you never want to miss."
                } else {
                    "The moments you never want to miss."
                },
                trailing = {
                    Surface(
                        modifier = Modifier.size(44.dp),
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Filled.Favorite,
                                contentDescription = "Favorite moments",
                                tint = FavoriteGold,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }
            )

            Spacer(modifier = Modifier.height(16.dp))

            if (uiState.isLoading) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator()
                }
            } else if (uiState.events.isEmpty()) {
                val suggestionToday by rememberToday()
                val suggestionFormatter = remember {
                    DateTimeFormatter.ofPattern("EEE, d MMM", Locale.getDefault())
                }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(bottom = DockClearance)
                ) {
                    item(key = "favorites_empty_state") {
                        EmptyState(
                            icon = Icons.Default.FavoriteBorder,
                            accentColor = FavoriteGold,
                            title = "No favorites yet",
                            body = "Tap the heart on any moment and it will live here, close at hand."
                        )
                    }

                    if (uiState.suggestions.isNotEmpty()) {
                        item(key = "favorites_suggestions_heading") {
                            SectionHeading(
                                title = "Coming up next",
                                subtitle = "Tap the heart to keep one close"
                            )
                        }

                        items(uiState.suggestions, key = { "suggestion_${it.id}" }) { event ->
                            FavoriteSuggestionRow(
                                modifier = if (animationsEnabled) Modifier.animateItemPlacement() else Modifier,
                                event = event,
                                formattedDate = EventDateUtils.nextOccurrenceDate(event, suggestionToday)
                                    .format(suggestionFormatter),
                                onClick = { onNavigateToEditEvent(event.id) },
                                onFavoriteClick = { viewModel.toggleFavorite(event) }
                            )
                        }

                        item(key = "favorites_see_all") {
                            Box(
                                modifier = Modifier.fillMaxWidth(),
                                contentAlignment = Alignment.Center
                            ) {
                                TextButton(onClick = onNavigateToHome) {
                                    Text("See all events")
                                }
                            }
                        }
                    }
                }
            } else {
                val zoneId = ZoneId.systemDefault()
                val today by rememberToday()
                val nextSpotlight = uiState.events.firstOrNull { event ->
                    !EventDateUtils.nextOccurrenceDate(event, today, zoneId).isBefore(today)
                }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    contentPadding = PaddingValues(bottom = DockClearance)
                ) {
                    if (nextSpotlight != null) {
                        item(key = "favorite_spotlight_${nextSpotlight.id}") {
                            FavoriteSpotlightCard(
                                event = nextSpotlight,
                                today = today,
                                zoneId = zoneId,
                                onEditClick = { onNavigateToEditEvent(nextSpotlight.id) },
                                onSendWishesClick = { wishesTargetEvent = nextSpotlight }
                            )
                        }
                    }

                    item(key = "favorites_count_header") {
                        SectionHeading(
                            title = "All favorites",
                            subtitle = "${uiState.events.size} favorite moment${if (uiState.events.size > 1) "s" else ""}"
                        )
                    }

                    itemsIndexed(uiState.events, key = { _, item -> item.id }) { index, event ->
                        RemovableItem(
                            visible = removal.removingId != event.id,
                            modifier = if (animationsEnabled) Modifier.animateItemPlacement() else Modifier
                        ) {
                            EventCard(
                                modifier = Modifier.staggeredAppear(index),
                                event = event,
                                onClick = { onNavigateToEditEvent(event.id) },
                                onFavoriteClick = { viewModel.toggleFavorite(event) },
                                onDeleteClick = { eventToDelete = event },
                                onSendWishesClick = { wishesTargetEvent = event }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FavoriteSuggestionRow(
    event: Event,
    modifier: Modifier = Modifier,
    formattedDate: String,
    onClick: () -> Unit,
    onFavoriteClick: () -> Unit
) {
    val accentColor = CategoryColor(event.category, event.color)
    val favoriteDescription = "Add ${event.displayTitle()} to favorites"
    val haptics = com.eventstracker.ui.components.rememberHaptics()
    Card(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.82f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            AccentTile(
                emoji = event.effectiveIcon(),
                accentColor = accentColor,
                size = 48.dp,
                corner = 16.dp
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = event.displayTitle(),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                LiveCountdown(event) { countdownText ->
                    Text(
                        text = "$formattedDate · $countdownText",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Surface(
                onClick = { haptics.confirm(); onFavoriteClick() },
                modifier = Modifier
                    .size(48.dp)
                    .semantics { contentDescription = favoriteDescription },
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.FavoriteBorder,
                        contentDescription = favoriteDescription,
                        tint = FavoriteGold,
                        modifier = Modifier.size(21.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun FavoriteSpotlightCard(
    event: Event,
    today: LocalDate,
    zoneId: ZoneId,
    onEditClick: () -> Unit,
    onSendWishesClick: () -> Unit
) {
    val accentColor = CategoryColor(event.category, event.color)
    val dateFormatter = remember { DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.getDefault()) }
    val nextDate = EventDateUtils.nextOccurrenceDate(event, today, zoneId)
    val daysUntil = ChronoUnit.DAYS.between(today, nextDate)
    val closenessProgress = (30L - daysUntil.coerceIn(0L, 30L)) / 30f
    val closenessLabel = when {
        daysUntil == 0L -> "Happening today!"
        daysUntil == 1L -> "1 day away"
        daysUntil <= 30L -> "$daysUntil days away • 30-day countdown"
        else -> "In $daysUntil days"
    }

    Surface(
        onClick = onEditClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
        shadowElevation = 1.dp
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            OrganicBlob(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(end = 26.dp, top = 18.dp)
                    .size(118.dp),
                color = pastelWash(PastelBlush, 0.55f)
            )
            OrganicBlob(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 70.dp, bottom = 10.dp)
                    .size(52.dp),
                color = pastelWash(PastelLime, 0.4f)
            )

            Column(
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 20.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ScallopBadge(
                        text = "NEXT FAVORITE",
                        containerColor = PastelLime,
                        icon = Icons.Filled.Favorite
                    )
                    Spacer(modifier = Modifier.weight(1f))
                    AccentTile(
                        emoji = event.effectiveIcon(),
                        accentColor = accentColor,
                        size = 52.dp,
                        corner = 17.dp
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                Text(
                    text = event.displayTitle(),
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "${nextDate.format(dateFormatter)} • ${event.effectiveCategoryLabel()}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Spacer(modifier = Modifier.height(12.dp))

                LiveCountdown(event, zoneId) { detailedCountdown ->
                    MetaPill(
                        text = detailedCountdown,
                        accentColor = accentColor
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                LinearProgressIndicator(
                    progress = { closenessProgress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(4.dp)),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.18f)
                )

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = closenessLabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )

                Spacer(modifier = Modifier.height(16.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onSendWishesClick,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.AutoAwesome,
                            contentDescription = null,
                            modifier = Modifier.size(17.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Send Wishes", style = MaterialTheme.typography.labelLarge)
                    }

                    OutlinedButton(
                        onClick = onEditClick,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp),
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(
                            1.dp,
                            MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.5f)
                        ),
                        colors = androidx.compose.material3.ButtonDefaults.outlinedButtonColors(
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Default.Edit,
                            contentDescription = null,
                            modifier = Modifier.size(17.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Edit", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}
