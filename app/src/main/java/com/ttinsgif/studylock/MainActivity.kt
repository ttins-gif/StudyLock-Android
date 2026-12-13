package com.ttinsgif.studylock

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.UUID

class MainActivity : ComponentActivity() {
    private val requestNotifPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { _ -> }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            requestNotifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }

        val repo = ScheduleRepository(this)
        LockScreenNotifier.scheduleMidnightRefresh(this)

        setContent {
            val colorScheme = darkColorScheme(
                primary = Color(0xFF6366F1),
                background = Color(0xFF0B0F19),
                surface = Color(0xFF151B2B),
                surfaceVariant = Color(0xFF1E263B),
                onBackground = Color(0xFFF8FAFC),
                onSurface = Color(0xFFF8FAFC)
            )
            MaterialTheme(colorScheme = colorScheme) {
                StudyLockScreen(repo = repo, onUpdateLockScreen = { state ->
                    LockScreenNotifier.showOrUpdate(this, state)
                })
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StudyLockScreen(
    repo: ScheduleRepository,
    onUpdateLockScreen: (ScheduleState) -> Unit
) {
    var state by remember { mutableStateOf(repo.loadCached()) }
    var selectedTab by remember { mutableIntStateOf(0) }
    var isSyncing by remember { mutableStateOf(false) }
    var statusMsg by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        onUpdateLockScreen(state)
        isSyncing = true
        repo.syncFromGitHub().onSuccess { fresh ->
            state = fresh
            onUpdateLockScreen(fresh)
        }
        isSyncing = false
    }

    val today = LocalDate.now()
    val todayLabel = "${ClassSession.weekdayLabel(ClassSession.vnWeekday(today))}, ${
        today.format(DateTimeFormatter.ofPattern("dd/MM/yyyy"))
    } • AT23N02"

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color(0xFF0B0F19)),
                title = {
                    Column {
                        Text("StudyLock", fontWeight = FontWeight.ExtraBold, fontSize = 20.sp)
                        Text(todayLabel, fontSize = 12.sp, color = Color(0xFF94A3B8))
                    }
                },
                actions = {
                    IconButton(onClick = {
                        scope.launch {
                            isSyncing = true
                            statusMsg = "Đang đồng bộ từ GitHub..."
                            repo.syncFromGitHub()
                                .onSuccess { fresh ->
                                    state = fresh
                                    onUpdateLockScreen(fresh)
                                    statusMsg = "✓ Đã đồng bộ lịch mới nhất!"
                                }
                                .onFailure {
                                    statusMsg = "Lỗi mạng, không thể đồng bộ"
                                }
                            isSyncing = false
                        }
                    }) {
                        if (isSyncing) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Default.Refresh, contentDescription = "Đồng bộ")
                        }
                    }
                }
            )
        },
        bottomBar = {
            NavigationBar(containerColor = Color(0xFF111827)) {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    icon = { Icon(Icons.Default.Today, null) },
                    label = { Text("Hôm nay") }
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    icon = { Icon(Icons.Default.DateRange, null) },
                    label = { Text("Lịch học") }
                )
                NavigationBarItem(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    icon = { Icon(Icons.Default.Warning, null) },
                    label = { Text("Lịch thi") }
                )
                NavigationBarItem(
                    selected = selectedTab == 3,
                    onClick = { selectedTab = 3 },
                    icon = { Icon(Icons.Default.Notifications, null) },
                    label = { Text("Deadline") }
                )
            }
        }
    ) { padding ->
        Box(modifier = Modifier.padding(padding).fillMaxSize()) {
            when (selectedTab) {
                0 -> TodayTab(
                    state = state,
                    statusMsg = statusMsg,
                    onPinLockScreen = {
                        onUpdateLockScreen(state)
                        statusMsg = "✓ Đã ghim gọn lên Màn hình khóa (Im lặng)!"
                    }
                )
                1 -> TimetableTab(state = state)
                2 -> ExamsTab(state = state)
                3 -> DeadlinesTab(
                    state = state,
                    onUpdateDeadlines = { updated ->
                        repo.saveDeadlines(updated)
                        state = state.copy(deadlines = updated)
                        onUpdateLockScreen(state)
                    }
                )
            }
        }
    }
}

@Composable
fun TodayTab(
    state: ScheduleState,
    statusMsg: String?,
    onPinLockScreen: () -> Unit
) {
    val today = LocalDate.now()
    val tomorrow = today.plusDays(1)
    val vnDay = ClassSession.vnWeekday(today)
    val tomorrowVnDay = ClassSession.vnWeekday(tomorrow)
    val upcomingExams7d = state.exams
        .filter { (it.daysUntil(today) ?: -1L) in 0L..7L }
        .sortedWith(compareBy({ it.date }, { it.startTime }))
    val todayClasses = state.classes.filter { it.weekday == vnDay && it.isActiveOn(today) }
        .sortedBy { it.startMinutes() }
    val tomorrowClasses = state.classes.filter { it.weekday == tomorrowVnDay && it.isActiveOn(tomorrow) }
        .sortedBy { it.startMinutes() }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(vertical = 12.dp)
    ) {
        // 1. Daily Motivational Quote Card
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF162436))
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        "✨ ĐỘNG LỰC HÔM NAY",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color(0xFF34D399)
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "“${DailyQuotes.forDate(today)}”",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color(0xFFF1F5F9)
                    )
                }
            }
        }

        // 2. Upcoming Exams within 7 Days Banner (continuous until exam day passes!)
        if (upcomingExams7d.isNotEmpty()) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(Brush.linearGradient(listOf(Color(0xFFDC2626), Color(0xFFEA580C))))
                        .padding(16.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            "🚨 LỊCH THI TRONG 7 NGÀY TỚI",
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 14.sp,
                            color = Color.White
                        )
                        upcomingExams7d.forEach { exam ->
                            val d = exam.daysUntil(today) ?: 0L
                            val badge = if (d == 0L) "HÔM NAY" else "CÒN $d NGÀY"
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Color.Black.copy(alpha = 0.22f))
                                    .padding(12.dp)
                            ) {
                                Text("[$badge] ${exam.subject}", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Color.White)
                                Text("📅 ${exam.displayDate()} • 🕒 ${exam.startTime}-${exam.endTime} • 📍 ${exam.room}", fontSize = 13.sp, color = Color.White.copy(alpha = 0.92f))
                                if (exam.note.isNotBlank()) {
                                    Text(exam.note, fontSize = 12.sp, color = Color.White.copy(alpha = 0.8f))
                                }
                            }
                        }
                    }
                }
            }
        }

        // 3. Lock Screen Pin Control
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF151B2B))
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("🔒 Pop-up Màn hình khóa", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        Text("Hiển thị gọn, im lặng, tự đổi mỗi ngày", fontSize = 12.sp, color = Color(0xFF94A3B8))
                    }
                    Button(
                        onClick = onPinLockScreen,
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Text("Ghim ngay", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                }
            }
        }

        if (!statusMsg.isNullOrBlank()) {
            item {
                Text(statusMsg, fontSize = 12.sp, color = Color(0xFF34D399), fontWeight = FontWeight.SemiBold)
            }
        }

        // 4. Today's Classes
        item {
            Text("Tiết học hôm nay (${todayClasses.size} môn)", fontWeight = FontWeight.Bold, fontSize = 16.sp)
        }

        if (todayClasses.isEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF151B2B))
                ) {
                    Box(modifier = Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                        Text("☀️ Hôm nay không có tiết học nào!", color = Color(0xFF94A3B8))
                    }
                }
            }
        } else {
            items(todayClasses) { cls ->
                ClassCard(cls)
            }
        }

        // 5. Tomorrow's Schedule Preview
        item {
            val tomorrowLabel = ClassSession.weekdayLabel(tomorrowVnDay)
            Text("Ngày mai ($tomorrowLabel)", fontWeight = FontWeight.Bold, fontSize = 16.sp)
        }
        if (tomorrowClasses.isEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF151B2B))
                ) {
                    Box(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                        Text("⏭️ Ngày mai nghỉ (không có tiết học)", color = Color(0xFF93C5FD), fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        } else {
            items(tomorrowClasses) { cls -> ClassCard(cls) }
        }
    }
}

@Composable
fun ClassCard(cls: ClassSession) {
    val status = cls.status()
    val barColor = when (status) {
        "Đang học" -> Color(0xFF22C55E)
        "Sắp tới" -> Color(0xFF6366F1)
        else -> Color(0xFF475569)
    }
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF151B2B))
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(54.dp)) {
                Text(cls.startTime, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Text(cls.endTime, fontSize = 12.sp, color = Color(0xFF94A3B8))
            }
            Spacer(Modifier.width(10.dp))
            Box(modifier = Modifier.width(4.dp).height(46.dp).clip(RoundedCornerShape(4.dp)).background(barColor))
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(cls.subject, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Text("📍 ${cls.room} ${if (cls.period.isNotBlank()) "• ${cls.period}" else ""}", fontSize = 12.sp, color = Color(0xFF94A3B8))
                if (cls.lecturer.isNotBlank()) {
                    Text(cls.lecturer, fontSize = 11.sp, color = Color(0xFF64748B))
                }
            }
        }
    }
}

@Composable
fun TimetableTab(state: ScheduleState) {
    var selectedDay by remember { mutableIntStateOf(ClassSession.vnWeekday()) }
    val days = listOf(2, 3, 4, 5, 6, 7, 8)
    val dayList = state.classes.filter { it.weekday == selectedDay }.sortedBy { it.startMinutes() }

    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(vertical = 12.dp)
        ) {
            items(days) { d ->
                FilterChip(
                    selected = selectedDay == d,
                    onClick = { selectedDay = d },
                    label = { Text(ClassSession.weekdayLabel(d)) }
                )
            }
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (dayList.isEmpty()) {
                item {
                    Text("Không có lịch học vào ${ClassSession.weekdayLabel(selectedDay)}", color = Color(0xFF94A3B8), modifier = Modifier.padding(top = 24.dp))
                }
            } else {
                items(dayList) { cls -> ClassCard(cls) }
            }
        }
    }
}

@Composable
fun ExamsTab(state: ScheduleState) {
    val active = state.exams.filter { !it.isPast() }.sortedBy { it.date }
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(vertical = 12.dp)
    ) {
        item {
            Text("Các môn thi đã qua ngày sẽ tự động ẩn đi.", fontSize = 12.sp, color = Color(0xFF94A3B8))
        }
        if (active.isEmpty()) {
            item { Text("🎉 Không còn lịch thi sắp tới!", color = Color(0xFF94A3B8), modifier = Modifier.padding(top = 24.dp)) }
        } else {
            items(active) { exam ->
                val days = exam.daysUntil() ?: 0L
                val isToday = days == 0L
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = if (isToday) Color(0xFF3B1518) else Color(0xFF151B2B))
                ) {
                    Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(exam.subject, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = if (isToday) Color(0xFFF87171) else Color.White, modifier = Modifier.weight(1f))
                            Text(
                                if (isToday) "HÔM NAY" else "Còn $days ngày",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isToday) Color(0xFFF87171) else Color(0xFFFB923C)
                            )
                        }
                        Text("📅 ${exam.displayDate()} • 🕒 ${exam.startTime} - ${exam.endTime}", fontSize = 13.sp, color = Color(0xFF94A3B8))
                        Text("📍 ${exam.room} ${if (exam.note.isNotBlank()) "• ${exam.note}" else ""}", fontSize = 12.sp, color = Color(0xFF94A3B8))
                    }
                }
            }
        }
    }
}

@Composable
fun DeadlinesTab(
    state: ScheduleState,
    onUpdateDeadlines: (List<DeadlineItem>) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var course by remember { mutableStateOf("") }
    var dueDate by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(vertical = 12.dp)
    ) {
        item {
            Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = Color(0xFF151B2B))) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("+ Thêm Deadline mới", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Tên bài tập / đồ án") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                    OutlinedTextField(value = course, onValueChange = { course = it }, label = { Text("Môn học") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                    OutlinedTextField(value = dueDate, onValueChange = { dueDate = it }, label = { Text("Hạn chót (VD: 20/12 23:59)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                    Button(
                        onClick = {
                            if (title.isNotBlank()) {
                                val newItem = DeadlineItem(
                                    id = UUID.randomUUID().toString(),
                                    title = title.trim(),
                                    course = course.trim().ifBlank { "Chung" },
                                    dueDate = dueDate.trim().ifBlank { "Sắp tới" }
                                )
                                onUpdateDeadlines(state.deadlines + newItem)
                                title = ""; course = ""; dueDate = ""
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Lưu & Cập nhật Màn hình khóa", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        items(state.deadlines) { item ->
            Card(shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = Color(0xFF151B2B))) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(if (item.isCompleted) Color(0xFF22C55E) else Color(0xFF334155))
                            .clickable {
                                val updated = state.deadlines.map {
                                    if (it.id == item.id) it.copy(isCompleted = !it.isCompleted) else it
                                }
                                onUpdateDeadlines(updated)
                            }
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            item.title,
                            fontWeight = FontWeight.Bold,
                            textDecoration = if (item.isCompleted) TextDecoration.LineThrough else TextDecoration.None,
                            color = if (item.isCompleted) Color(0xFF64748B) else Color.White
                        )
                        Text("${item.course} • ⏰ ${item.dueDate}", fontSize = 12.sp, color = Color(0xFF94A3B8))
                    }
                    IconButton(onClick = {
                        onUpdateDeadlines(state.deadlines.filterNot { it.id == item.id })
                    }) {
                        Icon(Icons.Default.Delete, contentDescription = "Xóa", tint = Color(0xFF94A3B8))
                    }
                }
            }
        }
    }
}
