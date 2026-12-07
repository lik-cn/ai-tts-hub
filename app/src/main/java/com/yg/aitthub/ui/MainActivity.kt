package com.yg.aitthub.ui

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.WifiTethering
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.yg.aitthub.ui.screens.ApiEditScreen
import com.yg.aitthub.ui.screens.BgmScreen
import com.yg.aitthub.ui.screens.RolePoolScreen
import com.yg.aitthub.ui.screens.SoundLibraryScreen
import com.yg.aitthub.ui.screens.ApiListScreen
import com.yg.aitthub.ui.screens.HomeScreen
import com.yg.aitthub.ui.screens.ParamsScreen
import com.yg.aitthub.ui.screens.PreviewScreen
import com.yg.aitthub.ui.screens.ServerScreen
import com.yg.aitthub.ui.screens.DialogueScreen
import com.yg.aitthub.ui.screens.LlmSettingsScreen
import com.yg.aitthub.ui.screens.SettingsScreen
import com.yg.aitthub.ui.screens.VoiceScreen
import com.yg.aitthub.ui.theme.AiTtsHubTheme
import com.yg.aitthub.ui.theme.Motion

/**
 * 入口 Activity。
 * 通知权限只在 T+ 请求；拒绝不影响主流程（服务仍可运行，只是通知不可见）。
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
            AiTtsHubTheme {
                AppRoot()
            }
        }
    }
}


/**
 * Tab 页统一导航逻辑。
 *
 * 首页卡片与底栏必须用同一套逻辑，否则返回栈状态不一致：
 * 从首页卡片进入 api 页后，底栏的「首页」点不回去。
 *
 * popUpTo(startDestination) + launchSingleTop + restoreState：
 * - 保证栈里始终只有 home + 当前 tab
 * - 从任意 tab 点 home 都能回到首页
 * - 切 tab 时保留各自状态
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

    val snackbar = remember { SnackbarHostState() }
    val vm = rememberMainViewModel()
    MessageHost(vm, snackbar)

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            if (showBar) {
                // 悬浮玻璃胶囊底栏
                Box(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
            ) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(9999.dp))
                        .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.85f))
                        .border(
                            BorderStroke(1.dp, Color.White.copy(alpha = 0.55f)),
                            RoundedCornerShape(9999.dp),
                        )
                        .padding(horizontal = 6.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    tabs.forEach { tab ->
                        val selected =
                            backStack?.destination?.hierarchy?.any { it.route == tab.route } == true
                        TabButton(
                            tab = tab,
                            selected = selected,
                            onClick = { nav.navigateTab(tab.route) },
                        )
                    }
                }
                }
            }
        },
    ) { padding ->
        NavHost(
            navController = nav,
            startDestination = "home",
            modifier = Modifier.padding(padding),
            enterTransition = {
                androidx.compose.animation.fadeIn(tween(Motion.PAGE_ENTER)) +
                        androidx.compose.animation.slideInHorizontally(tween(Motion.PAGE_ENTER)) { it / 14 }
            },
            exitTransition = {
                androidx.compose.animation.fadeOut(tween(Motion.PAGE_EXIT))
            },
            popEnterTransition = {
                androidx.compose.animation.fadeIn(tween(Motion.PAGE_ENTER))
            },
            popExitTransition = {
                androidx.compose.animation.fadeOut(tween(Motion.PAGE_EXIT)) +
                        androidx.compose.animation.slideOutHorizontally(tween(Motion.PAGE_EXIT)) { it / 14 }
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
        }
    }
}

/** 底栏单个 Tab：选中时黑色胶囊底 + 白图标 */
@Composable
private fun TabButton(
    tab: Tab,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val bg = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent
    val fg = if (selected) MaterialTheme.colorScheme.onPrimary
    else MaterialTheme.colorScheme.onSurfaceVariant

    Row(
        Modifier
            .clip(RoundedCornerShape(9999.dp))
            .background(bg)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = if (selected) 16.dp else 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(tab.icon, tab.label, Modifier.size(20.dp), tint = fg)
        if (selected) {
            Spacer(Modifier.width(6.dp))
            Text(
                tab.label,
                style = MaterialTheme.typography.labelMedium,
                color = fg,
                fontWeight = FontWeight.Medium,
            )
        }
    }
}

/** 选中图标：轻微放大 + 上浮，给出「被点亮」的反馈。 */
@Composable
private fun TabIcon(icon: ImageVector, label: String, selected: Boolean) {
    val scale by animateFloatAsState(
        targetValue = if (selected) 1.12f else 1f,
        animationSpec = Motion.press(),
        label = "tabScale",
    )
    val lift by animateFloatAsState(
        targetValue = if (selected) -1.5f else 0f,
        animationSpec = Motion.press(),
        label = "tabLift",
    )
    Icon(
        icon,
        contentDescription = label,
        modifier = Modifier
            .size(22.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                // translationY 需要像素值，在 layer 内用密度换算
                translationY = lift * density
            },
    )
}
