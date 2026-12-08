plugins {
    // AGP 8.10 才正式支持 compileSdk 36（Android 16）。
    // 8.7.x 编译 API 36 会直接报 "compileSdk 36 requires AGP 8.9.0 or higher"。
    id("com.android.application") version "8.10.1" apply false
    id("org.jetbrains.kotlin.android") version "2.1.21" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.1.21" apply false
    id("org.jetbrains.kotlin.plugin.serialization") version "2.1.21" apply false
}
