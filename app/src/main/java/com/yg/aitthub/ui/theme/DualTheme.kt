package com.yg.aitthub.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color
import com.yg.aitthub.data.model.ExperienceSettings
import com.yg.aitthub.data.model.VisualStyle

val LocalExperience = compositionLocalOf { ExperienceSettings() }
val LocalResolvedDark = compositionLocalOf { false }

/** Complete semantic palette. All components inherit the same resolved appearance. */
fun experienceColors(style: VisualStyle, dark: Boolean): ColorScheme {
    val soft = style == VisualStyle.NEUMORPHISM
    val bg = Color(when {
        soft && dark -> 0xFF202A2D
        soft -> 0xFFE9E4DA
        dark -> 0xFF071722
        else -> 0xFFDCE8F0
    })
    val surface = Color(when {
        soft && dark -> 0xFF273235
        soft -> 0xFFEDE9E1
        dark -> 0xFF122B3A
        else -> 0xFFEAF4FA
    })
    val raised = Color(when {
        soft && dark -> 0xFF303C3F
        soft -> 0xFFF4F0E8
        dark -> 0xFF1C3A49
        else -> 0xFFF8FCFF
    })
    val text = Color(when {
        soft && dark -> 0xFFE7E9E1
        soft -> 0xFF332F2A
        dark -> 0xFFE7F4F7
        else -> 0xFF102A39
    })
    val secondary = Color(when {
        soft && dark -> 0xFFB9C0B9
        soft -> 0xFF6D665D
        dark -> 0xFFAAC4CF
        else -> 0xFF496675
    })
    val accent = Color(when {
        soft && dark -> 0xFFD5B68B
        soft -> 0xFF85634B
        dark -> 0xFF56D7CC
        else -> 0xFF087F89
    })
    val accentFill = Color(when {
        soft && dark -> 0xFF4B4135
        soft -> 0xFFE0D3BD
        dark -> 0xFF17454D
        else -> 0xFFBFE8E8
    })
    val edge = Color(when {
        soft && dark -> 0xFF4A5756
        soft -> 0xFFB7AEA0
        dark -> 0xFF42616D
        else -> 0xFF9DB9C3
    })
    val scheme = if (dark) darkColorScheme() else lightColorScheme()
    return scheme.copy(
        primary = accent, onPrimary = Color(when {
            soft && dark -> 0xFF29251F
            soft -> 0xFFFFFFFF
            dark -> 0xFF06242A
            else -> 0xFFFFFFFF
        }),
        primaryContainer = accentFill, onPrimaryContainer = text,
        secondary = secondary, onSecondary = bg, secondaryContainer = raised, onSecondaryContainer = text,
        tertiary = accent, onTertiary = bg, tertiaryContainer = raised, onTertiaryContainer = text,
        background = bg, onBackground = text, surface = surface, onSurface = text,
        surfaceVariant = raised, onSurfaceVariant = secondary, surfaceTint = accent,
        surfaceContainerLowest = bg, surfaceContainerLow = surface, surfaceContainer = surface,
        surfaceContainerHigh = raised, surfaceContainerHighest = raised,
        surfaceBright = raised, surfaceDim = bg,
        outline = edge, outlineVariant = edge.copy(alpha = if (soft) .35f else .5f),
        inverseSurface = text, inverseOnSurface = bg, inversePrimary = accent,
        error = Color(if (dark) 0xFFFFB4AB else 0xFFAD3434),
        onError = Color(if (dark) 0xFF5D1919 else 0xFFFFFFFF),
        errorContainer = Color(if (dark) 0xFF54242A else 0xFFFFE7E5),
        onErrorContainer = Color(if (dark) 0xFFFFDAD5 else 0xFF681D1D),
    )
}

data class ExperienceMotion(val micro: Int, val panel: Int, val cover: Int, val springDamping: Float)
fun experienceMotion(style: VisualStyle) = when (style) {
    VisualStyle.GLASS -> ExperienceMotion(180, 380, 480, .94f)
    VisualStyle.NEUMORPHISM -> ExperienceMotion(200, 340, 420, .86f)
}
val LocalExperienceMotion = compositionLocalOf { experienceMotion(VisualStyle.GLASS) }
