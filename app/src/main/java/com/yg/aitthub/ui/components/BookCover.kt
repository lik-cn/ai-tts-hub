package com.yg.aitthub.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.unit.dp
import kotlin.math.sin

fun coverPalette(title: String): Triple<Color, Color, Color> {
    val seed = title.hashCode() and Int.MAX_VALUE
    val (sky, ink, sun) = when (seed % 5) {
        0 -> Triple(0xff98d4c6, 0xff103f45, 0xffffeba9)
        1 -> Triple(0xffefad8c, 0xff542e41, 0xffffedbf)
        2 -> Triple(0xffafbae8, 0xff23375c, 0xfffae0ac)
        3 -> Triple(0xffe7ce92, 0xff254939, 0xfffff6dd)
        else -> Triple(0xffa2cdd4, 0xff17394e, 0xfff7be89)
    }
    return Triple(Color(sky), Color(ink), Color(sun))
}

/** Deterministic local artwork and its actual palette share one source. */
@Composable
fun BookCover(title: String, modifier: Modifier = Modifier) {
    val seed = title.hashCode() and Int.MAX_VALUE
    val (sky, ink, sun) = androidx.compose.runtime.remember(title) { coverPalette(title) }
    Canvas(modifier.clip(RoundedCornerShape(12.dp))) {
        val w = size.width
        val h = size.height
        drawRect(sky)
        val x = w * (0.34f + seed % 37 / 100f)
        drawCircle(sun, size.minDimension * .17f, Offset(x, h * .30f))
        // Contours resemble both mountain ridges and the grooves of a record.
        repeat(7) { band ->
            val ridge = Path().apply {
                moveTo(0f, h)
                for (i in 0..56) {
                    val u = i / 56f
                    val phase = u * 7f + band * .55f + seed % 19
                    lineTo(u * w, h * (.42f + band * .078f + .09f * sin(phase) + .024f * sin(phase * 2.7f)))
                }
                lineTo(w, h)
                close()
            }
            drawPath(ridge, ink.copy(alpha = .19f + band * .11f))
        }
        drawRect(Color.Black.copy(alpha = .12f), size = Size(w * .063f, h))
        drawLine(Color.White.copy(alpha = .45f), Offset(w * .065f, 0f), Offset(w * .065f, h), w * .006f)
        repeat(19) { i ->
            val barX = w * (.21f + i * .033f)
            val half = h * (.009f + ((seed ushr i) % 13) * .004f)
            drawLine(sun, Offset(barX, h * .78f - half), Offset(barX, h * .78f + half), w * .012f)
        }
    }
}
