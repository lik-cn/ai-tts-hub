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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.yg.aitthub.ui.EmptyState
import com.yg.aitthub.ui.components.StaggerInItem
import com.yg.aitthub.ui.components.rememberStaggerGate
import com.yg.aitthub.ui.components.VoiceRow
import com.yg.aitthub.ui.rememberMainViewModel
import com.yg.aitthub.ui.theme.MonoStyle

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VoiceScreen(nav: NavController) {
    val vm = rememberMainViewModel()
    val st by vm.state.collectAsStateWithLifecycle()
    val loading by vm.voicesLoading.collectAsStateWithLifecycle()

    val config = st.configs.firstOrNull { it.id == st.active.configId }
        ?: st.configs.firstOrNull()

    var query by remember { mutableStateOf("") }
    var langFilter by remember { mutableStateOf<String?>(null) }
    var showManual by remember { mutableStateOf(false) }
    val gate = rememberStaggerGate()

    if (config == null) {
        EmptyState("请先在「API」页添加一个配置", "音色列表依附于具体 API 与模型")
        return
    }

    val voices = st.voices.filter { it.configId == config.id }
    val langs = voices.mapNotNull { it.language }.distinct().sorted()
    val filtered = voices.filter { v ->
        (query.isBlank() || v.name.contains(query, true) ||
                v.voiceId.contains(query, true) ||
                (v.description?.contains(query, true) == true)) &&
                (langFilter == null || v.language == langFilter)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("音色", style = MaterialTheme.typography.titleLarge)
                        Text(
                            "${config.name} · ${config.model}",
                            style = MonoStyle,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                actions = {
                    IconButton(onClick = { vm.refreshVoices(config) }, enabled = !loading) {
                        if (loading) CircularProgressIndicator(Modifier.size(17.dp), strokeWidth = 2.dp)
                        else Icon(Icons.Filled.Refresh, "刷新")
                    }
                    IconButton(onClick = { showManual = true }) {
                        Icon(Icons.Filled.Add, "手动添加")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
            )
        },
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("搜索名称或 Voice ID") },
                leadingIcon = { Icon(Icons.Filled.Search, null, Modifier.size(18.dp)) },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                singleLine = true,
                shape = MaterialTheme.shapes.medium,
                colors = OutlinedTextFieldDefaults.colors(
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f),
                ),
            )

            if (langs.size > 1) {
                Row(
                    Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    FilterChip(
                        selected = langFilter == null,
                        onClick = { langFilter = null },
                        label = { Text("全部", style = MaterialTheme.typography.labelSmall) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        ),
                    )
                    langs.take(5).forEach { l ->
                        FilterChip(
                            selected = langFilter == l,
                            onClick = { langFilter = if (langFilter == l) null else l },
                            label = { Text(l, style = MaterialTheme.typography.labelSmall) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            ),
                        )
                    }
                }
            }

            if (filtered.isEmpty()) {
                EmptyState(
                    if (voices.isEmpty()) "还没有音色" else "没有匹配的音色",
                    if (voices.isEmpty()) "点击右上角刷新自动获取，或 + 手动添加" else null,
                )
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    itemsIndexed(filtered, key = { _, v -> v.id }) { i, v ->
                        StaggerInItem(index = i, itemKey = v.id, gate = gate) {
                            val sub = listOfNotNull(
                                v.language,
                                v.gender,
                                v.description?.take(28),
                            ).joinToString(" · ")
                            VoiceRow(
                                name = v.name,
                                voiceId = v.voiceId,
                                subtitle = sub.takeIf { it.isNotBlank() },
                                selected = st.active.voiceId == v.voiceId && st.active.configId == config.id,
                                isManual = v.manual,
                                onClick = { vm.selectVoice(config.id, v.voiceId) },
                                onPreview = {
                                    vm.selectVoice(config.id, v.voiceId)
                                    nav.navigate("preview")
                                },
                                onDelete = { vm.deleteVoice(config.id, v.voiceId) },
                            )
                        }
                    }
                }
            }
        }
    }

    if (showManual) {
        ManualVoiceSheet(
            onDismiss = { showManual = false },
            onAdd = { vid, nm, desc, lang ->
                vm.addManualVoice(config, vid, nm, desc, lang)
                showManual = false
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ManualVoiceSheet(
    onDismiss: () -> Unit,
    onAdd: (String, String, String?, String?) -> Unit,
) {
    var vid by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var desc by remember { mutableStateOf("") }
    var lang by remember { mutableStateOf("zh") }

    androidx.compose.material3.ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Column(
            Modifier.padding(horizontal = 20.dp).padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text("手动添加音色", style = MaterialTheme.typography.titleMedium)
            Text(
                "Voice ID 请查阅厂商文档",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedTextField(
                vid, { vid = it },
                label = { Text("Voice ID *") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
            )
            OutlinedTextField(
                name, { name = it },
                label = { Text("显示名称") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
            )
            OutlinedTextField(
                desc, { desc = it },
                label = { Text("描述") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
            )
            OutlinedTextField(
                lang, { lang = it },
                label = { Text("语言代码") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
            )
            androidx.compose.material3.Button(
                shape = androidx.compose.foundation.shape.RoundedCornerShape(9999.dp),
                onClick = {
                    onAdd(
                        vid.trim(),
                        name.trim(),
                        desc.takeIf { it.isNotBlank() },
                        lang.takeIf { it.isNotBlank() },
                    )
                },
                enabled = vid.isNotBlank(),
                modifier = Modifier.fillMaxWidth(),
            ) { Text("添加") }
        }
    }
}
