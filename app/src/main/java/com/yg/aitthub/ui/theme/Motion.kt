package com.yg.aitthub.ui.theme

import android.content.Context
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

/**
 * 动效规范 —— Human Interface Guidelines + Liquid Glass。
 *
 * 核心信条：界面立刻响应、连续运动、可中断；弹簧天然可中断、天然感知速度。
 * 但工具型 App 的默认值是**临界阻尼、无回弹、短时长** —— 回弹只属于带速度的手势。
 *
 * 本文件数值以 docs/MOTION_REDESIGN.md §2.1「令牌总表」为准：
 * - press() 用 ζ=1.0 / k=1600（≈145ms 稳定时间，HIG「按下即响应」）；
 * - move()/momentum()/sheet()/page() 是死令牌：注释已改为「预留、无调用点、不要默认启用」，
 *   保留函数仅为兼容潜在外部调用，不代表本 App 实际使用；
 * - 所有时长/曲线令牌集中于此，组件不许自造数字。
 */
object Motion {

    // ---------- 弹簧：主语言 ----------

    /**
     * 标准位移（预留）。
     *
     * 无调用点。k=420 的临界阻尼稳定时间 ≈0.28s，接近 HIG response 0.4 的方向但不宣称等价。
     * 当前 UI 一律用短 tween 或 press()，不要默认启用本令牌。
     */
    fun <T> move(): FiniteAnimationSpec<T> = spring(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = 420f,
    )

    /** 按压反馈：临界阻尼、无过冲，主要位移 <100ms 完成。 */
    fun <T> press(): FiniteAnimationSpec<T> = spring(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = 1600f,
    )

    /**
     * 手势/动量（预留）。
     *
     * 轻微过冲 ζ=0.78，仅给"手指自带速度"的拖拽/抛掷场景。
     * 当前无拖拽交互，无调用点；不要默认启用。
     */
    fun <T> momentum(): FiniteAnimationSpec<T> = spring(
        dampingRatio = 0.78f,
        stiffness = 420f,
    )

    /**
     * 面板/抽屉（预留）。
     *
     * 抽屉物理的 ζ≈0.82 / k≈380（≈0.3s）；当前无调用点，
     * 面板展开使用 EaseDrawer 补间，不要默认启用本令牌。
     */
    fun <T> sheet(): FiniteAnimationSpec<T> = spring(
        dampingRatio = 0.82f,
        stiffness = 380f,
    )

    /** 页面转场弹簧（预留，无调用点）：NavHost 用纯淡入淡出。 */
    fun <T> page(): FiniteAnimationSpec<T> = spring(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = 320f,
    )

    // ---------- 时长：只给必须用补间的地方 ----------

    /** 页面进入：纯淡入，无位移（大表面平移最容易引起前庭反应）。 */
    const val PAGE_ENTER = 240
    /** 页面退出：比进入更短，进出都无位移 ⇒ 严格对称。 */
    const val PAGE_EXIT = 160

    /** 错峰：40ms × 最多 8 档 = 尾部 560ms，工具型 App 可接受。 */
    const val STAGGER_STEP = 40L

    /** 光场漂移周期：28s，配合 4 档离散步进降低全屏 paint。 */
    const val ORB_DRIFT = 28000

    /** 颜色过渡（ServerScreen 唯一调用点）：从 280 收敛到 200。 */
    const val COLOR = 200

    /** 展开收起：240ms。 */
    const val EXPAND = 240

    /** 交互反馈：按下即响应，必须在 200ms 内结束（HIG）。 */
    const val FEEDBACK = 100

    /** 淡入淡出：减弱动效时保留的最小反馈。 */
    const val FADE = 180

    /** 退出反馈：离开比进入更快，不拖住下一步操作。 */
    const val FADE_OUT = 120

    /**
     * 小面积状态指示器的循环周期：波形 1.6s、状态点 2.4s。
     * 这是状态指示，不是装饰；全屏光场用远慢于此的 [ORB_DRIFT]。
     */
    const val WAVE_LOOP = 1600
    const val DOT_LOOP = 2400

    // ---------- 无障碍尺寸 / 材质令牌 ----------

    /** 触控目标：HIG 下限 44dp，Material 建议 48dp，这里取 48dp。 */
    const val TOUCH_TARGET = 48

    /** 内容左右边距：与页面骨架 contentPadding 的 start/end 一致。 */
    const val SCREEN_GUTTER = 16

    /** 内容顶部留白 */
    const val SCREEN_TOP = 20

    /** 底栏浮层预留空间：让最后一项不被悬浮底栏遮住。 */
    const val SCREEN_BOTTOM = 108

    // ---------- 按压反馈幅度 ----------
    // 幅度要小到不晃眼、大到能感知；统一在一处，避免各组件各拍一个数。
    const val PRESS_PANEL = 0.98f
    const val PRESS_PILL = 0.96f
    const val PRESS_ROW_NUDGE = 1.5f

    // ---------- 曲线：需要补间时的曲线 ----------

    /**
     * 强 ease-out。内置 ease-out 太弱，这个才在 200ms 内读起来「快」。
     * 进入/退出永远用 ease-out —— ease-in 会把用户最关注的那一瞬拖慢。
     */
    val EaseOut = CubicBezierEasing(0.23f, 1f, 0.32f, 1f)

    /** 屏幕内位移/形变用 ease-in-out（预留：当前无调用点）。 */
    val EaseInOut = CubicBezierEasing(0.77f, 0f, 0.175f, 1f)

    /** 抽屉曲线，iOS 手感；用于面板展开收起。 */
    val EaseDrawer = CubicBezierEasing(0.32f, 0.72f, 0f, 1f)

    fun <T> enter(): FiniteAnimationSpec<T> = tween(PAGE_ENTER, easing = EaseOut)

    fun <T> exit(): FiniteAnimationSpec<T> = tween(PAGE_EXIT, easing = EaseOut)

    fun <T> standard(): FiniteAnimationSpec<T> = tween(COLOR, easing = EaseOut)

    /** 兼容旧调用点 */
    val Editorial = EaseOut
}

/**
 * 「减弱动效」开关。
 *
 * 系统设置里把动画时长缩放设为接近 0（≤0.01）时，用户就是在要求减少动态效果。
 * 此时保留透明度/颜色变化（有助于理解状态），去掉位移与缩放 —— 不是关掉全部反馈。
 * 用 ContentObserver 监听 ANIMATOR_DURATION_SCALE，运行中改设置即时生效。
 */
val LocalReduceMotion = compositionLocalOf { false }

private fun readReduceMotion(context: Context): Boolean = runCatching {
    Settings.Global.getFloat(
        context.contentResolver,
        Settings.Global.ANIMATOR_DURATION_SCALE,
        1f,
    ) <= 0.01f
}.getOrDefault(false)

@Composable
fun rememberReduceMotion(): Boolean {
    val ctx = LocalContext.current
    val state = remember(ctx) { mutableStateOf(readReduceMotion(ctx)) }
    DisposableEffect(ctx) {
        val handler = Handler(Looper.getMainLooper())
        val observer = object : ContentObserver(handler) {
            override fun onChange(selfChange: Boolean) {
                state.value = readReduceMotion(ctx)
            }
        }
        runCatching {
            ctx.contentResolver.registerContentObserver(
                Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE),
                false,
                observer,
            )
        }
        onDispose { runCatching { ctx.contentResolver.unregisterContentObserver(observer) } }
    }
    return state.value
}

/** 减弱动效时把位移量归零，否则原样返回。集中式 reduce 抽象。 */
@Composable
fun motionOffset(offset: Float): Float = if (LocalReduceMotion.current) 0f else offset

/**
 * 减弱动效时把位移/缩放归零，只保留透明度这种有助于理解状态的变化。
 * 各组件统一走这里，避免每个调用点各写一遍 if (reduce)。
 */
@Composable
fun motionScale(scale: Float): Float = if (LocalReduceMotion.current) 1f else scale
