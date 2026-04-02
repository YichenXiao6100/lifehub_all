package com.example.lifehub.ui.screen

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.example.lifehub.navigation.Screen


@Composable
fun DietCenterPage(navController: NavController) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                brush = Brush.verticalGradient(
                    colors = listOf(Color(0xFFE8F5E9), Color(0xFFFFFFFF))
                )
            )
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawCircle(
                color = Color(0xFF81C784).copy(alpha = 0.15f),
                radius = 400f,
                center = Offset(size.width * 0.9f, size.height * 0.1f)
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(horizontal = 20.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 24.dp, bottom = 32.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "饮食中心",
                    style = MaterialTheme.typography.headlineMedium.copy(
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF1B5E20)
                    )
                )
            }

            Column(
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                // 第一行：保留核心方块功能
                Row(
                    modifier = Modifier.fillMaxWidth().height(180.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    LargeFeatureCard(
                        modifier = Modifier.weight(1f),
                        icon = Icons.Default.Fastfood,
                        title = "菜单识别",
                        desc = "随手一拍\n尽显营养",
                        containerColor = Color(0xFF4CAF50),
                        onClick = { navController.navigate(Screen.Camera.route) }
                    )
                    LargeFeatureCard(
                        modifier = Modifier.weight(1f),
                        icon = Icons.Default.LocalFireDepartment,
                        title = "热量分析",
                        desc = "智能捕捉\n能量波动",
                        containerColor = Color(0xFFFF7043),
                        onClick = { navController.navigate(Screen.NutritionDetail.route) }
                    )
                }

                // 修改后的长条卡片部分
                WideFeatureCard(
                    icon = Icons.Default.CompareArrows,
                    title = "餐前后对比",
                    subtitle = "拍照对比餐前餐后热量变化",
                    onClick = { navController.navigate(Screen.MealComparison.route) }
                )

                WideFeatureCard(
                    icon = Icons.Default.Recommend,
                    title = "智能推荐",
                    subtitle = "基于你的偏好探索健康美味",
                    onClick = { navController.navigate(Screen.Recommendation.route) }
                )

                WideFeatureCard(
                    icon = Icons.Default.ReceiptLong,
                    title = "饮食足迹",
                    subtitle = "回顾你的每一餐精彩历史",
                    onClick = { navController.navigate(Screen.AllDietRecords.route) }
                )

                // Row(
                //     modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                //     horizontalArrangement = Arrangement.Center
                // ) {
                //     Button(
                //         onClick = { navController.navigate(Screen.TodayDietRecords.route) },
                //         shape = RoundedCornerShape(20.dp),
                //         colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF81C784))
                //     ) {
                //         Icon(Icons.Default.Today, contentDescription = null, tint = Color.White)
                //         Spacer(Modifier.width(6.dp))
                //         Text("今日饮食记录", color = Color.White, fontWeight = FontWeight.Medium)
                //     }
                // }
            }
        }
    }
}

// 别忘了文件末尾需要保留这两个组件的定义
@Composable
fun LargeFeatureCard(
    modifier: Modifier = Modifier,
    icon: ImageVector,
    title: String,
    desc: String,
    containerColor: Color,
    onClick: () -> Unit
) {
    Card(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        elevation = CardDefaults.cardElevation(8.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(20.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Box(
                modifier = Modifier.size(48.dp).background(Color.White.copy(alpha = 0.2f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, null, tint = Color.White, modifier = Modifier.size(28.dp))
            }
            Column {
                Text(title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                Spacer(Modifier.height(4.dp))
                Text(desc, color = Color.White.copy(alpha = 0.8f), fontSize = 12.sp, lineHeight = 16.sp)
            }
        }
    }
}

@Composable
fun WideFeatureCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        color = Color.White,
        shadowElevation = 4.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                color = Color(0xFFE8F5E9),
                shape = CircleShape,
                modifier = Modifier.size(52.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(icon, null, tint = Color(0xFF4CAF50), modifier = Modifier.size(26.dp))
                }
            }
            Spacer(modifier = Modifier.width(16.dp))
            Column {
                Text(title, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, color = Color(0xFF333333))
                Text(subtitle, fontSize = 13.sp, color = Color(0xFF999999))
            }
            Spacer(modifier = Modifier.weight(1f))
            Icon(Icons.Default.ChevronRight, null, tint = Color(0xFFCCCCCC))
        }
    }
}
