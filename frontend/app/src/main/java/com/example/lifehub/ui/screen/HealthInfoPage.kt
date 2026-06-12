package com.example.lifehub.ui.screen

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.MonitorWeight
import androidx.compose.material.icons.filled.Scale
import androidx.compose.material.icons.filled.Straighten
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import com.example.lifehub.data.UserSession
import com.example.lifehub.ui.components.AllergenSelectorDialog
import com.example.lifehub.viewmodel.UpdatePreferencesState
import com.example.lifehub.viewmodel.UserPreferencesState
import com.example.lifehub.viewmodel.UserViewModel

private val InfoBackground = Color(0xFFF1F4F7)
private val InfoCard = Color(0xFFFFFFFF)
private val InfoTitle = Color(0xFF1F2A37)
private val InfoSub = Color(0xFF8C99A8)
private val InfoAccent = Color(0xFF2C7FBF)
private val InfoAccentSoft = Color(0xFFE7F0FA)
private val InfoDivider = Color(0xFFEEF2F5)

@Composable
fun HealthInfoPage(
    navController: NavController,
    viewModel: UserViewModel = viewModel()
) {
    val context = LocalContext.current
    UserSession.init(context)

    val userId = remember { UserSession.getUserId() }
    val preferencesState by viewModel.userPreferencesState.collectAsState()
    val updateState by viewModel.updatePreferencesState.collectAsState()

    var healthGoal by remember { mutableStateOf("") }
    var allergensList by remember { mutableStateOf(listOf<String>()) }
    var travelPreference by remember { mutableStateOf("") }
    var dailyBudget by remember { mutableStateOf("") }
    var height by remember { mutableStateOf("") }
    var weight by remember { mutableStateOf("") }
    var age by remember { mutableStateOf("") }
    var gender by remember { mutableStateOf("") }

    var showGoalDialog by remember { mutableStateOf(false) }
    var showAllergenDialog by remember { mutableStateOf(false) }
    var showTravelDialog by remember { mutableStateOf(false) }
    var showBudgetDialog by remember { mutableStateOf(false) }
    var showWeightDialog by remember { mutableStateOf(false) }
    var showHeightDialog by remember { mutableStateOf(false) }
    var showAgeDialog by remember { mutableStateOf(false) }
    var showGenderDialog by remember { mutableStateOf(false) }

    LaunchedEffect(userId) {
        if (userId != null) {
            viewModel.getUserPreferences(userId)
        }
    }

    LaunchedEffect(preferencesState) {
        val data = (preferencesState as? UserPreferencesState.Success)?.data ?: return@LaunchedEffect
        healthGoal = data.healthGoal.orEmpty()
        allergensList = data.allergens ?: listOf()
        travelPreference = data.travelPreference.orEmpty()
        dailyBudget = data.dailyBudget?.toString().orEmpty()
        height = data.height?.toString().orEmpty()
        weight = data.weight?.toString().orEmpty()
        age = data.age?.toString().orEmpty()
        gender = data.gender.orEmpty()
    }

    LaunchedEffect(updateState) {
        when (val state = updateState) {
            is UpdatePreferencesState.Success -> {
                Toast.makeText(context, "健康信息已保存", Toast.LENGTH_SHORT).show()
                navController.popBackStack()
            }
            is UpdatePreferencesState.Error -> {
                Toast.makeText(context, state.message, Toast.LENGTH_SHORT).show()
            }
            else -> Unit
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(InfoBackground)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            IconButton(onClick = { navController.popBackStack() }) {
                Icon(Icons.Default.ArrowBack, contentDescription = "返回", tint = InfoTitle)
            }
            Text("详细身体数据", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = InfoTitle)
        }

        Spacer(modifier = Modifier.height(12.dp))

        BodyOverviewCard(weight = weight, height = height, age = age, gender = gender)

        Spacer(modifier = Modifier.height(12.dp))

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = InfoCard),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
        ) {
            Column(modifier = Modifier.padding(vertical = 4.dp)) {
                SettingRow(
                    icon = Icons.Default.Flag,
                    iconTint = Color(0xFF3D8F6F),
                    title = "健康目标",
                    value = healthGoalDisplay(healthGoal),
                    onClick = { showGoalDialog = true }
                )
                SectionDivider()
                SettingRow(
                    icon = Icons.Default.Warning,
                    iconTint = Color(0xFFCE6C52),
                    title = "过敏原档案",
                    value = if (allergensList.isEmpty()) "未设置" else allergensList.joinToString("、"),
                    onClick = { showAllergenDialog = true }
                )
                SectionDivider()
                SettingRow(
                    icon = Icons.Default.DirectionsCar,
                    iconTint = Color(0xFF4D6FA4),
                    title = "运动偏好",
                    value = travelModeDisplay(travelPreference),
                    onClick = { showTravelDialog = true }
                )
                SectionDivider()
                SettingRow(
                    icon = Icons.Default.MonitorWeight,
                    iconTint = Color(0xFF7C5FA9),
                    title = "每日预算",
                    value = if (dailyBudget.isBlank()) "未设置" else "¥$dailyBudget",
                    onClick = { showBudgetDialog = true }
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Card(
            modifier = Modifier.fillMaxWidth()
                ,
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = InfoCard),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
        ) {
            Column(modifier = Modifier.padding(vertical = 4.dp)) {
                SettingRow(
                    icon = Icons.Default.Scale,
                    iconTint = Color(0xFF3D8F6F),
                    title = "体重",
                    value = if (weight.isBlank()) "未设置" else "${weight}kg",
                    onClick = { showWeightDialog = true }
                )
                SectionDivider()
                SettingRow(
                    icon = Icons.Default.Straighten,
                    iconTint = Color(0xFF4D6FA4),
                    title = "身高",
                    value = if (height.isBlank()) "未设置" else "${height}cm",
                    onClick = { showHeightDialog = true }
                )
                SectionDivider()
                SettingRow(
                    icon = Icons.Default.FitnessCenter,
                    iconTint = Color(0xFFCE6C52),
                    title = "年龄",
                    value = if (age.isBlank()) "未设置" else "${age}岁",
                    onClick = { showAgeDialog = true }
                )
                SectionDivider()
                SettingRow(
                    icon = Icons.Default.ArrowBack,
                    iconTint = Color(0xFF7C5FA9),
                    title = "性别",
                    value = genderDisplay(gender),
                    onClick = { showGenderDialog = true }
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        Button(
            onClick = {
                val currentUserId = userId ?: return@Button
                viewModel.updatePreferences(
                    userId = currentUserId,
                    healthGoal = healthGoal.ifBlank { null },
                    allergens = allergensList.takeIf { it.isNotEmpty() },
                    travelPreference = travelPreference.ifBlank { null },
                    dailyBudget = dailyBudget.toIntOrNull(),
                    weight = weight.toDoubleOrNull(),
                    height = height.toDoubleOrNull(),
                    age = age.toIntOrNull(),
                    gender = gender.ifBlank { null }
                )
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(containerColor = InfoAccent)
        ) {
            Text("保存", color = Color.White, fontWeight = FontWeight.SemiBold)
        }

        Spacer(modifier = Modifier.height(90.dp))
    }

    if (showGoalDialog) {
        SingleChoiceDialog(
            title = "选择健康目标",
            options = listOf(
                "balanced" to "均衡模式",
                "reduce_fat" to "减脂模式",
                "gain_muscle" to "增肌模式",
                "control_sugar" to "控糖模式"
            ),
            selectedValue = if (healthGoal.isBlank()) "balanced" else healthGoal,
            onDismiss = { showGoalDialog = false },
            onConfirm = {
                healthGoal = it
                showGoalDialog = false
            }
        )
    }

    if (showAllergenDialog) {
        AllergenSelectorDialog(
            currentAllergens = allergensList,
            onDismiss = { showAllergenDialog = false },
            onConfirm = { selected ->
                allergensList = selected
                showAllergenDialog = false
            }
        )
    }

    if (showTravelDialog) {
        SingleChoiceDialog(
            title = "选择运动偏好",
            options = listOf(
                "self_driving" to "自驾",
                "public_transport" to "公共交通",
                "walking" to "步行"
            ),
            selectedValue = if (travelPreference.isBlank()) "self_driving" else travelPreference,
            onDismiss = { showTravelDialog = false },
            onConfirm = {
                travelPreference = it
                showTravelDialog = false
            }
        )
    }

    if (showBudgetDialog) {
        NumberInputDialog(
            title = "设置每日预算",
            unit = "元",
            currentValue = dailyBudget,
            onDismiss = { showBudgetDialog = false },
            onConfirm = {
                dailyBudget = it
                showBudgetDialog = false
            }
        )
    }

    if (showWeightDialog) {
        NumberInputDialog(
            title = "设置体重",
            unit = "kg",
            currentValue = weight,
            onDismiss = { showWeightDialog = false },
            onConfirm = {
                weight = it
                showWeightDialog = false
            }
        )
    }

    if (showHeightDialog) {
        NumberInputDialog(
            title = "设置身高",
            unit = "cm",
            currentValue = height,
            onDismiss = { showHeightDialog = false },
            onConfirm = {
                height = it
                showHeightDialog = false
            }
        )
    }

    if (showAgeDialog) {
        NumberInputDialog(
            title = "设置年龄",
            unit = "岁",
            currentValue = age,
            onDismiss = { showAgeDialog = false },
            onConfirm = {
                age = it
                showAgeDialog = false
            }
        )
    }

    if (showGenderDialog) {
        SingleChoiceDialog(
            title = "选择性别",
            options = listOf(
                "male" to "男",
                "female" to "女",
                "other" to "其他"
            ),
            selectedValue = if (gender.isBlank()) "other" else gender,
            onDismiss = { showGenderDialog = false },
            onConfirm = {
                gender = it
                showGenderDialog = false
            }
        )
    }
}

@Composable
private fun BodyOverviewCard(
    weight: String,
    height: String,
    age: String,
    gender: String
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = InfoCard),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(text = "身体概览", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = InfoTitle)
            Text(text = "可在下方分组中编辑详细参数", fontSize = 12.sp, color = InfoSub)
            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OverviewBadge(label = "体重", value = if (weight.isBlank()) "--" else "${weight}kg", modifier = Modifier.weight(1f))
                OverviewBadge(label = "身高", value = if (height.isBlank()) "--" else "${height}cm", modifier = Modifier.weight(1f))
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OverviewBadge(label = "年龄", value = if (age.isBlank()) "--" else "${age}岁", modifier = Modifier.weight(1f))
                OverviewBadge(label = "性别", value = genderDisplay(gender), modifier = Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun OverviewBadge(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        color = InfoAccentSoft,
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp)) {
            Text(text = label, fontSize = 11.sp, color = InfoSub)
            Spacer(modifier = Modifier.height(3.dp))
            Text(text = value, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = InfoTitle)
        }
    }
}

@Composable
private fun SettingRow(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    value: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Surface(
                shape = CircleShape,
                color = iconTint.copy(alpha = 0.16f),
                modifier = Modifier.size(30.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(16.dp))
                }
            }
            Text(text = title, fontSize = 14.sp, color = InfoTitle)
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(text = value, fontSize = 12.sp, color = InfoSub)
            Icon(Icons.Default.ChevronRight, contentDescription = null, tint = InfoSub, modifier = Modifier.size(16.dp))
        }
    }
}

@Composable
private fun SectionDivider() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(InfoDivider)
    )
}

@Composable
private fun SingleChoiceDialog(
    title: String,
    options: List<Pair<String, String>>,
    selectedValue: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                options.forEach { (value, label) ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onConfirm(value) }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(selected = selectedValue == value, onClick = { onConfirm(value) })
                        Text(text = label)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("取消") } }
    )
}

@Composable
private fun NumberInputDialog(
    title: String,
    unit: String,
    currentValue: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var tempValue by remember { mutableStateOf(currentValue) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = tempValue,
                onValueChange = { tempValue = it },
                label = { Text("请输入$unit") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp)
            )
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(tempValue.trim()) }) {
                Text("确定")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } }
    )
}

private fun healthGoalDisplay(goal: String): String {
    return when (goal) {
        "reduce_fat" -> "减脂模式"
        "gain_muscle" -> "增肌模式"
        "control_sugar" -> "控糖模式"
        "balanced" -> "均衡模式"
        else -> "未设置"
    }
}

private fun travelModeDisplay(mode: String): String {
    return when (mode) {
        "self_driving" -> "自驾"
        "public_transport" -> "公共交通"
        "walking" -> "步行"
        else -> "未设置"
    }
}

private fun genderDisplay(gender: String): String {
    return when (gender.lowercase()) {
        "male" -> "男"
        "female" -> "女"
        "other" -> "其他"
        else -> "未设置"
    }
}
