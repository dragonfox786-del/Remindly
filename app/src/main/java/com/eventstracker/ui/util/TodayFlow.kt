package com.eventstracker.ui.util

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime

/** Emits the current local date and again whenever it changes (checked at most every minute). */
fun todayFlow(): Flow<LocalDate> = flow {
    while (true) {
        val now = LocalDateTime.now()
        emit(now.toLocalDate())
        val untilMidnight = Duration.between(now, now.toLocalDate().plusDays(1).atStartOfDay()).toMillis()
        // Cap the wait so device sleep / clock changes are picked up promptly.
        delay(untilMidnight.coerceIn(1_000L, 60_000L))
    }
}.distinctUntilChanged()

@Composable
fun rememberToday(): State<LocalDate> {
    val flow = remember { todayFlow() }
    return flow.collectAsState(initial = LocalDate.now())
}
