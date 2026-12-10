package com.yg.aitthub.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.yg.aitthub.ui.theme.GlassFillStrong
import com.yg.aitthub.ui.theme.MonoStyle
import com.yg.aitthub.ui.theme.InnerGlow
import com.yg.aitthub.ui.theme.LocalReduceMotion
import com.yg.aitthub.ui.theme.Motion
import com.yg.aitthub.ui.theme.SpecularBottom
import com.yg.aitthub.ui.theme.SpecularTop

/**
 * 玻璃面板 —— Liquid Glass 的主容器。
 *
 * HIG 要点：
 * - 按压反馈必须发生在按下的一瞬（pointer-down），不能等抬手
 * - 缩放幅度要小（0.985），大到能感知、小到不晃眼
 * - 用弹簧而非补间：手指中途移开时能自然回位，不会跳
 */
@Composable
fun GlassPanel(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    padding: Int = 20,
    corner: Int = 26,
    strong: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()

    // 只有可点击的面板才缩，静态卡片乱缩会让人误以为能点
    val reduce = LocalReduceMotion.current
    val scale by animateFloatAsState(
        targetValue = if (pressed && onClick != null && !reduce) Motion.PRESS_PANEL else 1f,
        animationSpec = Motion.press(),
        label = "glassScale",
    )

    // 深色模式下玻璃要换成深色填充，否则白底玻璃上放白字
    val dark = androidx.compose.foundation.isSystemInDarkTheme()
    val fill by animateColorAsState(
        targetValue = when {
            dark && (strong || pressed && onClick != null) ->
                com.yg.aitthub.ui.theme.DarkGlassStrong
            dark -> com.yg.aitthub.ui.theme.DarkGlass
            pressed && onClick != null -> GlassFillStrong
            strong -> GlassFillStrong
            else -> com.yg.aitthub.ui.theme.GlassFill
        },
        // 与缩放用同一支弹簧：按压时缩放与变色必须合拍，
        // 否则「缩得快、变色慢」，反馈会脱节
        animationSpec = Motion.press(),
        label = "glassFill",
    )
    val edge = if (dark) {
        com.yg.aitthub.ui.theme.SpecularTopDark
    } else {
        SpecularTop
    }

    val shape = RoundedCornerShape(corner.dp)
    val base = modifier
        .fillMaxWidth()
        .scale(scale)
        .clip(shape)
        .background(fill, shape)
        // 上缘内侧高光：玻璃的厚度感来自这条亮线，
        // 只靠底色+边框会读成「色块」而不是「玻璃」
        .drawWithCache {
            val stroke = 1.dp.toPx()
            val inset = stroke * 1.7f
            val w = size.width
            val cp = corner.dp.toPx()
            val glow = Brush.horizontalGradient(
                listOf(
                    InnerGlow.copy(alpha = 0f),
                    InnerGlow,
                    InnerGlow.copy(alpha = 0f),
                ),
                startX = cp,
                endX = w - cp,
            )
            onDrawWithContent {
                drawContent()
                drawLine(
                    brush = glow,
                    start = Offset(cp, inset),
                    end = Offset(w - cp, inset),
                    strokeWidth = stroke * 0.85f,
                )
            }
        }
        .border(
            BorderStroke(1.dp, edge),
            shape,
        )
        .then(
            if (onClick != null) {
                Modifier.clickable(
                    interactionSource = interaction,
                    indication = null,
                    onClick = onClick,
                )
            } else Modifier
        )

    Box(base) {
        Column(Modifier.padding(padding.dp), content = content)
    }
}

/**
 * 主按钮：深色玻璃胶囊。
 *
 * 不用纯黑 —— 纯黑压在浅色玻璃上太硬，和材质打架。
 * 用 Ink(#1D1D1F)，HIG 的近黑。
 */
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
    val pressed by interaction.collectIsPressedAsState()
    val reduce = LocalReduceMotion.current
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled && !reduce) Motion.PRESS_PILL else 1f,
        animationSpec = Motion.press(),
        label = "pillScale",
    )

    val bg by animateColorAsState(
        targetValue = when {
            !enabled -> MaterialTheme.colorScheme.primary.copy(alpha = 0.30f)
            pressed -> com.yg.aitthub.ui.theme.PillBlackPressed
            else -> MaterialTheme.colorScheme.primary
        },
        animationSpec = Motion.press(),
        label = "pillBg",
    )

    Box(
        modifier
            .fillMaxWidth()
            .height(height.dp)
            .scale(scale)
            .clip(RoundedCornerShape(9999.dp))
            .background(bg)
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled && !loading,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (loading) {
                CircularProgressIndicator(
                    Modifier.size(15.dp),
                    strokeWidth = 1.8.dp,
                    color = MaterialTheme.colorScheme.onPrimary,
                )
                Spacer(Modifier.width(9.dp))
            }
            Text(
                text,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onPrimary,
            )
        }
    }
}

/**
 * 次要胶囊：玻璃底 + 细镜面边。
 * 与主按钮共用同样的按压物理，只是材质更轻。
 */
@Composable
fun GhostPill(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    height: Int = 44,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val reduce = LocalReduceMotion.current
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled && !reduce) Motion.PRESS_PILL else 1f,
        animationSpec = Motion.press(),
        label = "ghostScale",
    )
    val bg by animateColorAsState(
        targetValue = if (pressed) {
            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f)
        } else {
            MaterialTheme.colorScheme.onSurface.copy(alpha = if (enabled) 0.055f else 0.03f)
        },
        animationSpec = Motion.press(),
        label = "ghostBg",
    )

    Box(
        modifier
            .height(height.dp)
            .scale(scale)
            .clip(RoundedCornerShape(9999.dp))
            .background(bg)
            .border(BorderStroke(1.dp, SpecularBottom), RoundedCornerShape(9999.dp))
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            style = MaterialTheme.typography.labelMedium,
            color = if (enabled) MaterialTheme.colorScheme.onSurface
            else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp),
        )
    }
}

/**
 * 输入框：玻璃底、无边框、大圆角。
 *
 * 焦点态用一圈柔和的强调色描边，而不是 Material 默认的粗线 ——
 * 粗线会破坏玻璃的轻薄感。
 */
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
    Column(modifier.fillMaxWidth()) {
        if (label != null) {
            Text(
                label,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(bottom = 7.dp),
            )
        }
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            placeholder = {
                Text(
                    placeholder,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                )
            },
            modifier = Modifier.fillMaxWidth(),
            singleLine = singleLine,
            minLines = minLines,
            enabled = enabled,
            shape = RoundedCornerShape(16.dp),
            textStyle = if (mono) MonoStyle else MaterialTheme.typography.bodyMedium,
            trailingIcon = trailing,
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                focusedBorderColor = MaterialTheme.colorScheme.secondary.copy(alpha = 0.55f),
                unfocusedBorderColor = Color.Transparent,
                disabledBorderColor = Color.Transparent,
                focusedTextColor = MaterialTheme.colorScheme.onSurface,
                unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                cursorColor = MaterialTheme.colorScheme.secondary,
            ),
            supportingText = supporting?.let {
                { Text(it, style = MaterialTheme.typography.bodySmall) }
            },
        )
    }
}

/** 区块标题：纯排版建立层级，不加装饰线 */
@Composable
fun GlassSection(
    title: String,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
    content: (@Composable ColumnScope.() -> Unit)? = null,
) {
    Column(modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                title,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            trailing?.invoke()
        }
        if (content != null) {
            Spacer(Modifier.height(12.dp))
            content()
        }
    }
}

/**
 * 列表行。
 *
 * 按压用背景色渐变而非涟漪：涟漪在玻璃上像水渍。
 * 箭头在按下时向右轻移 2dp —— 暗示「要去那里」。
 */
@Composable
fun GlassRow(
    title: String,
    subtitle: String? = null,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()

    val bg by animateColorAsState(
        targetValue = if (pressed && onClick != null) {
            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.055f)
        } else Color.Transparent,
        animationSpec = Motion.press(),
        label = "rowBg",
    )
    val reduce = LocalReduceMotion.current
    val nudge by animateFloatAsState(
        targetValue = if (pressed && onClick != null && !reduce) Motion.PRESS_ROW_NUDGE else 0f,
        animationSpec = Motion.press(),
        label = "rowNudge",
    )

    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(bg)
            .then(
                if (onClick != null) {
                    Modifier.clickable(
                        interactionSource = interaction,
                        indication = null,
                        onClick = onClick,
                    )
                } else Modifier
            )
            .padding(horizontal = 12.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leading != null) {
            leading()
            Spacer(Modifier.width(12.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (subtitle != null) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Box(Modifier.padding(start = 6.dp)) {
            if (trailing != null) {
                // 用 graphicsLayer 位移，避免触发重新布局
                Box(Modifier.graphicsLayerTranslate(nudge)) { trailing() }
            }
        }
    }
}

/**
 * 纯位移修饰，走图层，不参与布局。
 *
 * 注意：graphicsLayer 是 Modifier 的扩展函数，必须用接收者调用。
 * 写成全限定名 androidx.compose.ui.graphics.graphicsLayer { } 会被当成
 * 普通顶层函数，lambda 拿不到 GraphicsLayerScope，translationX / density 就都解析不了。
 */
private fun Modifier.graphicsLayerTranslate(x: Float): Modifier =
    this.graphicsLayer { translationX = x * density }

/**
 * 参数滑块。
 *
 * 轨道细、圆点小，数值用等宽字体对齐。
 * HIG：滑块必须 1:1 跟随手指，不做任何吸附或动画滞后。
 */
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
                color = MaterialTheme.colorScheme.secondary,
                fontWeight = FontWeight.Medium,
            )
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onChange,
            onValueChangeFinished = onChangeFinished,
            valueRange = range,
            enabled = enabled,
            colors = SliderDefaults.colors(
                thumbColor = MaterialTheme.colorScheme.primary,
                activeTrackColor = MaterialTheme.colorScheme.primary,
                inactiveTrackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f),
            ),
        )
    }
}

/** 「不支持」提示：安静说明，不用警告色 */
@Composable
fun UnsupportedNote(text: String) {
    Box(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.035f))
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Text(
            text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
