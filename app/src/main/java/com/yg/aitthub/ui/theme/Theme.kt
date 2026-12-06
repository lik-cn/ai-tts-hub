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
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * ElevenLabs 风格主题。
 *
 * 排版规则（规范核心）：
 * - Display 用衬线体、字重 300，永不加粗 —— 这是品牌签名
 * - 正文用无衬线、字重 400，字距 +0.15~0.18px
 * - 大写标签 12sp / 600 / 字距 0.96px
 */

/** 衬线显示字体：Waldenburg 的开源替代用系统 serif */
val DisplayFont = FontFamily.Serif
val BodyFont = FontFamily.SansSerif

private val LightScheme = lightColorScheme(
    primary = InkPrimary,
    onPrimary = OnPrimary,
    primaryContainer = SurfaceStrong,
    onPrimaryContainer = Ink,
    secondary = BodyStrong,
    onSecondary = OnPrimary,
    secondaryContainer = SurfaceStrong,
    onSecondaryContainer = BodyStrong,
    tertiary = Muted,
    onTertiary = OnPrimary,
    tertiaryContainer = SurfaceStrong,
    onTertiaryContainer = Muted,
    background = Canvas,
    onBackground = Ink,
    surface = SurfaceCard,
    onSurface = Ink,
    surfaceVariant = SurfaceStrong,
    onSurfaceVariant = Muted,
    surfaceContainerHigh = SurfaceCard,
    outline = Hairline,
    outlineVariant = HairlineSoft,
    error = SemanticError,
    onError = OnPrimary,
    errorContainer = Color_ErrorContainerLight,
    onErrorContainer = SemanticError,
)

private val DarkScheme = darkColorScheme(
    primary = Color_DarkPrimary,
    onPrimary = Ink,
    primaryContainer = DarkSurfaceStrong,
    onPrimaryContainer = DarkTextPrimary,
    secondary = DarkTextBody,
    onSecondary = Ink,
    secondaryContainer = DarkSurfaceStrong,
    onSecondaryContainer = DarkTextPrimary,
    tertiary = DarkTextMuted,
    onTertiary = Ink,
    tertiaryContainer = DarkSurfaceStrong,
    onTertiaryContainer = DarkTextMuted,
    background = DarkCanvas,
    onBackground = DarkTextPrimary,
    surface = DarkSurfaceCard,
    onSurface = DarkTextPrimary,
    surfaceVariant = DarkSurfaceStrong,
    onSurfaceVariant = DarkTextMuted,
    surfaceContainerHigh = DarkSurfaceCard,
    outline = DarkHairline,
    outlineVariant = DarkHairline,
    error = SemanticError,
    onError = OnPrimary,
    errorContainer = Color_ErrorContainerDark,
    onErrorContainer = Color(0xFFFFD9DD),
)

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),   // xs
    small = RoundedCornerShape(8.dp),        // md
    medium = RoundedCornerShape(12.dp),      // lg
    large = RoundedCornerShape(16.dp),       // xl — 卡片
    extraLarge = RoundedCornerShape(24.dp),  // xxl — 色球卡
)

/**
 * 排版层级。
 * Display 一律 300 字重 + 负字距；正文 400 + 正字距。
 */
private val AppTypography = Typography(
    displayLarge = TextStyle(
        fontFamily = DisplayFont,
        fontWeight = FontWeight.Light,       // 300
        fontSize = 40.sp,
        lineHeight = 44.sp,
        letterSpacing = (-1.2).sp,
    ),
    displayMedium = TextStyle(
        fontFamily = DisplayFont,
        fontWeight = FontWeight.Light,
        fontSize = 34.sp,
        lineHeight = 38.sp,
        letterSpacing = (-0.9).sp,
    ),
    displaySmall = TextStyle(
        fontFamily = DisplayFont,
        fontWeight = FontWeight.Light,
        fontSize = 28.sp,
        lineHeight = 33.sp,
        letterSpacing = (-0.5).sp,
    ),
    headlineMedium = TextStyle(
        fontFamily = DisplayFont,
        fontWeight = FontWeight.Light,
        fontSize = 24.sp,
        lineHeight = 29.sp,
        letterSpacing = 0.sp,
    ),
    titleLarge = TextStyle(
        fontFamily = BodyFont,
        fontWeight = FontWeight.Medium,      // 500
        fontSize = 20.sp,
        lineHeight = 27.sp,
        letterSpacing = 0.sp,
    ),
    titleMedium = TextStyle(
        fontFamily = BodyFont,
        fontWeight = FontWeight.Medium,
        fontSize = 17.sp,
        lineHeight = 24.sp,
        letterSpacing = 0.18.sp,
    ),
    titleSmall = TextStyle(
        fontFamily = BodyFont,
        fontWeight = FontWeight.Medium,
        fontSize = 15.sp,
        lineHeight = 21.sp,
        letterSpacing = 0.15.sp,
    ),
    bodyLarge = TextStyle(
        fontFamily = BodyFont,
        fontWeight = FontWeight.Normal,      // 400
        fontSize = 16.sp,
        lineHeight = 24.sp,
        letterSpacing = 0.16.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = BodyFont,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp,
        letterSpacing = 0.15.sp,
    ),
    bodySmall = TextStyle(
        fontFamily = BodyFont,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 19.sp,
        letterSpacing = 0.13.sp,
    ),
    labelLarge = TextStyle(
        fontFamily = BodyFont,
        fontWeight = FontWeight.Medium,
        fontSize = 15.sp,
        lineHeight = 15.sp,
        letterSpacing = 0.sp,
    ),
    labelMedium = TextStyle(
        fontFamily = BodyFont,
        fontWeight = FontWeight.Medium,
        fontSize = 13.sp,
        lineHeight = 17.sp,
        letterSpacing = 0.2.sp,
    ),
    /** 大写小标签：规范 caption-uppercase */
    labelSmall = TextStyle(
        fontFamily = BodyFont,
        fontWeight = FontWeight.SemiBold,    // 600
        fontSize = 11.sp,
        lineHeight = 15.sp,
        letterSpacing = 0.96.sp,
    ),
)

/** 等宽：URL / Voice ID / JSON 规则 */
val MonoStyle = TextStyle(
    fontFamily = FontFamily.Monospace,
    fontSize = 12.sp,
    lineHeight = 18.sp,
    letterSpacing = 0.sp,
)

/** 衬线大字，用于首页状态卡主标题 */
val DisplayStyle = TextStyle(
    fontFamily = DisplayFont,
    fontWeight = FontWeight.Light,
    fontSize = 30.sp,
    lineHeight = 34.sp,
    letterSpacing = (-0.6).sp,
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
