@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.eventstracker.ui.components

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eventstracker.domain.model.Event
import com.eventstracker.domain.model.RepeatRule
import com.eventstracker.domain.util.EventDateUtils
import com.eventstracker.domain.util.ReminderTriggers
import com.eventstracker.ui.theme.FavoriteGold
import java.time.format.DateTimeFormatter
import java.util.Locale

private val DATE_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.getDefault())
private val DAY_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("d", Locale.getDefault())
private val MONTH_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("MMM", Locale.getDefault())
private val WEEKDAY_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE", Locale.getDefault())
private val CardBlobShape = BlobShape()

@Immutable
private class EventCardDisplay(
    val formattedDate: String,
    val day: String,
    val month: String,
    val weekday: String,
    val countdownText: String,
    val reminderBadgeText: String,
    val turnsAge: Int?,
    val isToday: Boolean
)

/**
 * Editorial event card: inset category accent, emoji + date rail on the left, category eyebrow,
 * serif title, countdown/repeat pills and reminder meta on the right. Tapping expands
 * notes/meta and quick actions (Edit, Wishes, Call, SMS, Delete) — all unchanged.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EventCard(
    event: Event,
    onClick: () -> Unit,
    onFavoriteClick: () -> Unit,
    modifier: Modifier = Modifier,
    onDeleteClick: (() -> Unit)? = null,
    onSendWishesClick: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val haptics = rememberHaptics()
    val accentColor = CategoryColor(event.category, event.color)
    val surfaceColor = MaterialTheme.colorScheme.surface
    val tintedContainer = remember(accentColor, surfaceColor) {
        accentColor.copy(alpha = 0.055f).compositeOver(surfaceColor)
    }
    var expanded by remember(event.id) { mutableStateOf(false) }
    val animationsOn = rememberAnimationsEnabled()
    val chevronRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = tween(if (animationsOn) RemindlyMotion.Micro else 0),
        label = "eventCardChevronRotation"
    )

    val display = remember(event) {
        val displayDate = EventDateUtils.nextOccurrenceDate(event)
        EventCardDisplay(
            formattedDate = displayDate.format(DATE_FORMATTER),
            day = displayDate.format(DAY_FORMATTER),
            month = displayDate.format(MONTH_FORMATTER).uppercase(),
            weekday = displayDate.format(WEEKDAY_FORMATTER),
            countdownText = EventDateUtils.getDetailedCountdownText(event),
            reminderBadgeText = ReminderTriggers.cardLabel(event),
            turnsAge = EventDateUtils.turnsAge(event),
            isToday = displayDate == java.time.LocalDate.now()
        )
    }
    val formattedDate = display.formattedDate
    val countdownText = display.countdownText
    val reminderBadgeText = display.reminderBadgeText
    val turnsAge = display.turnsAge

    // Card(onClick) keeps the press ripple clipped to the rounded shape (a bare
    // .clickable drew a square highlight outside the corners). pressScale comes first
    // so the glow and confetti shrink together with the card instead of leaving a gap.
    Card(
        onClick = {
            haptics.tick()
            expanded = !expanded
        },
        modifier = modifier
            .pressScale()
            .softGlowRing(active = display.isToday, color = accentColor)
            .celebrate(
                active = display.isToday,
                style = ParticleStyle.Confetti,
                trigger = event.id,
                particleCount = 30,
                durationMillis = 3_200
            )
            .fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = tintedContainer
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.72f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp, pressedElevation = 0.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().animateContentSize(
                animationSpec = if (animationsOn) {
                    spring(dampingRatio = 0.86f, stiffness = 420f)
                } else {
                    tween(0)
                }
            )
        ) {
            InsetCardAccent(color = accentColor)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, bottom = 14.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Max),
                    verticalAlignment = Alignment.Top
                ) {
                    // Date rail: event glyph, then day / month / weekday of the next occurrence.
                    Column(
                        modifier = Modifier.width(54.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        // Category identity: deterministic pastel soft surface,
                        // unless the user picked a custom event colour (then a
                        // translucent tint of that colour, as before).
                        val tileContainer = if (event.color.isBlank()) {
                            rememberCategoryPalette(event.category).soft
                        } else {
                            accentColor.copy(alpha = 0.20f)
                        }
                        PastelIconTile(
                            emoji = event.effectiveIcon(),
                            containerColor = tileContainer,
                            size = 50.dp,
                            shape = CardBlobShape
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = display.day,
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1
                        )
                        Text(
                            text = display.month,
                            style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 1.2.sp),
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                        Text(
                            text = display.weekday,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }

                    Spacer(modifier = Modifier.width(14.dp))

                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .width(1.dp)
                            .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f))
                    )

                    Spacer(modifier = Modifier.width(14.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = event.effectiveCategoryLabel().uppercase(),
                                style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 1.1.sp),
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            FavoriteToggleButton(
                                isFavorite = event.isFavorite,
                                onClick = {
                                    if (event.isFavorite) haptics.tick() else haptics.confirm()
                                    onFavoriteClick()
                                }
                            )
                        }

                        Spacer(modifier = Modifier.height(4.dp))

                        Text(
                            text = event.displayTitle(),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )

                        Spacer(modifier = Modifier.height(3.dp))

                        Text(
                            text = formattedDate,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            MetaPill(
                                text = if (turnsAge != null) {
                                    "$countdownText • Turns $turnsAge"
                                } else {
                                    countdownText
                                },
                                accentColor = accentColor
                            )
                            if (event.repeatRule != RepeatRule.NONE) {
                                MetaPill(
                                    text = event.repeatRule.displayName,
                                    icon = Icons.Default.Repeat
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(7.dp))

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Notifications,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = reminderBadgeText,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                AnimatedVisibility(
                    visible = expanded,
                    enter = expandVertically(animationSpec = tween(if (animationsOn) RemindlyMotion.Standard else 0)) +
                        fadeIn(tween(if (animationsOn) RemindlyMotion.Micro else 0)),
                    exit = shrinkVertically(animationSpec = tween(if (animationsOn) RemindlyMotion.Micro else 0)) +
                        fadeOut(tween(if (animationsOn) RemindlyMotion.Micro else 0))
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        EventCardExpandedContent(
                            event = event,
                            context = context,
                            onEditClick = { haptics.tick(); onClick() },
                            onDeleteClick = onDeleteClick?.let { del -> { haptics.reject(); del() } },
                            onSendWishesClick = onSendWishesClick?.let { w -> { haptics.tick(); w() } }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (expanded) "Less" else "Details",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.width(2.dp))
                    Icon(
                        imageVector = Icons.Default.KeyboardArrowDown,
                        contentDescription = if (expanded) "Collapse details" else "Expand details",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .size(19.dp)
                            .rotate(chevronRotation)
                    )
                }
            }
        }
    }
}

@Composable
private fun FavoriteToggleButton(
    isFavorite: Boolean,
    onClick: () -> Unit
) {
    val description = if (isFavorite) "Remove from favorites" else "Add to favorites"
    val animationsOn = rememberAnimationsEnabled()
    val heartScale by animateFloatAsState(
        targetValue = if (isFavorite) 1.12f else 1f,
        animationSpec = if (animationsOn) spring(dampingRatio = 0.48f, stiffness = 520f) else tween(0),
        label = "favoriteHeartScale"
    )
    Surface(
        onClick = onClick,
        modifier = Modifier
            .size(48.dp)
            .semantics { contentDescription = description },
        shape = CircleShape,
        color = if (isFavorite) {
            FavoriteGold.copy(alpha = 0.18f)
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
        }
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = if (isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                contentDescription = description,
                tint = if (isFavorite) FavoriteGold else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp).graphicsLayer { scaleX = heartScale; scaleY = heartScale }
            )
        }
    }
}

@Composable
private fun EventCardExpandedContent(
    event: Event,
    context: Context,
    onEditClick: () -> Unit,
    onDeleteClick: (() -> Unit)?,
    onSendWishesClick: (() -> Unit)?
) {
    Spacer(modifier = Modifier.height(14.dp))
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f))
    Spacer(modifier = Modifier.height(14.dp))

    if (event.notes.isNotBlank()) {
        Text(
            text = "NOTES",
            style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 1.2.sp),
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(6.dp))
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
        ) {
            Text(
                text = event.notes,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
            )
        }
        Spacer(modifier = Modifier.height(12.dp))
    }

    ExpandedMetaRow(
        icon = Icons.Default.Notifications,
        text = "Reminder: ${event.reminderType.displayName}"
    )
    ExpandedMetaRow(
        icon = Icons.Default.Repeat,
        text = "Repeat: ${event.repeatRule.displayName}"
    )
    if (event.contactPhone.isNotBlank()) {
        ExpandedMetaRow(
            icon = Icons.Default.Phone,
            text = "Phone: ${event.contactPhone.trim()}"
        )
    }

    Spacer(modifier = Modifier.height(14.dp))

    // With Call + SMS + Delete tiles the two text buttons get ~75dp each, too narrow for
    // icon + "Wishes" (it wrapped to "Wishe/s"), so drop their icons in that case.
    val crowded = event.contactPhone.isNotBlank()
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Button(
            onClick = onEditClick,
            modifier = Modifier
                .weight(1f)
                .height(48.dp),
            shape = RoundedCornerShape(16.dp),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp)
        ) {
            if (!crowded) {
                Icon(
                    imageVector = Icons.Default.Edit,
                    contentDescription = null,
                    modifier = Modifier.size(17.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
            }
            Text("Edit", style = MaterialTheme.typography.labelLarge, maxLines = 1, softWrap = false)
        }

        if (onSendWishesClick != null) {
            FilledTonalButton(
                onClick = onSendWishesClick,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp),
                shape = RoundedCornerShape(16.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp)
            ) {
                if (!crowded) {
                    Icon(
                        imageVector = Icons.Default.AutoAwesome,
                        contentDescription = null,
                        modifier = Modifier.size(17.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                }
                Text("Wishes", style = MaterialTheme.typography.labelLarge, maxLines = 1, softWrap = false)
            }
        }

        if (event.contactPhone.isNotBlank()) {
            val encodedPhone = Uri.encode(event.contactPhone.trim())
            QuickActionTile(
                icon = Icons.Default.Call,
                contentDescription = "Call ${event.contactPhone.trim()}",
                onClick = {
                    launchContactIntent(
                        context = context,
                        intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$encodedPhone")),
                        errorMessage = "No dialer app available"
                    )
                }
            )
            QuickActionTile(
                icon = Icons.Default.Sms,
                contentDescription = "Send SMS to ${event.contactPhone.trim()}",
                onClick = {
                    launchContactIntent(
                        context = context,
                        intent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:$encodedPhone")),
                        errorMessage = "No messaging app available"
                    )
                }
            )
        }

        if (onDeleteClick != null) {
            QuickActionTile(
                icon = Icons.Default.Delete,
                contentDescription = "Delete event",
                isDestructive = true,
                onClick = onDeleteClick
            )
        }
    }
}

@Composable
private fun ExpandedMetaRow(
    icon: ImageVector,
    text: String
) {
    Row(
        modifier = Modifier.padding(bottom = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(16.dp)
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun QuickActionTile(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    isDestructive: Boolean = false
) {
    Surface(
        onClick = onClick,
        modifier = Modifier
            .size(48.dp)
            .semantics { this.contentDescription = contentDescription },
        shape = RoundedCornerShape(16.dp),
        color = if (isDestructive) {
            MaterialTheme.colorScheme.errorContainer
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
        }
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = if (isDestructive) {
                    MaterialTheme.colorScheme.onErrorContainer
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

private fun launchContactIntent(
    context: Context,
    intent: Intent,
    errorMessage: String
) {
    runCatching {
        context.startActivity(intent)
    }.onFailure {
        Toast.makeText(context, errorMessage, Toast.LENGTH_SHORT).show()
    }
}
