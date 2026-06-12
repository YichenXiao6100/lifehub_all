package com.example.lifehub.ui.screen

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.DirectionsRun
import androidx.compose.material.icons.filled.Fastfood
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import com.example.lifehub.data.UserSession
import com.example.lifehub.navigation.Screen
import com.example.lifehub.viewmodel.DietRecordsState
import com.example.lifehub.viewmodel.FoodViewModel
import com.example.lifehub.viewmodel.HomeTripsState
import com.example.lifehub.viewmodel.TripListState
import com.example.lifehub.viewmodel.TripViewModel

@Composable
fun HomePage(
        navController: NavController,
        tripViewModel: TripViewModel = viewModel(),
        foodViewModel: FoodViewModel = viewModel()
) {
    var showCalendarDialog by remember { mutableStateOf(false) }
    var showQuickActionsDialog by remember { mutableStateOf(false) }
    var showNotificationsDialog by remember { mutableStateOf(false) }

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

    LaunchedEffect(isLoggedIn, userId) {
        if (isLoggedIn && userId != null) {
            tripViewModel.getHomeTrips(userId, limit = 3)
            foodViewModel.getTodayDietRecords(userId)
            tripViewModel.getTripList(userId)
            foodViewModel.getDietRecords(userId)
        }
    }

    val homeTripsState by tripViewModel.homeTripsState.collectAsState()
    val todayDietRecordsState by foodViewModel.todayDietRecordsState.collectAsState()
    val tripListState by tripViewModel.tripListState.collectAsState()
    val allDietRecordsState by foodViewModel.dietRecordsState.collectAsState()

    val totalCalories =
            remember(todayDietRecordsState) {
                when (val state = todayDietRecordsState) {
                    is DietRecordsState.Success -> state.records.values.flatten().sumOf { it.calories }
                    else -> 0.0
                }
            }
    val remainingCalories = (2117.0 - totalCalories).coerceAtLeast(0.0)
    val todayDate = remember { java.time.LocalDate.now().toString() }

    Column(
            modifier =
                    Modifier.fillMaxSize()
                            .background(Color(0xFFF3F6F8))
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 18.dp, vertical = 16.dp)
    ) {
        Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(shape = CircleShape, color = Color(0xFFE9EEF2), modifier = Modifier.size(38.dp)) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.Person, contentDescription = null, tint = Color(0xFF4C5A67))
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                HeaderCircleIcon(Icons.Default.CalendarMonth) { showCalendarDialog = true }
                HeaderCircleIcon(Icons.Default.GridView) { showQuickActionsDialog = true }
                HeaderCircleIcon(Icons.Default.Notifications) { showNotificationsDialog = true }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF24C0CD))
        ) {
            Column(modifier = Modifier.padding(18.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Column {
                        Text("今日健康概览", color = Color.White.copy(alpha = 0.92f), fontSize = 14.sp)
                        Text(
                                text = String.format("%.0f", remainingCalories),
                                color = Color.White,
                                fontSize = 52.sp,
                                fontWeight = FontWeight.Black
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("剩余热量(千卡)", color = Color.White.copy(alpha = 0.86f), fontSize = 12.sp)
                        Text(todayDate, color = Color.White.copy(alpha = 0.8f), fontSize = 12.sp)
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                Text(
                        "饮食摄入 ${totalCalories.toInt()} 千卡 · 推荐 2117 千卡",
                        color = Color.White.copy(alpha = 0.9f),
                        fontSize = 13.sp
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
            SmallInfoCard(
                    modifier = Modifier.weight(1f),
                    title = "饮食记录",
                    value = when (allDietRecordsState) {
                        is DietRecordsState.Success ->
                        (allDietRecordsState as DietRecordsState.Success).records.values.sumOf { it.size }
                                        .toString()
                        else -> "0"
                    },
                    icon = Icons.Default.Fastfood,
                    onClick = { navController.navigate(Screen.AllDietRecords.route) }
            )
            SmallInfoCard(
                    modifier = Modifier.weight(1f),
                    title = "运动计划",
                    value = when (tripListState) {
                    is TripListState.Success -> (tripListState as TripListState.Success).trips.size.toString()
                        else -> "0"
                    },
                    icon = Icons.Default.DirectionsRun,
                    onClick = { navController.navigate(Screen.TripList.route) }
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        SectionTitle("快捷入口")
        Spacer(modifier = Modifier.height(10.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
            ActionTile(
                    modifier = Modifier.weight(1f),
                    title = "菜单识别",
                    subtitle = "拍照识别营养",
                    icon = Icons.Default.Fastfood,
                    onClick = { navController.navigate(Screen.Camera.route) }
            )
            ActionTile(
                    modifier = Modifier.weight(1f),
                    title = "AI运动",
                    subtitle = "智能对话规划",
                    icon = Icons.Default.Timeline,
                    onClick = {
                        navController.navigate(Screen.TripPlanning.route) {
                            launchSingleTop = true
                            restoreState = true
                        }
                    }
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        SectionTitle("最近计划")
        Spacer(modifier = Modifier.height(10.dp))

        when (val state = homeTripsState) {
            is HomeTripsState.Success -> {
                if (state.trips.isEmpty()) {
                    EmptyHintCard("暂无计划，点击 AI 运动开始生成")
                } else {
                    state.trips.forEach { trip ->
                        Surface(
                                modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(bottom = 10.dp)
                                        .clickable {
                                            navController.navigate(
                                                    Screen.TripDetail.createRoute(trip.tripId.toString())
                                            )
                                        },
                                shape = RoundedCornerShape(16.dp),
                                color = Color.White
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Text(
                                        text = trip.title,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Color(0xFF2D3A47)
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                        text = (trip.destination ?: "未设置地点") + " · ${trip.itemCount} 项",
                                        fontSize = 12.sp,
                                        color = Color(0xFF7C8895)
                                )
                            }
                        }
                    }
                }
            }
            else -> EmptyHintCard("正在加载计划数据...")
        }

        Spacer(modifier = Modifier.height(88.dp))
    }

    if (showCalendarDialog) {
        AlertDialog(
                onDismissRequest = { showCalendarDialog = false },
                title = { Text("今日行程") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("日期：$todayDate")
                        Text("今日饮食摄入：${totalCalories.toInt()} 千卡")
                        Text("剩余热量：${remainingCalories.toInt()} 千卡")
                    }
                },
                confirmButton = {
                    Button(
                            onClick = {
                                showCalendarDialog = false
                                navController.navigate(Screen.Stats.route)
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF28B8C7))
                    ) {
                        Text("查看热量分析")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showCalendarDialog = false }) {
                        Text("关闭")
                    }
                }
        )
    }

    if (showQuickActionsDialog) {
        AlertDialog(
                onDismissRequest = { showQuickActionsDialog = false },
                title = { Text("快捷入口") },
                text = { Text("你可以快速进入常用功能。") },
                confirmButton = {
                    Button(
                            onClick = {
                                showQuickActionsDialog = false
                                navController.navigate(Screen.TripPlanning.route)
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF28B8C7))
                    ) {
                        Text("去 AI 运动")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showQuickActionsDialog = false }) {
                        Text("取消")
                    }
                }
        )
    }

    if (showNotificationsDialog) {
        AlertDialog(
                onDismissRequest = { showNotificationsDialog = false },
                title = { Text("提醒") },
                text = {
                    val recentTripText =
                            when (val state = homeTripsState) {
                                is HomeTripsState.Success -> {
                                    if (state.trips.isEmpty()) "你还没有运动计划，建议先生成一个。"
                                    else "你有 ${state.trips.size} 条最近计划，记得按时完成。"
                                }
                                else -> "暂无新的提醒。"
                            }
                    Text(recentTripText)
                },
                confirmButton = {
                    Button(
                            onClick = { showNotificationsDialog = false },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF28B8C7))
                    ) {
                        Text("知道了")
                    }
                }
        )
    }
}

@Composable
private fun HeaderCircleIcon(
        icon: androidx.compose.ui.graphics.vector.ImageVector,
        onClick: () -> Unit
) {
    Surface(
            shape = CircleShape,
            color = Color(0xFFE9EEF2),
            modifier = Modifier.size(34.dp).clickable(onClick = onClick)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, tint = Color(0xFF4D5B68), modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
private fun SectionTitle(title: String) {
    Text(title, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color(0xFF263140))
}

@Composable
private fun SmallInfoCard(
        modifier: Modifier = Modifier,
        title: String,
        value: String,
        icon: androidx.compose.ui.graphics.vector.ImageVector,
        onClick: () -> Unit
) {
    Surface(
            modifier = modifier.clickable(onClick = onClick),
            shape = RoundedCornerShape(16.dp),
            color = Color.White
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(icon, contentDescription = null, tint = Color(0xFF28B8C7), modifier = Modifier.size(20.dp))
            Text(value, fontWeight = FontWeight.Bold, fontSize = 24.sp, color = Color(0xFF263140))
            Text(title, fontSize = 12.sp, color = Color(0xFF7C8895))
        }
    }
}

@Composable
private fun ActionTile(
        modifier: Modifier = Modifier,
        title: String,
        subtitle: String,
        icon: androidx.compose.ui.graphics.vector.ImageVector,
        onClick: () -> Unit
) {
    Surface(modifier = modifier.clickable(onClick = onClick), shape = RoundedCornerShape(18.dp), color = Color.White) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(
                    modifier = Modifier
                            .size(30.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(
                                    Brush.linearGradient(
                                            listOf(Color(0xFF36CBD1), Color(0xFF56D7B9))
                                    )
                            ),
                    contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
            }
            Text(title, fontWeight = FontWeight.SemiBold, color = Color(0xFF2A3341))
            Text(subtitle, fontSize = 12.sp, color = Color(0xFF7C8895))
        }
    }
}

@Composable
private fun EmptyHintCard(text: String) {
    Surface(shape = RoundedCornerShape(16.dp), color = Color.White, modifier = Modifier.fillMaxWidth()) {
        Text(
                text = text,
                modifier = Modifier.padding(14.dp),
                fontSize = 12.sp,
                color = Color(0xFF7C8895)
        )
    }
}
