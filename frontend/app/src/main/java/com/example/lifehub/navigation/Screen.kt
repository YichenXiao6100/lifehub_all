package com.example.lifehub.navigation

/** 应用页面路由定义 */
sealed class Screen(val route: String) {
    object Splash : Screen("splash")
    object Discover : Screen("discover")
    object ArticleDetail : Screen("article_detail/{article_id}") {
        fun createRoute(articleId: String) = "article_detail/$articleId"
    }

    // 饮食中心页面
    object DietCenter : Screen("diet_center")
    object Home : Screen("home")
    object Camera : Screen("camera")
    object NutritionDetail : Screen("nutrition_detail/{dishName}") {
        fun createRoute(dishName: String) = "nutrition_detail/$dishName"
    }
    object TripPlanning : Screen("trip_planning")
    object TripDetail : Screen("trip_detail/{tripId}") {
        fun createRoute(tripId: String) = "trip_detail/$tripId"
    }
    object TripList : Screen("trip_list")
    object Profile : Screen("profile")
    object HealthInfo : Screen("health_info")
    object Login : Screen("login")
    object Register : Screen("register")

    object TodayDietRecords : Screen("today_diet_records")
    object AllDietRecords : Screen("all_diet_records")

    // Phase 13: 餐前餐后对比功能
    object MealComparison : Screen("meal_comparison")
    object BeforeMealCamera : Screen("before_meal_camera")

    // Phase 14: 餐后拍摄功能
    object AfterMealCamera : Screen("after_meal_camera/{comparisonId}") {
        fun createRoute(comparisonId: Int) = "after_meal_camera/$comparisonId"
    }

    // 历史对比记录
    object MealComparisonHistory : Screen("meal_comparison_history")
    object MealComparisonDetail : Screen("meal_comparison_detail/{comparisonId}") {
        fun createRoute(comparisonId: Int) = "meal_comparison_detail/$comparisonId"
    }

    // Phase 17: 热量收支统计页面
    object Stats : Screen("stats")

    // Phase 27: 运动轨迹追踪
    object ExerciseTracking : Screen("exercise_tracking?planId={planId}&exerciseType={exerciseType}") {
        fun createRoute(planId: Int? = null, exerciseType: String = "walking"): String {
            val pid = planId?.toString() ?: ""
            return "exercise_tracking?planId=$pid&exerciseType=$exerciseType"
        }
    }

    // Phase 28: 运动结算展示
    object ExerciseSummary : Screen("exercise_summary?planId={planId}&exerciseType={exerciseType}&distance={distance}&duration={duration}&calories={calories}&pace={pace}") {
        fun createRoute(
            planId: Int? = null,
            exerciseType: String = "walking",
            distance: Double = 0.0,
            duration: Long = 0L,
            calories: Double = 0.0,
            pace: Double = 0.0
        ): String {
            val pid = planId?.toString() ?: ""
            return "exercise_summary?planId=$pid&exerciseType=$exerciseType&distance=$distance&duration=$duration&calories=$calories&pace=$pace"
        }
    }

    // Phase 42: 个性化菜品推荐
    object Recommendation : Screen("recommendation")

    // 我的收藏
    object Favorites : Screen("favorites")

    // Phase 48: 健康目标达成情况
    object GoalProgress : Screen("goal_progress")

    // Phase 49: 运动历史记录
    object ExerciseHistory : Screen("exercise_history")

    // Phase 56: AI调用日志
    object AiCallLog : Screen("ai_call_log")

    // Phase 47: 离线运动包管理
    object OfflinePackage : Screen("offline_package?planId={planId}") {
        fun createRoute(planId: Int? = null): String {
            val pid = planId?.toString() ?: ""
            return "offline_package?planId=$pid"
        }
    }
}
