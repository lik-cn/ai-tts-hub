plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

android {
    namespace = "com.yg.aitthub"
    /*
     * ColorOS 17 基于 Android 17（API 37）。
     *
     * 这里 compileSdk 停在 36，不是漏改：
     * compileSdk 37 要求 AGP 9.x，而 AGP 9 引入了「内置 Kotlin」，
     * 必须移除 kotlin-android 插件、Gradle 升到 9.x、Kotlin 升到 2.2.10+，
     * 是一次连锁的构建链重写。本项目没有用到任何 API 37 专属接口，
     * 编译目标停在 36 不影响在 Android 17 上运行 —— 运行时行为由 targetSdk 决定。
     *
     * 等真正需要 API 37 接口时再整体迁移 AGP 9，届时单独验证。
     */
    compileSdk = 36

    defaultConfig {
        applicationId = "com.yg.aitthub"
        minSdk = 26
        /*
         * targetSdk 刻意停在 36，而不是 37。
         *
         * 这不是偷懒，是权衡后的选择。API 37 带来三个会打断核心功能的强制项：
         *
         * 1) 本地网络权限（ACCESS_LOCAL_NETWORK）
         *    targetSdk>=37 时，访问本地网络地址默认被静默阻断（表现为超时，
         *    不报错）。本地 TTS 服务的核心就是 127.0.0.1 监听 + 阅读软件回连。
         *    官方文档明确写了「旧版应用（<37）会获得隐式授权」。
         *
         * 2) 后台音频加固
         *    targetSdk>=37 时，后台调用音频 API 必须有带 WIU 的前台服务，
         *    否则播放被静默静音 —— 没有任何异常可捕获。
         *    对话播讲/试听都是后台播放场景。
         *
         * 3) 跨资料环回流量默认屏蔽
         *    对分屏/工作资料场景下的本地服务调用有影响。
         *
         * 停在 36 依然是完全合规的（Google Play 目前要求 35+），
         * 同时保留 specialUse 前台服务、edge-to-edge 等 API 36 能力。
         * 等这三个能力有干净的适配方案后再升 37。
         */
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
    testImplementation("junit:junit:4.13.2")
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
    // Compose sibling backdrop blur for floating glass surfaces (Android RenderEffect path).
    implementation("dev.chrisbanes.haze:haze:1.5.3")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    debugImplementation("androidx.compose.ui:ui-tooling")

    implementation("androidx.navigation:navigation-compose:2.9.0")

    // 成品播放器：MediaSessionCompat + 通知栏 MediaStyle 控制
    implementation("androidx.media:media:1.7.0")

    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")

    implementation("androidx.security:security-crypto:1.1.0-alpha06")
}
