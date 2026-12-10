package com.yg.aitthub.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.yg.aitthub.ui.theme.LocalReduceMotion
import com.yg.aitthub.ui.theme.Motion
import kotlinx.coroutines.delay

/**
 * 错峰入场。
 *
 * 三条硬约束（HIG / 动效规范）：
 *
 * 1. 间隔 40ms，最多 8 档：尾部 8×40+240=560ms。单步 30–80ms 能看出先后，
 *    但档数 × 步长必须收敛，否则长列表末尾"排队等演完"。
 * 2. LazyColumn 的 item 滚出屏幕会销毁、滚回会重建。若每次都播，
 *    列表会反复闪烁 —— 所以列表项必须用 [StaggerInItem] + 门闸。
 * 3. 减弱动效时只保留淡入，位移归零。不是关掉反馈，是换成不引起
 *    前庭反应的那种。
 */

/** 入场门闸：记录已播放过动画的 key，保证列表项滚动回来不再重播。 */
class StaggerGate {
    private val played = mutableSetOf<String>()

    fun claim(key: String): Boolean {
        if (played.contains(key)) return false
        played.add(key)
        return true
    }
}

@Composable
fun rememberStaggerGate(): StaggerGate = remember { StaggerGate() }

/** 静态内容入场：index 决定延迟，上限 8 档避免长列表末尾等待过久。 */
@Composable
fun StaggerIn(
    index: Int,
    content: @Composable () -> Unit,
) {
    val reduce = LocalReduceMotion.current
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(index) {
        // 减弱动效时不做错峰等待，直接出现
        if (!reduce) delay(index.coerceAtMost(8) * Motion.STAGGER_STEP)
        visible = true
    }

    AnimatedVisibility(
        visible = visible,
        enter = if (reduce) {
            fadeIn(tween(Motion.FADE))
        } else {
            fadeIn(tween(Motion.PAGE_ENTER, easing = Motion.EaseOut)) +
                    slideInVertically(tween(Motion.PAGE_ENTER, easing = Motion.EaseOut)) { it / 12 }
        },
        exit = fadeOut(tween(Motion.FADE_OUT)),
    ) {
        content()
    }
}

/**
 * 列表项入场：同一 key 只播一次。
 *
 * 首次出现的项做淡入 + 上浮；滚动回来后直接显示，无动画。
 */
@Composable
fun StaggerInItem(
    index: Int,
    itemKey: String,
    gate: StaggerGate,
    content: @Composable () -> Unit,
) {
    val reduce = LocalReduceMotion.current
    val animate = remember(itemKey) { gate.claim(itemKey) }
    var visible by remember(itemKey) { mutableStateOf(!animate) }

    LaunchedEffect(itemKey) {
        if (animate) {
            if (!reduce) delay(index.coerceAtMost(8) * Motion.STAGGER_STEP)
            visible = true
        }
    }

    AnimatedVisibility(
        visible = visible,
        enter = if (reduce) {
            fadeIn(tween(Motion.FADE - 20))
        } else {
            fadeIn(tween(Motion.PAGE_ENTER, easing = Motion.EaseOut)) +
                    slideInVertically(tween(Motion.PAGE_ENTER, easing = Motion.EaseOut)) { it / 12 }
        },
        // 退出不播动画：列表项消失应该立刻发生，动画会让删除显得犹豫
        exit = fadeOut(tween(0)),
    ) {
        content()
    }
}
