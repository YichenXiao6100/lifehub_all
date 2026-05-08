package com.example.lifehub.navigation


import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
//import androidx.compose.foundation.layout.weight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.lifehub.data.UserSession
import com.example.lifehub.ui.components.GlassCard
import com.example.lifehub.ui.feedback.AppMessageCenter
import com.example.lifehub.ui.feedback.AppMessage
import com.example.lifehub.ui.feedback.AppMessageType
import com.example.lifehub.ui.screen.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest

/** 底部导航栏项目 */
sealed class BottomNavItem(val screen: Screen, val label: String, val icon: ImageVector) {
    object Home : BottomNavItem(Screen.Home, "首页", Icons.Filled.Home)
    object Food : BottomNavItem(Screen.DietCenter, "餐饮", Icons.Filled.Restaurant)
    object Trip : BottomNavItem(Screen.TripPlanning, "运动", Icons.Filled.DirectionsRun)
    object Discover : BottomNavItem(Screen.Discover, "发现", Icons.Filled.Explore)
    object Profile : BottomNavItem(Screen.Profile, "我的", Icons.Filled.Person)
}

/** 主导航组件 管理应用内所有页面的导航逻辑 */
@Composable
fun MainNavigation() {
    val navController = rememberNavController()
    var topMessage by remember { mutableStateOf<AppMessage?>(null) }
    val bottomNavItems =
            listOf(
                    BottomNavItem.Home,
                    BottomNavItem.Food,
                    BottomNavItem.Trip,
                        BottomNavItem.Discover,
                    BottomNavItem.Profile
            )

    LaunchedEffect(navController) {
        UserSession.authExpiredEvents.collect {
            val currentRoute = navController.currentDestination?.route
            if (currentRoute == Screen.Login.route) return@collect

            navController.navigate(Screen.Login.route) {
                popUpTo(navController.graph.findStartDestination().id) {
                    inclusive = true
                }
                launchSingleTop = true
            }
        }
    }

    LaunchedEffect(Unit) {
        AppMessageCenter.messages.collectLatest { message ->
            topMessage = message
            delay(2200)
            if (topMessage == message) {
                topMessage = null
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            bottomBar = {
                val navBackStackEntry by navController.currentBackStackEntryAsState()
                val currentDestination = navBackStackEntry?.destination
            val density = LocalDensity.current
            val imeBottom = WindowInsets.ime.getBottom(density)
            val previousImeBottom = remember { mutableIntStateOf(imeBottom) }
            val imeClosingLatch = remember { mutableStateOf(false) }

            val imeDecreasing = imeBottom > 0 && imeBottom < previousImeBottom.intValue
            val imeStronglyIncreasing = imeBottom > previousImeBottom.intValue + 8
            val imeClosing = imeDecreasing || (imeBottom > 0 && imeClosingLatch.value && !imeStronglyIncreasing)

            SideEffect {
                when {
                    imeBottom == 0 -> imeClosingLatch.value = false
                    imeDecreasing -> imeClosingLatch.value = true
                    imeStronglyIncreasing -> imeClosingLatch.value = false
                }
                previousImeBottom.intValue = imeBottom
            }

                // 只在主要页面显示底部导航栏
                val shouldShowBottomBar =
                        currentDestination?.route in
                                listOf(
                                    Screen.Home.route,
                                    Screen.DietCenter.route,
                                    Screen.TripPlanning.route,
                                    Screen.Discover.route,
                                    Screen.Recommendation.route,
                                    Screen.Profile.route
                                )

                // 键盘开始回退时立即恢复底栏，避免等到IME完全收起才出现
                val shouldHideForIme = imeBottom > 0 && !imeClosing

                if (shouldShowBottomBar && !shouldHideForIme) {
                    GlassCard(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        shape = RoundedCornerShape(28.dp),
                        elevation = 16.dp
                    ) {
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.02f),
                            tonalElevation = 0.dp
                        ) {
                            bottomNavItems.forEach { item ->
                                val selected =
                                    currentDestination?.hierarchy?.any {
                                        it.route == item.screen.route
                                    } == true

                                NavigationBarItem(
                                    icon = { Icon(item.icon, contentDescription = item.label) },
                                    label = { Text(item.label) },
                                    selected = selected,
                                    colors = NavigationBarItemDefaults.colors(
                                        indicatorColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.2f),
                                        selectedIconColor = MaterialTheme.colorScheme.primary,
                                        selectedTextColor = MaterialTheme.colorScheme.primary,
                                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                    ),
                                    onClick = {
                                        // 使用确定性导航，避免restoreState把页面恢复到错误Tab
                                        val isAlreadyOnTarget =
                                            currentDestination?.hierarchy?.any { it.route == item.screen.route } == true
                                        if (isAlreadyOnTarget) return@NavigationBarItem

                                        navController.navigate(item.screen.route) {
                                            popUpTo(Screen.Home.route) {
                                                saveState = false
                                            }
                                            launchSingleTop = true
                                            restoreState = false
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
            }
        ) { innerPadding ->
            NavHost(
                navController = navController,
                startDestination = Screen.Splash.route,
                modifier = Modifier.padding(innerPadding)
            ) {
            composable(Screen.Splash.route) { SplashPage(navController) }
            composable(Screen.Home.route) { HomePage(navController = navController) }


            composable(Screen.DietCenter.route) { DietCenterPage(navController = navController) }
            composable(Screen.Camera.route) { CameraPage(navController = navController) }

            composable(Screen.NutritionDetail.route) { backStackEntry ->
                val dishName = backStackEntry.arguments?.getString("dishName") ?: ""
                NutritionDetailPage(dishName = dishName, navController = navController)
            }

            composable(Screen.TripPlanning.route) {
                TripPlanningPage(navController = navController)
            }

            composable(Screen.TripDetail.route) { backStackEntry ->
                val tripId = backStackEntry.arguments?.getString("tripId") ?: ""
                TripDetailPage(tripId = tripId, navController = navController)
            }

            composable(Screen.TripList.route) { TripListPage(navController = navController) }

            composable(Screen.Profile.route) { ProfilePage(navController = navController) }

            composable(Screen.HealthInfo.route) { HealthInfoPage(navController = navController) }

            composable(Screen.TodayDietRecords.route) {
                DietRecordsMergedPage(navController = navController)
            }

            composable(Screen.AllDietRecords.route) {
                DietRecordsMergedPage(navController = navController)
            }

            composable(Screen.Login.route) {
                LoginPage(
                        navController = navController,
                        onLoginSuccess = { userId ->
                            // 登录成功后返回个人中心页面
                            navController.popBackStack()
                            navController.navigate(Screen.Profile.route)
                        }
                )
            }

            composable(Screen.Register.route) {
                RegisterPage(
                        navController = navController,
                        onRegisterSuccess = { userId ->
                            // 注册成功后返回登录页面或直接登录
                            navController.popBackStack()
                            // 或者直接登录
                        }
                )
            }

            // Phase 13: 餐前餐后对比功能
            composable(Screen.MealComparison.route) {
                MealComparisonPage(navController = navController)
            }

            composable(Screen.BeforeMealCamera.route) {
                BeforeMealCameraPage(navController = navController)
            }

            // Phase 14: 餐后拍摄功能
            composable(Screen.AfterMealCamera.route) { backStackEntry ->
                val comparisonId = backStackEntry.arguments?.getString("comparisonId")?.toIntOrNull() ?: 0
                AfterMealCameraPage(navController = navController, comparisonId = comparisonId)
            }

            // 历史对比记录列表
            composable(Screen.MealComparisonHistory.route) {
                MealComparisonHistoryPage(navController = navController)
            }

            // 历史对比记录详情
            composable(Screen.MealComparisonDetail.route) { backStackEntry ->
                val comparisonId = backStackEntry.arguments?.getString("comparisonId")?.toIntOrNull() ?: 0
                MealComparisonDetailPage(navController = navController, comparisonId = comparisonId)
            }

            // Phase 17: 热量收支统计页面
            composable(Screen.Stats.route) {
                StatsPage(navController = navController)
            }

            // Phase 27: 运动轨迹追踪
            composable(
                route = Screen.ExerciseTracking.route,
                arguments = listOf(
                    androidx.navigation.navArgument("planId") {
                        type = androidx.navigation.NavType.StringType
                        defaultValue = ""
                        nullable = true
                    },
                    androidx.navigation.navArgument("exerciseType") {
                        type = androidx.navigation.NavType.StringType
                        defaultValue = "walking"
                    }
                )
            ) { backStackEntry ->
                val planIdStr = backStackEntry.arguments?.getString("planId")
                val planId = planIdStr?.toIntOrNull()
                val exerciseType = backStackEntry.arguments?.getString("exerciseType") ?: "walking"
                ExerciseTrackingPage(
                    navController = navController,
                    planId = planId,
                    exerciseType = exerciseType
                )
            }

            // Phase 28: 运动结算展示
            composable(
                route = Screen.ExerciseSummary.route,
                arguments = listOf(
                    androidx.navigation.navArgument("planId") {
                        type = androidx.navigation.NavType.StringType
                        defaultValue = ""
                        nullable = true
                    },
                    androidx.navigation.navArgument("exerciseType") {
                        type = androidx.navigation.NavType.StringType
                        defaultValue = "walking"
                    },
                    androidx.navigation.navArgument("distance") {
                        type = androidx.navigation.NavType.StringType
                        defaultValue = "0.0"
                    },
                    androidx.navigation.navArgument("duration") {
                        type = androidx.navigation.NavType.StringType
                        defaultValue = "0"
                    },
                    androidx.navigation.navArgument("calories") {
                        type = androidx.navigation.NavType.StringType
                        defaultValue = "0.0"
                    },
                    androidx.navigation.navArgument("pace") {
                        type = androidx.navigation.NavType.StringType
                        defaultValue = "0.0"
                    }
                )
            ) { backStackEntry ->
                val planIdStr = backStackEntry.arguments?.getString("planId")
                val planId = planIdStr?.toIntOrNull()
                val exerciseType = backStackEntry.arguments?.getString("exerciseType") ?: "walking"
                val distance = backStackEntry.arguments?.getString("distance")?.toDoubleOrNull() ?: 0.0
                val duration = backStackEntry.arguments?.getString("duration")?.toLongOrNull() ?: 0L
                val calories = backStackEntry.arguments?.getString("calories")?.toDoubleOrNull() ?: 0.0
                val pace = backStackEntry.arguments?.getString("pace")?.toDoubleOrNull() ?: 0.0
                ExerciseSummaryPage(
                    navController = navController,
                    planId = planId,
                    exerciseType = exerciseType,
                    distance = distance,
                    duration = duration,
                    calories = calories,
                    pace = pace
                )
            }

            // 发现页面
            composable(Screen.Discover.route) {
                DiscoveryPage(navController = navController)
            }

            // 文章详情页面
            composable(Screen.ArticleDetail.route) { backStackEntry ->
                val articleId = backStackEntry.arguments?.getString("article_id") ?: ""
                ArticleDetailPage(articleId = articleId, navController = navController)
            }

            // Phase 42: 个性化菜品推荐
            composable(Screen.Recommendation.route) {
                RecommendationPage(navController = navController)
            }

            composable(Screen.Favorites.route) {
                MyFavoritesPage(navController = navController)
            }

            // Phase 48: 健康目标达成情况
            composable(Screen.GoalProgress.route) {
                GoalProgressPage(navController = navController)
            }

            // Phase 49: 运动历史记录
            composable(Screen.ExerciseHistory.route) {
                ExerciseHistoryPage(navController = navController)
            }

            // Phase 56: AI调用日志
            composable(Screen.AiCallLog.route) {
                AiCallLogPage(navController = navController)
            }

            // Phase 47: 离线运动包管理
            composable(
                route = Screen.OfflinePackage.route,
                arguments = listOf(
                    androidx.navigation.navArgument("planId") {
                        type = androidx.navigation.NavType.StringType
                        defaultValue = ""
                        nullable = true
                    }
                )
            ) { backStackEntry ->
                val planIdStr = backStackEntry.arguments?.getString("planId")
                val planId = planIdStr?.toIntOrNull()
                OfflinePackagePage(
                    navController = navController,
                    planId = planId
                )
            }
            }
        }

        topMessage?.let { message ->
            val (icon, accent) = when (message.type) {
                AppMessageType.SUCCESS -> Icons.Default.CheckCircle to Color(0xFF169A6E)
                AppMessageType.ERROR -> Icons.Default.Error to Color(0xFFD84A4A)
                AppMessageType.INFO -> Icons.Default.Info to Color(0xFF3D6EA8)
            }

            GlassCard(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(horizontal = 12.dp, vertical = 12.dp),
                shape = RoundedCornerShape(16.dp),
                elevation = 14.dp
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accent
                    )
                    Text(
                        text = message.text,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}
