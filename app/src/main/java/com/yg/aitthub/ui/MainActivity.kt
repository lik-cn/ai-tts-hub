package com.yg.aitthub.ui

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import androidx.navigation.compose.*
import com.yg.aitthub.App
import com.yg.aitthub.audio.ProductPlayer
import com.yg.aitthub.ui.components.BookCover
import com.yg.aitthub.ui.components.ExperienceSurface
import com.yg.aitthub.ui.components.experienceMaterial
import com.yg.aitthub.ui.screens.*
import com.yg.aitthub.ui.theme.*

class MainActivity : ComponentActivity() {
    private val notifications = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            AiTtsHubTheme {
                val light = MaterialTheme.colorScheme.background.luminance() > .45f
                SideEffect {
                    WindowCompat.getInsetsController(window, window.decorView).apply {
                        isAppearanceLightStatusBars = light
                        isAppearanceLightNavigationBars = light
                    }
                }
                val player = (application as App).productPlayer
                val playing by player.playing.collectAsStateWithLifecycle()
                LaunchedEffect(playing) {
                    if (playing && Build.VERSION.SDK_INT >= 33 && !getPreferences(MODE_PRIVATE).getBoolean("askedNotifications", false)) {
                        getPreferences(MODE_PRIVATE).edit().putBoolean("askedNotifications", true).apply()
                        notifications.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                }
                AppRoot()
            }
        }
    }
}

fun NavController.navigateTab(route: String) {
    if (currentDestination?.route == route) return
    navigate(route) {
        popUpTo(graph.startDestinationId) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

private data class StudioTab(val route: String, val label: String, val icon: ImageVector, val shortcuts: List<Pair<String, String>>)
private val tabs = listOf(
    StudioTab("home", "首页", Icons.Default.Home, listOf("音色试听" to "preview", "成品库" to "products")),
    StudioTab("dialogue", "制作", Icons.Default.Mic, listOf("角色池" to "rolepools", "演播参数" to "params")),
    StudioTab("materials", "素材", Icons.Default.LibraryMusic, listOf("音乐池" to "bgm", "音效池" to "sounds")),
    StudioTab("products", "成品", Icons.Default.Headphones, listOf("进入制作" to "dialogue")),
    StudioTab("settings", "设置", Icons.Default.Tune, listOf("语音接口" to "api", "音色管理" to "voices", "AI 编排" to "llm")),
)

@Composable
fun AppRoot() {
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route ?: "home"
    val index = tabs.indexOfFirst { it.route == route }
    val reduce = LocalReduceMotion.current
    val messages = remember { SnackbarHostState() }
    MessageHost(rememberMainViewModel(), messages)
    val player = (LocalContext.current.applicationContext as App).productPlayer
    val studio: StudioViewModel = androidx.lifecycle.viewmodel.compose.viewModel()
    Scaffold(
        snackbarHost = { SnackbarHost(messages) },
        contentWindowInsets = WindowInsets.safeDrawing,
        bottomBar = {
            if (index >= 0) {
                Surface(color = MaterialTheme.colorScheme.background) {
                    Column(Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))) {
                        MiniTransport(player) { nav.navigate("product_player") { launchSingleTop = true } }
                        ExperienceSurface(Modifier.padding(horizontal = 12.dp, vertical = 8.dp).fillMaxWidth()) {
                        StudioNavigation(index) { target ->
                            if (tabs.any { it.route == target }) nav.navigateTab(target)
                            else nav.navigate(target) { launchSingleTop = true }
                        }
                        }
                    }
                }
            }
        },
    ) { padding ->
        NavHost(
            navController = nav, startDestination = "home",
            modifier = Modifier.padding(padding).consumeWindowInsets(padding),
            enterTransition = {
                when {
                    reduce -> EnterTransition.None
                    targetState.destination.route == "product_player" -> slideInVertically(tween(Motion.PAGE_ENTER, easing = Motion.EaseOut)) { it / 3 } + fadeIn(tween(Motion.FADE))
                    else -> fadeIn(tween(Motion.FADE, easing = Motion.EaseOut))
                }
            },
            exitTransition = { if (reduce) ExitTransition.None else fadeOut(tween(Motion.FADE_OUT)) },
            popEnterTransition = { if (reduce) EnterTransition.None else fadeIn(tween(Motion.FADE)) },
            popExitTransition = {
                when {
                    reduce -> ExitTransition.None
                    initialState.destination.route == "product_player" -> slideOutVertically(tween(Motion.PAGE_EXIT)) { it / 3 } + fadeOut(tween(Motion.FADE_OUT))
                    else -> fadeOut(tween(Motion.FADE_OUT))
                }
            },
        ) {
            composable("home") { HomeScreen(nav, studio) }
            composable("dialogue") { DialogueScreen(nav, studio) }
            composable("materials") { MaterialsScreen(nav) }
            composable("products") { ProductsScreen(nav) }
            composable("settings") { SettingsScreen(nav) }
            composable("api") { ApiListScreen(nav) }
            composable("api/edit?configId={configId}") { e -> ApiEditScreen(nav, e.arguments?.getString("configId")?.takeIf { it != "new" }) }
            composable("voices") { VoiceScreen(nav) }
            composable("params") { ParamsScreen(nav) }
            composable("preview") { PreviewScreen(nav) }
            composable("llm") { LlmSettingsScreen(nav) }
            composable("bgm") { BgmScreen(nav) }
            composable("rolepools") { RolePoolScreen(nav) }
            composable("sounds") { SoundLibraryScreen(nav) }
            composable("product_player") { ProductPlayerScreen(nav) }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun StudioNavigation(index: Int, open: (String) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val reduce = LocalReduceMotion.current
    var menu by remember { mutableIntStateOf(-1) }
    BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp)) {
        val step = maxWidth / tabs.size
        val indicator by animateDpAsState(step * index, if (reduce) snap() else Motion.move(), label = "tab position")
        Box(Modifier.offset(x = indicator).width(step).padding(horizontal = 3.dp).height(56.dp)
            .background(colors.primary.copy(alpha = .12f), RoundedCornerShape(StyleTokens.current().buttonRadius)))
        Row(Modifier.fillMaxWidth().selectableGroup()) {
            tabs.forEachIndexed { i, tab ->
                val active = i == index
                val tint by animateColorAsState(if (active) colors.primary else colors.onSurfaceVariant,
                    if (reduce) snap() else Motion.standard(), label = "tab color")
                Box(Modifier.weight(1f)) {
                    Column(Modifier.fillMaxWidth().heightIn(min = 56.dp).semantics { selected = active }
                        .combinedClickable(role = Role.Tab, onLongClickLabel = "快捷操作", onLongClick = { menu = i }, onClick = { open(tab.route) }),
                        verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(tab.icon, null, Modifier.size(22.dp), tint = tint)
                        Text(tab.label, color = tint, style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Normal, maxLines = 1)
                    }
                    DropdownMenu(expanded = menu == i, onDismissRequest = { menu = -1 }) {
                        tab.shortcuts.forEach { (label, path) ->
                            DropdownMenuItem(text = { Text(label) }, onClick = { menu = -1; open(path) })
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MiniTransport(player: ProductPlayer, open: () -> Unit) {
    val item by player.current.collectAsStateWithLifecycle()
    val track = item ?: return
    val playing by player.playing.collectAsStateWithLifecycle()
    val preparing by player.preparing.collectAsStateWithLifecycle()
    val progress = player.progress.collectAsStateWithLifecycle()
    val colors = MaterialTheme.colorScheme
    ExperienceSurface(Modifier.padding(horizontal = 12.dp, vertical = 4.dp).fillMaxWidth()) {
        Column {
            Row(Modifier.padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.weight(1f).heightIn(min = 48.dp).clickable(onClickLabel = "打开播放器", onClick = open),
                    verticalAlignment = Alignment.CenterVertically) {
                    BookCover(track.title, Modifier.size(42.dp))
                    Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                        Text(track.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
                        Text(if (preparing) "准备播放…" else track.voiceName.ifBlank { "有声书" }, maxLines = 1,
                            overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
                    }
                }
                IconButton(onClick = { player.toggle() }, enabled = !preparing) {
                    Icon(if (playing) Icons.Default.Pause else Icons.Default.PlayArrow, if (playing) "暂停" else "播放")
                }
                IconButton(onClick = { player.next() }) { Icon(Icons.Default.SkipNext, "下一首") }
            }
            LinearProgressIndicator(progress = { progress.value.coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth().height(3.dp),
                color = colors.onPrimaryContainer, trackColor = colors.onPrimaryContainer.copy(alpha = .1f))
        }
    }
}
