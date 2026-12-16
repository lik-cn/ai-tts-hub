package com.yg.aitthub.ui.components

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Cached, feathered rim shadows. No bitmap capture or continuously running effect is needed. */
internal fun Modifier.neumorphicDepth(corner: Dp, inset: Boolean, dark: Boolean): Modifier = drawWithCache {
    val radius = corner.toPx().coerceAtMost(size.minDimension / 2f)
    val rim = Path().apply { addRoundRect(RoundRect(0f, 0f, size.width, size.height, CornerRadius(radius))) }
    val distance = 3.dp.toPx()
    val softness = 7.dp.toPx()
    val shade = if (dark) Color.Black else Color(0xFF897F71)
    val light = if (dark) Color(0xFF6A7C80) else Color.White
    onDrawWithContent {
        if (!inset) {
            clipPath(rim, ClipOp.Difference) {
                // Stacked low-opacity silhouettes approximate a soft blur around each offset plane.
                for (step in 12 downTo 1) {
                    val spread = softness * step / 12f
                    val extent = Size(size.width + spread * 2, size.height + spread * 2)
                    val corners = CornerRadius(radius + spread)
                    drawRoundRect(light.copy(alpha = if (dark) .022f else .065f),
                        Offset(-distance - spread, -distance - spread), extent, corners)
                    drawRoundRect(shade.copy(alpha = if (dark) .045f else .028f),
                        Offset(distance - spread, distance - spread), extent, corners)
                }
            }
        }
        drawContent()
        if (inset) {
            clipPath(rim) {
                for (step in 12 downTo 1) {
                    val spread = softness * step / 12f
                    val stroke = Stroke(spread * 2f)
                    // Positive offset puts the dark inner rim at the top/left; light at the bottom/right.
                    drawRoundRect(shade.copy(alpha = if (dark) .035f else .022f),
                        Offset(distance, distance), size, CornerRadius(radius), style = stroke)
                    drawRoundRect(light.copy(alpha = if (dark) .018f else .045f),
                        Offset(-distance, -distance), size, CornerRadius(radius), style = stroke)
                }
            }
        }
    }
}
