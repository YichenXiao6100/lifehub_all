package com.example.lifehub.network

import android.util.Log
import com.example.lifehub.BuildConfig
import com.example.lifehub.data.UserSession
import java.util.concurrent.TimeUnit
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory

/** Retrofit客户端单例 */
object RetrofitClient {

    private const val TAG = "RetrofitClient"
    // USB 真机调试默认走 adb reverse：手机 127.0.0.1 -> 电脑 8000
    private const val FALLBACK_BASE_URL = "http://127.0.0.1:8000/"

    private val publicPaths = setOf(
        "/api/user/register",
        "/api/user/data",
        "/api/user/login",
        "/api/user/refresh",
        "/health",
        "/docs",
        "/redoc",
        "/openapi.json",
        "/"
    )

    // 统一从 BuildConfig 读取后端地址，自动补齐末尾斜杠。
    // 示例：
    // - USB 真机（adb reverse）：http://127.0.0.1:8000/
    // - 模拟器：                 http://10.0.2.2:8000/
    // - 局域网真机：             http://192.168.x.x:8000/
    private val normalizedBaseUrl: String by lazy {
        val configured = BuildConfig.BASE_URL.trim().ifBlank { FALLBACK_BASE_URL }
        val normalized = configured.trimEnd('/') + "/"
        Log.i(TAG, "Using BASE_URL: $normalized")
        normalized
    }

    /** 返回餐前餐后图片接口基础地址（不带末尾/） */
    fun getFoodImageBaseUrl(): String = normalizedBaseUrl.removeSuffix("/") + "/api/food/images"

    /** 拼接餐前餐后图片完整地址，若已是完整URL则原样返回 */
    fun buildFoodImageUrl(imagePath: String?): String? {
        if (imagePath.isNullOrBlank()) return null
        if (imagePath.startsWith("http://") || imagePath.startsWith("https://")) return imagePath

        val normalizedPath = if (imagePath.startsWith("/")) imagePath else "/$imagePath"
        return getFoodImageBaseUrl() + normalizedPath
    }

    /** 拼接后端返回的通用相对路径（如 /api/user/avatar/xxx） */
    fun buildAbsoluteUrl(path: String?): String? {
        if (path.isNullOrBlank()) return null
        if (path.startsWith("http://") || path.startsWith("https://")) return path
        val normalizedPath = if (path.startsWith("/")) path else "/$path"
        return normalizedBaseUrl.removeSuffix("/") + normalizedPath
    }

    /**
     * Auth Token拦截器 - Phase 53
     * 自动从Keystore安全存储中读取Access Token，添加到请求头
     * 跳过不需要认证的接口（登录、注册、健康检查等）
     */
    private val authInterceptor = Interceptor { chain ->
        val originalRequest = chain.request()
        val path = originalRequest.url.encodedPath

        // 检查是否为公开接口
        val isPublicPath = publicPaths.any { path.equals(it, ignoreCase = true) }

        if (isPublicPath) {
            Log.d(TAG, "📌 跳过认证: $path (公开接口)")
            chain.proceed(originalRequest)
        } else {
            Log.d(TAG, "🔐 需要认证的请求: $path")
            try {
                val token = UserSession.getAccessToken()
                Log.d(TAG, "📖 读取Token结果: ${if (token != null) "✅ 获得 ${token.length} 字符" else "❌ Token为null"}")

                if (token != null && token.isNotEmpty()) {
                    Log.d(TAG, "✅ 添加Authorization头: Bearer ${token.take(30)}...")
                    val authenticatedRequest = originalRequest.newBuilder()
                        .header("Authorization", "Bearer $token")
                        .build()
                    chain.proceed(authenticatedRequest)
                } else {
                    Log.w(TAG, "⚠️ Token为空或null，发送无认证请求 (路径: $path)")
                    chain.proceed(originalRequest)
                }
            } catch (e: Exception) {
                Log.e(TAG, "❌ 读取Auth Token异常: ${e.message}", e)
                chain.proceed(originalRequest)
            }
        }
    }

    /** 401拦截器：受保护接口返回未授权时，强制清理会话并回到登录页 */
    private val authExpiredInterceptor = Interceptor { chain ->
        val request = chain.request()
        val path = request.url.encodedPath
        val isPublicPath = publicPaths.any { path.equals(it, ignoreCase = true) }

        val response = chain.proceed(request)
        if (!isPublicPath && response.code == 401) {
            Log.w(TAG, "401 Unauthorized on $path, force logout")
            UserSession.logoutByTokenExpired()
        }
        response
    }

    /** 配置OkHttp客户端 */
    private val okHttpClient: OkHttpClient by lazy  {
        val loggingInterceptor =
                HttpLoggingInterceptor().apply {
                    level = HttpLoggingInterceptor.Level.BODY
                    // 添加日志输出，用于诊断JSON返回数据
                    redactHeader("Authorization")
                }

        OkHttpClient.Builder()
                .addInterceptor(authInterceptor)
            .addInterceptor(authExpiredInterceptor)
                .addInterceptor(loggingInterceptor)
                .connectTimeout(30, TimeUnit.SECONDS)
                .readTimeout(90, TimeUnit.SECONDS) // 增加读取超时到90秒，因为需要分析多个菜品
                .writeTimeout(30, TimeUnit.SECONDS)
                .build()
    }

    /** Retrofit实例 */
    private val retrofit: Retrofit by lazy {
        Retrofit.Builder()
                .baseUrl(normalizedBaseUrl)
                .client(okHttpClient)
                .addConverterFactory(GsonConverterFactory.create())
                .build()
    }

    /** API服务实例 */
    val apiService: ApiService by lazy { retrofit.create(ApiService::class.java) }
}
