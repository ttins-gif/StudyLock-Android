package com.ttinsgif.studylock

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.view.View
import android.widget.RemoteViews
import androidx.core.app.NotificationCompat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Calendar

object LockScreenNotifier {
    // New channel ID for Xiaomi HyperOS / MIUI: IMPORTANCE_DEFAULT (required to show on HyperOS Lock Screen)
    // while explicitly disabling sound & vibration so it stays 100% silent!
    private const val CHANNEL_ID = "studylock_hyperos_lockscreen_v2"
    private const val NOTIFICATION_ID = 1001

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val channel = NotificationChannel(
                CHANNEL_ID,
                "StudyLock Màn hình khóa (HyperOS - Im lặng)",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Hiển thị thẻ Widget lịch học, lịch thi, deadline & quote trên Màn hình khóa Xiaomi 13 Ultra (không âm thanh)."
                setSound(null, null)
                enableVibration(false)
                enableLights(false)
                lockscreenVisibility = NotificationCompat.VISIBILITY_PUBLIC
            }
            nm.createNotificationChannel(channel)
        }
    }

    fun showOrUpdate(context: Context, state: ScheduleState) {
        ensureChannel(context)
        val today = LocalDate.now()
        val weekday = ClassSession.vnWeekday(today)
        val dateLabel = "${ClassSession.weekdayLabel(weekday)}, ${today.format(DateTimeFormatter.ofPattern("dd/MM"))}"

        val todayExams = state.exams.filter { it.isToday(today) }.sortedBy { it.startTime }
        val todayClasses = state.classes
            .filter { it.weekday == weekday && it.isActiveOn(today) }
            .sortedBy { it.startMinutes() }
        val nextDeadline = state.deadlines.firstOrNull { !it.isCompleted }
        val quote = DailyQuotes.forDate(today)

        // Custom sleek AMOLED Widget-style card for Xiaomi 13 Ultra Lock Screen
        val customView = RemoteViews(context.packageName, R.layout.widget_studylock).apply {
            setTextViewText(R.id.widget_date, "📅 $dateLabel")
            if (todayExams.isNotEmpty()) {
                val examText = todayExams.joinToString("\n") {
                    "🚨 THI ${it.startTime}: ${it.subject} (${it.room})"
                }
                setTextViewText(R.id.widget_exam, examText)
                setViewVisibility(R.id.widget_exam, View.VISIBLE)
            } else {
                setViewVisibility(R.id.widget_exam, View.GONE)
            }

            if (todayClasses.isNotEmpty()) {
                val classText = todayClasses.joinToString("\n") {
                    "• ${it.startTime}-${it.endTime} | ${it.subject} (${it.room})"
                }
                setTextViewText(R.id.widget_classes, classText)
            } else {
                setTextViewText(R.id.widget_classes, "☀️ Hôm nay không có tiết học")
            }

            if (nextDeadline != null) {
                setTextViewText(R.id.widget_deadline, "⏰ Deadline: ${nextDeadline.title} (${nextDeadline.dueDate})")
                setViewVisibility(R.id.widget_deadline, View.VISIBLE)
            } else {
                setViewVisibility(R.id.widget_deadline, View.GONE)
            }

            setTextViewText(R.id.widget_quote, "✨ “$quote”")
        }

        val collapsedTitle = when {
            todayExams.isNotEmpty() -> "🚨 THI HÔM NAY • ${todayExams.first().subject}"
            todayClasses.isNotEmpty() -> "📚 $dateLabel • ${todayClasses.size} môn học"
            else -> "✨ $dateLabel • Hôm nay rảnh"
        }

        val openIntent = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_my_calendar)
            .setContentTitle(collapsedTitle)
            .setStyle(NotificationCompat.DecoratedCustomViewStyle())
            .setCustomContentView(customView)
            .setCustomBigContentView(customView)
            .setColor(if (todayExams.isNotEmpty()) Color.parseColor("#EF4444") else Color.parseColor("#6366F1"))
            .setOngoing(true)
            .setSilent(true)
            .setOnlyAlertOnce(true)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(openIntent)
            .build()

        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(NOTIFICATION_ID, notification)
        StudyLockWidgetProvider.updateAll(context, state)
    }

    fun scheduleMidnightRefresh(context: Context) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(context, DailyRefreshReceiver::class.java).apply {
            action = "com.ttinsgif.studylock.ACTION_DAILY_REFRESH"
        }
        val pi = PendingIntent.getBroadcast(
            context,
            2001,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val cal = Calendar.getInstance().apply {
            add(Calendar.DAY_OF_YEAR, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 5)
            set(Calendar.SECOND, 0)
        }
        am.setInexactRepeating(
            AlarmManager.RTC_WAKEUP,
            cal.timeInMillis,
            AlarmManager.INTERVAL_DAY,
            pi
        )
    }
}
