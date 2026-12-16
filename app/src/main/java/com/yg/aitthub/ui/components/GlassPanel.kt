package com.yg.aitthub.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.yg.aitthub.data.model.AppThemeStyle
import com.yg.aitthub.data.model.VisualStyle
import com.yg.aitthub.ui.theme.LocalExperience
import com.yg.aitthub.ui.theme.LocalReduceMotion
import com.yg.aitthub.ui.theme.LocalResolvedDark
import com.yg.aitthub.ui.theme.LocalThemeStyle
import com.yg.aitthub.ui.theme.MonoStyle
import com.yg.aitthub.ui.theme.Motion
import com.yg.aitthub.ui.theme.StyleTokens

/** 普通分组保留薄边，选中的面板使用主题强调色。 */
@Composable
fun GlassPanel(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    padding: Int = 20,
    corner: Int = 26,
    strong: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val tokens = StyleTokens.current()
    val glass = LocalThemeStyle.current == AppThemeStyle.GLASS
    ExperienceSurface(
        modifier = modifier.fillMaxWidth().then(if (onClick != null) Modifier.heightIn(min = Motion.TOUCH_TARGET.dp) else Modifier),
        selected = strong,
        onClick = onClick,
        corner = if (glass) corner.dp.coerceAtMost(tokens.panelRadius) else androidx.compose.ui.unit.Dp.Unspecified,
    ) {
        Column(Modifier.padding(horizontal = padding.dp, vertical = (padding * .82f).dp), content = content)
    }
}

/** 只给可交互的按钮做按压反馈，读屏和减少动态时仍保留原生状态。 */
@Composable
private fun Modifier.pressFeedback(interaction: MutableInteractionSource): Modifier {
    if (LocalReduceMotion.current) return this
    val pressed by interaction.collectIsPressedAsState()
    val scale = animateFloatAsState(
        targetValue = if (pressed) Motion.PRESS_PILL else 1f,
        animationSpec = Motion.press(),
        label = "buttonPress",
    )
    return graphicsLayer {
        scaleX = scale.value
        scaleY = scale.value
    }
}

@Composable
private fun Modifier.tactileButton(interaction: MutableInteractionSource): Modifier {
    val settings = LocalExperience.current
    val pressed by interaction.collectIsPressedAsState()
    return if (settings.visualStyle == VisualStyle.NEUMORPHISM && !settings.lowPowerEffects) {
        neumorphicDepth(StyleTokens.current().buttonRadius, pressed, LocalResolvedDark.current)
    } else this
}

@Composable
fun BlackPill(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    loading: Boolean = false,
    height: Int = 50,
) {
    val interaction = remember { MutableInteractionSource() }
    val reduce = LocalReduceMotion.current
    Button(
        onClick = onClick,
        enabled = enabled && !loading,
        modifier = modifier.fillMaxWidth()
            .heightIn(min = height.coerceAtLeast(Motion.TOUCH_TARGET).dp)
            .pressFeedback(interaction)
            .tactileButton(interaction)
            .semantics { if (loading) stateDescription = "处理中" },
        interactionSource = interaction,
        shape = RoundedCornerShape(StyleTokens.current().buttonRadius),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
    ) {
        if (loading && !reduce) {
            CircularProgressIndicator(
                modifier = Modifier.size(16.dp),
                strokeWidth = 2.dp,
                color = MaterialTheme.colorScheme.onPrimary,
            )
            Spacer(Modifier.width(8.dp))
        }
        Text(
            if (loading && reduce) "$text…" else text,
            style = MaterialTheme.typography.labelLarge,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
fun GhostPill(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    height: Int = 44,
) {
    val interaction = remember { MutableInteractionSource() }
    FilledTonalButton(
        onClick = onClick,
        modifier = modifier.heightIn(min = height.coerceAtLeast(Motion.TOUCH_TARGET).dp)
            .pressFeedback(interaction).tactileButton(interaction),
        enabled = enabled,
        interactionSource = interaction,
        shape = RoundedCornerShape(StyleTokens.current().buttonRadius),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Text(text, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center)
    }
}

@Composable
fun GlassField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    label: String? = null,
    singleLine: Boolean = true,
    minLines: Int = 1,
    supporting: String? = null,
    mono: Boolean = false,
    trailing: (@Composable () -> Unit)? = null,
    enabled: Boolean = true,
) {
    val colors = MaterialTheme.colorScheme
    val glass = LocalExperience.current.visualStyle == VisualStyle.GLASS
    val fieldDepth = if (!glass && !LocalExperience.current.lowPowerEffects) {
        Modifier.neumorphicDepth(StyleTokens.current().fieldRadius, inset = true, dark = LocalResolvedDark.current)
    } else Modifier
    Column(modifier.fillMaxWidth()) {
        if (label != null) {
            Text(
                label,
                style = MaterialTheme.typography.titleSmall,
                color = colors.onSurface,
                modifier = Modifier.padding(bottom = 8.dp),
            )
        }
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            placeholder = {
                Text(
                    placeholder,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                )
            },
            modifier = Modifier.fillMaxWidth().then(fieldDepth).semantics {
                contentDescription = label ?: placeholder
            },
            singleLine = singleLine,
            minLines = if (singleLine) 1 else minLines.coerceAtLeast(1),
            enabled = enabled,
            shape = RoundedCornerShape(StyleTokens.current().fieldRadius),
            textStyle = if (mono) MonoStyle else MaterialTheme.typography.bodyLarge,
            trailingIcon = trailing,
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = if (glass) colors.surface.copy(alpha = .78f) else colors.surfaceVariant,
                unfocusedContainerColor = if (glass) colors.surface.copy(alpha = .55f) else colors.surfaceVariant,
                disabledContainerColor = colors.surfaceVariant.copy(alpha = 0.58f),
                focusedBorderColor = colors.primary,
                unfocusedBorderColor = colors.outline,
                disabledBorderColor = Color.Transparent,
                focusedTextColor = colors.onSurface,
                unfocusedTextColor = colors.onSurface,
                cursorColor = colors.primary,
            ),
            supportingText = supporting?.let {
                { Text(it, style = MaterialTheme.typography.bodySmall) }
            },
        )
    }
}

@Composable
fun GlassSection(
    title: String,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
    content: (@Composable ColumnScope.() -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    Column(modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                title,
                style = MaterialTheme.typography.titleMedium,
                color = colors.onSurface,
                modifier = Modifier.weight(1f).semantics { heading() },
            )
            trailing?.invoke()
        }
        Spacer(Modifier.height(8.dp))
        Box(Modifier.fillMaxWidth(.16f).height(3.dp).background(
            Brush.horizontalGradient(listOf(colors.primary, colors.tertiary.copy(alpha = .24f))),
            CircleShape,
        ))
        if (content != null) {
            Spacer(Modifier.height(12.dp))
            content()
        }
    }
}

/** 整行响应点击，窄屏和大字号时给标题与说明自然换行的空间。 */
@Composable
fun GlassRow(
    title: String,
    subtitle: String? = null,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null,
) {
    val touch = if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier
    Row(
        Modifier.fillMaxWidth()
            .then(touch)
            .heightIn(min = Motion.TOUCH_TARGET.dp)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leading != null) {
            leading()
            Spacer(Modifier.width(12.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (trailing != null) {
            Spacer(Modifier.width(8.dp))
            trailing()
        }
    }
}

/** 拖动逐帧更新数值，松手回调单独传给 Slider，避免拖动中重复发起合成。 */
@Composable
fun ParamSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    display: String,
    onChange: (Float) -> Unit,
    enabled: Boolean = true,
    onChangeFinished: (() -> Unit)? = null,
) {
    Column(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                label,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            Text(
                display,
                style = MonoStyle,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Medium,
            )
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onChange,
            onValueChangeFinished = onChangeFinished,
            valueRange = range,
            enabled = enabled,
            modifier = Modifier.semantics {
                contentDescription = label
                stateDescription = display
            },
            colors = SliderDefaults.colors(
                thumbColor = MaterialTheme.colorScheme.primary,
                activeTrackColor = MaterialTheme.colorScheme.primary,
                inactiveTrackColor = MaterialTheme.colorScheme.outlineVariant,
            ),
        )
    }
}

@Composable
fun UnsupportedNote(text: String) {
    ExperienceSurface(Modifier.fillMaxWidth(), inset = true, corner = 14.dp) {
        Box(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
        Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
