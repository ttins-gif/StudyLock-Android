package com.ttinsgif.studylock

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Build
import androidx.core.app.NotificationCompat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Calendar

object LockScreenNotifier {
    private const val CHANNEL_ID = "studylock_lockscreen_silent"
    private const val NOTIFICATION_ID = 1001

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            // IMPORTANCE_LOW = Always visible on Lock Screen & Shade, 100% SILENT (no annoying sound!)
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Lịch học & Lịch thi Màn hình khóa (Im lặng)",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Ghim gọn lịch học, lịch thi hôm nay, deadline và câu động lực lên màn hình khóa."
                setSound(null, null)
                enableVibration(false)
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

        // Clean, scannable Collapsed Header
        val title = when {
            todayExams.isNotEmpty() -> "🚨 THI HÔM NAY • ${todayExams.first().subject}"
            todayClasses.isNotEmpty() -> "📚 $dateLabel • ${todayClasses.size} môn học"
            else -> "✨ $dateLabel • Hôm nay không có tiết"
        }

        val summaryText = when {
            todayExams.isNotEmpty() -> "${todayExams.first().startTime} • ${todayExams.first().room}"
            todayClasses.isNotEmpty() -> {
                val c = todayClasses.first()
                "${c.startTime}-${c.endTime} • ${c.subject} (${c.room})"
            }
            else -> "“$quote”"
        }

        // Clean, structured Expanded Lock Screen Card (InboxStyle)
        val inbox = NotificationCompat.InboxStyle()
            .setBigContentTitle(title)
            .setSummaryText("StudyLock • AT23N02")

        todayExams.forEach { exam ->
            inbox.addLine("🚨 THI ${exam.startTime} | ${exam.subject} (${exam.room})")
        }
        todayClasses.forEach { cls ->
            inbox.addLine("• ${cls.startTime}-${cls.endTime} | ${cls.subject} (${cls.room})")
        }
        if (nextDeadline != null) {
            inbox.addLine("⏰ Deadline: ${nextDeadline.title} (${nextDeadline.dueDate})")
        }
        inbox.addLine("✨ “$quote”")

        val openIntent = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_my_calendar)
            .setContentTitle(title)
            .setContentText(summaryText)
            .setStyle(inbox)
            .setColor(if (todayExams.isNotEmpty()) Color.parseColor("#EF4444") else Color.parseColor("#6366F1"))
            .setOngoing(true)
            .setSilent(true)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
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
