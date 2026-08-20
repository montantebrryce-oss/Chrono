package com.example.parser

import com.example.data.model.RecurrenceType
import com.example.data.model.ReminderItem
import com.example.data.model.TaskCategory
import com.example.data.model.TaskPriority
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.regex.Pattern

data class ParsedTaskResult(
    val tasks: List<ReminderItem>,
    val confirmationSummary: String,
    val dailyFocusPrompt: String
)

object OfflineTaskParser {

    fun parse(inputText: String): ParsedTaskResult {
        val trimmed = inputText.trim()
        if (trimmed.isEmpty()) {
            return ParsedTaskResult(emptyList(), "No input provided.", "")
        }

        // Split input into candidate task segments
        val segments = splitIntoTaskSegments(trimmed)
        val parsedTasks = mutableListOf<ReminderItem>()

        for (segment in segments) {
            val task = parseSingleSegment(segment)
            if (task != null) {
                parsedTasks.add(task)
            }
        }

        // If no tasks were extracted, create a general task
        if (parsedTasks.isEmpty()) {
            val fallback = createFallbackTask(trimmed)
            parsedTasks.add(fallback)
        }

        // Build Confirmation Summary & Daily Focus
        val summaryBuilder = StringBuilder()
        summaryBuilder.append("📋 Registered ${parsedTasks.size} ${if (parsedTasks.size == 1) "activity" else "activities"}:\n")
        parsedTasks.forEachIndexed { index, item ->
            summaryBuilder.append("${index + 1}. **${item.title}** (${item.category.displayName}) → 🔔 ${item.reminderStrategy}\n")
        }

        val urgentCount = parsedTasks.count { it.isDueSoonOrUrgent() }
        val dailyFocus = if (urgentCount > 0) {
            "⚡ Daily Focus: $urgentCount urgent / immediate ${if (urgentCount == 1) "task needs" else "tasks need"} your attention today!"
        } else {
            "🌟 Daily Focus: All upcoming routines & schedule are on track."
        }

        return ParsedTaskResult(parsedTasks, summaryBuilder.toString().trim(), dailyFocus)
    }

    private fun splitIntoTaskSegments(input: String): List<String> {
        // Split by newlines, bullet points, semicolons, or " and " if it separates sentences
        val lines = input.split(Regex("[\n\r;]+")).map { it.trim() }.filter { it.isNotBlank() }
        val result = mutableListOf<String>()

        for (line in lines) {
            // Clean leading bullet markers like -, *, 1., 2.
            val cleaned = line.replace(Regex("^[\\-*•\\d.]+\\s*"), "").trim()
            if (cleaned.contains(" and ", ignoreCase = true) &&
                (cleaned.contains("every", ignoreCase = true) ||
                 cleaned.contains(" at ", ignoreCase = true) ||
                 cleaned.contains(" on ", ignoreCase = true) ||
                 cleaned.contains("pm", ignoreCase = true) ||
                 cleaned.contains("am", ignoreCase = true))) {
                // Split on " and " when both parts look like tasks
                val parts = cleaned.split(Regex("\\s+and\\s+", RegexOption.IGNORE_CASE))
                result.addAll(parts.map { it.trim() }.filter { it.isNotBlank() })
            } else {
                result.add(cleaned)
            }
        }
        return if (result.isEmpty()) listOf(input) else result
    }

    private fun parseSingleSegment(segment: String): ReminderItem? {
        var text = segment.trim()
        if (text.isEmpty()) return null

        // Clean conversational prefixes like "I need to", "Please remind me to", "I have to", "Remember to"
        val prefixRegex = Regex("^(i need to|please remind me to|i have to|remember to|don't forget to|remind me to|schedule|i want to)\\s+", RegexOption.IGNORE_CASE)
        text = text.replace(prefixRegex, "").trim()

        val lower = text.lowercase(Locale.getDefault())

        // 1. Recurrence
        val isDaily = lower.contains("every morning") || lower.contains("every day") ||
                lower.contains("daily") || lower.contains("each morning") || lower.contains("each day") || lower.contains("every night")
        val isWeekday = lower.contains("every weekday") || lower.contains("weekdays") || lower.contains("monday to friday")
        val isWeekly = lower.contains("every week") || lower.contains("weekly") || lower.contains("every monday") || lower.contains("every friday")

        val recurrence = when {
            isWeekday -> RecurrenceType.WEEKDAYS
            isDaily -> RecurrenceType.DAILY
            isWeekly -> RecurrenceType.WEEKLY
            else -> RecurrenceType.NONE
        }

        // 2. Extract Time
        val timeExtract = extractTime(lower)
        val timeString = timeExtract?.first
        val hour24 = timeExtract?.second ?: 9
        val minute = timeExtract?.third ?: 0

        // 3. Extract Date / Day
        val dateCal = extractDate(lower, hour24, minute)
        val hasExplicitDate = dateCal != null || isDaily || isWeekday

        // 4. Categorize
        val category = determineCategory(lower)

        // 5. Priority
        val priority = determinePriority(lower, category)

        // 6. Title cleanup
        val title = cleanTitle(text)

        // 7. Reminder Strategy & Clarification
        val reminderStrategy: String
        val reminderOffset: Int
        val needsClarification: Boolean
        val clarifyingQuestion: String

        if (recurrence == RecurrenceType.DAILY) {
            reminderStrategy = if (timeString != null) "Daily recurring at $timeString" else "Daily recurring at 8:00 AM"
            reminderOffset = 0
            needsClarification = false
            clarifyingQuestion = ""
        } else if (recurrence == RecurrenceType.WEEKDAYS) {
            reminderStrategy = if (timeString != null) "Every weekday at $timeString" else "Every weekday at 9:00 AM"
            reminderOffset = 0
            needsClarification = false
            clarifyingQuestion = ""
        } else if (hasExplicitDate && dateCal != null) {
            reminderOffset = when (category) {
                TaskCategory.DEADLINE -> 60 // 1 hour before
                TaskCategory.WORK -> 60 // 1 hour before
                TaskCategory.HEALTH -> 120 // 2 hours before
                else -> 30
            }
            reminderStrategy = when (category) {
                TaskCategory.DEADLINE -> "Remind 1 day before & 1 hour before ($timeString)"
                TaskCategory.WORK -> "Remind 1 hour before ($timeString)"
                TaskCategory.HEALTH -> "Remind 2 hours before ($timeString)"
                else -> if (timeString != null) "Remind on time at $timeString" else "Remind morning of"
            }
            needsClarification = false
            clarifyingQuestion = ""
        } else {
            // Missing time or date!
            reminderStrategy = "No time scheduled (Tap to set)"
            reminderOffset = 0
            needsClarification = true
            clarifyingQuestion = "When would you like to be reminded to \"$title\"?"
        }

        return ReminderItem(
            title = title.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.getDefault()) else it.toString() },
            category = category,
            priority = priority,
            dueDateEpochMillis = dateCal?.timeInMillis,
            timeFormatted = timeString ?: if (isDaily) "8:00 AM" else null,
            recurrence = recurrence,
            reminderStrategy = reminderStrategy,
            reminderOffsetMinutes = reminderOffset,
            needsClarification = needsClarification,
            clarifyingQuestion = clarifyingQuestion
        )
    }

    private fun extractTime(text: String): Triple<String, Int, Int>? {
        // e.g. "at 5 pm", "5:30 PM", "8 AM", "at 14:00", "8am", "5pm", "12:00"
        val timeRegex = Pattern.compile("(\\b(?:at\\s+)?(\\d{1,2})(?::(\\d{2}))?\\s*(am|pm|a\\.m\\.|p\\.m\\.)\\b)", Pattern.CASE_INSENSITIVE)
        val matcher = timeRegex.matcher(text)
        if (matcher.find()) {
            val rawHour = matcher.group(2)?.toIntOrNull() ?: 9
            val minute = matcher.group(3)?.toIntOrNull() ?: 0
            val ampm = matcher.group(4)?.lowercase(Locale.getDefault()) ?: "am"
            val isPm = ampm.contains("p")

            val hour24 = when {
                isPm && rawHour < 12 -> rawHour + 12
                !isPm && rawHour == 12 -> 0
                else -> rawHour
            }
            val formatted = String.format(Locale.getDefault(), "%d:%02d %s", if (rawHour == 0) 12 else if (rawHour > 12) rawHour - 12 else rawHour, minute, if (isPm) "PM" else "AM")
            return Triple(formatted, hour24, minute)
        }

        // Military time e.g., "17:00"
        val militaryRegex = Pattern.compile("(\\b([01]?\\d|2[0-3]):([0-5]\\d)\\b)")
        val milMatcher = militaryRegex.matcher(text)
        if (milMatcher.find()) {
            val h = milMatcher.group(2)?.toIntOrNull() ?: 12
            val m = milMatcher.group(3)?.toIntOrNull() ?: 0
            val isPm = h >= 12
            val displayH = if (h == 0) 12 else if (h > 12) h - 12 else h
            val formatted = String.format(Locale.getDefault(), "%d:%02d %s", displayH, m, if (isPm) "PM" else "AM")
            return Triple(formatted, h, m)
        }

        if (text.contains("morning")) return Triple("8:00 AM", 8, 0)
        if (text.contains("noon") || text.contains("midday")) return Triple("12:00 PM", 12, 0)
        if (text.contains("afternoon")) return Triple("2:00 PM", 14, 0)
        if (text.contains("evening")) return Triple("6:00 PM", 18, 0)
        if (text.contains("night")) return Triple("9:00 PM", 21, 0)

        return null
    }

    private fun extractDate(text: String, hour: Int, minute: Int): Calendar? {
        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }

        val daysOfWeek = mapOf(
            "sunday" to Calendar.SUNDAY,
            "monday" to Calendar.MONDAY,
            "tuesday" to Calendar.TUESDAY,
            "wednesday" to Calendar.WEDNESDAY,
            "thursday" to Calendar.THURSDAY,
            "friday" to Calendar.FRIDAY,
            "saturday" to Calendar.SATURDAY
        )

        for ((dayName, dayConstant) in daysOfWeek) {
            if (text.contains(dayName)) {
                val currentDay = cal.get(Calendar.DAY_OF_WEEK)
                var daysToAdd = dayConstant - currentDay
                if (daysToAdd <= 0) {
                    daysToAdd += 7
                }
                cal.add(Calendar.DAY_OF_YEAR, daysToAdd)
                return cal
            }
        }

        if (text.contains("tomorrow")) {
            cal.add(Calendar.DAY_OF_YEAR, 1)
            return cal
        }

        if (text.contains("today") || text.contains("tonight") || text.contains("this morning") || text.contains("this afternoon") || text.contains("this evening")) {
            return cal
        }

        if (text.contains("this weekend") || text.contains("weekend")) {
            val currentDay = cal.get(Calendar.DAY_OF_WEEK)
            val daysToSat = (Calendar.SATURDAY - currentDay + 7) % 7
            cal.add(Calendar.DAY_OF_YEAR, if (daysToSat == 0) 7 else daysToSat)
            return cal
        }

        if (text.contains("next week")) {
            cal.add(Calendar.DAY_OF_YEAR, 7)
            return cal
        }

        return null
    }

    private fun determineCategory(text: String): TaskCategory {
        return when {
            text.contains("medication") || text.contains("pill") || text.contains("medicine") ||
                    text.contains("doctor") || text.contains("dentist") || text.contains("vitamin") ||
                    text.contains("workout") || text.contains("clinic") || text.contains("prescription") -> TaskCategory.HEALTH

            text.contains("habit") || text.contains("routine") || text.contains("every day") ||
                    text.contains("every morning") || text.contains("daily") || text.contains("water") ||
                    text.contains("journal") || text.contains("stretch") || text.contains("walk") ||
                    text.contains("read") || text.contains("teeth") -> TaskCategory.HABIT

            text.contains("turn in") || text.contains("due") || text.contains("deadline") ||
                    text.contains("urgent") || text.contains("asap") || text.contains("exam") ||
                    text.contains("submission") || text.contains("tax") || text.contains("bill") ||
                    text.contains("expire") -> TaskCategory.DEADLINE

            text.contains("report") || text.contains("project") || text.contains("meeting") ||
                    text.contains("client") || text.contains("email") || text.contains("presentation") ||
                    text.contains("sprint") || text.contains("interview") || text.contains("code") ||
                    text.contains("review") || text.contains("boss") || text.contains("team") ||
                    text.contains("job") || text.contains("work") || text.contains("office") -> TaskCategory.WORK

            text.contains("clean") || text.contains("garage") || text.contains("laundry") ||
                    text.contains("groceries") || text.contains("grocery") || text.contains("buy") ||
                    text.contains("call mom") || text.contains("dinner") || text.contains("birthday") ||
                    text.contains("car") || text.contains("home") -> TaskCategory.PERSONAL

            else -> TaskCategory.GENERAL
        }
    }

    private fun determinePriority(text: String, category: TaskCategory): TaskPriority {
        return when {
            text.contains("urgent") || text.contains("asap") || text.contains("emergency") ||
                    text.contains("immediately") || category == TaskCategory.DEADLINE -> TaskPriority.URGENT
            text.contains("important") || text.contains("turn in") || text.contains("critical") ||
                    category == TaskCategory.WORK -> TaskPriority.HIGH
            category == TaskCategory.HEALTH || category == TaskCategory.HABIT -> TaskPriority.MEDIUM
            else -> TaskPriority.LOW
        }
    }

    private fun cleanTitle(text: String): String {
        // Strip trailing time / schedule suffixes from the title for neat card presentation
        var cleaned = text
        val removePatterns = listOf(
            Regex("\\s+(on|by|at|every|each)\\s+(monday|tuesday|wednesday|thursday|friday|saturday|sunday|tomorrow|today|morning|evening|night|weekend).*", RegexOption.IGNORE_CASE),
            Regex("\\s+(at\\s+)?\\d{1,2}(:\\d{2})?\\s*(am|pm|a\\.m\\.|p\\.m\\.).*", RegexOption.IGNORE_CASE),
            Regex("\\s+every\\s+(morning|day|night|week|weekday).*", RegexOption.IGNORE_CASE)
        )
        for (pattern in removePatterns) {
            cleaned = cleaned.replace(pattern, "")
        }
        return if (cleaned.length < 3) text else cleaned.trim()
    }

    private fun createFallbackTask(input: String): ReminderItem {
        return ReminderItem(
            title = input.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.getDefault()) else it.toString() },
            category = determineCategory(input.lowercase(Locale.getDefault())),
            priority = TaskPriority.MEDIUM,
            reminderStrategy = "No schedule specified (Tap to set)",
            needsClarification = true,
            clarifyingQuestion = "When would you like to be reminded to \"$input\"?"
        )
    }
}
