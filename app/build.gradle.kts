import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

val localProperties = Properties().apply {
    val localPropertiesFile = rootProject.file("local.properties")
    if (localPropertiesFile.exists()) {
        localPropertiesFile.inputStream().use { load(it) }
    }
}

val amapApiKey =
    (project.findProperty("AMAP_API_KEY") as String?)
        ?: localProperties.getProperty("AMAP_API_KEY")
        ?: "YOUR_AMAP_API_KEY_HERE"

val configuredBaseUrl =
    (project.findProperty("BASE_URL") as String?)
        ?: localProperties.getProperty("BASE_URL")
        ?: "http://127.0.0.1:8000/"

// 清洗本地配置：允许用户在 local.properties 里误写引号，统一去掉。
val sanitizedBaseUrl = configuredBaseUrl.trim().removeSurrounding("\"")
val normalizedBaseUrl = sanitizedBaseUrl.ifBlank { "http://127.0.0.1:8000/" }
    .let { if (it.endsWith("/")) it else "$it/" }

android {
    namespace = "com.example.lifehub"
    compileSdk {
        version = release(36)
    }

    defaultConfig {
        applicationId = "com.example.lifehub"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"

        // 高德地图Key支持从 local.properties 或 gradle.properties 注入：AMAP_API_KEY=你的Key
        manifestPlaceholders["AMAP_API_KEY"] = amapApiKey

        // 从 local.properties 或 gradle.properties 读取 BASE_URL，未配置时默认走 USB 真机 adb reverse
        buildConfigField("String", "BASE_URL", "\"$normalizedBaseUrl\"")

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        debug {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
        buildConfig = true // 确保启用 BuildConfig
    }

    // 支持 16KB 页面大小（Android 15+ 要求）
    packaging {
        jniLibs {
            useLegacyPackaging = false
        }
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)

    // ViewModel for Compose
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.7.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.7.0")

    // Navigation Compose
    implementation("androidx.navigation:navigation-compose:2.7.6")

    // Icons Extended
    implementation("androidx.compose.material:material-icons-extended:1.5.4")

    // Coil for image loading
    implementation("io.coil-kt:coil-compose:2.5.0")

    // Retrofit for network requests
    implementation("com.squareup.retrofit2:retrofit:2.9.0")
    implementation("com.squareup.retrofit2:converter-gson:2.9.0")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("com.squareup.okhttp3:logging-interceptor:4.12.0")

    // Coroutines
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.7.3")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.7.3")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.7.3")

    // CameraX (更新到 1.4.0+ 以支持 16KB 页面对齐)
    implementation("androidx.camera:camera-camera2:1.4.0")
    implementation("androidx.camera:camera-lifecycle:1.4.0")
    implementation("androidx.camera:camera-view:1.4.0")

    // Accompanist Permissions (更新到最新版本)
    implementation("com.google.accompanist:accompanist-permissions:0.35.0-alpha")

    // Google Play Services Location
    implementation("com.google.android.gms:play-services-location:21.0.1")

    // Vico Charts - Phase 17: 热量收支图表
    implementation("com.patrykandpatrick.vico:compose:1.13.1")
    implementation("com.patrykandpatrick.vico:compose-m3:1.13.1")
    implementation("com.patrykandpatrick.vico:core:1.13.1")

    // ONNX Runtime - Phase 29: 端侧AI推理
    implementation("com.microsoft.onnxruntime:onnxruntime-android:1.16.3")

    // 高德地图SDK - Phase 23: 地图SDK集成
    // 使用3D地图SDK（包名为com.amap.api.maps.*）
    // 注意：3dmap已内置location库，不能再单独依赖location，否则会类冲突
    implementation("com.amap.api:3dmap:9.6.0")
    implementation("com.amap.api:search:9.7.0")

    // Room - Phase 34: 本地离线存储
    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    implementation(libs.androidx.material3)
    ksp(libs.room.compiler)

    // Health Connect - Phase 44: 健康数据读写
    implementation("androidx.health.connect:connect-client:1.1.0-alpha10")

    // DataStore - Phase 53: 配置存储（替代SharedPreferences）
    implementation("androidx.datastore:datastore-preferences:1.0.0")

    // Coroutines Test - Phase 34: 测试协程
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.7.3")

    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}
