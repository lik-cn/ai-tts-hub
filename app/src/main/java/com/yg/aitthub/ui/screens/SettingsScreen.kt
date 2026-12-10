package com.yg.aitthub.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.yg.aitthub.ui.components.AppScreenScaffold
import com.yg.aitthub.ui.components.GlassPanel
import com.yg.aitthub.ui.components.GlassSection
import com.yg.aitthub.ui.components.StaggerIn
import com.yg.aitthub.ui.rememberMainViewModel
import com.yg.aitthub.ui.theme.MonoStyle

@Composable
fun SettingsScreen(nav: NavController) {
    val vm = rememberMainViewModel()
    val st by vm.state.collectAsStateWithLifecycle()
    val clipboard = LocalClipboardManager.current

    var showImport by remember { mutableStateOf(false) }
    var importText by remember { mutableStateOf("") }

    AppScreenScaffold(
        title = "设置",
        onBack = { nav.popBackStack() },
    ) { pad ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = pad,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item(key = "cache_section") { StaggerIn(0) { GlassSection("缓存") } }
            item(key = "cache") {
                StaggerIn(1) {
                    GlassPanel {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        "启用音频缓存",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    Text(
                                        "相同参数与文本不重复计费",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Switch(
                                    checked = st.server.cacheEnabled,
                                    onCheckedChange = {
                                        vm.saveServer(st.server.copy(cacheEnabled = it))
                                    },
                                )
                            }
                            Text(
                                "相同参数不重复计费 · 上限 ${st.server.cacheMaxMb} MB",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            OutlinedButton(
                                shape = RoundedCornerShape(9999.dp),
                                onClick = { vm.clearCache() },
                                modifier = Modifier.fillMaxWidth(),
                            ) { Text("清空缓存") }
                        }
                    }
                }
            }

            item(key = "data_section") { StaggerIn(2) { GlassSection("数据") } }
            item(key = "data") {
                StaggerIn(3) {
                    GlassPanel {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                "不含 API Key，导入后需重新填写",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Button(
                                shape = RoundedCornerShape(9999.dp),
                                onClick = { clipboard.setText(AnnotatedString(vm.exportJson())) },
                                modifier = Modifier.fillMaxWidth(),
                            ) { Text("导出到剪贴板") }
                            OutlinedButton(
                                shape = RoundedCornerShape(9999.dp),
                                onClick = { showImport = true },
                                modifier = Modifier.fillMaxWidth(),
                            ) { Text("从剪贴板导入") }
                        }
                    }
                }
            }

            item(key = "about_section") { StaggerIn(4) { GlassSection("关于") } }
            item(key = "about") {
                StaggerIn(5) {
                    GlassPanel {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                "AI TTS Hub 0.1.0",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                "AI 语音 API 管理与本地转发 · 无 Root · 全本机运行",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            item(key = "tail") { Spacer(Modifier.height(20.dp)) }
        }
    }

    if (showImport) {
        AlertDialog(
            shape = MaterialTheme.shapes.large,
            onDismissRequest = { showImport = false },
            title = { Text("导入配置") },
            text = {
                OutlinedTextField(
                    value = importText,
                    onValueChange = { importText = it },
                    placeholder = { Text("粘贴导出的 JSON") },
                    modifier = Modifier.fillMaxWidth().height(200.dp),
                    textStyle = MonoStyle,
                )
            },
            confirmButton = {
                TextButton(
                    shape = RoundedCornerShape(9999.dp),
                    onClick = {
                        vm.importJson(importText)
                        showImport = false
                    },
                    enabled = importText.isNotBlank(),
                ) { Text("导入") }
            },
            dismissButton = {
                TextButton(onClick = { showImport = false }) {
                    Text("取消")
                }
            },
        )
    }
}
