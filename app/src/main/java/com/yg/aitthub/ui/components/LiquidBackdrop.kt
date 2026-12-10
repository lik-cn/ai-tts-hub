package com.yg.aitthub.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.unit.dp
import com.yg.aitthub.ui.theme.InnerGlow
import com.yg.aitthub.ui.theme.LightField
import com.yg.aitthub.ui.theme.LocalReduceMotion
import com.yg.aitthub.ui.theme.Motion
import com.yg.aitthub.ui.theme.SpecularBottom
import com.yg.aitthub.ui.theme.SpecularTop
import kotlin.math.cos
import kotlin.math.sin

/**
 * 背景光场 —— Liquid Glass 的前提。
 *
 * 玻璃是透明的，它看起来像玻璃的唯一原因是背后有东西可折射。
 * 所以背景不是「装饰」，而是材质的组成部分。
 *
 * 三个约束：
 * 1. 色雾半径远大于屏幕，避免看出「圆」的边界
 * 2. 透明度压到 0.09–0.19，否则玻璃表面会变脏
 * 3. 漂移周期 28s，拆成 4 档相位（每档 7s + 1s 淡移）降低全屏 paint；
 *    reduce / animate=false 时不创建 infinite transition，连帧调度都停掉
 *    （HIG 明确警告避免 0.2Hz 附近的缓慢振荡）
 */
@Composable
fun LiquidBackdrop(
    modifier: Modifier = Modifier,
    colors: List<Color> = LightField,
    animate: Boolean = true,
    intensity: Float = 1f,
) {
    // 全屏光场每帧重绘三枚径向渐变，是全屏 paint 负载。
    // reduce / animate=false 时用 snap(0.35f)：transition 没有无限动画可跑，彻底停帧。
    // 常规态改为 4 档离散步进（0 / 0.25 / 0.5 / 0.75，每档 7s，档间 1s 淡移），
    // 视觉上仍是缓慢呼吸，但每帧颜色差异来自 easing 插值而非持续线性推进。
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

    // 深色模式必须换一套底：浅色底会让深色玻璃上的白字失去对比
    val dark = androidx.compose.foundation.isSystemInDarkTheme()

    Canvas(modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height

        // 底色：极浅（或极深）的中性，让上层玻璃有对比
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

        // 色雾：位置错开、半径极大、透明度极低
        colors.forEachIndexed { i, c ->
            val seed = i * 2.399f                  // 黄金角，避免同步
            val angle = phase * 6.2831855f + seed
            val cx = w * (0.20f + 0.30f * i) + cos(angle) * w * 0.10f
            val cy = h * (0.16f + 0.27f * i) + sin(angle * 0.8f) * h * 0.07f
            val r = w * (0.80f - i * 0.12f)

            // 深色底上色雾要更亮一点才看得出来，但不能亮到发灰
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

        // 顶部冷光：给玻璃一个明确的光源方向
        // 深色下改用很淡的冷白，避免整片泛白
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
 * 玻璃材质修饰符。
 *
 * 不用半透明色块「假装」玻璃，而是叠三层：
 * 1. 底色 —— 高透明白，透出背后光场
 * 2. 镜面边 —— 左上亮、右下暗的对角渐变描边（光打在棱上）
 * 3. 内侧高光 —— 沿上边缘的一条更亮细线，给厚度
 *
 * 三层叠在一起才读成「一块玻璃」，否则只是个灰方块。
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
        // 内侧高光：贴在上边缘的一条亮线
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
        // 镜面边：对角渐变，左上最亮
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

