package com.yg.aitthub.ui

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.WifiTethering
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.yg.aitthub.data.model.AppThemeStyle
import com.yg.aitthub.ui.screens.ApiEditScreen
import com.yg.aitthub.ui.screens.ApiListScreen
import com.yg.aitthub.ui.screens.BgmScreen
import com.yg.aitthub.ui.screens.DialogueScreen
import com.yg.aitthub.ui.screens.HomeScreen
import com.yg.aitthub.ui.screens.LlmSettingsScreen
import com.yg.aitthub.ui.screens.ParamsScreen
import com.yg.aitthub.ui.screens.PreviewScreen
import com.yg.aitthub.ui.screens.RolePoolScreen
import com.yg.aitthub.ui.screens.ServerScreen
import com.yg.aitthub.ui.screens.SettingsScreen
import com.yg.aitthub.ui.screens.SoundLibraryScreen
import com.yg.aitthub.ui.screens.VoiceScreen
import com.yg.aitthub.ui.theme.AiTtsHubTheme
import com.yg.aitthub.ui.theme.LocalReduceMotion
import com.yg.aitthub.ui.theme.LocalThemeStyle
import com.yg.aitthub.ui.theme.Motion
import com.yg.aitthub.ui.theme.SpecularTop
import com.yg.aitthub.ui.theme.StyleTokens

/**
 * 入口 Activity。
 * 通知权限只在 T+ 请求；拒绝不影响主流程。
 */
class MainActivity : ComponentActivity() {

    private val notifPermLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }

        setContent {
            val dark = androidx.compose.foundation.isSystemInDarkTheme()
            // 系统栏图标必须跟着主题走：
            // 深色画布上放深色图标 = 完全看不见，这是 ColorOS 上最容易被忽略的可用性坑。
            LaunchedEffect(dark) {
                androidx.core.view.WindowCompat
                    .getInsetsController(window, window.decorView)
                    .apply {
                        isAppearanceLightStatusBars = !dark
                        isAppearanceLightNavigationBars = !dark
                    }
            }
            AiTtsHubTheme(darkTheme = dark) {
                AppRoot()
            }
        }
    }
}

/**
 * Tab 页统一导航逻辑。
 *
 * 首页卡片与底栏必须用同一套逻辑，否则返回栈状态不一致。
 */
fun androidx.navigation.NavController.navigateTab(route: String) {
    navigate(route) {
        popUpTo(graph.startDestinationId) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

private data class Tab(val route: String, val label: String, val icon: ImageVector)

private val tabs = listOf(
    Tab("home", "首页", Icons.Filled.Home),
    Tab("api", "API", Icons.Filled.Cloud),
    Tab("voices", "音色", Icons.Filled.GraphicEq),
    Tab("server", "服务", Icons.Filled.WifiTethering),
    Tab("settings", "设置", Icons.Filled.Tune),
)

@Composable
fun AppRoot() {
    val nav = rememberNavController()
    val backStack by nav.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route
    val showBar = tabs.any { it.route == currentRoute }
    val reduce = LocalReduceMotion.current

    val snackbar = remember { SnackbarHostState() }
    val vm = rememberMainViewModel()
    MessageHost(vm, snackbar)

    // Android 16（ColorOS 17）默认开启预测性返回。
    // 用户从非 Tab 页做返回手势时，如果栈里只剩 home，会直接退出应用 ——
    // 在「参数」「试听」这类深层页面上，这是很突然的体验。
    // 这里接管：栈深 > 1 就回上一页，等于 1 才交给系统退出。
    androidx.activity.compose.BackHandler(enabled = !showBar) {
        if (!nav.popBackStack()) {
            nav.navigateTab("home")
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            // 底栏用 AnimatedVisibility 做进场：从下方滑入 + 淡入
            // 页面切换时不重建，所以不会每次都播
            AnimatedVisibility(
                visible = showBar,
                // 底栏是小表面，可有一点位移；进出同向、同幅度（it/8），路径对称。
                enter = if (reduce) {
                    fadeIn(tween(Motion.FADE - 20))
                } else {
                    fadeIn(tween(200, easing = Motion.EaseOut)) +
                            slideInVertically(tween(200, easing = Motion.EaseOut)) { it / 8 }
                },
                // 退出与进入走同一条路径（同幅度滑回下方），只比进入更短。
                exit = if (reduce) {
                    fadeOut(tween(Motion.FADE_OUT))
                } else {
                    fadeOut(tween(140, easing = Motion.EaseOut)) +
                            slideOutVertically(tween(140, easing = Motion.EaseOut)) { it / 8 }
                },
            ) {
                LiquidTabBar(
                    tabs = tabs,
                    currentRoute = currentRoute,
                    backStack = backStack,
                    onSelect = { nav.navigateTab(it) },
                )
            }
        },
    ) { padding ->
        NavHost(
            navController = nav,
            startDestination = "home",
            modifier = Modifier.padding(padding),
            // 进出同路、曲线镜像：页面级一律纯 fade，无位移（大表面平移最容易引起前庭反应）。
            // 进入 240ms / 退出 160ms，退比进更短，四个方向严格对称。
            enterTransition = {
                fadeIn(tween(Motion.PAGE_ENTER, easing = Motion.EaseOut))
            },
            exitTransition = {
                fadeOut(tween(Motion.PAGE_EXIT, easing = Motion.EaseOut))
            },
            popEnterTransition = {
                fadeIn(tween(Motion.PAGE_ENTER, easing = Motion.EaseOut))
            },
            popExitTransition = {
                fadeOut(tween(Motion.PAGE_EXIT, easing = Motion.EaseOut))
            },
        ) {
            composable("home") { HomeScreen(nav) }
            composable("api") { ApiListScreen(nav) }
            composable("api/edit?configId={configId}") { entry ->
                val cid = entry.arguments?.getString("configId")?.takeIf { it != "new" }
                ApiEditScreen(nav, cid)
            }
            composable("voices") { VoiceScreen(nav) }
            composable("params") { ParamsScreen(nav) }
            composable("preview") { PreviewScreen(nav) }
            composable("server") { ServerScreen(nav) }
            composable("settings") { SettingsScreen(nav) }
            composable("dialogue") { DialogueScreen(nav) }
            composable("llm") { LlmSettingsScreen(nav) }
            composable("bgm") { BgmScreen(nav) }
            composable("rolepools") { RolePoolScreen(nav) }
            composable("sounds") { SoundLibraryScreen(nav) }
            composable("products") { com.yg.aitthub.ui.screens.ProductsScreen(nav) }
            composable("product_player") { com.yg.aitthub.ui.screens.ProductPlayerScreen(nav) }
        }
    }
}

/**
 * 底栏入口 —— 按当前视觉风格分派，导航逻辑三套完全一致。
 *
 * - GLASS：浮动玻璃胶囊（原样保留）
 * - APPLE：浅色实底 + 发丝顶边 + 无选中色块的系统蓝 TabBar
 * - DARK：近黑实底 + 发丝顶边 + 薰衣草强调
 *
 * 颜色一律走 colorScheme（t1 已把三套色板注入），选中色块只用于 DARK。
 */
@Composable
private fun LiquidTabBar(
    tabs: List<Tab>,
    currentRoute: String?,
    backStack: androidx.navigation.NavBackStackEntry?,
    onSelect: (String) -> Unit,
) {
    when (LocalThemeStyle.current) {
        AppThemeStyle.GLASS -> GlassTabBar(tabs, currentRoute, backStack, onSelect)
        AppThemeStyle.APPLE, AppThemeStyle.DARK -> NativeTabBar(tabs, currentRoute, backStack, onSelect)
    }
}

/**
 * 浮动玻璃胶囊底栏（GLASS）。
 *
 * 材质：真玻璃 —— 半透明白底 + 镜面边 + 内侧高光，
 * 让页面内容从底下透过去，而不是一条不透明的黑条。
 *
 * 选中态：黑色胶囊从图标位置「长」出来，文字随宽度展开。
 * 这是 HIG 的「hint in the direction of the gesture」——
 * 中间态就指向了终态。
 */
@Composable
private fun GlassTabBar(
    tabs: List<Tab>,
    currentRoute: String?,
    backStack: androidx.navigation.NavBackStackEntry?,
    onSelect: (String) -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val reduce = LocalReduceMotion.current

    Box(
        Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 18.dp, vertical = 10.dp),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(9999.dp))
                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.82f))
                .border(
                    BorderStroke(1.dp, SpecularTop),
                    RoundedCornerShape(9999.dp),
                )
                .padding(horizontal = 5.dp, vertical = 5.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            tabs.forEach { tab ->
                val selected = currentRoute == tab.route ||
                    backStack?.destination?.hierarchy?.any { it.route == tab.route } == true
                TabButton(
                    tab = tab,
                    selected = selected,
                    reduceMotion = reduce,
                    onClick = {
                        // 触感只在真正切换时触发：重复点当前 tab 不该有反馈
                        if (!selected) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSelect(tab.route)
                        }
                    },
                )
            }
        }
    }
}

/**
 * 原生平底 TabBar（APPLE / DARK 共用骨架）。
 *
 * 底色取 colorScheme.surface：APPLE=纯白、DARK=近黑；
 * 顶边取 tokens.borderWidth 与 colorScheme.outline；
 * 选中色取 colorScheme.primary：APPLE=系统蓝、DARK=薰衣草。
 * 颜色与几何均来自 t1/t2，页面不复制色值。
 */
@Composable
private fun NativeTabBar(
    tabs: List<Tab>,
    currentRoute: String?,
    backStack: androidx.navigation.NavBackStackEntry?,
    onSelect: (String) -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val reduce = LocalReduceMotion.current
    val style = LocalThemeStyle.current
    val tokens = StyleTokens.of(style)

    Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface)) {
        // 发丝顶边：苹果与深色共用的分隔语言，不用阴影
        Spacer(
            Modifier
                .fillMaxWidth()
                .height(tokens.borderWidth)
                .background(MaterialTheme.colorScheme.outline),
        )
        Row(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 6.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            tabs.forEach { tab ->
                val selected = currentRoute == tab.route ||
                    backStack?.destination?.hierarchy?.any { it.route == tab.route } == true
                NativeTabButton(
                    tab = tab,
                    selected = selected,
                    reduceMotion = reduce,
                    style = style,
                    radius = tokens.chipRadius,
                    onClick = {
                        if (!selected) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSelect(tab.route)
                        }
                    },
                )
            }
        }
    }
}

/**
 * 单个 Tab（GLASS）。
 *
 * 选中时：黑色胶囊底 + 白色图标 + 展开的文字标签。
 * 胶囊用 scale + fade 出现，而不是宽度动画 —— 宽度动画会触发
 * 逐帧重新布局，在低端机上肉眼可见地卡。
 */
@Composable
private fun TabButton(
    tab: Tab,
    selected: Boolean,
    reduceMotion: Boolean,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }

    // 图标微缩放：选中 1.0，未选中 0.94；减弱动效时必须读 reduce，禁止缩放。
    val iconScale by animateFloatAsState(
        targetValue = if (reduceMotion || selected) 1f else 0.94f,
        animationSpec = Motion.press(),
        label = "tabIcon",
    )

    // 背景色过渡：从裸的硬切改为 tween(FEEDBACK)，与全局按压节奏统一。
    val barColor by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
        animationSpec = tween(Motion.FEEDBACK, easing = Motion.EaseOut),
        label = "tabBackground",
    )

    Row(
        Modifier
            .clip(RoundedCornerShape(9999.dp))
            .background(barColor)
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = if (selected) 15.dp else 13.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            tab.icon,
            contentDescription = tab.label,
            modifier = Modifier
                .size(20.dp)
                .graphicsLayer {
                    scaleX = iconScale
                    scaleY = iconScale
                },
            tint = if (selected) MaterialTheme.colorScheme.onPrimary
            else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        // 标签只对选中项渲染，用 AnimatedVisibility 控制进出
        AnimatedVisibility(
            visible = selected,
            enter = if (reduceMotion) {
                fadeIn(tween(Motion.FADE_OUT))
            } else {
                // 进 180ms（Motion.FADE），小元素锚定缩放保留。
                fadeIn(tween(Motion.FADE, easing = Motion.EaseOut)) +
                        scaleIn(tween(Motion.FADE, easing = Motion.EaseOut), initialScale = 0.9f)
            },
            exit = if (reduceMotion) {
                fadeOut(tween(Motion.FADE_OUT))
            } else {
                // 出 120ms（Motion.FADE_OUT），比进入更短。
                fadeOut(tween(Motion.FADE_OUT, easing = Motion.EaseOut)) +
                        scaleOut(tween(Motion.FADE_OUT, easing = Motion.EaseOut), targetScale = 0.9f)
            },
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Spacer(Modifier.width(6.dp))
                Text(
                    tab.label,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onPrimary,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                )
            }
        }
    }
}

/**
 * 单个 Tab（APPLE / DARK）：图标在上、标签在下的原生排布。
 *
 * APPLE 选中只改图标与文字颜色，不绘制 Material 风格色块；
 * DARK 用低透明薰衣草承载当前项。触控高度由 heightIn 保证 48dp。
 */
@Composable
private fun NativeTabButton(
    tab: Tab,
    selected: Boolean,
    reduceMotion: Boolean,
    style: AppThemeStyle,
    radius: Dp,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val bg by animateColorAsState(
        targetValue = if (selected && style == AppThemeStyle.DARK) {
            MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
        } else {
            Color.Transparent
        },
        animationSpec = tween(Motion.FEEDBACK, easing = Motion.EaseOut),
        label = "nativeTabBg",
    )
    val iconScale by animateFloatAsState(
        targetValue = if (reduceMotion || selected) 1f else 0.94f,
        animationSpec = Motion.press(),
        label = "nativeTabIcon",
    )
    val tint = if (selected) MaterialTheme.colorScheme.primary
    else MaterialTheme.colorScheme.onSurfaceVariant

    Column(
        Modifier
            .clip(RoundedCornerShape(radius))
            .background(bg)
            .heightIn(min = Motion.TOUCH_TARGET.dp)
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            tab.icon,
            contentDescription = tab.label,
            modifier = Modifier
                .size(22.dp)
                .graphicsLayer {
                    scaleX = iconScale
                    scaleY = iconScale
                },
            tint = tint,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            tab.label,
            style = MaterialTheme.typography.labelSmall,
            color = tint,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
        )
    }
}
