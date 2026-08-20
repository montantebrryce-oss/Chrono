package com.example.parser

import android.util.Log
import com.example.BuildConfig
import com.example.data.model.RecurrenceType
import com.example.data.model.ReminderItem
import com.example.data.model.TaskCategory
import com.example.data.model.TaskPriority
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar
import java.util.concurrent.TimeUnit

object GeminiTaskParser {
    private const val TAG = "GeminiTaskParser"
    private const val BASE_URL = "https://generativelanguage.googleapis.com/v1beta/models/gemini-3.5-flash:generateContent"

    private val client = OkHttpClient.Builder()
        .connectTimeout(60, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .build()

    suspend fun parseWithAI(rawInput: String): ParsedTaskResult = withContext(Dispatchers.IO) {
        val apiKey = BuildConfig.GEMINI_API_KEY
        if (apiKey.isNullOrBlank() || apiKey == "MY_GEMINI_API_KEY" || apiKey == "DEFAULT_KEY") {
            Log.d(TAG, "No valid Gemini API key found. Using offline NLP parser.")
            return@withContext OfflineTaskParser.parse(rawInput)
        }

        try {
            val systemPrompt = """
                You are an expert Task & Activity Reminder Assistant.
                Parse user schedule text into structured task objects with reminder strategies.
                Current Date/Time reference: ${Calendar.getInstance().time}.
                
                Respond ONLY with a valid JSON object matching this schema:
                {
                  "confirmationSummary": "Direct, encouraging summary of registered tasks",
                  "dailyFocusPrompt": "Bold message highlighting urgent/immediate tasks",
                  "tasks": [
                    {
                      "title": "Clean concise task title",
                      "category": "WORK" | "HABIT" | "DEADLINE" | "PERSONAL" | "HEALTH" | "GENERAL",
                      "priority": "URGENT" | "HIGH" | "MEDIUM" | "LOW",
                      "timeFormatted": "e.g. 5:00 PM or 8:00 AM or null",
                      "recurrence": "NONE" | "DAILY" | "WEEKDAYS" | "WEEKLY" | "MONTHLY",
                      "daysFromNow": 0 for today, 1 for tomorrow, or day offset (integer, or null if no date),
                      "reminderStrategy": "e.g. Remind 1 day before & 1 hour before or Daily recurring at 8:00 AM",
                      "reminderOffsetMinutes": 60,
                      "needsClarification": true/false (true if date or time is missing),
                      "clarifyingQuestion": "Quick single question asking when they want to be reminded (if needsClarification is true, else empty)"
                    }
                  ]
                }
            """.trimIndent()

            val requestJson = JSONObject().apply {
                val contentsArray = JSONArray().apply {
                    put(JSONObject().apply {
                        val partsArray = JSONArray().apply {
                            put(JSONObject().apply {
                                put("text", "System: $systemPrompt\nUser Input: $rawInput")
                            })
                        }
                        put("parts", partsArray)
                    })
                }
                put("contents", contentsArray)

                val generationConfig = JSONObject().apply {
                    put("temperature", 0.2)
                    put("responseMimeType", "application/json")
                }
                put("generationConfig", generationConfig)
            }

            val requestBody = requestJson.toString().toRequestBody("application/json".toMediaType())
            val request = Request.Builder()
                .url("$BASE_URL?key=$apiKey")
                .post(requestBody)
                .build()

            val response = client.newCall(request).execute()
            val responseBody = response.body?.string()

            if (!response.isSuccessful || responseBody == null) {
                Log.w(TAG, "Gemini API error ${response.code}: $responseBody")
                return@withContext OfflineTaskParser.parse(rawInput)
            }

            val rootJson = JSONObject(responseBody)
            val candidates = rootJson.optJSONArray("candidates")
            val candidate = candidates?.optJSONObject(0)
            val contentObj = candidate?.optJSONObject("content")
            val parts = contentObj?.optJSONArray("parts")
            val rawText = parts?.optJSONObject(0)?.optString("text")

            if (rawText.isNullOrBlank()) {
                return@withContext OfflineTaskParser.parse(rawInput)
            }

            val parsedJson = JSONObject(rawText)
            val summary = parsedJson.optString("confirmationSummary", "Activities registered successfully.")
            val dailyFocus = parsedJson.optString("dailyFocusPrompt", "Daily Focus active.")
            val tasksArray = parsedJson.optJSONArray("tasks") ?: JSONArray()

            val parsedTasks = mutableListOf<ReminderItem>()
            for (i in 0 until tasksArray.length()) {
                val itemObj = tasksArray.getJSONObject(i)
                val title = itemObj.optString("title", "Task").replaceFirstChar { it.uppercase() }
                val catStr = itemObj.optString("category", "GENERAL")
                val category = runCatching { TaskCategory.valueOf(catStr) }.getOrDefault(TaskCategory.GENERAL)
                val prioStr = itemObj.optString("priority", "MEDIUM")
                val priority = runCatching { TaskPriority.valueOf(prioStr) }.getOrDefault(TaskPriority.MEDIUM)
                val recurrenceStr = itemObj.optString("recurrence", "NONE")
                val recurrence = runCatching { RecurrenceType.valueOf(recurrenceStr) }.getOrDefault(RecurrenceType.NONE)

                val timeFormatted = itemObj.optString("timeFormatted").takeIf { it.isNotBlank() && it != "null" }
                val reminderStrategy = itemObj.optString("reminderStrategy", "Remind on due time")
                val offset = itemObj.optInt("reminderOffsetMinutes", 0)
                val needsClarification = itemObj.optBoolean("needsClarification", false)
                val clarifyingQuestion = itemObj.optString("clarifyingQuestion", "")

                val daysOffset = if (itemObj.has("daysFromNow") && !itemObj.isNull("daysFromNow")) itemObj.getInt("daysFromNow") else null
                val dueEpoch: Long? = if (daysOffset != null) {
                    val cal = Calendar.getInstance().apply {
                        add(Calendar.DAY_OF_YEAR, daysOffset)
                        set(Calendar.HOUR_OF_DAY, 9)
                        set(Calendar.MINUTE, 0)
                        set(Calendar.SECOND, 0)
                    }
                    cal.timeInMillis
                } else null

                parsedTasks.add(
                    ReminderItem(
                        title = title,
                        category = category,
                        priority = priority,
                        dueDateEpochMillis = dueEpoch,
                        timeFormatted = timeFormatted,
                        recurrence = recurrence,
                        reminderStrategy = reminderStrategy,
                        reminderOffsetMinutes = offset,
                        needsClarification = needsClarification,
                        clarifyingQuestion = clarifyingQuestion
                    )
                )
            }

            if (parsedTasks.isEmpty()) {
                return@withContext OfflineTaskParser.parse(rawInput)
            }

            ParsedTaskResult(parsedTasks, summary, dailyFocus)
        } catch (e: Exception) {
            Log.e(TAG, "Error in Gemini parsing, falling back to offline NLP", e)
            OfflineTaskParser.parse(rawInput)
        }
    }
}
