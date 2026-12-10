package com.yg.aitthub.ui.components

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalDensity
import com.yg.aitthub.ui.theme.DarkGlassStrong
import com.yg.aitthub.ui.theme.GlassFillStrong
import com.yg.aitthub.ui.theme.LocalReduceMotion
import com.yg.aitthub.ui.theme.MonoStyle
import com.yg.aitthub.ui.theme.Motion
import com.yg.aitthub.ui.theme.SpecularTop
import com.yg.aitthub.ui.theme.SpecularTopDark
import com.yg.aitthub.util.formatDuration

/**
 * 播放器进度条 —— 页面里唯一每帧被看见的控件。
 *
 * 规格来自 docs/PLAYER_DESIGN.md §1：
 * - 44dp 触控区 + 5dp 胶囊轨，三层颜色（未播放 / 缓冲 / 已播放）在同一 Canvas 分层绘制；
 * - thumb 默认隐藏，拖动时出现；拖动时轨道 5→7dp、拇指 12→16dp，用 Motion.press() 过渡；
 * - 拖动 1:1 跟手，松手（或点击）才提交 seek —— 绝不每帧 player.seekTo；
 * - 时间标签在 Canvas 外的 Row 里，两端与轨道严格对齐；
 * - 减弱动效时位移/缩放归零，轨道增粗与时间气泡的淡入淡出保留。
 *
 * [onScrub] 只负责更新调用方的显示草稿，[onScrubFinished] 才提交播放器 seek。
 */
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
    val dark = isSystemInDarkTheme()

    // 草稿由调用方持有（见 ProductPlayerScreen 的 progressDraft）：拖动期间
    // StateFlow 回推的真实进度不能把拇指拽回去。这里只保留 dragging 这个瞬时视觉状态。
    var dragging by remember { mutableStateOf(false) }
    val shown = progress.coerceIn(0f, 1f)

    val trackHeight by animateDpAsState(
        targetValue = if (dragging && !reduce) 7.dp else 5.dp,
        animationSpec = Motion.press(),
        label = "scrubTrackHeight",
    )
    val thumbRadius by animateDpAsState(
        targetValue = if (dragging && !reduce) 8.dp else 6.dp,
        animationSpec = Motion.press(),
        label = "scrubThumbRadius",
    )

    val primary = MaterialTheme.colorScheme.primary
    val onSurface = MaterialTheme.colorScheme.onSurface
    val variant = MaterialTheme.colorScheme.onSurfaceVariant
    val bubbleFill = if (dark) DarkGlassStrong else GlassFillStrong
    val bubbleEdge = if (dark) SpecularTopDark else SpecularTop

    Column(modifier) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
                .semantics(mergeDescendants = true) {
                    contentDescription = "播放进度 ${(shown * 100).toInt()}%"
                }
                // 单一手势处理器：拖动 1:1 跟手、松手提交；未拖动的按下-抬起视作点击跳转。
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        down.consume()
                        var moved = false
                        var committed = false
                        while (!committed) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull() ?: break
                            val w = size.width.toFloat()
                            if (w <= 0f) {
                                if (event.type == PointerEventType.Release) break else continue
                            }
                            val value = (change.position.x / w).coerceIn(0f, 1f)
                            when (event.type) {
                                PointerEventType.Move -> {
                                    if (!moved && (change.position - down.position).getDistance() > 3f) {
                                        moved = true
                                        dragging = true
                                    }
                                    if (moved) onScrub(value)
                                }
                                PointerEventType.Release -> {
                                    dragging = false
                                    onScrubFinished(value)
                                    committed = true
                                }
                                else -> {
                                    // 指针被取消（来电/系统手势）时 changes 的 pressed=false。
                                    // 清掉调用方草稿，否则 progressDraft 残留会让进度条卡在旧值。
                                    if (!change.pressed) {
                                        // 草稿由调用方持有，取消时把最后的显示值提交即可，
                                        // 调用方的 onScrubFinished 会顺手清掉它的草稿。
                                        dragging = false
                                        onScrubFinished(value)
                                        committed = true
                                    }
                                }
                            }
                            change.consume()
                        }
                    }
                },
        ) {
            val bubbleWidth = 64.dp
            val trackWidthPx = with(LocalDensity.current) { maxWidth.toPx() }
            val bubbleWidthPx = with(LocalDensity.current) { bubbleWidth.toPx() }
            val bubbleOffsetX = (shown * trackWidthPx - bubbleWidthPx / 2f)
                .coerceIn(0f, (trackWidthPx - bubbleWidthPx).coerceAtLeast(0f))
            val bubbleOffsetY = with(LocalDensity.current) { (-26).dp.toPx() }

            Canvas(Modifier.fillMaxSize()) {
                val w = size.width
                val cy = size.height / 2f
                val h = trackHeight.toPx()
                val half = h / 2f
                val playedW = w * shown
                val bufferedW = w * buffered.coerceIn(0f, 1f)

                // 1) 未播放轨道
                drawRoundRect(
                    color = onSurface.copy(alpha = 0.12f),
                    topLeft = Offset(0f, cy - half),
                    size = Size(w, h),
                    cornerRadius = CornerRadius(half, half),
                )
                // 2) 缓冲轨道：无缓冲数据时宽度为 0，自然省略
                if (bufferedW > 1f) {
                    val r = half.coerceAtMost(bufferedW / 2f)
                    drawRoundRect(
                        color = onSurface.copy(alpha = 0.22f),
                        topLeft = Offset(0f, cy - half),
                        size = Size(bufferedW, h),
                        cornerRadius = CornerRadius(r, r),
                    )
                }
                // 3) 已播放轨道：纯色，不要多色渐变（玻璃上渐变会显脏）
                if (playedW > 1f) {
                    val r = half.coerceAtMost(playedW / 2f)
                    drawRoundRect(
                        color = primary,
                        topLeft = Offset(0f, cy - half),
                        size = Size(playedW, h),
                        cornerRadius = CornerRadius(r, r),
                    )
                    // 4) 左端极短的上缘高光，模拟反光
                    drawRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(SpecularTop, Color.Transparent),
                            startY = cy - half,
                            endY = cy + half,
                        ),
                        topLeft = Offset(0f, cy - half),
                        size = Size(2.dp.toPx().coerceAtMost(playedW), h),
                    )
                }
                // 5) 拇指：静止时完全不画；拖动时白心 + 2dp 强调色描边 + 轻阴影
                if (dragging && !reduce) {
                    val r = thumbRadius.toPx()
                    val cx = playedW.coerceIn(r, w - r)
                    drawCircle(
                        color = Color.Black.copy(alpha = 0.10f),
                        radius = r + 2.dp.toPx(),
                        center = Offset(cx, cy + 1.dp.toPx()),
                    )
                    drawCircle(color = Color.White, radius = r, center = Offset(cx, cy))
                    drawCircle(
                        color = primary,
                        radius = r,
                        center = Offset(cx, cy),
                        style = Stroke(width = 2.dp.toPx()),
                    )
                }
            }

            // 6) 时间气泡：独立 Box + offset 定位，不参与布局、不触发重组。
            androidx.compose.animation.AnimatedVisibility(
                visible = dragging,
                enter = fadeIn(tween(Motion.FADE_OUT)),
                exit = fadeOut(tween(Motion.FADE_OUT)),
            ) {
                Box(
                    modifier = Modifier
                        .graphicsLayer {
                            translationX = bubbleOffsetX
                            translationY = bubbleOffsetY
                        }
                        .width(bubbleWidth)
                        .clip(RoundedCornerShape(999.dp))
                        .background(bubbleFill)
                        .border(1.dp, bubbleEdge, RoundedCornerShape(999.dp))
                        .padding(horizontal = 6.dp, vertical = 3.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        formatDuration((shown * durationMs).toLong()),
                        style = MonoStyle,
                        color = variant,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                    )
                }
            }
        }

        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(
                formatDuration(if (dragging) (shown * durationMs).toLong() else positionMs),
                style = MonoStyle,
                color = variant,
            )
            Text(formatDuration(durationMs), style = MonoStyle, color = variant)
        }
    }
}
