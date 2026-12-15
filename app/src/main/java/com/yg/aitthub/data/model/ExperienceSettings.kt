package com.yg.aitthub.data.model

import kotlinx.serialization.Serializable

@Serializable enum class VisualStyle(val label: String) { GLASS("Liquid Glass"), NEUMORPHISM("Soft Neumorphism") }
@Serializable enum class Appearance(val label: String) { SYSTEM("跟随系统"), LIGHT("浅色"), DARK("深色") }

@Serializable
data class ExperienceSettings(
    val visualStyle: VisualStyle = VisualStyle.GLASS,
    val appearance: Appearance = Appearance.SYSTEM,
    val reduceMotion: Boolean = false,
    val lowPowerEffects: Boolean = false,
) {
    fun isDark(systemDark: Boolean): Boolean = when (appearance) {
        Appearance.SYSTEM -> systemDark
        Appearance.LIGHT -> false
        Appearance.DARK -> true
    }
}

/** Old settings remain readable; migration does not change any business data. */
fun AppState.effectiveExperience(): ExperienceSettings = experience ?: when (themeStyle) {
    AppThemeStyle.GLASS -> ExperienceSettings()
    AppThemeStyle.APPLE -> ExperienceSettings(VisualStyle.NEUMORPHISM, Appearance.LIGHT)
    AppThemeStyle.DARK -> ExperienceSettings(VisualStyle.NEUMORPHISM, Appearance.DARK)
}

@Serializable enum class PlayerLayout(val label: String) { CLASSIC("经典"), IMMERSIVE("沉浸"), VINYL("唱机"), LYRICS("阅读") }
@Serializable enum class CoverMode(val label: String) { ARTWORK("封面"), VINYL("黑胶"), VISUALIZER("频谱"), LYRICS("原文") }
@Serializable enum class LyricsMode(val label: String) { FOCUS("聚焦"), FLOW("流式"), KARAOKE("逐字") }
@Serializable enum class BackgroundIntensity(val label: String, val strength: Float) {
    OFF("关闭", 0f), LOW("低", .12f), MEDIUM("中", .22f), HIGH("高", .32f)
}

@Serializable
data class PlayerExperience(
    val layout: PlayerLayout = PlayerLayout.IMMERSIVE,
    val coverMode: CoverMode = CoverMode.ARTWORK,
    val albumAmbientEnabled: Boolean = true,
    val dynamicLyricsBackgroundEnabled: Boolean = false,
    val backgroundIntensity: BackgroundIntensity = BackgroundIntensity.LOW,
    val lyricsMode: LyricsMode = LyricsMode.FLOW,
    val motionEnabled: Boolean = true,
)
