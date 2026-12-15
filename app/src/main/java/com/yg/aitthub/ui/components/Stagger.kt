package com.yg.aitthub.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import com.yg.aitthub.ui.theme.LocalReduceMotion
import com.yg.aitthub.ui.theme.Motion

class StaggerGate {
    private val played = mutableSetOf<String>()
    fun claim(key: String): Boolean = played.add(key)
}

@Composable
fun rememberStaggerGate(): StaggerGate = remember { StaggerGate() }

/** 标题和普通内容随页面一起出现，首帧即占据实际高度。 */
@Suppress("UNUSED_PARAMETER")
@Composable
fun StaggerIn(
    index: Int,
    content: @Composable () -> Unit,
) {
    Box { content() }
}

/** 仅首屏前三项做一次短淡入，滚动、重新进入和减少动态时直接显示。 */
@Composable
fun StaggerInItem(
    index: Int,
    itemKey: String,
    gate: StaggerGate,
    content: @Composable () -> Unit,
) {
    val reduce = LocalReduceMotion.current
    val animate = remember(gate, itemKey) { index in 0..2 && gate.claim(itemKey) && !reduce }
    val fade = if (animate && !reduce) {
        val opacity = remember(gate, itemKey) { Animatable(0.6f) }
        LaunchedEffect(opacity) {
            opacity.animateTo(
                1f,
                animationSpec = tween(
                    durationMillis = Motion.FADE,
                    delayMillis = index.coerceIn(0, 2) * Motion.STAGGER_STEP.toInt(),
                    easing = Motion.EaseOut,
                ),
            )
        }
        Modifier.graphicsLayer { alpha = opacity.value }
    } else Modifier
    Box(fade) { content() }
}
