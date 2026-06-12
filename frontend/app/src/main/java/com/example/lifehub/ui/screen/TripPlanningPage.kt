package com.example.lifehub.ui.screen

import android.Manifest
import android.content.Context
import android.location.Location
import com.amap.api.location.AMapLocation
import com.amap.api.location.AMapLocationClient
import com.amap.api.location.AMapLocationClientOption
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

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
private val PlanLocateBg = Color(0xFFFFF0CC)
private val PlanLocateText = Color(0xFF8A5200)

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
    val isLoggedIn = try { UserSession.isLoggedIn() } catch (_: Exception) { false }
    val userId = try { UserSession.getUserId() } catch (_: Exception) { null }

    val generateTripState by tripViewModel.generateTripState.collectAsState()
    val chatSessionsState by tripViewModel.chatSessionsState.collectAsState()
    val chatMessagesState by tripViewModel.chatMessagesState.collectAsState()
    val currentChatSessionId by tripViewModel.currentChatSessionId.collectAsState()

    val coroutineScope = rememberCoroutineScope()
    var inputText by remember { mutableStateOf("") }
    var pendingDeleteSessionId by remember { mutableStateOf<Int?>(null) }
    var showSessionSheet by remember { mutableStateOf(false) }
    var showLocationWarning by remember { mutableStateOf(false) }
    var isLocating by remember { mutableStateOf(false) }

    val sessions = (chatSessionsState as? ChatSessionsState.Success)?.sessions ?: emptyList()
    val remoteMessages = (chatMessagesState as? ChatMessagesState.Success)?.messages ?: emptyList()
    val currentSessionTitle = sessions.firstOrNull { it.id == currentChatSessionId }?.title ?: "会话列表"
    val renderedMessages = if (remoteMessages.isEmpty()) {
        listOf(AgentMessage("assistant", "你好，我是知食慧动运动助手。"))
    } else {
        remoteMessages.map { it.toAgentMessage() }
    }

    LaunchedEffect(userId) {
        if (isLoggedIn && userId != null) {
            tripViewModel.getRecentTrips(userId, 5)
            tripViewModel.loadChatSessions(userId)
        }
    }

    LaunchedEffect(Unit) {
        // 页面加载时自动请求位置权限
        if (!locationPermissionsState.allPermissionsGranted && !locationPermissionsState.shouldShowRationale) {
            locationPermissionsState.launchMultiplePermissionRequest()
        }
    }

    LaunchedEffect(locationPermissionsState.allPermissionsGranted) {
        if (locationPermissionsState.allPermissionsGranted) {
            userLocation = fetchCurrentLocationWithRetry(context)?.let { Pair(it.latitude, it.longitude) }
        }
    }

    val suggestions = listOf("30分钟散步", "低强度运动", "周末减脂", "膝盖友好")
    val keyboardHeightPx = WindowInsets.ime.getBottom(density)
    val navBottomPx = WindowInsets.navigationBars.getBottom(density)
    val bottomInsetPx = maxOf(keyboardHeightPx, navBottomPx)
    val bottomInset = with(density) { bottomInsetPx.toDp() }

    fun submitPrompt() {
        if (inputText.isBlank() || userId == null) return

        coroutineScope.launch {
            if (userLocation == null) {
                try {
                    isLocating = true
                    userLocation = fetchCurrentLocationWithRetry(context)?.let { Pair(it.latitude, it.longitude) }
                } finally {
                    isLocating = false
                }
            }

            val safeLocation = userLocation
            val prompt = inputText.trim()
            inputText = ""
            tripViewModel.sendChatPrompt(
                userId = userId,
                query = prompt,
                latitude = safeLocation?.first,
                longitude = safeLocation?.second
            )
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(PlanBgTop, Color(0xFFEEF8F0), PlanBgBottom)))
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawCircle(
                color = PlanHeaderGlow.copy(alpha = 0.16f),
                radius = 320f,
                center = Offset(size.width * 0.92f, size.height * 0.08f)
            )
        }

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            topBar = {
                TopAppBar(
                    title = { Text("AI 运动助手", fontWeight = FontWeight.Bold, color = PlanPrimary) },
                    navigationIcon = {
                        IconButton(onClick = { navController.navigateUp() }) {
                            Icon(Icons.Default.KeyboardArrowLeft, contentDescription = "返回", tint = PlanPrimary)
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
                )
            }
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                        .clickable { showSessionSheet = true },
                    shape = RoundedCornerShape(14.dp),
                    color = Color.White.copy(alpha = 0.9f)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "会话列表 · ${sessions.size}",
                            color = PlanSub,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = currentSessionTitle,
                            color = PlanPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }
                }

                if (chatSessionsState is ChatSessionsState.Error) {
                    val message = (chatSessionsState as ChatSessionsState.Error).message
                    WarnBanner(message = "会话服务异常：$message")
                }

                LazyRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(suggestions) { text ->
                        SuggestionChip(text) { inputText = text }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp),
                    contentPadding = PaddingValues(bottom = 96.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(renderedMessages) {
                        ChatBubble(it) { id ->
                            navController.navigate(Screen.TripDetail.createRoute(id.toString()))
                        }
                    }

                    if (chatMessagesState is ChatMessagesState.Error) {
                        val message = (chatMessagesState as ChatMessagesState.Error).message
                        item { WarnBanner(message = "消息加载失败：$message") }
                    }

                    if (generateTripState is GenerateTripState.Loading) {
                        item { AgentGeneratingCard() }
                    }
                }
            }
        }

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
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, PlanAccent.copy(alpha = 0.3f), RoundedCornerShape(24.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (isLocating) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        color = PlanLocateBg
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(14.dp),
                                strokeWidth = 2.dp,
                                color = PlanLocateText
                            )
                            Text(
                                text = "正在获取当前位置，请稍候。按钮变为绿色后即可发送消息。",
                                color = PlanLocateText,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = inputText,
                        onValueChange = { inputText = it },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 52.dp, max = 140.dp),
                        placeholder = { Text("输入运动需求...", color = PlanSub.copy(alpha = 0.7f)) },
                        shape = RoundedCornerShape(16.dp),
                        singleLine = false,
                        minLines = 1,
                        maxLines = 4,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Default),
                        keyboardActions = KeyboardActions(onSend = { submitPrompt() }),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = PlanInputBg,
                            unfocusedContainerColor = PlanInputBg,
                            focusedBorderColor = Color.Transparent,
                            unfocusedBorderColor = Color.Transparent
                        )
                    )
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        IconButton(
                            onClick = { if (!isLocating) submitPrompt() },
                            modifier = Modifier
                                .size(42.dp)
                                .background(if (isLocating) PlanSub.copy(alpha = 0.45f) else PlanAccent, CircleShape)
                        ) {
                            if (isLocating) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    color = Color.White,
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.Send,
                                    contentDescription = "发送",
                                    tint = Color.White,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        if (isLocating) {
                            Text(
                                text = "定位中",
                                color = PlanLocateText,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }

    if (showSessionSheet) {
        ChatSessionSheet(
            sessions = sessions,
            currentSessionId = currentChatSessionId,
            onDismiss = { showSessionSheet = false },
            onSessionClick = { sessionId ->
                if (userId != null) {
                    tripViewModel.selectChatSession(sessionId, userId)
                }
                showSessionSheet = false
            },
            onCreateSession = {
                if (userId != null) {
                    coroutineScope.launch {
                        val newSessionId = tripViewModel.createChatSession(userId, null)
                        if (newSessionId != null) {
                            tripViewModel.selectChatSession(newSessionId, userId)
                        }
                        showSessionSheet = false
                    }
                }
            },
            onDeleteSession = { sessionId ->
                pendingDeleteSessionId = sessionId
            }
        )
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
                }) {
                    Text("删除")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteSessionId = null }) {
                    Text("取消")
                }
            }
        )
    }

    if (showLocationWarning) {
        AlertDialog(
            onDismissRequest = { showLocationWarning = false },
            title = { Text("📍 位置服务提醒") },
            text = { Text("未能获取到您的经纬度，本次请求已被前端拦截，未发送到后端。\n\n请检查：\n• 是否授予了位置权限\n• 设备定位/GPS是否开启\n• 网络与定位服务是否可用\n\n确认后请重试。") },
            confirmButton = {
                TextButton(onClick = {
                    showLocationWarning = false
                    coroutineScope.launch {
                        if (!locationPermissionsState.allPermissionsGranted) {
                            locationPermissionsState.launchMultiplePermissionRequest()
                        } else {
                            try {
                                isLocating = true
                                userLocation = fetchCurrentLocationWithRetry(context)?.let { Pair(it.latitude, it.longitude) }
                            } finally {
                                isLocating = false
                            }
                        }
                    }
                }) {
                    Text("去授权")
                }
            },
            dismissButton = {
                TextButton(onClick = { showLocationWarning = false }) {
                    Text("取消")
                }
            }
        )
    }
}

private fun ChatMessageData.toAgentMessage(): AgentMessage {
    return AgentMessage(
        role = role,
        content = content,
        tripId = tripId,
        flowType = flowType,
        trace = traceJson ?: emptyList()
    )
}

@Suppress("MissingPermission")
private suspend fun fetchCurrentLocation(context: Context): Location? {
    return withContext(Dispatchers.IO) {
        try {
            fetchAmapCurrentLocation(context)?.let { return@withContext it }

            val client = LocationServices.getFusedLocationProviderClient(context)
            withTimeoutOrNull(5000L) {
                client.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, null).await()
                    ?: client.lastLocation.await()
            }
        } catch (_: Exception) {
            null
        }
    }
}

@Suppress("MissingPermission")
private suspend fun fetchAmapCurrentLocation(context: Context): Location? {
    return withTimeoutOrNull(8000L) {
        suspendCancellableCoroutine { continuation ->
            var client: AMapLocationClient? = null
            try {
                client = AMapLocationClient(context.applicationContext)
                val option = AMapLocationClientOption().apply {
                    locationMode = AMapLocationClientOption.AMapLocationMode.Hight_Accuracy
                    isOnceLocation = true
                    isNeedAddress = false
                    isMockEnable = false
                    httpTimeOut = 6000L
                }

                client.setLocationOption(option)
                client.setLocationListener { amapLocation: AMapLocation? ->
                    val location = if (
                        amapLocation != null &&
                        amapLocation.errorCode == 0 &&
                        amapLocation.latitude != 0.0 &&
                        amapLocation.longitude != 0.0
                    ) {
                        Location("amap").apply {
                            latitude = amapLocation.latitude
                            longitude = amapLocation.longitude
                            accuracy = amapLocation.accuracy
                            time = amapLocation.time
                        }
                    } else {
                        null
                    }

                    client?.stopLocation()
                    client?.onDestroy()
                    if (continuation.isActive) {
                        continuation.resume(location)
                    }
                }
                continuation.invokeOnCancellation {
                    client?.stopLocation()
                    client?.onDestroy()
                }
                client.startLocation()
            } catch (_: Exception) {
                client?.stopLocation()
                client?.onDestroy()
                if (continuation.isActive) {
                    continuation.resume(null)
                }
            }
        }
    }
}

@Suppress("MissingPermission")
private suspend fun fetchCurrentLocationWithRetry(
    context: Context,
    maxAttempts: Int = 3,
    retryDelayMs: Long = 600L
): Location? {
    repeat(maxAttempts) { attempt ->
        val location = fetchCurrentLocation(context)
        if (location != null) return location
        if (attempt < maxAttempts - 1) delay(retryDelayMs)
    }
    return null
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
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = if (isUser) PlanAccent else Color.White,
            tonalElevation = 1.dp,
            modifier = Modifier.widthIn(min = 56.dp, max = 300.dp)
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                if (!isUser) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Default.Psychology, contentDescription = null, tint = PlanAccent, modifier = Modifier.size(16.dp))
                        Text("运动Agent", color = PlanAccent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.height(6.dp))
                }
                Text(message.content, color = if (isUser) Color.White else PlanPrimary)
                
                if (!isUser && message.trace.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    AgentTraceCard(message.trace)
                }

                if (message.tripId != null) {
                    Spacer(Modifier.height(10.dp))
                    Button(
                        onClick = { onViewPlan(message.tripId) },
                        colors = ButtonDefaults.buttonColors(containerColor = PlanAccentSoft),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text("查看计划详情", color = PlanAccent, fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ChatSessionSheet(
    sessions: List<ChatSessionData>,
    currentSessionId: Int?,
    onDismiss: () -> Unit,
    onSessionClick: (Int) -> Unit,
    onCreateSession: () -> Unit,
    onDeleteSession: (Int) -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFFFDFEFD)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("会话列表", color = PlanPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                TextButton(onClick = onCreateSession) {
                    Text("新建对话", color = PlanAccent)
                }
            }

            if (sessions.isEmpty()) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp, bottom = 16.dp),
                    shape = RoundedCornerShape(12.dp),
                    color = PlanAccentSoft
                ) {
                    Text(
                        text = "暂无会话，点击右上角新建",
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        color = PlanSub,
                        fontSize = 12.sp
                    )
                }
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 16.dp)
            ) {
                items(sessions) { session ->
                    val selected = session.id == currentSessionId
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (selected) PlanAccent else Color.White,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSessionClick(session.id) }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = session.title,
                                color = if (selected) Color.White else PlanPrimary,
                                fontSize = 13.sp,
                                maxLines = 1,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(onClick = { onDeleteSession(session.id) }, modifier = Modifier.size(22.dp)) {
                                Icon(
                                    imageVector = Icons.Default.Delete,
                                    contentDescription = "删除会话",
                                    tint = if (selected) Color.White else PlanSub,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WarnBanner(message: String) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp),
        shape = RoundedCornerShape(12.dp),
        color = PlanWarnBg
    ) {
        Text(
            text = message,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            color = PlanWarnText,
            fontSize = 12.sp
        )
    }
}

@Composable
private fun AgentGeneratingCard() {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color.White,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, PlanAccent.copy(0.1f), RoundedCornerShape(16.dp))
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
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
            trace.forEach { step ->
                Text("${if (step.ok) "✅" else "❌"} ${step.tool}", fontSize = 11.sp)
            }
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
