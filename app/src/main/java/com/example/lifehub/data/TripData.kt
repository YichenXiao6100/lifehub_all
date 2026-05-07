package com.example.lifehub.data

import com.google.gson.annotations.SerializedName

/** 行程计划数据模型（完整数据，包含items） */
data class TripPlan(
        @SerializedName("tripId") val tripId: Int,
        @SerializedName("title") val title: String,
        @SerializedName("destination") val destination: String?,
        @SerializedName("startDate") val startDate: String,
        @SerializedName("endDate") val endDate: String,
        @SerializedName("aiExplanation") val aiExplanation: String? = null,
        @SerializedName("items") val items: List<TripItem> = emptyList(),
        @SerializedName("aiAdviceBullets") val aiAdviceBullets: List<String>? = null,
        @SerializedName("agentTrace") val agentTrace: List<AgentTraceStep>? = null
)

/** Agent执行轨迹单步信息 */
data class AgentTraceStep(
        @SerializedName("tool") val tool: String,
        @SerializedName("ok") val ok: Boolean,
        @SerializedName("attempt") val attempt: Int = 1,
        @SerializedName("latency_ms") val latencyMs: Long = 0
)

/** 行程摘要数据模型（用于列表展示） */
data class TripSummary(
        @SerializedName("tripId") val tripId: Int,
        @SerializedName("title") val title: String,
        @SerializedName("destination") val destination: String?,
        @SerializedName("startDate") val startDate: String,
        @SerializedName("endDate") val endDate: String,
        @SerializedName("status") val status: String?,
        @SerializedName("itemCount") val itemCount: Int = 0
)

/** 节点关联地点（与后端 TripItemData.place / PlaceInfo 对齐） */
data class TripPlaceInfo(
        @SerializedName("poiId") val poiId: String? = null,
        @SerializedName("name") val name: String? = null,
        @SerializedName("address") val address: String? = null,
        @SerializedName("latitude") val latitude: Double? = null,
        @SerializedName("longitude") val longitude: Double? = null,
        @SerializedName("city") val city: String? = null,
        @SerializedName("district") val district: String? = null,
        @SerializedName("distance") val distance: Double? = null,
        @SerializedName("navigationUri") val navigationUri: String? = null,
        @SerializedName("markerUri") val markerUri: String? = null,
)

/** 行程节点数据模型 */
data class TripItem(
        @SerializedName("dayIndex") val dayIndex: Int,
        @SerializedName("startTime") val startTime: String?,
        @SerializedName("placeName") val placeName: String,
        @SerializedName("placeType")
        val placeType: String?, // attraction/dining/transport/accommodation
        @SerializedName("duration") val duration: Int?, // 分钟
        @SerializedName("cost") val cost: Double?,
        @SerializedName("notes") val notes: String? = null,
        @SerializedName("metsValue") val metsValue: Double? = null,
        @SerializedName("calculationBasis") val calculationBasis: String? = null,
        @SerializedName("place") val place: TripPlaceInfo? = null,
)

/** 生成行程请求（现用于运动计划） */
data class GenerateTripRequest(
        @SerializedName("userId") val userId: Int,
        @SerializedName("query") val query: String,
        @SerializedName("preferences") val preferences: UserPreferences?,
        @SerializedName("latitude") val latitude: Double? = null,
        @SerializedName("longitude") val longitude: Double? = null,
        @SerializedName("sessionId") val sessionId: Int? = null
)

/** 生成行程响应 */
data class GenerateTripResponse(
        @SerializedName("code") val code: Int,
        @SerializedName("message") val message: String?,
        @SerializedName("flowType") val flowType: String? = null,
        @SerializedName("data") val data: TripPlan?,
        @SerializedName("agentTrace") val agentTrace: List<AgentTraceStep>? = null
)

/** 获取行程详情响应 */
data class TripDetailResponse(
        @SerializedName("code") val code: Int,
        @SerializedName("message") val message: String?,
        @SerializedName("data") val data: TripPlan?
)

/** 行程列表响应 */
data class TripListResponse(
        @SerializedName("code") val code: Int,
        @SerializedName("message") val message: String?,
        @SerializedName("data") val data: List<TripSummary>?
)

// ==================== Phase 24: 帕累托最优路径数据模型 ====================

/** 路径点数据模型 */
data class RouteWaypoint(
        @SerializedName("lat") val lat: Double,
        @SerializedName("lng") val lng: Double,
        @SerializedName("order") val order: Int = 0,
        @SerializedName("type") val type: String = "waypoint" // start/waypoint/end
)

/** 单条导航步骤 */
data class NavigationStep(
        @SerializedName("instruction") val instruction: String = "",
        @SerializedName("orientation") val orientation: String? = null,
        @SerializedName("road") val road: String? = null,
        @SerializedName("distance_meters") val distanceMeters: Double? = null,
        @SerializedName("duration_seconds") val durationSeconds: Double? = null
)

/** 帕累托最优路径数据模型 */
data class ParetoRoute(
        @SerializedName("route_id") val routeId: Int,
        @SerializedName("route_name") val routeName: String,
        @SerializedName("time_minutes") val timeMinutes: Double,
        @SerializedName("calories_burn") val caloriesBurn: Double,
        @SerializedName("greenery_score") val greeneryScore: Double,
        @SerializedName("distance_meters") val distanceMeters: Double,
        @SerializedName("waypoints") val waypoints: List<RouteWaypoint> = emptyList(),
        @SerializedName("navigation_steps") val navigationSteps: List<NavigationStep> = emptyList(),
        @SerializedName("exercise_type") val exerciseType: String? = null,
        @SerializedName("intensity") val intensity: Double? = null
)

/** 生成帕累托路径请求 */
data class GenerateRoutesRequest(
    @SerializedName("plan_id") val planId: Int?,
        @SerializedName("force_regenerate") val forceRegenerate: Boolean,
        @SerializedName("start_lat") val startLat: Double?,
        @SerializedName("start_lng") val startLng: Double?,
        @SerializedName("target_calories") val targetCalories: Double?,
        @SerializedName("max_time_minutes") val maxTimeMinutes: Int? = 60,
        @SerializedName("exercise_type") val exerciseType: String? = "walking",
        @SerializedName("weight_kg") val weightKg: Double? = 70.0
)

/** 路径响应数据 */
data class RoutesResponseData(
        @SerializedName("routes") val routes: List<ParetoRoute> = emptyList(),
        @SerializedName("start_point") val startPoint: RouteWaypoint,
        @SerializedName("target_calories") val targetCalories: Double,
        @SerializedName("max_time_minutes") val maxTimeMinutes: Int,
        @SerializedName("exercise_type") val exerciseType: String,
        @SerializedName("weight_kg") val weightKg: Double,
        @SerializedName("n_routes") val nRoutes: Int,
        @SerializedName("cache_hit") val cacheHit : Boolean
)

/** 生成帕累托路径响应 */
data class GenerateRoutesResponse(
        @SerializedName("code") val code: Int,
        @SerializedName("message") val message: String?,
        @SerializedName("data") val data: RoutesResponseData?
)
