package com.example.lifehub.ui.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import com.example.lifehub.data.DietRecord
import com.example.lifehub.data.UserSession
import com.example.lifehub.ui.theme.BackgroundBeige
import com.example.lifehub.ui.theme.BackgroundGradientStart
import com.example.lifehub.ui.theme.CarbsColor
import com.example.lifehub.ui.theme.ErrorRed
import com.example.lifehub.ui.theme.ForestGreen
import com.example.lifehub.ui.theme.ForestGreenDark
import com.example.lifehub.viewmodel.DeleteDietRecordState
import com.example.lifehub.viewmodel.DietRecordsState
import com.example.lifehub.viewmodel.FoodViewModel
import com.example.lifehub.viewmodel.UpdateDietRecordState
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private const val DEFAULT_TARGET_CALORIES = 2117.0
private val PrimaryTextColor = Color(0xFF253042)
private val SecondaryTextColor = Color(0xFF6F7F90)

private enum class CheckInTab { Diet, Exercise }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DietRecordsMergedPage(navController: NavController, foodViewModel: FoodViewModel = viewModel()) {
    val userId =
            try {
                if (UserSession.isLoggedIn()) UserSession.getUserId() else null
            } catch (e: Exception) {
                null
            }

    val dietRecordsState by foodViewModel.dietRecordsState.collectAsState()
    val updateDietRecordState by foodViewModel.updateDietRecordState.collectAsState()
    val deleteDietRecordState by foodViewModel.deleteDietRecordState.collectAsState()
    val today = remember { LocalDate.now() }

    var selectedDate by rememberSaveable { mutableStateOf(today) }
    var showDatePicker by remember { mutableStateOf(false) }
    var showEditDialog by remember { mutableStateOf(false) }
    var editingRecord by remember { mutableStateOf<DietRecord?>(null) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var deletingRecord by remember { mutableStateOf<DietRecord?>(null) }
    var selectedCheckInTab by rememberSaveable { mutableStateOf(CheckInTab.Diet) }

    LaunchedEffect(userId) {
        userId?.let { foodViewModel.getDietRecords(it) }
    }

    LaunchedEffect(updateDietRecordState) {
        if (updateDietRecordState is UpdateDietRecordState.Success) {
            showEditDialog = false
            editingRecord = null
            userId?.let { foodViewModel.getDietRecords(it) }
            foodViewModel.resetUpdateDietRecordState()
        }
    }

    LaunchedEffect(deleteDietRecordState) {
        if (deleteDietRecordState is DeleteDietRecordState.Success) {
            showDeleteDialog = false
            deletingRecord = null
            userId?.let { foodViewModel.getDietRecords(it) }
            foodViewModel.resetDeleteDietRecordState()
        }
    }

    Box(
            modifier = Modifier
                    .fillMaxSize()
                    .background(
                            Brush.verticalGradient(
                                    colors =
                                            listOf(
                                                    Color(0xFFE9F3F1),
                                                    BackgroundGradientStart,
                                                    BackgroundBeige
                                            )
                            )
                    )
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            TopAppBar(
                    title = {
                        Row(
                                modifier = Modifier
                                        .clip(RoundedCornerShape(16.dp))
                                        .clickable { showDatePicker = true }
                                    .padding(horizontal = 4.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                    text = selectedDate.toDisplayTitle(),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 26.sp,
                                    color = PrimaryTextColor
                            )
                            Icon(
                                    imageVector = Icons.Default.KeyboardArrowDown,
                                    contentDescription = null,
                                    tint = PrimaryTextColor
                            )
                        }
                    },
                    navigationIcon = {
                        IconButton(onClick = { navController.navigateUp() }) {
                            Icon(
                                    imageVector = Icons.Default.ArrowBack,
                                    contentDescription = "返回",
                                    tint = PrimaryTextColor
                            )
                        }
                    },
                    actions = {
                        IconButton(onClick = {}) {
                            Icon(
                                    imageVector = Icons.Default.Share,
                                    contentDescription = "分享",
                                    tint = PrimaryTextColor
                            )
                        }
                        IconButton(onClick = {}) {
                            Icon(
                                    imageVector = Icons.Default.Settings,
                                    contentDescription = "设置",
                                    tint = PrimaryTextColor
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
            )

            when (val state = dietRecordsState) {
                is DietRecordsState.Loading -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = ForestGreen)
                    }
                }

                is DietRecordsState.Error -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(text = state.message, color = ErrorRed)
                    }
                }

                is DietRecordsState.Success -> {
                    val recordsByDate = state.records
                    val selectedDateRecords = recordsByDate[selectedDate.toIsoDate()] ?: emptyList()
                    val recentDates = remember(today) {
                        (6 downTo 0).map { today.minusDays(it.toLong()) }
                    }

                    LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        item {
                            RecentWeekSelector(
                                    dates = recentDates,
                                    selectedDate = selectedDate,
                                    onSelect = { selectedDate = it }
                            )
                        }

                        item {
                            Row(
                                modifier = Modifier.padding(start = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                            Box(
                                modifier = Modifier
                                    .size(18.dp)
                                    .clip(CircleShape)
                                    .background(Color(0x1F98A7B6)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(12.dp)
                                )
                            }
                            Text(
                                text = "已记录饮食 ${recordsByDate.count { it.value.isNotEmpty() }} 天",
                                color = Color(0xFF9AA7B2),
                                fontSize = 14.sp
                            )
                            }
                        }

                        item {
                            DailySummaryCard(records = selectedDateRecords)
                        }


                        item {
                            CheckInTabSwitcher(
                                    selectedTab = selectedCheckInTab,
                                    onSelect = { selectedCheckInTab = it }
                            )
                        }

                        if (selectedCheckInTab == CheckInTab.Exercise) {
                            item {
                                ExercisePlaceholderCard()
                            }
                        } else {
                            if (selectedDateRecords.isEmpty()) {
                                item {
                                    EmptyDayCard(selectedDate = selectedDate)
                                }
                            } else {
                                val mealOrder = listOf("breakfast", "lunch", "dinner", "snack")
                                val grouped = selectedDateRecords.groupBy { normalizeMealType(it.mealType) }

                                mealOrder.forEach { mealType ->
                                    val itemsForMeal = grouped[mealType].orEmpty()
                                    if (itemsForMeal.isNotEmpty()) {
                                        item {
                                            MealHeader(
                                                    mealType = mealType,
                                                    records = itemsForMeal
                                            )
                                        }
                                        items(itemsForMeal, key = { it.id }) { record ->
                                            CheckInRecordItem(
                                                    record = record,
                                                    onEditClick = {
                                                        editingRecord = record
                                                        showEditDialog = true
                                                    },
                                                    onDeleteClick = {
                                                        deletingRecord = record
                                                        showDeleteDialog = true
                                                    }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                else -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = ForestGreen)
                    }
                }
            }
        }

        if (showDatePicker) {
            val initialMillis =
                    selectedDate
                            .atStartOfDay(ZoneId.systemDefault())
                            .toInstant()
                            .toEpochMilli()
            val pickerState = androidx.compose.material3.rememberDatePickerState(
                    initialSelectedDateMillis = initialMillis
            )

            DatePickerDialog(
                    onDismissRequest = { showDatePicker = false },
                    confirmButton = {
                        TextButton(
                                onClick = {
                                    pickerState.selectedDateMillis?.let { millis ->
                                        selectedDate =
                                                Instant.ofEpochMilli(millis)
                                                        .atZone(ZoneId.systemDefault())
                                                        .toLocalDate()
                                    }
                                    showDatePicker = false
                                }
                        ) {
                            Text("确定")
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { showDatePicker = false }) { Text("取消") }
                    }
            ) {
                DatePicker(state = pickerState, title = null, headline = null)
            }
        }

        if (showEditDialog && editingRecord != null) {
            EditDietRecordDialog(
                    record = editingRecord!!,
                    isLoading = updateDietRecordState is UpdateDietRecordState.Loading,
                    errorMessage = (updateDietRecordState as? UpdateDietRecordState.Error)?.message,
                    onDismiss = {
                        showEditDialog = false
                        editingRecord = null
                        foodViewModel.resetUpdateDietRecordState()
                    },
                    onConfirm = { foodName, calories, protein, fat, carbs, mealType ->
                        userId?.let { uid ->
                            foodViewModel.updateDietRecord(
                                    recordId = editingRecord!!.id,
                                    userId = uid,
                                    foodName = foodName,
                                    calories = calories,
                                    protein = protein,
                                    fat = fat,
                                    carbs = carbs,
                                    mealType = mealType
                            )
                        }
                    }
            )
        }

        if (showDeleteDialog && deletingRecord != null) {
            DeleteDietRecordDialog(
                    record = deletingRecord!!,
                    isLoading = deleteDietRecordState is DeleteDietRecordState.Loading,
                    errorMessage = (deleteDietRecordState as? DeleteDietRecordState.Error)?.message,
                    onDismiss = {
                        showDeleteDialog = false
                        deletingRecord = null
                        foodViewModel.resetDeleteDietRecordState()
                    },
                    onConfirm = {
                        userId?.let { uid ->
                            foodViewModel.deleteDietRecord(deletingRecord!!.id, uid)
                        }
                    }
            )
        }
    }
}

@Composable
private fun RecentWeekSelector(
        dates: List<LocalDate>,
        selectedDate: LocalDate,
        onSelect: (LocalDate) -> Unit
) {
    Row(
            modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically
    ) {
        dates.forEach { date ->
            val selected = date == selectedDate
        Column(
            modifier = Modifier.weight(1f),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
        Text(
            text = date.dayOfWeekChinese(),
            color = SecondaryTextColor,
            fontSize = 12.sp
        )
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(
                    if (selected) Color(0xFFDCECE9) else Color(0x22AFC7C1)
                )
                .clickable { onSelect(date) },
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = date.dayOfMonth.toString(),
                color = PrimaryTextColor,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp
            )
        }
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(
                    if (selected) Color(0xFF67C894) else Color.Transparent
                )
        )
            }
        }
    }
}

@Composable
private fun DailySummaryCard(records: List<DietRecord>) {
    val totalCalories = records.sumOf { it.calories }
    val protein = records.sumOf { it.protein }
    val fat = records.sumOf { it.fat }
    val carbs = records.sumOf { it.carbs }
    val remaining = (DEFAULT_TARGET_CALORIES - totalCalories).coerceAtLeast(0.0)
    val progress = (totalCalories / DEFAULT_TARGET_CALORIES).toFloat().coerceIn(0f, 1f)

    Card(
            modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFFE9F4F2))
    ) {
    Column(
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
            Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "饮食摄入",
                        color = Color(0xFF2F3946),
                        fontSize = 14.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Clip,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                            text = totalCalories.toInt().toString(),
                        color = Color(0xFF253042),
                        fontSize = 28.sp,
                            fontWeight = FontWeight.Bold
                    )
                }

                Box(contentAlignment = Alignment.Center, modifier = Modifier.size(156.dp)) {
                    CircularProgressIndicator(
                            progress = { 1f },
                        color = Color(0xFFF1EEF2),
                        strokeWidth = 12.dp,
                            modifier = Modifier.fillMaxSize()
                    )
                    CircularProgressIndicator(
                            progress = { progress },
                        color = Color(0xFF43C78E),
                        strokeWidth = 12.dp,
                        strokeCap = StrokeCap.Round,
                            modifier = Modifier.fillMaxSize()
                    )
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("还可摄入", color = Color(0xFF2F3946), fontSize = 16.sp)
                        Text(
                                text = remaining.toInt().toString(),
                        color = Color(0xFF2A3341),
                        fontSize = 42.sp,
                                fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                                text = "推荐摄入 ${DEFAULT_TARGET_CALORIES.toInt()}千卡",
                        color = Color(0xFF8F99A6),
                        fontSize = 11.sp
                        )
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "运动消耗",
                        color = Color(0xFF2F3946),
                        fontSize = 14.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Clip,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text("0", color = Color(0xFF253042), fontSize = 28.sp, fontWeight = FontWeight.Bold)
                }
            }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
        MacroColumn(
            title = "碳水化合物",
            current = carbs,
            target = 264.6,
            color = CarbsColor,
            modifier = Modifier.weight(1f)
        )
        MacroColumn(
            title = "蛋白质",
            current = protein,
            target = 90.0,
            color = Color(0xFF7E70D7),
            modifier = Modifier.weight(1f)
        )
        MacroColumn(
            title = "脂肪",
            current = fat,
            target = 77.6,
            color = Color(0xFFFFA95C),
            modifier = Modifier.weight(1f)
        )
        }
        }
    }
}

@Composable
private fun MacroColumn(
    title: String,
    current: Double,
    target: Double,
    color: Color,
    modifier: Modifier = Modifier
) {
    val progress = (current / target).toFloat().coerceIn(0f, 1f)
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
    Text(text = title, color = Color(0xFF333C4A), fontSize = 12.sp, fontWeight = FontWeight.Medium)
        Box(
                modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xFFEAEFF2))
        ) {
            Box(
                    modifier = Modifier
                            .fillMaxWidth(progress)
                            .height(6.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(color)
            )
        }
        Text(
                text = "${String.format("%.1f", current)}/${String.format("%.1f", target)}克",
                color = Color(0xFF8F99A6),
                fontSize = 10.sp
        )
    }
}

@Composable
private fun MealHeader(mealType: String, records: List<DietRecord>) {
    val title =
            when (mealType) {
                "breakfast" -> "早餐"
                "lunch" -> "午餐"
                "dinner" -> "晚餐"
                else -> "加餐"
            }
    val sumCalories = records.sumOf { it.calories }.toInt()

    Row(
            modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(text = title, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color(0xFF2A3341))
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color.Transparent,
                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFAFE3E0))
            ) {
            Text(
                text = "设为套餐",
                color = Color(0xFF78C9C6),
                fontSize = 12.sp,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
            )
            }
        }
        Text(
                text = "${sumCalories} / ${mealTargetCalories(mealType)}千卡",
            color = Color(0xFF7F8B98),
            fontSize = 13.sp
        )
    }
}

private fun mealTargetCalories(mealType: String): Int {
    return when (mealType) {
        "breakfast" -> 635
        "lunch" -> 847
        "dinner" -> 635
        else -> 211
    }
}

@Composable
private fun CheckInTabSwitcher(
        selectedTab: CheckInTab,
        onSelect: (CheckInTab) -> Unit
) {
    Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            color = Color(0xFFF2F4F5)
    ) {
        Row(modifier = Modifier.fillMaxWidth()) {
            TabChip(
                    text = "饮食打卡",
                    selected = selectedTab == CheckInTab.Diet,
                    modifier = Modifier.weight(1f),
                    onClick = { onSelect(CheckInTab.Diet) }
            )
            TabChip(
                    text = "运动打卡",
                    selected = selectedTab == CheckInTab.Exercise,
                    modifier = Modifier.weight(1f),
                    onClick = { onSelect(CheckInTab.Exercise) }
            )
        }
    }
}

@Composable
private fun TabChip(
        text: String,
        selected: Boolean,
        modifier: Modifier = Modifier,
        onClick: () -> Unit
) {
    Box(
            modifier =
                    modifier.padding(6.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .background(if (selected) Color.White else Color.Transparent)
                            .clickable(onClick = onClick)
                            .padding(vertical = 10.dp),
            contentAlignment = Alignment.Center
    ) {
        Text(
                text = text,
            color = if (selected) Color(0xFF2A3341) else Color(0xFF8A96A3),
                fontSize = 16.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
        )
    }
}

@Composable
private fun ExercisePlaceholderCard() {
    Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White)
    ) {
        Column(
                modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                    text = "运动打卡功能完善中",
                    color = PrimaryTextColor,
                    fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                    text = "先在饮食打卡记录每日摄入",
                    color = SecondaryTextColor,
                    fontSize = 13.sp
            )
        }
    }
}

@Composable
private fun CheckInRecordItem(
        record: DietRecord,
        onEditClick: () -> Unit,
        onDeleteClick: () -> Unit
) {
    Surface(
            modifier = Modifier.fillMaxWidth().clickable(onClick = onEditClick),
            shape = RoundedCornerShape(16.dp),
            color = Color.White,
            tonalElevation = 1.dp,
            shadowElevation = 2.dp
    ) {
        Row(
                modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Box(
                        modifier = Modifier
                                .size(52.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0xFFF1F5F7)),
                        contentAlignment = Alignment.Center
                ) {
                    Icon(
                            imageVector = Icons.Default.Restaurant,
                            contentDescription = null,
                            tint = ForestGreenDark
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(record.foodName, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF2A3341))
                    Text(
                            text = "1份",
                        color = Color(0xFF8A96A3),
                        fontSize = 10.sp
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                        text = "${record.calories.toInt()} 千卡",
                    color = Color(0xFF7F8B98),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                )
                Icon(
                        imageVector = Icons.Default.ChevronRight,
                        contentDescription = null,
                    tint = SecondaryTextColor
                )
            }
        }
    }
}

@Composable
private fun EmptyDayCard(selectedDate: LocalDate) {
    Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White)
    ) {
        Column(
                modifier = Modifier.fillMaxWidth().padding(vertical = 26.dp),
                horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("${selectedDate.format(DateTimeFormatter.ofPattern("M月d日"))} 暂无饮食打卡", color = SecondaryTextColor)
            Spacer(modifier = Modifier.height(6.dp))
            Text("去添加第一条记录吧", color = ForestGreenDark, fontWeight = FontWeight.Medium)
        }
    }
}

private fun LocalDate.toIsoDate(): String = format(DateTimeFormatter.ISO_LOCAL_DATE)

private fun LocalDate.toDisplayTitle(): String {
    val today = LocalDate.now()
    return if (this == today) {
        "今天"
    } else {
        format(DateTimeFormatter.ofPattern("yyyy年M月d日"))
    }
}

private fun LocalDate.dayOfWeekChinese(): String {
    return when (dayOfWeek.value) {
        1 -> "一"
        2 -> "二"
        3 -> "三"
        4 -> "四"
        5 -> "五"
        6 -> "六"
        else -> "日"
    }
}

private fun normalizeMealType(raw: String): String {
    val lower = raw.lowercase()
    return when {
        lower.contains("breakfast") || raw.contains("早餐") -> "breakfast"
        lower.contains("lunch") || raw.contains("午餐") -> "lunch"
        lower.contains("dinner") || raw.contains("晚餐") -> "dinner"
        else -> "snack"
    }
}
