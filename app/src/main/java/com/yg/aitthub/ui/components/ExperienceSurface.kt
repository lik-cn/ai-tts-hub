package com.yg.aitthub.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.yg.aitthub.data.model.VisualStyle
import com.yg.aitthub.ui.theme.LocalExperience
import com.yg.aitthub.ui.theme.LocalResolvedDark

/** Cached by Compose's draw layer; no backdrop blur or animated bitmap allocation. */
@Composable
fun Modifier.experienceMaterial(inset: Boolean = false, selected: Boolean = false, corner: Dp = 24.dp): Modifier {
    val settings = LocalExperience.current
    val dark = LocalResolvedDark.current
    val colors = MaterialTheme.colorScheme
    val soft = settings.visualStyle == VisualStyle.NEUMORPHISM
    val shape = RoundedCornerShape(corner)
    val base = if (selected) colors.primaryContainer else colors.surface
    val shadowColor = if (dark) Color.Black.copy(alpha = .38f) else Color(0xFFA9AFB8).copy(alpha = .45f)
    val highlight = Color.White.copy(alpha = if (dark) .055f else .8f)
    val shadows = if (!soft || settings.lowPowerEffects || inset) this else shadow(
        elevation = 8.dp,
        shape = shape,
        clip = false,
        ambientColor = shadowColor,
        spotColor = shadowColor,
    )
    return shadows.background(if (soft) base else base.copy(alpha = if (dark) .88f else .82f), shape)
        .then(when {
            soft && inset -> Modifier.border(1.dp, Brush.linearGradient(listOf(
                shadowColor.copy(alpha = if (dark) .55f else .36f),
                highlight.copy(alpha = if (dark) .38f else .72f),
            )), shape)
            else -> Modifier.border(1.dp,
                if (soft) colors.outlineVariant else Color.White.copy(alpha = if (dark) .15f else .72f), shape)
        })
        .then(when {
            soft && !inset -> Modifier.background(Brush.verticalGradient(listOf(highlight.copy(alpha = if (dark) .035f else .36f), Color.Transparent)), shape)
            !soft -> Modifier.background(Brush.verticalGradient(listOf(highlight.copy(alpha = if (dark) .025f else .18f), Color.Transparent)), shape)
            else -> Modifier
        })
        .clip(shape)
}

@Composable
fun ExperienceSurface(modifier: Modifier = Modifier, inset: Boolean = false, selected: Boolean = false,
    onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.experienceMaterial(inset, selected).then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier), content = content)
}
