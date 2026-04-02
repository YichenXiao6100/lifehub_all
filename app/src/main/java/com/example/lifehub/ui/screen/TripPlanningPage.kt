package com.example.lifehub.ui.screen

import android.Manifest
import android.content.Context
import android.location.Location
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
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
import kotlinx.coroutines.launch

private data class AgentMessage(
        val role: String,
        val content: String,
    val tripId: Int? = null,
    val flowType: String? = null,
    val trace: List<AgentTraceStep> = emptyList()
)

private val PlanBgTop = Color(0xFFF2F5F8)
private val PlanBgBottom = Color(0xFFFFFFFF)
private val PlanPrimary = Color(0xFF263140)
private val PlanSub = Color(0xFF8896A5)
private val PlanAccent = Color(0xFF4D6FA4)
private val PlanAccentSoft = Color(0xFFE8EEF6)
private val PlanWarnBg = Color(0xFFFFF4E5)
private val PlanWarnText = Color(0xFFB06700)

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, ExperimentalPermissionsApi::class)
@Composable
fun TripPlanningPage(navController: NavController, tripViewModel: TripViewModel = viewModel()) {
    val context = LocalContext.current

    val locationPermissions =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        listOf(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION
        )
        } else {
        listOf(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION
        )
        }
    val locationPermissionsState =
        rememberMultiplePermissionsState(permissions = locationPermissions)

    var userLocation by remember { mutableStateOf<Pair<Double, Double>?>(null) }

    val isLoggedIn =
            try {
                UserSession.isLoggedIn()
            } catch (e: Exception) {
                false
            }
    val userId =
            try {
                UserSession.getUserId()
            } catch (e: Exception) {
                null
            }

    val generateTripState by tripViewModel.generateTripState.collectAsState()
    val chatSessionsState by tripViewModel.chatSessionsState.collectAsState()
    val chatMessagesState by tripViewModel.chatMessagesState.collectAsState()
    val currentChatSessionId by tripViewModel.currentChatSessionId.collectAsState()
    val coroutineScope = rememberCoroutineScope()
    var inputText by remember { mutableStateOf("") }
    val messages = remember {
        mutableStateListOf<AgentMessage>()
    }
    var pendingDeleteSessionId by remember { mutableStateOf<Int?>(null) }

    LaunchedEffect(userId) {
        if (isLoggedIn && userId != null) {
            tripViewModel.getRecentTrips(userId, 5)
            tripViewModel.loadChatSessions(userId)
        }
    }

    LaunchedEffect(locationPermissionsState.allPermissionsGranted) {
        if (locationPermissionsState.allPermissionsGranted) {
            userLocation =
                    try {
                        fetchCurrentLocation(context)?.let { Pair(it.latitude, it.longitude) }
                    } catch (e: Exception) {
                        null
                    }
        }
    }

    LaunchedEffect(chatMessagesState) {
        when (val state = chatMessagesState) {
            is ChatMessagesState.Success -> {
                messages.clear()
                if (state.messages.isEmpty()) {
                    messages.add(
                        AgentMessage(
                            role = "assistant",
                            content = "你好，我是银龄智护运动助手。告诉我你的目标，我会生成可执行的餐后计划。"
                        )
                    )
                } else {
                    state.messages.forEach { message ->
                        messages.add(message.toAgentMessage())
                    }
                }
            }
            is ChatMessagesState.Idle -> {
                if (messages.isEmpty()) {
                    messages.add(
                        AgentMessage(
                            role = "assistant",
                            content = "你好，我是银龄智护运动助手。告诉我你的目标，我会生成可执行的餐后计划。"
                        )
                    )
                }
            }
            else -> {}
        }
    }

    LaunchedEffect(generateTripState) {
        when (val state = generateTripState) {
            is GenerateTripState.Success -> {
                tripViewModel.resetGenerateTripState()
            }
            is GenerateTripState.Error -> {
                messages.add(AgentMessage("assistant", "生成失败：${state.message}"))
                tripViewModel.resetGenerateTripState()
            }
            else -> {}
        }
    }

    val suggestions = listOf(
            "给我一个30分钟晚饭后散步计划",
            "今天只想做低强度运动",
            "帮我安排周末两天减脂计划",
            "生成适合膝盖不适的运动"
    )

    Column(
            modifier =
                    Modifier.fillMaxSize()
                            .background(
                                    Brush.verticalGradient(
                                        listOf(PlanBgTop, Color(0xFFEDF2F6), PlanBgBottom)
                                    )
                            )
                            .imePadding()
    ) {
        TopAppBar(
                title = {
                    Column {
                        Text("AI 运动助手", fontWeight = FontWeight.Bold, color = PlanPrimary)
                        Text("对话式规划", fontSize = 12.sp, color = PlanSub)
                    }
                },
                navigationIcon = {
                    IconButton(onClick = { navController.navigateUp() }) {
                        Icon(Icons.Default.KeyboardArrowLeft, contentDescription = "返回", tint = PlanPrimary)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
        )

        ChatSessionBar(
            sessions = (chatSessionsState as? ChatSessionsState.Success)?.sessions.orEmpty(),
            currentSessionId = currentChatSessionId,
            onSessionClick = { sessionId ->
                if (userId != null) {
                    tripViewModel.selectChatSession(sessionId, userId)
                }
            },
            onCreateSession = {
                if (userId != null) {
                    coroutineScope.launch {
                        val newSessionId = tripViewModel.createChatSession(userId, "新对话")
                        tripViewModel.loadChatSessions(userId)
                        if (newSessionId != null) {
                            tripViewModel.loadChatMessages(newSessionId, userId)
                        } else {
                            messages.clear()
                        }
                    }
                }
            },
            onDeleteSession = { sessionId -> pendingDeleteSessionId = sessionId }
        )

        Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            suggestions.forEachIndexed { index, suggestion ->
                if (index < 2) {
                    SuggestionChip(text = suggestion) { inputText = suggestion }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(messages) { message ->
                ChatBubble(
                        message = message,
                        onViewPlan = { tripId -> navController.navigate(Screen.TripDetail.createRoute(tripId.toString())) }
                )
            }

            if (generateTripState is GenerateTripState.Loading) {
                item {
                    AgentGeneratingCard()
                }
            }


        }

        Surface(
            modifier =
                Modifier.fillMaxWidth()
                    .background(Color.Transparent)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
            color = Color(0xCCFFFFFF),
            shape = RoundedCornerShape(22.dp),
            tonalElevation = 0.dp,
            shadowElevation = 0.dp
        ) {
            Row(
                modifier =
                    Modifier.fillMaxWidth()
                        .border(
                            width = 1.dp,
                            color = Color(0x334D6FA4),
                            shape = RoundedCornerShape(22.dp)
                        )
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                        value = inputText,
                        onValueChange = { inputText = it },
                modifier = Modifier.weight(1f),
                        placeholder = { Text("输入你的运动需求...") },
                        shape = RoundedCornerShape(14.dp),
                singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(onSend = {
                            if (inputText.isBlank()) return@KeyboardActions
                            if (!isLoggedIn || userId == null) {
                                navController.navigate(Screen.Login.route)
                                return@KeyboardActions
                            }
                            if (!locationPermissionsState.allPermissionsGranted) {
                                locationPermissionsState.launchMultiplePermissionRequest()
                                return@KeyboardActions
                            }
                            val prompt = inputText.trim()
                            messages.add(AgentMessage("user", prompt))
                            inputText = ""
                            if (userId != null) {
                                tripViewModel.sendChatPrompt(
                                    userId = userId,
                                    query = prompt,
                                    latitude = userLocation?.first,
                                    longitude = userLocation?.second
                                )
                            }
                        }),
                        colors =
                                OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = Color(0xFFF7FAFF),
                                unfocusedContainerColor = Color(0xFFF7FAFF),
                                focusedBorderColor = PlanAccent,
                                unfocusedBorderColor = Color(0xFFD9E0E6)
                                )
                )
                Surface(
                        modifier = Modifier.size(44.dp).clickable {
                            if (inputText.isBlank()) return@clickable
                            if (!isLoggedIn || userId == null) {
                                navController.navigate(Screen.Login.route)
                                return@clickable
                            }
                            if (!locationPermissionsState.allPermissionsGranted) {
                                locationPermissionsState.launchMultiplePermissionRequest()
                                return@clickable
                            }
                            val prompt = inputText.trim()
                            messages.add(AgentMessage("user", prompt))
                            inputText = ""
                            if (userId != null) {
                                tripViewModel.sendChatPrompt(
                                    userId = userId,
                                    query = prompt,
                                    latitude = userLocation?.first,
                                    longitude = userLocation?.second
                                )
                            }
                        },
                        shape = CircleShape,
                        color = PlanAccent
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "发送", tint = Color.White)
                    }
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

@Suppress("MissingPermission")
private suspend fun fetchCurrentLocation(context: Context): Location? {
    return withContext(Dispatchers.IO) {
        try {
            val fusedLocationClient = LocationServices.getFusedLocationProviderClient(context)
            val lastLocation = fusedLocationClient.lastLocation.await()
            if (lastLocation != null) {
                val timeDiff = System.currentTimeMillis() - lastLocation.time
                if (timeDiff in 0..60_000) {
                    return@withContext lastLocation
                }
            }

            fusedLocationClient
                    .getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, null)
                    .await()
        } catch (e: Exception) {
            null
        }
    }
}

@Composable
private fun SuggestionChip(text: String, onClick: () -> Unit) {
    Surface(
            shape = RoundedCornerShape(14.dp),
            color = PlanAccentSoft,
            modifier = Modifier.clickable(onClick = onClick)
    ) {
        Text(
                text = text,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            color = Color(0xFF5D6F86),
                fontSize = 12.sp,
                maxLines = 1
        )
    }
}

@Composable
private fun ChatBubble(message: AgentMessage, onViewPlan: (Int) -> Unit) {
    val isUser = message.role == "user"
    Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start
    ) {
        Surface(
                shape = RoundedCornerShape(16.dp),
            color = if (isUser) PlanAccent else Color.White,
                tonalElevation = if (isUser) 0.dp else 1.dp,
                modifier = Modifier.fillMaxWidth(0.86f)
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                if (!isUser) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Default.Psychology, contentDescription = null, tint = PlanAccent, modifier = Modifier.size(16.dp))
                        Text("运动Agent", color = PlanAccent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                }
                Text(
                        message.content,
                        color = if (isUser) Color.White else PlanPrimary,
                        lineHeight = 20.sp
                )
                if (!isUser && message.flowType != null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    FlowTypeBadge(flowType = message.flowType)
                }
                if (!isUser && message.trace.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    AgentTraceCard(trace = message.trace)
                }
                if (message.tripId != null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    TextButton(onClick = { onViewPlan(message.tripId) }) {
                        Text("查看计划详情", color = PlanAccent, fontWeight = FontWeight.SemiBold)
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
    val pendingSteps =
            listOf(
                    "读取用户上下文",
                    "读取今日摄入热量",
                    "AI生成行程计划",
                    "保存行程数据"
            )
    Surface(shape = RoundedCornerShape(16.dp), color = Color.White) {
        Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = PlanAccent
                )
                Text("正在为你规划运动行程...", color = PlanPrimary, fontSize = 13.sp)
            }
            pendingSteps.forEachIndexed { index, stepName ->
                Text(
                        text = "${index + 1}. ⏳ $stepName",
                        color = PlanSub,
                        fontSize = 12.sp
                )
            }
        }
    }
}

@Composable
private fun FlowTypeBadge(flowType: String) {
    val isAgent = flowType == "agent"
    val bgColor = if (isAgent) PlanAccentSoft else PlanWarnBg
    val textColor = if (isAgent) PlanAccent else PlanWarnText
    val text = if (isAgent) "流程类型：Agent智能编排" else "流程类型：Legacy自动降级"

    Surface(shape = RoundedCornerShape(12.dp), color = bgColor) {
        Text(
                text = text,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                color = textColor,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium
        )
    }
}

@Composable
private fun AgentTraceCard(trace: List<AgentTraceStep>) {
    val totalLatency = trace.sumOf { it.latencyMs }
    Surface(shape = RoundedCornerShape(12.dp), color = Color(0xFFF7FAFF)) {
        Column(
                modifier = Modifier.padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                    text = "执行步骤 ${trace.size} 个，总耗时 ${totalLatency}ms",
                    color = PlanPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
            )
            trace.forEachIndexed { index, step ->
                val statusIcon = if (step.ok) "✅" else "❌"
                val retryText = if (step.attempt > 1) " (重试${step.attempt}次)" else ""
                Text(
                        text =
                                "${index + 1}. $statusIcon ${toolDisplayName(step.tool)} · ${step.latencyMs}ms$retryText",
                        color = if (step.ok) PlanSub else PlanWarnText,
                        fontSize = 12.sp
                )
            }
        }
    }
}

private fun toolDisplayName(tool: String): String {
    return when (tool) {
        "tool_get_user_context" -> "读取用户上下文"
        "tool_get_today_intake" -> "读取今日摄入热量"
        "tool_generate_trip_data" -> "AI生成行程计划"
        "tool_persist_trip" -> "保存行程数据"
        else -> tool
    }
}

private fun ChatMessageData.toAgentMessage(): AgentMessage {
    return AgentMessage(
        role = role,
        content = content,
        tripId = tripId,
        flowType = flowType,
        trace = traceJson.orEmpty()
    )
}
