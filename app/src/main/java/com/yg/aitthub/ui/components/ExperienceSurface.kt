package com.yg.aitthub.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.Role
import com.yg.aitthub.data.model.VisualStyle
import com.yg.aitthub.ui.theme.LocalExperience
import com.yg.aitthub.ui.theme.LocalResolvedDark
import com.yg.aitthub.ui.theme.LocalReduceMotion
import com.yg.aitthub.ui.theme.StyleTokens
import com.yg.aitthub.ui.theme.Motion
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeEffect

/** Style-aware plane. The glass backdrop is provided once by the app shell. */
@Composable
fun Modifier.experienceMaterial(
    inset: Boolean = false,
    selected: Boolean = false,
    corner: Dp = 24.dp,
    backdropBlur: Boolean = false,
): Modifier {
    val settings = LocalExperience.current
    val dark = LocalResolvedDark.current
    val colors = MaterialTheme.colorScheme
    val soft = settings.visualStyle == VisualStyle.NEUMORPHISM
    val shape = RoundedCornerShape(corner)
    val base = if (selected) colors.primaryContainer else colors.surface
    val lowPower = settings.lowPowerEffects
    val hazeState = LocalHazeState.current
    val hasBlur = !soft && !lowPower && !LocalInspectionMode.current && backdropBlur && hazeState != null
    val shadowColor = if (dark) Color.Black.copy(alpha = .32f) else Color(0xFF7C8C92).copy(alpha = .25f)
    val lightColor = if (dark) Color(0xFFBDE5E9).copy(alpha = .11f) else Color.White.copy(alpha = .82f)
    val elevation = if (inset) 0.dp else if (soft) 8.dp else 13.dp
    val surfaceColor = when {
        selected && soft -> base
        hasBlur -> base.copy(alpha = if (selected) .52f else .30f)
        backdropBlur && hazeState == null && !soft -> base.copy(alpha = .94f)
        selected -> base.copy(alpha = if (dark) .82f else .78f)
        soft -> base
        lowPower -> base.copy(alpha = if (dark) .92f else .88f)
        dark -> base.copy(alpha = .62f)
        else -> base.copy(alpha = .64f)
    }
    val blur = if (hasBlur && hazeState != null) {
        Modifier.hazeEffect(hazeState) {
            backgroundColor = colors.background
            blurRadius = 22.dp
            noiseFactor = .035f
        }
    } else Modifier
    val lifted = if (inset || lowPower || soft) this else shadow(
        elevation = elevation,
        shape = shape,
        clip = false,
        ambientColor = shadowColor,
        spotColor = shadowColor,
    )
    return lifted
        .then(if (soft && !lowPower) Modifier.neumorphicDepth(corner, inset, dark) else Modifier)
        .clip(shape)
        .then(blur)
        .background(surfaceColor, shape)
        .then(if (!soft && !lowPower) Modifier.background(
            Brush.verticalGradient(listOf(lightColor.copy(alpha = .40f), Color.Transparent, shadowColor.copy(alpha = .10f))), shape,
        ) else Modifier)
        .then(if (inset && soft) Modifier.background(
            Brush.linearGradient(listOf(shadowColor.copy(alpha = .10f), Color.Transparent, lightColor.copy(alpha = .48f))), shape,
        ) else Modifier)
        .then(when {
            soft && inset -> Modifier.border(1.dp, Brush.linearGradient(listOf(shadowColor.copy(alpha = .42f), lightColor.copy(alpha = .52f))), shape)
            soft -> Modifier
            else -> Modifier.border(1.dp, Brush.verticalGradient(listOf(lightColor.copy(alpha = .85f), colors.outlineVariant.copy(alpha = .52f))), shape)
        })
        .clip(shape)
}

@Composable
fun ExperienceSurface(modifier: Modifier = Modifier, inset: Boolean = false, selected: Boolean = false,
    onClick: (() -> Unit)? = null, corner: Dp = Dp.Unspecified, backdropBlur: Boolean = false,
    content: @Composable ColumnScope.() -> Unit) {
    val style = LocalExperience.current.visualStyle
    val reduce = LocalReduceMotion.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (!reduce && pressed) .985f else 1f,
        animationSpec = if (reduce) snap() else Motion.press(), label = "surface press")
    val radius = if (corner == Dp.Unspecified) StyleTokens.current().cardRadius else if (style == VisualStyle.NEUMORPHISM) corner * .78f else corner
    val material = modifier
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .experienceMaterial(inset = inset || (style == VisualStyle.NEUMORPHISM && pressed), selected = selected,
            corner = radius, backdropBlur = backdropBlur)
        .then(if (onClick != null) Modifier.clickable(interactionSource = interaction,
            indication = androidx.compose.foundation.LocalIndication.current, role = Role.Button, onClick = onClick) else Modifier)
    Column(material, content = content)
}

val LocalHazeState = androidx.compose.runtime.compositionLocalOf<HazeState?> { null }
