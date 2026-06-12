package com.example.lifehub.ui.screen

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import androidx.compose.ui.platform.LocalContext
import com.example.lifehub.data.UserSession
import com.example.lifehub.data.WeatherData
import com.example.lifehub.network.RetrofitClient
import com.example.lifehub.navigation.Screen
import com.example.lifehub.ui.components.AMapComposeView
import com.example.lifehub.ui.components.MapRenderDebug
import com.example.lifehub.ui.components.PlanBSection
import com.example.lifehub.ui.components.RouteOverlay
import com.example.lifehub.ui.components.routesToAllWaypointMarkers
import com.example.lifehub.ui.components.routesToPolylines
import com.example.lifehub.ui.components.routesToWaypointMarkers
import com.example.lifehub.ui.components.POISection
import com.example.lifehub.ui.components.generateExercisePOIs
import com.example.lifehub.ui.components.poisToMarkers
import com.example.lifehub.ui.theme.*
import com.example.lifehub.viewmodel.PlanBState
import com.example.lifehub.viewmodel.RoutesState
import com.example.lifehub.viewmodel.TripViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 运动计划详情页 - MVP版本 展示完整的运动计划时间表 */
@Composable
fun TripDetailPage(
        tripId: String,
        navController: NavController,
        tripViewModel: TripViewModel = viewModel()
) {
        val context = LocalContext.current
        UserSession.init(context)
        val userId = UserSession.getUserId()
        val snackbarHostState = remember { SnackbarHostState() }
        val coroutineScope = rememberCoroutineScope()
        var showDeleteDialog by remember { mutableStateOf(false) }

        // 从ViewModel获取行程数据
        LaunchedEffect(tripId) { tripId.toIntOrNull()?.let { tripViewModel.getTripDetail(it) } }

        val tripDetailState by tripViewModel.tripDetailState.collectAsState()
        var weatherData by remember { mutableStateOf<WeatherData?>(null) }

        // Phase 24: 收集路径状态
        val routesState by tripViewModel.routesState.collectAsState()
        val selectedRouteIndex by tripViewModel.selectedRouteIndex.collectAsState()

        // Phase 33: Plan B 状态
        val planBState by tripViewModel.planBState.collectAsState()

        // Phase 24: 是否显示地图
        var showMapView by remember { mutableStateOf(false) }

        when (val state = tripDetailState) {
                is com.example.lifehub.viewmodel.TripDetailState.Loading -> {
                        Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center
                        ) { CircularProgressIndicator(color = ForestGreen) }
                }
                is com.example.lifehub.viewmodel.TripDetailState.Success -> {
                        val tripPlan = state.tripPlan
                        // 拉取天气数据（按计划ID）
                        LaunchedEffect(tripId) {
                                val id = tripId.toIntOrNull()
                                if (id != null) {
                                        try {
                                                val resp =
                                                        withContext(Dispatchers.IO) {
                                                                RetrofitClient.apiService
                                                                        .getWeatherByPlan(id)
                                                        }
                                                weatherData = resp.data
                                        } catch (_: Exception) {
                                                // 保持静默失败，UI使用默认占位
                                        }
                                }
                        }
                        // Phase 33: 自动拉取Plan B（天气动态调整）
                        LaunchedEffect(tripId) {
                                val id = tripId.toIntOrNull()
                                if (id != null) {
                                        tripViewModel.fetchPlanB(id)
                                }
                        }
                        // 将行程数据转换为UI需要的格式
                        val days =
                                groupItemsByDay(
                                        tripPlan.items,
                                        tripPlan.startDate,
                                        tripPlan.endDate
                                )

                        Box(
                                modifier =
                                        Modifier.fillMaxSize()
                                                .background(
                                                        brush =
                                                                Brush.verticalGradient(
                                                                        colors =
                                                                                listOf(
                                                                                        Color.White,
                                                                                        BackgroundGradientStart,
                                                                                        BackgroundBeige
                                                                                )
                                                                )
                                                )
                        ) {
                                Column(modifier = Modifier.fillMaxSize()) {
                                        // 顶部工具栏
                                        SnackbarHost(
                                                hostState = snackbarHostState,
                                                modifier = Modifier.padding(top = 8.dp)
                                        )
                                        TripDetailHeader(
                                                title = tripPlan.title,
                                                onBackClick = {
                                                        coroutineScope.launch {
                                                                showMapView = false
                                                                delay(120)
                                                                navController.popBackStack()
                                                        }
                                                },
                                                onDownloadClick = {
                                                        // Phase 47: 导航到离线包管理页面
                                                        navController.navigate(
                                                                Screen.OfflinePackage.createRoute(
                                                                        planId = tripId.toIntOrNull()
                                                                )
                                                        )
                                                },
                                                onEditClick = {
                                                        coroutineScope.launch {
                                                                snackbarHostState.showSnackbar("计划编辑功能开发中，敬请期待")
                                                        }
                                                },
                                                onDeleteClick = {
                                                        if (userId == null) {
                                                                coroutineScope.launch {
                                                                        snackbarHostState.showSnackbar("请先登录")
                                                                }
                                                        } else {
                                                                showDeleteDialog = true
                                                        }
                                                }
                                        )

                                        LazyColumn(
                                                modifier = Modifier.fillMaxSize(),
                                                contentPadding = PaddingValues(24.dp),
                                                verticalArrangement = Arrangement.spacedBy(24.dp)
                                        ) {
                                                // AI生成解释说明区域
                                                if (!tripPlan.aiExplanation.isNullOrBlank() ||
                                                                !tripPlan.aiAdviceBullets.isNullOrEmpty()
                                                ) {
                                                        item {
                                                                AiExplanationCard(
                                                                        explanation =
                                                                                tripPlan.aiExplanation
                                                                                        ?: "",
                                                                        bullets =
                                                                                tripPlan.aiAdviceBullets
                                                                                        ?: emptyList()
                                                                )
                                                        }
                                                }

                                                // 天气卡片（暂时使用模拟数据，后续可以集成天气API）
                                                item {
                                                        val temperatureText =
                                                                weatherData?.temperature?.let {
                                                                        String.format("%.1f", it)
                                                                } ?: "--"
                                                        val weatherText =
                                                                weatherData?.weather
                                                                        ?: weatherLabelFromCode(
                                                                                weatherData
                                                                                        ?.weathercode
                                                                        )
                                                        val humidityText =
                                                                weatherData?.humidity?.let {
                                                                        "${it.toInt()}%"
                                                                } ?: "--"
                                                        WeatherCard(
                                                                temperature =
                                                                        temperatureText,
                                                                weather = weatherText,
                                                                humidity =
                                                                        humidityText,
                                                                wind =
                                                                        windLabel(
                                                                                weatherData
                                                                                        ?.windspeed,
                                                                                weatherData
                                                                                        ?.winddirection
                                                                        ),
                                                                destination = tripPlan.destination
                                                                                ?: "运动区域"
                                                        )
                                                }

                                                // Phase 33: 天气预警与Plan B展示区域
                                                item {
                                                        val pid = tripId.toIntOrNull()
                                                        PlanBSection(
                                                                planBState = planBState,
                                                                onRetry = {
                                                                        pid?.let {
                                                                                tripViewModel.fetchPlanB(
                                                                                        it
                                                                                )
                                                                        }
                                                                },
                                                                planId = pid,
                                                                onForcePlanB =
                                                                        pid?.let { id ->
                                                                                {
                                                                                        tripViewModel
                                                                                                .fetchPlanB(
                                                                                                        id,
                                                                                                        force =
                                                                                                                true
                                                                                                )
                                                                                }
                                                                        }
                                                        )
                                                }

                                                // Phase 24: 地图和路线展示区域

                                                // Phase 58: 运动POI展示
//                                                item {
//                                                        val poiLat = weatherData?.latitude ?: 39.9042
//                                                        val poiLng = weatherData?.longitude ?: 116.4074
//                                                        val exercisePOIs = remember(poiLat, poiLng) {
//                                                                generateExercisePOIs(poiLat, poiLng)
//                                                        }
//                                                        POISection(pois = exercisePOIs)
//                                                }

                                                items(days) { dayData ->
                                                DaySection(dayData = dayData)
                                            }

                                                item {
                                                RouteMapSection(
                                                    showMapView = showMapView,
                                                    onToggleMap = { showMapView = !showMapView },
                                                    routesState = routesState,
                                                    selectedRouteIndex = selectedRouteIndex,
                                                    onRouteSelected = { tripViewModel.selectRoute(it) },
                                                    onGenerateRoutes = { forceRegenerate ->
                                                        val planId = tripId.toIntOrNull()
                                                        // 无planId时给后端兜底坐标；有planId时也一并传入供服务端回退使用
                                                        val fallbackLat = weatherData?.latitude ?: 39.9042
                                                        val fallbackLng = weatherData?.longitude ?: 116.4074
                                                        val explicitCalories =
                                                            tripPlan.items.sumOf { it.cost ?: 0.0 }.takeIf { it > 0.0 }
                                                        val explicitMaxMinutes =
                                                            tripPlan.items.sumOf { it.duration ?: 0 }.takeIf { it > 0 } ?: 60
                                                        val preferredExerciseType = inferPreferredExerciseType(tripPlan.items)
                                                        showMapView=true
                                                        tripViewModel.generateRoutes(
                                                            planId = planId,
                                                            forceRegenerate = forceRegenerate,
                                                            startLat = fallbackLat,
                                                            startLng = fallbackLng,
                                                            targetCalories = explicitCalories,
                                                            maxTimeMinutes = explicitMaxMinutes,
                                                            exerciseType = preferredExerciseType,
                                                            weightKg = null
                                                        )
                                                    }
                                                )
                                            }

                                                // Phase 27: 开始运动按钮
                                                item {
                                                        StartExerciseButton(
                                                                tripId = tripId,
                                                                onStartExercise = {
                                                                        navController.navigate(
                                                                                Screen.ExerciseTracking.createRoute(
                                                                                        planId = tripId.toIntOrNull(),
                                                                                        exerciseType = "walking"
                                                                                )
                                                                        )
                                                                }
                                                        )
                                                }

                                                // 行程时间轴
                                        }
                                }

                                if (showDeleteDialog) {
                                        AlertDialog(
                                                onDismissRequest = { showDeleteDialog = false },
                                                title = { Text("删除运动计划") },
                                                text = { Text("确认删除该计划吗？删除后无法恢复。") },
                                                confirmButton = {
                                                        TextButton(
                                                                onClick = {
                                                                        val uid = userId
                                                                        val pid = tripId.toIntOrNull()
                                                                        if (uid == null || pid == null) {
                                                                                showDeleteDialog = false
                                                                                return@TextButton
                                                                        }
                                                                        coroutineScope.launch {
                                                                                runCatching {
                                                                                        withContext(Dispatchers.IO) {
                                                                                                RetrofitClient.apiService.deleteTripPlan(pid, uid)
                                                                                        }
                                                                                }.onSuccess { resp ->
                                                                                        if (resp.code == 200) {
                                                                                                snackbarHostState.showSnackbar("计划已删除")
                                                                                                navController.popBackStack()
                                                                                        } else {
                                                                                                snackbarHostState.showSnackbar(resp.message ?: "删除失败")
                                                                                        }
                                                                                }.onFailure {
                                                                                        snackbarHostState.showSnackbar(it.message ?: "删除失败")
                                                                                }
                                                                        }
                                                                        showDeleteDialog = false
                                                                }
                                                        ) {
                                                                Text("删除", color = MaterialTheme.colorScheme.error)
                                                        }
                                                },
                                                dismissButton = {
                                                        TextButton(onClick = { showDeleteDialog = false }) {
                                                                Text("取消")
                                                        }
                                                }
                                        )
                                }
                        }
                }
                is com.example.lifehub.viewmodel.TripDetailState.Error -> {
                        Column(
                                modifier = Modifier.fillMaxSize().padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                        ) {
                                Text(
                                        text = state.message,
                                        color = MaterialTheme.colorScheme.error,
                                        fontSize = 14.sp
                                )
                                Spacer(modifier = Modifier.height(16.dp))
                                Button(onClick = { navController.popBackStack() }) { Text("返回") }
                        }
                }
                else -> {
                        Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center
                        ) { CircularProgressIndicator(color = ForestGreen) }
                }
        }
}

/** 将行程节点按天分组 */
fun groupItemsByDay(
        items: List<com.example.lifehub.data.TripItem>,
        startDate: String,
        endDate: String
): List<DayData> {
        val grouped = items.groupBy { it.dayIndex }
        val days = mutableListOf<DayData>()

        try {
                val start = java.time.LocalDate.parse(startDate)
                var currentDate = start

                grouped.keys.sorted().forEach { dayIndex ->
                        val dayItems = grouped[dayIndex] ?: emptyList()
                        val formattedDate = formatDate(currentDate)

                        days.add(
                                DayData(
                                        dayIndex = dayIndex,
                                        date = formattedDate,
                                        items =
                                                dayItems.map { item ->
                                                        TripItemData(
                                                                placeName = item.placeName,
                                                                placeType = item.placeType
                                                                                ?: "walking",
                                                                typeLabel =
                                                                        getTypeLabel(
                                                                                item.placeType
                                                                        ),
                                                                color =
                                                                        getTypeColor(
                                                                                item.placeType
                                                                        ),
                                                                icon = getTypeIcon(item.placeType),
                                                                time = item.startTime,
                                                                cost =
                                                                        item.cost?.let {
                                                                                // cost字段存储的是卡路里，显示为卡路里消耗
                                                                                "${it.toInt()}卡"
                                                                        },
                                                                duration =
                                                                        item.duration?.let {
                                                                                "${it}分钟"
                                                                        },
                                                                notes = item.notes,
                                                                navigationUri =
                                                                        item.place?.navigationUri,
                                                                markerUri = item.place?.markerUri
                                                        )
                                                }
                                )
                        )

                        currentDate = currentDate.plusDays(1)
                }
        } catch (e: Exception) {
                // 如果日期解析失败，使用默认格式
                grouped.keys.sorted().forEach { dayIndex ->
                        val dayItems = grouped[dayIndex] ?: emptyList()
                        days.add(
                                DayData(
                                        dayIndex = dayIndex,
                                        date = "第${dayIndex}天",
                                        items =
                                                dayItems.map { item ->
                                                        TripItemData(
                                                                placeName = item.placeName,
                                                                placeType = item.placeType
                                                                                ?: "walking",
                                                                typeLabel =
                                                                        getTypeLabel(
                                                                                item.placeType
                                                                        ),
                                                                color =
                                                                        getTypeColor(
                                                                                item.placeType
                                                                        ),
                                                                icon = getTypeIcon(item.placeType),
                                                                time = item.startTime,
                                                                cost =
                                                                        item.cost?.let {
                                                                                // cost字段存储的是卡路里，显示为卡路里消耗
                                                                                "${it.toInt()}卡"
                                                                        },
                                                                duration =
                                                                        item.duration?.let {
                                                                                "${it}分钟"
                                                                        },
                                                                notes = item.notes,
                                                                navigationUri =
                                                                        item.place?.navigationUri,
                                                                markerUri = item.place?.markerUri
                                                        )
                                                }
                                )
                        )
                }
        }

        return days
}

/** 格式化日期 */
fun formatDate(date: java.time.LocalDate): String {
        return "${date.monthValue}月${date.dayOfMonth}日"
}

/** 获取类型标签 */
fun getTypeLabel(placeType: String?): String {
        return when (placeType) {
                // 运动类型
                "walking" -> "散步"
                "running" -> "跑步"
                "cycling" -> "骑行"
                "park" -> "公园"
                "gym" -> "健身房"
                "indoor" -> "室内运动"
                "outdoor" -> "户外运动"
                // 兼容旧数据
                "attraction" -> "景点"
                "dining" -> "餐饮"
                "transport" -> "交通"
                "accommodation" -> "住宿"
                else -> "其他"
        }
}

/** 获取类型颜色 */
fun getTypeColor(placeType: String?): Color {
        return when (placeType) {
                // 运动类型
                "walking" -> Color(0xFF10B981) // 绿色
                "running" -> Color(0xFF3B82F6) // 蓝色
                "cycling" -> Color(0xFFF59E0B) // 橙色
                "park" -> ForestGreen
                "gym" -> Color(0xFF8B5CF6) // 紫色
                "indoor" -> Color(0xFF6366F1) // 靛蓝色
                "outdoor" -> Color(0xFF10B981) // 绿色
                // 兼容旧数据
                "attraction" -> ForestGreen
                "dining" -> VitalOrange
                "transport" -> Color(0xFF3B82F6)
                "accommodation" -> Color(0xFF8B5CF6)
                else -> Color(0xFF6B7280)
        }
}

/** 获取类型图标 */
fun getTypeIcon(placeType: String?): ImageVector {
        return when (placeType) {
                // 运动类型
                "walking" -> Icons.Default.DirectionsWalk // 散步图标（需要material-icons-extended）
                "running" -> Icons.Default.DirectionsRun // 跑步图标（已存在）
                "cycling" -> Icons.Default.DirectionsBike // 骑行图标（需要material-icons-extended）
                "park" -> Icons.Default.Park // 公园图标（需要material-icons-extended）
                "gym" -> Icons.Default.FitnessCenter // 健身房图标（需要material-icons-extended）
                "indoor" -> Icons.Default.Home // 室内运动
                "outdoor" -> Icons.Default.WbSunny // 户外运动
                // 兼容旧数据
                "attraction" -> Icons.Default.Place
                "dining" -> Icons.Default.Restaurant
                "transport" -> Icons.Default.DirectionsCar
                "accommodation" -> Icons.Default.Hotel
                else -> Icons.Default.LocationOn
        }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TripDetailHeader(
        title: String,
        onBackClick: () -> Unit,
        onDownloadClick: () -> Unit,
        onEditClick: () -> Unit,
        onDeleteClick: () -> Unit
) {
        TopAppBar(
                title = {
                        Text(
                                text = title,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                                color = TextPrimary
                        )
                },
                navigationIcon = {
                        IconButton(onClick = onBackClick) {
                                Box(
                                        modifier =
                                                Modifier.size(36.dp)
                                                        .clip(CircleShape)
                                                        .background(
                                                                ForestGreenLight.copy(alpha = 0.2f)
                                                        ),
                                        contentAlignment = Alignment.Center
                                ) {
                                        Icon(
                                                imageVector = Icons.Default.ArrowBack,
                                                contentDescription = "返回",
                                                tint = ForestGreenDark
                                        )
                                }
                        }
                },
                actions = {
                        IconButton(onClick = onDownloadClick) {
                                Box(
                                        modifier =
                                                Modifier.size(36.dp)
                                                        .clip(CircleShape)
                                                        .background(
                                                                SkyBlueLight.copy(alpha = 0.2f)
                                                        ),
                                        contentAlignment = Alignment.Center
                                ) {
                                        Icon(
                                                imageVector = Icons.Default.Download,
                                                contentDescription = "下载离线包",
                                                tint = SkyBlue
                                        )
                                }
                        }
                        IconButton(onClick = onEditClick) {
                                Box(
                                        modifier =
                                                Modifier.size(36.dp)
                                                        .clip(CircleShape)
                                                        .background(
                                                                VitalOrangeLight.copy(alpha = 0.2f)
                                                        ),
                                        contentAlignment = Alignment.Center
                                ) {
                                        Icon(
                                                imageVector = Icons.Default.Edit,
                                                contentDescription = "编辑",
                                                tint = VitalOrange
                                        )
                                }
                        }
                        IconButton(onClick = onDeleteClick) {
                                Box(
                                        modifier =
                                                Modifier.size(36.dp)
                                                        .clip(CircleShape)
                                                        .background(
                                                                ErrorRed.copy(alpha = 0.15f)
                                                        ),
                                        contentAlignment = Alignment.Center
                                ) {
                                        Icon(
                                                imageVector = Icons.Default.DeleteOutline,
                                                contentDescription = "删除计划",
                                                tint = ErrorRed
                                        )
                                }
                        }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
        )
}

@Composable
private fun WeatherCard(
        temperature: String,
        weather: String,
        humidity: String,
        wind: String,
        destination: String = "目的地"
) {
        Card(
                modifier =
                        Modifier.fillMaxWidth()
                                .shadow(
                                        elevation = 12.dp,
                                        shape = RoundedCornerShape(24.dp),
                                        ambientColor = SkyBlue.copy(alpha = 0.2f),
                                        spotColor = SkyBlue.copy(alpha = 0.3f)
                                ),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = Color.Transparent),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
        ) {
                Box(
                        modifier =
                                Modifier.fillMaxWidth()
                                        .background(
                                                Brush.linearGradient(
                                                        colors =
                                                                listOf(
                                                                        SkyBlue,
                                                                        SkyBlueLight,
                                                                        ForestGreenLight
                                                                )
                                                )
                                        )
                                        .padding(20.dp)
                ) {
                        Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                        ) {
                                Row(
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                ) {
                                        Icon(
                                                imageVector = Icons.Default.WbSunny,
                                                contentDescription = null,
                                                tint = Color.White,
                                                modifier = Modifier.size(40.dp)
                                        )

                                        Column {
                                                Text(
                                                        text = "$temperature°C",
                                                        fontSize = 24.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = Color.White
                                                )
                                                Text(
                                                        text = "$destination·$weather",
                                                        fontSize = 10.sp,
                                                        color = Color.White.copy(alpha = 0.8f)
                                                )
                                        }
                                }

                                Column(horizontalAlignment = Alignment.End) {
                                        Text(
                                                text = "湿度 $humidity",
                                                fontSize = 10.sp,
                                                color = Color.White.copy(alpha = 0.8f)
                                        )
                                        Text(
                                                text = wind,
                                                fontSize = 10.sp,
                                                color = Color.White.copy(alpha = 0.8f)
                                        )
                                }
                        }
                }
        }
}

private fun weatherLabelFromCode(code: Int?): String {
        return when (code) {
                0 -> "晴"
                1, 2 -> "多云"
                3 -> "阴"
                45, 48 -> "雾/霾"
                51, 53, 55 -> "细雨"
                61, 63, 65 -> "小/中/大雨"
                66, 67 -> "冻雨"
                71, 73, 75 -> "小/中/大雪"
                77 -> "雪粒"
                80, 81, 82 -> "阵雨"
                85, 86 -> "阵雪"
                95 -> "雷雨"
                96, 99 -> "雷雨伴冰雹"
                else -> "天气未知"
        }
}

private fun windLabel(speed: Double?, direction: String?): String {
        val s = speed?.let { String.format("%.1f m/s", it) } ?: "--"
        val d = direction ?: "--"
        return "风速 $s 风向 $d"
}

private fun inferPreferredExerciseType(items: List<com.example.lifehub.data.TripItem>): String? {
        val normalizedTypes = items.mapNotNull { normalizeExerciseType(it.placeType) }
        if (normalizedTypes.isEmpty()) return null
        return normalizedTypes.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key
}

private fun normalizeExerciseType(placeType: String?): String? {
        return when (placeType?.lowercase()) {
                "walking", "running", "cycling", "jogging", "hiking" -> placeType.lowercase()
                "park", "outdoor", "attraction", "transport" -> "walking"
                else -> null
        }
}

@Composable
private fun DaySection(dayData: DayData) {
        Column {
                // Day 标题
                Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                        Box(
                                modifier =
                                        Modifier.width(6.dp)
                                                .height(28.dp)
                                                .clip(RoundedCornerShape(3.dp))
                                                .background(
                                                        Brush.verticalGradient(
                                                                colors =
                                                                        listOf(
                                                                                ForestGreen,
                                                                                ForestGreenDark
                                                                        )
                                                        )
                                                )
                        )

                        Text(
                                text = "Day ${dayData.dayIndex} · ${dayData.date}",
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Bold,
                                color = TextPrimary
                        )
                }

                Spacer(modifier = Modifier.height(16.dp))

                // 时间轴
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        dayData.items.forEachIndexed { index, item ->
                                TimelineItem(item = item, isLast = index == dayData.items.size - 1)
                        }
                }
        }
}

@Composable
private fun TimelineItem(item: TripItemData, isLast: Boolean) {
        val context = LocalContext.current
        Row {
                // 时间轴指示器
                Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.width(32.dp)
                ) {
                        Box(
                                modifier =
                                        Modifier.size(32.dp)
                                                .clip(CircleShape)
                                                .background(
                                                        Brush.radialGradient(
                                                                colors =
                                                                        listOf(
                                                                                Color.White,
                                                                                item.color.copy(
                                                                                        alpha = 0.1f
                                                                                )
                                                                        )
                                                        )
                                                )
                                                .border(3.dp, item.color, CircleShape),
                                contentAlignment = Alignment.Center
                        ) {
                                Icon(
                                        imageVector = item.icon,
                                        contentDescription = null,
                                        tint = item.color,
                                        modifier = Modifier.size(16.dp)
                                )
                        }

                        if (!isLast) {
                                Box(
                                        modifier =
                                                Modifier.width(3.dp)
                                                        .height(70.dp)
                                                        .background(
                                                                Brush.verticalGradient(
                                                                        colors =
                                                                                listOf(
                                                                                        item.color
                                                                                                .copy(
                                                                                                        alpha =
                                                                                                                0.3f
                                                                                                ),
                                                                                        TextTertiary
                                                                                                .copy(
                                                                                                        alpha =
                                                                                                                0.3f
                                                                                                )
                                                                                )
                                                                )
                                                        )
                                )
                        }
                }

                Spacer(modifier = Modifier.width(16.dp))

                // 内容卡片
                Card(
                        modifier =
                                Modifier.fillMaxWidth()
                                        .shadow(
                                                elevation = 8.dp,
                                                shape = RoundedCornerShape(18.dp),
                                                ambientColor = item.color.copy(alpha = 0.1f),
                                                spotColor = item.color.copy(alpha = 0.15f)
                                        ),
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
                ) {
                        Column(
                                modifier = Modifier.fillMaxWidth().padding(16.dp)
                                //                                                .border(
                                //                                                        width =
                                // 0.dp,
                                //                                                        color =
                                // item.color,
                                //                                                        shape =
                                // RoundedCornerShape(16.dp)
                                //                                                )
                                ) {
                                Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.Top
                                ) {
                                        Text(
                                                text = item.placeName,
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = TextPrimary,
                                                modifier = Modifier.weight(1f)
                                        )

                                        Surface(
                                                shape = RoundedCornerShape(10.dp),
                                                color = item.color.copy(alpha = 0.15f)
                                        ) {
                                                Text(
                                                        text = item.typeLabel,
                                                        fontSize = 11.sp,
                                                        fontWeight = FontWeight.Medium,
                                                        color = item.color,
                                                        modifier =
                                                                Modifier.padding(
                                                                        horizontal = 10.dp,
                                                                        vertical = 4.dp
                                                                )
                                                )
                                        }
                                }

                                Spacer(modifier = Modifier.height(12.dp))

                                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                        if (item.time != null) {
                                                InfoChip(
                                                        icon = Icons.Default.AccessTime,
                                                        text = item.time
                                                )
                                        }
                                        if (item.cost != null) {
                                                InfoChip(
                                                        icon = Icons.Default.LocalFireDepartment,
                                                        text = item.cost
                                                )
                                        }
                                        if (item.duration != null) {
                                                InfoChip(
                                                        icon = Icons.Default.HourglassEmpty,
                                                        text = item.duration
                                                )
                                        }
                                }

                                if (item.notes != null) {
                                        Spacer(modifier = Modifier.height(8.dp))
                                        Text(
                                                text = item.notes,
                                                fontSize = 10.sp,
                                                color = TextSecondary
                                        )
                                }

                                if (!item.navigationUri.isNullOrBlank() ||
                                                !item.markerUri.isNullOrBlank()
                                ) {
                                        Spacer(modifier = Modifier.height(10.dp))
                                        Row(
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                        ) {
                                                if (!item.navigationUri.isNullOrBlank()) {
                                                        TextButton(
                                                                onClick = {
                                                                        context.startActivity(
                                                                                Intent(
                                                                                        Intent.ACTION_VIEW,
                                                                                        Uri.parse(
                                                                                                item.navigationUri
                                                                                        )
                                                                                )
                                                                        )
                                                                },
                                                                contentPadding =
                                                                        PaddingValues(
                                                                                horizontal = 4.dp,
                                                                                vertical = 0.dp
                                                                        )
                                                        ) {
                                                                Icon(
                                                                        imageVector =
                                                                                Icons.Default
                                                                                        .DirectionsWalk,
                                                                        contentDescription = null,
                                                                        modifier = Modifier.size(16.dp),
                                                                        tint = ForestGreen
                                                                )
                                                                Spacer(modifier = Modifier.width(4.dp))
                                                                Text(
                                                                        text = "高德步行导航",
                                                                        fontSize = 11.sp,
                                                                        color = ForestGreen
                                                                )
                                                        }
                                                }
                                                if (!item.markerUri.isNullOrBlank()) {
                                                        TextButton(
                                                                onClick = {
                                                                        context.startActivity(
                                                                                Intent(
                                                                                        Intent.ACTION_VIEW,
                                                                                        Uri.parse(item.markerUri)
                                                                                )
                                                                        )
                                                                },
                                                                contentPadding =
                                                                        PaddingValues(
                                                                                horizontal = 4.dp,
                                                                                vertical = 0.dp
                                                                        )
                                                        ) {
                                                                Icon(
                                                                        imageVector = Icons.Default.Place,
                                                                        contentDescription = null,
                                                                        modifier = Modifier.size(16.dp),
                                                                        tint = SkyBlue
                                                                )
                                                                Spacer(modifier = Modifier.width(4.dp))
                                                                Text(
                                                                        text = "地图标点",
                                                                        fontSize = 11.sp,
                                                                        color = SkyBlue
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
private fun InfoChip(icon: ImageVector, text: String) {
        Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
                Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = TextSecondary,
                        modifier = Modifier.size(12.dp)
                )
                Text(text = text, fontSize = 10.sp, color = TextSecondary)
        }
}

// 数据模型
data class DayData(val dayIndex: Int, val date: String, val items: List<TripItemData>)

data class TripItemData(
        val placeName: String,
        val placeType: String,
        val typeLabel: String,
        val color: Color,
        val icon: ImageVector,
        val time: String?,
        val cost: String?,
        val duration: String?,
        val notes: String?,
        val navigationUri: String? = null,
        val markerUri: String? = null,
)

// ==================== Phase 27: 开始运动按钮 ====================

/**
 * 开始运动按钮 - Phase 27
 * 从运动计划详情页跳转到运动轨迹追踪页
 */
@Composable
private fun StartExerciseButton(
        tripId: String,
        onStartExercise: () -> Unit
) {
        Button(
                onClick = onStartExercise,
                modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                        containerColor = ForestGreen,
                        contentColor = Color.White
                )
        ) {
                Icon(
                        imageVector = Icons.Default.DirectionsRun,
                        contentDescription = null,
                        modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                        text = "开始运动",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                )
        }
}

// ==================== Phase 24: 地图和路线展示组件 ====================

/**
 * 路线地图区域 - Phase 24
 * 展示帕累托最优路线的地图和信息
 */
@Composable
private fun RouteMapSection(
        showMapView: Boolean,
        onToggleMap: () -> Unit,
        routesState: RoutesState,
        selectedRouteIndex: Int,
        onRouteSelected: (Int) -> Unit,
        onGenerateRoutes: (Boolean) -> Unit
) {
        Card(
                modifier = Modifier
                        .fillMaxWidth()
                        .shadow(
                                elevation = 8.dp,
                                shape = RoundedCornerShape(20.dp),
                                ambientColor = ForestGreen.copy(alpha = 0.1f),
                                spotColor = ForestGreen.copy(alpha = 0.15f)
                        ),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
        ) {
                Column(
                        modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                        // 标题行
                        Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                        ) {
                                Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                        Icon(
                                                imageVector = Icons.Default.Map,
                                                contentDescription = null,
                                                tint = ForestGreen,
                                                modifier = Modifier.size(24.dp)
                                        )
                                        Text(
                                                text = "运动路线",
                                                fontSize = 16.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = TextPrimary
                                        )
                                }

                                Row(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                        // 生成路线按钮
                                        if (routesState !is RoutesState.Loading) {
                                                TextButton(
                                                        onClick = { onGenerateRoutes(true) },
                                                        colors = ButtonDefaults.textButtonColors(
                                                                contentColor = ForestGreen
                                                        )
                                                ) {
                                                        Icon(
                                                                imageVector = if (routesState is RoutesState.Success) {
                                                                        Icons.Default.Refresh
                                                                } else {
                                                                        Icons.Default.Route
                                                                },
                                                                contentDescription = null,
                                                                modifier = Modifier.size(16.dp)
                                                        )
                                                        Spacer(modifier = Modifier.width(4.dp))
                                                        Text(
                                                                text = if (routesState is RoutesState.Success) "重新生成" else "生成路线",
                                                                fontSize = 13.sp
                                                        )
                                                }
                                        }

                                        // 展开/收起地图按钮
                                        IconButton(
                                                onClick = onToggleMap,
                                                modifier = Modifier
                                                        .size(32.dp)
                                                        .clip(CircleShape)
                                                        .background(ForestGreenLight.copy(alpha = 0.2f))
                                        ) {
                                                Icon(
                                                        imageVector = if (showMapView)
                                                                Icons.Default.ExpandLess
                                                        else
                                                                Icons.Default.ExpandMore,
                                                        contentDescription = if (showMapView) "收起地图" else "展开地图",
                                                        tint = ForestGreen,
                                                        modifier = Modifier.size(20.dp)
                                                )
                                        }
                                }
                        }

                        // 路线状态内容
                        when (routesState) {
                                is RoutesState.Loading -> {
                                        Box(
                                                modifier = Modifier
                                                        .fillMaxWidth()
                                                        .height(100.dp),
                                                contentAlignment = Alignment.Center
                                        ) {
                                                Column(
                                                        horizontalAlignment = Alignment.CenterHorizontally,
                                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                                ) {
                                                        CircularProgressIndicator(
                                                                color = ForestGreen,
                                                                modifier = Modifier.size(32.dp)
                                                        )
                                                        Text(
                                                                text = "正在生成最优路线...",
                                                                fontSize = 13.sp,
                                                                color = TextSecondary
                                                        )
                                                }
                                        }
                                }

                                is RoutesState.Success -> {
                                        val routes = routesState.data.routes
                                        val selectedRoute = routes.getOrNull(selectedRouteIndex)
                                        val selectedOrderedWaypoints =
                                                selectedRoute?.waypoints
                                                        ?.sortedBy { it.order }
                                                        ?: emptyList()

//                                        // 数据诊断：打印原始 waypoints 数据以检查是否被正确解析
//                                        if (selectedOrderedWaypoints.isNotEmpty()) {
//                                                android.util.Log.d("RouteDebug", "原始waypoints数据检查: 总数=${selectedOrderedWaypoints.size}")
//                                                selectedOrderedWaypoints.take(3).forEach { wp ->
//                                                        android.util.Log.d("RouteDebug",
//                                                                "order=${wp.order}, type=${wp.type}, lat=${String.format("%.10f", wp.lat)}, lng=${String.format("%.10f", wp.lng)}"
//                                                        )
//                                                }
//                                        }
//
//                                        val selectedWaypointCount = selectedRoute?.waypoints?.size ?: 0
//                                        val selectedValidWaypointCount =
//                                                selectedRoute?.waypoints?.count {
//                                                        it.lat in -90.0..90.0 && it.lng in -180.0..180.0 &&
//                                                                !it.lat.isNaN() && !it.lng.isNaN() &&
//                                                                !it.lat.isInfinite() && !it.lng.isInfinite()
//                                                } ?: 0
//                                        val selectedPolylineCount =
//                                                routesToPolylines(routes, selectedRouteIndex)
//                                                        .firstOrNull()
//                                                        ?.points
//                                                        ?.size ?: 0
//                                        var mapDebugInfo by remember { mutableStateOf<MapRenderDebug?>(null) }
//                                        Text(
//                                                text = if (routesState.data.cacheHit) "已命中缓存路线" else "已生成最新路线",
//                                                fontSize = 12.sp,
//                                                color = TextSecondary
//                                        )
//                                        Text(
//                                                text = "调试: 路线${selectedRouteIndex + 1} 原始点${selectedWaypointCount} 有效点${selectedValidWaypointCount} 渲染点${selectedPolylineCount}",
//                                                fontSize = 11.sp,
//                                                color = TextTertiary
//                                        )
//                                        val routeFirstWp = selectedRoute?.waypoints?.firstOrNull()
//                                        val routeLastWp = selectedRoute?.waypoints?.lastOrNull()
//                                        val firstWpStr = if (routeFirstWp != null) {
//                                                "${String.format("%.6f", routeFirstWp.lat)},${String.format("%.6f", routeFirstWp.lng)}"
//                                        } else "-"
//                                        val lastWpStr = if (routeLastWp != null) {
//                                                "${String.format("%.6f", routeLastWp.lat)},${String.format("%.6f", routeLastWp.lng)}"
//                                        } else "-"
//                                        Text(
//                                                text = "后端点: 首${firstWpStr} 末${lastWpStr}",
//                                                fontSize = 11.sp,
//                                                color = TextTertiary
//                                        )
//                                        if (selectedOrderedWaypoints.isNotEmpty()) {
//                                                Spacer(modifier = Modifier.height(6.dp))
//                                                Text(
//                                                        text = "坐标清单（按导航顺序）:",
//                                                        fontSize = 12.sp,
//                                                        color = TextSecondary,
//                                                        fontWeight = FontWeight.Medium
//                                                )
//                                                selectedOrderedWaypoints.forEachIndexed { index, wp ->
//                                                        val lat = String.format("%.6f", wp.lat)
//                                                        val lng = String.format("%.6f", wp.lng)
//                                                        Text(
//                                                                text = "${index + 1}. order=${wp.order} ${wp.type} ($lat, $lng)",
//                                                                fontSize = 11.sp,
//                                                                color = TextTertiary
//                                                        )
//                                                }
//                                        }
//                                        mapDebugInfo?.let { info ->
//                                                val first = info.firstPoint
//                                                val last = info.lastPoint
//                                                val firstStr = if (first != null) "${String.format("%.6f", first.latitude)},${String.format("%.6f", first.longitude)}" else "-"
//                                                val lastStr = if (last != null) "${String.format("%.6f", last.latitude)},${String.format("%.6f", last.longitude)}" else "-"
//                                                Text(
//                                                        text = "地图: 首${firstStr} 末${lastStr}",
//                                                        fontSize = 11.sp,
//                                                        color = TextTertiary
//                                                )
//                                                Text(
//                                                        text = "地图: 后端点${info.backendRawPoints} 有效点${info.backendValidPoints} addPolyline=${info.backendDrawnPolylines} 兜底点${info.fallbackPoints} 使用兜底=${info.usingFallback}",
//                                                        fontSize = 11.sp,
//                                                        color = TextTertiary
//                                                )
//                                                val bboxStr = if (
//                                                        info.minLatitude != null &&
//                                                        info.maxLatitude != null &&
//                                                        info.minLongitude != null &&
//                                                        info.maxLongitude != null
//                                                ) {
//                                                        "bbox(${String.format("%.6f", info.minLatitude)}~${String.format("%.6f", info.maxLatitude)}, ${String.format("%.6f", info.minLongitude)}~${String.format("%.6f", info.maxLongitude)})"
//                                                } else {
//                                                        "bbox(-)"
//                                                }
//                                                Text(
//                                                        text = "地图: ${bboxStr} 跨度=${String.format("%.1f", info.spreadMeters)}m",
//                                                        fontSize = 11.sp,
//                                                        color = TextTertiary
//                                                )
//                                        }

                                        // 地图视图（可展开/收起）
                                        // 收起时仅隐藏，不销毁MapView，避免部分设备在销毁阶段闪退。
                                        if (routes.isNotEmpty()) {
                                                Box(
                                                        modifier = Modifier
                                                                .fillMaxWidth()
                                                                .height(if (showMapView) 200.dp else 1.dp)
                                                                .alpha(if (showMapView) 1f else 0f)
                                                                .clip(RoundedCornerShape(12.dp))
                                                ) {
                                                        // 获取起点坐标
                                                        val startPoint = routesState.data.startPoint
                                                        val polylines = routesToPolylines(routes, selectedRouteIndex)
                                                        val startEndMarkers = routesToWaypointMarkers(
                                                                routes = routes,
                                                                selectedIndex = selectedRouteIndex,
                                                                fallbackStartPoint = startPoint
                                                        )
                                                        val allWaypointMarkers = routesToAllWaypointMarkers(
                                                                routes = routes,
                                                                selectedIndex = selectedRouteIndex
                                                        )
                                                        val routeMarkers = if (allWaypointMarkers.isNotEmpty()) {
                                                                allWaypointMarkers
                                                        } else {
                                                                startEndMarkers
                                                        }

                                                        AMapComposeView(
                                                                modifier = Modifier.fillMaxSize(),
                                                                initialLatitude = startPoint.lat,
                                                                initialLongitude = startPoint.lng,
                                                                initialZoom = 15f,
                                                                showLocation = false,
                                                                polylines = polylines,
                                                                markers = routeMarkers,
//                                                                onDebugInfo = { mapDebugInfo = it }
                                                        )
                                                }
                                        }

                                        // 路线选择和信息展示
                                        RouteOverlay(
                                                routes = routes,
                                                selectedIndex = selectedRouteIndex,
                                                onRouteSelected = onRouteSelected
                                        )
                                }

                                is RoutesState.Error -> {
                                        Row(
                                                modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(12.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                                Icon(
                                                        imageVector = Icons.Default.ErrorOutline,
                                                        contentDescription = null,
                                                        tint = MaterialTheme.colorScheme.error,
                                                        modifier = Modifier.size(20.dp)
                                                )
                                                Text(
                                                        text = routesState.message,
                                                        fontSize = 13.sp,
                                                        color = MaterialTheme.colorScheme.error
                                                )
                                        }
                                }

                                is RoutesState.Idle -> {
                                        // 空闲状态提示
                                        Row(
                                                modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(12.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                                Icon(
                                                        imageVector = Icons.Default.Info,
                                                        contentDescription = null,
                                                        tint = TextTertiary,
                                                        modifier = Modifier.size(20.dp)
                                                )
                                                Text(
                                                        text = "点击 生成路线 查看推荐的运动路径",
                                                        fontSize = 13.sp,
                                                        color = TextTertiary
                                                )
                                        }
                                }
                        }
                }
        }
}

@Composable
fun AiExplanationCard(
        explanation: String,
        bullets: List<String> = emptyList(),
) {
    Card(
            modifier = Modifier.fillMaxWidth(),
            colors =
                    CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer
                    ),
            shape = RoundedCornerShape(12.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                        imageVector = Icons.Default.Info,
                        contentDescription = "AI 规划说明",
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                        text = "AI 规划说明",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        fontWeight = FontWeight.Bold
                )
            }
            if (bullets.isNotEmpty()) {
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                        text = "执行要点",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(6.dp))
                bullets.forEachIndexed { i, line ->
                    Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.Top,
                            modifier = Modifier.padding(vertical = 3.dp)
                    ) {
                        Text(
                                text = "${i + 1}.",
                                style = MaterialTheme.typography.bodySmall,
                                color = ForestGreen,
                                fontWeight = FontWeight.Bold
                        )
                        Text(
                                text = line,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                lineHeight = 20.sp,
                                modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
            if (explanation.isNotBlank()) {
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                        text = "详细说明",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                        text = explanation,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        lineHeight = 22.sp
                )
            }
        }
    }
}
