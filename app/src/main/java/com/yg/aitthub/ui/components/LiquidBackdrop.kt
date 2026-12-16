package com.yg.aitthub.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.yg.aitthub.data.model.VisualStyle
import com.yg.aitthub.ui.theme.LocalExperience
import com.yg.aitthub.ui.theme.LocalResolvedDark

/** Static, soft-focus color field behind translucent glass surfaces. */
@Composable
fun StudioBackdrop(modifier: Modifier = Modifier) {
    val settings = LocalExperience.current
    val colors = MaterialTheme.colorScheme
    val glass = settings.visualStyle == VisualStyle.GLASS
    Box(modifier.fillMaxSize().background(colors.background)) {
        if (glass) {
            val dark = LocalResolvedDark.current
            // Radial gradients are intrinsically soft; only floating chrome pays for backdrop blur.
            Canvas(Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                drawRect(colors.background)
                drawCircle(
                    Brush.radialGradient(listOf(colors.primary.copy(alpha = if (dark) .48f else .36f), Color.Transparent),
                        center = Offset(w * .12f, h * .18f), radius = w * .78f),
                    radius = w * .78f,
                    center = Offset(w * .12f, h * .18f),
                )
                drawCircle(
                    Brush.radialGradient(listOf(colors.tertiary.copy(alpha = if (dark) .36f else .30f), Color.Transparent),
                        center = Offset(w * .92f, h * .48f), radius = w * .66f),
                    radius = w * .66f,
                    center = Offset(w * .92f, h * .48f),
                )
                drawCircle(
                    Brush.radialGradient(listOf(colors.secondary.copy(alpha = if (dark) .28f else .20f), Color.Transparent),
                        center = Offset(w * .46f, h * .94f), radius = w * .72f),
                    radius = w * .72f,
                    center = Offset(w * .46f, h * .94f),
                )
            }
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(
                colors.background.copy(alpha = if (dark) .16f else .12f),
                Color.Transparent,
                colors.background.copy(alpha = .46f),
            ))))
        } else {
            // Neumorphism stays matte: a restrained paper wash, never glass blur.
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(
                colors.surface.copy(alpha = .36f), colors.background, colors.background,
            ))))
        }
    }
}

@Composable
fun LiquidBackdrop(
    modifier: Modifier = Modifier,
    colors: List<Color> = listOf(MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.tertiary),
    animate: Boolean = false,
    intensity: Float = 1f,
) {
    // Keep legacy call sites working; the new app shell owns one shared backdrop.
    @Suppress("UNUSED_VARIABLE") val legacyParameters = Triple(colors, animate, intensity)
    StudioBackdrop(modifier)
}

fun Modifier.liquidGlass(corner: Int = 26, strong: Boolean = false, fillOverride: Color? = null): Modifier {
    val shape = RoundedCornerShape(corner.dp)
    val fill = fillOverride ?: Color.White.copy(alpha = if (strong) .68f else .48f)
    return clip(shape).background(fill, shape)
}
