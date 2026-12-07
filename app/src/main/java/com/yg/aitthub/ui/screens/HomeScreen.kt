package com.yg.aitthub.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.GraphicEq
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.yg.aitthub.tts.ProviderRegistry
import com.yg.aitthub.ui.components.EditorialCard
import com.yg.aitthub.ui.components.Hairline
import com.yg.aitthub.ui.components.InfoRow
import com.yg.aitthub.ui.components.OrbCard
import com.yg.aitthub.ui.components.SectionLabel
import com.yg.aitthub.ui.components.SoundWave
import com.yg.aitthub.ui.components.StaggerIn
import com.yg.aitthub.ui.components.StatusDot
import com.yg.aitthub.ui.rememberMainViewModel
import com.yg.aitthub.ui.theme.DisplayStyle
import com.yg.aitthub.ui.theme.GradientLavender
import com.yg.aitthub.ui.theme.GradientMint
import com.yg.aitthub.ui.theme.GradientPeach
import com.yg.aitthub.ui.theme.GradientRose
import com.yg.aitthub.ui.theme.GradientSky
import com.yg.aitthub.ui.theme.MonoStyle

@Composable
fun HomeScreen(nav: NavController) {
    val vm = rememberMainViewModel()
    val st by vm.state.collectAsStateWithLifecycle()

    val config = st.configs.firstOrNull { it.id == st.active.configId }
        ?: st.configs.firstOrNull()
    val voice = st.voices.firstOrNull {
        it.configId == config?.id && it.voiceId == st.active.voiceId
    } ?: st.voices.firstOrNull { it.configId == config?.id }

    val ready = config != null && voice != null
    val provider = config?.let { ProviderRegistry.byId(it.providerId) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // ---- 主视觉：色球卡 ----
        item {
            StaggerIn(0) {
                OrbCard(
                    orbColors = if (ready) {
                        listOf(GradientMint, GradientSky, GradientLavender)
                    } else {
                        listOf(GradientPeach, GradientRose)
                    },
                    padding = 24,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        StatusDot(
                            color = if (ready) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            active = ready,
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            if (ready) "已就绪" else "待配置",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.weight(1f))
                        if (ready) {
                            SoundWave(
                                color = MaterialTheme.colorScheme.onSurface,
                                active = true,
                                barCount = 4,
                                barWidth = 2.dp,
                                maxHeight = 16.dp,
                            )
                        }
                    }

                    Spacer(Modifier.height(10.dp))

                    // 衬线细体主标题 —— 规范签名
                    Text(
                        if (ready) "朗读链路\n已打通" else "开始\n配置语音",
                        style = DisplayStyle,
                        color = MaterialTheme.colorScheme.onSurface,
                    )

                    Spacer(Modifier.height(8.dp))

                    Text(
                        if (ready) "阅读软件可通过本地服务调用当前音色"
                        else "添加 API，获取音色，即可试听",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    if (config != null) {
                        Spacer(Modifier.height(16.dp))
                        Hairline(color = MaterialTheme.colorScheme.outline)
                        Spacer(Modifier.height(12.dp))
                        InfoRow("API", config.name)
                        provider?.let { InfoRow("厂商", it.displayName) }
                        InfoRow("模型", config.model, mono = true)
                    }
                    if (voice != null) {
                        InfoRow("音色", "${voice.name} · ${voice.voiceId}", mono = true)
                    }
                }
            }
        }

        // ---- 快捷入口 ----
        item { StaggerIn(1) { SectionLabel("快捷入口") } }

        item {
            StaggerIn(2) {
                EntryCard("API 管理", "${st.configs.size} 个配置", Icons.Filled.Cloud) {
                    nav.navigate("api")
                }
            }
        }
        item {
            StaggerIn(3) {
                EntryCard("模型与音色", "${st.voices.size} 个音色", Icons.Filled.GraphicEq) {
                    nav.navigate("voices")
                }
            }
        }
        item {
            StaggerIn(4) {
                EntryCard("语音参数", "情绪 · 语速 · 音调 · 音量", Icons.Filled.Tune) {
                    nav.navigate("params")
                }
            }
        }
        item {
            StaggerIn(5) {
                EntryCard("试听中心", "输入文本，真实调用 API", Icons.Filled.PlayCircle) {
                    nav.navigate("preview")
                }
            }
        }
        item {
            StaggerIn(6) {
                EntryCard(
                    "本地服务",
                    "127.0.0.1:${st.server.port}",
                    Icons.Filled.WifiTethering,
                ) { nav.navigate("server") }
            }
        }
        item {
            StaggerIn(7) {
                EntryCard("对话播讲", "两个音色，把文字讲成对谈", Icons.Filled.RecordVoiceOver) {
                    nav.navigate("dialogue")
                }
            }
        }
        item {
            StaggerIn(8) {
                EntryCard("设置", "缓存 · 导入导出", Icons.Filled.Tune) {
                    nav.navigate("settings")
                }
            }
        }

        // ---- 引导 ----
        if (config == null) {
            item {
                StaggerIn(8) {
                    EditorialCard(onClick = { nav.navigate("api") }, highlighted = true) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    "第一步：添加 API",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Medium,
                                )
                                Text(
                                    "MiMo / Fish / CosyVoice / OpenAI",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Icon(
                                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                null,
                                Modifier.size(18.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        } else if (voice == null) {
            item {
                StaggerIn(8) {
                    EditorialCard(onClick = { nav.navigate("voices") }, highlighted = true) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    "第二步：获取音色",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Medium,
                                )
                                Text(
                                    "自动拉取或手动填写 Voice ID",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Icon(
                                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                null,
                                Modifier.size(18.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(24.dp)) }
    }
}

/**
 * 入口卡：图标 + 标题 + 副标题 + 右箭头。
 * 图标底色取柔和色球色，但只作为 32px 小圆底，不做大面积渐变。
 */
@Composable
private fun EntryCard(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
) {
    EditorialCard(onClick = onClick, padding = 16) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(34.dp)
                    .background(iconTint(title), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    icon, null,
                    Modifier.size(17.dp),
                    tint = Color(0xFF292524),
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                null,
                Modifier.size(17.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
            )
        }
    }
}

private fun iconTint(key: String): Color {
    val palettes = listOf(GradientMint, GradientPeach, GradientLavender, GradientSky, GradientRose)
    val h = key.hashCode().let { if (it < 0) -it else it }
    return palettes[h % palettes.size]
}
