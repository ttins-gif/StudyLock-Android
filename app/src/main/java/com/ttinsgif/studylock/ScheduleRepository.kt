package com.ttinsgif.studylock

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class ScheduleState(
    val classes: List<ClassSession> = emptyList(),
    val exams: List<ExamItem> = emptyList(),
    val deadlines: List<DeadlineItem> = emptyList()
)

class ScheduleRepository(private val context: Context) {
    private val prefs = context.getSharedPreferences("studylock_prefs", Context.MODE_PRIVATE)

    companion object {
        const val GITHUB_RAW_URL =
            "https://raw.githubusercontent.com/ttins-gif/StudyLock-iOS/main/data/schedule.json"
        private const val KEY_REMOTE_JSON = "remote_schedule_json"
        private const val KEY_LOCAL_DEADLINES = "local_deadlines_json"
    }

    fun loadCached(): ScheduleState {
        val raw = prefs.getString(KEY_REMOTE_JSON, null)
        val parsed = if (raw != null) parseScheduleJson(raw) else ScheduleState()
        val localDL = loadLocalDeadlines()
        val mergedDL = (parsed.deadlines + localDL).associateBy { it.id }.values.toList()
        return parsed.copy(deadlines = mergedDL)
    }

    suspend fun syncFromGitHub(): Result<ScheduleState> = withContext(Dispatchers.IO) {
        runCatching {
            val conn = (URL("$GITHUB_RAW_URL?t=${System.currentTimeMillis()}").openConnection() as HttpURLConnection).apply {
                connectTimeout = 12_000
                readTimeout = 12_000
                useCaches = false
            }
            val code = conn.responseCode
            if (code !in 200..299) error("HTTP $code")
            val text = conn.inputStream.bufferedReader().use { it.readText() }
            conn.disconnect()
            prefs.edit().putString(KEY_REMOTE_JSON, text).apply()
            loadCached()
        }
    }

    fun saveDeadlines(list: List<DeadlineItem>) {
        val arr = JSONArray()
        list.forEach { d ->
            arr.put(JSONObject().apply {
                put("id", d.id)
                put("title", d.title)
                put("course", d.course)
                put("dueDate", d.dueDate)
                put("priority", d.priority)
                put("isCompleted", d.isCompleted)
            })
        }
        prefs.edit().putString(KEY_LOCAL_DEADLINES, arr.toString()).apply()
    }

    private fun loadLocalDeadlines(): List<DeadlineItem> {
        val raw = prefs.getString(KEY_LOCAL_DEADLINES, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                DeadlineItem(
                    id = o.optString("id"),
                    title = o.optString("title"),
                    course = o.optString("course"),
                    dueDate = o.optString("dueDate"),
                    priority = o.optString("priority", "medium"),
                    isCompleted = o.optBoolean("isCompleted", false)
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun parseScheduleJson(text: String): ScheduleState {
        val root = JSONObject(text)
        val classesArr = root.optJSONArray("classes") ?: JSONArray()
        val classes = (0 until classesArr.length()).map { i ->
            val o = classesArr.getJSONObject(i)
            ClassSession(
                id = o.optString("id"),
                subject = o.optString("subject"),
                room = o.optString("room"),
                lecturer = o.optString("lecturer"),
                weekday = o.optInt("weekday"),
                startTime = o.optString("startTime"),
                endTime = o.optString("endTime"),
                period = o.optString("period"),
                startDate = o.optString("startDate").ifBlank { null },
                endDate = o.optString("endDate").ifBlank { null }
            )
        }

        val examsArr = root.optJSONArray("exams") ?: JSONArray()
        val exams = (0 until examsArr.length()).map { i ->
            val o = examsArr.getJSONObject(i)
            ExamItem(
                id = o.optString("id"),
                subject = o.optString("subject"),
                date = o.optString("date"),
                startTime = o.optString("startTime"),
                endTime = o.optString("endTime"),
                room = o.optString("room"),
                seat = o.optString("seat"),
                note = o.optString("note")
            )
        }

        val dlArr = root.optJSONArray("deadlines") ?: JSONArray()
        val deadlines = (0 until dlArr.length()).map { i ->
            val o = dlArr.getJSONObject(i)
            DeadlineItem(
                id = o.optString("id"),
                title = o.optString("title"),
                course = o.optString("course"),
                dueDate = o.optString("dueDate"),
                priority = o.optString("priority", "medium"),
                isCompleted = o.optBoolean("isCompleted", false)
            )
        }
        return ScheduleState(classes, exams, deadlines)
    }
}
