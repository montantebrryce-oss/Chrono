package com.example.data.repository

import com.example.data.local.ReminderDao
import com.example.data.model.ReminderItem
import kotlinx.coroutines.flow.Flow

class ReminderRepository(private val dao: ReminderDao) {
    val allReminders: Flow<List<ReminderItem>> = dao.getAllReminders()
    val activeReminders: Flow<List<ReminderItem>> = dao.getActiveReminders()

    suspend fun insert(item: ReminderItem): Long = dao.insertReminder(item)

    suspend fun insertAll(items: List<ReminderItem>): List<Long> = dao.insertAll(items)

    suspend fun update(item: ReminderItem) = dao.updateReminder(item)

    suspend fun delete(item: ReminderItem) = dao.deleteReminder(item)

    suspend fun deleteById(id: Long) = dao.deleteById(id)

    suspend fun setCompleted(id: Long, completed: Boolean) = dao.setCompleted(id, completed)

    suspend fun getById(id: Long): ReminderItem? = dao.getReminderById(id)

    suspend fun clearAll() = dao.clearAll()
}
