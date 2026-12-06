package com.yg.aitthub.ui.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween

/**
 * 动效规格。
 *
 * 设计取向依据 ElevenLabs 规范：编辑杂志式的克制。
 * 不用弹跳、不用夸张缩放，只用缓慢的淡入与位移，
 * 让「安静」本身成为动效语言。唯一保留弹性的是按压反馈，
 * 因为移动端需要物理手感。
 */
object Motion {

    /** 页面转场：比常规更慢，营造翻页感 */
    const val PAGE_ENTER = 340
    const val PAGE_EXIT = 220

    /** 列表错峰：间隔较大，接近逐条落版的节奏 */
    const val STAGGER_STEP = 60L

    /** 氛围色球漂移周期 */
    const val ORB_DRIFT = 14000

    /** 颜色过渡 */
    const val COLOR = 400

    /** 展开收起 */
    const val EXPAND = 320

    /** 主缓动：慢起慢收，接近印刷品的从容 */
    val Editorial = CubicBezierEasing(0.25f, 0.1f, 0.25f, 1f)

    fun <T> enter(): androidx.compose.animation.core.TweenSpec<T> =
        tween(PAGE_ENTER, easing = Editorial)

    fun <T> exit(): androidx.compose.animation.core.TweenSpec<T> =
        tween(PAGE_EXIT, easing = FastOutSlowInEasing)

    /** 按压：轻微回弹即可，不做夸张弹跳 */
    fun <T> press(): androidx.compose.animation.core.SpringSpec<T> = spring(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = Spring.StiffnessMedium,
    )

    fun <T> standard(): androidx.compose.animation.core.TweenSpec<T> =
        tween(COLOR, easing = Editorial)
}
