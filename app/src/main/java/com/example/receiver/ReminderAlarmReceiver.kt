package com.example.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.notification.NotificationHelper

class ReminderAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val taskId = intent.getLongExtra(NotificationHelper.EXTRA_TASK_ID, 0L)
        val title = intent.getStringExtra(NotificationHelper.EXTRA_TASK_TITLE) ?: "Upcoming Task"
        val category = intent.getStringExtra(NotificationHelper.EXTRA_TASK_CATEGORY) ?: "General"
        val strategy = intent.getStringExtra(NotificationHelper.EXTRA_TASK_STRATEGY) ?: "Reminder active"

        NotificationHelper.showNotification(
            context = context,
            taskId = taskId,
            title = title,
            category = category,
            strategy = strategy
        )
    }
}
