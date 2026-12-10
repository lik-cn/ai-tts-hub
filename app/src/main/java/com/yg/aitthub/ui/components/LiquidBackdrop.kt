package com.yg.aitthub.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import com.yg.aitthub.data.model.AppThemeStyle
import com.yg.aitthub.ui.theme.AppleCanvas
import com.yg.aitthub.ui.theme.InnerGlow
import com.yg.aitthub.ui.theme.LightField
import com.yg.aitthub.ui.theme.LocalReduceMotion
import com.yg.aitthub.ui.theme.LocalThemeStyle
import com.yg.aitthub.ui.theme.Motion
import com.yg.aitthub.ui.theme.SpecularBottom
import com.yg.aitthub.ui.theme.SpecularTop
import com.yg.aitthub.ui.theme.ToolCanvas
import com.yg.aitthub.ui.theme.ToolCard
import kotlin.math.cos
import kotlin.math.sin

/**
 * 背景层 —— 按当前视觉风格分支渲染（API 签名与默认值保持不变）。
 *
 * - GLASS：原光场漂移 + 色雾 + 顶部冷光（完整保留，含 4 档离散步进与 reduce 停帧）
 * - APPLE：纯 #F5F5F7 平面底，无光场、无动画、无绘制负载
 * - DARK：近黑渐变底 + 两团极弱冷雾，固定不漂移，低密度
 */
@Composable
fun LiquidBackdrop(
    modifier: Modifier = Modifier,
    colors: List<Color> = LightField,
    animate: Boolean = true,
    intensity: Float = 1f,
) {
    val style = LocalThemeStyle.current

    when (style) {
        AppThemeStyle.APPLE -> {
            Canvas(modifier.fillMaxSize()) {
                drawRect(color = AppleCanvas)
            }
        }
        AppThemeStyle.DARK -> {
            Canvas(modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                drawRect(
                    brush = Brush.verticalGradient(
                        listOf(ToolCanvas, ToolCard, ToolCanvas),
                    ),
                )
                // 固定位置、极弱透明度，只给近黑底一点层次，不创建 infinite transition
                colors.take(2).forEachIndexed { i, c ->
                    val cx = w * (0.22f + 0.45f * i)
                    val cy = h * (0.20f + 0.45f * i)
                    val r = w * 0.75f
                    drawCircle(
                        brush = Brush.radialGradient(
                            colorStops = arrayOf(
                                0.0f to c.copy(alpha = 0.07f * intensity),
                                1.0f to Color.Transparent,
                            ),
                            center = Offset(cx, cy),
                            radius = r,
                        ),
                        radius = r,
                        center = Offset(cx, cy),
                    )
                }
            }
        }
        AppThemeStyle.GLASS -> GlassBackdrop(modifier, colors, animate, intensity)
    }
}

/**
 * GLASS 背景光场 —— Liquid Glass 的前提。
 *
 * 玻璃是透明的，它看起来像玻璃的唯一原因是背后有东西可折射。
 * 所以背景不是「装饰」，而是材质的组成部分。
 *
 * 三个约束：
 * 1. 色雾半径远大于屏幕，避免看出「圆」的边界
 * 2. 透明度压到 0.09–0.19，否则玻璃表面会变脏
 * 3. 漂移周期 28s，拆成 4 档相位（每档 7s + 1s 淡移）降低全屏 paint；
 *    reduce / animate=false 时不创建 infinite transition，连帧调度都停掉
 */
@Composable
private fun GlassBackdrop(
    modifier: Modifier,
    colors: List<Color>,
    animate: Boolean,
    intensity: Float,
) {
    val reduce = LocalReduceMotion.current
    // reduce / animate=false 时不创建 infinite transition，彻底停帧。
    val t = if (animate && !reduce) DriftPhase() else null
    val phase = if (t != null) {
        // 把连续 t 量化为 4 档，再用 t 的小数段做 1s 淡移（7s 稳 + 1s 移 = 8s/档）。
        val stepped = (t * 4f).toInt().coerceIn(0, 3) * 0.25f
        val local = (t * 4f) % 1f
        val blend = ((local - 0.875f) / 0.125f).coerceIn(0f, 1f)
        val next = ((stepped + 0.25f) % 1f).coerceIn(0f, 0.75f)
        stepped + (next - stepped) * blend
    } else {
        0.35f
    }

    // 深色模式下玻璃要换成深色底，否则白底玻璃上放白字
    val dark = isSystemInDarkTheme()

    Canvas(modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height

        drawRect(
            brush = Brush.verticalGradient(
                if (dark) {
                    listOf(
                        Color(0xFF12121A),
                        Color(0xFF0B0B0F),
                        Color(0xFF07070B),
                    )
                } else {
                    listOf(
                        Color(0xFFF8F8FB),
                        Color(0xFFF2F2F7),
                        Color(0xFFECECF1),
                    )
                }
            )
        )

        colors.forEachIndexed { i, c ->
            val seed = i * 2.399f
            val angle = phase * 6.2831855f + seed
            val cx = w * (0.20f + 0.30f * i) + cos(angle) * w * 0.10f
            val cy = h * (0.16f + 0.27f * i) + sin(angle * 0.8f) * h * 0.07f
            val r = w * (0.80f - i * 0.12f)

            val a1 = if (dark) 0.30f else 0.19f
            val a2 = if (dark) 0.14f else 0.085f

            drawCircle(
                brush = Brush.radialGradient(
                    colorStops = arrayOf(
                        0.0f to c.copy(alpha = a1 * intensity),
                        0.45f to c.copy(alpha = a2 * intensity),
                        1.0f to Color.Transparent,
                    ),
                    center = Offset(cx, cy),
                    radius = r,
                ),
                radius = r,
                center = Offset(cx, cy),
            )
        }

        val topAlpha = if (dark) 0.10f else 0.50f
        drawRect(
            brush = Brush.linearGradient(
                colorStops = arrayOf(
                    0.0f to Color.White.copy(alpha = topAlpha),
                    0.35f to Color.White.copy(alpha = topAlpha * 0.2f),
                    1.0f to Color.Transparent,
                ),
                start = Offset(w * 0.1f, 0f),
                end = Offset(w * 0.75f, h * 0.55f),
            )
        )
    }
}

/**
 * 玻璃材质修饰符 —— GLASS 风格的底层材质原语。
 *
 * 保持非 Composable 的纯 Modifier 签名不变，任何调用点都无需改动；
 * 全局风格切换由 [LiquidBackdrop] 与 [GlassPanel] 消费 LocalThemeStyle 完成。
 *
 * 不用半透明色块「假装」玻璃，而是叠三层：
 * 1. 底色 —— 高透明白，透出背后光场
 * 2. 镜面边 —— 左上亮、右下暗的对角渐变描边（光打在棱上）
 * 3. 内侧高光 —— 沿上边缘的一条更亮细线，给厚度
 *
 * @param corner 圆角半径，需与调用方 shape 一致
 * @param strong true = 更实的玻璃（浮起/选中态）
 */
fun Modifier.liquidGlass(
    corner: Int = 26,
    strong: Boolean = false,
    fillOverride: Color? = null,
): Modifier {
    val shape: Shape = RoundedCornerShape(corner.dp)
    val base = fillOverride ?: if (strong) {
        com.yg.aitthub.ui.theme.GlassFillStrong
    } else {
        com.yg.aitthub.ui.theme.GlassFill
    }
    return this
        .clip(shape)
        .background(base, shape)
        .drawWithCache {
            val stroke = 1.dp.toPx()
            val inset = stroke * 1.7f
            val w = size.width
            val cornerPx = corner.dp.toPx()
            val glowBrush = Brush.horizontalGradient(
                listOf(
                    InnerGlow.copy(alpha = 0f),
                    InnerGlow,
                    InnerGlow.copy(alpha = 0f),
                ),
                startX = cornerPx,
                endX = w - cornerPx,
            )
            onDrawWithContent {
                drawContent()
                drawLine(
                    brush = glowBrush,
                    start = Offset(cornerPx, inset),
                    end = Offset(w - cornerPx, inset),
                    strokeWidth = stroke * 0.85f,
                )
            }
        }
        .border(
            width = 1.dp,
            brush = Brush.linearGradient(
                colorStops = arrayOf(
                    0.0f to SpecularTop,
                    0.45f to SpecularBottom,
                    1.0f to SpecularTop.copy(alpha = SpecularTop.alpha * 0.4f),
                ),
            ),
            shape = shape,
        )
}

/** 光场漂移相位。只在需要动时调用；绘制端把连续值量化为 4 档。 */
@Composable
private fun DriftPhase(): Float {
    val transition = rememberInfiniteTransition(label = "drift")
    return transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(Motion.ORB_DRIFT, easing = Motion.EaseOut),
            repeatMode = RepeatMode.Restart,
        ),
        label = "phase",
    ).value
}
