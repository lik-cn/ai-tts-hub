package com.yg.aitthub.ui.screens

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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CloudQueue
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.yg.aitthub.tts.ProviderRegistry
import com.yg.aitthub.ui.EmptyState
import com.yg.aitthub.ui.components.EditorialCard
import com.yg.aitthub.ui.components.SectionLabel
import com.yg.aitthub.ui.components.StaggerIn
import com.yg.aitthub.ui.components.StaggerInItem
import com.yg.aitthub.ui.components.rememberStaggerGate
import com.yg.aitthub.ui.rememberMainViewModel
import com.yg.aitthub.ui.theme.MonoStyle

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ApiListScreen(nav: NavController) {
    val vm = rememberMainViewModel()
    val st by vm.state.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val testResult by vm.testResult.collectAsStateWithLifecycle()

    var showPicker by remember { mutableStateOf(false) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    // 列表项入场门闸：滚动回来不再重播
    val gate = rememberStaggerGate()

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("API 管理", style = MaterialTheme.typography.titleLarge)
                        Text(
                            "${st.configs.size} 个配置",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                actions = {
                    IconButton(onClick = { showPicker = true }) {
                        Icon(Icons.Filled.Add, "添加")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
            )
        },
    ) { pad ->
        Box(Modifier.padding(pad).fillMaxSize()) {
            if (st.configs.isEmpty()) {
                EmptyState(
                    "还没有 API 配置",
                    "点击右上角 + 添加\n支持 MiMo / Fish Audio / CosyVoice / OpenAI 兼容",
                )
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    itemsIndexed(st.configs, key = { _, cfg -> cfg.id }) { idx, cfg ->
                        StaggerInItem(index = idx, itemKey = cfg.id, gate = gate) {
                            val provider = ProviderRegistry.byId(cfg.providerId)
                            val isActive = st.active.configId == cfg.id
                            val tr = testResult?.takeIf { it.first == cfg.id }?.second

                            EditorialCard(
                                onClick = { nav.navigate("api/edit?configId=${cfg.id}") },
                                highlighted = isActive,
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(
                                                cfg.name,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.SemiBold,
                                            )
                                            if (isActive) {
                                                Spacer(Modifier.width(6.dp))
                                                Icon(
                                                    Icons.Filled.Check, null,
                                                    Modifier.size(14.dp),
                                                    tint = MaterialTheme.colorScheme.primary,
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

                                Spacer(Modifier.height(8.dp))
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

                                Spacer(Modifier.height(10.dp))
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    ActionChip(
                                        text = "测试",
                                        loading = busy,
                                        onClick = { vm.testConfig(cfg) },
                                    )
                                    ActionChip(
                                        text = "拉音色",
                                        onClick = { vm.refreshVoices(cfg) },
                                    )
                                    Spacer(Modifier.weight(1f))
                                    IconButton(
                                        onClick = { vm.deleteConfig(cfg.id) },
                                        modifier = Modifier.size(30.dp),
                                    ) {
                                        Icon(
                                            Icons.Filled.DeleteOutline, "删除",
                                            Modifier.size(17.dp),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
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
            }
        }
    }

    if (showPicker) {
        ModalBottomSheet(
            onDismissRequest = { showPicker = false },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
            Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 28.dp)) {
                SectionLabel("选择厂商")
                Spacer(Modifier.height(8.dp))
                ProviderRegistry.list().forEachIndexed { i, p ->
                    StaggerIn(i) {
                        EditorialCard(onClick = {
                            showPicker = false
                            val cfg = vm.newConfigTemplate(p.id)
                            vm.saveConfig(cfg, null)
                            nav.navigate("api/edit?configId=${cfg.id}")
                        }) {
                            Column {
                                Text(
                                    p.displayName,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    buildString {
                                        append(if (p.capabilities.voiceList) "音色自动" else "音色手动")
                                        append(" · 情绪")
                                        append(if (p.capabilities.emotions != null) "✓" else "✗")
                                        append(" · 语速")
                                        append(if (p.capabilities.speed) "✓" else "✗")
                                        append(" · 音调")
                                        append(if (p.capabilities.pitch) "✓" else "✗")
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                }
            }
        }
    }
}

@Composable
private fun ActionChip(text: String, onClick: () -> Unit, loading: Boolean = false) {
    Box(
        Modifier
            .padding(end = 0.dp)
            .let { it },
    ) {
        TextButton(onClick = onClick, enabled = !loading) {
            if (loading) {
                CircularProgressIndicator(Modifier.size(13.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(5.dp))
            }
            Text(text, style = MaterialTheme.typography.labelMedium)
        }
    }
}
