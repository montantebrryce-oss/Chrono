package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.RecurrenceType
import com.example.data.model.TaskCategory
import com.example.parser.OfflineTaskParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("Reminder Assistant", appName)
  }

  @Test
  fun `test offline task parser with user sample request`() {
    val input = "I need to turn in my project report on Friday at 5 PM and take my medication every morning at 8 AM"
    val result = OfflineTaskParser.parse(input)

    assertEquals(2, result.tasks.size)

    val reportTask = result.tasks.find { it.title.contains("report", ignoreCase = true) }
    assertNotNull(reportTask)
    assertEquals(TaskCategory.DEADLINE, reportTask?.category)
    assertEquals("5:00 PM", reportTask?.timeFormatted)
    assertTrue(reportTask?.reminderStrategy?.contains("Remind") == true)

    val medTask = result.tasks.find { it.title.contains("medication", ignoreCase = true) }
    assertNotNull(medTask)
    assertEquals(TaskCategory.HEALTH, medTask?.category)
    assertEquals(RecurrenceType.DAILY, medTask?.recurrence)
    assertEquals("8:00 AM", medTask?.timeFormatted)
    assertTrue(medTask?.reminderStrategy?.contains("Daily") == true)
  }

  @Test
  fun `test clarification trigger when date and time missing`() {
    val input = "Clean the garage"
    val result = OfflineTaskParser.parse(input)

    assertEquals(1, result.tasks.size)
    val task = result.tasks[0]
    assertTrue(task.needsClarification)
    assertTrue(task.clarifyingQuestion.contains("Clean the garage", ignoreCase = true))
  }
}
