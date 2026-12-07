package com.eventstracker.ui.screens.splash

import androidx.lifecycle.ViewModel
import com.eventstracker.data.local.SettingsDataStore
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import javax.inject.Inject

/**
 * Exposes onboarding completion status to route the splash screen cleanly.
 */
@HiltViewModel
class SplashViewModel @Inject constructor(
    private val settingsDataStore: SettingsDataStore
) : ViewModel() {

    val hasCompletedOnboarding: Flow<Boolean> = settingsDataStore.hasCompletedOnboarding

    suspend fun isOnboardingCompleted(): Boolean =
        settingsDataStore.hasCompletedOnboarding.first()
}
