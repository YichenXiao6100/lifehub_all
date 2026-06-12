package com.example.lifehub.data

import com.google.gson.annotations.SerializedName

/**
 * 餐前餐后对比相关数据模型
 * Phase 13: 餐前拍摄功能
 */

/** 餐前图片上传响应 */
data class BeforeMealResponse(
    @SerializedName("code") val code: Int,
    @SerializedName("message") val message: String?,
    @SerializedName("data") val data: BeforeMealData?
)

/** 餐前图片分析数据 */
data class BeforeMealData(
    @SerializedName("comparison_id") val comparisonId: Int,
    @SerializedName("before_image_url") val beforeImageUrl: String?,
    @SerializedName("before_features") val beforeFeatures: MealFeatures?,
    @SerializedName("status") val status: String?
)

data class ConfirmDishWeightItem(
    @SerializedName("name") val name: String,
    @SerializedName("estimated_weight") val estimatedWeight: Double
)

data class ConfirmBeforeMealRequest(
    @SerializedName("dishes") val dishes: List<ConfirmDishWeightItem>,
    @SerializedName("meal_style") val mealStyle: String = "normal"
)

/** 餐后图片上传响应 */
data class AfterMealResponse(
    @SerializedName("code") val code: Int,
    @SerializedName("message") val message: String?,
    @SerializedName("data") val data: AfterMealData?
)

/** 餐后图片对比数据 */
data class AfterMealData(
    @SerializedName("comparison_id") val comparisonId: Int,
    @SerializedName("before_image_url") val beforeImageUrl: String?,
    @SerializedName("after_image_url") val afterImageUrl: String?,
    @SerializedName("consumption_ratio") val consumptionRatio: Double,
    @SerializedName("original_calories") val originalCalories: Double,
    @SerializedName("net_calories") val netCalories: Double,
    @SerializedName("original_protein") val originalProtein: Double,
    @SerializedName("original_fat") val originalFat: Double,
    @SerializedName("original_carbs") val originalCarbs: Double,
    @SerializedName("net_protein") val netProtein: Double,
    @SerializedName("net_fat") val netFat: Double,
    @SerializedName("net_carbs") val netCarbs: Double,
    @SerializedName("comparison_analysis") val comparisonAnalysis: String?,
    @SerializedName("status") val status: String?
)

/** 菜品特征（AI识别结果） */
data class MealFeatures(
    @SerializedName("dishes") val dishes: List<DishFeature>?,
    @SerializedName("total_estimated_calories") val totalEstimatedCalories: Double?,
    @SerializedName("total_estimated_protein") val totalEstimatedProtein: Double?,
    @SerializedName("total_estimated_fat") val totalEstimatedFat: Double?,
    @SerializedName("total_estimated_carbs") val totalEstimatedCarbs: Double?,
    @SerializedName("calorie_estimation_strategy") val calorieEstimationStrategy: String? = null,
    @SerializedName("calorie_adjustment") val calorieAdjustment: CalorieAdjustment? = null
)

data class CalorieAdjustment(
    @SerializedName("meal_style") val mealStyle: String?,
    @SerializedName("coefficient") val coefficient: Double?,
    @SerializedName("calories_before_adjustment") val caloriesBeforeAdjustment: Double?,
    @SerializedName("calories_after_adjustment") val caloriesAfterAdjustment: Double?
)

/** 单个菜品特征 */
data class DishFeature(
    @SerializedName("name") val name: String,
    @SerializedName("estimated_weight") val estimatedWeight: Int?,
    @SerializedName("estimated_calories") val estimatedCalories: Double?,
    @SerializedName("estimated_protein") val estimatedProtein: Double?,
    @SerializedName("estimated_fat") val estimatedFat: Double?,
    @SerializedName("estimated_carbs") val estimatedCarbs: Double?
)

/** 餐前餐后对比记录（用于本地状态管理） */
data class MealComparisonRecord(
    val comparisonId: Int,
    val beforeImageUrl: String?,
    val beforeLocalUri: String? = null,
    val afterImageUrl: String? = null,
    val afterLocalUri: String? = null,
    val beforeFeatures: MealFeatures? = null,
    val consumptionRatio: Double? = null,
    val originalCalories: Double? = null,
    val netCalories: Double? = null,
    val status: String = "pending_after"
)

/** 历史对比记录条目 */
data class MealComparisonHistoryItem(
    @SerializedName("id") val id: Int,
    @SerializedName("user_id") val userId: Int,
    @SerializedName("before_image_url") val beforeImageUrl: String?,
    @SerializedName("after_image_url") val afterImageUrl: String?,
    @SerializedName("before_features") val beforeFeaturesJson: String?,
    @SerializedName("after_features") val afterFeaturesJson: String?,
    @SerializedName("consumption_ratio") val consumptionRatio: Double?,
    @SerializedName("original_calories") val originalCalories: Double?,
    @SerializedName("net_calories") val netCalories: Double?,
    @SerializedName("original_protein") val originalProtein: Double?,
    @SerializedName("original_fat") val originalFat: Double?,
    @SerializedName("original_carbs") val originalCarbs: Double?,
    @SerializedName("net_protein") val netProtein: Double?,
    @SerializedName("net_fat") val netFat: Double?,
    @SerializedName("net_carbs") val netCarbs: Double?,
    @SerializedName("status") val status: String?,
    @SerializedName("comparison_analysis") val comparisonAnalysis: String?,
    @SerializedName("created_at") val createdAt: String?,
    @SerializedName("updated_at") val updatedAt: String?
){
     // 懒属性：解析JSON字符串为对象
    val beforeFeatures: MealFeatures?
        get() = parseMealFeatures(beforeFeaturesJson)

    val afterFeatures: MealFeatures?
        get() = parseMealFeatures(afterFeaturesJson)

    companion object {
        fun parseMealFeatures(json: String?): MealFeatures? {
            if (json.isNullOrBlank()) return null
            return try {
                com.google.gson.Gson().fromJson(json, MealFeatures::class.java)
            } catch (e: Exception) {
                null
            }
        }
    }
}

/** 历史对比列表响应 */
data class MealComparisonHistoryResponse(
    @SerializedName("msg") val msg: String?,
    @SerializedName("code") val code: Int,
    @SerializedName("data") val data: List<MealComparisonHistoryItem>?
)

/** 对比记录详情响应 */
data class MealComparisonDetailResponse(
    @SerializedName("msg") val msg: String?,
    @SerializedName("code") val code: Int,
    @SerializedName("data") val data: MealComparisonHistoryItem?
)

/** 保存对比结果请求 */
data class SaveMealComparisonRequest(
    @SerializedName("comparison_id") val comparisonId: Int,
    @SerializedName("adjusted_ratio") val adjustedRatio: Double
)

/** 保存对比结果响应 */
data class SaveMealComparisonResponse(
    @SerializedName("code") val code: Int,
    @SerializedName("message") val message: String?,
    @SerializedName("data") val data: Map<String, Any>?
)
