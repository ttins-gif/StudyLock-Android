package com.ttinsgif.studylock

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import java.time.LocalDate
import java.time.format.DateTimeFormatter

class StudyLockWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val state = ScheduleRepository(context).loadCached()
        for (id in appWidgetIds) {
            updateWidget(context, appWidgetManager, id, state)
        }
    }

    companion object {
        fun updateAll(context: Context, state: ScheduleState? = null) {
            val manager = AppWidgetManager.getInstance(context)
            val component = ComponentName(context, StudyLockWidgetProvider::class.java)
            val ids = manager.getAppWidgetIds(component)
            if (ids.isEmpty()) return
            val data = state ?: ScheduleRepository(context).loadCached()
            ids.forEach { id -> updateWidget(context, manager, id, data) }
        }

        private fun updateWidget(
            context: Context,
            manager: AppWidgetManager,
            widgetId: Int,
            state: ScheduleState
        ) {
            val today = LocalDate.now()
            val vnDay = ClassSession.vnWeekday(today)
            val dateLabel = "${ClassSession.weekdayLabel(vnDay)}, ${today.format(DateTimeFormatter.ofPattern("dd/MM"))}"

            val todayExams = state.exams.filter { it.isToday(today) }.sortedBy { it.startTime }
            val todayClasses = state.classes
                .filter { it.weekday == vnDay && it.isActiveOn(today) }
                .sortedBy { it.startMinutes() }
            val nextDeadline = state.deadlines.firstOrNull { !it.isCompleted }
            val quote = DailyQuotes.forDate(today)

            val views = RemoteViews(context.packageName, R.layout.widget_studylock)
            views.setTextViewText(R.id.widget_date, "📅 $dateLabel")

            if (todayExams.isNotEmpty()) {
                val examText = todayExams.joinToString("\n") {
                    "🚨 THI ${it.startTime}: ${it.subject} (${it.room})"
                }
                views.setTextViewText(R.id.widget_exam, examText)
                views.setViewVisibility(R.id.widget_exam, View.VISIBLE)
            } else {
                views.setViewVisibility(R.id.widget_exam, View.GONE)
            }

            if (todayClasses.isNotEmpty()) {
                val classText = todayClasses.joinToString("\n") {
                    "• ${it.startTime}-${it.endTime} | ${it.subject} (${it.room})"
                }
                views.setTextViewText(R.id.widget_classes, classText)
            } else {
                views.setTextViewText(R.id.widget_classes, "☀️ Hôm nay không có tiết học")
            }

            if (nextDeadline != null) {
                views.setTextViewText(R.id.widget_deadline, "⏰ Deadline: ${nextDeadline.title} (${nextDeadline.dueDate})")
                views.setViewVisibility(R.id.widget_deadline, View.VISIBLE)
            } else {
                views.setViewVisibility(R.id.widget_deadline, View.GONE)
            }

            views.setTextViewText(R.id.widget_quote, "✨ “$quote”")

            val openIntent = PendingIntent.getActivity(
                context,
                100,
                Intent(context, MainActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_root, openIntent)

            manager.updateAppWidget(widgetId, views)
        }
    }
}
