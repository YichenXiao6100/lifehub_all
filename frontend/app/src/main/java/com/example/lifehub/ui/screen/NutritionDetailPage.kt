package com.example.lifehub.ui.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import com.example.lifehub.data.UserSession
import com.example.lifehub.data.CookingMethodItem
import com.example.lifehub.data.CitationItem
import com.example.lifehub.ui.components.AllergenHighlightSection
import com.example.lifehub.ui.components.AllergenEvidenceItem
import com.example.lifehub.ui.components.AllergenWarningDialog
import com.example.lifehub.ui.components.CookingMethodComparisonSection
import com.example.lifehub.ui.components.NutrientCustomDisplaySection
import com.example.lifehub.ui.components.matchUserAllergens
import com.example.lifehub.ui.theme.ForestGreen
import com.example.lifehub.viewmodel.FoodViewModel
import com.example.lifehub.viewmodel.MenuRecognitionState
import com.example.lifehub.viewmodel.UserPreferencesState
import com.example.lifehub.viewmodel.UserViewModel

/** 营养详情页面 展示单个菜品的详细营养成分和AI推荐理由 */
@Composable
fun NutritionDetailPage(dishName: String, navController: NavController) {
        val foodViewModel: FoodViewModel = viewModel()
        val userViewModel: UserViewModel = viewModel()
        val recognitionState by foodViewModel.recognitionState.collectAsState()
        val userPreferencesState by userViewModel.userPreferencesState.collectAsState()

        // 过敏原预警弹窗状态
        var showAllergenWarning by remember { mutableStateOf(false) }
        var pendingAddRecord by remember { mutableStateOf(false) }

        // 获取用户ID
        val userId =
                try {
                        if (UserSession.isLoggedIn()) UserSession.getUserId() else null
                } catch (e: Exception) {
                        null
                }

        // 加载最新识别结果和用户偏好
        LaunchedEffect(Unit) {
                foodViewModel.getLatestRecognition(userId)
                userId?.let { userViewModel.getUserPreferences(it) }
        }

        // 获取用户过敏原列表
        val userAllergens = when (val state = userPreferencesState) {
                is UserPreferencesState.Success -> state.data.allergens ?: emptyList()
                else -> emptyList()
        }

        // 从识别结果中查找对应的菜品
        val dishItem =
                when (val state = recognitionState) {
                        is MenuRecognitionState.Success -> {
                                state.dishes.find { it.name == dishName }
                        }
                        else -> null
                }

        // 构建营养数据（使用后端数据或默认值）
        val nutritionData =
                if (dishItem != null) {
                        // 根据菜品名称生成emoji
                        val emoji =
                                when {
                                        dishItem.name.contains("牛") ||
                                                dishItem.name.contains("肉") -> "🥩"
                                        dishItem.name.contains("鸡") ||
                                                dishItem.name.contains("蛋") -> "🍳"
                                        dishItem.name.contains("鱼") -> "🐟"
                                        dishItem.name.contains("菜") ||
                                                dishItem.name.contains("白菜") ||
                                                dishItem.name.contains("豆芽") -> "🥬"
                                        dishItem.name.contains("豆腐") -> "🧈"
                                        else -> "🍽️"
                                }

                        // 生成标签
                        val tags = mutableListOf<String>()
                        if (dishItem.isRecommended) {
                                tags.add("推荐")
                        }
                        if (dishItem.protein > 20) tags.add("高蛋白")
                        if (dishItem.fat < 10) tags.add("低脂")
                        if (dishItem.calories < 200) tags.add("低卡")

                        // 过敏原来源优先级：后端图谱引用 > 菜名关键词兜底
                        val allergensFromCitations =
                                extractAllergensFromRecipeCitations(dishItem.recipeCitations.orEmpty())
                        val fallbackAllergens = detectAllergensFromDishName(dishItem.name, userAllergens)
                        val detectedAllergens =
                                mergeAllergenCodes(allergensFromCitations, fallbackAllergens)
                        val allergenEvidenceItems =
                                buildAllergenEvidenceItems(
                                        dishName = dishItem.name,
                                        detectedAllergens = detectedAllergens,
                                        recipeCitations = dishItem.recipeCitations.orEmpty()
                                )
                        val allergenReasoning =
                                if (detectedAllergens.isNotEmpty()) {
                                        if (allergensFromCitations.isNotEmpty()) {
                                                "菜品“${dishItem.name}”的过敏原已结合菜谱图谱引用进行识别：${
                                                        detectedAllergens.joinToString("、") {
                                                                com.example.lifehub.ui.components.getAllergenDisplayName(it)
                                                        }
                                                }。请根据个人情况谨慎食用。"
                                        } else {
                                                "菜品“${dishItem.name}”可能含有过敏原成分：${
                                                        detectedAllergens.joinToString("、") {
                                                                com.example.lifehub.ui.components.getAllergenDisplayName(it)
                                                        }
                                                }。请根据个人情况谨慎食用。"
                                        }
                                } else null

                        NutritionData(
                                name = dishItem.name,
                                emoji = emoji,
                                calories = dishItem.calories.toInt(),
                                protein = dishItem.protein.toFloat(),
                                fat = dishItem.fat.toFloat(),
                                carbs = dishItem.carbs.toFloat(),
                                isRecommended = dishItem.isRecommended,
                                tags = tags,
                                aiReason = dishItem.reason ?: "暂无推荐理由",
                                citations = dishItem.citations ?: emptyList(),
                                recipeCitations = dishItem.recipeCitations ?: emptyList(),
                                allergens = detectedAllergens,
                                allergenReasoning = allergenReasoning,
                                allergenEvidenceItems = allergenEvidenceItems,
                                cookingMethodComparisons = dishItem.cookingMethodComparisons
                        )
                } else {
                        // 如果找不到，使用默认数据
                        NutritionData(
                                name = dishName,
                                emoji = "🍽️",
                                calories = 0,
                                protein = 0f,
                                fat = 0f,
                                carbs = 0f,
                                isRecommended = false,
                                tags = emptyList(),
                                aiReason = "正在加载数据...",
                                citations = emptyList(),
                                recipeCitations = emptyList(),
                                allergens = emptyList(),
                                allergenReasoning = null,
                                allergenEvidenceItems = emptyList()
                        )
                }

        // 计算匹配的过敏原
        val matchedAllergens = matchUserAllergens(nutritionData.allergens, userAllergens)

        Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                // 顶部展示区域
                Box(
                        modifier =
                                Modifier.fillMaxWidth()
                                        .height(256.dp)
                                        .background(
                                                Brush.verticalGradient(
                                                        colors =
                                                                listOf(
                                                                        Color(0xFFFFE5D9),
                                                                        Color(0xFFF8F5F0)
                                                                )
                                                )
                                        )
                ) {
                        // 返回按钮
                        IconButton(
                                onClick = { navController.navigateUp() },
                                modifier =
                                        Modifier.align(Alignment.TopStart)
                                                .padding(24.dp)
                                                .background(
                                                        Color.White.copy(alpha = 0.5f),
                                                        CircleShape
                                                )
                        ) {
                                Icon(
                                        Icons.Default.ArrowBack,
                                        contentDescription = "返回",
                                        tint = Color(0xFF1F2937)
                                )
                        }

                        Column(
                                modifier = Modifier.align(Alignment.Center),
                                horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                                Text(text = nutritionData.emoji, fontSize = 72.sp)

                                Spacer(modifier = Modifier.height(16.dp))

                                Text(
                                        text = nutritionData.name,
                                        fontSize = 24.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF1F2937)
                                )

                                Spacer(modifier = Modifier.height(8.dp))

                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        if (nutritionData.isRecommended) {
                                                TagChip(
                                                        "✓ 推荐",
                                                        Color(0xFFD1FAE5),
                                                        Color(0xFF059669)
                                                )
                                        }
                                        nutritionData.tags.forEach { tag ->
                                                TagChip(tag, Color(0xFFE5E7EB), Color(0xFF6B7280))
                                        }
                                }
                        }
                }

                // 营养信息卡片
                Column(modifier = Modifier.padding(24.dp)) {
                        Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(24.dp),
                                colors = CardDefaults.cardColors(containerColor = Color.White),
                                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                        ) {
                                Column(
                                        modifier = Modifier.padding(20.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                        Text(
                                                text = "能量值",
                                                fontSize = 12.sp,
                                                color = Color(0xFF9CA3AF)
                                        )

                                        Spacer(modifier = Modifier.height(4.dp))

                                        Row(verticalAlignment = Alignment.Bottom) {
                                                Text(
                                                        text = "${nutritionData.calories}",
                                                        fontSize = 36.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = ForestGreen
                                                )
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text(
                                                        text = "千卡",
                                                        fontSize = 14.sp,
                                                        color = Color(0xFF9CA3AF),
                                                        modifier = Modifier.padding(bottom = 4.dp)
                                                )
                                        }

                                        Spacer(modifier = Modifier.height(16.dp))

                                        HorizontalDivider(color = Color(0xFFE5E7EB))

                                        Spacer(modifier = Modifier.height(16.dp))

                                        Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceEvenly
                                        ) {
                                                NutritionItem(
                                                        "蛋白质",
                                                        "${nutritionData.protein}g",
                                                        Color(0xFF10B981)
                                                )
                                                NutritionItem(
                                                        "脂肪",
                                                        "${nutritionData.fat}g",
                                                        Color(0xFFF59E0B)
                                                )
                                                NutritionItem(
                                                        "碳水",
                                                        "${nutritionData.carbs}g",
                                                        Color(0xFF3B82F6)
                                                )
                                        }
                                }
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        // AI推荐理由卡片
                        Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(16.dp),
                                color = Color(0xFFD4EDDA),
                                border =
                                        androidx.compose.foundation.BorderStroke(
                                                1.dp,
                                                Color(0xFFC3E6CB)
                                        )
                        ) {
                                Row(
                                        modifier = Modifier.padding(16.dp),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                        Icon(
                                                Icons.Default.Lightbulb,
                                                contentDescription = "推荐理由",
                                                tint = Color(0xFF155724),
                                                modifier = Modifier.size(20.dp)
                                        )
                                        Column {
                                                Text(
                                                        text = "AI 推荐理由",
                                                        fontSize = 12.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = Color(0xFF155724)
                                                )
                                                Spacer(modifier = Modifier.height(4.dp))
                                                Text(
                                                        text = nutritionData.aiReason,
                                                        fontSize = 11.sp,
                                                        color = Color(0xFF155724),
                                                        lineHeight = 16.sp
                                                )
                                        }
                                }
                        }

                        if (nutritionData.citations.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(16.dp))
                                CitationSection(
                                        title = "营养数据来源",
                                        citations = nutritionData.citations
                                )
                        }

                        if (nutritionData.recipeCitations.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(12.dp))
                                CitationSection(
                                        title = "菜谱图谱来源",
                                        citations = nutritionData.recipeCitations
                                )
                        }

                        // 过敏原高亮展示区域
                        if (nutritionData.allergens.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(16.dp))
                                AllergenHighlightSection(
                                        detectedAllergens = nutritionData.allergens,
                                        matchedAllergens = matchedAllergens,
                                        allergenReasoning = nutritionData.allergenReasoning,
                                        allergenEvidenceItems = nutritionData.allergenEvidenceItems
                                )
                        }

                        // Phase 50: 烹饪方式热量差异对比
                        if (!nutritionData.cookingMethodComparisons.isNullOrEmpty()) {
                                Spacer(modifier = Modifier.height(16.dp))
                                CookingMethodComparisonSection(
                                        cookingMethods = nutritionData.cookingMethodComparisons
                                )
                        }

                        // Phase 58: 营养素自定义展示
                        Spacer(modifier = Modifier.height(16.dp))
                        NutrientCustomDisplaySection(
                                foodName = nutritionData.name,
                                calories = nutritionData.calories,
                                protein = nutritionData.protein,
                                fat = nutritionData.fat,
                                carbs = nutritionData.carbs
                        )

                        Spacer(modifier = Modifier.height(24.dp))

                        // 添加到饮食记录按钮
                        val addRecordState by foodViewModel.addDietRecordState.collectAsState()

                        // 监听添加记录状态
                        LaunchedEffect(addRecordState) {
                                when (addRecordState) {
                                        is com.example.lifehub.viewmodel.AddDietRecordState.Success -> {
                                                // 添加成功，返回上一页
                                                navController.navigateUp()
                                        }
                                        is com.example.lifehub.viewmodel.AddDietRecordState.Error -> {
                                                // 错误已在按钮中显示
                                        }
                                        else -> {}
                                }
                        }

                        // 实际添加记录的逻辑
                        fun doAddRecord() {
                                if (userId != null && dishItem != null) {
                                        val currentHour =
                                                java.util.Calendar.getInstance()
                                                        .get(java.util.Calendar.HOUR_OF_DAY)
                                        val mealType =
                                                when {
                                                        currentHour < 10 -> "breakfast"
                                                        currentHour < 15 -> "lunch"
                                                        currentHour < 20 -> "dinner"
                                                        else -> "snack"
                                                }

                                        foodViewModel.addDietRecord(
                                                userId = userId,
                                                foodName = dishItem.name,
                                                calories = dishItem.calories.toDouble(),
                                                protein = dishItem.protein.toDouble(),
                                                fat = dishItem.fat.toDouble(),
                                                carbs = dishItem.carbs.toDouble(),
                                                mealType = mealType
                                        )
                                }
                        }

                        Button(
                                onClick = {
                                        // 如果有匹配的过敏原，显示预警弹窗
                                        if (matchedAllergens.isNotEmpty()) {
                                                showAllergenWarning = true
                                        } else {
                                                doAddRecord()
                                        }
                                },
                                modifier = Modifier.fillMaxWidth().height(56.dp),
                                shape = RoundedCornerShape(28.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = ForestGreen),
                                enabled =
                                        userId != null &&
                                                dishItem != null &&
                                                addRecordState !is
                                                        com.example.lifehub.viewmodel.AddDietRecordState.Loading
                        ) {
                                when (addRecordState) {
                                        is com.example.lifehub.viewmodel.AddDietRecordState.Loading -> {
                                                CircularProgressIndicator(
                                                        modifier = Modifier.size(20.dp),
                                                        color = Color.White
                                                )
                                        }
                                        is com.example.lifehub.viewmodel.AddDietRecordState.Error -> {
                                                Text(
                                                        text = "添加失败，请重试",
                                                        fontSize = 16.sp,
                                                        fontWeight = FontWeight.Bold
                                                )
                                        }
                                        else -> {
                                                Text(
                                                        text = "✓ 添加到今日饮食记录",
                                                        fontSize = 16.sp,
                                                        fontWeight = FontWeight.Bold
                                                )
                                        }
                                }
                        }

                        // 显示错误提示
                        if (addRecordState is com.example.lifehub.viewmodel.AddDietRecordState.Error
                        ) {
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                        text =
                                                (addRecordState as
                                                                com.example.lifehub.viewmodel.AddDietRecordState.Error)
                                                        .message,
                                        fontSize = 12.sp,
                                        color = Color(0xFFEF4444),
                                        modifier = Modifier.padding(horizontal = 8.dp)
                                )
                        }
                }

                // 过敏原预警弹窗
                if (showAllergenWarning) {
                        AllergenWarningDialog(
                                matchedAllergens = matchedAllergens.map { 
                                        com.example.lifehub.ui.components.getAllergenDisplayName(it) 
                                },
                                allergenReasoning = nutritionData.allergenReasoning,
                                allergenEvidenceItems = nutritionData.allergenEvidenceItems,
                                onDismiss = { showAllergenWarning = false },
                                onConfirm = {
                                        showAllergenWarning = false
                                        // 用户确认后添加记录
                                        if (userId != null && dishItem != null) {
                                                val currentHour =
                                                        java.util.Calendar.getInstance()
                                                                .get(java.util.Calendar.HOUR_OF_DAY)
                                                val mealType =
                                                        when {
                                                                currentHour < 10 -> "breakfast"
                                                                currentHour < 15 -> "lunch"
                                                                currentHour < 20 -> "dinner"
                                                                else -> "snack"
                                                        }

                                                foodViewModel.addDietRecord(
                                                        userId = userId,
                                                        foodName = dishItem.name,
                                                        calories = dishItem.calories.toDouble(),
                                                        protein = dishItem.protein.toDouble(),
                                                        fat = dishItem.fat.toDouble(),
                                                        carbs = dishItem.carbs.toDouble(),
                                                        mealType = mealType
                                                )
                                        }
                                }
                        )
                }
        }
}

/** 标签芯片组件 */
@Composable
fun TagChip(text: String, backgroundColor: Color, textColor: Color) {
        Surface(shape = RoundedCornerShape(12.dp), color = backgroundColor) {
                Text(
                        text = text,
                        fontSize = 12.sp,
                        color = textColor,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                )
        }
}

/** 营养素展示组件 */
@Composable
fun NutritionItem(label: String, value: String, color: Color) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(text = value, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = color)
                Spacer(modifier = Modifier.height(4.dp))
                Text(text = label, fontSize = 10.sp, color = Color(0xFF9CA3AF))
        }
}

@Composable
fun CitationSection(title: String, citations: List<CitationItem>) {
        Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
        ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                                text = title,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFF374151)
                        )
                        citations.take(3).forEach { item ->
                                val line = buildString {
                                        append(item.source ?: "未知来源")
                                        val entry = item.entry ?: ""
                                        if (entry.isNotBlank()) {
                                                append(" · ")
                                                append(entry)
                                        }
                                        item.distance?.let {
                                                append(" (相似度距离 ")
                                                append(String.format("%.2f", it))
                                                append(")")
                                        }
                                }
                                Text(
                                        text = line,
                                        fontSize = 12.sp,
                                        color = Color(0xFF6B7280),
                                        lineHeight = 18.sp
                                )
                        }
                }
        }
}

/**
 * 基于菜品名称检测潜在过敏原
 * 匹配8大类标准过敏原关键词 + 用户自定义过敏原
 * @param dishName 菜品名称
 * @param userAllergens 用户设置的过敏原列表
 * @return 检测到的过敏原代码列表
 */
fun detectAllergensFromDishName(dishName: String, userAllergens: List<String>): List<String> {
        val detected = mutableSetOf<String>()

        // 8大类标准过敏原关键词映射
        val standardAllergenKeywords = mapOf(
                "milk" to listOf("牛奶", "奶酪", "芝士", "黄油", "奶油", "乳", "酸奶", "奶"),
                "egg" to listOf("鸡蛋", "蛋", "蛋糕", "蛋挞"),
                "fish" to listOf("鱼", "三文鱼", "鳕鱼", "鲈鱼", "鲫鱼", "鲤鱼", "鳗", "带鱼"),
                "shellfish" to listOf("虾", "蟹", "螃蟹", "龙虾", "贝", "蛤", "蚝", "牡蛎", "扇贝", "海鲜"),
                "peanut" to listOf("花生"),
                "tree_nut" to listOf("杏仁", "核桃", "腰果", "坚果", "榛子", "开心果", "松子"),
                "wheat" to listOf("面", "馒头", "饺子", "面条", "馄饨", "包子", "饼", "面包", "馍", "麦"),
                "soy" to listOf("豆腐", "豆浆", "大豆", "毛豆", "黄豆", "豆干", "豆皮")
        )

        // 检测标准过敏原
        for ((code, keywords) in standardAllergenKeywords) {
                if (keywords.any { dishName.contains(it) }) {
                        detected.add(code)
                }
        }

        // 检测用户自定义过敏原（直接匹配菜品名称中是否包含用户过敏原关键词）
        for (allergen in userAllergens) {
                if (allergen.isNotBlank() && dishName.contains(allergen)) {
                        // 尝试将用户过敏原映射到标准代码
                        val code = com.example.lifehub.ui.components.normalizeAllergenForMatching(allergen)
                        detected.add(code)
                }
        }

        return detected.toList()
}

/** 从菜谱图谱 citations 中提取过敏原代码 */
fun extractAllergensFromRecipeCitations(citations: List<CitationItem>): List<String> {
        val codes = mutableListOf<String>()
        for (item in citations) {
                item.allergenCodes.orEmpty().forEach { code ->
                        if (code.isNotBlank()) {
                                codes.add(code.trim().lowercase())
                        }
                }
        }
        return codes.distinct()
}

/** 合并过敏原代码：后端图谱优先，同时保留菜名兜底结果 */
fun mergeAllergenCodes(primaryCodes: List<String>, fallbackCodes: List<String>): List<String> {
        val merged = LinkedHashSet<String>()
        primaryCodes.forEach { if (it.isNotBlank()) merged.add(it.trim().lowercase()) }
        fallbackCodes.forEach { if (it.isNotBlank()) merged.add(it.trim().lowercase()) }
        return merged.toList()
}

/** 构建前端可读的过敏原依据说明 */
fun buildAllergenEvidenceItems(
        dishName: String,
        detectedAllergens: List<String>,
        recipeCitations: List<CitationItem>
): List<AllergenEvidenceItem> {
        if (detectedAllergens.isEmpty()) return emptyList()

        val evidence = mutableListOf<AllergenEvidenceItem>()
        val normalizedDetected = detectedAllergens.map { it.trim().lowercase() }.toSet()

        recipeCitations.forEach { citation ->
                val citationCodes =
                        citation.allergenCodes.orEmpty()
                                .map { it.trim().lowercase() }
                                .filter { normalizedDetected.contains(it) }
                if (citationCodes.isEmpty()) return@forEach

                val sourceText = citation.source?.takeIf { it.isNotBlank() } ?: "菜谱图谱"
                val entryText = citation.entry?.takeIf { it.isNotBlank() } ?: dishName
                val ingredients = citation.ingredients.orEmpty()
                val hiddenNotes = citation.hiddenAllergenNotes.orEmpty()
                val directCodes = citation.directAllergenCodes.orEmpty().map { it.trim().lowercase() }.toSet()
                val hiddenCodes = citation.hiddenAllergenCodes.orEmpty().map { it.trim().lowercase() }.toSet()

                citationCodes.forEach { code ->
                        val hintParts = inferAllergenLikelyParts(code, ingredients, hiddenNotes)
                        val relation =
                                when {
                                        hiddenCodes.contains(code) -> "隐性风险"
                                        directCodes.contains(code) -> "直接配料"
                                        else -> "疑似相关"
                                }
                        val hintText = if (hintParts.isNotEmpty()) hintParts.joinToString("、") else "未标注具体配料"
                        evidence.add(
                                AllergenEvidenceItem(
                                        allergenCode = code,
                                        likelyParts = hintParts,
                                        relation = relation,
                                        source = sourceText,
                                        entry = entryText,
                                        ingredients = ingredients,
                                        hiddenNotes = hiddenNotes,
                                        summary = "${com.example.lifehub.ui.components.getAllergenDisplayName(code)}：可能来自「$hintText」($relation)，依据：$sourceText · $entryText"
                                )
                        )
                }
        }

        if (evidence.isEmpty()) {
                detectedAllergens.forEach { code ->
                        val fallbackHints = inferAllergenLikelyParts(code, emptyList(), "")
                        val hintText = if (fallbackHints.isNotEmpty()) fallbackHints.joinToString("、") else "菜名关键词"
                        evidence.add(
                                AllergenEvidenceItem(
                                        allergenCode = code,
                                        likelyParts = fallbackHints,
                                        relation = "关键词推断",
                                        source = "前端规则推断",
                                        entry = dishName,
                                        ingredients = emptyList(),
                                        hiddenNotes = "",
                                        summary = "${com.example.lifehub.ui.components.getAllergenDisplayName(code)}：可能来自「$hintText」，当前为关键词推断（暂无图谱命中证据）"
                                )
                        )
                }
        }

        return evidence.distinctBy { "${it.allergenCode}|${it.source}|${it.entry}|${it.relation}" }
}

/** 根据过敏原代码在配料/隐性说明中推断更具体的风险部位（如面衣、酱油、面粉等） */
fun inferAllergenLikelyParts(
        allergenCode: String,
        ingredients: List<String>,
        hiddenNotes: String
): List<String> {
        val code = allergenCode.trim().lowercase()
        val keywordMap =
                mapOf(
                        "milk" to listOf("牛奶", "奶油", "黄油", "芝士", "奶酪", "奶粉"),
                        "egg" to listOf("鸡蛋", "蛋液", "蛋黄", "蛋白"),
                        "fish" to listOf("鱼", "鱼片", "鱼露"),
                        "shellfish" to listOf("虾", "蟹", "贝", "蚝", "海鲜"),
                        "peanut" to listOf("花生", "花生碎", "花生酱", "花生油"),
                        "tree_nut" to listOf("核桃", "杏仁", "腰果", "榛子", "坚果"),
                        "wheat" to listOf("面粉", "小麦", "面条", "面衣", "面包糠", "挂糊", "饺子皮", "馄饨皮", "面筋", "麦"),
                        "soy" to listOf("豆腐", "黄豆", "大豆", "豆浆", "豆瓣", "酱油", "味噌", "豆豉")
                )

        val candidates = keywordMap[code].orEmpty()
        val matched = LinkedHashSet<String>()
        ingredients.forEach { ingredient ->
                if (candidates.any { key -> ingredient.contains(key, ignoreCase = true) }) {
                        matched.add(ingredient)
                }
        }
        if (matched.isNotEmpty()) return matched.toList()

        if (hiddenNotes.isNotBlank()) {
                val notesMatched = candidates.filter { hiddenNotes.contains(it, ignoreCase = true) }
                if (notesMatched.isNotEmpty()) return notesMatched
                return listOf(hiddenNotes.take(24))
        }

        // 无具体配料时给出通用可疑部位提示
        return when (code) {
                "wheat" -> listOf("面衣/面粉类辅料", "含麦调味料")
                "soy" -> listOf("酱油/豆制品调味")
                "milk" -> listOf("奶制品辅料")
                "egg" -> listOf("蛋液/裹浆")
                else -> emptyList()
        }
}

/** 营养数据类 */
data class NutritionData(
        val name: String,
        val emoji: String,
        val calories: Int,
        val protein: Float,
        val fat: Float,
        val carbs: Float,
        val isRecommended: Boolean,
        val tags: List<String>,
        val aiReason: String,
        val citations: List<CitationItem> = emptyList(),
        val recipeCitations: List<CitationItem> = emptyList(),
        val allergens: List<String> = emptyList(),
        val allergenReasoning: String? = null,
        val allergenEvidenceItems: List<AllergenEvidenceItem> = emptyList(),
        val cookingMethodComparisons: List<CookingMethodItem>? = null
)
