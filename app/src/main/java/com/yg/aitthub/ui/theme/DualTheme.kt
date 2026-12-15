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
    val bg = Color(if (dark) { if (soft) 0xFF24272D else 0xFF101821 } else { if (soft) 0xFFE9E7E2 else 0xFFF6F7F9 })
    val surface = Color(if (dark) { if (soft) 0xFF282B32 else 0xFF1C2834 } else { if (soft) 0xFFECEAE5 else 0xFFFFFFFF })
    val raised = Color(if (dark) 0xFF303844 else if (soft) 0xFFF3F1EC else 0xFFEEF1F6)
    val text = Color(if (dark) 0xFFF2F4F7 else 0xFF222A35)
    val secondary = Color(if (dark) 0xFFB3BDCA else 0xFF596474)
    val accent = Color(if (dark) 0xFFC1D1EF else 0xFF3A557E)
    val accentFill = Color(if (dark) 0xFF34445C else 0xFFDBE4F1)
    val edge = Color(if (dark) 0xFF4A5462 else 0xFFBCC3CD)
    val scheme = if (dark) darkColorScheme() else lightColorScheme()
    return scheme.copy(
        primary = accent, onPrimary = Color(if (dark) 0xFF1C2A42 else 0xFFFFFFFF),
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
