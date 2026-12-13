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
        val tomorrow = today.plusDays(1)
        val weekday = ClassSession.vnWeekday(today)
        val tomorrowWeekday = ClassSession.vnWeekday(tomorrow)
        val dateLabel = "${ClassSession.weekdayLabel(weekday)}, ${today.format(DateTimeFormatter.ofPattern("dd/MM"))}"

        // Exams within next 7 days (0..7), auto-hidden once past!
        val upcomingExams7d = state.exams
            .filter { (it.daysUntil(today) ?: -1L) in 0L..7L }
            .sortedWith(compareBy({ it.date }, { it.startTime }))
        val todayClasses = state.classes
            .filter { it.weekday == weekday && it.isActiveOn(today) }
            .sortedBy { it.startMinutes() }
        val tomorrowClasses = state.classes
            .filter { it.weekday == tomorrowWeekday && it.isActiveOn(tomorrow) }
            .sortedBy { it.startMinutes() }
        val nextDeadline = state.deadlines.firstOrNull { !it.isCompleted }
        val quote = DailyQuotes.forDate(today)

        // Custom sleek AMOLED Widget-style card for Xiaomi 13 Ultra Lock Screen
        val customView = RemoteViews(context.packageName, R.layout.widget_studylock).apply {
            setTextViewText(R.id.widget_date, "📅 $dateLabel")
            if (upcomingExams7d.isNotEmpty()) {
                val examText = upcomingExams7d.take(2).joinToString("\n") { ex ->
                    val d = ex.daysUntil(today) ?: 0L
                    if (d == 0L) "🚨 THI HÔM NAY ${ex.startTime}: ${ex.subject} (${ex.room})"
                    else "⚠️ CÒN ${d} NGÀY THI (${ex.displayDate().take(5)} ${ex.startTime}): ${ex.subject} (${ex.room})"
                }
                setTextViewText(R.id.widget_exam, examText)
                setViewVisibility(R.id.widget_exam, View.VISIBLE)
            } else {
                setViewVisibility(R.id.widget_exam, View.GONE)
            }

            if (todayClasses.isNotEmpty()) {
                val classText = todayClasses.joinToString("\n") {
                    "• Hôm nay ${it.startTime}-${it.endTime} | ${it.subject} (${it.room})"
                }
                setTextViewText(R.id.widget_classes, classText)
            } else {
                setTextViewText(R.id.widget_classes, "☀️ Hôm nay không có tiết học")
            }

            val tomorrowLabel = ClassSession.weekdayLabel(tomorrowWeekday)
            if (tomorrowClasses.isNotEmpty()) {
                val first = tomorrowClasses.first()
                val more = if (tomorrowClasses.size > 1) " (+${tomorrowClasses.size - 1} môn)" else ""
                setTextViewText(R.id.widget_tomorrow, "⏭️ Ngày mai ($tomorrowLabel): ${first.startTime} ${first.subject} (${first.room})$more")
            } else {
                setTextViewText(R.id.widget_tomorrow, "⏭️ Ngày mai ($tomorrowLabel): Nghỉ (không có tiết)")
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
            upcomingExams7d.any { it.isToday(today) } -> "🚨 THI HÔM NAY • ${upcomingExams7d.first().subject}"
            upcomingExams7d.isNotEmpty() -> "⚠️ Còn ${upcomingExams7d.first().daysUntil(today)} ngày thi • ${upcomingExams7d.first().subject}"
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
            .setColor(if (upcomingExams7d.isNotEmpty()) Color.parseColor("#EF4444") else Color.parseColor("#6366F1"))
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
