package com.example.lifehub.data

import com.google.gson.annotations.SerializedName

/** RAG引用来源 */
data class CitationItem(
        @SerializedName("source") val source: String? = null,
        @SerializedName("entry") val entry: String? = null,
        @SerializedName("distance") val distance: Double? = null,
        @SerializedName("calories") val calories: Double? = null,
        @SerializedName("protein") val protein: Double? = null,
        @SerializedName("fat") val fat: Double? = null,
        @SerializedName("carbs") val carbs: Double? = null,
        @SerializedName("allergen_codes") val allergenCodes: List<String>? = null,
        @SerializedName("ingredients") val ingredients: List<String>? = null,
        @SerializedName("direct_allergen_codes") val directAllergenCodes: List<String>? = null,
        @SerializedName("hidden_allergen_codes") val hiddenAllergenCodes: List<String>? = null,
        @SerializedName("hidden_allergen_notes") val hiddenAllergenNotes: String? = null
)

/** 烹饪方式对比项（Phase 50） */
data class CookingMethodItem(
        @SerializedName("method") val method: String,
        @SerializedName("calories") val calories: Double,
        @SerializedName("fat") val fat: Double,
        @SerializedName("description") val description: String
)

/** 菜品营养数据 */
data class FoodData(
        @SerializedName("name") val name: String,
        @SerializedName("calories") val calories: Double,
        @SerializedName("protein") val protein: Double,
        @SerializedName("fat") val fat: Double,
        @SerializedName("carbs") val carbs: Double,
        @SerializedName("recommendation") val recommendation: String,
        @SerializedName("citations") val citations: List<CitationItem>? = null,
        @SerializedName("recipe_citations") val recipeCitations: List<CitationItem>? = null,
        @SerializedName("fusion_strategy") val fusionStrategy: String? = null,
        @SerializedName("allergens") val allergens: List<String>? = null,
        @SerializedName("allergen_reasoning") val allergenReasoning: String? = null,
        // Phase 50: 烹饪方式热量差异对比
        @SerializedName("cooking_method_comparisons") val cookingMethodComparisons: List<CookingMethodItem>? = null
)
