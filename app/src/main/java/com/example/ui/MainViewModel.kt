package com.example.ui

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ReminderApp
import com.example.data.model.RecurrenceType
import com.example.data.model.ReminderItem
import com.example.data.model.TaskCategory
import com.example.data.model.TaskPriority
import com.example.notification.NotificationHelper
import com.example.parser.GeminiTaskParser
import com.example.parser.OfflineTaskParser
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.Calendar

data class MainUiState(
    val reminders: List<ReminderItem> = emptyList(),
    val filteredReminders: List<ReminderItem> = emptyList(),
    val dailyFocusReminders: List<ReminderItem> = emptyList(),
    val selectedCategory: TaskCategory? = null,
    val searchQuery: String = "",
    val isParsing: Boolean = false,
    val inputText: String = "",
    val latestSummary: String? = null,
    val dailyFocusPrompt: String = "⚡ Daily Focus: Stay on top of your daily routines and deadlines.",
    val clarificationTask: ReminderItem? = null,
    val showAddEditDialog: Boolean = false,
    val editingTask: ReminderItem? = null,
    val showSummarySheet: Boolean = false,
    val toastMessage: String? = null
)

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = (application as ReminderApp).repository

    private val _selectedCategory = MutableStateFlow<TaskCategory?>(null)
    private val _searchQuery = MutableStateFlow("")
    private val _isParsing = MutableStateFlow(false)
    private val _inputText = MutableStateFlow("")
    private val _latestSummary = MutableStateFlow<String?>(null)
    private val _dailyFocusPrompt = MutableStateFlow("⚡ Daily Focus: Stay on top of your daily routines and deadlines.")
    private val _clarificationTask = MutableStateFlow<ReminderItem?>(null)
    private val _showAddEditDialog = MutableStateFlow(false)
    private val _editingTask = MutableStateFlow<ReminderItem?>(null)
    private val _showSummarySheet = MutableStateFlow(false)
    private val _toastMessage = MutableStateFlow<String?>(null)

    val uiState: StateFlow<MainUiState> = combine(
        repository.allReminders,
        _selectedCategory,
        _searchQuery,
        _isParsing,
        _inputText,
        _latestSummary,
        _dailyFocusPrompt,
        _clarificationTask,
        _showAddEditDialog,
        _editingTask,
        _showSummarySheet,
        _toastMessage
    ) { params ->
        @Suppress("UNCHECKED_CAST")
        val reminders = params[0] as List<ReminderItem>
        val category = params[1] as TaskCategory?
        val query = params[2] as String
        val isParsing = params[3] as Boolean
        val inputText = params[4] as String
        val latestSummary = params[5] as String?
        val dailyFocusPrompt = params[6] as String
        val clarificationTask = params[7] as ReminderItem?
        val showAddEditDialog = params[8] as Boolean
        val editingTask = params[9] as ReminderItem?
        val showSummarySheet = params[10] as Boolean
        val toastMessage = params[11] as String?

        val filtered = reminders.filter { item ->
            (category == null || item.category == category) &&
                    (query.isBlank() || item.title.contains(query, ignoreCase = true) || item.reminderStrategy.contains(query, ignoreCase = true))
        }

        val dailyFocus = reminders.filter { it.isDueSoonOrUrgent() && !it.isCompleted }

        MainUiState(
            reminders = reminders,
            filteredReminders = filtered,
            dailyFocusReminders = dailyFocus,
            selectedCategory = category,
            searchQuery = query,
            isParsing = isParsing,
            inputText = inputText,
            latestSummary = latestSummary,
            dailyFocusPrompt = dailyFocusPrompt,
            clarificationTask = clarificationTask,
            showAddEditDialog = showAddEditDialog,
            editingTask = editingTask,
            showSummarySheet = showSummarySheet,
            toastMessage = toastMessage
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = MainUiState()
    )

    init {
        // Pre-populate with sample tasks if empty on first run
        viewModelScope.launch {
            repository.allReminders.collect { list ->
                if (list.isEmpty()) {
                    populateDefaultSchedule()
                }
            }
        }
    }

    private suspend fun populateDefaultSchedule() {
        val calFriday = Calendar.getInstance().apply {
            val currentDay = get(Calendar.DAY_OF_WEEK)
            val daysUntilFriday = (Calendar.FRIDAY - currentDay + 7) % 7
            add(Calendar.DAY_OF_YEAR, if (daysUntilFriday == 0) 7 else daysUntilFriday)
            set(Calendar.HOUR_OF_DAY, 17)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
        }

        val sampleTasks = listOf(
            ReminderItem(
                title = "Turn in Project Report",
                category = TaskCategory.DEADLINE,
                priority = TaskPriority.URGENT,
                dueDateEpochMillis = calFriday.timeInMillis,
                timeFormatted = "5:00 PM",
                recurrence = RecurrenceType.NONE,
                reminderStrategy = "Remind 1 day before & 1 hour before (4:00 PM)",
                reminderOffsetMinutes = 60,
                isCompleted = false
            ),
            ReminderItem(
                title = "Take Morning Medication & Vitamins",
                category = TaskCategory.HABIT,
                priority = TaskPriority.HIGH,
                dueDateEpochMillis = Calendar.getInstance().apply {
                    set(Calendar.HOUR_OF_DAY, 8)
                    set(Calendar.MINUTE, 0)
                }.timeInMillis,
                timeFormatted = "8:00 AM",
                recurrence = RecurrenceType.DAILY,
                reminderStrategy = "Daily recurring at 8:00 AM",
                reminderOffsetMinutes = 0,
                isCompleted = false
            ),
            ReminderItem(
                title = "Weekly Sprint Planning & Review",
                category = TaskCategory.WORK,
                priority = TaskPriority.MEDIUM,
                dueDateEpochMillis = Calendar.getInstance().apply {
                    add(Calendar.DAY_OF_YEAR, 1)
                    set(Calendar.HOUR_OF_DAY, 10)
                    set(Calendar.MINUTE, 30)
                }.timeInMillis,
                timeFormatted = "10:30 AM",
                recurrence = RecurrenceType.WEEKLY,
                reminderStrategy = "Remind 30 minutes before (10:00 AM)",
                reminderOffsetMinutes = 30,
                isCompleted = false
            )
        )
        repository.insertAll(sampleTasks)
    }

    fun onInputTextChanged(newText: String) {
        _inputText.value = newText
    }

    fun onSearchQueryChanged(newQuery: String) {
        _searchQuery.value = newQuery
    }

    fun selectCategory(category: TaskCategory?) {
        _selectedCategory.value = category
    }

    fun dismissToast() {
        _toastMessage.value = null
    }

    fun parseAndSchedule(customInput: String? = null) {
        val textToParse = (customInput ?: _inputText.value).trim()
        if (textToParse.isBlank()) return

        viewModelScope.launch {
            _isParsing.value = true
            try {
                val result = GeminiTaskParser.parseWithAI(textToParse)
                _latestSummary.value = result.confirmationSummary
                _dailyFocusPrompt.value = result.dailyFocusPrompt

                val insertedIds = repository.insertAll(result.tasks)
                // Schedule notifications
                result.tasks.forEachIndexed { index, item ->
                    val id = insertedIds.getOrNull(index) ?: item.id
                    val itemWithId = item.copy(id = id)
                    if (itemWithId.dueDateEpochMillis != null) {
                        NotificationHelper.scheduleReminder(getApplication(), itemWithId)
                    }
                }

                // Check for clarification needs
                val pendingClarification = result.tasks.firstOrNull { it.needsClarification }
                if (pendingClarification != null) {
                    val realId = insertedIds.firstOrNull() ?: pendingClarification.id
                    _clarificationTask.value = pendingClarification.copy(id = realId)
                } else {
                    _clarificationTask.value = null
                }

                _inputText.value = ""
                _toastMessage.value = "Registered ${result.tasks.size} activities with reminder schedules!"
            } catch (e: Exception) {
                _toastMessage.value = "Error parsing activities: ${e.message}"
            } finally {
                _isParsing.value = false
            }
        }
    }

    fun resolveClarification(task: ReminderItem, dateOffsetDays: Int, hour: Int, minute: Int, timeLabel: String) {
        viewModelScope.launch {
            val cal = Calendar.getInstance().apply {
                add(Calendar.DAY_OF_YEAR, dateOffsetDays)
                set(Calendar.HOUR_OF_DAY, hour)
                set(Calendar.MINUTE, minute)
                set(Calendar.SECOND, 0)
            }

            val updated = task.copy(
                dueDateEpochMillis = cal.timeInMillis,
                timeFormatted = timeLabel,
                reminderStrategy = "Remind at $timeLabel",
                needsClarification = false,
                clarifyingQuestion = ""
            )

            repository.update(updated)
            NotificationHelper.scheduleReminder(getApplication(), updated)
            _clarificationTask.value = null
            _toastMessage.value = "Scheduled '${updated.title}' for $timeLabel"
        }
    }

    fun dismissClarification() {
        _clarificationTask.value = null
    }

    fun toggleComplete(item: ReminderItem) {
        viewModelScope.launch {
            val newStatus = !item.isCompleted
            repository.setCompleted(item.id, newStatus)
            if (newStatus) {
                NotificationHelper.cancelReminder(getApplication(), item.id)
                _toastMessage.value = "Completed '${item.title}'! Great job!"
            }
        }
    }

    fun deleteTask(item: ReminderItem) {
        viewModelScope.launch {
            repository.delete(item)
            NotificationHelper.cancelReminder(getApplication(), item.id)
            _toastMessage.value = "Removed '${item.title}'"
        }
    }

    fun saveTask(task: ReminderItem) {
        viewModelScope.launch {
            if (task.id == 0L) {
                val newId = repository.insert(task)
                val itemWithId = task.copy(id = newId)
                if (itemWithId.dueDateEpochMillis != null) {
                    NotificationHelper.scheduleReminder(getApplication(), itemWithId)
                }
                _toastMessage.value = "Created new reminder: ${task.title}"
            } else {
                repository.update(task)
                if (task.dueDateEpochMillis != null) {
                    NotificationHelper.scheduleReminder(getApplication(), task)
                }
                _toastMessage.value = "Updated reminder: ${task.title}"
            }
            _showAddEditDialog.value = false
            _editingTask.value = null
        }
    }

    fun openAddDialog() {
        _editingTask.value = null
        _showAddEditDialog.value = true
    }

    fun openEditDialog(item: ReminderItem) {
        _editingTask.value = item
        _showAddEditDialog.value = true
    }

    fun closeAddEditDialog() {
        _showAddEditDialog.value = false
        _editingTask.value = null
    }

    fun toggleSummarySheet(show: Boolean) {
        _showSummarySheet.value = show
    }

    fun triggerTestNotification(item: ReminderItem) {
        NotificationHelper.showNotification(
            context = getApplication(),
            taskId = if (item.id == 0L) System.currentTimeMillis() else item.id,
            title = item.title,
            category = item.category.displayName,
            strategy = item.reminderStrategy
        )
        _toastMessage.value = "🔔 Fired test notification for '${item.title}'"
    }

    fun clearAllReminders() {
        viewModelScope.launch {
            repository.clearAll()
            _toastMessage.value = "Cleared all schedule items"
        }
    }
}
