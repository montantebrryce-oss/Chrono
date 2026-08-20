package com.example

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.example.data.model.RecurrenceType
import com.example.data.model.ReminderItem
import com.example.data.model.TaskCategory
import com.example.data.model.TaskPriority
import com.example.ui.components.DailyFocusCard
import com.example.ui.theme.MyApplicationTheme
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = RobolectricDeviceQualifiers.Pixel8, sdk = [36])
class GreetingScreenshotTest {

  @get:Rule val composeTestRule = createComposeRule()

  @Test
  fun greeting_screenshot() {
    val sampleTasks = listOf(
        ReminderItem(
            id = 1,
            title = "Turn in Project Report",
            category = TaskCategory.DEADLINE,
            priority = TaskPriority.URGENT,
            timeFormatted = "5:00 PM",
            reminderStrategy = "Remind 1 day before & 1 hour before (4:00 PM)"
        )
    )

    composeTestRule.setContent {
      MyApplicationTheme {
        DailyFocusCard(
            dailyFocusPrompt = "⚡ Daily Focus: 1 urgent task needs your attention today!",
            urgentTasks = sampleTasks,
            onToggleComplete = {},
            onTriggerTest = {},
            onOpenSummary = {}
        )
      }
    }

    composeTestRule.onRoot().captureRoboImage(filePath = "src/test/screenshots/greeting.png")
  }
}
