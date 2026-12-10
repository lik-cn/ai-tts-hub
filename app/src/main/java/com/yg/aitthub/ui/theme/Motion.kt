package com.yg.aitthub.ui.theme

import android.provider.Settings
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

/**
 * 动效规范 —— Human Interface Guidelines。
 *
 * 核心信条（来自 Designing Fluid Interfaces）：
 * 界面要像物理世界一样响应 —— 立刻响应、连续运动、携带动量、
 * 边界处抵抗、并且随时能被抓住反向。
 *
 * 因此这里以「弹簧」而非「固定时长补间」为主：
 * 弹簧天然可中断、天然感知速度，补间做不到。
 *
 * HIG 用两个人类可读的参数描述弹簧：
 * - dampingRatio（阻尼比）：1.0 临界阻尼无回弹；< 1.0 会过冲
 * - 响应速度：由 stiffness 体现，越高越快到达目标
 *
 * 取值依据 Apple 公布的三组实测：
 * - 位移/重排：damping 1.0，response 0.4
 * - 旋转：damping 0.8，response 0.4
 * - 抽屉/面板：damping 0.8，response 0.3
 *
 * 回弹（damping < 1.0）只给「手势本身带动量」的场景，
 * 菜单淡入这类无惯性出现绝不能过冲。
 */
object Motion {

    // ---------- 弹簧：主语言 ----------

    /** 标准位移：临界阻尼，无过冲。绝大多数元素用它。 */
    fun <T> move(): FiniteAnimationSpec<T> = spring(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = 520f,
    )

    /** 更快的响应：按压反馈、状态切换这类需要「立刻」的场合。 */
    fun <T> press(): FiniteAnimationSpec<T> = spring(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = 1400f,
    )

    /** 手势/动量场景：轻微过冲，因为用户的手指带了速度。 */
    fun <T> momentum(): FiniteAnimationSpec<T> = spring(
        dampingRatio = 0.78f,
        stiffness = 420f,
    )

    /** 面板/抽屉：Apple 的 damping 0.8 / response 0.3。 */
    fun <T> sheet(): FiniteAnimationSpec<T> = spring(
        dampingRatio = 0.82f,
        stiffness = 380f,
    )

    /** 页面转场用的柔和弹簧，比标准稍慢，避免抢戏。 */
    fun <T> page(): FiniteAnimationSpec<T> = spring(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = 320f,
    )

    // ---------- 时长：只给必须用补间的地方 ----------

    /** 页面进出（导航图内部用，弹簧在 NavHost 上不稳） */
    const val PAGE_ENTER = 320
    const val PAGE_EXIT = 200

    /** 错峰：30–80ms 是「能看出先后、又不拖沓」的区间 */
    const val STAGGER_STEP = 45L

    /** 氛围色球漂移周期。放慢到 24s，接近呼吸而非闪烁。 */
    const val ORB_DRIFT = 24000

    /** 颜色过渡 */
    const val COLOR = 280

    /** 展开收起 */
    const val EXPAND = 300

    /** 交互反馈：按下即响应，必须在 200ms 内结束（HIG：延迟一旦出现，直接感就崩塌）。 */
    const val FEEDBACK = 100

    /** 淡入淡出：减弱动效时保留的最小反馈，用于替代位移/缩放。 */
    const val FADE = 180

    /** 退出反馈：离开比进入更快，不拖住用户的下一步操作。 */
    const val FADE_OUT = 120

    /**
     * 小面积状态指示器的循环周期：波形 1.8s、状态点 2s。
     * HIG 警告的 0.2Hz（≈5s）慢振荡针对全屏背景；局部指示器用呼吸节奏是可读的。
     * 全屏光场用远慢于此的 [ORB_DRIFT]。
     */
    const val WAVE_LOOP = 1800
    const val DOT_LOOP = 2000

    // ---------- 无障碍尺寸 / 材质令牌 ----------

    /** 触控目标：HIG 下限 44dp，Material 建议 48dp，这里取更宽松的 48dp。 */
    const val TOUCH_TARGET = 48

    /** 内容左右边距：与页面骨架 contentPadding 的 start/end 一致。 */
    const val SCREEN_GUTTER = 16

    /** 内容顶部留白 */
    const val SCREEN_TOP = 20

    /** 底栏浮层预留空间：让最后一项不被悬浮底栏遮住。 */
    const val SCREEN_BOTTOM = 108

    // ---------- 按压反馈幅度 ----------
    // 幅度要小到不晃眼、大到能感知；统一在一处，避免各组件各拍一个数。
    const val PRESS_PANEL = 0.985f
    const val PRESS_PILL = 0.968f
    const val PRESS_ROW_NUDGE = 2f

    // ---------- 曲线：需要补间时的曲线 ----------

    /**
     * 强 ease-out。内置 ease-out 太弱，这个才在 200ms 内读起来「快」。
     * 进入/退出永远用 ease-out —— ease-in 会把用户最关注的那一瞬拖慢。
     */
    val EaseOut = CubicBezierEasing(0.23f, 1f, 0.32f, 1f)

    /** 屏幕内位移/形变用 ease-in-out */
    val EaseInOut = CubicBezierEasing(0.77f, 0f, 0.175f, 1f)

    /** 抽屉曲线，iOS 手感 */
    val EaseDrawer = CubicBezierEasing(0.32f, 0.72f, 0f, 1f)

    fun <T> enter(): FiniteAnimationSpec<T> = tween(PAGE_ENTER, easing = EaseOut)

    fun <T> exit(): FiniteAnimationSpec<T> = tween(PAGE_EXIT, easing = FastOutSlowInEasing)

    fun <T> standard(): FiniteAnimationSpec<T> = tween(COLOR, easing = EaseOut)

    /** 兼容旧调用点 */
    val Editorial = EaseOut
}

/**
 * 「减弱动效」开关。
 *
 * 系统设置里把动画时长缩放设为 0 时，用户就是在要求减少动态效果。
 * 此时保留透明度/颜色变化（有助于理解状态），去掉位移与缩放
 * —— 不是关掉全部反馈。
 */
val LocalReduceMotion = compositionLocalOf { false }

@Composable
fun rememberReduceMotion(): Boolean {
    val ctx = LocalContext.current
    return remember(ctx) {
        val scale = runCatching {
            Settings.Global.getFloat(
                ctx.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f,
            )
        }.getOrDefault(1f)
        scale == 0f
    }
}

/** 减弱动效时把位移量归零，否则原样返回。 */
@Composable
fun motionOffset(offset: Float): Float = if (LocalReduceMotion.current) 0f else offset

/**
 * 减弱动效时把位移/缩放归零，只保留透明度这种有助于理解状态的变化。
 * 各组件统一走这里，避免每个调用点各写一遍 if (reduce)。
 */
@Composable
fun motionScale(scale: Float): Float = if (LocalReduceMotion.current) 1f else scale
