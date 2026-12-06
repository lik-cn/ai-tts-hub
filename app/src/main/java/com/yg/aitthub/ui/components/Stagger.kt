package com.yg.aitthub.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.yg.aitthub.ui.theme.Motion
import kotlinx.coroutines.delay

/**
 * 错峰入场。
 *
 * 关键约束：LazyColumn 的 item 滚出屏幕会被销毁、滚回会重建。
 * 若每次都播放入场动画，列表会反复闪烁。因此提供两套用法：
 *
 * - [StaggerIn] 静态内容用（Column / LazyColumn 的固定 item{}），每次组合都播。
 * - [StaggerInItem] 列表用，配合 [rememberStaggerGate]，同一 key 只播一次。
 */

/**
 * 入场门闸：记录已经播放过动画的 key，保证列表项滚动回来不再重播。
 * 在 Screen 级别 remember 一次，传给所有列表项。
 */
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

/** 静态内容入场：index 决定延迟，上限 12 档避免长列表末尾等待过久。 */
@Composable
fun StaggerIn(
    index: Int,
    content: @Composable () -> Unit,
) {
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(index) {
        delay(index.coerceAtMost(12) * Motion.STAGGER_STEP)
        visible = true
    }
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(Motion.PAGE_ENTER)) +
                slideInVertically(tween(Motion.PAGE_ENTER)) { it / 5 },
        exit = fadeOut(tween(120)) + slideOutVertically(tween(120)) { it / 8 },
    ) {
        content()
    }
}

/**
 * 列表项入场：同一 key 只播一次。
 *
 * 首次出现的项做淡入 + 上浮；滚动回来后直接显示，无动画。
 * 这比 [StaggerIn] 更适合 LazyColumn 的 items()。
 */
@Composable
fun StaggerInItem(
    index: Int,
    itemKey: String,
    gate: StaggerGate,
    content: @Composable () -> Unit,
) {
    // claim 只在首次组合该 key 时返回 true
    val animate = remember(itemKey) { gate.claim(itemKey) }
    var visible by remember(itemKey) { mutableStateOf(!animate) }

    LaunchedEffect(itemKey) {
        if (animate) {
            delay(index.coerceAtMost(12) * Motion.STAGGER_STEP)
            visible = true
        }
    }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(Motion.PAGE_ENTER)) +
                slideInVertically(tween(Motion.PAGE_ENTER)) { it / 6 },
        exit = fadeOut(tween(0)),
    ) {
        content()
    }
}
