package com.yg.aitthub.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * 背景光场的旧入口，保留给已有页面。
 *
 * 实现已迁移到 [LiquidBackdrop]：Liquid Glass 的玻璃需要背后有可折射的东西，
 * 背景从「装饰」变成了材质的一部分。
 */
@Composable
fun GlowBackground(
    modifier: Modifier = Modifier,
    colors: List<Color> = com.yg.aitthub.ui.theme.LightField,
    animate: Boolean = true,
) {
    LiquidBackdrop(
        modifier = modifier,
        colors = colors,
        animate = animate,
    )
}

/**
 * 品牌标记：玻璃圆底 + 声波图形。
 *
 * 图形语言取自「声音」本身：三条不同高度的圆角竖条，
 * 比抽象星形更能说明这是个语音产品。
 */
@Composable
fun BrandMark(
    name: String,
    modifier: Modifier = Modifier,
) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .size(30.dp)
                .background(MaterialTheme.colorScheme.primary, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(Modifier.size(14.dp)) {
                val w = size.width
                val h = size.height
                val barW = w * 0.16f
                val gap = w * 0.14f
                // 三根竖条，中间高两边低 —— 声波的最简形态
                val heights = floatArrayOf(0.46f, 0.92f, 0.62f)
                heights.forEachIndexed { i, frac ->
                    val x = (w - (barW * 3 + gap * 2)) / 2 + i * (barW + gap)
                    val barH = h * frac
                    drawRoundRect(
                        color = Color.White,
                        topLeft = Offset(x, (h - barH) / 2),
                        size = androidx.compose.ui.geometry.Size(barW, barH),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(barW / 2, barW / 2),
                    )
                }
            }
        }
        Spacer(Modifier.width(9.dp))
        Text(
            name,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground,
        )
    }
}
