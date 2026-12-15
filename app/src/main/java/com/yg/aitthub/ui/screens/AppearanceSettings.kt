package com.yg.aitthub.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.yg.aitthub.data.model.*
import com.yg.aitthub.data.repo.ConfigRepository
import com.yg.aitthub.ui.components.*
import com.yg.aitthub.ui.theme.AiTtsHubTheme
import kotlinx.coroutines.launch

@Composable
fun AppearanceSettings(state: AppState, repo: ConfigRepository) {
    val applied = state.effectiveExperience()
    var style by rememberSaveable(applied) { mutableStateOf(applied.visualStyle) }
    var appearance by rememberSaveable(applied) { mutableStateOf(applied.appearance) }
    var reduce by rememberSaveable(applied) { mutableStateOf(applied.reduceMotion) }
    var low by rememberSaveable(applied) { mutableStateOf(applied.lowPowerEffects) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val draft = ExperienceSettings(style, appearance, reduce, low)
    val scope = rememberCoroutineScope()
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("选择材质与明暗", style = MaterialTheme.typography.titleMedium)
        Text("仅下方预览变化，应用后才影响其他页面。", style = MaterialTheme.typography.bodySmall)
        VisualStyle.entries.forEach { value ->
            FilterChip(selected = style == value, enabled = !saving, onClick = { style = value }, label = { Text(value.label) })
        }
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Appearance.entries.forEach { value ->
                FilterChip(selected = appearance == value, enabled = !saving, onClick = { appearance = value }, label = { Text(value.label) })
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("减少动态效果", Modifier.weight(1f)); Switch(reduce, { reduce = it }, enabled = !saving)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("低功耗材质", Modifier.weight(1f)); Switch(low, { low = it }, enabled = !saving)
        }
        AiTtsHubTheme(experience = draft) {
            Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.background) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Text("声音的另一面", style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onBackground)
                    ExperienceSurface(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("正在聆听", color = MaterialTheme.colorScheme.onSurface)
                            Text("暖光与柔和触感", color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Button(onClick = {}, enabled = false) { Text("播放示例 · 预览") }
                        }
                    }
                    OutlinedTextField(value = "预览文字", onValueChange = {}, readOnly = true, label = { Text("输入框") }, modifier = Modifier.fillMaxWidth())
                    ExperienceSurface(Modifier.fillMaxWidth(), inset = true) { Text("首页     制作     素材     成品", Modifier.padding(14.dp), color = MaterialTheme.colorScheme.onSurface) }
                }
            }
        }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        Button(enabled = !saving && draft != applied, onClick = {
            scope.launch {
                saving = true
                runCatching { repo.saveExperience(draft) }.onFailure { error = "外观保存失败，请重试" }
                saving = false
            }
        }) { Text(if (saving) "正在应用" else "应用外观") }
        Row {
            TextButton(enabled = !saving, onClick = { style = applied.visualStyle; appearance = applied.appearance; reduce = applied.reduceMotion; low = applied.lowPowerEffects }) { Text("取消预览") }
            TextButton(enabled = !saving, onClick = { style = VisualStyle.GLASS; appearance = Appearance.SYSTEM; reduce = false; low = false }) { Text("恢复默认") }
        }
    }
}
