package com.yg.aitthub.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.yg.aitthub.App
import com.yg.aitthub.BuildConfig
import com.yg.aitthub.data.model.AppThemeStyle
import com.yg.aitthub.ui.components.AppScreenContentPadding
import com.yg.aitthub.ui.components.GlassPanel
import com.yg.aitthub.ui.components.GlassRow
import com.yg.aitthub.ui.components.GlassSection
import com.yg.aitthub.ui.components.StudioContentWidth
import com.yg.aitthub.ui.rememberMainViewModel
import com.yg.aitthub.ui.theme.MonoStyle
import com.yg.aitthub.ui.theme.displayName
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(nav: NavController) {
    val vm = rememberMainViewModel()
    val st by vm.state.collectAsStateWithLifecycle()
    val clipboard = LocalClipboardManager.current
    val app = LocalContext.current.applicationContext as App
    val scope = rememberCoroutineScope()
    var showImport by remember { mutableStateOf(false) }
    var importText by remember { mutableStateOf("") }
    var showClearCache by remember { mutableStateOf(false) }

    fun open(route: String) = nav.navigate(route) { launchSingleTop = true }

    val colors = MaterialTheme.colorScheme
    Box(Modifier.fillMaxSize().background(colors.background), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier.widthIn(max = StudioContentWidth).fillMaxSize(),
            contentPadding = AppScreenContentPadding,
            verticalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            item(key = "title") {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        "设置",
                        style = MaterialTheme.typography.displayMedium,
                        color = colors.onBackground,
                        modifier = Modifier.semantics { heading() },
                    )
                    Text(
                        "配置合成服务、选择声音和管理本地偏好。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant,
                    )
                }
            }
            item(key = "synthesis") {
                SettingsGroup("语音合成") {
                    SettingsRouteRow("API 配置", "${st.configs.size} 个服务配置", Icons.Filled.Code) { open("api") }
                    SettingsDivider()
                    SettingsRouteRow("音色", "浏览和选择合成音色", Icons.Filled.GraphicEq) { open("voices") }
                    SettingsDivider()
                    SettingsRouteRow("合成参数", "设置语速、音量和输出格式", Icons.Filled.Tune) { open("params") }
                    SettingsDivider()
                    SettingsRouteRow("试听", "用一段文字测试合成效果", Icons.Filled.PlayArrow) { open("preview") }
                }
            }
            item(key = "dialogue") {
                SettingsGroup("多人配音") {
                    SettingsRouteRow("大模型配置", "为台词解析配置模型", Icons.Filled.RecordVoiceOver) { open("llm") }
                    SettingsDivider()
                    SettingsRouteRow("角色池", "${st.rolePools.size} 个角色分组", Icons.Filled.Group) { open("rolepools") }
                }
            }
            item(key = "appearance") {
                SettingsGroup("外观") {
                    Column(Modifier.selectableGroup()) {
                        val styles = listOf(
                            AppThemeStyle.GLASS to "亮纸张与海玻璃色，跟随系统明暗",
                            AppThemeStyle.APPLE to "浅色分组列表，系统蓝强调",
                            AppThemeStyle.DARK to "深色画布，紧凑的工作界面",
                        )
                        styles.forEachIndexed { index, (style, subtitle) ->
                            if (index > 0) SettingsDivider()
                            val selected = st.themeStyle == style
                            val select: () -> Unit = { if (!selected) scope.launch { app.repo.saveThemeStyle(style) } }
                            SettingsPreferenceRow(
                                title = style.displayName,
                                subtitle = subtitle,
                                modifier = Modifier.selectable(selected = selected, role = Role.RadioButton, onClick = select),
                            ) {
                                RadioButton(selected = selected, onClick = null)
                            }
                        }
                    }
                }
            }
            item(key = "cache") {
                SettingsGroup("音频缓存") {
                    val cacheEnabled = st.productionDefaults.cacheEnabled
                    SettingsPreferenceRow(
                        title = "启用音频缓存",
                        subtitle = "相同文本和参数优先复用已生成的音频",
                        modifier = Modifier.toggleable(value = cacheEnabled, role = Role.Switch, onValueChange = vm::setCacheEnabled),
                    ) {
                        Switch(checked = cacheEnabled, onCheckedChange = null)
                    }
                    SettingsDivider()
                    GlassRow("清空缓存", onClick = { showClearCache = true })
                }
            }
            item(key = "backup") {
                SettingsGroup("配置备份") {
                    GlassRow(
                        title = "导出配置",
                        subtitle = "复制到剪贴板后，请妥善保管备份",
                        onClick = { clipboard.setText(AnnotatedString(vm.exportJson())) },
                    )
                    SettingsDivider()
                    GlassRow(
                        title = "导入配置",
                        subtitle = "粘贴之前导出的 JSON",
                        onClick = {
                            importText = ""
                            showImport = true
                        },
                    )
                }
            }
            item(key = "about") {
                Text(
                    "AI TTS Hub · ${BuildConfig.VERSION_NAME}",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
            }
        }
    }

    if (showClearCache) {
        AlertDialog(
            onDismissRequest = { showClearCache = false },
            title = { Text("清空音频缓存？") },
            text = { Text("清空后，相同的请求需要重新合成。") },
            confirmButton = {
                TextButton(onClick = {
                    vm.clearCache()
                    showClearCache = false
                }) { Text("清空", color = colors.error) }
            },
            dismissButton = { TextButton(onClick = { showClearCache = false }) { Text("取消") } },
        )
    }
    if (showImport) {
        val closeImport = {
            showImport = false
            importText = ""
        }
        AlertDialog(
            onDismissRequest = closeImport,
            title = { Text("导入配置") },
            text = {
                OutlinedTextField(
                    value = importText,
                    onValueChange = { importText = it },
                    label = { Text("配置 JSON") },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 3,
                    maxLines = 6,
                    textStyle = MonoStyle,
                )
            },
            confirmButton = {
                TextButton(enabled = importText.isNotBlank(), onClick = {
                    vm.importJson(importText)
                    closeImport()
                }) { Text("导入") }
            },
            dismissButton = { TextButton(onClick = closeImport) { Text("取消") } },
        )
    }
}

@Composable
private fun SettingsGroup(title: String, content: @Composable ColumnScope.() -> Unit) {
    GlassSection(title) {
        GlassPanel(padding = 0, corner = 14, content = content)
    }
}

@Composable
private fun SettingsDivider() {
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, modifier = Modifier.padding(horizontal = 16.dp))
}

@Composable
private fun SettingsRouteRow(title: String, subtitle: String, icon: ImageVector, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    GlassRow(
        title = title,
        subtitle = subtitle,
        leading = { Icon(icon, null, Modifier.size(20.dp), tint = colors.onSurfaceVariant) },
        trailing = {
            Icon(Icons.AutoMirrored.Filled.ArrowForward, null, Modifier.size(16.dp), tint = colors.onSurfaceVariant)
        },
        onClick = onClick,
    )
}

@Composable
private fun SettingsPreferenceRow(
    title: String,
    subtitle: String,
    modifier: Modifier,
    control: @Composable () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = colors.onSurface)
            Spacer(Modifier.height(2.dp))
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        }
        control()
    }
}
