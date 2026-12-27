package com.family.kidshomeworkapp

import android.app.Activity
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.*
import java.util.concurrent.TimeUnit

const val API_URL = "https://script.google.com/macros/s/AKfycbwcxux17SPIWC-DUYJDMGSvFkeZ3pskB41uQu-VD3xVr8yE36uj1Gxfw-HHOOmBkFBKGQ/exec"
const val API_TOKEN = "my_family_secret_2026"

const val ADMIN_PIN_CODE = "7426"
const val HAJUN_PIN_CODE = "4569"
const val BOMI_PIN_CODE = "9632"

// 확정 파스텔 옐로우 + 코랄 로즈 + 민트 팔레트
val CreamBg = Color(0xFFFFFDF5)
val LemonHeader = Color(0xFFFFF3B0)
val LemonBorder = Color(0xFFFDE68A)
val HoneyCard = Color(0xFFFFF8DC)
val ButterCard = Color(0xFFFEFCE8)
val PeachCard = Color(0xFFFFF7ED)
val PeachBorder = Color(0xFFFED7AA)
val BrownText = Color(0xFF5C4300)
val DarkBrownText = Color(0xFF4A3500)
val CoralRose = Color(0xFFF28B82)
val CoralRoseDark = Color(0xFFE57373)
val PinkBadgeBg = Color(0xFFFCE7F3)
val PinkBadgeText = Color(0xFF9D174D)
val MintBg = Color(0xFFD1FAE5)
val MintCardBg = Color(0xFFECFDF5)
val MintBorder = Color(0xFF6EE7B7)
val MintText = Color(0xFF065F46)

fun getChildPin(childId: String): String = when (childId) {
    "hajun" -> HAJUN_PIN_CODE
    "bomi" -> BOMI_PIN_CODE
    else -> "0000"
}

data class ChildProfile(val id: String, val name: String, val school: String, val grade: String)
data class TaskItem(val id: String, val date: String, val childId: String, val title: String, val done: Boolean, val doneAt: String, val isRoutine: Boolean = false)
data class RoutineItem(val id: String, val childId: String, val title: String, val active: Boolean = true)
data class Settlement(val month: String, val childId: String, val count: Int, val amount: Int, val paid: Boolean, val paidAt: String)

data class AppData(
    val children: List<ChildProfile> = listOf(
        ChildProfile("hajun", "하준", "수지문정중", "중등"),
        ChildProfile("bomi", "봄이", "풍천초", "초등")
    ),
    val adminPin: String = ADMIN_PIN_CODE,
    val rewardPerTask: Int = 200,
    val cheerMessage: String = "오늘도 화이팅! 숙제 끝내고 편하게 쉬자 😊",
    val tasks: List<TaskItem> = emptyList(),
    val routines: List<RoutineItem> = emptyList(),
    val monthlySettlements: List<Settlement> = emptyList()
)

fun todayStr(): String = SimpleDateFormat("yyyy-MM-dd", Locale.KOREA).format(Date())

fun shiftDate(dateStr: String, days: Int): String {
    val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.KOREA)
    val cal = Calendar.getInstance()
    cal.time = sdf.parse(dateStr) ?: Date()
    cal.add(Calendar.DAY_OF_MONTH, days)
    return sdf.format(cal.time)
}

fun shiftMonth(monthStr: String, months: Int): String {
    val sdf = SimpleDateFormat("yyyy-MM", Locale.KOREA)
    val cal = Calendar.getInstance()
    cal.time = sdf.parse(monthStr) ?: Date()
    cal.add(Calendar.MONTH, months)
    return sdf.format(cal.time)
}

fun isEditableDate(dateStr: String): Boolean {
    return try {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.KOREA)
        val today = sdf.parse(todayStr()) ?: return false
        val target = sdf.parse(dateStr) ?: return false
        val diffDays = TimeUnit.MILLISECONDS.toDays(today.time - target.time)
        diffDays in 0..3
    } catch (e: Exception) {
        false
    }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 밝은 파스텔 노란색 배경 위에서 배터리·시계 아이콘이 어두운 색(잘 보이게)으로 나오도록 지정
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(
                android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT
            ),
            navigationBarStyle = SystemBarStyle.light(
                android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT
            )
        )
        setContent {
            MaterialTheme(
                colorScheme = lightColorScheme(
                    primary = CoralRose,
                    secondary = MintText,
                    background = CreamBg
                )
            ) {
                KidsHomeworkMainScreen()
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KidsHomeworkMainScreen() {
    val context = LocalContext.current
    val activity = context as? Activity
    val scope = rememberCoroutineScope()

    var appData by remember { mutableStateOf(AppData()) }
    var isLoading by remember { mutableStateOf(false) }
    var syncStatus by remember { mutableStateOf("동기화 대기") }
    var currentScreen by remember { mutableStateOf("home") }
    var selectedChildId by remember { mutableStateOf("") }
    var showExitDialog by remember { mutableStateOf(false) }

    BackHandler {
        if (currentScreen == "home") showExitDialog = true else currentScreen = "home"
    }

    if (showExitDialog) {
        AlertDialog(
            onDismissRequest = { showExitDialog = false },
            title = { Text("👋 앱 종료", fontWeight = FontWeight.Bold, color = BrownText) },
            text = { Text("정말 앱을 종료하시겠습니까?") },
            confirmButton = {
                TextButton(onClick = { showExitDialog = false; activity?.finish() }) {
                    Text("종료", color = CoralRoseDark, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showExitDialog = false }) { Text("취소", color = BrownText) }
            },
            containerColor = Color.White,
            shape = RoundedCornerShape(22.dp)
        )
    }

    fun loadFromServer() {
        scope.launch {
            isLoading = true
            syncStatus = "불러오는 중..."
            val result = fetchHomeworkData()
            if (result != null) {
                appData = result
                syncStatus = "시트 연결됨 ✓"
            } else {
                syncStatus = "연결 실패"
                Toast.makeText(context, "구글 시트 연결에 실패했습니다.", Toast.LENGTH_SHORT).show()
            }
            isLoading = false
        }
    }

    fun sendAction(payload: JSONObject, onDone: ((Boolean) -> Unit)? = null) {
        scope.launch {
            syncStatus = "저장 중..."
            val updated = postHomeworkAction(payload)
            if (updated != null) {
                appData = updated
                syncStatus = "저장 완료 ✓"
                onDone?.invoke(true)
            } else {
                syncStatus = "저장 실패"
                Toast.makeText(context, "저장 실패. 인터넷 연결을 확인하세요.", Toast.LENGTH_SHORT).show()
                onDone?.invoke(false)
            }
        }
    }

    LaunchedEffect(Unit) { loadFromServer() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("🌼 우리집 숙제 & 용돈", fontWeight = FontWeight.ExtraBold, fontSize = 18.sp, color = BrownText)
                        Text(
                            syncStatus,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (syncStatus.contains("실패")) Color(0xFFB91C1C) else MintText
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = LemonHeader,
                    titleContentColor = BrownText,
                    actionIconContentColor = BrownText
                ),
                actions = {
                    if (currentScreen != "home") {
                        TextButton(onClick = { currentScreen = "home" }) {
                            Text("처음으로", color = BrownText, fontWeight = FontWeight.Bold)
                        }
                    }
                    TextButton(onClick = { loadFromServer() }) {
                        Text("새로고침", color = BrownText, fontWeight = FontWeight.Bold)
                    }
                }
            )
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(CreamBg)
                .padding(padding)
                .padding(16.dp)
        ) {
            if (isLoading && appData.tasks.isEmpty()) {
                CircularProgressIndicator(modifier = Modifier.align(Alignment.Center), color = CoralRose)
            } else {
                when (currentScreen) {
                    "home" -> HomeScreen(
                        appData = appData,
                        onSelectChild = { id -> selectedChildId = id; currentScreen = "child_pin" },
                        onAdminClick = { currentScreen = "admin_pin" }
                    )
                    "child_pin" -> {
                        val child = appData.children.find { it.id == selectedChildId } ?: appData.children.first()
                        PinInputScreen(
                            title = "${child.name} 비밀번호 입력",
                            label = "PIN 번호 4자리",
                            correctPin = getChildPin(child.id),
                            onSuccess = { currentScreen = "child" },
                            onCancel = { currentScreen = "home" }
                        )
                    }
                    "child" -> {
                        val child = appData.children.find { it.id == selectedChildId } ?: appData.children.first()
                        ChildHomeworkScreen(
                            child = child,
                            appData = appData,
                            onToggleTask = { task ->
                                if (!isEditableDate(task.date)) {
                                    Toast.makeText(context, "🔒 3일이 지난 기록은 수정할 수 없습니다.", Toast.LENGTH_SHORT).show()
                                } else {
                                    val nextDone = !task.done
                                    val now = if (nextDone) SimpleDateFormat("MM/dd HH:mm", Locale.KOREA).format(Date()) else ""
                                    sendAction(JSONObject().apply {
                                        put("action", "toggle_task")
                                        put("taskId", task.id)
                                        put("done", nextDone)
                                        put("doneAt", now)
                                    })
                                }
                            }
                        )
                    }
                    "admin_pin" -> PinInputScreen(
                        title = "부모님 관리자 비밀번호 입력",
                        label = "PIN 번호 (기본: 1234)",
                        correctPin = ADMIN_PIN_CODE,
                        onSuccess = { currentScreen = "admin" },
                        onCancel = { currentScreen = "home" }
                    )
                    "admin" -> AdminDashboardScreen(
                        appData = appData,
                        onAddTask = { date, childId, title, isRoutine ->
                            val newTask = JSONObject().apply {
                                put("id", "t_${System.currentTimeMillis()}")
                                put("date", date)
                                put("childId", childId)
                                put("title", title)
                                put("isRoutine", isRoutine)
                            }
                            sendAction(JSONObject().apply {
                                put("action", "add_task")
                                put("task", newTask)
                            })
                        },
                        onDeleteTask = { task ->
                            if (!isEditableDate(task.date)) {
                                Toast.makeText(context, "🔒 3일이 지난 숙제는 삭제할 수 없습니다.", Toast.LENGTH_SHORT).show()
                            } else {
                                sendAction(JSONObject().apply {
                                    put("action", "delete_task")
                                    put("taskId", task.id)
                                })
                            }
                        },
                        onDeleteRoutine = { routineId ->
                            sendAction(JSONObject().apply {
                                put("action", "delete_routine")
                                put("routineId", routineId)
                            })
                        },
                        onUpdateCheer = { msg ->
                            sendAction(JSONObject().apply {
                                put("action", "update_cheer")
                                put("message", msg)
                            })
                        },
                        onSettleMonth = { childId, monthStr, count, amount ->
                            val now = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.KOREA).format(Date())
                            sendAction(JSONObject().apply {
                                put("action", "settle_month")
                                put("settlement", JSONObject().apply {
                                    put("month", monthStr)
                                    put("childId", childId)
                                    put("count", count)
                                    put("amount", amount)
                                    put("paidAt", now)
                                })
                            }) { ok ->
                                if (ok) Toast.makeText(context, "💰 $monthStr ${amount}원 정산 완료!", Toast.LENGTH_SHORT).show()
                            }
                        }
                    )
                }
            }
        }
    }
}

@Composable
fun HomeScreen(appData: AppData, onSelectChild: (String) -> Unit, onAdminClick: () -> Unit) {
    val today = todayStr()
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = HoneyCard),
            border = BorderStroke(1.dp, LemonBorder),
            shape = RoundedCornerShape(20.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text("📢 오늘의 응원 메시지", fontWeight = FontWeight.ExtraBold, fontSize = 13.sp, color = Color(0xFFB45309))
                Spacer(modifier = Modifier.height(6.dp))
                Text(appData.cheerMessage, fontSize = 15.sp, color = BrownText)
            }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("내 프로필을 선택하세요 ✨", fontWeight = FontWeight.ExtraBold, fontSize = 15.sp, color = BrownText)
            Surface(color = PinkBadgeBg, border = BorderStroke(1.dp, Color(0xFFFBCFE8)), shape = RoundedCornerShape(999.dp)) {
                Text("오늘: $today", modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = PinkBadgeText)
            }
        }

        appData.children.forEach { child ->
            val isHajun = child.id == "hajun"
            val todayTasks = appData.tasks.filter { it.childId == child.id && it.date == today }
            val doneCount = todayTasks.count { it.done }
            val earnAmount = doneCount * appData.rewardPerTask

            Card(
                modifier = Modifier.fillMaxWidth().clickable { onSelectChild(child.id) },
                colors = CardDefaults.cardColors(containerColor = if (isHajun) ButterCard else PeachCard),
                border = BorderStroke(1.5.dp, if (isHajun) LemonBorder else PeachBorder),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                shape = RoundedCornerShape(22.dp)
            ) {
                Row(
                    modifier = Modifier.padding(18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isHajun) "👦 ${child.name}" else "👧 ${child.name}",
                            fontSize = 20.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = BrownText
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text("${child.school} · 오늘 완료 $doneCount/${todayTasks.size}개", fontSize = 13.sp, color = Color(0xFF785A00))
                    }
                    Surface(color = MintBg, shape = RoundedCornerShape(14.dp)) {
                        Text(
                            "${earnAmount}원",
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                            color = MintText,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.weight(1f))

        OutlinedButton(
            onClick = onAdminClick,
            modifier = Modifier.fillMaxWidth().height(54.dp),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.5.dp, CoralRose),
            colors = ButtonDefaults.outlinedButtonColors(containerColor = Color.White, contentColor = BrownText)
        ) {
            Text("🔐 부모님 관리자 모드 (일별 숙제 / 루틴 / 월 정산)", fontWeight = FontWeight.ExtraBold)
        }
    }
}

@Composable
fun ChildHomeworkScreen(child: ChildProfile, appData: AppData, onToggleTask: (TaskItem) -> Unit) {
    var viewMode by remember { mutableStateOf("day") }
    var selectedDate by remember { mutableStateOf(todayStr()) }
    var selectedMonth by remember { mutableStateOf(todayStr().substring(0, 7)) }
    var selectedYear by remember { mutableStateOf(todayStr().substring(0, 4).toInt()) }

    val editable = isEditableDate(selectedDate)

    LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = viewMode == "day",
                    onClick = { viewMode = "day" },
                    label = { Text("📅 1일별", fontWeight = FontWeight.Bold) },
                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = CoralRose, selectedLabelColor = Color.White)
                )
                FilterChip(
                    selected = viewMode == "month",
                    onClick = { viewMode = "month" },
                    label = { Text("🗓️ 월별", fontWeight = FontWeight.Bold) },
                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = CoralRose, selectedLabelColor = Color.White)
                )
                FilterChip(
                    selected = viewMode == "year",
                    onClick = { viewMode = "year" },
                    label = { Text("📈 연별", fontWeight = FontWeight.Bold) },
                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = CoralRose, selectedLabelColor = Color.White)
                )
            }
        }

        if (viewMode == "day") {
            val dayTasks = appData.tasks.filter { it.childId == child.id && it.date == selectedDate }
            val doneCount = dayTasks.count { it.done }

            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            brush = Brush.horizontalGradient(listOf(Color(0xFFFDE68A), Color(0xFFFFE082), Color(0xFFFCD34D))),
                            shape = RoundedCornerShape(20.dp)
                        )
                        .padding(14.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            TextButton(onClick = { selectedDate = shiftDate(selectedDate, -1) }) { Text("◀ 1일 전", color = DarkBrownText, fontWeight = FontWeight.Bold) }
                            Text(selectedDate, color = DarkBrownText, fontWeight = FontWeight.ExtraBold, fontSize = 17.sp)
                            TextButton(onClick = { selectedDate = shiftDate(selectedDate, 1) }) { Text("1일 후 ▶", color = DarkBrownText, fontWeight = FontWeight.Bold) }
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("완료: ${doneCount}/${dayTasks.size}개 (${doneCount * appData.rewardPerTask}원)", color = DarkBrownText, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            Surface(color = if (editable) MintBg else PinkBadgeBg, shape = RoundedCornerShape(999.dp)) {
                                Text(
                                    if (editable) "수정 가능 (3일 이내)" else "🔒 수정 잠금 (3일 경과)",
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                    color = if (editable) MintText else PinkBadgeText,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                        }
                    }
                }
            }

            if (dayTasks.isEmpty()) {
                item { Text("이 날짜에 등록된 숙제가 없습니다.", modifier = Modifier.padding(16.dp), color = Color.Gray) }
            } else {
                items(dayTasks) { task ->
                    Card(
                        modifier = Modifier.fillMaxWidth().clickable(enabled = editable) { onToggleTask(task) },
                        colors = CardDefaults.cardColors(containerColor = if (task.done) MintCardBg else Color.White),
                        border = BorderStroke(1.dp, if (task.done) MintBorder else LemonBorder),
                        shape = RoundedCornerShape(18.dp)
                    ) {
                        Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = task.done, enabled = editable, onCheckedChange = { onToggleTask(task) })
                            Spacer(modifier = Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(task.title, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = if (task.done) MintText else BrownText)
                                    if (task.isRoutine) {
                                        Surface(color = PinkBadgeBg, shape = RoundedCornerShape(8.dp)) {
                                            Text("매일", modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp), fontSize = 10.sp, color = PinkBadgeText, fontWeight = FontWeight.ExtraBold)
                                        }
                                    }
                                }
                                if (task.done && task.doneAt.isNotEmpty()) {
                                    Text("완료: ${task.doneAt} (+${appData.rewardPerTask}원 적립!)", fontSize = 12.sp, color = MintText, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
        } else if (viewMode == "month") {
            val monthTasks = appData.tasks.filter { it.childId == child.id && it.date.startsWith(selectedMonth) }
            val byDate = monthTasks.groupBy { it.date }.toSortedMap(reverseOrder())
            val doneCount = monthTasks.count { it.done }

            item {
                Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Color.White), border = BorderStroke(1.dp, LemonBorder), shape = RoundedCornerShape(18.dp)) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            TextButton(onClick = { selectedMonth = shiftMonth(selectedMonth, -1) }) { Text("◀ 이전 달", color = BrownText, fontWeight = FontWeight.Bold) }
                            Text(selectedMonth, fontWeight = FontWeight.ExtraBold, fontSize = 17.sp, color = BrownText)
                            TextButton(onClick = { selectedMonth = shiftMonth(selectedMonth, 1) }) { Text("다음 달 ▶", color = BrownText, fontWeight = FontWeight.Bold) }
                        }
                        Text("월간 완료: ${doneCount}/${monthTasks.size}개 · 총 적립: ${doneCount * appData.rewardPerTask}원", fontSize = 13.sp, color = CoralRoseDark, fontWeight = FontWeight.Bold)
                    }
                }
            }
            if (byDate.isEmpty()) {
                item { Text("이 달에 등록된 숙제가 없습니다.", color = Color.Gray, modifier = Modifier.padding(12.dp)) }
            } else {
                items(byDate.entries.toList()) { (date, list) ->
                    val dDone = list.count { it.done }
                    Card(
                        modifier = Modifier.fillMaxWidth().clickable { selectedDate = date; viewMode = "day" },
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        border = BorderStroke(1.dp, LemonBorder),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Row(modifier = Modifier.padding(14.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(date, fontWeight = FontWeight.ExtraBold, color = BrownText)
                            Text("완료 $dDone/${list.size}개 (${dDone * appData.rewardPerTask}원)", color = MintText, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        } else {
            item {
                Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Color.White), border = BorderStroke(1.dp, LemonBorder), shape = RoundedCornerShape(18.dp)) {
                    Row(modifier = Modifier.fillMaxWidth().padding(14.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = { selectedYear -= 1 }) { Text("◀ ${selectedYear - 1}년", color = BrownText, fontWeight = FontWeight.Bold) }
                        Text("${selectedYear}년", fontWeight = FontWeight.ExtraBold, fontSize = 18.sp, color = BrownText)
                        TextButton(onClick = { selectedYear += 1 }) { Text("${selectedYear + 1}년 ▶", color = BrownText, fontWeight = FontWeight.Bold) }
                    }
                }
            }
            items((1..12).toList()) { m ->
                val mStr = String.format("%04d-%02d", selectedYear, m)
                val mTasks = appData.tasks.filter { it.childId == child.id && it.date.startsWith(mStr) }
                val mDone = mTasks.count { it.done }
                Card(
                    modifier = Modifier.fillMaxWidth().clickable { selectedMonth = mStr; viewMode = "month" },
                    colors = CardDefaults.cardColors(containerColor = if (mDone > 0) ButterCard else Color.White),
                    border = BorderStroke(1.dp, LemonBorder),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Row(modifier = Modifier.padding(14.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("${m}월", fontWeight = FontWeight.ExtraBold, color = BrownText)
                        Text("완료 $mDone/${mTasks.size}개 (${mDone * appData.rewardPerTask}원)", color = if (mDone > 0) MintText else Color.Gray, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
fun PinInputScreen(title: String, label: String, correctPin: String, onSuccess: () -> Unit, onCancel: () -> Unit) {
    var inputPin by remember { mutableStateOf("") }
    var isError by remember { mutableStateOf(false) }

    Card(
        modifier = Modifier.fillMaxWidth().padding(top = 36.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.dp, LemonBorder),
        shape = RoundedCornerShape(22.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("🔐 $title", fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = BrownText)
            OutlinedTextField(
                value = inputPin,
                onValueChange = { inputPin = it; isError = false },
                label = { Text(label) },
                visualTransformation = PasswordVisualTransformation(),
                isError = isError,
                shape = RoundedCornerShape(14.dp)
            )
            if (isError) Text("비밀번호가 일치하지 않습니다.", color = CoralRoseDark, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(onClick = onCancel, shape = RoundedCornerShape(12.dp)) { Text("취소", color = BrownText) }
                Button(
                    onClick = { if (inputPin == correctPin) onSuccess() else isError = true },
                    colors = ButtonDefaults.buttonColors(containerColor = CoralRose),
                    shape = RoundedCornerShape(12.dp)
                ) { Text("확인", color = Color.White, fontWeight = FontWeight.Bold) }
            }
        }
    }
}

@Composable
fun AdminDashboardScreen(
    appData: AppData,
    onAddTask: (String, String, String, Boolean) -> Unit,
    onDeleteTask: (TaskItem) -> Unit,
    onDeleteRoutine: (String) -> Unit,
    onUpdateCheer: (String) -> Unit,
    onSettleMonth: (String, String, Int, Int) -> Unit
) {
    var targetDate by remember { mutableStateOf(todayStr()) }
    var newTaskTitle by remember { mutableStateOf("") }
    var selectedTargetChild by remember { mutableStateOf("hajun") }
    var isRoutineChecked by remember { mutableStateOf(false) }
    var cheerDraft by remember { mutableStateOf(appData.cheerMessage) }
    val thisMonth = targetDate.substring(0, 7)

    LazyColumn(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item {
            Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Color.White), border = BorderStroke(1.dp, LemonBorder), shape = RoundedCornerShape(20.dp)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("➕ 일별 새 숙제 등록", fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, color = BrownText)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = { targetDate = shiftDate(targetDate, -1) }) { Text("◀ 어제", color = BrownText, fontWeight = FontWeight.Bold) }
                        Text(targetDate, fontWeight = FontWeight.ExtraBold, color = BrownText)
                        TextButton(onClick = { targetDate = shiftDate(targetDate, 1) }) { Text("내일 ▶", color = BrownText, fontWeight = FontWeight.Bold) }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = selectedTargetChild == "hajun",
                            onClick = { selectedTargetChild = "hajun" },
                            label = { Text("👦 하준", fontWeight = FontWeight.Bold) },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = CoralRose, selectedLabelColor = Color.White)
                        )
                        FilterChip(
                            selected = selectedTargetChild == "bomi",
                            onClick = { selectedTargetChild = "bomi" },
                            label = { Text("👧 봄이", fontWeight = FontWeight.Bold) },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = CoralRose, selectedLabelColor = Color.White)
                        )
                    }
                    OutlinedTextField(
                        value = newTaskTitle,
                        onValueChange = { newTaskTitle = it },
                        label = { Text("숙제 내용 (예: DYB 단어 암기)") },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    )
                    Row(modifier = Modifier.fillMaxWidth().clickable { isRoutineChecked = !isRoutineChecked }, verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = isRoutineChecked, onCheckedChange = { isRoutineChecked = it })
                        Text("매일 반복 루틴으로 등록 (다음 날 자동 복사)", fontSize = 14.sp, color = BrownText)
                    }
                    Button(
                        onClick = {
                            if (newTaskTitle.isNotBlank()) {
                                onAddTask(targetDate, selectedTargetChild, newTaskTitle.trim(), isRoutineChecked)
                                newTaskTitle = ""
                                isRoutineChecked = false
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = CoralRose),
                        shape = RoundedCornerShape(12.dp)
                    ) { Text("숙제 추가하기", color = Color.White, fontWeight = FontWeight.ExtraBold) }
                }
            }
        }

        item {
            Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Color.White), border = BorderStroke(1.dp, LemonBorder), shape = RoundedCornerShape(20.dp)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("🔄 매일 반복 루틴 관리", fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, color = BrownText)
                    if (appData.routines.isEmpty()) {
                        Text("등록된 매일 반복 루틴이 없습니다.", fontSize = 13.sp, color = Color.Gray)
                    } else {
                        appData.routines.forEach { r ->
                            val cName = appData.children.find { it.id == r.childId }?.name ?: r.childId
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text("[$cName] ${r.title}", fontSize = 14.sp, color = BrownText, fontWeight = FontWeight.Bold)
                                TextButton(onClick = { onDeleteRoutine(r.id) }) { Text("삭제", color = CoralRoseDark, fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                            }
                        }
                    }
                }
            }
        }

        item {
            Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Color.White), border = BorderStroke(1.dp, LemonBorder), shape = RoundedCornerShape(20.dp)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("💰 $thisMonth 월별 용돈 정산", fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, color = BrownText)
                    appData.children.forEach { child ->
                        val doneCount = appData.tasks.count { it.childId == child.id && it.date.startsWith(thisMonth) && it.done }
                        val amount = doneCount * appData.rewardPerTask
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("${child.name}: ${doneCount}개 (${amount}원)", fontWeight = FontWeight.Bold, color = BrownText)
                            Button(
                                onClick = { onSettleMonth(child.id, thisMonth, doneCount, amount) },
                                enabled = doneCount > 0,
                                colors = ButtonDefaults.buttonColors(containerColor = CoralRose),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text("정산 완료", color = Color.White, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }

        item {
            Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = HoneyCard), border = BorderStroke(1.dp, LemonBorder), shape = RoundedCornerShape(20.dp)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("📢 응원 메시지 수정", fontWeight = FontWeight.ExtraBold, color = Color(0xFFB45309))
                    OutlinedTextField(value = cheerDraft, onValueChange = { cheerDraft = it }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp))
                    Button(
                        onClick = { onUpdateCheer(cheerDraft) },
                        colors = ButtonDefaults.buttonColors(containerColor = CoralRose),
                        shape = RoundedCornerShape(10.dp)
                    ) { Text("메시지 저장", color = Color.White, fontWeight = FontWeight.Bold) }
                }
            }
        }

        item { Text("📋 $targetDate 등록된 숙제", fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, color = BrownText) }
        val dayTasks = appData.tasks.filter { it.date == targetDate }
        items(dayTasks) { task ->
            val childName = appData.children.find { it.id == task.childId }?.name ?: task.childId
            val editable = isEditableDate(task.date)
            Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Color.White), border = BorderStroke(1.dp, LemonBorder), shape = RoundedCornerShape(16.dp)) {
                Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("[$childName] ${task.title}" + if (task.isRoutine) " (매일)" else "", fontWeight = FontWeight.Bold, color = BrownText)
                        Text("${task.date} · ${if (task.done) "완료" else "진행중"}", fontSize = 12.sp, color = Color.Gray)
                    }
                    TextButton(onClick = { onDeleteTask(task) }, enabled = editable) {
                        Text(if (editable) "삭제" else "잠금", color = if (editable) CoralRoseDark else Color.Gray, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

fun parseAppData(root: JSONObject): AppData? {
    if (!root.optBoolean("ok", false)) return null
    val d = root.optJSONObject("data") ?: return AppData()

    val tasks = mutableListOf<TaskItem>()
    val tArr = d.optJSONArray("tasks") ?: JSONArray()
    for (i in 0 until tArr.length()) {
        val o = tArr.getJSONObject(i)
        tasks.add(TaskItem(o.getString("id"), o.optString("date"), o.getString("childId"), o.getString("title"), o.optBoolean("done"), o.optString("doneAt"), o.optBoolean("isRoutine", false)))
    }

    val routines = mutableListOf<RoutineItem>()
    val rArr = d.optJSONArray("routines") ?: JSONArray()
    for (i in 0 until rArr.length()) {
        val o = rArr.getJSONObject(i)
        routines.add(RoutineItem(o.getString("id"), o.getString("childId"), o.getString("title"), o.optBoolean("active", true)))
    }

    val settlements = mutableListOf<Settlement>()
    val sArr = d.optJSONArray("monthlySettlements") ?: JSONArray()
    for (i in 0 until sArr.length()) {
        val o = sArr.getJSONObject(i)
        settlements.add(Settlement(o.getString("month"), o.getString("childId"), o.optInt("count"), o.optInt("amount"), o.optBoolean("paid"), o.optString("paidAt")))
    }

    return AppData(
        adminPin = ADMIN_PIN_CODE,
        rewardPerTask = d.optInt("rewardPerTask", 200),
        cheerMessage = d.optString("cheerMessage", AppData().cheerMessage),
        tasks = tasks,
        routines = routines,
        monthlySettlements = settlements
    )
}

suspend fun fetchHomeworkData(): AppData? = withContext(Dispatchers.IO) {
    try {
        val url = URL("$API_URL?token=$API_TOKEN")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            instanceFollowRedirects = true
            connectTimeout = 10000
            readTimeout = 10000
        }
        val text = conn.inputStream.bufferedReader().use { it.readText() }
        parseAppData(JSONObject(text))
    } catch (e: Exception) {
        e.printStackTrace()
        null
    }
}

suspend fun postHomeworkAction(payload: JSONObject): AppData? = withContext(Dispatchers.IO) {
    try {
        payload.put("token", API_TOKEN)
        val url = URL(API_URL)
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            instanceFollowRedirects = true
            setRequestProperty("Content-Type", "text/plain; charset=utf-8")
            connectTimeout = 10000
            readTimeout = 10000
        }
        conn.outputStream.bufferedWriter().use { it.write(payload.toString()) }
        val text = conn.inputStream.bufferedReader().use { it.readText() }
        parseAppData(JSONObject(text))
    } catch (e: Exception) {
        e.printStackTrace()
        null
    }
}