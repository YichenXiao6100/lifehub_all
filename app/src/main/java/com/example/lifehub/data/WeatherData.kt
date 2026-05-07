package com.example.lifehub.data

data class WeatherResponse(
    val code: Int,
    val message: String,
    val data: WeatherData?
)

data class WeatherData(
    val address: String?,
    val province : String?,
    val city : String?,
    val adcode : String?,
    val temperature: Double?,
    val humidity : Double?,
    val windspeed: Double?,
    val winddirection: String?,
    val weather: String?,
    val weathercode: Int?,
    val time: String?,
    val source:String?,
    val latitude: Double?,
    val longitude: Double?,
)

data class HourlyWeather(
    val time: List<String>?,
    val temperature_2m: List<Double>?,
    val precipitation: List<Double>?
)

// ==================== Phase 33: Plan B 天气动态调整数据模型 ====================

/** 天气评估结果（对应后端 WeatherAssessment） */
data class WeatherAssessment(
    val is_bad_weather: Boolean,
    val severity: String,       // good / mild / moderate / severe / unknown
    val description: String,
    val temperature: Double?,
    val windspeed: Double?,
    val weathercode: Int?,
    val recommendation: String,
    val warnings: List<String>?,
    val humidity: Double? = null
)

/** Plan B 室内替代运动项（对应后端 PlanBAlternative） */
data class PlanBAlternative(
    val exercise_name: String,
    val exercise_type: String,
    val duration: Int,
    val calories: Double,
    val is_indoor: Boolean,
    val description: String,
    val mets_value: Double?,
    val rationale: String? = null
)

/** 高德 POI / 兜底地点（对应后端 alternative_locations 元素） */
data class PlanBLocationRow(
    val poi_id: String? = null,
    val name: String? = null,
    val address: String? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val city: String? = null,
    val district: String? = null,
    val type_name: String? = null,
    val distance: Double? = null,
    val is_fallback: Boolean? = null
)

/** Plan B 响应数据（对应后端 PlanBData） */
data class PlanBData(
    val plan_id: Int,
    val weather: WeatherAssessment,
    val need_plan_b: Boolean,
    val original_calories: Double,
    val alternatives: List<PlanBAlternative>,
    val plan_b_total_calories: Double,
    val reason: String,
    val detailed_advice: String? = null,
    val alternative_locations: List<PlanBLocationRow>? = null,
    val advice_bullets: List<String>? = null,
    val forced_trigger: Boolean? = null,
    val original_duration_minutes: Int? = null
)

/** Plan B 响应（对应后端 PlanBResponse） */
data class PlanBResponse(
    val code: Int,
    val message: String,
    val data: PlanBData?
)
