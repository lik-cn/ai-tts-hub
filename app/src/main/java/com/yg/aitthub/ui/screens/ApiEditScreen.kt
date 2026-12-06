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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.yg.aitthub.tts.ProviderRegistry
import com.yg.aitthub.ui.components.EditorialCard
import com.yg.aitthub.ui.components.SectionLabel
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
    if (existing == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("配置不存在", style = MaterialTheme.typography.bodyMedium)
        }
        return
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

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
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
                },
                navigationIcon = {
                    IconButton(onClick = { nav.popBackStack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
            )
        },
    ) { pad ->
        LazyColumn(
            modifier = Modifier.padding(pad).fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item { StaggerIn(0) { SectionLabel("基本信息") } }
            item {
                StaggerIn(1) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = name, onValueChange = { name = it },
                            label = { Text("配置名称") },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                        )
                        OutlinedTextField(
                            value = baseUrl, onValueChange = { baseUrl = it },
                            label = { Text("Base URL") },
                            supportingText = { Text("默认 ${provider?.defaultBaseUrl ?: ""}") },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            textStyle = MonoStyle,
                        )
                        OutlinedTextField(
                            value = model, onValueChange = { model = it },
                            label = { Text("模型名称") },
                            supportingText = { Text("默认 ${provider?.defaultModel ?: ""}") },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            textStyle = MonoStyle,
                        )
                    }
                }
            }

            item { StaggerIn(2) { SectionLabel("鉴权") } }
            item {
                StaggerIn(3) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(
                            value = apiKey, onValueChange = { apiKey = it },
                            label = { Text("API Key") },
                            placeholder = { Text("留空保持原 Key 不变") },
                            visualTransformation = if (showKey) VisualTransformation.None
                            else PasswordVisualTransformation(),
                            trailingIcon = {
                                IconButton(onClick = { showKey = !showKey }) {
                                    Icon(
                                        if (showKey) Icons.Filled.VisibilityOff
                                        else Icons.Filled.Visibility,
                                        if (showKey) "隐藏" else "显示",
                                        Modifier.size(18.dp),
                                    )
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            textStyle = MonoStyle,
                        )
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .background(
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                    RoundedCornerShape(12.dp),
                                )
                                .padding(10.dp),
                        ) {
                            Text(
                                "由 Keystore 加密保存，不写入导出数据",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            item { StaggerIn(4) { SectionLabel("高级") } }
            item {
                StaggerIn(5) {
                    OutlinedTextField(
                        value = headersText, onValueChange = { headersText = it },
                        label = { Text("额外请求头（可选）") },
                        placeholder = { Text("X-Api-Version: 1\nX-Custom: abc") },
                        supportingText = { Text("每行一个 Key: Value，用于中转站鉴权") },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 2,
                        textStyle = MonoStyle,
                    )
                }
            }

            if (caps != null) {
                item { StaggerIn(6) { SectionLabel("能力") } }
                item {
                    StaggerIn(7) {
                        EditorialCard(onClick = {}) {
                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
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
            }

            item {
                StaggerIn(8) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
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
                                enabled = !busy,
                                modifier = Modifier.weight(1f).height(48.dp),
                                shape = RoundedCornerShape(9999.dp),
                            ) { Text("保存") }

                            OutlinedButton(
                                shape = androidx.compose.foundation.shape.RoundedCornerShape(9999.dp),
                                onClick = {
                                    vm.testConfig(
                                        existing.copy(baseUrl = baseUrl.trim(), model = model.trim())
                                    )
                                },
                                enabled = !busy,
                                modifier = Modifier.weight(1f).height(48.dp),
                            ) {
                                if (busy) {
                                    CircularProgressIndicator(Modifier.size(15.dp), strokeWidth = 2.dp)
                                    Spacer(Modifier.width(6.dp))
                                }
                                Text("测试")
                            }
                        }
                        OutlinedButton(
                            shape = androidx.compose.foundation.shape.RoundedCornerShape(9999.dp),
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
                            enabled = !busy,
                            modifier = Modifier.fillMaxWidth().height(48.dp),
                        ) { Text("保存并获取音色列表") }
                    }
                }
            }

            item { Spacer(Modifier.height(20.dp)) }
        }
    }
}

@Composable
private fun CapRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth()) {
        Text(
            label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(52.dp),
        )
        Text(
            value,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}
