package com.example

import android.app.Application
import com.example.data.local.ReminderDatabase
import com.example.data.repository.ReminderRepository
import com.example.notification.NotificationHelper

class ReminderApp : Application() {
    val database by lazy { ReminderDatabase.getDatabase(this) }
    val repository by lazy { ReminderRepository(database.reminderDao()) }

    override fun onCreate() {
        super.onCreate()
        NotificationHelper.createNotificationChannel(this)
    }
}
