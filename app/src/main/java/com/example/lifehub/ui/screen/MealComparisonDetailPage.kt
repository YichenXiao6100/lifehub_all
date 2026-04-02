package com.example.lifehub.ui.screen

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import com.example.lifehub.data.AfterMealData
import com.example.lifehub.data.MealComparisonHistoryItem
import com.example.lifehub.ui.components.MealComparisonResult
import com.example.lifehub.viewmodel.FoodViewModel
import com.example.lifehub.viewmodel.MealComparisonDetailState

private val ForestGreen = Color(0xFF15C8CF)
private val BackgroundBeige = Color(0xFFF7FAFC)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MealComparisonDetailPage(navController: NavController, comparisonId: Int) {
    val foodViewModel: FoodViewModel = viewModel(
        viewModelStoreOwner = LocalContext.current as ComponentActivity
    )
    val detailState by foodViewModel.mealComparisonDetailState.collectAsState()

    LaunchedEffect(comparisonId) {
        foodViewModel.getMealComparisonDetail(comparisonId)
    }

    DisposableEffect(Unit) {
        onDispose { foodViewModel.resetMealComparisonDetailState() }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        "对比详情",
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF1C1C1E)

                    )
                },
                navigationIcon = {
                    IconButton(onClick = { navController.navigateUp() }) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "返回",
                            tint = Color(0xFF1C1C1E)
                        )
                    }
                },
//                colors = TopAppBarDefaults.topAppBarColors(containerColor = ForestGreen)
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.White)

                )
        },
        containerColor = BackgroundBeige
    ) { innerPadding ->
        when (val state = detailState) {
            is MealComparisonDetailState.Loading -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(color = ForestGreen)
                        Spacer(modifier = Modifier.height(16.dp))
                        Text("加载中...", color = Color(0xFF8E8E93))
                    }
                }
            }
            is MealComparisonDetailState.Error -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            state.message,
                            color = Color(0xFF8E8E93),
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 32.dp)
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Button(
                            onClick = { foodViewModel.getMealComparisonDetail(comparisonId) },
                            colors = ButtonDefaults.buttonColors(containerColor = ForestGreen)
                        ) {
                            Text("重试", color = Color.White)
                        }
                    }
                }
            }
            is MealComparisonDetailState.Success -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp)
                ) {
                    // 时间信息
                    state.item.createdAt?.let { createdAt ->
                        Text(
                            text = "记录时间：${createdAt.replace("T", " ")}",
                            fontSize = 13.sp,
                            color = Color(0xFF8E8E93),
                            modifier = Modifier.padding(bottom = 16.dp)
                        )
                    }

                    // 复用 MealComparisonResult 组件展示详情
                    MealComparisonResult(
                        afterMealData = state.item.toAfterMealData(),
                        beforeLocalUri = null,
                        afterLocalUri = null,
                        beforeFeatures = state.item.beforeFeatures,
                        onRatioAdjusted = null,
                        onSaveRecord = { comparisonId, adjustedRatio ->
                            // POST 请求：保存调整后的比例到后端
                            foodViewModel.saveMealComparison(
                                comparisonId = comparisonId,
                                adjustedRatio = adjustedRatio
                            )
                        },
                        onNewComparison = null
                    )
                }
            }
            else -> Unit
        }
    }
}

/** 将历史记录条目转换为 AfterMealData 供组件复用 */
private fun MealComparisonHistoryItem.toAfterMealData() = AfterMealData(
    comparisonId = id,
    beforeImageUrl = beforeImageUrl,
    afterImageUrl = afterImageUrl,
    consumptionRatio = consumptionRatio ?: 1.0,
    originalCalories = originalCalories ?: 0.0,
    netCalories = netCalories ?: 0.0,
    originalProtein = originalProtein ?: 0.0,
    originalFat = originalFat ?: 0.0,
    originalCarbs = originalCarbs ?: 0.0,
    netProtein = netProtein ?: 0.0,
    netFat = netFat ?: 0.0,
    netCarbs = netCarbs ?: 0.0,
    comparisonAnalysis = comparisonAnalysis,
    status = status
)
