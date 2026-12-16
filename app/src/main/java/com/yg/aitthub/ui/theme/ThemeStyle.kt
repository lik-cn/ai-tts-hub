package com.yg.aitthub.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.yg.aitthub.data.model.AppThemeStyle

/**
 * 当前视觉风格。
 *
 * 由 [AiTtsHubTheme] 注入，组件层直接 `LocalThemeStyle.current` 读取。
 * 默认值 GLASS：既保证旧调用方不传参也能工作，也对应 AppState 的向后兼容默认。
 */
val LocalThemeStyle = compositionLocalOf { AppThemeStyle.GLASS }

/** 用户可见名称，设置页切换器可直接用。 */
val AppThemeStyle.displayName: String
    get() = when (this) {
        AppThemeStyle.GLASS -> "Liquid Glass"
        AppThemeStyle.APPLE -> "Soft Neumorphism"
        AppThemeStyle.DARK -> "Soft Neumorphism · 深色"
    }

/** 顺序切换，供设置页点击循环使用。 */
fun AppThemeStyle.next(): AppThemeStyle = when (this) {
    AppThemeStyle.GLASS -> AppThemeStyle.APPLE
    AppThemeStyle.APPLE -> AppThemeStyle.DARK
    AppThemeStyle.DARK -> AppThemeStyle.GLASS
}

/**
 * 一套风格的组件级几何/装饰约束。
 *
 * 只放「形状 + 描边 + 高光」这类跨组件共享的决策，不放颜色：
 * 颜色统一走 MaterialTheme.colorScheme 与 Color.kt 里的主题 token，
 * 避免这里和色板出现两份真相。
 */
data class StyleSpec(
    /** 主按钮/胶囊圆角 */
    val buttonRadius: Dp,
    /** 卡片圆角 */
    val cardRadius: Dp,
    /** 大面板/底部弹层圆角 */
    val panelRadius: Dp,
    /** 输入框圆角 */
    val fieldRadius: Dp,
    /** 标签/Chip 圆角 */
    val chipRadius: Dp,
    /** 是否需要显式描边 */
    val hasBorder: Boolean,
    /** 描边宽度 */
    val borderWidth: Dp,
    /** 是否需要内侧玻璃高光 */
    val hasGlassHighlight: Boolean,
    /** 是否绘制背景光场（LiquidBackdrop） */
    val useGlassBackdrop: Boolean,
    /** 卡片默认抬升高度 */
    val elevation: Dp,
)

/** 组件层读取当前风格的几何 token；默认值为玻璃风。 */
val LocalStyleTokens = compositionLocalOf { StyleTokens.Glass }

/**
 * 三套风格的统一组件配置入口。
 *
 * 用法：
 * ```
 * val tokens = StyleTokens.current()
 * RoundedCornerShape(tokens.cardRadius)
 * if (tokens.hasBorder) BorderStroke(tokens.borderWidth, ...)
 * ```
 */
object StyleTokens {
/** Liquid Glass: generous continuous radii and luminous, thin edges. */
    val Glass = StyleSpec(
        buttonRadius = 22.dp,
        cardRadius = 28.dp,
        panelRadius = 34.dp,
        fieldRadius = 20.dp,
        chipRadius = 18.dp,
        hasBorder = true,
        borderWidth = 1.dp,
        hasGlassHighlight = true,
        useGlassBackdrop = true,
        elevation = 12.dp,
    )

    /** Soft Neumorphism: compact geometry and solid tactile planes. */
    val Apple = StyleSpec(
        buttonRadius = 16.dp,
        cardRadius = 20.dp,
        panelRadius = 26.dp,
        fieldRadius = 14.dp,
        chipRadius = 14.dp,
        hasBorder = false,
        borderWidth = 0.dp,
        hasGlassHighlight = false,
        useGlassBackdrop = false,
        elevation = 7.dp,
    )

    /** 深色工具：小圆角、清晰发丝边框、信息密度优先。 */
    val Dark = StyleSpec(
        buttonRadius = 8.dp,
        cardRadius = 10.dp,
        panelRadius = 12.dp,
        fieldRadius = 8.dp,
        chipRadius = 6.dp,
        hasBorder = true,
        borderWidth = 1.dp,
        hasGlassHighlight = false,
        useGlassBackdrop = false,
        elevation = 0.dp,
    )

    fun of(style: AppThemeStyle): StyleSpec = when (style) {
        AppThemeStyle.GLASS -> Glass
        AppThemeStyle.APPLE -> Apple
        AppThemeStyle.DARK -> Dark
    }

    /** 当前主题的组件 token（Composable 读取）。 */
    @Composable
    fun current(): StyleSpec = LocalStyleTokens.current
}
