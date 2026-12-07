package com.yg.aitthub.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * 「柔光玻璃」主题。
 *
 * 排版依据 mintlify：
 * - 全系 Inter（Android 用系统 sans-serif 代替，字重与字距严格对齐）
 * - 标题 600 字重 + 负字距
 * - 正文 400，行高 1.5
 * - 标签 500，微标签 600 + 0.5px 字距
 */

private val LightScheme = lightColorScheme(
    primary = PillBlack,
    onPrimary = Color_White,
    primaryContainer = FieldFill,
    onPrimaryContainer = Ink,
    secondary = AccentGreenDeep,
    onSecondary = Color_White,
    secondaryContainer = FieldFillAlt,
    onSecondaryContainer = InkSoft,
    tertiary = AccentBlue,
    onTertiary = Color_White,
    tertiaryContainer = FieldFillAlt,
    onTertiaryContainer = InkSoft,
    background = Canvas,
    onBackground = Ink,
    surface = GlassFill,
    onSurface = Ink,
    surfaceVariant = FieldFill,
    onSurfaceVariant = Muted,
    surfaceContainerHigh = GlassFillStrong,
    outline = Color_OutlineLight,
    outlineVariant = Color_OutlineSoft,
    error = Danger,
    onError = Color_White,
    errorContainer = Color_ErrorSoft,
    onErrorContainer = Danger,
)

private val DarkScheme = darkColorScheme(
    primary = DarkPill,
    onPrimary = DarkPillText,
    primaryContainer = DarkField,
    onPrimaryContainer = DarkInk,
    secondary = AccentGreen,
    onSecondary = DarkCanvas,
    secondaryContainer = DarkField,
    onSecondaryContainer = DarkInk,
    tertiary = AccentBlue,
    onTertiary = Color_White,
    tertiaryContainer = DarkField,
    onTertiaryContainer = DarkInk,
    background = DarkCanvas,
    onBackground = DarkInk,
    surface = DarkGlass,
    onSurface = DarkInk,
    surfaceVariant = DarkField,
    onSurfaceVariant = DarkMuted,
    surfaceContainerHigh = DarkGlassSoft,
    outline = Color_OutlineDark,
    outlineVariant = Color_OutlineDarkSoft,
    error = Danger,
    onError = Color_White,
    errorContainer = Color_ErrorSoftDark,
    onErrorContainer = Color(0xFFFFB4AB),
)

/**
 * 圆角：mintlify xs4/sm6/md8/lg12/xl16/xxl24/full9999
 * 参考图的面板圆角更大，取 xxl(24) 与 28 之间。
 */
private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

/**
 * 排版：严格按 mintlify 的层级与字距。
 */
private val AppTypography = Typography(
    /** heading-2 (36px) 缩到手机尺寸 */
    displayLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 34.sp,
        lineHeight = 38.sp,
        letterSpacing = (-0.9).sp,
    ),
    /** heading-3 (28px) */
    displayMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 28.sp,
        lineHeight = 34.sp,
        letterSpacing = (-0.5).sp,
    ),
    /** heading-4 (22px) */
    displaySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 24.sp,
        lineHeight = 31.sp,
        letterSpacing = (-0.3).sp,
    ),
    /** heading-5 (18px) */
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 26.sp,
        letterSpacing = 0.sp,
    ),
    /** 区块标题：对应图中 Category / Price */
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 19.sp,
        lineHeight = 25.sp,
        letterSpacing = (-0.1).sp,
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 16.sp,
        lineHeight = 22.sp,
        letterSpacing = 0.sp,
    ),
    titleSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.sp,
    ),
    /** body-md 16/400/1.5 */
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 24.sp,
        letterSpacing = 0.sp,
    ),
    /** body-sm 14/400/1.5 */
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 21.sp,
        letterSpacing = 0.sp,
    ),
    /** caption 13/400 */
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 19.sp,
        letterSpacing = 0.sp,
    ),
    /** button-md 14/500 */
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 15.sp,
        lineHeight = 18.sp,
        letterSpacing = 0.sp,
    ),
    /** micro 12/500 */
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 13.sp,
        lineHeight = 17.sp,
        letterSpacing = 0.1.sp,
    ),
    /** micro-uppercase 11/600/0.5px */
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 11.sp,
        lineHeight = 15.sp,
        letterSpacing = 0.5.sp,
    ),
)

/** 等宽：Geist Mono 的系统替代 */
val MonoStyle = TextStyle(
    fontFamily = FontFamily.Monospace,
    fontSize = 12.sp,
    lineHeight = 18.sp,
    letterSpacing = 0.sp,
)

/** 大号标题，用于首页状态 */
val DisplayStyle = TextStyle(
    fontFamily = FontFamily.SansSerif,
    fontWeight = FontWeight.SemiBold,
    fontSize = 30.sp,
    lineHeight = 36.sp,
    letterSpacing = (-0.8).sp,
)

@Composable
fun AiTtsHubTheme(
    darkTheme: Boolean = androidx.compose.foundation.isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkScheme else LightScheme,
        typography = AppTypography,
        shapes = AppShapes,
        content = content,
    )
}
