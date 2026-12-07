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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.yg.aitthub.ui.theme.GlowPalette
import com.yg.aitthub.ui.theme.GlowWarm
import com.yg.aitthub.ui.theme.Motion
import com.yg.aitthub.ui.theme.SkyFrom
import com.yg.aitthub.ui.theme.SkyTo
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * 背景光晕 —— 参考图最核心的视觉。
 *
 * 依据规范：
 * - mintlify 的「atmospheric gradient hero」：天蓝冷端 → 暖米暖端的大气渐变
 * - 参考图的斜射光束 + 三色光球
 *
 * 四层叠加（从下到上）：
 * 1. 大气渐变底（sky → warm）
 * 2. 斜射光束（左上白 → 右下透明）
 * 3. 三色柔光球（紫/蓝/青，缓慢漂移）
 * 4. 左下角暖补光
 */
@Composable
fun GlowBackground(
    modifier: Modifier = Modifier,
    colors: List<Color> = GlowPalette,
    animate: Boolean = true,
) {
    val transition = rememberInfiniteTransition(label = "glow")
    val t by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(Motion.ORB_DRIFT, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "phase",
    )
    val phase = if (animate) t else 0.3f

    Canvas(modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height

        // 1) 大气渐变底：左上偏冷，右下偏暖
        drawRect(
            brush = Brush.linearGradient(
                colorStops = arrayOf(
                    0.0f to SkyFrom.copy(alpha = 0.28f),
                    0.45f to SkyTo.copy(alpha = 0.12f),
                    1.0f to Color.Transparent,
                ),
                start = Offset(0f, 0f),
                end = Offset(w, h),
            ),
        )

        // 2) 斜射光束：参考图里那道从左上打下来的光
        drawRect(
            brush = Brush.linearGradient(
                colorStops = arrayOf(
                    0.0f to Color.White.copy(alpha = 0.62f),
                    0.28f to Color.White.copy(alpha = 0.20f),
                    0.62f to Color.Transparent,
                ),
                start = Offset(w * 0.02f, 0f),
                end = Offset(w * 0.70f, h * 0.60f),
            ),
        )

        // 3) 三色柔光球：紫 / 蓝 / 青，右上区域
        colors.forEachIndexed { i, c ->
            val angle = (phase * 2 * PI + i * 2.2).toFloat()
            val cx = w * (0.64f + 0.09f * i) + cos(angle) * w * 0.045f
            val cy = h * (0.14f + 0.11f * i) + sin(angle + i) * h * 0.025f
            val r = w * (0.48f - i * 0.055f)

            drawCircle(
                brush = Brush.radialGradient(
                    colorStops = arrayOf(
                        0.0f to c.copy(alpha = 0.40f),
                        0.50f to c.copy(alpha = 0.15f),
                        1.0f to Color.Transparent,
                    ),
                    center = Offset(cx, cy),
                    radius = r,
                ),
                radius = r,
                center = Offset(cx, cy),
            )
        }

        // 4) 左下角暖补光，压住下半部的灰
        drawCircle(
            brush = Brush.radialGradient(
                colorStops = arrayOf(
                    0.0f to GlowWarm.copy(alpha = 0.34f),
                    1.0f to Color.Transparent,
                ),
                center = Offset(w * 0.10f, h * 0.86f),
                radius = w * 0.58f,
            ),
            radius = w * 0.58f,
            center = Offset(w * 0.10f, h * 0.86f),
        )
    }
}

/**
 * 顶栏品牌标记：黑圆 + 四角星 + 名字。
 * 对应参考图左上角的 logo 区域。
 */
@Composable
fun BrandMark(
    name: String,
    modifier: Modifier = Modifier,
) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .background(MaterialTheme.colorScheme.primary, CircleShape)
                .padding(6.dp),
        ) {
            Canvas(Modifier.size(14.dp)) {
                val c = Offset(size.width / 2, size.height / 2)
                val r = size.width / 2
                // 中心圆
                drawCircle(Color.White, radius = r * 0.32f, center = c)
                // 四角小点，呼应参考图的星形 logo
                for (i in 0 until 4) {
                    val a = (i * PI / 2).toFloat()
                    drawCircle(
                        Color.White.copy(alpha = 0.9f),
                        radius = r * 0.15f,
                        center = Offset(c.x + cos(a) * r * 0.60f, c.y + sin(a) * r * 0.60f),
                    )
                }
            }
        }
        Spacer(Modifier.width(8.dp))
        Text(
            name,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground,
        )
    }
}
