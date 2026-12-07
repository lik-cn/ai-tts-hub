package com.yg.aitthub.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.yg.aitthub.ui.theme.Motion
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * 波形：播放/合成中的可视化。
 *
 * 用规范的柔和方式呈现——细线条、低饱和、缓慢起伏，
 * 不用霓虹渐变竖条。颜色取当前主题 ink，保持编辑感。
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
    val transition = rememberInfiniteTransition(label = "wave")
    val t by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "t",
    )

    Canvas(modifier.size(width = (barWidth + 3.dp) * barCount, height = maxHeight)) {
        val bw = barWidth.toPx()
        val gap = 3.dp.toPx()
        val h = size.height
        val phase = if (active) t else 0.2f

        for (i in 0 until barCount) {
            val wave = sin((phase * 2 * PI) + i * 0.85).toFloat()
            val norm = (wave + 1f) / 2f
            val barH = h * (0.22f + norm * 0.78f)
            val x = i * (bw + gap)
            val top = (h - barH) / 2

            drawRoundRect(
                color = color.copy(alpha = 0.85f),
                topLeft = Offset(x, top),
                size = Size(bw, barH),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(bw / 2, bw / 2),
            )
        }
    }
}

/**
 * 状态点：极简。运行中是缓慢呼吸的实心点，停止是空心圈。
 * 不用扩散光环——那太「仪表盘」，与杂志气质不符。
 */
@Composable
fun StatusDot(
    color: Color,
    modifier: Modifier = Modifier,
    active: Boolean = true,
    size: Dp = 8.dp,
) {
    val transition = rememberInfiniteTransition(label = "dot")
    val alpha by transition.animateFloat(
        initialValue = 1f,
        targetValue = 0.35f,
        animationSpec = infiniteRepeatable(
            animation = tween(2000, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "dotAlpha",
    )

    Canvas(modifier.size(size * 2)) {
        val r = size.toPx() / 2
        val c = Offset(this.size.width / 2, this.size.height / 2)
        if (active) {
            drawCircle(color = color.copy(alpha = alpha), radius = r, center = c)
        } else {
            drawCircle(
                color = color.copy(alpha = 0.5f),
                radius = r,
                center = c,
                style = Stroke(width = 1.5.dp.toPx()),
            )
        }
    }
}

