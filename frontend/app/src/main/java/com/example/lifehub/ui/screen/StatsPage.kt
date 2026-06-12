package com.example.lifehub.ui.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Today
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import com.example.lifehub.data.StatsViewMode
import com.example.lifehub.data.UserSession
import com.example.lifehub.ui.components.CalorieChart
import com.example.lifehub.ui.components.ExerciseFrequencyChart
import com.example.lifehub.ui.components.NutrientRadarChart
import com.example.lifehub.ui.theme.ForestGreen
import com.example.lifehub.viewmodel.DailyStatsUiState
import com.example.lifehub.viewmodel.ExerciseFrequencyUiState
import com.example.lifehub.viewmodel.NutrientStatsUiState
import com.example.lifehub.viewmodel.StatsViewModel
import com.example.lifehub.viewmodel.WeeklyStatsUiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatsPage(
    navController: NavController,
    statsViewModel: StatsViewModel = viewModel()
) {
    val viewMode by statsViewModel.viewMode.collectAsState()
    val selectedDate by statsViewModel.selectedDate.collectAsState()
    val dailyStatsState by statsViewModel.dailyStatsState.collectAsState()
    val weeklyStatsState by statsViewModel.weeklyStatsState.collectAsState()
    val chartDataPoints by statsViewModel.chartDataPoints.collectAsState()
    val nutrientStatsState by statsViewModel.nutrientStatsState.collectAsState()
    val exerciseFrequencyState by statsViewModel.exerciseFrequencyState.collectAsState()
    val frequencyPeriod by statsViewModel.frequencyPeriod.collectAsState()

    val userId = UserSession.getUserId() ?: 1

    LaunchedEffect(viewMode, selectedDate) {
        statsViewModel.refresh(userId)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color(0xFFF2FBF7), Color(0xFFF8FCFA), Color.White)
                )
            )
    ) {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                TopAppBar(
                    title = {
                        Column {
                            Text("热量分析", fontWeight = FontWeight.Bold, color = Color(0xFF204833))
                            Text("饮食与运动收支", fontSize = 12.sp, color = Color(0xFF6D8C7D))
                        }
                    },
                    navigationIcon = {
                        IconButton(onClick = { navController.popBackStack() }) {
                            Icon(Icons.Default.ArrowBack, contentDescription = "返回", tint = Color(0xFF204833))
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
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp)
            ) {
                StatsModeSwitch(
                    currentMode = viewMode,
                    onModeChange = { statsViewModel.setViewMode(it) }
                )

                StatsDateNav(
                    dateText = statsViewModel.getDateDisplayText(),
                    canGoNext = statsViewModel.canGoNext(),
                    onPrevious = { statsViewModel.goToPrevious() },
                    onNext = { statsViewModel.goToNext() },
                    onToday = { statsViewModel.goToToday() }
                )

                Spacer(modifier = Modifier.height(14.dp))

                when (viewMode) {
                    StatsViewMode.DAILY -> DailySection(
                        dailyState = dailyStatsState,
                        nutrientState = nutrientStatsState,
                        chartDataPoints = chartDataPoints,
                        onRetryDaily = { statsViewModel.getDailyCalorieStats(userId) },
                        onRetryNutrient = { statsViewModel.getDailyNutrientStats(userId) }
                    )
                    StatsViewMode.WEEKLY -> WeeklySection(
                        weeklyState = weeklyStatsState,
                        chartDataPoints = chartDataPoints,
                        onRetryWeekly = { statsViewModel.getWeeklyCalorieStats(userId) }
                    )
                }

                ExerciseFrequencyBlock(
                    state = exerciseFrequencyState,
                    currentPeriod = frequencyPeriod,
                    onPeriodChange = { period ->
                        statsViewModel.setFrequencyPeriod(period)
                        statsViewModel.getExerciseFrequency(userId, period)
                    },
                    onRetry = { statsViewModel.getExerciseFrequency(userId) }
                )

                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }
}

@Composable
private fun StatsModeSwitch(
    currentMode: StatsViewMode,
    onModeChange: (StatsViewMode) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Center
    ) {
        FilterChip(
            selected = currentMode == StatsViewMode.DAILY,
            onClick = { onModeChange(StatsViewMode.DAILY) },
            label = { Text("日分析") },
            modifier = Modifier.padding(end = 8.dp)
        )
        FilterChip(
            selected = currentMode == StatsViewMode.WEEKLY,
            onClick = { onModeChange(StatsViewMode.WEEKLY) },
            label = { Text("周分析") }
        )
    }
}

@Composable
private fun StatsDateNav(
    dateText: String,
    canGoNext: Boolean,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onToday: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 10.dp),
        shape = RoundedCornerShape(14.dp),
        color = Color.White
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onPrevious) {
                Icon(Icons.Default.ChevronLeft, contentDescription = "上一个")
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(dateText, fontWeight = FontWeight.SemiBold, color = Color(0xFF274233))
                IconButton(onClick = onToday) {
                    Icon(Icons.Default.Today, contentDescription = "回到今天", tint = ForestGreen)
                }
            }

            IconButton(onClick = onNext, enabled = canGoNext) {
                Icon(
                    Icons.Default.ChevronRight,
                    contentDescription = "下一个",
                    tint = if (canGoNext) Color(0xFF274233) else Color(0xFFB8C6BE)
                )
            }
        }
    }
}

@Composable
private fun DailySection(
    dailyState: DailyStatsUiState,
    nutrientState: NutrientStatsUiState,
    chartDataPoints: List<com.example.lifehub.data.ChartDataPoint>,
    onRetryDaily: () -> Unit,
    onRetryNutrient: () -> Unit
) {
    when (dailyState) {
        is DailyStatsUiState.Idle,
        is DailyStatsUiState.Loading -> LoadingBlock()
        is DailyStatsUiState.Error -> ErrorBlock(dailyState.message, onRetryDaily)
        is DailyStatsUiState.Success -> {
            val data = dailyState.data
            val netColor = if (data.netCalories <= 0) Color(0xFF2F9E63) else Color(0xFFE16F4E)

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                color = Color(0xFF245D41)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("今日净热量", color = Color.White.copy(alpha = 0.86f), fontSize = 12.sp)
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "${data.netCalories.toInt()} 千卡",
                        color = Color.White,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 34.sp
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "摄入 ${data.intakeCalories.toInt()} · 实际消耗 ${data.burnCalories.toInt()}",
                        color = Color.White.copy(alpha = 0.9f),
                        fontSize = 13.sp
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            KpiRow(
                leftTitle = "餐次",
                leftValue = "${data.mealCount}",
                rightTitle = "实际运动时长",
                rightValue = "${data.exerciseDuration} 分钟"
            )

            Spacer(modifier = Modifier.height(12.dp))

            Surface(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), color = Color.White) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text("餐次热量分布", fontWeight = FontWeight.SemiBold, color = Color(0xFF2A3B30))
                    Spacer(modifier = Modifier.height(8.dp))
                    CalorieChart(dataPoints = chartDataPoints, showBurn = false)
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Surface(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), color = Color.White) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text("营养结构", fontWeight = FontWeight.SemiBold, color = Color(0xFF2A3B30))
                    Spacer(modifier = Modifier.height(8.dp))
                    NutrientBlock(nutrientState, onRetryNutrient)
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = if (data.netCalories <= 0) "你今天处于健康热量赤字，继续保持。" else "今日净摄入偏高，建议增加轻运动。",
                color = netColor,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

@Composable
private fun WeeklySection(
    weeklyState: WeeklyStatsUiState,
    chartDataPoints: List<com.example.lifehub.data.ChartDataPoint>,
    onRetryWeekly: () -> Unit
) {
    when (weeklyState) {
        is WeeklyStatsUiState.Idle,
        is WeeklyStatsUiState.Loading -> LoadingBlock()
        is WeeklyStatsUiState.Error -> ErrorBlock(weeklyState.message, onRetryWeekly)
        is WeeklyStatsUiState.Success -> {
            val data = weeklyState.data

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                color = Color(0xFF1E5B71)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("近7天总览", color = Color.White.copy(alpha = 0.86f), fontSize = 12.sp)
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "${data.totalIntake.toInt()} / ${data.totalBurn.toInt()} 千卡",
                        color = Color.White,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 30.sp
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "摄入/实际消耗 · 活跃 ${data.activeDays} 天 · 运动打卡 ${data.totalExercises} 次",
                        color = Color.White.copy(alpha = 0.9f),
                        fontSize = 13.sp
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            KpiRow(
                leftTitle = "日均摄入",
                leftValue = "${data.avgIntake.toInt()} 千卡",
                rightTitle = "日均实际消耗",
                rightValue = "${data.avgBurn.toInt()} 千卡"
            )

            Spacer(modifier = Modifier.height(12.dp))

            Surface(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), color = Color.White) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text("每日收支对比", fontWeight = FontWeight.SemiBold, color = Color(0xFF2A3B30))
                    Spacer(modifier = Modifier.height(8.dp))
                    CalorieChart(dataPoints = chartDataPoints, showBurn = true)
                }
            }
        }
    }
}

@Composable
private fun KpiRow(
    leftTitle: String,
    leftValue: String,
    rightTitle: String,
    rightValue: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Surface(
            modifier = Modifier.weight(1f),
            shape = RoundedCornerShape(14.dp),
            color = Color.White
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                Text(leftTitle, color = Color(0xFF6A7E72), fontSize = 12.sp)
                Spacer(modifier = Modifier.height(4.dp))
                Text(leftValue, color = Color(0xFF1F3328), fontWeight = FontWeight.Bold)
            }
        }
        Surface(
            modifier = Modifier.weight(1f),
            shape = RoundedCornerShape(14.dp),
            color = Color.White
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                Text(rightTitle, color = Color(0xFF6A7E72), fontSize = 12.sp)
                Spacer(modifier = Modifier.height(4.dp))
                Text(rightValue, color = Color(0xFF1F3328), fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun NutrientBlock(
    nutrientState: NutrientStatsUiState,
    onRetry: () -> Unit
) {
    when (nutrientState) {
        is NutrientStatsUiState.Idle,
        is NutrientStatsUiState.Loading -> {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(180.dp),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = ForestGreen)
            }
        }
        is NutrientStatsUiState.Error -> {
            ErrorBlock(nutrientState.message, onRetry)
        }
        is NutrientStatsUiState.Success -> {
            NutrientRadarChart(
                stats = nutrientState.data,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun ExerciseFrequencyBlock(
    state: ExerciseFrequencyUiState,
    currentPeriod: String,
    onPeriodChange: (String) -> Unit,
    onRetry: () -> Unit
) {
    Spacer(modifier = Modifier.height(14.dp))

    Surface(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), color = Color.White) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("运动频率", fontWeight = FontWeight.SemiBold, color = Color(0xFF2A3B30))
                Row {
                    FilterChip(
                        selected = currentPeriod == "week",
                        onClick = { onPeriodChange("week") },
                        label = { Text("周") },
                        modifier = Modifier.padding(end = 4.dp)
                    )
                    FilterChip(
                        selected = currentPeriod == "month",
                        onClick = { onPeriodChange("month") },
                        label = { Text("月") }
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            when (state) {
                is ExerciseFrequencyUiState.Idle,
                is ExerciseFrequencyUiState.Loading -> LoadingBlock()
                is ExerciseFrequencyUiState.Error -> ErrorBlock(state.message, onRetry)
                is ExerciseFrequencyUiState.Success -> ExerciseFrequencyChart(data = state.data)
            }
        }
    }
}

@Composable
private fun LoadingBlock() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(220.dp),
        contentAlignment = Alignment.Center
    ) {
        CircularProgressIndicator(color = ForestGreen)
    }
}

@Composable
private fun ErrorBlock(
    message: String,
    onRetry: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.error,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(10.dp))
        Button(
            onClick = onRetry,
            colors = ButtonDefaults.buttonColors(containerColor = ForestGreen)
        ) {
            Text("重试")
        }
    }
}
