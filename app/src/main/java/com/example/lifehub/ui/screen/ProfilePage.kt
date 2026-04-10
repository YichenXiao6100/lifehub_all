package com.example.lifehub.ui.screen

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Grade
import androidx.compose.material.icons.filled.Inbox
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.RunCircle
import androidx.compose.material.icons.filled.Scale
import androidx.compose.material.icons.filled.Score
import androidx.compose.material.icons.filled.Today
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import coil.compose.AsyncImage
import com.example.lifehub.data.ExerciseHistoryState
import com.example.lifehub.data.UserSession
import com.example.lifehub.navigation.Screen
import com.example.lifehub.viewmodel.DietRecordsState
import com.example.lifehub.viewmodel.ExerciseViewModel
import com.example.lifehub.viewmodel.FoodViewModel
import com.example.lifehub.viewmodel.TripListState
import com.example.lifehub.viewmodel.TripViewModel
import com.example.lifehub.viewmodel.UserPreferencesState
import com.example.lifehub.viewmodel.UserViewModel

@Composable
fun ProfilePage(
        navController: NavController,
        viewModel: UserViewModel = viewModel(),
        tripViewModel: TripViewModel = viewModel(),
    foodViewModel: FoodViewModel = viewModel(),
    exerciseViewModel: ExerciseViewModel = viewModel()
) {
    val context = LocalContext.current
    UserSession.init(context)

    val isLoggedIn = remember { UserSession.isLoggedIn() }
    val userId = remember { UserSession.getUserId() }
    val sessionNickname = remember { UserSession.getNickname() ?: "立即登录" }

    val preferencesState by viewModel.userPreferencesState.collectAsState()
    val tripListState by tripViewModel.tripListState.collectAsState()
    val dietRecordsState by foodViewModel.dietRecordsState.collectAsState()
    val exerciseHistoryState by exerciseViewModel.historyState.collectAsState()

    val currentNickname = (preferencesState as? UserPreferencesState.Success)?.data?.nickname ?: sessionNickname
    val avatarUrlRaw = (preferencesState as? UserPreferencesState.Success)?.data?.avatarUrl
    val avatarUrl = com.example.lifehub.network.RetrofitClient.buildAbsoluteUrl(avatarUrlRaw)

    val avatarPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null && isLoggedIn) {
            viewModel.uploadAvatar(uri, context)
        }
    }

    // 确保在组件挂载时加载数据，使用 Unit 作为 key 确保只执行一次
    LaunchedEffect(Unit) {
        val currentUserId = UserSession.getUserId()
        if (currentUserId != null && currentUserId > 0) {
            viewModel.getUserPreferences(currentUserId)
            tripViewModel.getTripList(currentUserId)
            foodViewModel.getDietRecords(currentUserId)
            exerciseViewModel.loadExerciseHistory(userId = currentUserId, limit = 50)
        }
    }

    val weight =
            (preferencesState as? UserPreferencesState.Success)?.data?.weight?.toInt()?.toString()
                    ?: "0"

    // 统计运动记录数量，与饮食记录逻辑一致
    val exerciseRecordCount =
            when (val state = exerciseHistoryState) {
                is ExerciseHistoryState.Success -> state.records.size
                else -> 0
            }

    val calories =
            when (val state = dietRecordsState) {
                is DietRecordsState.Success -> state.records.values.flatten().sumOf { it.calories }.toInt().toString()
                else -> "0"
            }

    val dietRecordCount =
                        when (val state = dietRecordsState) {
                            is com.example.lifehub.viewmodel.DietRecordsState.Success -> {
                                // 统计所有日期的记录总数
                                state.records.values.sumOf { it.size }
                            }
                            else -> 0
                        }

    val plans =
            when (val state = tripListState) {
                is TripListState.Success -> state.trips.size.toString()
                else -> "0"
            }

    Column(
            modifier =
                    Modifier.fillMaxSize()
                            .background(Color(0xFFF1F4F7))
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 14.dp)
    ) {
        Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Surface(shape = CircleShape, color = Color(0xFFE5ECF2), modifier = Modifier.size(62.dp)) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clickable {
                                if (isLoggedIn) {
                                    avatarPicker.launch("image/*")
                                } else {
                                    navController.navigate(Screen.Login.route)
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        if (!avatarUrl.isNullOrBlank()) {
                            AsyncImage(
                                model = avatarUrl,
                                contentDescription = "头像",
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(CircleShape)
                            )
                        } else {
                            Text(
                                text = (currentNickname.ifBlank { "知" }).take(1),
                                color = Color(0xFF5C6B78),
                                fontWeight = FontWeight.Bold,
                                fontSize = 24.sp,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
                Column {
                    Text(
                            text = if (isLoggedIn) (currentNickname.ifBlank { "知食慧动用户" }) else "立即登录",
                            fontSize = 30.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF1F2A37),
                            modifier = Modifier.clickable {
                                if (!isLoggedIn) navController.navigate(Screen.Login.route)
                            }
                    )
                    Text(
                            text = if (isLoggedIn) "欢迎回来" else "登录后同步健康数据",
                            fontSize = 13.sp,
                            color = Color(0xFF93A0AF)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(18.dp))
        Text("我的数据", fontWeight = FontWeight.SemiBold, fontSize = 16.sp, color = Color(0xFF273140))

        Spacer(modifier = Modifier.height(10.dp))
        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            DataStatCard(
                "健康信息",
                weight+ "kg",
                Icons.Default.Scale,
                Color(0xFF5AD9A2),
                  onClick = { navController.navigate(Screen.HealthInfo.route) }
            )
            DataStatCard(
                "运动时长/分钟",
                exerciseRecordCount.toString(),
                Icons.Default.RunCircle,
                Color(0xFF76A9FF),
                onClick = { navController.navigate(Screen.ExerciseHistory.route) }
            )
            DataStatCard(
                "用餐记录",
                dietRecordCount.toString(),
                Icons.Default.LocalFireDepartment,
                Color(0xFFFF9866),
                onClick = { navController.navigate(Screen.AllDietRecords.route) }
            )
            DataStatCard(
                "运动计划",
                plans,
                Icons.Default.Today,
                Color(0xFF9AAAF6),
                onClick = { navController.navigate(Screen.TripList.route) }
            )
        }

        Spacer(modifier = Modifier.height(14.dp))
        MenuGroup(
                items = listOf(
                        MenuItem("健康周报", Icons.Default.Description),
                        MenuItem("热量统计", Icons.Default.LocalFireDepartment),
                        MenuItem("离线包", Icons.Default.Devices),

            ),
            onItemClick = { item ->
                when (item.title) {
                "健康周报" ->navController.navigate(Screen.GoalProgress.route)
                "热量统计"-> navController.navigate(Screen.Stats.route)
                "离线包" -> navController.navigate(Screen.OfflinePackage.createRoute())
                // "亲友" -> navController.navigate(Screen.TripList.route)
                // "我的收藏" -> navController.navigate(Screen.Recommendation.route)
                }
            }
        )

        Spacer(modifier = Modifier.height(10.dp))
        MenuGroup(
                items = listOf(
                        MenuItem("我的收藏", Icons.Default.Grade),
                        MenuItem("AI调用记录", Icons.Default.Score)
            ),
            onItemClick = { item ->
                when (item.title) {
                // "个性装扮" -> navController.navigate(Screen.GoalProgress.route)
                // "勋章" -> navController.navigate(Screen.GoalProgress.route)
                "我的收藏" -> navController.navigate(Screen.Favorites.route)
                "AI调用记录" -> navController.navigate(Screen.AiCallLog.route)
                }
            }
        )

        Spacer(modifier = Modifier.height(16.dp))

        if (isLoggedIn) {
            Button(
                    onClick = {
                        UserSession.logout()
                        navController.navigate(Screen.Login.route) {
                            popUpTo(Screen.Profile.route) { inclusive = true }
                        }
                    },
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDFE6ED))
            ) {
                Text("退出登录", color = Color(0xFF3A4755))
            }
        }

        Spacer(modifier = Modifier.height(96.dp))
    }
}

private data class MenuItem(val title: String, val icon: ImageVector)

@Composable
private fun DataStatCard(
        title: String,
        value: String,
        icon: ImageVector,
        iconColor: Color,
        onClick: () -> Unit
) {
    Surface(
            shape = RoundedCornerShape(14.dp),
            color = Color.White,
            modifier = Modifier.width(122.dp).clickable(onClick = onClick)
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Surface(shape = RoundedCornerShape(8.dp), color = iconColor.copy(alpha = 0.18f), modifier = Modifier.size(24.dp)) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(icon, contentDescription = null, tint = iconColor, modifier = Modifier.size(15.dp))
                }
            }
            Text(value, fontSize = 30.sp, fontWeight = FontWeight.Bold, color = Color(0xFF273140))
            Text(title, fontSize = 11.sp, color = Color(0xFF8D9AA8), lineHeight = 14.sp)
        }
    }
}

@Composable
private fun MenuGroup(items: List<MenuItem>, onItemClick: (MenuItem) -> Unit) {
    Surface(shape = RoundedCornerShape(16.dp), color = Color.White, modifier = Modifier.fillMaxWidth()) {
        Column {
            items.forEachIndexed { index, item ->
                Row(
                        modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onItemClick(item) }
                                .padding(horizontal = 14.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(item.icon, contentDescription = null, tint = Color(0xFF7C8794), modifier = Modifier.size(20.dp))
                        Text(item.title, color = Color(0xFF2A3442), fontSize = 16.sp)
                    }
                    Icon(Icons.Default.ChevronRight, contentDescription = null, tint = Color(0xFFB0BBC8))
                }
                if (index != items.lastIndex) {
                    Box(
                            modifier = Modifier.fillMaxWidth().height(1.dp).padding(horizontal = 14.dp)
                                    .background(Color(0xFFF2F5F7))
                    )
                }
            }
        }
    }
}
