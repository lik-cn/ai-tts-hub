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
 * - 循环周期 1.8s，落在人耳舒适的呼吸节奏
 * - 减弱动效时冻结相位，只保留静态形态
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
    val transition = rememberInfiniteTransition(label = "wave")
    val t by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(Motion.WAVE_LOOP, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "t",
    )
    val phase = when {
        reduce -> 0.15f          // 冻结但保留形态
        active -> t
        else -> 0.2f
    }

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
 * 运行中：呼吸式明暗（2s 周期）。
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
    val transition = rememberInfiniteTransition(label = "dot")
    val alpha by transition.animateFloat(
        initialValue = 1f,
        targetValue = 0.38f,
        animationSpec = infiniteRepeatable(
            animation = tween(Motion.DOT_LOOP, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "dotAlpha",
    )
    val a = if (reduce) 1f else alpha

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
