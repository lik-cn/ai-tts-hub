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
import com.yg.aitthub.data.model.ExperienceSettings
import com.yg.aitthub.data.model.VisualStyle
import com.yg.aitthub.data.model.effectiveExperience
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

// 完整覆盖 Material 3 的层级，避免菜单、底栏或对话框回落到默认紫色。
private val LightScheme = lightColorScheme(
    primary = PillBlack,
    onPrimary = Color_White,
    primaryContainer = FieldFillAlt,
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
    surface = GlassFillStrong,
    onSurface = Ink,
    surfaceVariant = FieldFill,
    onSurfaceVariant = Muted,
    surfaceTint = PillBlack,
    inverseSurface = DarkCanvasSoft,
    inverseOnSurface = DarkInk,
    inversePrimary = DarkPill,
    surfaceContainerLowest = GlassFillStrong,
    surfaceContainerLow = CanvasSoft,
    surfaceContainer = Canvas,
    surfaceContainerHigh = FieldFill,
    surfaceContainerHighest = CanvasDeep,
    surfaceBright = CanvasSoft,
    surfaceDim = CanvasDeep,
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
    primaryContainer = ToolAccentSoft,
    onPrimaryContainer = DarkInk,
    secondary = DarkMuted,
    onSecondary = DarkPillText,
    secondaryContainer = DarkField,
    onSecondaryContainer = DarkInk,
    tertiary = DarkPill,
    onTertiary = DarkPillText,
    tertiaryContainer = DarkField,
    onTertiaryContainer = DarkInk,
    background = DarkCanvas,
    onBackground = DarkInk,
    surface = DarkGlassStrong,
    onSurface = DarkInk,
    surfaceVariant = DarkField,
    onSurfaceVariant = DarkMuted,
    surfaceTint = DarkPill,
    inverseSurface = CanvasSoft,
    inverseOnSurface = Ink,
    inversePrimary = PillBlack,
    surfaceContainerLowest = DarkCanvasDeep,
    surfaceContainerLow = DarkCanvasSoft,
    surfaceContainer = DarkGlassStrong,
    surfaceContainerHigh = DarkField,
    surfaceContainerHighest = Color_OutlineDarkSoft,
    surfaceBright = Color_OutlineDarkSoft,
    surfaceDim = DarkCanvas,
    outline = Color_OutlineDark,
    outlineVariant = Color_OutlineDarkSoft,
    error = Color(0xFFFFB4AB),
    onError = Color_ErrorSoftDark,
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
    surfaceTint = AppleBlue,
    inverseSurface = AppleInk,
    inverseOnSurface = AppleCard,
    inversePrimary = Color(0xFFA7C9FF),
    surfaceContainerLowest = AppleCard,
    surfaceContainerLow = AppleCard,
    surfaceContainer = AppleCanvas,
    surfaceContainerHigh = AppleFill,
    surfaceContainerHighest = AppleHairline,
    surfaceBright = AppleCard,
    surfaceDim = AppleHairline,
    outline = Color(0xFF727681),
    outlineVariant = AppleHairline,
    error = Danger,
    onError = Color_White,
    errorContainer = Color_ErrorSoft,
    onErrorContainer = Danger,
)

/**
 * 深色工具：近黑画布 + 海玻璃强调 + 发丝边框。
 * 强调色不做高饱和，避免长时间阅读疲劳。
 */
private val ToolScheme = darkColorScheme(
    primary = ToolAccent,
    onPrimary = DarkPillText,
    primaryContainer = ToolAccentSoft,
    onPrimaryContainer = ToolInk,
    secondary = ToolAccent,
    onSecondary = DarkPillText,
    secondaryContainer = ToolAccentSoft,
    onSecondaryContainer = ToolInk,
    tertiary = ToolMuted,
    onTertiary = DarkPillText,
    tertiaryContainer = ToolRaised,
    onTertiaryContainer = ToolInk,
    background = ToolCanvas,
    onBackground = ToolInk,
    surface = ToolCard,
    onSurface = ToolInk,
    surfaceVariant = ToolRaised,
    onSurfaceVariant = ToolMuted,
    surfaceTint = ToolAccent,
    inverseSurface = CanvasSoft,
    inverseOnSurface = Ink,
    inversePrimary = PillBlack,
    surfaceContainerLowest = ToolCanvas,
    surfaceContainerLow = ToolCard,
    surfaceContainer = ToolCard,
    surfaceContainerHigh = ToolRaised,
    surfaceContainerHighest = ToolHairlineSoft,
    surfaceBright = ToolHairlineSoft,
    surfaceDim = ToolCanvas,
    outline = ToolHairline,
    outlineVariant = ToolHairlineSoft,
    error = Color(0xFFFFB4AB),
    onError = Color_ErrorSoftDark,
    errorContainer = Color_ErrorSoftDark,
    onErrorContainer = Color(0xFFFFB4AB),
)

// 大面板和输入框用克制的圆角，完整胶囊留给按钮。
private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(16.dp),
    medium = RoundedCornerShape(22.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(36.dp),
)

/** 苹果原生：连续但克制的圆角 */
private val AppleShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(26.dp),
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
    displayLarge = style(36, 46, FontWeight.Bold, -0.35f),
    displayMedium = style(32, 42, FontWeight.Bold, -0.2f),
    displaySmall = style(28, 37, FontWeight.SemiBold),
    headlineLarge = style(26, 35, FontWeight.SemiBold),
    headlineMedium = style(23, 31, FontWeight.SemiBold),
    headlineSmall = style(20, 28, FontWeight.SemiBold),
    titleLarge = style(20, 28, FontWeight.SemiBold),
    titleMedium = style(16, 23, FontWeight.SemiBold),
    titleSmall = style(14, 21, FontWeight.Medium),
    bodyLarge = style(16, 25),
    bodyMedium = style(14, 22),
    bodySmall = style(13, 20),
    labelLarge = style(14, 20, FontWeight.SemiBold),
    labelMedium = style(13, 19, FontWeight.Medium),
    labelSmall = style(11, 16, FontWeight.SemiBold, 0.2f),
)

/** 等宽：技术信息（voice id、端口、key） */
val MonoStyle = TextStyle(
    fontFamily = FontFamily.Monospace,
    fontSize = 12.sp,
    lineHeight = 17.sp,
    letterSpacing = 0.sp,
)

/** 大号展示标题，首页状态用 */
val DisplayStyle = AppTypography.displayMedium

@Composable
fun AiTtsHubTheme(
    darkTheme: Boolean = androidx.compose.foundation.isSystemInDarkTheme(),
    themeStyle: AppThemeStyle? = null,
    experience: ExperienceSettings? = null,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val repo = remember(context) { (context.applicationContext as? App)?.repo }
    val experienceFlow = remember(repo) {
        repo?.state?.map { it.effectiveExperience() } ?: flowOf(ExperienceSettings())
    }
    val applied by experienceFlow.collectAsState(initial = repo?.state?.value?.effectiveExperience() ?: ExperienceSettings())
    val settings = experience ?: themeStyle?.let {
        com.yg.aitthub.data.model.AppState(themeStyle = it).effectiveExperience()
    } ?: applied
    val resolvedDark = settings.isDark(darkTheme)
    val style = when (settings.visualStyle) {
        VisualStyle.GLASS -> AppThemeStyle.GLASS
        VisualStyle.NEUMORPHISM -> AppThemeStyle.APPLE
    }
    val colorScheme = experienceColors(settings.visualStyle, resolvedDark)
    val reduce = rememberReduceMotion() || settings.reduceMotion
    CompositionLocalProvider(
        LocalExperience provides settings,
        LocalResolvedDark provides resolvedDark,
        LocalExperienceMotion provides experienceMotion(settings.visualStyle),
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
