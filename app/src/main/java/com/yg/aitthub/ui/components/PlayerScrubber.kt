package com.yg.aitthub.ui.components

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.yg.aitthub.ui.theme.LocalReduceMotion
import com.yg.aitthub.ui.theme.LocalExperience
import com.yg.aitthub.ui.theme.LocalResolvedDark
import com.yg.aitthub.data.model.VisualStyle
import com.yg.aitthub.ui.theme.MonoStyle
import com.yg.aitthub.ui.theme.Motion
import com.yg.aitthub.util.formatDuration
import kotlin.math.roundToInt

/** 草稿仅在手势内有效。抬手提交一次，取消或多指打断则回到真实进度。 */
@Composable
fun PlayerScrubber(
    progress: Float,
    positionMs: Long,
    durationMs: Long,
    onScrub: (Float) -> Unit,
    onScrubFinished: (Float) -> Unit,
    modifier: Modifier = Modifier,
    buffered: Float = 0f,
) {
    val reduce = LocalReduceMotion.current
    val colors = MaterialTheme.colorScheme
    val soft = LocalExperience.current.visualStyle == VisualStyle.NEUMORPHISM
    val dark = LocalResolvedDark.current
    val preview by rememberUpdatedState(onScrub)
    val commit by rememberUpdatedState(onScrubFinished)
    var draft by remember(durationMs) { mutableStateOf<Float?>(null) }
    val enabled = durationMs > 0L
    val shown = (draft ?: progress).coerceIn(0f, 1f)
    val elapsed = if (draft == null) positionMs else (shown * durationMs).toLong()
    val time = if (elapsed <= 0L) "00:00" else formatDuration(elapsed)
    val total = formatDuration(durationMs)
    val thickness by animateDpAsState(
        targetValue = if (draft == null) 5.dp else 8.dp,
        animationSpec = if (reduce) snap() else Motion.press(), label = "trackThickness",
    )
    Column(modifier) {
        BoxWithConstraints(Modifier.fillMaxWidth().height(Motion.TOUCH_TARGET.dp)
            .semantics {
                contentDescription = "播放进度"
                stateDescription = "$time / $total"
                progressBarRangeInfo = ProgressBarRangeInfo(shown, 0f..1f)
                if (!enabled) disabled() else setProgress { target ->
                    commit(target.coerceIn(0f, 1f))
                    true
                }
            }
            .pointerInput(durationMs) {
                if (!enabled) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown()
                    val width = size.width.toFloat()
                    if (width <= 0f) return@awaitEachGesture
                    down.consume()
                    try {
                        draft = (down.position.x / width).coerceIn(0f, 1f)
                        while (true) {
                            val change = awaitPointerEvent().changes.singleOrNull() ?: break
                            if (change.id != down.id || change.isConsumed) break
                            val ratio = (change.position.x / width).coerceIn(0f, 1f)
                            if (change.changedToUp()) {
                                change.consume()
                                commit(ratio)
                                break
                            }
                            if (!change.pressed) break
                            change.consume()
                            draft = ratio
                            preview(ratio)
                        }
                    } finally {
                        draft = null
                    }
                }
            }) {
            Canvas(Modifier.fillMaxSize()) {
                val h = thickness.toPx()
                val y = size.height / 2f
                fun segment(fraction: Float, color: Color) {
                    val w = size.width * fraction.coerceIn(0f, 1f)
                    if (w > 0f) drawRoundRect(color, Offset(0f, y - h / 2), Size(w, h), CornerRadius(h / 2, h / 2))
                }
                segment(1f, colors.onSurface.copy(alpha = .13f))
                if (soft) {
                    // Consistent top shade/bottom light marks an inset groove without moving hit targets.
                    drawLine(if (dark) Color.Black.copy(alpha = .32f) else Color.Black.copy(alpha = .12f),
                        Offset(0f, y - h / 2), Offset(size.width, y - h / 2), 1.dp.toPx())
                    drawLine(Color.White.copy(alpha = if (dark) .12f else .75f),
                        Offset(0f, y + h / 2), Offset(size.width, y + h / 2), 1.dp.toPx())
                }
                segment(buffered, colors.onSurface.copy(alpha = .25f))
                segment(shown, colors.primary)
                if (enabled) {
                    val radius = (if (draft == null) 5.dp else 8.dp).toPx().coerceAtMost(size.width / 2)
                    drawCircle(colors.primary, radius, Offset((shown * size.width).coerceIn(radius, size.width - radius), y))
                }
            }
            if (draft != null && !reduce) {
                val track = maxWidth
                val bubble = minOf(96.dp, track)
                Box(Modifier.width(bubble).offset {
                    val x = (track.toPx() * shown - bubble.toPx() / 2f).coerceIn(0f, (track - bubble).toPx())
                    IntOffset(x.roundToInt(), (-20).dp.roundToPx())
                }.background(colors.primary, CircleShape).padding(vertical = 3.dp), contentAlignment = Alignment.Center) {
                    Text(time, style = MonoStyle, color = colors.onPrimary, maxLines = 1)
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(time, style = MonoStyle, color = if (draft != null) colors.primary else colors.onSurfaceVariant)
            Text(total, style = MonoStyle, color = colors.onSurfaceVariant)
        }
    }
}
