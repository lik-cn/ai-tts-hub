package com.yg.aitthub.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import com.yg.aitthub.data.model.*
import com.yg.aitthub.data.repo.ConfigRepository
import com.yg.aitthub.ui.components.*
import com.yg.aitthub.ui.components.ExperienceAlertDialog as AlertDialog
import com.yg.aitthub.ui.theme.AiTtsHubTheme
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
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
        AppearancePreview(draft)
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        Button(enabled = !saving && draft != applied, onClick = {
            scope.launch {
                saving = true
                error = null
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

@Composable
private fun AppearancePreview(draft: ExperienceSettings) {
    val haze = remember { HazeState() }
    val blur = canUseBackdropBlur(draft.visualStyle, draft.lowPowerEffects,
        android.os.Build.VERSION.SDK_INT, LocalView.current.isHardwareAccelerated)
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var text by rememberSaveable { mutableStateOf("声音的另一面") }
    var showDialog by rememberSaveable { mutableStateOf(false) }
    // A separate source prevents draft materials from capturing the live page or themselves.
    CompositionLocalProvider(LocalHazeState provides if (blur) haze else null) {
        AiTtsHubTheme(experience = draft) {
            Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.background) {
                Box {
                    Box(Modifier.matchParentSize().then(if (blur) Modifier.hazeSource(haze) else Modifier)) {
                        StudioBackdrop()
                    }
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        AppTopBar("组件预览", onBack = { tab = 0 }, subtitle = "仅在此区域内交互")
                        ExperienceSurface(Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("声音的另一面", style = MaterialTheme.typography.headlineSmall)
                                Text("卡片、输入、导航与浮层使用真实组件。", style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                                GhostPill("预览浮层", onClick = { showDialog = true })
                            }
                        }
                        GlassField(value = text, onValueChange = { text = it }, placeholder = "输入预览文字")
                        StudioDock(
                            items = listOf(
                                DockItem("首页", Icons.Default.Home), DockItem("制作", Icons.Default.Mic),
                                DockItem("素材", Icons.Default.LibraryMusic), DockItem("成品", Icons.Default.Headphones),
                                DockItem("设置", Icons.Default.Tune),
                            ),
                            selectedIndex = tab, onSelect = { tab = it },
                        )
                    }
                }
            }
            if (showDialog) AlertDialog(onDismissRequest = { showDialog = false },
                title = { Text("浮层预览") }, text = { Text("当前草稿只影响这个预览区域，应用后才会保存。") },
                confirmButton = { TextButton(onClick = { showDialog = false }) { Text("关闭") } })
        }
    }
}
