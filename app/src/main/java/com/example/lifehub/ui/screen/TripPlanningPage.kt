package com.example.lifehub.ui.screen

import android.Manifest
import android.content.Context
import android.location.Location
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.Psychology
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
import com.example.lifehub.data.UserSession
import com.example.lifehub.navigation.Screen
import com.example.lifehub.viewmodel.GenerateTripState
import com.example.lifehub.viewmodel.RecentTripsState
import com.example.lifehub.viewmodel.TripViewModel
import com.google.accompanist.permissions.ExperimentalPermissionsApi
import com.google.accompanist.permissions.rememberMultiplePermissionsState
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

private data class AgentMessage(
        val role: String,
        val content: String,
        val tripId: Int? = null
)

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
    val recentTripsState by tripViewModel.recentTripsState.collectAsState()

    var inputText by remember { mutableStateOf("") }
    val messages = remember {
        mutableStateListOf(
                AgentMessage("assistant", "你好，我是银龄智护运动助手。告诉我你的目标，我会生成可执行的餐后计划。")
        )
    }

    LaunchedEffect(userId) {
        if (isLoggedIn && userId != null) {
            tripViewModel.getRecentTrips(userId, 5)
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

    LaunchedEffect(generateTripState) {
        when (val state = generateTripState) {
            is GenerateTripState.Success -> {
                messages.add(
                        AgentMessage(
                                role = "assistant",
                                content = "已生成计划：${state.tripPlan.title}，点击下方可查看详情。",
                                tripId = state.tripPlan.tripId
                        )
                )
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
                                            listOf(Color(0xFFF1F5F7), Color(0xFFEEF3F5), Color.White)
                                    )
                            )
                            .imePadding()
    ) {
        TopAppBar(
                title = {
                    Column {
                        Text("AI 运动助手", fontWeight = FontWeight.Bold, color = Color(0xFF1F2A38))
                        Text("Agent 对话规划", fontSize = 12.sp, color = Color(0xFF8090A0))
                    }
                },
                navigationIcon = {
                    IconButton(onClick = { navController.navigateUp() }) {
                        Icon(Icons.Default.KeyboardArrowLeft, contentDescription = "返回", tint = Color(0xFF2A3441))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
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
                    Surface(shape = RoundedCornerShape(16.dp), color = Color.White) {
                        Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Color(0xFF25C0CD))
                            Text("正在生成个性化计划...", color = Color(0xFF7A8795), fontSize = 13.sp)
                        }
                    }
                }
            }

            if (recentTripsState is RecentTripsState.Success) {
                val trips = (recentTripsState as RecentTripsState.Success).trips
                if (trips.isNotEmpty()) {
                    item {
                        Text("最近计划", color = Color(0xFF7A8795), fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
                    }
                    items(trips.take(3)) { trip ->
                        Surface(
                                modifier = Modifier.fillMaxWidth().clickable {
                                    navController.navigate(Screen.TripDetail.createRoute(trip.tripId.toString()))
                                },
                                shape = RoundedCornerShape(14.dp),
                                color = Color(0xFFF8FBFC)
                        ) {
                            Row(
                                    modifier = Modifier.padding(12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(trip.title, color = Color(0xFF2B3542), fontWeight = FontWeight.Medium)
                                    Text(
                                            (trip.destination ?: "未设置地点") + " · ${trip.itemCount} 项",
                                            color = Color(0xFF8B98A6),
                                            fontSize = 12.sp
                                    )
                                }
                                Icon(Icons.Default.ChevronRight, contentDescription = null, tint = Color(0xFFA7B1BC))
                            }
                        }
                    }
                }
            }
        }

        Surface(
                modifier = Modifier.fillMaxWidth(),
                color = Color.White,
                shadowElevation = 8.dp
        ) {
            Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                        value = inputText,
                        onValueChange = { inputText = it },
                        modifier = Modifier.weight(1f),
                        placeholder = { Text("输入你的运动需求...") },
                        shape = RoundedCornerShape(14.dp),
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
                            tripViewModel.generateTrip(
                                    userId = userId,
                                    query = prompt,
                                    latitude = userLocation?.first,
                                    longitude = userLocation?.second
                            )
                        }),
                        colors =
                                OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = Color(0xFF25C0CD),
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
                            tripViewModel.generateTrip(
                                    userId = userId,
                                    query = prompt,
                                    latitude = userLocation?.first,
                                    longitude = userLocation?.second
                            )
                        },
                        shape = CircleShape,
                        color = Color(0xFF25C0CD)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "发送", tint = Color.White)
                    }
                }
            }
        }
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
            color = Color(0xFFEAF4F8),
            modifier = Modifier.clickable(onClick = onClick)
    ) {
        Text(
                text = text,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                color = Color(0xFF5C7285),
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
                color = if (isUser) Color(0xFF25C0CD) else Color.White,
                tonalElevation = if (isUser) 0.dp else 1.dp,
                modifier = Modifier.fillMaxWidth(0.86f)
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                if (!isUser) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Default.Psychology, contentDescription = null, tint = Color(0xFF25C0CD), modifier = Modifier.size(16.dp))
                        Text("运动Agent", color = Color(0xFF25C0CD), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                }
                Text(
                        message.content,
                        color = if (isUser) Color.White else Color(0xFF263140),
                        lineHeight = 20.sp
                )
                if (message.tripId != null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    TextButton(onClick = { onViewPlan(message.tripId) }) {
                        Text("查看计划详情", color = Color(0xFF25C0CD), fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}
