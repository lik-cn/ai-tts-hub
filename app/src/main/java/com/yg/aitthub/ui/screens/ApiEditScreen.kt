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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.yg.aitthub.tts.ProviderRegistry
import com.yg.aitthub.ui.components.BlackPill
import com.yg.aitthub.ui.components.GhostPill
import com.yg.aitthub.ui.components.GlassField
import com.yg.aitthub.ui.components.GlassPanel
import com.yg.aitthub.ui.components.GlassSection
import com.yg.aitthub.ui.components.GlowBackground
import com.yg.aitthub.ui.components.StaggerIn
import com.yg.aitthub.ui.rememberMainViewModel
import com.yg.aitthub.ui.theme.MonoStyle

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ApiEditScreen(nav: NavController, configId: String?) {
    val vm = rememberMainViewModel()
    val st by vm.state.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()

    val existing = st.configs.firstOrNull { it.id == configId }

    Box(Modifier.fillMaxSize()) {
        GlowBackground()

        if (existing == null) {
            Column(Modifier.fillMaxSize().padding(32.dp), verticalArrangement = Arrangement.Center) {
                Text("配置不存在", style = MaterialTheme.typography.titleMedium)
            }
            return@Box
        }

        var name by remember(existing.id) { mutableStateOf(existing.name) }
        var baseUrl by remember(existing.id) { mutableStateOf(existing.baseUrl) }
        var model by remember(existing.id) { mutableStateOf(existing.model) }
        var apiKey by remember(existing.id) { mutableStateOf("") }
        var headersText by remember(existing.id) {
            mutableStateOf(existing.extraHeaders.entries.joinToString("\n") { "${it.key}: ${it.value}" })
        }
        var showKey by remember { mutableStateOf(false) }

        val provider = ProviderRegistry.byId(existing.providerId)
        val caps = provider?.capabilities

        fun parsedHeaders() = headersText.lines().mapNotNull { line ->
            val idx = line.indexOf(':')
            if (idx > 0) line.substring(0, idx).trim() to line.substring(idx + 1).trim() else null
        }.toMap()

        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 100.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // 顶栏
            item {
                StaggerIn(0) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { nav.popBackStack() }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回")
                        }
                        Column(Modifier.weight(1f)) {
                            Text(
                                provider?.displayName ?: "API 配置",
                                style = MaterialTheme.typography.titleLarge,
                            )
                            Text(
                                existing.id.take(8),
                                style = MonoStyle,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            // 基本信息
            item {
                StaggerIn(1) {
                    GlassPanel(padding = 20, corner = 22) {
                        GlassSection("基本信息")
                        Spacer(Modifier.height(12.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            GlassField(name, { name = it }, "配置名称", label = "名称")
                            GlassField(
                                baseUrl, { baseUrl = it }, provider?.defaultBaseUrl ?: "",
                                label = "Base URL",
                                mono = true,
                                supporting = "默认 ${provider?.defaultBaseUrl ?: ""}",
                            )
                            GlassField(
                                model, { model = it }, provider?.defaultModel ?: "",
                                label = "模型",
                                mono = true,
                                supporting = "默认 ${provider?.defaultModel ?: ""}",
                            )
                        }
                    }
                }
            }

            // 鉴权
            item {
                StaggerIn(2) {
                    GlassPanel(padding = 20, corner = 22) {
                        GlassSection("鉴权")
                        Spacer(Modifier.height(12.dp))
                        GlassField(
                            value = apiKey,
                            onValueChange = { apiKey = it },
                            placeholder = "留空保持原 Key 不变",
                            label = "API Key",
                            mono = true,
                            trailing = {
                                IconButton(onClick = { showKey = !showKey }) {
                                    Icon(
                                        if (showKey) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                        if (showKey) "隐藏" else "显示",
                                        Modifier.size(18.dp),
                                    )
                                }
                            },
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            if (caps?.needsApiKey == false)
                                "该引擎不需要 API Key（本地转发服务），留空即可"
                            else "由 Keystore 加密保存，不写入导出数据",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            // 高级
            item {
                StaggerIn(3) {
                    GlassPanel(padding = 20, corner = 22) {
                        GlassSection("高级")
                        Spacer(Modifier.height(12.dp))
                        GlassField(
                            value = headersText,
                            onValueChange = { headersText = it },
                            placeholder = "X-Api-Version: 1",
                            label = "额外请求头",
                            singleLine = false,
                            minLines = 2,
                            mono = true,
                            supporting = "每行一个 Key: Value",
                        )
                    }
                }
            }

            // 能力
            if (caps != null) {
                item {
                    StaggerIn(4) {
                        GlassPanel(padding = 20, corner = 22) {
                            GlassSection("该厂商能力")
                            Spacer(Modifier.height(10.dp))
                            CapRow("音色", if (caps.voiceList) "自动获取" else "手动填写")
                            CapRow("情绪", if (caps.emotions != null) "支持 ${caps.emotions.size} 种" else "不支持")
                            CapRow("强度", if (caps.emotionIntensity) "支持" else "不支持")
                            CapRow("语速", if (caps.speed) "支持" else "不支持")
                            CapRow("音调", if (caps.pitch) "支持" else "不支持")
                            CapRow("音量", if (caps.volume) "支持" else "不支持")
                            CapRow("指令", if (caps.instructions) "支持" else "不支持")
                        }
                    }
                }
            }

            // 操作
            item {
                StaggerIn(5) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        BlackPill(
                            text = "保存并获取音色",
                            loading = busy,
                            onClick = {
                                val updated = existing.copy(
                                    name = name.ifBlank { provider?.displayName ?: "未命名" },
                                    baseUrl = baseUrl.trim(),
                                    model = model.trim(),
                                    extraHeaders = parsedHeaders(),
                                )
                                vm.saveConfig(updated, apiKey.takeIf { it.isNotBlank() })
                                vm.refreshVoices(updated)
                            },
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            GhostPill(
                                text = "保存",
                                enabled = !busy,
                                onClick = {
                                    vm.saveConfig(
                                        existing.copy(
                                            name = name.ifBlank { provider?.displayName ?: "未命名" },
                                            baseUrl = baseUrl.trim(),
                                            model = model.trim(),
                                            extraHeaders = parsedHeaders(),
                                        ),
                                        apiKey.takeIf { it.isNotBlank() },
                                    )
                                },
                                modifier = Modifier.weight(1f),
                            )
                            GhostPill(
                                text = "测试",
                                enabled = !busy,
                                onClick = {
                                    vm.testConfig(existing.copy(baseUrl = baseUrl.trim(), model = model.trim()))
                                },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(20.dp)) }
        }
    }
}

@Composable
private fun CapRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
        Text(
            label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(52.dp),
        )
        Text(
            value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium,
        )
    }
}
