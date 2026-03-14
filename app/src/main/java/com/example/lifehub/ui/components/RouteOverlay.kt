package com.example.lifehub.ui.components

import android.graphics.Color as AndroidColor
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.lifehub.data.ParetoRoute
import com.example.lifehub.data.RouteWaypoint
import com.example.lifehub.ui.theme.*

/**
 * Phase 24: 运动路线叠加层组件
 *
 * 在地图上展示帕累托最优路线信息，支持：
 * - 显示多条路线信息卡片
 * - 路线切换选择
 * - 路线详细信息展示（耗时、消耗、绿化评分）
 */

/** 路线颜色定义 */
object RouteColors {
    val GreenRoute = Color(0xFF4CAF50)   // 绿色 - 最佳绿化
    val BlueRoute = Color(0xFF2196F3)    // 蓝色 - 最短时间
    val OrangeRoute = Color(0xFFFF9800)  // 橙色 - 最大消耗

    /** 获取路线颜色（按索引） */
    fun getRouteColor(index: Int): Color {
        return when (index % 3) {
            0 -> BlueRoute
            1 -> OrangeRoute
            2 -> GreenRoute
            else -> BlueRoute
        }
    }

    /** 获取Android颜色值（用于地图绘制） */
    fun getAndroidColor(index: Int): Int {
        return when (index % 3) {
            0 -> AndroidColor.parseColor("#2196F3")
            1 -> AndroidColor.parseColor("#FF9800")
            2 -> AndroidColor.parseColor("#4CAF50")
            else -> AndroidColor.BLUE
        }
    }
}

/**
 * 路线叠加层 - 主组件
 *
 * @param routes 帕累托最优路线列表
 * @param selectedIndex 当前选中的路线索引
 * @param onRouteSelected 路线选择回调
 * @param modifier 修饰符
 */
@Composable
fun RouteOverlay(
    routes: List<ParetoRoute>,
    selectedIndex: Int,
    onRouteSelected: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    if (routes.isEmpty()) {
        EmptyRoutesHint(modifier)
        return
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 路线选择器
        if (routes.size > 1) {
            RouteSelector(
                routes = routes,
                selectedIndex = selectedIndex,
                onRouteSelected = onRouteSelected
            )
        }

        // 当前选中路线的详情卡片
        val selectedRoute = routes.getOrNull(selectedIndex)
        selectedRoute?.let { route ->
            RouteInfoCard(
                route = route,
                routeIndex = selectedIndex,
                isSelected = true
            )
        }
    }
}

/**
 * 路线选择器 - 水平滚动的路线切换按钮
 */
@Composable
fun RouteSelector(
    routes: List<ParetoRoute>,
    selectedIndex: Int,
    onRouteSelected: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        routes.forEachIndexed { index, route ->
            RouteSelectorChip(
                routeName = route.routeName,
                routeColor = RouteColors.getRouteColor(index),
                isSelected = index == selectedIndex,
                onClick = { onRouteSelected(index) }
            )
        }
    }
}

/**
 * 路线选择芯片
 */
@Composable
private fun RouteSelectorChip(
    routeName: String,
    routeColor: Color,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val backgroundColor by animateColorAsState(
        targetValue = if (isSelected) routeColor else Color.White,
        label = "chipBgColor"
    )
    val contentColor by animateColorAsState(
        targetValue = if (isSelected) Color.White else routeColor,
        label = "chipContentColor"
    )

    Surface(
        modifier = Modifier
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick),
        color = backgroundColor,
        shape = RoundedCornerShape(20.dp),
        border = if (!isSelected) {
            androidx.compose.foundation.BorderStroke(1.5.dp, routeColor)
        } else null,
        shadowElevation = if (isSelected) 4.dp else 0.dp
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (isSelected) {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = contentColor
                )
            }
            Text(
                text = routeName,
                fontSize = 13.sp,
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                color = contentColor
            )
        }
    }
}

/**
 * 路线信息卡片 - 展示路线详细信息
 */
@Composable
fun RouteInfoCard(
    route: ParetoRoute,
    routeIndex: Int,
    isSelected: Boolean,
    modifier: Modifier = Modifier
) {
    val routeColor = RouteColors.getRouteColor(routeIndex)

    Card(
        modifier = modifier
            .fillMaxWidth()
            .shadow(
                elevation = 8.dp,
                shape = RoundedCornerShape(16.dp),
                ambientColor = routeColor.copy(alpha = 0.2f),
                spotColor = routeColor.copy(alpha = 0.25f)
            ),
        shape = RoundedCornerShape(16.dp),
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
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(routeColor)
                    )
                    Text(
                        text = route.routeName,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary
                    )
                }

                // 运动类型标签
                route.exerciseType?.let { type ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = routeColor.copy(alpha = 0.1f)
                    ) {
                        Text(
                            text = getExerciseTypeLabel(type),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            fontSize = 11.sp,
                            color = routeColor,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            // 信息指标网格
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                RouteMetricItem(
                    icon = Icons.Default.Timer,
                    value = formatTime(route.timeMinutes),
                    label = "耗时",
                    color = RouteColors.BlueRoute
                )
                RouteMetricItem(
                    icon = Icons.Default.LocalFireDepartment,
                    value = "${route.caloriesBurn.toInt()}卡",
                    label = "消耗",
                    color = RouteColors.OrangeRoute
                )
                RouteMetricItem(
                    icon = Icons.Default.Park,
                    value = "${route.greeneryScore.toInt()}分",
                    label = "绿化",
                    color = RouteColors.GreenRoute
                )
                RouteMetricItem(
                    icon = Icons.Default.Straighten,
                    value = formatDistance(route.distanceMeters),
                    label = "距离",
                    color = TextSecondary
                )
            }

            // 强度指示器（如果有）
            route.intensity?.let { intensity ->
                IntensityIndicator(intensity = intensity, color = routeColor)
            }
        }
    }
}

/**
 * 路线指标项
 */
@Composable
private fun RouteMetricItem(
    icon: ImageVector,
    value: String,
    label: String,
    color: Color
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(20.dp),
            tint = color
        )
        Text(
            text = value,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            color = TextPrimary
        )
        Text(
            text = label,
            fontSize = 11.sp,
            color = TextTertiary
        )
    }
}

/**
 * 运动强度指示器
 */
@Composable
private fun IntensityIndicator(
    intensity: Double,
    color: Color
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "运动强度",
                fontSize = 12.sp,
                color = TextSecondary
            )
            Text(
                text = getIntensityLabel(intensity),
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = color
            )
        }

        // 进度条
        LinearProgressIndicator(
            progress = { intensity.toFloat() },
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(3.dp)),
            color = color,
            trackColor = color.copy(alpha = 0.15f)
        )
    }
}

/**
 * 空路线提示
 */
@Composable
private fun EmptyRoutesHint(modifier: Modifier = Modifier) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .padding(16.dp),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = BackgroundBeige)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Info,
                contentDescription = null,
                tint = TextSecondary
            )
            Text(
                text = "暂无推荐路线，请先生成运动计划",
                fontSize = 14.sp,
                color = TextSecondary
            )
        }
    }
}

// ==================== 工具函数 ====================

/** 格式化时间 */
private fun formatTime(minutes: Double): String {
    val totalMinutes = minutes.toInt()
    return if (totalMinutes >= 60) {
        val hours = totalMinutes / 60
        val mins = totalMinutes % 60
        if (mins > 0) "${hours}时${mins}分" else "${hours}小时"
    } else {
        "${totalMinutes}分钟"
    }
}

/** 格式化距离 */
private fun formatDistance(meters: Double): String {
    return if (meters >= 1000) {
        val km = meters / 1000
        String.format("%.1f公里", km)
    } else {
        "${meters.toInt()}米"
    }
}

/** 获取运动类型标签 */
private fun getExerciseTypeLabel(type: String): String {
    return when (type.lowercase()) {
        "walking" -> "步行"
        "running" -> "跑步"
        "cycling" -> "骑行"
        "jogging" -> "慢跑"
        "hiking" -> "徒步"
        else -> type
    }
}

/** 获取强度标签 */
private fun getIntensityLabel(intensity: Double): String {
    return when {
        intensity < 0.3 -> "轻松"
        intensity < 0.5 -> "适中"
        intensity < 0.7 -> "中等"
        intensity < 0.85 -> "较强"
        else -> "高强度"
    }
}

/**
 * 将路径点列表转换为地图可用的LatLngPoint列表
 */
fun waypointsToLatLngPoints(waypoints: List<RouteWaypoint>): List<LatLngPoint> {
    val sorted = waypoints.sortedBy { it.order }
    if (sorted.isEmpty()) return emptyList()

    val deduplicated = mutableListOf<RouteWaypoint>()
    var lastLat: Double? = null
    var lastLng: Double? = null

    sorted.forEach { wp ->
        val isSameAsLast =
            lastLat != null &&
                lastLng != null &&
                kotlin.math.abs(wp.lat - lastLat!!) < 1e-6 &&
                kotlin.math.abs(wp.lng - lastLng!!) < 1e-6
        if (!isSameAsLast) {
            deduplicated.add(wp)
            lastLat = wp.lat
            lastLng = wp.lng
        }
    }

    return deduplicated.map { wp ->
        LatLngPoint(
            latitude = wp.lat,
            longitude = wp.lng
        )
    }
}

private fun isValidCoordinate(lat: Double, lng: Double): Boolean {
    if (lat.isNaN() || lng.isNaN()) return false
    if (lat.isInfinite() || lng.isInfinite()) return false
    return lat in -90.0..90.0 && lng in -180.0..180.0
}

/** 计算两点间的平方距离（用于快速比较，避免平方根计算） */
private fun squaredDistance(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
    val dLat = lat2 - lat1
    val dLng = lng2 - lng1
    return dLat * dLat + dLng * dLng
}

/**
 * Ramer-Douglas-Peucker 线简化算法
 * 用于减少冗余的相邻点，保留关键转向点
 *
 * @param points 原始点列表
 * @param tolerance 容差（单位：度）。推荐值 0.0001 度（约 11 米）
 */
private fun simplifyPolyline(
    points: List<LatLngPoint>,
    tolerance: Double = 0.0001
): List<LatLngPoint> {
    if (points.size <= 2) return points

    val dmax = DoubleArray(points.size)
    var index = 0

    for (i in 1 until points.size - 1) {
        val d = perpendicularDistance(points[i], points[0], points[points.size - 1])
        if (d > dmax[index]) {
            index = i
            dmax[i] = d
        }
    }

    return if (dmax[index] > tolerance) {
        val r1 = simplifyPolyline(points.subList(0, index + 1), tolerance)
        val r2 = simplifyPolyline(points.subList(index, points.size), tolerance)
        (r1.dropLast(1) + r2)
    } else {
        listOf(points[0], points[points.size - 1])
    }
}

/**
 * 计算点到线段的垂直距离
 */
private fun perpendicularDistance(
    point: LatLngPoint,
    lineStart: LatLngPoint,
    lineEnd: LatLngPoint
): Double {
    val px = point.latitude
    val py = point.longitude
    val x1 = lineStart.latitude
    val y1 = lineStart.longitude
    val x2 = lineEnd.latitude
    val y2 = lineEnd.longitude

    if (x1 == x2 && y1 == y2) {
        return Math.sqrt((px - x1) * (px - x1) + (py - y1) * (py - y1))
    }

    val numerator = Math.abs((y2 - y1) * px - (x2 - x1) * py + x2 * y1 - y2 * x1)
    val denominator = Math.sqrt((y2 - y1) * (y2 - y1) + (x2 - x1) * (x2 - x1))
    return numerator / denominator
}

/**
 * 将当前选中路线的地点转换为地图标记点
 */
fun routesToWaypointMarkers(
    routes: List<ParetoRoute>,
    selectedIndex: Int,
    fallbackStartPoint: RouteWaypoint? = null
): List<MarkerData> {
    val preferredIndices = buildList {
        if (selectedIndex in routes.indices) add(selectedIndex)
        routes.indices.filter { it != selectedIndex }.forEach { add(it) }
    }

    val routePair = preferredIndices
        .mapNotNull { idx -> routes.getOrNull(idx)?.let { idx to it } }
        .firstOrNull { (_, route) -> route.waypoints.isNotEmpty() }

    if (routePair == null) {
        return fallbackStartPoint?.let {
            listOf(
                MarkerData(
                    latitude = it.lat,
                    longitude = it.lng,
                    title = "起点",
                    snippet = "路线起点"
                )
            )
        } ?: emptyList()
    }

    val (_, route) = routePair
    val orderedWaypoints = route.waypoints.sortedBy { it.order }
    val uniqueWaypoints = orderedWaypoints
        .filter { wp -> isValidCoordinate(wp.lat, wp.lng) }
        .distinctBy { wp -> "${String.format("%.6f", wp.lat)},${String.format("%.6f", wp.lng)}" }

    if (orderedWaypoints.isEmpty()) {
        return fallbackStartPoint?.let {
            listOf(
                MarkerData(
                    latitude = it.lat,
                    longitude = it.lng,
                    title = "起点",
                    snippet = "路线起点"
                )
            )
        } ?: emptyList()
    }

    val start = orderedWaypoints.firstOrNull { it.type.equals("start", ignoreCase = true) }
        ?: uniqueWaypoints.firstOrNull()
        ?: orderedWaypoints.first()
    val endCandidate = orderedWaypoints.lastOrNull { it.type.equals("end", ignoreCase = true) }
        ?: uniqueWaypoints.lastOrNull()
        ?: orderedWaypoints.last()

    val end = uniqueWaypoints
        .maxByOrNull { wp -> squaredDistance(start.lat, start.lng, wp.lat, wp.lng) }
        ?.takeIf { wp -> squaredDistance(start.lat, start.lng, wp.lat, wp.lng) > 1e-10 }
        ?: endCandidate

    val markers = mutableListOf(
        MarkerData(
            latitude = start.lat,
            longitude = start.lng,
            title = "起点",
            snippet = "${route.routeName} · ${getExerciseTypeLabel(route.exerciseType ?: "walking") }"
        )
    )

    if (kotlin.math.abs(start.lat - end.lat) > 1e-6 || kotlin.math.abs(start.lng - end.lng) > 1e-6) {
        markers.add(
            MarkerData(
                latitude = end.lat,
                longitude = end.lng,
                title = "终点",
                snippet = "${route.routeName} · ${getExerciseTypeLabel(route.exerciseType ?: "walking") }"
            )
        )
    }

    return markers
}

/**
 * 将多条路线转换为PolylineData列表（用于地图绘制）
 */
fun routesToPolylines(
    routes: List<ParetoRoute>,
    selectedIndex: Int
): List<PolylineData> {
    val preferredIndices = buildList {
        if (selectedIndex in routes.indices) add(selectedIndex)
        routes.indices.filter { it != selectedIndex }.forEach { add(it) }
    }

    for (idx in preferredIndices) {
        val route = routes.getOrNull(idx) ?: continue
        val sortedRawPoints = route.waypoints
            .sortedBy { it.order }
            .filter { wp -> isValidCoordinate(wp.lat, wp.lng) }
            .map { LatLngPoint(latitude = it.lat, longitude = it.lng) }
            .toList()

        // 严格按后端点位顺序绘制（用户诉求：逐点连线）。
        val primaryPoints = if (sortedRawPoints.size >= 2) sortedRawPoints else emptyList()

        val dedupedPoints = waypointsToLatLngPoints(route.waypoints)
            .filter { p -> isValidCoordinate(p.latitude, p.longitude) }

        val fallbackPoints = dedupedPoints
            .distinctBy { p -> "${String.format("%.6f", p.latitude)},${String.format("%.6f", p.longitude)}" }
            .takeIf { it.size >= 2 }
            ?: emptyList()

        val points = when {
            primaryPoints.size >= 2 -> primaryPoints
            fallbackPoints.size >= 2 -> fallbackPoints
            else -> emptyList()
        }

        if (points.size >= 2) {
            return listOf(
                PolylineData(
                    points = points,
                    color = RouteColors.getAndroidColor(idx),
                    width = 14f
                )
            )
        }
    }

    return emptyList()
}

/**
 * 将当前选中路线的所有后端点位转换为可见Marker（用于逐点排障）。
 */
fun routesToAllWaypointMarkers(
    routes: List<ParetoRoute>,
    selectedIndex: Int
): List<MarkerData> {
    val route = routes.getOrNull(selectedIndex) ?: return emptyList()
    return route.waypoints
        .sortedBy { it.order }
        .filter { isValidCoordinate(it.lat, it.lng) }
        .mapIndexed { index, wp ->
            MarkerData(
                latitude = wp.lat,
                longitude = wp.lng,
                title = "点${index + 1}",
                snippet = "order=${wp.order}, type=${wp.type}, 坐标=${String.format("%.6f", wp.lat)},${String.format("%.6f", wp.lng)}"
            )
        }
}
