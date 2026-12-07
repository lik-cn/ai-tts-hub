package com.yg.aitthub.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.yg.aitthub.ui.components.GlassPanel
import com.yg.aitthub.ui.components.GlowBackground
import com.yg.aitthub.ui.components.BlackPill
import com.yg.aitthub.ui.components.GlassSection
import com.yg.aitthub.ui.theme.MonoStyle
import kotlinx.coroutines.launch

/**
 * AI 改写服务设置页。
 * 通用 OpenAI 兼容配置，WorkBuddy / DeepSeek / 通义 等都能填。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LlmSettingsScreen(nav: NavController) {
    val ctx = LocalContext.current
    val app = ctx.applicationContext as com.yg.aitthub.App
    val st by app.repo.state.collectAsStateWithLifecycle(initialValue = app.repo.state.value)
    val scope = rememberCoroutineScope()

    var baseUrl by remember { mutableStateOf(st.llm.baseUrl) }
    var model by remember { mutableStateOf(st.llm.model) }
    var apiKey by remember { mutableStateOf(app.repo.llmKey()) }
    var temperature by remember { mutableStateOf(st.llm.temperature.toString()) }
    var maxTokens by remember { mutableStateOf(st.llm.maxTokens.toString()) }
    var testMsg by remember { mutableStateOf("") }
    var testing by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("AI 改写服务", style = MaterialTheme.typography.titleLarge) },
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
            Modifier.padding(pad).fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item { GlassSection("连接") }
            item {
                GlassPanel {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = baseUrl,
                            onValueChange = { baseUrl = it },
                            label = { Text("Base URL") },
                            placeholder = { Text("https://api.deepseek.com/v1") },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            textStyle = MonoStyle,
                            supportingText = { Text("末尾不带 /chat/completions") },
                        )
                        OutlinedTextField(
                            value = model,
                            onValueChange = { model = it },
                            label = { Text("模型") },
                            placeholder = { Text("deepseek-chat") },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            textStyle = MonoStyle,
                        )
                        OutlinedTextField(
                            value = apiKey,
                            onValueChange = { apiKey = it },
                            label = { Text("API Key") },
                            placeholder = { Text("sk-…") },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            textStyle = MonoStyle,
                        )
                    }
                }
            }

            item { GlassSection("生成参数") }
            item {
                GlassPanel {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = temperature,
                                onValueChange = { temperature = it },
                                label = { Text("温度") },
                                modifier = Modifier.weight(1f),
                                singleLine = true,
                                textStyle = MonoStyle,
                            )
                            OutlinedTextField(
                                value = maxTokens,
                                onValueChange = { maxTokens = it },
                                label = { Text("最大输出") },
                                modifier = Modifier.weight(1f),
                                singleLine = true,
                                textStyle = MonoStyle,
                            )
                        }
                        Text(
                            "温度 0.7-0.9 适合生成对话，太低会呆板。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            item { GlassSection("预设") }
            item {
                GlassPanel {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        PresetRow("DeepSeek", "https://api.deepseek.com/v1", "deepseek-chat") {
                            baseUrl = "https://api.deepseek.com/v1"; model = "deepseek-chat"
                        }
                        PresetRow("通义千问", "https://dashscope.aliyuncs.com/compatible-mode/v1", "qwen-plus") {
                            baseUrl = "https://dashscope.aliyuncs.com/compatible-mode/v1"; model = "qwen-plus"
                        }
                        PresetRow("Kimi", "https://api.moonshot.cn/v1", "moonshot-v1-8k") {
                            baseUrl = "https://api.moonshot.cn/v1"; model = "moonshot-v1-8k"
                        }
                        PresetRow("WorkBuddy", "https://www.workbuddy.cn/v2", "glm-5.3") {
                            baseUrl = "https://www.workbuddy.cn/v2"; model = "glm-5.3"
                        }
                        Text(
                            "WorkBuddy 的凭据是账号会话 token，会过期，稳定性不如标准 API Key。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    BlackPill(
                        text = if (testing) "测试中…" else "保存并测试",
                        loading = testing,
                        onClick = {
                            testing = true
                            testMsg = ""
                            scope.launch {
                                val cfg = com.yg.aitthub.data.model.LlmConfig(
                                    baseUrl = baseUrl.trim(),
                                    model = model.trim(),
                                    temperature = temperature.toFloatOrNull() ?: 0.8f,
                                    maxTokens = maxTokens.toIntOrNull() ?: 2048,
                                )
                                app.repo.saveLlmConfig(cfg, apiKey)
                                val r = com.yg.aitthub.tts.llm.LlmClient().test(cfg, apiKey)
                                testMsg = r.fold(
                                    onSuccess = { "连接正常，${it}ms" },
                                    onFailure = { "失败：${it.message}" },
                                )
                                testing = false
                            }
                        },
                    )
                    if (testMsg.isNotBlank()) {
                        Text(
                            testMsg,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (testMsg.startsWith("连接正常"))
                                MaterialTheme.colorScheme.secondary
                            else MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }

            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}

@Composable
private fun PresetRow(name: String, url: String, model: String, onClick: () -> Unit) {
    androidx.compose.material3.TextButton(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth()) {
            Text(name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text(url, style = MonoStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
