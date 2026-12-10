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
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.WifiTethering
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.yg.aitthub.data.model.AppThemeStyle
import com.yg.aitthub.tts.ProviderRegistry
import com.yg.aitthub.ui.components.AppScreenContentPadding
import com.yg.aitthub.ui.components.BlackPill
import com.yg.aitthub.ui.components.BrandMark
import com.yg.aitthub.ui.components.GhostPill
import com.yg.aitthub.ui.components.GlassPanel
import com.yg.aitthub.ui.components.GlassRow
import com.yg.aitthub.ui.components.GlassSection
import com.yg.aitthub.ui.components.LiquidBackdrop
import com.yg.aitthub.ui.components.StaggerIn
import com.yg.aitthub.ui.components.StaggerInItem
import com.yg.aitthub.ui.components.StatusDot
import com.yg.aitthub.ui.components.rememberStaggerGate
import com.yg.aitthub.ui.navigateTab
import com.yg.aitthub.ui.rememberActiveContext
import com.yg.aitthub.ui.rememberMainViewModel
import com.yg.aitthub.ui.theme.LocalThemeStyle
import com.yg.aitthub.ui.theme.MonoStyle
import com.yg.aitthub.ui.theme.Success

/**
 * 首页。
 *
 * 信息按任务优先级组织，而不是按旧版平铺入口：
 * 1. 当前任务：开始朗读 / 成品库；
 * 2. 高频操作：API、音色、参数、试听；
 * 3. 进阶能力：对话、音乐、角色、音效、服务、设置；
 * 4. 当前 API + 音色 + 服务状态。
 *
 * 所有表面和按钮复用组件层新控件；颜色由 colorScheme 注入，
 * APPLE 与 GLASS 用 primary，DARK 用更收敛的次级图标色。
 */
@Composable
fun HomeScreen(nav: NavController) {
    val vm = rememberMainViewModel()
    val st by vm.state.collectAsStateWithLifecycle()
    val activeCtx = rememberActiveContext()
    val config = activeCtx.config
    val voice = activeCtx.voice
    val ready = activeCtx.ready
    val staggerGate = rememberStaggerGate()

    val apiLabel = config?.name ?: "未选择 API"
    val voiceLabel = voice?.name ?: "未选择音色"
    val providerLabel = config?.let { ProviderRegistry.byId(it.providerId)?.displayName }
    val serviceMode = if (st.server.autoStartOnBoot) "开机自启" else "手动启动"
    val serviceAddress = "127.0.0.1:${st.server.port}"
    val serviceStatus = "$serviceMode · $serviceAddress"
    val status = HomeStatus(apiLabel, voiceLabel, serviceStatus, ready)

    Box(Modifier.fillMaxSize()) {
        LiquidBackdrop()

        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = AppScreenContentPadding,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item(key = "brand") {
                StaggerIn(0) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        BrandMark("AI TTS Hub")
                        Spacer(Modifier.weight(1f))
                        StatusDot(
                            color = if (ready) Success else MaterialTheme.colorScheme.onSurfaceVariant,
                            active = ready,
                        )
                    }
                }
            }

            item(key = "primary") {
                StaggerIn(1) {
                    PrimaryActions(
                        ready = ready,
                        productCount = st.products.size,
                        onRead = { nav.navigate("preview") },
                        onProducts = { nav.navigate("products") },
                        onSetup = {
                            nav.navigateTab(if (config == null) "api" else "voices")
                        },
                    )
                }
            }

            item(key = "common") {
                StaggerIn(2) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        GlassSection("常用", trailing = { SectionMeta("4 个入口") })
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            FeatureTile(
                                title = "API",
                                subtitle = "${st.configs.size} 个配置",
                                icon = Icons.Filled.Cloud,
                                onClick = { nav.navigateTab("api") },
                                modifier = Modifier.weight(1f),
                            )
                            FeatureTile(
                                title = "音色",
                                subtitle = "${st.voices.size} 个音色",
                                icon = Icons.Filled.GraphicEq,
                                onClick = { nav.navigateTab("voices") },
                                modifier = Modifier.weight(1f),
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            FeatureTile(
                                title = "参数",
                                subtitle = "情绪 · 语速 · 音调",
                                icon = Icons.Filled.Tune,
                                onClick = { nav.navigate("params") },
                                modifier = Modifier.weight(1f),
                            )
                            FeatureTile(
                                title = "试听",
                                subtitle = "真实调用 API",
                                icon = Icons.Filled.PlayCircle,
                                onClick = { nav.navigate("preview") },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }

            item(key = "advanced") {
                StaggerIn(3) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        GlassSection("进阶", trailing = { SectionMeta("按工作流") })
                        GlassPanel(padding = 8, corner = 24) {
                            AdvancedRow(
                                title = "对话播讲",
                                subtitle = "两个音色，把文字讲成对谈",
                                icon = Icons.Filled.RecordVoiceOver,
                                onClick = { nav.navigate("dialogue") },
                            )
                            AdvancedRow(
                                title = "背景音乐",
                                subtitle = if (st.bgm.config.enabled) {
                                    "已开启 · ${st.bgm.tracks.size} 首素材"
                                } else {
                                    "朗读时垫乐 · ${st.bgm.tracks.size} 首素材"
                                },
                                icon = Icons.Filled.LibraryMusic,
                                onClick = { nav.navigate("bgm") },
                            )
                            AdvancedRow(
                                title = "角色池",
                                subtitle = "${st.rolePools.size} 个分组",
                                icon = Icons.Filled.Person,
                                onClick = { nav.navigate("rolepools") },
                            )
                            AdvancedRow(
                                title = "音效库",
                                subtitle = "${st.soundEffects.size} 个音效",
                                icon = Icons.Filled.MusicNote,
                                onClick = { nav.navigate("sounds") },
                            )
                            AdvancedRow(
                                title = "服务",
                                subtitle = serviceStatus,
                                icon = Icons.Filled.WifiTethering,
                                onClick = { nav.navigateTab("server") },
                            )
                            AdvancedRow(
                                title = "设置",
                                subtitle = "视觉风格 · 数据 · 关于",
                                icon = Icons.Filled.Settings,
                                onClick = { nav.navigateTab("settings") },
                            )
                        }
                    }
                }
            }

            item(key = "status_bar") {
                StaggerInItem(4, "home_status_bar", staggerGate) {
                    BottomStatusBar(
                        status = status,
                        provider = providerLabel,
                        model = config?.model,
                        onClick = { nav.navigateTab(if (config == null) "api" else "voices") },
                    )
                }
            }
        }
    }
}

private data class HomeStatus(
    val api: String,
    val voice: String,
    val service: String,
    val ready: Boolean,
)

@Composable
private fun PrimaryActions(
    ready: Boolean,
    productCount: Int,
    onRead: () -> Unit,
    onProducts: () -> Unit,
    onSetup: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            if (ready) "让文字开口" else "先接通你的声音",
            style = MaterialTheme.typography.displayMedium,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Text(
            if (ready) {
                "当前音色已就绪，直接进入试听开始朗读。"
            } else {
                "添加 API 并选择音色，两步建立朗读链路。"
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        GlassPanel(padding = 18, corner = 28, strong = true) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier
                        .size(48.dp)
                        .background(
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                            RoundedCornerShape(16.dp),
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Filled.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(26.dp),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        if (ready) "朗读链路已就绪" else "朗读链路待配置",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        if (ready) "试听 · 合成 · 保存成品" else "API → 音色 → 试听",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                StatusDot(
                    color = if (ready) Success else MaterialTheme.colorScheme.onSurfaceVariant,
                    active = ready,
                    size = 6.dp,
                )
            }
            Spacer(Modifier.height(16.dp))
            BlackPill(
                text = if (ready) "开始朗读" else "去配置",
                onClick = if (ready) onRead else onSetup,
                height = 52,
            )
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                GhostPill(
                    text = "成品库 · $productCount",
                    onClick = onProducts,
                    modifier = Modifier.weight(1f),
                )
                GhostPill(
                    text = if (ready) "换音色" else "选择音色",
                    onClick = onSetup,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

/** 2×2 常用网格的单张卡片，整卡可点且保持组件层按压物理。 */
@Composable
private fun FeatureTile(
    title: String,
    subtitle: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    GlassPanel(modifier = modifier, onClick = onClick, padding = 16, corner = 22) {
        Box(
            Modifier
                .size(40.dp)
                .background(
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                    RoundedCornerShape(13.dp),
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                icon,
                contentDescription = null,
                modifier = Modifier.size(21.dp),
                tint = MaterialTheme.colorScheme.primary,
            )
        }
        Spacer(Modifier.height(12.dp))
        Text(
            title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.height(3.dp))
        Text(
            subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun AdvancedRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
    onClick: () -> Unit,
) {
    val style = LocalThemeStyle.current
    // APPLE 保持单色；DARK 的图标更收敛，避免六种彩色气泡抢层级。
    val tint = if (style == AppThemeStyle.DARK) {
        MaterialTheme.colorScheme.onSurfaceVariant
    } else {
        MaterialTheme.colorScheme.primary
    }
    GlassRow(
        title = title,
        subtitle = subtitle,
        leading = {
            Box(
                Modifier
                    .size(34.dp)
                    .background(tint.copy(alpha = 0.10f), RoundedCornerShape(11.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, null, Modifier.size(17.dp), tint = tint)
            }
        },
        trailing = { Chevron() },
        onClick = onClick,
    )
}

@Composable
private fun SectionMeta(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** 底部状态条：只显示当前选择与服务模式，避免重复主卡的信息。 */
@Composable
private fun BottomStatusBar(
    status: HomeStatus,
    provider: String?,
    model: String?,
    onClick: () -> Unit,
) {
    GlassPanel(
        onClick = onClick,
        padding = 16,
        corner = 22,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            StatusDot(
                color = if (status.ready) Success else MaterialTheme.colorScheme.onSurfaceVariant,
                active = status.ready,
                size = 6.dp,
            )
            Spacer(Modifier.width(8.dp))
            Text(
                if (status.ready) "就绪" else "待配置",
                style = MaterialTheme.typography.labelMedium,
                color = if (status.ready) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
            Spacer(Modifier.weight(1f))
            Text(
                "查看当前选择",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(12.dp))
        StatusLine(
            label = "API",
            value = status.api,
            detail = listOfNotNull(provider, model).joinToString(" · ").ifBlank { null },
        )
        StatusLine(label = "音色", value = status.voice)
        StatusLine(label = "服务", value = status.service)
    }
}

@Composable
private fun StatusLine(label: String, value: String, detail: String? = null) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(40.dp),
        )
        Column(Modifier.weight(1f)) {
            Text(
                value,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (detail != null) {
                Text(
                    detail,
                    style = MonoStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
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
