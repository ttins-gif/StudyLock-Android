package com.ttinsgif.studylock

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

data class ClassSession(
    val id: String,
    val subject: String,
    val room: String,
    val lecturer: String = "",
    val weekday: Int, // 2 = Thứ 2 ... 7 = Thứ 7, 8 = Chủ Nhật
    val startTime: String,
    val endTime: String,
    val period: String = "",
    val startDate: String? = null,
    val endDate: String? = null
) {
    fun isActiveOn(date: LocalDate = LocalDate.now()): Boolean {
        val iso = date.format(DateTimeFormatter.ISO_LOCAL_DATE)
        if (!startDate.isNullOrBlank() && iso < startDate) return false
        if (!endDate.isNullOrBlank() && iso > endDate) return false
        return true
    }

    fun startMinutes(): Int = parseMinutes(startTime)
    fun endMinutes(): Int = parseMinutes(endTime)

    fun status(now: LocalTime = LocalTime.now()): String {
        val cur = now.hour * 60 + now.minute
        return when {
            cur in startMinutes()..endMinutes() -> "Đang học"
            cur < startMinutes() -> "Sắp tới"
            else -> "Đã qua"
        }
    }

    companion object {
        fun vnWeekday(date: LocalDate = LocalDate.now()): Int = when (date.dayOfWeek) {
            DayOfWeek.MONDAY -> 2
            DayOfWeek.TUESDAY -> 3
            DayOfWeek.WEDNESDAY -> 4
            DayOfWeek.THURSDAY -> 5
            DayOfWeek.FRIDAY -> 6
            DayOfWeek.SATURDAY -> 7
            DayOfWeek.SUNDAY -> 8
        }

        fun weekdayLabel(w: Int): String = when (w) {
            2 -> "Thứ 2"
            3 -> "Thứ 3"
            4 -> "Thứ 4"
            5 -> "Thứ 5"
            6 -> "Thứ 6"
            7 -> "Thứ 7"
            8 -> "Chủ Nhật"
            else -> "Thứ $w"
        }

        fun parseMinutes(hhmm: String): Int {
            val parts = hhmm.split(":")
            if (parts.size != 2) return 0
            return (parts[0].toIntOrNull() ?: 0) * 60 + (parts[1].toIntOrNull() ?: 0)
        }
    }
}

data class ExamItem(
    val id: String,
    val subject: String,
    val date: String, // yyyy-MM-dd
    val startTime: String,
    val endTime: String,
    val room: String,
    val seat: String = "",
    val note: String = ""
) {
    fun parsedDate(): LocalDate? = runCatching { LocalDate.parse(date) }.getOrNull()

    fun daysUntil(today: LocalDate = LocalDate.now()): Long? {
        val d = parsedDate() ?: return null
        return ChronoUnit.DAYS.between(today, d)
    }

    fun isToday(today: LocalDate = LocalDate.now()): Boolean = daysUntil(today) == 0L
    fun isPast(today: LocalDate = LocalDate.now()): Boolean = (daysUntil(today) ?: -1L) < 0L

    fun displayDate(): String {
        val d = parsedDate() ?: return date
        return d.format(DateTimeFormatter.ofPattern("dd/MM/yyyy"))
    }
}

data class DeadlineItem(
    val id: String,
    val title: String,
    val course: String,
    val dueDate: String,
    val priority: String = "medium",
    val isCompleted: Boolean = false
)

object DailyQuotes {
    private val quotes = listOf(
        "Mỗi ngày tiến bộ 1%, sau một học kỳ bạn sẽ vượt xa chính mình của hôm nay.",
        "Kỷ luật tạo nên tự do — hoàn thành bài học hôm nay để tối nay ngủ thật ngon.",
        "Khó khăn không làm bạn yếu đi, nó chỉ đang nâng cấp phiên bản tốt hơn của bạn.",
        "Đừng đợi có cảm hứng mới học, hãy bắt đầu 5 phút và cảm hứng sẽ tự đến.",
        "Một kỳ thi tốt được tạo nên từ những buổi ôn tập nhỏ bé nhưng đều đặn.",
        "Mục tiêu lớn bắt đầu từ việc không bỏ lỡ tiết học ngày hôm nay.",
        "Người kiên trì đi chậm vẫn sẽ về đích trước người thông minh nhưng bỏ cuộc.",
        "Hôm nay cố gắng thêm một chút, ngày mai nhìn bảng điểm sẽ mỉm cười.",
        "Đừng so sánh mình với người khác — hãy so sánh mình với ngày hôm qua.",
        "Mọi chuyên gia đều từng là người mới bắt đầu. Cứ làm từng bước một!",
        "Áp lực deadline hôm nay chính là bản lĩnh của bạn trong tương lai.",
        "Tập trung làm xong việc quan trọng nhất trước, mọi thứ còn lại sẽ nhẹ tênh.",
        "Bạn không cần hoàn hảo ngay lập tức, chỉ cần không dừng lại.",
        "Kiến thức hôm nay bạn tích lũy không bao giờ phản bội bạn.",
        "Học chủ động, thi bình tĩnh, kết quả sẽ tự chứng minh.",
        "Một ngày mới là một cơ hội mới để làm tốt hơn hôm qua.",
        "Thành công là tổng hợp của những nỗ lực nhỏ lặp đi lặp lại mỗi ngày.",
        "Tin vào quá trình của bản thân. Bạn làm được!"
    )

    fun forDate(date: LocalDate = LocalDate.now()): String {
        val idx = (date.dayOfYear % quotes.size + quotes.size) % quotes.size
        return quotes[idx]
    }
}
