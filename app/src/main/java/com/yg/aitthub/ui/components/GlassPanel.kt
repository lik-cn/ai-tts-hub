package com.yg.aitthub.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.isSystemInDarkTheme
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
import com.yg.aitthub.data.model.AppThemeStyle
import com.yg.aitthub.ui.theme.AppleBlue
import com.yg.aitthub.ui.theme.DarkGlass
import com.yg.aitthub.ui.theme.DarkGlassStrong
import com.yg.aitthub.ui.theme.GlassFill
import com.yg.aitthub.ui.theme.GlassFillStrong
import com.yg.aitthub.ui.theme.InnerGlow
import com.yg.aitthub.ui.theme.LocalReduceMotion
import com.yg.aitthub.ui.theme.LocalThemeStyle
import com.yg.aitthub.ui.theme.MonoStyle
import com.yg.aitthub.ui.theme.Motion
import com.yg.aitthub.ui.theme.PillBlackPressed
import com.yg.aitthub.ui.theme.SpecularBottom
import com.yg.aitthub.ui.theme.SpecularTop
import com.yg.aitthub.ui.theme.SpecularTopDark
import com.yg.aitthub.ui.theme.StyleTokens

/**
 * 全局卡片容器 —— 按当前视觉风格分支渲染。
 *
 * - GLASS：半透明玻璃 + 镜面边 + 上缘高光（原 Liquid Glass 行为，逐项保留）
 * - APPLE：纯白卡、18dp 圆角、极淡发丝边、无高光/无装饰阴影、单色强调
 * - DARK：近黑卡、发丝边框、薰衣草强调、低装饰密度
 *
 * 交互物理不变：pointer-down 即反馈、弹簧缩放、中途移开可自然回位。
 * 所有调用点的参数签名与默认值保持兼容。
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
    val style = LocalThemeStyle.current
    val tokens = StyleTokens.of(style)

    // 只有可点击的面板才缩，静态卡片乱缩会让人误以为能点
    val reduce = LocalReduceMotion.current
    val active = pressed && onClick != null
    val scale by animateFloatAsState(
        targetValue = if (active && !reduce) Motion.PRESS_PANEL else 1f,
        animationSpec = Motion.press(),
        label = "glassScale",
    )

    // GLASS 尊重调用点 corner；APPLE 固定 18dp（panelRadius）；DARK 用 cardRadius。
    val radius = when (style) {
        AppThemeStyle.GLASS -> corner.dp
        AppThemeStyle.APPLE -> tokens.panelRadius
        AppThemeStyle.DARK -> tokens.cardRadius
    }
    val shape = RoundedCornerShape(radius)

    val dark = isSystemInDarkTheme()
    val fill by animateColorAsState(
        targetValue = when (style) {
            AppThemeStyle.GLASS -> when {
                dark && (strong || active) -> DarkGlassStrong
                dark -> DarkGlass
                strong || active -> GlassFillStrong
                else -> GlassFill
            }
            // 苹果：纯白卡；按下仅轻微灰化，保持单色克制
            AppThemeStyle.APPLE -> if (active) {
                MaterialTheme.colorScheme.surfaceVariant
            } else {
                MaterialTheme.colorScheme.surface
            }
            // 深色工具：近黑卡；选中/按下抬升一档
            AppThemeStyle.DARK -> if (strong || active) {
                MaterialTheme.colorScheme.surfaceContainerHigh
            } else {
                MaterialTheme.colorScheme.surface
            }
        },
        // 与缩放用同一支弹簧：按压时缩放与变色必须合拍
        animationSpec = Motion.press(),
        label = "glassFill",
    )

    // 描边：玻璃用镜面亮线；苹果/深色用 token 发丝边（不叠加阴影）
    val edge: BorderStroke? = when (style) {
        AppThemeStyle.GLASS -> BorderStroke(
            1.dp,
            if (dark) SpecularTopDark else SpecularTop,
        )
        AppThemeStyle.APPLE, AppThemeStyle.DARK -> if (tokens.hasBorder) {
            BorderStroke(tokens.borderWidth, MaterialTheme.colorScheme.outline)
        } else {
            null
        }
    }

    var base = modifier
        .fillMaxWidth()
        .scale(scale)
        .clip(shape)
        .background(fill, shape)

    // 上缘内侧高光只属于玻璃材质；苹果/深色禁止装饰性高光
    if (style == AppThemeStyle.GLASS) {
        base = base.drawWithCache {
            val stroke = 1.dp.toPx()
            val inset = stroke * 1.7f
            val w = size.width
            val cp = radius.toPx()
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
    }
    if (edge != null) {
        base = base.border(edge, shape)
    }
    base = base.then(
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
 * 主按钮 —— 全胶囊。
 *
 * - GLASS：深色玻璃胶囊（Ink 近黑，不是纯黑）
 * - APPLE：Apple 系统蓝 #0066CC 全胶囊 + 白字（硬指标，不再用黑胶囊）
 * - DARK：薰衣草 ToolAccent 胶囊
 *
 * 按压物理、enabled / loading 语义与回调保持原样。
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
    val style = LocalThemeStyle.current
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled && !reduce) Motion.PRESS_PILL else 1f,
        animationSpec = Motion.press(),
        label = "pillScale",
    )

    val baseColor = when (style) {
        AppThemeStyle.GLASS -> MaterialTheme.colorScheme.primary
        AppThemeStyle.APPLE -> AppleBlue          // #0066CC，全胶囊
        AppThemeStyle.DARK -> MaterialTheme.colorScheme.primary // ToolAccent
    }
    val pressedColor = when (style) {
        AppThemeStyle.GLASS -> PillBlackPressed
        AppThemeStyle.APPLE -> MaterialTheme.colorScheme.secondary // AppleBlueDeep
        AppThemeStyle.DARK -> MaterialTheme.colorScheme.primary.copy(alpha = 0.85f)
    }
    val bg by animateColorAsState(
        targetValue = when {
            !enabled -> baseColor.copy(alpha = 0.30f)
            pressed -> pressedColor
            else -> baseColor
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
 * 次要胶囊 —— 与主按钮共用按压物理，材质更轻。
 *
 * - GLASS：玻璃底 + 镜面边（原样）
 * - APPLE：白底 + 发丝边 + 蓝字（单色强调），最小 44dp 触控高度
 * - DARK：抬升近黑底 + 发丝边 + 主文字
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
    val style = LocalThemeStyle.current
    val tokens = StyleTokens.of(style)
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled && !reduce) Motion.PRESS_PILL else 1f,
        animationSpec = Motion.press(),
        label = "ghostScale",
    )

    val bg by animateColorAsState(
        targetValue = when (style) {
            AppThemeStyle.GLASS -> if (pressed) {
                MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f)
            } else {
                MaterialTheme.colorScheme.onSurface.copy(alpha = if (enabled) 0.055f else 0.03f)
            }
            AppThemeStyle.APPLE -> if (pressed) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.10f)
            } else {
                MaterialTheme.colorScheme.surface
            }
            AppThemeStyle.DARK -> if (pressed) {
                MaterialTheme.colorScheme.surfaceContainerHigh
            } else {
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (enabled) 0.9f else 0.5f)
            }
        },
        animationSpec = Motion.press(),
        label = "ghostBg",
    )

    val edge = when (style) {
        AppThemeStyle.GLASS -> BorderStroke(1.dp, SpecularBottom)
        AppThemeStyle.APPLE, AppThemeStyle.DARK -> if (tokens.hasBorder) {
            BorderStroke(tokens.borderWidth, MaterialTheme.colorScheme.outline)
        } else {
            null
        }
    }
    val textColor = when (style) {
        AppThemeStyle.GLASS -> if (enabled) MaterialTheme.colorScheme.onSurface
        else MaterialTheme.colorScheme.onSurfaceVariant
        AppThemeStyle.APPLE -> if (enabled) AppleBlue else MaterialTheme.colorScheme.onSurfaceVariant
        AppThemeStyle.DARK -> if (enabled) MaterialTheme.colorScheme.onSurface
        else MaterialTheme.colorScheme.onSurfaceVariant
    }
    // 苹果风保证 44dp 触控目标（调用点传更小值时也抬到 44）
    val pillHeight = if (style == AppThemeStyle.APPLE && height < 44) 44 else height

    var chip = modifier
        .height(pillHeight.dp)
        .scale(scale)
        .clip(RoundedCornerShape(9999.dp))
        .background(bg)
    if (edge != null) {
        chip = chip.border(edge, RoundedCornerShape(9999.dp))
    }
    Box(
        chip.clickable(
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
            color = textColor,
            modifier = Modifier.padding(horizontal = 16.dp),
        )
    }
}

/**
 * 输入框：按风格切换容器、描边与光标色。
 *
 * 焦点态用一圈柔和的强调色描边，而不是 Material 默认的粗线 ——
 * 粗线会破坏玻璃的轻薄感；苹果/深色则换成发丝边 + 单色强调。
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
    val style = LocalThemeStyle.current
    val tokens = StyleTokens.of(style)
    val fieldRadius = if (style == AppThemeStyle.GLASS) 16.dp else tokens.fieldRadius

    val container = when (style) {
        AppThemeStyle.GLASS -> MaterialTheme.colorScheme.surfaceVariant
        AppThemeStyle.APPLE -> MaterialTheme.colorScheme.surfaceVariant
        AppThemeStyle.DARK -> MaterialTheme.colorScheme.surfaceVariant
    }
    val focusBorder = when (style) {
        AppThemeStyle.GLASS -> MaterialTheme.colorScheme.secondary.copy(alpha = 0.55f)
        AppThemeStyle.APPLE -> AppleBlue.copy(alpha = 0.65f)
        AppThemeStyle.DARK -> MaterialTheme.colorScheme.primary.copy(alpha = 0.70f)
    }
    val idleBorder = when (style) {
        AppThemeStyle.GLASS -> Color.Transparent
        AppThemeStyle.APPLE, AppThemeStyle.DARK -> MaterialTheme.colorScheme.outline
    }
    val cursor = when (style) {
        AppThemeStyle.GLASS -> MaterialTheme.colorScheme.secondary
        AppThemeStyle.APPLE -> AppleBlue
        AppThemeStyle.DARK -> MaterialTheme.colorScheme.primary
    }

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
            shape = RoundedCornerShape(fieldRadius),
            textStyle = if (mono) MonoStyle else MaterialTheme.typography.bodyMedium,
            trailingIcon = trailing,
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = container,
                unfocusedContainerColor = container,
                disabledContainerColor = container.copy(alpha = 0.45f),
                focusedBorderColor = focusBorder,
                unfocusedBorderColor = idleBorder,
                disabledBorderColor = Color.Transparent,
                focusedTextColor = MaterialTheme.colorScheme.onSurface,
                unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                cursorColor = cursor,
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
 * 列表行 —— 三种风格共用按压物理，材质按主题切换。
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
    val style = LocalThemeStyle.current

    val bg by animateColorAsState(
        targetValue = when {
            pressed && onClick != null -> when (style) {
                AppThemeStyle.GLASS -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.055f)
                AppThemeStyle.APPLE -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f)
                AppThemeStyle.DARK -> MaterialTheme.colorScheme.surfaceContainerHigh
            }
            else -> Color.Transparent
        },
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
 *
 * 关键行为（播放 bug 修复相关，必须保留）：
 * [onChange] 在拖动过程中逐帧回调，[onChangeFinished] 只在手指抬起时回调一次，
 * 两者分开传给 Slider，不能合并、不能把 finished 挪进 onChange。
 * 颜色按风格取 colorScheme.primary：GLASS=近黑、APPLE=#0066CC、DARK=薰衣草。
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
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Medium,
            )
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onChange,               // 逐帧：保留
            onValueChangeFinished = onChangeFinished, // 抬手一次：保留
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
    val style = LocalThemeStyle.current
    Box(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(
                when (style) {
                    AppThemeStyle.GLASS -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.035f)
                    AppThemeStyle.APPLE, AppThemeStyle.DARK -> MaterialTheme.colorScheme.surfaceVariant
                }
            )
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Text(
            text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
