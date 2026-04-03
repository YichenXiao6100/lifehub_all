package com.example.lifehub.ui.screen

import android.Manifest
import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.*
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import coil.compose.AsyncImage
import com.example.lifehub.data.DishItem
import com.example.lifehub.data.UserSession
import com.example.lifehub.navigation.Screen
import com.example.lifehub.ui.components.GlassCard
import com.example.lifehub.ui.theme.*
import com.example.lifehub.viewmodel.FoodViewModel
import com.example.lifehub.viewmodel.MenuRecognitionState
import com.example.lifehub.viewmodel.RecognitionSource
import com.google.accompanist.permissions.ExperimentalPermissionsApi
import com.google.accompanist.permissions.isGranted
import com.google.accompanist.permissions.rememberPermissionState
import java.text.SimpleDateFormat
import java.util.*

private val CoralOrange = Color(0xFFFF7F50)
private val CameraCyan = Color(0xFF14D8E6)

/** 拍照识别页面 用户可以拍摄菜单照片，识别菜品并查看营养信息 */
@OptIn(ExperimentalPermissionsApi::class)
@Composable
fun CameraPage(navController: NavController) {
        val context = LocalContext.current
        val lifecycleOwner = LocalLifecycleOwner.current
        val foodViewModel: FoodViewModel = viewModel()

        // 相机权限
        val cameraPermissionState = rememberPermissionState(Manifest.permission.CAMERA)

        // 状态管理
        var capturedImageUri by remember { mutableStateOf<Uri?>(null) }
        var showPreview by remember { mutableStateOf(false) }
        // 识别状态
        val recognitionState by foodViewModel.recognitionState.collectAsState()

        // 相册选择器：选图后复用现有预览与识别流程
        val galleryLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.GetContent()
        ) { uri: Uri? ->
                if (uri != null) {
                        capturedImageUri = uri
                        showPreview = true
                }
        }

        // 相机控制器
        val cameraController = remember { CameraController(context) }

        // 获取用户ID
        val userId =
                try {
                        if (UserSession.isLoggedIn()) UserSession.getUserId() else null
                } catch (e: Exception) {
                        null
                }

        // 先加载最近一次识别结果，概览/历史页都可用
        LaunchedEffect(userId) {
                if (userId != null) {
                        foodViewModel.getLatestRecognition(userId)
                }
        }

        // 进入页面即请求权限
        LaunchedEffect(Unit) {
                if (!cameraPermissionState.status.isGranted) {
                        cameraPermissionState.launchPermissionRequest()
                }
        }

        // 显示照片预览
        if (showPreview && capturedImageUri != null) {
                ImagePreviewScreen(
                        imageUri = capturedImageUri!!,
                        onConfirm = {
                                // 端侧OCR优先、云端兜底识别菜单
                                capturedImageUri?.let { uri ->
                                        foodViewModel.recognizeMenuWithEdgeFirst(uri, context, userId)
                                        showPreview = false
                                }
                        },
                        onRetake = {
                                showPreview = false
                                capturedImageUri = null
                                foodViewModel.resetRecognitionState()
                        }
                )
                return
        }

        // 主相机界面
        Column(
                modifier = Modifier
                        .fillMaxSize()
                        .background(
                                Brush.verticalGradient(
                                        colors = listOf(Color(0xFF1C1E23), Color(0xFF111216), Color(0xFF1C1E23))
                                )
                        )
        ) {
                if (!cameraPermissionState.status.isGranted) {
                        PermissionDeniedContent(
                                onRequestPermission = {
                                        cameraPermissionState.launchPermissionRequest()
                                },
                                onBack = { navController.navigateUp() }
                        )
                } else {
                        Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                        ) {
                                IconButton(
                                        onClick = { navController.navigateUp() },
                                        modifier = Modifier
                                                .size(40.dp)
                                                .background(Color.White.copy(alpha = 0.14f), CircleShape)
                                ) {
                                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回", tint = Color.White)
                                }

                                Column(
                                        modifier = Modifier.weight(1f),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                        Text("AI拍照识别菜单", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                                        Text(
                                                "端侧优先 · 云端兜底",
                                                color = Color.White.copy(alpha = 0.72f),
                                                fontSize = 12.sp
                                        )
                                }

                                Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = CameraCyan.copy(alpha = 0.2f)
                                ) {
                                        Row(
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                                Icon(
                                                        Icons.Default.AutoAwesome,
                                                        contentDescription = null,
                                                        tint = CameraCyan,
                                                        modifier = Modifier.size(14.dp)
                                                )
                                                Text("AI", color = CameraCyan, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                        }
                                }
                        }

                // 相机预览区域
                GlassCard(
                        modifier = Modifier.fillMaxWidth().weight(1f).padding(horizontal = 16.dp, vertical = 8.dp),
                        shape = RoundedCornerShape(8.dp),
                        elevation = 0.dp
                ) {
                Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                ) {
                        // 相机预览
                        CameraPreview(
                                controller = cameraController,
                                modifier = Modifier.fillMaxSize()
                        )

                        // 取景框
                        Box(
                                modifier =
                                        Modifier.size(280.dp, 200.dp)
                                                .border(
                                                        width = 2.dp,
                                                        color = CameraCyan,
                                                        shape = RoundedCornerShape(12.dp)
                                                )
                        ) {
                                CornerMarker(Alignment.TopStart)
                                CornerMarker(Alignment.TopEnd)
                                CornerMarker(Alignment.BottomStart)
                                CornerMarker(Alignment.BottomEnd)
                        }

                        // 提示文字
                        Box(
                                modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .fillMaxWidth()
                                        .height(86.dp)
                                        .background(
                                                Brush.verticalGradient(
                                                        colors = listOf(
                                                                Color.Transparent,
                                                                Color.Black.copy(alpha = 0.55f)
                                                        )
                                                )
                                        )
                        )

                        Text(
                                text = "俯拍且距离20CM左右，识别更准哦",
                                color = Color.White,
                                fontSize = 13.sp,
                                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 18.dp)
                        )
                }
                }

                Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 40.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                ) {
                        Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.clickable {
                                        galleryLauncher.launch("image/*")
                                }
                        ) {
                                Box(
                                        modifier = Modifier
                                                .size(42.dp)
                                                .clip(CircleShape)
                                                .background(Color.White.copy(alpha = 0.14f)),
                                        contentAlignment = Alignment.Center
                                ) {
                                        Icon(Icons.Default.PhotoLibrary, contentDescription = null, tint = Color.White, modifier = Modifier.size(22.dp))
                                }
                                Text("相册", color = Color.White, fontSize = 12.sp)
                        }

                        Box(
                                modifier = Modifier
                                        .size(78.dp)
                                        .clip(CircleShape)
                                        .background(CameraCyan)
                                        .clickable {
                                                cameraController.takePicture(context) { uri ->
                                                        capturedImageUri = uri
                                                        showPreview = true
                                                }
                                        },
                                contentAlignment = Alignment.Center
                        ) {
                                Icon(Icons.Default.CameraAlt, contentDescription = "拍照", tint = Color.White, modifier = Modifier.size(32.dp))
                        }

                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Box(
                                        modifier = Modifier
                                                .size(42.dp)
                                                .clip(CircleShape)
                                                .background(Color.White.copy(alpha = 0.14f)),
                                        contentAlignment = Alignment.Center
                                ) {
                                        Icon(Icons.Default.Tune, contentDescription = null, tint = Color.White, modifier = Modifier.size(22.dp))
                                }
                                Text("识别模式", color = Color.White.copy(alpha = 0.75f), fontSize = 12.sp)
                        }
                }

                // 识别结果区域
                GlassCard(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                        shape = RoundedCornerShape(18.dp),
                        elevation = 0.dp
                ) {
                        Column(modifier = Modifier.padding(24.dp)) {
                                Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                ) {
                                        Text(
                                                text = "识别结果",
                                                fontSize = 20.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = Color.Black
                                        )
                                        if (recognitionState is MenuRecognitionState.Success &&
                                                        userId != null
                                        ) {
                                                val successState = recognitionState as MenuRecognitionState.Success
                                                Row(
                                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                        verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                        // 识别来源标识
                                                        Surface(
                                                                shape = RoundedCornerShape(12.dp),
                                                                color = if (successState.source == RecognitionSource.EDGE)
                                                                        Color(0xFFDCFCE7) else Color(0xFFDBEAFE)
                                                        ) {
                                                                Row(
                                                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                                                        verticalAlignment = Alignment.CenterVertically,
                                                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                                ) {
                                                                        Icon(
                                                                                imageVector = if (successState.source == RecognitionSource.EDGE)
                                                                                        Icons.Default.PhoneAndroid else Icons.Default.Cloud,
                                                                                contentDescription = null,
                                                                                modifier = Modifier.size(12.dp),
                                                                                tint = if (successState.source == RecognitionSource.EDGE)
                                                                                        Color(0xFF16A34A) else Color(0xFF2563EB)
                                                                        )
                                                                        Text(
                                                                                text = successState.source.displayName,
                                                                                fontSize = 10.sp,
                                                                                color = if (successState.source == RecognitionSource.EDGE)
                                                                                        Color(0xFF16A34A) else Color(0xFF2563EB)
                                                                        )
                                                                }
                                                        }
                                                        Text(
                                                                text = "共${successState.dishes.size}道",
                                                                fontSize = 12.sp,
                                                                color = Color(0xFFC4CAD4)
                                                        )
                                                }
                                        }
                                }

                                Spacer(modifier = Modifier.height(12.dp))

                                val resultContentModifier =
                                        Modifier.fillMaxWidth().heightIn(min = 120.dp)

                                // 根据识别状态显示不同内容
                                // 如果没有用户，不显示任何识别结果
                                when (val state = recognitionState) {
                                        is MenuRecognitionState.Loading -> {
                                                Box(
                                                        modifier = resultContentModifier,
                                                        contentAlignment = Alignment.Center
                                                ) {
                                                        Column(
                                                                horizontalAlignment =
                                                                        Alignment
                                                                                .CenterHorizontally,
                                                                verticalArrangement =
                                                                        Arrangement.Center
                                                        ) {
                                                                CircularProgressIndicator(
                                                                        color = CoralOrange,
                                                                        modifier =
                                                                                Modifier.size(48.dp)
                                                                )
                                                                Spacer(
                                                                        modifier =
                                                                                Modifier.height(
                                                                                        16.dp
                                                                                )
                                                                )
                                                                Text(
                                                                        text = "正在识别菜单...",
                                                                        color = Color(0xFFC4CAD4),
                                                                        fontSize = 14.sp
                                                                )
                                                                Spacer(
                                                                        modifier =
                                                                                Modifier.height(
                                                                                        8.dp
                                                                                )
                                                                )
                                                                Text(
                                                                        text =
                                                                                "AI正在分析菜品，可能需要较长时间，请耐心等待",
                                                                        color = Color(0xFFC4CAD4),
                                                                        fontSize = 12.sp
                                                                )
                                                        }
                                                }
                                        }
                                        is MenuRecognitionState.Success -> {
                                                // 只有在有用户时才显示识别结果
                                                if (userId != null && state.dishes.isNotEmpty()) {
                                                        LazyColumn(
                                                                modifier = resultContentModifier,
                                                                verticalArrangement =
                                                                        Arrangement.spacedBy(10.dp)
                                                        ) {
                                                                items(state.dishes) { dish ->
                                                                        DishItemCard(
                                                                                dish = dish,
                                                                                onClick = {
                                                                                        navController
                                                                                                .navigate(
                                                                                                        Screen.NutritionDetail
                                                                                                                .createRoute(
                                                                                                                        dish.name
                                                                                                                )
                                                                                                )
                                                                                }
                                                                        )
                                                                }
                                                        }
                                                } else if (userId == null) {
                                                        // 没有用户时显示提示
                                                        Box(
                                                                modifier = resultContentModifier,
                                                                contentAlignment = Alignment.Center
                                                        ) {
                                                                RecognitionEmptyState(
                                                                        icon = Icons.Default.PersonOutline,
                                                                        title = "登录后可保存识别结果",
                                                                        subtitle = "未登录状态下仅本地展示，建议先登录再识别",
                                                                        accentColor = CoralOrange,
                                                                        actionText = "去登录",
                                                                        onAction = {
                                                                                navController.navigate(Screen.Login.route)
                                                                        }
                                                                )
                                                        }
                                                } else {
                                                        Box(
                                                                modifier = resultContentModifier,
                                                                contentAlignment = Alignment.Center
                                                        ) {
                                                                RecognitionEmptyState(
                                                                        icon = Icons.Default.SearchOff,
                                                                        title = "无识别结果",
                                                                        subtitle = "本次未识别到菜品，请调整角度或光线后重试",
                                                                        accentColor = CameraCyan,
                                                                        actionText = "重新识别",
                                                                        onAction = {
                                                                                foodViewModel.resetRecognitionState()
                                                                        }
                                                                )
                                                        }
                                                }
                                        }
                                        is MenuRecognitionState.Error -> {
                                                Box(
                                                        modifier = resultContentModifier,
                                                        contentAlignment = Alignment.Center
                                                ) {
                                                        Column(
                                                                horizontalAlignment =
                                                                        Alignment
                                                                                .CenterHorizontally,
                                                                verticalArrangement =
                                                                        Arrangement.Center
                                                        ) {
                                                                Icon(
                                                                        Icons.Default.ErrorOutline,
                                                                        contentDescription = null,
                                                                        tint = Color(0xFFEF4444),
                                                                        modifier =
                                                                                Modifier.size(48.dp)
                                                                )
                                                                Spacer(
                                                                        modifier =
                                                                                Modifier.height(
                                                                                        16.dp
                                                                                )
                                                                )
                                                                Text(
                                                                        text = state.message,
                                                                        color = Color(0xFFEF4444),
                                                                        fontSize = 14.sp
                                                                )
                                                                Spacer(
                                                                        modifier =
                                                                                Modifier.height(
                                                                                        16.dp
                                                                                )
                                                                )
                                                                Button(
                                                                        onClick = {
                                                                                foodViewModel
                                                                                        .resetRecognitionState()
                                                                        },
                                                                        colors =
                                                                                ButtonDefaults
                                                                                        .buttonColors(
                                                                                                containerColor =
                                                                                                        CoralOrange
                                                                                        )
                                                                ) {
                                                                        Text(
                                                                                "重试",
                                                                                color = Color.White
                                                                        )
                                                                }
                                                        }
                                                }
                                        }
                                        else -> {
                                                // 没有用户时显示提示，有用户时显示默认提示
                                                Box(
                                                        modifier = resultContentModifier,
                                                        contentAlignment = Alignment.Center
                                                ) {
                                                        if (userId == null) {
                                                                RecognitionEmptyState(
                                                                        icon = Icons.Default.PersonOutline,
                                                                        title = "登录后可保存识别结果",
                                                                        subtitle = "点击上方拍照按钮开始识别，记录将自动同步",
                                                                        accentColor = CoralOrange,
                                                                        actionText = "去登录",
                                                                        onAction = {
                                                                                navController.navigate(Screen.Login.route)
                                                                        }
                                                                )
                                                        } else {
                                                                RecognitionEmptyState(
                                                                        icon = Icons.Default.ImageSearch,
                                                                        title = "无识别结果",
                                                                        subtitle = "点击下方拍照按钮开始识别菜单",
                                                                        accentColor = CameraCyan
                                                                )
                                                        }
                                                }
                                        }
                                }
                        }
                }
                }
        }

        // 初始化相机
        LaunchedEffect(cameraPermissionState.status.isGranted) {
                if (cameraPermissionState.status.isGranted) {
                        cameraController.startCamera(lifecycleOwner)
                }
        }

        // 清理资源
        DisposableEffect(Unit) { onDispose { cameraController.release() } }
}

@Composable
private fun RecognitionEmptyState(
        icon: ImageVector,
        title: String,
        subtitle: String,
        accentColor: Color,
        actionText: String? = null,
        onAction: (() -> Unit)? = null
) {
        Surface(
                shape = RoundedCornerShape(14.dp),
                color = accentColor.copy(alpha = 0.1f),
                border = androidx.compose.foundation.BorderStroke(
                        1.dp,
                        accentColor.copy(alpha = 0.28f)
                )
        ) {
                Column(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                        Box(
                                modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(accentColor.copy(alpha = 0.18f)),
                                contentAlignment = Alignment.Center
                        ) {
                                Icon(icon, contentDescription = null, tint = accentColor, modifier = Modifier.size(20.dp))
                        }
                        Text(title, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF374151))
                        Text(subtitle, fontSize = 12.sp, color = Color(0xFF6B7280))
                        if (!actionText.isNullOrBlank() && onAction != null) {
                                TextButton(onClick = onAction) {
                                        Text(actionText, color = accentColor, fontWeight = FontWeight.SemiBold)
                                }
                        }
                }
        }
}

@Composable
private fun FoodOverviewPanel(
        navController: NavController,
        userId: Int?,
        recognitionState: MenuRecognitionState,
        onGoCapture: () -> Unit
) {
        Column(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                GlassCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp), elevation = 10.dp) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text("今日饮食中心", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                                Text("先查看今日摄入，再拍照补充记录，流程更清晰。", fontSize = 12.sp, color = TextSecondary)
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Button(onClick = { navController.navigate(Screen.TodayDietRecords.route) }, modifier = Modifier.weight(1f)) {
                                                Text("今日记录")
                                        }
                                        OutlinedButton(onClick = { navController.navigate(Screen.AllDietRecords.route) }, modifier = Modifier.weight(1f)) {
                                                Text("全部记录")
                                        }
                                }
                        }
                }
                GlassCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), elevation = 8.dp, onClick = onGoCapture) {
                        Row(
                                modifier = Modifier.fillMaxWidth().padding(14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                        ) {
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Default.CameraAlt, contentDescription = null, tint = FreshBlue)
                                        Text("去拍照识别", fontWeight = FontWeight.Medium, color = TextPrimary)
                                }
                                Icon(Icons.Default.ChevronRight, contentDescription = null, tint = TextSecondary)
                        }
                }
                if (recognitionState is MenuRecognitionState.Success && userId != null) {
                        GlassCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), elevation = 8.dp) {
                                Text(
                                        text = "最近一次识别：${recognitionState.dishes.size} 道菜",
                                        modifier = Modifier.padding(14.dp),
                                        color = TextSecondary,
                                        fontSize = 12.sp
                                )
                        }
                }
        }
}

@Composable
private fun FoodHistoryPanel(
        navController: NavController,
        userId: Int?,
        recognitionState: MenuRecognitionState,
        onGoCapture: () -> Unit
) {
        Column(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                GlassCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp), elevation = 10.dp) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("识别历史", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                                Text("可查看所有记录并回看识别结果。", fontSize = 12.sp, color = TextSecondary)
                                Button(onClick = { navController.navigate(Screen.AllDietRecords.route) }) {
                                        Text("查看全部饮食记录")
                                }
                        }
                }
                when {
                        userId == null -> {
                                GlassCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), elevation = 8.dp) {
                                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                                Text("登录后可同步云端历史", color = TextSecondary, fontSize = 12.sp)
                                                TextButton(onClick = { navController.navigate(Screen.Login.route) }) { Text("去登录") }
                                        }
                                }
                        }
                        recognitionState is MenuRecognitionState.Success && recognitionState.dishes.isNotEmpty() -> {
                                GlassCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), elevation = 8.dp) {
                                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                                Text("最近识别菜品", fontWeight = FontWeight.Medium, color = TextPrimary)
                                                recognitionState.dishes.take(3).forEach { dish ->
                                                        Text("• ${dish.name}", color = TextSecondary, fontSize = 12.sp)
                                                }
                                        }
                                }
                        }
                        else -> {
                                GlassCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), elevation = 8.dp, onClick = onGoCapture) {
                                        Text("暂无识别历史，去拍照开始记录", modifier = Modifier.padding(14.dp), color = TextSecondary, fontSize = 12.sp)
                                }
                        }
                }
        }
}

/** 相机预览组件 */
@Composable
fun CameraPreview(controller: CameraController, modifier: Modifier = Modifier) {
        AndroidView(
                factory = { context ->
                        PreviewView(context).apply { controller.previewView = this }
                },
                modifier = modifier
        )
}

/** 相机控制器 */
class CameraController(private val context: Context) {
        private var cameraProvider: ProcessCameraProvider? = null
        private var imageCapture: ImageCapture? = null
        var previewView: PreviewView? = null
                set(value) {
                        field = value
                        value?.let { startPreview(it) }
                }

        private fun startPreview(previewView: PreviewView) {
                val cameraProviderFuture = ProcessCameraProvider.getInstance(context)

                cameraProviderFuture.addListener(
                        {
                                val provider = cameraProviderFuture.get()
                                cameraProvider = provider

                                val preview =
                                        Preview.Builder().build().also {
                                                it.setSurfaceProvider(previewView.surfaceProvider)
                                        }

                                imageCapture =
                                        ImageCapture.Builder()
                                                .setCaptureMode(
                                                        ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY
                                                )
                                                .build()

                                val cameraSelector = CameraSelector.DEFAULT_BACK_CAMERA

                                try {
                                        provider.unbindAll()
                                        provider.bindToLifecycle(
                                                previewView.context as
                                                        androidx.lifecycle.LifecycleOwner,
                                                cameraSelector,
                                                preview,
                                                imageCapture
                                        )
                                } catch (e: Exception) {
                                        e.printStackTrace()
                                }
                        },
                        ContextCompat.getMainExecutor(context)
                )
        }

        fun startCamera(lifecycleOwner: androidx.lifecycle.LifecycleOwner) {
                previewView?.let { startPreview(it) }
        }

        fun takePicture(context: Context, onImageSaved: (Uri) -> Unit) {
                val imageCapture = imageCapture ?: return

                val name =
                        SimpleDateFormat("yyyy-MM-dd-HH-mm-ss-SSS", Locale.US)
                                .format(System.currentTimeMillis())
                val contentValues =
                        android.content.ContentValues().apply {
                                put(android.provider.MediaStore.MediaColumns.DISPLAY_NAME, name)
                                put(
                                        android.provider.MediaStore.MediaColumns.MIME_TYPE,
                                        "image/jpeg"
                                )
                        }

                val outputFileOptions =
                        ImageCapture.OutputFileOptions.Builder(
                                        context.contentResolver,
                                        android.provider.MediaStore.Images.Media
                                                .EXTERNAL_CONTENT_URI,
                                        contentValues
                                )
                                .build()

                imageCapture.takePicture(
                        outputFileOptions,
                        ContextCompat.getMainExecutor(context),
                        object : ImageCapture.OnImageSavedCallback {
                                override fun onImageSaved(output: ImageCapture.OutputFileResults) {
                                        output.savedUri?.let { onImageSaved(it) }
                                }

                                override fun onError(exception: ImageCaptureException) {
                                        exception.printStackTrace()
                                }
                        }
                )
        }

        fun release() {
                cameraProvider?.unbindAll()
        }
}

/** 照片预览界面 */
@Composable
fun ImagePreviewScreen(imageUri: Uri, onConfirm: () -> Unit, onRetake: () -> Unit) {
        Column(modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.92f))) {
                // 顶部操作栏
                Row(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                ) {
                        IconButton(
                                onClick = onRetake,
                                modifier =
                                        Modifier.background(
                                                Color.White.copy(alpha = 0.2f),
                                                CircleShape
                                        )
                        ) {
                                Icon(
                                        Icons.Default.Close,
                                        contentDescription = "重拍",
                                        tint = Color.White
                                )
                        }
                }

                // 照片预览
                Box(
                        modifier = Modifier.fillMaxSize().weight(1f),
                        contentAlignment = Alignment.Center
                ) {
                        AsyncImage(
                                model = imageUri,
                                contentDescription = "预览",
                                modifier = Modifier.fillMaxSize()
                        )
                }

                // 底部按钮
                Row(
                        modifier = Modifier.fillMaxWidth().padding(24.dp),
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                        Button(
                                onClick = onRetake,
                                modifier = Modifier.weight(1f),
                                colors =
                                        ButtonDefaults.buttonColors(
                                                containerColor = Color.White.copy(alpha = 0.18f)
                                        )
                        ) { Text("重拍", color = Color.White) }

                        Button(
                                onClick = onConfirm,
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.buttonColors(containerColor = FreshBlue)
                        ) { Text("确认", color = Color.White) }
                }
        }
}

/** 权限被拒绝时的界面 */
@Composable
fun PermissionDeniedContent(onRequestPermission: () -> Unit, onBack: () -> Unit) {
        Column(
                modifier = Modifier.fillMaxSize().background(HomeBackgroundGradient).padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
        ) {
                Icon(
                        Icons.Default.CameraAlt,
                        contentDescription = null,
                        modifier = Modifier.size(64.dp),
                        tint = Color.White.copy(alpha = 0.6f)
                )

                Spacer(modifier = Modifier.height(24.dp))

                Text(
                        text = "需要相机权限",
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary
                )

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                        text = "请允许应用访问相机以拍摄菜单照片",
                        fontSize = 14.sp,
                        color = TextSecondary
                )

                Spacer(modifier = Modifier.height(32.dp))

                Button(
                        onClick = onRequestPermission,
                        colors = ButtonDefaults.buttonColors(containerColor = FreshBlue)
                ) { Text("授予权限", color = Color.White) }

                Spacer(modifier = Modifier.height(16.dp))

                TextButton(onClick = onBack) { Text("返回", color = TextSecondary) }
        }
}

/** 取景框角标组件 */
@Composable
fun BoxScope.CornerMarker(alignment: Alignment) {
        val cornerRadius = 4.dp
        val shape =
                when (alignment) {
                        Alignment.TopStart -> RoundedCornerShape(topStart = cornerRadius)
                        Alignment.TopEnd -> RoundedCornerShape(topEnd = cornerRadius)
                        Alignment.BottomStart -> RoundedCornerShape(bottomStart = cornerRadius)
                        Alignment.BottomEnd -> RoundedCornerShape(bottomEnd = cornerRadius)
                        else -> RoundedCornerShape(0.dp)
                }

        Box(
                modifier =
                        Modifier.align(alignment)
                                .size(24.dp)
                                .border(width = 4.dp, color = CameraCyan, shape = shape)
        )
}

/** 菜品卡片组件 */
@Composable
fun DishItemCard(dish: DishItem, onClick: () -> Unit) {
        val icon =
                when {
                        dish.name.contains("鱼") -> Icons.Default.SetMeal
                        dish.name.contains("菜") || dish.name.contains("豆") -> Icons.Default.Eco
                        dish.name.contains("牛") || dish.name.contains("肉") -> Icons.Default.LocalFireDepartment
                        else -> Icons.Default.Restaurant
                }
        GlassCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                elevation = 6.dp,
                onClick = onClick
        ) {
                Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                ) {
                        Box(
                                modifier =
                                        Modifier.size(48.dp)
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(
                                                        if (dish.isRecommended) Color(0xFFD1FAE5)
                                                        else Color(0xFFFED7AA)
                                                ),
                                contentAlignment = Alignment.Center
                        ) {
                                Icon(
                                        imageVector = icon,
                                        contentDescription = null,
                                        tint = if (dish.isRecommended) Color(0xFF059669) else Color(0xFFD97706),
                                        modifier = Modifier.size(24.dp)
                                )
                        }

                        Spacer(modifier = Modifier.width(16.dp))

                        Column(modifier = Modifier.weight(1f)) {
                                Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                        Text(
                                                text = dish.name,
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = Color(0xFF1F2937)
                                        )
                                        Surface(
                                                shape = RoundedCornerShape(12.dp),
                                                color =
                                                        if (dish.isRecommended) Color(0xFFD1FAE5)
                                                        else Color(0xFFFEF3C7)
                                        ) {
                                                Text(
                                                        text =
                                                                if (dish.isRecommended)
                                                                        dish.reason ?: "推荐"
                                                                else dish.reason ?: "注意",
                                                        fontSize = 10.sp,
                                                        color =
                                                                if (dish.isRecommended)
                                                                        Color(0xFF059669)
                                                                else Color(0xFFD97706),
                                                        modifier =
                                                                Modifier.padding(
                                                                        horizontal = 8.dp,
                                                                        vertical = 2.dp
                                                                )
                                                )
                                        }
                                }

                                Spacer(modifier = Modifier.height(4.dp))

                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text(
                                                text = "${dish.calories.toInt()}kcal",
                                                fontSize = 10.sp,
                                                color = Color(0xFF9CA3AF)
                                        )
                                        Text(
                                                text = "• 蛋白质 ${dish.protein.toInt()}g",
                                                fontSize = 10.sp,
                                                color = Color(0xFF9CA3AF)
                                        )
                                }
                        }
                }
        }
}
