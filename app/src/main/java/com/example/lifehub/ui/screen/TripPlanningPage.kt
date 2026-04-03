package com.example.lifehub.ui.screen

import android.Manifest
import android.content.Context
import android.location.Location
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import com.example.lifehub.data.AgentTraceStep
import com.example.lifehub.data.ChatMessageData
import com.example.lifehub.data.ChatMessagesState
import com.example.lifehub.data.ChatSessionData
import com.example.lifehub.data.ChatSessionsState
import com.example.lifehub.data.UserSession
import com.example.lifehub.navigation.Screen
import com.example.lifehub.viewmodel.GenerateTripState
import com.example.lifehub.viewmodel.TripViewModel
import com.google.accompanist.permissions.ExperimentalPermissionsApi
import com.google.accompanist.permissions.rememberMultiplePermissionsState
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

private val PlanBgTop = Color(0xFFF1FAF4)
private val PlanBgBottom = Color(0xFFF8FCF9)
private val PlanPrimary = Color(0xFF225239)
private val PlanSub = Color(0xFF628170)
private val PlanAccent = Color(0xFF4CAF6F)
private val PlanAccentSoft = Color(0xFFE7F6EC)
private val PlanHeaderGlow = Color(0xFF7BD389)
private val PlanInputBg = Color(0xFFF5FBF6)
private val PlanWarnBg = Color(0xFFFFF4E5)
private val PlanWarnText = Color(0xFFB06700)

private data class AgentMessage(
    val role: String,
    val content: String,
    val tripId: Int? = null,
    val flowType: String? = null,
    val trace: List<AgentTraceStep> = emptyList()
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalPermissionsApi::class)
@Composable
fun TripPlanningPage(navController: NavController, tripViewModel: TripViewModel = viewModel()) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val locationPermissionsState = rememberMultiplePermissionsState(
        permissions = listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
    )

    var userLocation by remember { mutableStateOf<Pair<Double, Double>?>(null) }
    val isLoggedIn = try { UserSession.isLoggedIn() } catch (e: Exception) { false }
    val userId = try { UserSession.getUserId() } catch (e: Exception) { null }

    val generateTripState by tripViewModel.generateTripState.collectAsState()
    val chatSessionsState by tripViewModel.chatSessionsState.collectAsState()
    val chatMessagesState by tripViewModel.chatMessagesState.collectAsState()
    val currentChatSessionId by tripViewModel.currentChatSessionId.collectAsState()
    val coroutineScope = rememberCoroutineScope()
    var inputText by remember { mutableStateOf("") }
    val messages = remember { mutableStateListOf(AgentMessage("assistant", "你好，我是银龄智护运动助手。")) }

    LaunchedEffect(userId) { if (isLoggedIn && userId != null) tripViewModel.getRecentTrips(userId, 5) }
    
    LaunchedEffect(locationPermissionsState.allPermissionsGranted) {
        if (locationPermissionsState.allPermissionsGranted) {
            userLocation = try { fetchCurrentLocation(context)?.let { Pair(it.latitude, it.longitude) } } catch (e: Exception) { null }
        }
    }

    LaunchedEffect(generateTripState) {
        if (generateTripState is GenerateTripState.Success) {
            val res = (generateTripState as GenerateTripState.Success).response
            val trip = res.data ?: return@LaunchedEffect
            messages.add(AgentMessage("assistant", "已生成计划：${trip.title}", trip.tripId, res.flowType?.lowercase(), trip.agentTrace ?: res.agentTrace ?: emptyList()))
            tripViewModel.resetGenerateTripState()
        }
    }

    val suggestions = listOf("30分钟散步", "低强度运动", "周末减脂", "膝盖友好")
    val keyboardHeightPx = WindowInsets.ime.getBottom(density)
    val navBottomPx = WindowInsets.navigationBars.getBottom(density)
    // 使用连续 inset，避免键盘收起末段在 0 与导航栏高度之间跳变导致闪动
    val bottomInsetPx = maxOf(keyboardHeightPx, navBottomPx)
    val bottomInset = with(density) { bottomInsetPx.toDp() }

    Box(modifier = Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(PlanBgTop, Color(0xFFEEF8F0), PlanBgBottom)))) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawCircle(PlanHeaderGlow.copy(alpha = 0.16f), radius = 320f, center = Offset(size.width * 0.92f, size.height * 0.08f))
        }

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = Color.Transparent,
            // 关键：强制 Scaffold 内部不产生任何间距，由我们手动控制
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            topBar = {
                TopAppBar(
                    title = { Text("AI 运动助手", fontWeight = FontWeight.Bold, color = PlanPrimary) },
                    navigationIcon = {
                        IconButton(onClick = { navController.navigateUp() }) {
                            Icon(Icons.Default.KeyboardArrowLeft, "返回", tint = PlanPrimary)
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
                )
            }
        ) { innerPadding ->
            // 内容区不参与键盘位移，输入栏单独作为底部悬浮层处理
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                // 1. 顶部词条
                LazyRow(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(suggestions) { text ->
                        SuggestionChip(text) { inputText = text }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // 2. 消息列表（占据所有剩余空间）
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp),
                    contentPadding = PaddingValues(bottom = 96.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(messages) { ChatBubble(it) { id -> navController.navigate(Screen.TripDetail.createRoute(id.toString())) } }
                    if (generateTripState is GenerateTripState.Loading) item { AgentGeneratingCard() }
                }
            }
        }

        // 3. 输入框（作为底部悬浮层，仅按单一 inset 上移）
        Surface(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
                .padding(bottom = bottomInset),
            color = Color(0xF2FFFFFF),
            shape = RoundedCornerShape(24.dp),
            shadowElevation = 4.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, PlanAccent.copy(alpha = 0.3f), RoundedCornerShape(24.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = inputText,
                    onValueChange = { inputText = it },
                    modifier = Modifier.weight(1f).heightIn(min = 52.dp, max = 52.dp),
                    placeholder = { Text("输入运动需求...", color = PlanSub.copy(alpha = 0.7f)) },
                    shape = RoundedCornerShape(16.dp),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = {
                        if (inputText.isNotBlank() && userId != null) {
                            val p = inputText.trim(); messages.add(AgentMessage("user", p)); inputText = ""
                            tripViewModel.generateTrip(
                                userId = userId,
                                query = p,
                                latitude = userLocation?.first,
                                longitude = userLocation?.second
                            )
                        }
                    }),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = PlanInputBg,
                        unfocusedContainerColor = PlanInputBg,
                        focusedBorderColor = Color.Transparent,
                        unfocusedBorderColor = Color.Transparent
                    )
                )
                IconButton(
                    onClick = {
                        if (inputText.isNotBlank() && userId != null) {
                            val p = inputText.trim(); messages.add(AgentMessage("user", p)); inputText = ""
                            tripViewModel.generateTrip(
                                userId = userId,
                                query = p,
                                latitude = userLocation?.first,
                                longitude = userLocation?.second
                            )
                        }
                    },
                    modifier = Modifier.size(42.dp).background(PlanAccent, CircleShape)
                ) {
                    Icon(Icons.AutoMirrored.Filled.Send, null, tint = Color.White, modifier = Modifier.size(20.dp))
                }
            }
        }
    }

    pendingDeleteSessionId?.let { sessionId ->
        AlertDialog(
            onDismissRequest = { pendingDeleteSessionId = null },
            title = { Text("删除会话") },
            text = { Text("确定删除这个对话吗？删除后聊天记录也会一并移除。") },
            confirmButton = {
                TextButton(onClick = {
                    if (userId != null) {
                        tripViewModel.deleteChatSession(sessionId, userId)
                    }
                    pendingDeleteSessionId = null
                }) { Text("删除") }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteSessionId = null }) { Text("取消") }
            }
        )
    }
}

// --- 以下为辅助组件，代码同前 ---
@Suppress("MissingPermission")
private suspend fun fetchCurrentLocation(context: Context): Location? {
    return withContext(Dispatchers.IO) {
        try {
            val client = LocationServices.getFusedLocationProviderClient(context)
            client.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, null).await()
        } catch (e: Exception) { null }
    }
}

@Composable
private fun SuggestionChip(text: String, onClick: () -> Unit) {
    Surface(shape = RoundedCornerShape(14.dp), color = PlanAccentSoft, modifier = Modifier.clickable(onClick = onClick)) {
        Text(text, modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp), color = PlanSub, fontSize = 12.sp)
    }
}

@Composable
private fun ChatBubble(message: AgentMessage, onViewPlan: (Int) -> Unit) {
    val isUser = message.role == "user"
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start) {
        Surface(shape = RoundedCornerShape(16.dp), color = if (isUser) PlanAccent else Color.White, tonalElevation = 1.dp, modifier = Modifier.fillMaxWidth(0.88f)) {
            Column(modifier = Modifier.padding(12.dp)) {
                if (!isUser) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Default.Psychology, null, tint = PlanAccent, modifier = Modifier.size(16.dp))
                        Text("运动Agent", color = PlanAccent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.height(6.dp))
                }
                Text(message.content, color = if (isUser) Color.White else PlanPrimary)
                if (message.tripId != null) {
                    Spacer(Modifier.height(10.dp))
                    Button(onClick = { onViewPlan(message.tripId) }, colors = ButtonDefaults.buttonColors(containerColor = PlanAccentSoft), shape = RoundedCornerShape(8.dp)) {
                        Text("查看计划详情", color = PlanAccent, fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun ChatSessionBar(
    sessions: List<ChatSessionData>,
    currentSessionId: Int?,
    onSessionClick: (Int) -> Unit,
    onCreateSession: () -> Unit,
    onDeleteSession: (Int) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("会话列表", color = PlanPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
            TextButton(onClick = onCreateSession) {
                Text("新建对话", color = PlanAccent)
            }
        }

        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(sessions) { session ->
                val selected = session.id == currentSessionId
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = if (selected) PlanAccent else Color.White,
                    modifier = Modifier.clickable { onSessionClick(session.id) }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = session.title,
                            color = if (selected) Color.White else PlanPrimary,
                            fontSize = 12.sp,
                            maxLines = 1
                        )
                        IconButton(onClick = { onDeleteSession(session.id) }, modifier = Modifier.size(18.dp)) {
                            Icon(
                                imageVector = Icons.Default.Delete,
                                contentDescription = "删除会话",
                                tint = if (selected) Color.White else PlanSub,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }
            }
            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = PlanAccentSoft,
                    modifier = Modifier.clickable(onClick = onCreateSession)
                ) {
                    Text(
                        text = "+",
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        color = PlanAccent,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun AgentGeneratingCard() {
    Surface(shape = RoundedCornerShape(16.dp), color = Color.White, modifier = Modifier.fillMaxWidth().border(1.dp, PlanAccent.copy(0.1f), RoundedCornerShape(16.dp))) {
        Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = PlanAccent)
            Text("Agent 正在规划中...", color = PlanPrimary, fontSize = 14.sp)
        }
    }
}

@Composable
private fun AgentTraceCard(trace: List<AgentTraceStep>) {
    Surface(shape = RoundedCornerShape(12.dp), color = Color(0xFFF1F4F9), modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(10.dp)) {
            Text("Agent Trace", fontWeight = FontWeight.Bold, fontSize = 11.sp)
            trace.forEach { step -> Text("${if (step.ok) "✅" else "❌"} ${step.tool}", fontSize = 11.sp) }
        }
    }
}



private fun toolDisplayName(tool: String): String = when (tool) {
    "tool_get_user_context" -> "获取用户画像"
    "tool_get_today_intake" -> "查询营养摄入"
    "tool_generate_trip_data" -> "LLM 路径规划"
    "tool_persist_trip" -> "数据持久化"
    else -> tool
}