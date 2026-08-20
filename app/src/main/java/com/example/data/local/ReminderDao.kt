package com.example.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.TypeConverter
import androidx.room.Update
import com.example.data.model.RecurrenceType
import com.example.data.model.ReminderItem
import com.example.data.model.TaskCategory
import com.example.data.model.TaskPriority
import kotlinx.coroutines.flow.Flow

class Converters {
    @TypeConverter
    fun fromCategory(category: TaskCategory): String = category.name

    @TypeConverter
    fun toCategory(value: String): TaskCategory = runCatching {
        TaskCategory.valueOf(value)
    }.getOrDefault(TaskCategory.GENERAL)

    @TypeConverter
    fun fromPriority(priority: TaskPriority): String = priority.name

    @TypeConverter
    fun toPriority(value: String): TaskPriority = runCatching {
        TaskPriority.valueOf(value)
    }.getOrDefault(TaskPriority.MEDIUM)

    @TypeConverter
    fun fromRecurrence(recurrence: RecurrenceType): String = recurrence.name

    @TypeConverter
    fun toRecurrence(value: String): RecurrenceType = runCatching {
        RecurrenceType.valueOf(value)
    }.getOrDefault(RecurrenceType.NONE)
}

@Dao
interface ReminderDao {
    @Query("SELECT * FROM reminder_items ORDER BY isCompleted ASC, dueDateEpochMillis ASC, createdAt DESC")
    fun getAllReminders(): Flow<List<ReminderItem>>

    @Query("SELECT * FROM reminder_items WHERE isCompleted = 0 ORDER BY dueDateEpochMillis ASC")
    fun getActiveReminders(): Flow<List<ReminderItem>>

    @Query("SELECT * FROM reminder_items WHERE id = :id")
    suspend fun getReminderById(id: Long): ReminderItem?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertReminder(item: ReminderItem): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<ReminderItem>): List<Long>

    @Update
    suspend fun updateReminder(item: ReminderItem)

    @Delete
    suspend fun deleteReminder(item: ReminderItem)

    @Query("DELETE FROM reminder_items WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("UPDATE reminder_items SET isCompleted = :isCompleted WHERE id = :id")
    suspend fun setCompleted(id: Long, isCompleted: Boolean)

    @Query("DELETE FROM reminder_items")
    suspend fun clearAll()
}
