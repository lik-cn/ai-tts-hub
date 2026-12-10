package com.yg.aitthub.ui.screens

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForwardIos
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.WifiTethering
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.yg.aitthub.tts.ProviderRegistry
import com.yg.aitthub.ui.components.AppScreenContentPadding
import com.yg.aitthub.ui.components.BrandMark
import com.yg.aitthub.ui.components.GlassPanel
import com.yg.aitthub.ui.components.GlassRow
import com.yg.aitthub.ui.components.GlassSection
import com.yg.aitthub.ui.components.LiquidBackdrop
import com.yg.aitthub.ui.components.StaggerIn
import com.yg.aitthub.ui.components.StatusDot
import com.yg.aitthub.ui.navigateTab
import com.yg.aitthub.ui.rememberActiveContext
import com.yg.aitthub.ui.rememberMainViewModel
import com.yg.aitthub.ui.theme.DisplayStyle
import com.yg.aitthub.ui.theme.GlowBlue
import com.yg.aitthub.ui.theme.GlowCyan
import com.yg.aitthub.ui.theme.GlowViolet
import com.yg.aitthub.ui.theme.MonoStyle
import com.yg.aitthub.ui.theme.Success

/**
 * 首页。
 *
 * 布局参照图：顶部品牌标记 + 大标题，下面是浮起的玻璃面板，
 * 面板里分组放功能入口。背景是暖米色 + 柔光。
 *
 * 首页是导航起点、没有返回箭头，因此不用 [AppScreenScaffold]：
 * 内容 padding 直接取 t2 提供的标准令牌 [AppScreenContentPadding]，
 * 与二级页保持同一套 16/20/108 留白，又不会凭空多出一个返回按钮。
 */
@Composable
fun HomeScreen(nav: NavController) {
    val vm = rememberMainViewModel()
    val st by vm.state.collectAsStateWithLifecycle()

    val activeCtx = rememberActiveContext()
    val config = activeCtx.config
    val voice = activeCtx.voice
    val ready = activeCtx.ready

    Box(Modifier.fillMaxSize()) {
        // 背景光场：Liquid Glass 的玻璃需要背后有可折射的东西
        LiquidBackdrop()

        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = AppScreenContentPadding,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // ---- 顶栏 ----
            item(key = "brand") {
                StaggerIn(0) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        BrandMark("AI TTS Hub")
                        Spacer(Modifier.weight(1f))
                        StatusDot(
                            color = if (ready) MaterialTheme.colorScheme.secondary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            active = ready,
                        )
                    }
                }
            }

            // ---- 状态面板 ----
            item(key = "status") {
                StaggerIn(1) {
                    GlassPanel(padding = 22, corner = 28, strong = true) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            StatusDot(
                                color = if (ready) Success
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                active = ready,
                                size = 7.dp,
                            )
                            Spacer(Modifier.width(7.dp))
                            Text(
                                if (ready) "已就绪" else "待配置",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        Text(
                            if (ready) "朗读链路已打通" else "开始配置语音",
                            style = DisplayStyle,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            if (ready) "阅读软件可通过本地服务调用当前音色"
                            else "添加 API，获取音色，即可试听",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )

                        if (config != null) {
                            Spacer(Modifier.height(18.dp))
                            InfoPill("API", config.name)
                            ProviderRegistry.byId(config.providerId)?.let {
                                InfoPill("厂商", it.displayName)
                            }
                            InfoPill("模型", config.model, mono = true)
                        }
                        if (voice != null) {
                            InfoPill("音色", voice.name)
                        }
                    }
                }
            }

            // ---- 主要功能 ----
            item(key = "features") {
                StaggerIn(2) {
                    GlassPanel(padding = 20, corner = 24) {
                        GlassSection("功能")
                        Spacer(Modifier.height(4.dp))
                        GlassRow(
                            title = "API 管理",
                            subtitle = "${st.configs.size} 个配置",
                            leading = { IconBubble(Icons.Filled.Cloud, GlowViolet) },
                            trailing = { Chevron() },
                            onClick = { nav.navigateTab("api") },
                        )
                        GlassRow(
                            title = "模型与音色",
                            subtitle = "${st.voices.size} 个音色",
                            leading = { IconBubble(Icons.Filled.GraphicEq, GlowCyan) },
                            trailing = { Chevron() },
                            onClick = { nav.navigateTab("voices") },
                        )
                        GlassRow(
                            title = "语音参数",
                            subtitle = "情绪 · 语速 · 音调 · 音量",
                            leading = { IconBubble(Icons.Filled.Tune, GlowBlue) },
                            trailing = { Chevron() },
                            onClick = { nav.navigate("params") },
                        )
                        GlassRow(
                            title = "试听中心",
                            subtitle = "输入文本，真实调用 API",
                            leading = { IconBubble(Icons.Filled.PlayCircle, GlowViolet) },
                            trailing = { Chevron() },
                            onClick = { nav.navigate("preview") },
                        )
                    }
                }
            }

            // ---- 进阶 ----
            item(key = "advanced") {
                StaggerIn(3) {
                    GlassPanel(padding = 20, corner = 24) {
                        GlassSection("进阶")
                        Spacer(Modifier.height(4.dp))
                        GlassRow(
                            title = "对话播讲",
                            subtitle = "两个音色，把文字讲成对谈",
                            leading = { IconBubble(Icons.Filled.RecordVoiceOver, GlowCyan) },
                            trailing = { Chevron() },
                            onClick = { nav.navigate("dialogue") },
                        )
                        GlassRow(
                            title = "背景音乐",
                            subtitle = if (st.bgm.config.enabled) "已开启 · ${st.bgm.tracks.size} 首素材" else "朗读时垫乐 · ${st.bgm.tracks.size} 首素材",
                            leading = { IconBubble(Icons.Filled.LibraryMusic, GlowCyan) },
                            trailing = { Chevron() },
                            onClick = { nav.navigate("bgm") },
                        )
                        GlassRow(
                            title = "角色池",
                            subtitle = "${st.rolePools.size} 个分组",
                            leading = { IconBubble(Icons.Filled.Person, GlowViolet) },
                            trailing = { Chevron() },
                            onClick = { nav.navigate("rolepools") },
                        )
                        GlassRow(
                            title = "音效库",
                            subtitle = "${st.soundEffects.size} 个音效",
                            leading = { IconBubble(Icons.Filled.MusicNote, GlowCyan) },
                            trailing = { Chevron() },
                            onClick = { nav.navigate("sounds") },
                        )
                        GlassRow(
                            title = "成品库",
                            subtitle = "${st.products.size} 条成品 · 调速 · 定时播放",
                            leading = { IconBubble(Icons.Filled.LibraryMusic, GlowViolet) },
                            trailing = { Chevron() },
                            onClick = { nav.navigate("products") },
                        )
                        GlassRow(
                            title = "本地服务",
                            subtitle = "127.0.0.1:${st.server.port}",
                            leading = { IconBubble(Icons.Filled.WifiTethering, GlowBlue) },
                            trailing = { Chevron() },
                            onClick = { nav.navigateTab("server") },
                        )
                    }
                }
            }

            // ---- 引导 ----
            if (config == null || voice == null) {
                item(key = "onboarding") {
                    StaggerIn(4) {
                        GlassPanel(
                            onClick = { nav.navigateTab(if (config == null) "api" else "voices") },
                            padding = 20,
                            corner = 24,
                            strong = true,
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        if (config == null) "第一步：添加 API" else "第二步：获取音色",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    Spacer(Modifier.height(3.dp))
                                    Text(
                                        if (config == null) "支持 MiMo / Fish / CosyVoice / OpenAI"
                                        else "自动拉取或手动填写 Voice ID",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Chevron()
                            }
                        }
                    }
                }
            }
        }
    }
}

/** 图标气泡：柔和色底 + 深色图标 */
@Composable
private fun IconBubble(
    icon: ImageVector,
    tint: Color,
) {
    Box(
        Modifier
            .size(34.dp)
            .background(tint.copy(alpha = 0.22f), RoundedCornerShape(11.dp)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, null, Modifier.size(17.dp), tint = MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
private fun Chevron() {
    Icon(
        Icons.AutoMirrored.Filled.ArrowForwardIos,
        null,
        Modifier.size(11.dp),
        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
    )
}

/** 状态信息胶囊：浅底、小字 */
@Composable
private fun InfoPill(label: String, value: String, mono: Boolean = false) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(48.dp),
        )
        Text(
            value,
            style = if (mono) MonoStyle else MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.Medium,
        )
    }
}
