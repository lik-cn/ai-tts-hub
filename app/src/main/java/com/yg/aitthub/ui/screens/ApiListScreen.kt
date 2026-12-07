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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.yg.aitthub.tts.ProviderRegistry
import com.yg.aitthub.ui.EmptyState
import com.yg.aitthub.ui.components.BlackPill
import com.yg.aitthub.ui.components.GhostPill
import com.yg.aitthub.ui.components.GlassPanel
import com.yg.aitthub.ui.components.GlassRow
import com.yg.aitthub.ui.components.GlowBackground
import com.yg.aitthub.ui.components.StaggerIn
import com.yg.aitthub.ui.rememberMainViewModel
import com.yg.aitthub.ui.theme.GlowCyan
import com.yg.aitthub.ui.theme.GlowBlue
import com.yg.aitthub.ui.theme.GlowViolet
import com.yg.aitthub.ui.theme.MonoStyle

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ApiListScreen(nav: NavController) {
    val vm = rememberMainViewModel()
    val st by vm.state.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val testResult by vm.testResult.collectAsStateWithLifecycle()

    var showPicker by remember { mutableStateOf(false) }

    Box(Modifier.fillMaxSize()) {
        GlowBackground()

        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 100.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                StaggerIn(0) {
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(onClick = { nav.popBackStack() }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回")
                        }
                        Column(Modifier.weight(1f)) {
                            Text("API 管理", style = MaterialTheme.typography.titleLarge)
                            Text(
                                "${st.configs.size} 个配置",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        GhostPill(text = "添加", onClick = { showPicker = true })
                    }
                }
            }

            if (st.configs.isEmpty()) {
                item {
                    StaggerIn(1) {
                        GlassPanel(padding = 28, corner = 24) {
                            Text(
                                "还没有 API 配置",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                "点击右上角「添加」开始\n支持 MiMo / Fish / CosyVoice / OpenAI 兼容",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            } else {
                itemsIndexed(st.configs, key = { _, c -> c.id }) { idx, cfg ->
                    StaggerIn(idx + 1) {
                        val provider = ProviderRegistry.byId(cfg.providerId)
                        val isActive = st.active.configId == cfg.id
                        val tr = testResult?.takeIf { it.first == cfg.id }?.second

                        GlassPanel(
                            onClick = { nav.navigate("api/edit?configId=${cfg.id}") },
                            padding = 18,
                            corner = 22,
                            strong = isActive,
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    Modifier
                                        .size(36.dp)
                                        .background(
                                            providerColor(cfg.providerId).copy(alpha = 0.22f),
                                            RoundedCornerShape(12.dp),
                                        ),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        (provider?.displayName ?: cfg.providerId).take(1),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            cfg.name,
                                            style = MaterialTheme.typography.bodyLarge,
                                            fontWeight = FontWeight.Medium,
                                        )
                                        if (isActive) {
                                            Spacer(Modifier.width(6.dp))
                                            Icon(
                                                Icons.Filled.Check, null,
                                                Modifier.size(13.dp),
                                                tint = MaterialTheme.colorScheme.secondary,
                                            )
                                        }
                                    }
                                    Text(
                                        provider?.displayName ?: cfg.providerId,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                if (!isActive) {
                                    TextButton(onClick = { vm.activateConfig(cfg.id) }) {
                                        Text("启用", style = MaterialTheme.typography.labelMedium)
                                    }
                                }
                            }

                            Spacer(Modifier.height(10.dp))
                            Text(
                                cfg.baseUrl,
                                style = MonoStyle,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                "模型 ${cfg.model}",
                                style = MonoStyle,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )

                            Spacer(Modifier.height(12.dp))
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                GhostPill(
                                    text = "测试",
                                    height = 36,
                                    enabled = !busy,
                                    onClick = { vm.testConfig(cfg) },
                                )
                                GhostPill(
                                    text = "拉音色",
                                    height = 36,
                                    onClick = { vm.refreshVoices(cfg) },
                                )
                                Spacer(Modifier.weight(1f))
                                TextButton(onClick = { vm.deleteConfig(cfg.id) }) {
                                    Text(
                                        "删除",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.error,
                                    )
                                }
                            }

                            if (tr != null) {
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    tr.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (tr.ok) MaterialTheme.colorScheme.secondary
                                    else MaterialTheme.colorScheme.error,
                                )
                            }
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(20.dp)) }
        }
    }

    // 厂商选择
    if (showPicker) {
        ProviderPickerSheet(
            onDismiss = { showPicker = false },
            onPick = { pid ->
                showPicker = false
                val cfg = vm.newConfigTemplate(pid)
                vm.saveConfig(cfg, null)
                nav.navigate("api/edit?configId=${cfg.id}")
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ProviderPickerSheet(onDismiss: () -> Unit, onPick: (String) -> Unit) {
    androidx.compose.material3.ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            Modifier.padding(horizontal = 20.dp).padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                "选择厂商",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(vertical = 8.dp),
            )
            ProviderRegistry.list().forEach { p ->
                GlassRow(
                    title = p.displayName,
                    subtitle = buildString {
                        append(if (p.capabilities.voiceList) "音色自动" else "音色手动")
                        append(" · 情绪")
                        append(if (p.capabilities.emotions != null) "✓" else "✗")
                        append(" · 语速")
                        append(if (p.capabilities.speed) "✓" else "✗")
                    },
                    leading = {
                        Box(
                            Modifier
                                .size(32.dp)
                                .background(
                                    providerColor(p.id).copy(alpha = 0.22f),
                                    RoundedCornerShape(10.dp),
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                p.displayName.take(1),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    },
                    onClick = { onPick(p.id) },
                )
            }
        }
    }
}

private fun providerColor(id: String): Color = when (id) {
    "mimo" -> GlowViolet
    "fish" -> GlowCyan
    "cosyvoice" -> GlowBlue
    else -> GlowViolet
}
