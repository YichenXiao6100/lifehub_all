package com.example.lifehub.ui.components

import android.graphics.Color
import android.os.Bundle
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.background
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.amap.api.maps.AMap
import com.amap.api.maps.CameraUpdateFactory
import com.amap.api.maps.MapView
import com.amap.api.maps.model.CameraPosition
import com.amap.api.maps.model.LatLng
import com.amap.api.maps.model.LatLngBounds
import com.amap.api.maps.model.MarkerOptions
import com.amap.api.maps.model.MyLocationStyle
import com.amap.api.maps.model.PolylineOptions
import com.amap.api.services.core.LatLonPoint
import com.amap.api.services.route.BusRouteResult
import com.amap.api.services.route.DriveRouteResult
import com.amap.api.services.route.RideRouteResult
import com.amap.api.services.route.RouteSearch
import com.amap.api.services.route.WalkRouteResult

data class MapRenderDebug(
    val backendRawPoints: Int,
    val backendValidPoints: Int,
    val backendDrawnPolylines: Int,
    val fallbackPoints: Int,
    val usingFallback: Boolean,
    val firstPoint: LatLngPoint?,
    val lastPoint: LatLngPoint?,
    val minLatitude: Double?,
    val maxLatitude: Double?,
    val minLongitude: Double?,
    val maxLongitude: Double?,
    val spreadMeters: Double
)

/**
 * 地图视图状态
 */
sealed class AMapViewState {
    object Loading : AMapViewState()
    data class Success(val map: AMap) : AMapViewState()
    data class Error(val message: String) : AMapViewState()
}

/**
 * 地图定位回调接口
 */
interface AMapLocationCallback {
    fun onLocationChanged(latitude: Double, longitude: Double)
    fun onLocationError(errorCode: Int, errorInfo: String)
}

/**
 * 高德地图Compose组件 - Phase 23
 *
 * 基础地图组件，支持：
 * - 地图初始化和显示
 * - 定位功能
 * - 标记点添加
 * - 路线绘制（为Phase 24做准备）
 *
 * @param modifier 修饰符
 * @param initialLatitude 初始纬度（默认北京天安门）
 * @param initialLongitude 初始经度
 * @param initialZoom 初始缩放级别
 * @param showLocation 是否显示定位蓝点
 * @param onMapReady 地图准备就绪回调
 * @param onLocationCallback 定位回调
 * @param markers 要显示的标记点列表
 * @param polylines 要绘制的路线列表
 */
@Composable
fun AMapComposeView(
    modifier: Modifier = Modifier,
    initialLatitude: Double = 39.9042,  // 北京天安门默认位置
    initialLongitude: Double = 116.4074,
    initialZoom: Float = 15f,
    showLocation: Boolean = true,
    onMapReady: ((AMap) -> Unit)? = null,
    onLocationCallback: AMapLocationCallback? = null,
    markers: List<MarkerData> = emptyList(),
    polylines: List<PolylineData> = emptyList(),
    onDebugInfo: ((MapRenderDebug) -> Unit)? = null
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var mapViewState by remember { mutableStateOf<AMapViewState>(AMapViewState.Loading) }
    var isDestroyed by remember { mutableStateOf(false) }
    var fallbackPoints by remember { mutableStateOf<List<LatLngPoint>>(emptyList()) }
    var lastFallbackRouteKey by remember { mutableStateOf<String?>(null) }

    // 使用remember创建MapView，确保同步初始化
    val mapView = remember {
        try {
            MapView(context).apply {
                onCreate(Bundle())
            }
        } catch (e: Exception) {
            null
        }
    }

    // 地图View的生命周期管理（含onResume/onPause/onDestroy）
    // vivo等厂商手机对生命周期管理更严格，必须完整处理
    DisposableEffect(lifecycleOwner, mapView) {
        if (mapView == null) {
            mapViewState = AMapViewState.Error("地图初始化失败")
            return@DisposableEffect onDispose { }
        }

        // 高德地图使用map属性直接获取AMap对象
        val aMap = mapView.map
        try {
            // MapView在已处于RESUMED的宿主中动态加入时，可能收不到ON_RESUME回调。
            // 主动onResume可避免部分机型黑屏。
            mapView.onResume()

            // 配置地图
            setupMap(
                aMap = aMap,
                showLocation = showLocation,
                initialLat = initialLatitude,
                initialLng = initialLongitude,
                initialZoom = initialZoom,
                onLocationCallback = onLocationCallback
            )

            // 添加标记点
            val displayMarkers = selectDisplayMarkers(markers, polylines)
            addMarkersToMap(aMap, displayMarkers)

            // 优先绘制后端路线，失败自动切换高德RouteSearch兜底
            val backendDrawn = addPolylinesToMap(aMap, polylines)
            val usingFallback = if (backendDrawn > 0) {
                fallbackPoints = emptyList()
                lastFallbackRouteKey = null
                false
            } else {
                val renderedFallback = addFallbackPolylineToMap(aMap, fallbackPoints)
                if (!renderedFallback) {
                    requestAmapFallbackRoute(
                        context = context,
                        markers = markers,
                        polylines = polylines,
                        initialLatitude = initialLatitude,
                        initialLongitude = initialLongitude,
                        lastRequestKey = lastFallbackRouteKey,
                        onRequestStarted = { lastFallbackRouteKey = it },
                        onRouteReady = { fallbackPoints = it },
                        onRouteFailed = {
                            fallbackPoints = emptyList()
                            lastFallbackRouteKey = null
                        },
                        isMapAvailable = { !isDestroyed }
                    )
                }
                renderedFallback
            }

            onDebugInfo?.invoke(
                buildMapDebugInfo(
                    polylines = polylines,
                    fallbackPoints = fallbackPoints,
                    backendDrawn = backendDrawn,
                    usingFallback = usingFallback
                )
            )

            // 自动聚焦到路线和地点范围
            val cameraPolylines = when {
                backendDrawn > 0 -> polylines
                usingFallback && fallbackPoints.size >= 2 -> {
                    listOf(PolylineData(points = fallbackPoints, color = Color.BLUE, width = 14f))
                }
                else -> emptyList()
            }
            adjustCameraToContent(aMap, markers, cameraPolylines, initialLatitude, initialLongitude, initialZoom)

            mapViewState = AMapViewState.Success(aMap)
            onMapReady?.invoke(aMap)
        } catch (e: Exception) {
            mapViewState = AMapViewState.Error("地图配置失败: ${e.message}")
        }

        // 监听生命周期事件，确保MapView的onResume/onPause/onDestroy被正确调用
        val observer = LifecycleEventObserver { _, event ->
            try {
                when (event) {
                    Lifecycle.Event.ON_RESUME -> mapView.onResume()
                    Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                    else -> { /* 其他事件不处理 */ }
                }
            } catch (e: Exception) {
                // 静默处理生命周期异常，避免闪退
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)

        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            try {
                isDestroyed = true
                mapView.onPause()
                if (lifecycleOwner.lifecycle.currentState == Lifecycle.State.DESTROYED) {
                    mapView.onDestroy()
                }
            } catch (e: Exception) {
                // 静默处理地图销毁异常，避免闪退
            }
        }
    }

    // 更新标记点和路线
    LaunchedEffect(markers, polylines, fallbackPoints) {
        (mapViewState as? AMapViewState.Success)?.let { state ->
            if (isDestroyed) return@let
            try {
                state.map.clear() // 清除现有标记
                val displayMarkers = selectDisplayMarkers(markers, polylines)
                addMarkersToMap(state.map, displayMarkers)

                val backendDrawn = addPolylinesToMap(state.map, polylines)
                val usingFallback = if (backendDrawn > 0) {
                    fallbackPoints = emptyList()
                    lastFallbackRouteKey = null
                    false
                } else {
                    val renderedFallback = addFallbackPolylineToMap(state.map, fallbackPoints)
                    if (!renderedFallback) {
                        requestAmapFallbackRoute(
                            context = context,
                            markers = markers,
                            polylines = polylines,
                            initialLatitude = initialLatitude,
                            initialLongitude = initialLongitude,
                            lastRequestKey = lastFallbackRouteKey,
                            onRequestStarted = { lastFallbackRouteKey = it },
                            onRouteReady = { fallbackPoints = it },
                            onRouteFailed = {
                                fallbackPoints = emptyList()
                                lastFallbackRouteKey = null
                            },
                            isMapAvailable = { !isDestroyed }
                        )
                    }
                    renderedFallback
                }

                onDebugInfo?.invoke(
                    buildMapDebugInfo(
                        polylines = polylines,
                        fallbackPoints = fallbackPoints,
                        backendDrawn = backendDrawn,
                        usingFallback = usingFallback
                    )
                )

                val cameraPolylines = when {
                    backendDrawn > 0 -> polylines
                    usingFallback && fallbackPoints.size >= 2 -> {
                        listOf(PolylineData(points = fallbackPoints, color = Color.BLUE, width = 14f))
                    }
                    else -> emptyList()
                }

                adjustCameraToContent(
                    state.map,
                    displayMarkers,
                    cameraPolylines,
                    initialLatitude,
                    initialLongitude,
                    initialZoom
                )
            } catch (_: Exception) {
                // 地图正在销毁或native对象失效时，避免崩溃
            }
        }
    }

    // UI显示
    Box(modifier = modifier.fillMaxSize()) {
        when (val state = mapViewState) {
            is AMapViewState.Loading -> {
                CircularProgressIndicator(
                    modifier = Modifier.align(Alignment.Center),
                    color = MaterialTheme.colorScheme.primary
                )
            }
            is AMapViewState.Error -> {
                // 地图初始化失败时显示友好提示
                Column(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "🗺️",
                        fontSize = 48.sp
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "地图加载失败",
                        color = ComposeColor.Gray,
                        fontSize = 14.sp
                    )
                    Text(
                        text = state.message,
                        color = ComposeColor.LightGray,
                        fontSize = 12.sp
                    )
                }
            }
            is AMapViewState.Success -> {
                mapView?.let { mv ->
                    AndroidView(
                        factory = { _ -> mv },
                        modifier = Modifier.fillMaxSize()
                    )
                }

                Text(
                    text = "审图号：GS(2024)1158号 地图来源：高德地图",
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 10.dp, bottom = 10.dp)
                        .background(
                            color = ComposeColor.White.copy(alpha = 0.82f),
                            shape = RoundedCornerShape(6.dp)
                        )
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    color = ComposeColor(0xFF4A5564),
                    fontSize = 10.sp,
                    lineHeight = 12.sp
                )
            }
        }
    }
}

/**
 * 配置地图基本设置
 */
private fun setupMap(
    aMap: AMap,
    showLocation: Boolean,
    initialLat: Double,
    initialLng: Double,
    initialZoom: Float,
    onLocationCallback: AMapLocationCallback?
) {
    // 设置初始位置
    val latLng = LatLng(initialLat, initialLng)
    val cameraUpdate = com.amap.api.maps.CameraUpdateFactory.newCameraPosition(
        CameraPosition(latLng, initialZoom, 0f, 0f)
    )
    aMap.moveCamera(cameraUpdate)

    // 配置定位
    if (showLocation) {
        setupLocation(aMap, onLocationCallback)
    }

    // 设置UI控件
    aMap.uiSettings.apply {
        isZoomControlsEnabled = true      // 显示缩放控件
        isCompassEnabled = true          // 显示指南针
        isScaleControlsEnabled = true    // 显示比例尺
        isMyLocationButtonEnabled = showLocation // 有定位能力时才显示定位按钮
    }
}

/**
 * 配置定位功能
 */
private fun setupLocation(aMap: AMap, callback: AMapLocationCallback?) {
    try {
        // 设置定位样式
        val myLocationStyle = MyLocationStyle().apply {
            // 定位蓝点样式
            strokeColor(Color.BLUE)
            radiusFillColor(Color.argb(100, 0, 0, 255))
            strokeWidth(2f)
        }
        aMap.myLocationStyle = myLocationStyle

        // 启用定位层
        aMap.isMyLocationEnabled = true

        // 设置定位回调
        aMap.setOnMyLocationChangeListener { location ->
            location?.let {
                callback?.onLocationChanged(it.latitude, it.longitude)
            }
        }
    } catch (e: Exception) {
        callback?.onLocationError(-1, "定位初始化失败: ${e.message}")
    }
}

/**
 * 添加标记点到地图
 */
private fun addMarkersToMap(aMap: AMap, markers: List<MarkerData>) {
    markers.forEach { markerData ->
        val markerOptions = MarkerOptions()
            .position(LatLng(markerData.latitude, markerData.longitude))
            .title(markerData.title)
            .snippet(markerData.snippet)
            .draggable(markerData.draggable)

        // 设置自定义图标（如果有）
        markerData.iconResId?.let {
            // 可以在这里设置自定义图标
        }

        aMap.addMarker(markerOptions)
    }
}

/**
 * 仅保留起点和终点标记，避免地图上出现过多点位。
 * 优先从路线点提取起终点；若无路线则退化为传入marker的首尾。
 */
private fun selectDisplayMarkers(
    markers: List<MarkerData>,
    polylines: List<PolylineData>
): List<MarkerData> {
    val routePoints = polylines
        .flatMap { it.points }
        .filter { isValidCoordinate(it.latitude, it.longitude) }

    if (routePoints.isNotEmpty()) {
        val start = routePoints.first()
        val end = routePoints.last()
        val startMarker = MarkerData(
            latitude = start.latitude,
            longitude = start.longitude,
            title = "起点",
            snippet = "路线起点"
        )

        if (squaredDistance(start, end) <= 1e-10) {
            return listOf(startMarker)
        }

        val endMarker = MarkerData(
            latitude = end.latitude,
            longitude = end.longitude,
            title = "终点",
            snippet = "路线终点"
        )
        return listOf(startMarker, endMarker)
    }

    val validMarkers = markers.filter { isValidCoordinate(it.latitude, it.longitude) }
    if (validMarkers.isEmpty()) return emptyList()
    if (validMarkers.size == 1) return listOf(validMarkers.first())

    val first = validMarkers.first()
    val last = validMarkers.last()
    if (first.latitude == last.latitude && first.longitude == last.longitude) {
        return listOf(first)
    }
    return listOf(first, last)
}

/**
 * 添加路线到地图
 */
private fun addPolylinesToMap(aMap: AMap, polylines: List<PolylineData>): Int {
    var drawnCount = 0
    polylines.forEach { polylineData ->
        val validPoints = polylineData.points
            .filter { isValidCoordinate(it.latitude, it.longitude) }
            .toList()

        if (validPoints.size < 2) return@forEach
        val latLngList = validPoints.map { LatLng(it.latitude, it.longitude) }

        val polylineOptions = PolylineOptions()
            .addAll(latLngList)
            .width(polylineData.width)
            .color(polylineData.color)
            .geodesic(false)
            .zIndex(10f)

        aMap.addPolyline(polylineOptions)
        drawnCount++
    }
    return drawnCount
}

private fun buildMapDebugInfo(
    polylines: List<PolylineData>,
    fallbackPoints: List<LatLngPoint>,
    backendDrawn: Int,
    usingFallback: Boolean
): MapRenderDebug {
    val rawPoints = polylines.flatMap { it.points }
    val validPoints = rawPoints.filter { isValidCoordinate(it.latitude, it.longitude) }
    val sourcePoints = if (validPoints.isNotEmpty()) validPoints else fallbackPoints
    val firstPoint = validPoints.firstOrNull() ?: fallbackPoints.firstOrNull()
    val lastPoint = validPoints.lastOrNull() ?: fallbackPoints.lastOrNull()
    val minLat = sourcePoints.minOfOrNull { it.latitude }
    val maxLat = sourcePoints.maxOfOrNull { it.latitude }
    val minLng = sourcePoints.minOfOrNull { it.longitude }
    val maxLng = sourcePoints.maxOfOrNull { it.longitude }
    val spreadMeters = if (
        minLat != null && maxLat != null && minLng != null && maxLng != null
    ) {
        estimateDistanceMeters(minLat, minLng, maxLat, maxLng)
    } else {
        0.0
    }

    return MapRenderDebug(
        backendRawPoints = rawPoints.size,
        backendValidPoints = validPoints.size,
        backendDrawnPolylines = backendDrawn,
        fallbackPoints = fallbackPoints.size,
        usingFallback = usingFallback,
        firstPoint = firstPoint,
        lastPoint = lastPoint,
        minLatitude = minLat,
        maxLatitude = maxLat,
        minLongitude = minLng,
        maxLongitude = maxLng,
        spreadMeters = spreadMeters
    )
}

private fun estimateDistanceMeters(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
    val dLat = (lat2 - lat1) * 111_000.0
    val avgLatRad = Math.toRadians((lat1 + lat2) / 2.0)
    val dLng = (lng2 - lng1) * 111_000.0 * kotlin.math.cos(avgLatRad)
    return kotlin.math.sqrt(dLat * dLat + dLng * dLng)
}

/**
 * 使用缓存的高德兜底路线绘制折线。
 */
private fun addFallbackPolylineToMap(aMap: AMap, fallbackPoints: List<LatLngPoint>): Boolean {
    val validDistinct = fallbackPoints
        .filter { isValidCoordinate(it.latitude, it.longitude) }
        .toList()

    if (validDistinct.size < 2) return false

    val latLngList = validDistinct.map { LatLng(it.latitude, it.longitude) }
    val options = PolylineOptions()
        .addAll(latLngList)
        .width(14f)
        .color(Color.BLUE)
        .geodesic(false)
        .zIndex(10f)

    aMap.addPolyline(options)
    return true
}

/**
 * 后端路线不可用时，调用高德RouteSearch生成兜底步行路线。
 */
private fun requestAmapFallbackRoute(
    context: android.content.Context,
    markers: List<MarkerData>,
    polylines: List<PolylineData>,
    initialLatitude: Double,
    initialLongitude: Double,
    lastRequestKey: String?,
    onRequestStarted: (String) -> Unit,
    onRouteReady: (List<LatLngPoint>) -> Unit,
    onRouteFailed: () -> Unit,
    isMapAvailable: () -> Boolean
) {
    val endpoints = resolveFallbackEndpoints(markers, polylines, initialLatitude, initialLongitude)
    val start = endpoints.first
    val end = endpoints.second

    if (start == null || end == null) return

    val routeKey = buildFallbackRouteKey(start, end)
    if (routeKey == lastRequestKey) return
    onRequestStarted(routeKey)

    try {
        val routeSearch = RouteSearch(context)
        routeSearch.setRouteSearchListener(object : RouteSearch.OnRouteSearchListener {
            override fun onBusRouteSearched(result: BusRouteResult?, errorCode: Int) = Unit

            override fun onDriveRouteSearched(result: DriveRouteResult?, errorCode: Int) = Unit

            override fun onRideRouteSearched(result: RideRouteResult?, errorCode: Int) = Unit

            override fun onWalkRouteSearched(result: WalkRouteResult?, errorCode: Int) {
                if (!isMapAvailable()) return
                if (errorCode != 0) {
                    onRouteFailed()
                    return
                }

                val routePoints = result?.paths
                    ?.firstOrNull()
                    ?.steps
                    ?.flatMap { step -> step.polyline ?: emptyList() }
                    ?.map { p -> LatLngPoint(latitude = p.latitude, longitude = p.longitude) }
                    ?.filter { p -> isValidCoordinate(p.latitude, p.longitude) }
                    ?.distinctBy { p -> "${String.format("%.6f", p.latitude)},${String.format("%.6f", p.longitude)}" }
                    ?: emptyList()

                if (routePoints.size >= 2) {
                    onRouteReady(routePoints)
                } else {
                    onRouteFailed()
                }
            }
        })

        val fromAndTo = RouteSearch.FromAndTo(
            LatLonPoint(start.latitude, start.longitude),
            LatLonPoint(end.latitude, end.longitude)
        )
        val query = RouteSearch.WalkRouteQuery(fromAndTo, RouteSearch.WalkDefault)
        routeSearch.calculateWalkRouteAsyn(query)
    } catch (_: Exception) {
        onRouteFailed()
    }
}

private fun resolveFallbackEndpoints(
    markers: List<MarkerData>,
    polylines: List<PolylineData>,
    initialLatitude: Double,
    initialLongitude: Double
): Pair<LatLngPoint?, LatLngPoint?> {
    val polylineEndpoints = extractEndpointsFromPolylines(polylines)
    if (polylineEndpoints != null) {
        return polylineEndpoints
    }

    val validMarkers = markers
        .filter { isValidCoordinate(it.latitude, it.longitude) }
        .map { LatLngPoint(it.latitude, it.longitude) }

    val distinctMarkers = validMarkers
        .distinctBy { "${String.format("%.6f", it.latitude)},${String.format("%.6f", it.longitude)}" }

    return when {
        distinctMarkers.size >= 2 -> {
            Pair(distinctMarkers.first(), distinctMarkers.last())
        }
        distinctMarkers.size == 1 && isValidCoordinate(initialLatitude, initialLongitude) -> {
            Pair(
                LatLngPoint(initialLatitude, initialLongitude),
                distinctMarkers.first()
            )
        }
        else -> Pair(null, null)
    }
}

private fun extractEndpointsFromPolylines(polylines: List<PolylineData>): Pair<LatLngPoint, LatLngPoint>? {
    val allPoints = polylines
        .flatMap { it.points }
        .filter { isValidCoordinate(it.latitude, it.longitude) }
        .distinctBy { "${String.format("%.6f", it.latitude)},${String.format("%.6f", it.longitude)}" }

    if (!hasMeaningfulGeometry(allPoints)) return null

    val start = allPoints.first()
    val end = allPoints.maxByOrNull { squaredDistance(start, it) } ?: return null
    if (squaredDistance(start, end) <= 1e-10) return null
    return Pair(start, end)
}

private fun buildFallbackRouteKey(start: LatLngPoint, end: LatLngPoint): String {
    return "${String.format("%.6f", start.latitude)},${String.format("%.6f", start.longitude)}->" +
        "${String.format("%.6f", end.latitude)},${String.format("%.6f", end.longitude)}"
}

private fun hasMeaningfulGeometry(points: List<LatLngPoint>): Boolean {
    if (points.size < 2) return false
    val first = points.first()
    return points.any { squaredDistance(first, it) > 1e-10 }
}

private fun squaredDistance(a: LatLngPoint, b: LatLngPoint): Double {
    val dLat = a.latitude - b.latitude
    val dLng = a.longitude - b.longitude
    return dLat * dLat + dLng * dLng
}

private fun isValidCoordinate(latitude: Double, longitude: Double): Boolean {
    return !latitude.isNaN() && !longitude.isNaN() &&
        !latitude.isInfinite() && !longitude.isInfinite() &&
        latitude in -90.0..90.0 && longitude in -180.0..180.0
}

/**
 * 自动调整地图视野，保证路线与地点在可见范围内。
 */
private fun adjustCameraToContent(
    aMap: AMap,
    markers: List<MarkerData>,
    polylines: List<PolylineData>,
    initialLatitude: Double,
    initialLongitude: Double,
    initialZoom: Float
) {
    val routePoints = polylines
        .flatMap { it.points }
        .filter { isValidCoordinate(it.latitude, it.longitude) }
        .map { LatLng(it.latitude, it.longitude) }

    val markerPoints = markers
        .filter { isValidCoordinate(it.latitude, it.longitude) }
        .map { LatLng(it.latitude, it.longitude) }

    // 优先按路线聚焦，避免被远距离marker拉成全国/全省视图
    val points = if (routePoints.isNotEmpty()) routePoints else markerPoints

    if (points.isEmpty()) {
        val fallback = LatLng(initialLatitude, initialLongitude)
        aMap.moveCamera(
            CameraUpdateFactory.newCameraPosition(
                CameraPosition(fallback, initialZoom, 0f, 0f)
            )
        )
        return
    }

    if (points.size == 1) {
        try {
            aMap.animateCamera(CameraUpdateFactory.newLatLngZoom(points.first(), 17f))
        } catch (_: Exception) {
            aMap.moveCamera(CameraUpdateFactory.newLatLng(points.first()))
        }
        return
    }

    val minLat = points.minOf { it.latitude }
    val maxLat = points.maxOf { it.latitude }
    val minLng = points.minOf { it.longitude }
    val maxLng = points.maxOf { it.longitude }
    val spreadMeters = estimateDistanceMeters(minLat, minLng, maxLat, maxLng)

    // 小范围路线优先用固定zoom，防止newLatLngBounds把视野拉太大。
    if (spreadMeters < 80) {
        aMap.animateCamera(CameraUpdateFactory.newLatLngZoom(points.first(), 17.5f))
        return
    }
    if (spreadMeters < 300) {
        aMap.animateCamera(CameraUpdateFactory.newLatLngZoom(points.first(), 16.5f))
        return
    }
    if (spreadMeters < 1200) {
        aMap.animateCamera(CameraUpdateFactory.newLatLngZoom(points.first(), 15.5f))
        return
    }

    val boundsBuilder = LatLngBounds.Builder()
    points.forEach { boundsBuilder.include(it) }
    val bounds = boundsBuilder.build()
    try {
        // 部分设备在地图尚未完成布局时会在这里抛异常，需降级处理避免闪退。
        aMap.animateCamera(CameraUpdateFactory.newLatLngBounds(bounds, 120))
    } catch (_: Exception) {
        aMap.moveCamera(CameraUpdateFactory.newLatLngZoom(points.first(), initialZoom))
    }
}

/**
 * 标记点数据类
 */
data class MarkerData(
    val latitude: Double,
    val longitude: Double,
    val title: String = "",
    val snippet: String = "",
    val draggable: Boolean = false,
    val iconResId: Int? = null
)

/**
 * 路线数据类
 */
data class PolylineData(
    val points: List<LatLngPoint>,
    val color: Int = Color.BLUE,
    val width: Float = 10f
)

/**
 * 经纬度点
 */
data class LatLngPoint(
    val latitude: Double,
    val longitude: Double
)

/**
 * 简化的地图组件 - 仅显示地图和定位
 * 适用于快速集成场景
 */
@Composable
fun SimpleMapView(
    modifier: Modifier = Modifier,
    onMapReady: ((AMap) -> Unit)? = null
) {
    AMapComposeView(
        modifier = modifier,
        showLocation = true,
        onMapReady = onMapReady
    )
}

/**
 * 带路线的地图组件 - 为运动路线展示准备（Phase 24）
 */
@Composable
fun RouteMapView(
    modifier: Modifier = Modifier,
    routePoints: List<List<LatLngPoint>>,
    routeColors: List<Int> = listOf(Color.BLUE, Color.GREEN, Color.RED),
    onRouteSelected: ((Int) -> Unit)? = null
) {
    val polylines = routePoints.mapIndexed { index, points ->
        PolylineData(
            points = points,
            color = routeColors.getOrElse(index) { Color.BLUE },
            width = 12f
        )
    }

    AMapComposeView(
        modifier = modifier,
        showLocation = true,
        polylines = polylines
    )
}
