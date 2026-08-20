package com.example.data.model

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.Work
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.room.Entity
import androidx.room.PrimaryKey
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

enum class TaskCategory(
    val displayName: String,
    val primaryColorHex: Long,
    val containerColorHex: Long
) {
    WORK("Work / Jobs", 0xFF3B82F6, 0x1E3B82F6),
    HABIT("Daily Habits", 0xFF10B981, 0x1E10B981),
    DEADLINE("Urgent Deadlines", 0xFFEF4444, 0x1EEF4444),
    PERSONAL("Personal", 0xFF8B5CF6, 0x1E8B5CF6),
    HEALTH("Health & Wellness", 0xFF06B6D4, 0x1E06B6D4),
    GENERAL("General", 0xFF64748B, 0x1E64748B);

    fun getIcon(): ImageVector {
        return when (this) {
            WORK -> Icons.Default.Work
            HABIT -> Icons.Default.Repeat
            DEADLINE -> Icons.Default.Warning
            PERSONAL -> Icons.Default.Person
            HEALTH -> Icons.Default.Favorite
            GENERAL -> Icons.Default.CheckCircle
        }
    }
}

enum class TaskPriority(val label: String, val colorHex: Long) {
    URGENT("Urgent", 0xFFDC2626),
    HIGH("High", 0xFFF97316),
    MEDIUM("Medium", 0xFF3B82F6),
    LOW("Low", 0xFF64748B)
}

enum class RecurrenceType(val label: String) {
    NONE("One-time"),
    DAILY("Daily"),
    WEEKDAYS("Weekdays (Mon-Fri)"),
    WEEKLY("Weekly"),
    MONTHLY("Monthly")
}

@Entity(tableName = "reminder_items")
data class ReminderItem(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val notes: String = "",
    val category: TaskCategory = TaskCategory.GENERAL,
    val priority: TaskPriority = TaskPriority.MEDIUM,
    val dueDateEpochMillis: Long? = null,
    val timeFormatted: String? = null,
    val recurrence: RecurrenceType = RecurrenceType.NONE,
    val reminderStrategy: String = "Remind on due time",
    val reminderOffsetMinutes: Int = 0,
    val isCompleted: Boolean = false,
    val needsClarification: Boolean = false,
    val clarifyingQuestion: String = "",
    val createdAt: Long = System.currentTimeMillis()
) {
    fun isDueToday(): Boolean {
        if (dueDateEpochMillis == null) return false
        val today = Calendar.getInstance()
        val target = Calendar.getInstance().apply { timeInMillis = dueDateEpochMillis }
        return today.get(Calendar.YEAR) == target.get(Calendar.YEAR) &&
                today.get(Calendar.DAY_OF_YEAR) == target.get(Calendar.DAY_OF_YEAR)
    }

    fun isDueSoonOrUrgent(): Boolean {
        if (isCompleted) return false
        if (priority == TaskPriority.URGENT || category == TaskCategory.DEADLINE) return true
        if (isDueToday()) return true
        if (recurrence == RecurrenceType.DAILY || recurrence == RecurrenceType.WEEKDAYS) return true
        if (dueDateEpochMillis != null) {
            val now = System.currentTimeMillis()
            val diffHours = (dueDateEpochMillis - now) / (1000 * 60 * 60)
            return diffHours in 0..48
        }
        return false
    }

    fun getDisplayDate(): String {
        if (recurrence == RecurrenceType.DAILY) return "Every Day"
        if (recurrence == RecurrenceType.WEEKDAYS) return "Every Weekday"
        if (dueDateEpochMillis == null) return "No date set"
        val sdf = SimpleDateFormat("EEE, MMM d", Locale.getDefault())
        return sdf.format(Date(dueDateEpochMillis))
    }
}
