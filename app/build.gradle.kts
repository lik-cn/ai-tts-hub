plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

android {
    namespace = "com.yg.aitthub"
    // ColorOS 17 = Android 16（API 36）。
    // compileSdk 提到 36 才能用上 specialUse 前台服务、新的 edge-to-edge 行为。
    compileSdk = 36

    defaultConfig {
        applicationId = "com.yg.aitthub"
        minSdk = 26
        // targetSdk 35 在 Android 16 上会进兼容模式：
        // 系统会强行套用旧行为（edge-to-edge 退回、前台服务类型校验放宽），
        // 表现是布局错位 + 服务被异常清理。必须对齐到 36。
        targetSdk = 36
        versionCode = 3
        versionName = "0.2.0"
        vectorDrawables { useSupportLibrary = true }
    }

    signingConfigs {
        create("release") {
            // 固定签名：仓库内自带的 PKCS12 密钥，保证每次 CI 构建签名一致，
            // 用户可以直接覆盖安装，不会报「签名不一致」。
            storeFile = file("release.p12")
            storeType = "PKCS12"
            storePassword = "aitts123456"
            keyAlias = "aitts"
            keyPassword = "aitts123456"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName("release")
        }
        debug {
            applicationIdSuffix = ".debug"
            // debug 也用同一把钥匙，避免 debug/release 互相覆盖时签名冲突
            signingConfig = signingConfigs.getByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    packaging { resources { excludes += "/META-INF/{AL2.0,LGPL2.1}" } }
}

dependencies {
    // Kotlin 2.1 的 Compose 编译器插件生成的新调用需要较新的 runtime
    val composeBom = platform("androidx.compose:compose-bom:2025.05.01")
    implementation(composeBom)

    implementation("androidx.core:core-ktx:1.16.0")
    // activity 1.10+ 才提供 API 36 的 edge-to-edge 与系统栏 API
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.9.1")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.9.1")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.1")

    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    debugImplementation("androidx.compose.ui:ui-tooling")

    implementation("androidx.navigation:navigation-compose:2.9.0")

    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")

    implementation("androidx.security:security-crypto:1.1.0-alpha06")
    implementation("org.nanohttpd:nanohttpd:2.3.1")
}
