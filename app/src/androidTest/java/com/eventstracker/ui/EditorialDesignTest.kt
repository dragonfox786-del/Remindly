package com.eventstracker.ui

import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.eventstracker.domain.model.TimeFilter
import com.eventstracker.ui.components.HeaderIconButton
import com.eventstracker.ui.components.PageHeader
import com.eventstracker.ui.components.TimeFilterChips
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import com.eventstracker.ui.theme.RemindlyTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class EditorialDesignTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun timeFilterExposesSelectionAndUpdatesWhenTapped() {
        var selected = TimeFilter.TODAY
        composeRule.setContent {
            RemindlyTheme(themeMode = "Light") {
                TimeFilterChips(
                    selectedFilter = selected,
                    onFilterSelected = { selected = it }
                )
            }
        }

        composeRule.onNodeWithContentDescription("Today").assertIsSelected()
        composeRule.onNodeWithText("Tomorrow").performClick()

        composeRule.runOnIdle { assertEquals(TimeFilter.TOMORROW, selected) }
    }

    @Test
    fun editorialHeaderAndIconActionRemainAccessibleAndInteractive() {
        var clicked = false
        composeRule.setContent {
            RemindlyTheme(themeMode = "Dark") {
                PageHeader(
                    eyebrow = "Your schedule",
                    title = "Calendar",
                    subtitle = "Your moments, thoughtfully arranged"
                )
                HeaderIconButton(
                    icon = Icons.Default.Add,
                    contentDescription = "Add event",
                    onClick = { clicked = true }
                )
            }
        }

        composeRule.onNodeWithText("Calendar").assertExists()
        composeRule.onNodeWithText("YOUR SCHEDULE").assertExists()
        composeRule.onNodeWithContentDescription("Add event").performClick()
        composeRule.runOnIdle { assertTrue(clicked) }
    }

}
