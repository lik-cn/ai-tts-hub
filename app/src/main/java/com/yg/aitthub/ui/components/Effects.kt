package com.yg.aitthub.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.yg.aitthub.ui.theme.LocalReduceMotion
import com.yg.aitthub.ui.theme.Motion
import kotlin.math.PI
import kotlin.math.sin

/**
 * 波形：播放/合成中的可视化。
 *
 * HIG：这是「状态指示」，不是装饰。所以：
 * - 静止时保持一个稳定的低振幅，不能完全归零（那看起来像坏了）
 * - 循环周期 1.6s，落在人耳舒适的呼吸节奏
 * - 静止与减弱动效统一稳态相位 0.15f，消除"动画卡住"的观感；
 *   reduce 时不创建 infinite transition，连帧调度都停掉
 */
@Composable
fun SoundWave(
    color: Color,
    modifier: Modifier = Modifier,
    active: Boolean = true,
    barCount: Int = 5,
    barWidth: Dp = 2.dp,
    maxHeight: Dp = 20.dp,
) {
    val reduce = LocalReduceMotion.current
    // reduce / 非播放态：连 infinite transition 都不创建，彻底停帧。
    // animateFloat 的 spec 不能把 snap 与 infiniteRepeatable 混在一个 if 里（类型不同），
    // 所以抽出独立 composable：只有需要动画时才调用它。
    val phase = if (reduce || !active) 0.15f else WavePhase()

    Canvas(modifier.size(width = (barWidth + 3.dp) * barCount, height = maxHeight)) {
        val bw = barWidth.toPx()
        val gap = 3.dp.toPx()
        val h = size.height
        val corner = CornerRadius(bw / 2, bw / 2)

        for (i in 0 until barCount) {
            val wave = sin((phase * 2 * PI) + i * 0.85).toFloat()
            val norm = (wave + 1f) / 2f
            // 振幅下限 0.18，保证即使相位在波谷也有可见高度
            val barH = h * (0.18f + norm * 0.82f)
            val x = i * (bw + gap)
            val top = (h - barH) / 2

            drawRoundRect(
                color = color.copy(alpha = 0.88f),
                topLeft = Offset(x, top),
                size = Size(bw, barH),
                cornerRadius = corner,
            )
        }
    }
}

/**
 * 状态点。
 *
 * 运行中：呼吸式明暗（2.4s 周期，alpha 1.0↔0.5）。
 * 停止：空心圈，明确区分「没开」和「开了但静音」。
 */
@Composable
fun StatusDot(
    color: Color,
    modifier: Modifier = Modifier,
    active: Boolean = true,
    size: Dp = 8.dp,
) {
    val reduce = LocalReduceMotion.current
    // reduce 时不创建无限动画，直接固定 alpha
    val a = if (reduce) 1f else DotAlpha()

    Canvas(modifier.size(size * 2)) {
        val r = size.toPx() / 2
        val c = Offset(this.size.width / 2, this.size.height / 2)
        if (active) {
            drawCircle(color = color.copy(alpha = a), radius = r, center = c)
        } else {
            drawCircle(
                color = color.copy(alpha = 0.45f),
                radius = r,
                center = c,
                style = Stroke(width = 1.4.dp.toPx()),
            )
        }
    }
}

/** 波形相位动画。只在需要动时被调用，reduce 时不调用即无帧调度。 */
@Composable
private fun WavePhase(): Float {
    val transition = rememberInfiniteTransition(label = "wave")
    return transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(Motion.WAVE_LOOP, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "t",
    ).value
}

/** 状态点呼吸 alpha。只在需要动时被调用。 */
@Composable
private fun DotAlpha(): Float {
    val transition = rememberInfiniteTransition(label = "dot")
    return transition.animateFloat(
        initialValue = 1f,
        targetValue = 0.5f,
        animationSpec = infiniteRepeatable(
            animation = tween(Motion.DOT_LOOP, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "dotAlpha",
    ).value
}

