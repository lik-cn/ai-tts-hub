package com.yg.aitthub.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yg.aitthub.App
import com.yg.aitthub.data.model.AppThemeStyle
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

/**
 * Liquid Glass 主题 —— Human Interface Guidelines。
 *
 * 排版依据 HIG 的 Typography 章节（对应 SF Pro 的 Text / Display 两套光学尺寸）：
 * - 大字号用负字距（字越大，字间显得越松）
 * - 小字号用略正字距（保证可读）
 * - 行高与字号反向：标题紧、正文松
 * - 层级由「字重 + 字号 + 行高」共同建立，不是只靠放大
 *
 * 字距是全套最容易做错的地方：固定一个 letter-spacing 一定在某处是错的。
 * 这里每个层级单独给值。
 */

private val LightScheme = lightColorScheme(
    primary = PillBlack,
    onPrimary = Color_White,
    primaryContainer = FieldFill,
    onPrimaryContainer = Ink,
    secondary = AccentBlue,
    onSecondary = Color_White,
    secondaryContainer = FieldFillAlt,
    onSecondaryContainer = InkSoft,
    tertiary = AccentTeal,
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
    secondary = AccentBlue,
    onSecondary = Color_White,
    secondaryContainer = DarkField,
    onSecondaryContainer = DarkInk,
    tertiary = AccentTeal,
    onTertiary = Color_White,
    tertiaryContainer = DarkField,
    onTertiaryContainer = DarkInk,
    background = DarkCanvas,
    onBackground = DarkInk,
    surface = DarkGlass,
    onSurface = DarkInk,
    surfaceVariant = DarkField,
    onSurfaceVariant = DarkMuted,
    surfaceContainerHigh = DarkGlassStrong,
    outline = Color_OutlineDark,
    outlineVariant = Color_OutlineDarkSoft,
    error = Danger,
    onError = Color_White,
    errorContainer = Color_ErrorSoftDark,
    onErrorContainer = Color(0xFFFFB4AB),
)

/**
 * 苹果原生：系统蓝强调 + 墨色文字 + 白卡 + 发丝描边。
 * 用 lightColorScheme 但把 surface 设为纯白，脱离玻璃半透明。
 */
private val AppleScheme = lightColorScheme(
    primary = AppleBlue,
    onPrimary = Color_White,
    primaryContainer = AppleFill,
    onPrimaryContainer = AppleInk,
    secondary = AppleBlueDeep,
    onSecondary = Color_White,
    secondaryContainer = AppleFill,
    onSecondaryContainer = AppleInk,
    tertiary = AccentTeal,
    onTertiary = Color_White,
    tertiaryContainer = AppleFill,
    onTertiaryContainer = AppleInk,
    background = AppleCanvas,
    onBackground = AppleInk,
    surface = AppleCard,
    onSurface = AppleInk,
    surfaceVariant = AppleFill,
    onSurfaceVariant = AppleMuted,
    surfaceContainerHigh = AppleCard,
    outline = AppleHairline,
    outlineVariant = AppleHairline,
    error = Danger,
    onError = Color_White,
    errorContainer = Color_ErrorSoft,
    onErrorContainer = Danger,
)

/**
 * 深色工具：近黑画布 + 薰衣草强调 + 发丝边框。
 * 强调色不做高饱和，避免长时间阅读疲劳。
 */
private val ToolScheme = darkColorScheme(
    primary = ToolAccent,
    onPrimary = Color_White,
    primaryContainer = ToolRaised,
    onPrimaryContainer = ToolInk,
    secondary = ToolAccent,
    onSecondary = Color_White,
    secondaryContainer = ToolRaised,
    onSecondaryContainer = ToolInk,
    tertiary = AccentTeal,
    onTertiary = Color_White,
    tertiaryContainer = ToolRaised,
    onTertiaryContainer = ToolInk,
    background = ToolCanvas,
    onBackground = ToolInk,
    surface = ToolCard,
    onSurface = ToolInk,
    surfaceVariant = ToolRaised,
    onSurfaceVariant = ToolMuted,
    surfaceContainerHigh = ToolRaised,
    outline = ToolHairline,
    outlineVariant = ToolHairlineSoft,
    error = Danger,
    onError = Color_White,
    errorContainer = Color_ErrorSoftDark,
    onErrorContainer = Color(0xFFFFB4AB),
)

/**
 * 圆角：HIG 的连续曲率感。
 * Android 只能给圆角半径，用较大半径 + 内外一致的比例去逼近。
 */
private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(26.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

/** 苹果原生：连续但克制的圆角 */
private val AppleShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(22.dp),
)

/** 深色工具：小圆角，信息密度优先 */
private val ToolShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(10.dp),
    large = RoundedCornerShape(12.dp),
    extraLarge = RoundedCornerShape(16.dp),
)

private fun shapesFor(style: AppThemeStyle): Shapes = when (style) {
    AppThemeStyle.GLASS -> AppShapes
    AppThemeStyle.APPLE -> AppleShapes
    AppThemeStyle.DARK -> ToolShapes
}

/** 中文字形有更高的字面，行高比拉丁文再松一点点更耐读 */
private val textHeight = LineHeightStyle(
    alignment = LineHeightStyle.Alignment.Center,
    trim = LineHeightStyle.Trim.None,
)

private fun style(
    size: Int,
    lineHeight: Int,
    weight: FontWeight = FontWeight.Normal,
    tracking: Float = 0f,
) = TextStyle(
    fontFamily = FontFamily.SansSerif,
    fontWeight = weight,
    fontSize = size.sp,
    lineHeight = lineHeight.sp,
    letterSpacing = tracking.sp,
    lineHeightStyle = textHeight,
)

private val AppTypography = Typography(
    // Large Title 34/41，负字距 0.4
    displayLarge = style(34, 41, FontWeight.SemiBold, -0.4f),
    // Title 1 28/34
    displayMedium = style(28, 34, FontWeight.SemiBold, -0.3f),
    // Title 2 22/28
    displaySmall = style(22, 28, FontWeight.SemiBold, -0.2f),
    // Headline 17/22 半粗
    headlineMedium = style(17, 22, FontWeight.SemiBold, -0.2f),
    headlineSmall = style(15, 20, FontWeight.SemiBold, -0.1f),
    // 区块标题
    titleLarge = style(19, 24, FontWeight.SemiBold, -0.2f),
    titleMedium = style(16, 21, FontWeight.Medium, -0.1f),
    titleSmall = style(14, 19, FontWeight.Medium, 0f),
    // Body 17/22 是 HIG 的正文字号，中文取 16 更省行宽
    bodyLarge = style(16, 23, FontWeight.Normal, 0f),
    bodyMedium = style(14, 20, FontWeight.Normal, 0f),
    // Footnote 13/18
    bodySmall = style(13, 18, FontWeight.Normal, 0.05f),
    // 按钮 15/18
    labelLarge = style(15, 19, FontWeight.Medium, 0f),
    // Caption 12/16，小字加一点正字距
    labelMedium = style(12, 16, FontWeight.Medium, 0.2f),
    // Caption 2 11/14
    labelSmall = style(11, 14, FontWeight.SemiBold, 0.3f),
)

/** 等宽：技术信息（voice id、端口、key） */
val MonoStyle = TextStyle(
    fontFamily = FontFamily.Monospace,
    fontSize = 12.sp,
    lineHeight = 17.sp,
    letterSpacing = 0.sp,
)

/** 大号展示标题，首页状态用 */
val DisplayStyle = TextStyle(
    fontFamily = FontFamily.SansSerif,
    fontWeight = FontWeight.SemiBold,
    fontSize = 30.sp,
    lineHeight = 35.sp,
    letterSpacing = (-0.6).sp,
)

@Composable
fun AiTtsHubTheme(
    darkTheme: Boolean = androidx.compose.foundation.isSystemInDarkTheme(),
    themeStyle: AppThemeStyle? = null,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val repoStyleFlow = remember(context) {
        val app = context.applicationContext as? App
        app?.repo?.state?.map { it.themeStyle } ?: flowOf(AppThemeStyle.GLASS)
    }
    val repoStyle by repoStyleFlow.collectAsState(initial = AppThemeStyle.GLASS)
    val style = themeStyle ?: repoStyle
    val colorScheme = when (style) {
        AppThemeStyle.GLASS -> if (darkTheme) DarkScheme else LightScheme
        AppThemeStyle.APPLE -> AppleScheme
        AppThemeStyle.DARK -> ToolScheme
    }
    val reduce = rememberReduceMotion()
    CompositionLocalProvider(
        LocalThemeStyle provides style,
        LocalStyleTokens provides StyleTokens.of(style),
        LocalReduceMotion provides reduce,
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AppTypography,
            shapes = shapesFor(style),
            content = content,
        )
    }
}
