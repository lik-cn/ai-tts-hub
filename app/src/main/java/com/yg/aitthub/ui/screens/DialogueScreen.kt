package com.yg.aitthub.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.yg.aitthub.audio.PreviewPlayer
import com.yg.aitthub.data.io.TextImporter
import com.yg.aitthub.data.model.DialogueLine
import com.yg.aitthub.data.model.LlmConfig
import com.yg.aitthub.data.model.VoiceRecord
import com.yg.aitthub.ui.components.EditorialCard
import com.yg.aitthub.ui.components.InkButton
import com.yg.aitthub.ui.components.OutlinePillButton
import com.yg.aitthub.ui.components.SectionLabel
import com.yg.aitthub.ui.theme.MonoStyle
import com.yg.aitthub.ui.theme.Motion
import kotlinx.coroutines.launch

/**
 * 对话播讲页。
 *
 * 流程：导入/粘贴文本 → 选两个音色 → 配 AI 服务 → 生成 → 播放/导出
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DialogueScreen(nav: NavController) {
    val ctx = LocalContext.current
    val app = ctx.applicationContext as com.yg.aitthub.App
    val st by app.repo.state.collectAsStateWithLifecycle(
        initialValue = app.repo.state.value
    )
    val gen = remember { app.dialogue }
    val progress by gen.progress.collectAsStateWithLifecycle()
    val script by gen.script.collectAsStateWithLifecycle()
    val result by gen.result.collectAsStateWithLifecycle()

    val player = remember { PreviewPlayer(ctx.cacheDir) }
    var playing by remember { mutableStateOf(false) }
    var hasAudio by remember { mutableStateOf(false) }

    DisposableEffect(Unit) { onDispose { player.stop() } }

    val scope = rememberCoroutineScope()

    // 文本
    var sourceText by remember { mutableStateOf("") }
    var fileName by remember { mutableStateOf("") }

    // 音色选择
    val allVoices = st.voices
    var voiceA by remember { mutableStateOf<VoiceRecord?>(null) }
    var voiceB by remember { mutableStateOf<VoiceRecord?>(null) }

    // AI 服务
    var llmKey by remember { mutableStateOf(app.repo.llmKey()) }

    // 文件选择
    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    TextImporter.import(ctx, uri)
                }.onSuccess { r ->
                    sourceText = r.text
                    fileName = "${r.sourceName} · ${r.charCount} 字 · ${r.encoding}"
                }.onFailure { e ->
                    fileName = "导入失败：${e.message}"
                }
            }
        }
    }

    val running = progress.stage.contains("生成") || progress.stage.contains("合成") || progress.stage.contains("切分") || progress.stage.contains("拼接")

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("对话播讲", style = MaterialTheme.typography.titleLarge)
                        Text(
                            "两个音色，把文字讲成对谈",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = { player.stop(); nav.popBackStack() }) {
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
            // ---- 文本输入 ----
            item { SectionLabel("1 · 内容") }
            item {
                EditorialCard {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinePillButton(
                                text = "导入文件",
                                onClick = {
                                    picker.launch(arrayOf("text/plain", "text/markdown", "text/html", "application/epub+zip"))
                                },
                                modifier = Modifier.weight(1f),
                            )
                        }
                        if (fileName.isNotBlank()) {
                            Text(
                                fileName,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        OutlinedTextField(
                            value = sourceText,
                            onValueChange = { sourceText = it },
                            placeholder = { Text("或者直接粘贴文本…") },
                            modifier = Modifier.fillMaxWidth().height(180.dp),
                            supportingText = { Text("${sourceText.length} 字") },
                        )
                    }
                }
            }

            // ---- 音色 ----
            item { SectionLabel("2 · 两个音色") }
            item {
                EditorialCard {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        VoicePickerRow(
                            label = "主持人 A",
                            hint = "提问、引导",
                            voices = allVoices,
                            selected = voiceA,
                            onSelect = { voiceA = it },
                        )
                        VoicePickerRow(
                            label = "主持人 B",
                            hint = "解答、展开",
                            voices = allVoices,
                            selected = voiceB,
                            onSelect = { voiceB = it },
                        )
                        if (allVoices.isEmpty()) {
                            Text(
                                "还没有音色，先去「音色」页获取",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                }
            }

            // ---- AI 服务 ----
            item { SectionLabel("3 · AI 改写服务") }
            item {
                EditorialCard {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            "${st.llm.baseUrl}  ·  ${st.llm.model}",
                            style = MonoStyle,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        OutlinedTextField(
                            value = llmKey,
                            onValueChange = { llmKey = it },
                            label = { Text("API Key") },
                            placeholder = { Text("sk-…") },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            textStyle = MonoStyle,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinePillButton(
                                text = "保存 Key",
                                onClick = {
                                    scope.launch {
                                        app.repo.saveLlmConfig(st.llm, llmKey)
                                    }
                                },
                                modifier = Modifier.weight(1f),
                            )
                            OutlinePillButton(
                                text = "服务设置",
                                onClick = { nav.navigate("llm") },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }

            // ---- 生成 ----
            item { SectionLabel("4 · 生成") }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    InkButton(
                        text = if (running) "生成中…" else "开始生成对话",
                        enabled = !running && sourceText.length > 50 &&
                                voiceA != null && voiceB != null && llmKey.isNotBlank(),
                        loading = running,
                        onClick = {
                            val a = voiceA ?: return@InkButton
                            val b = voiceB ?: return@InkButton
                            scope.launch {
                                runCatching {
                                    app.repo.saveLlmConfig(st.llm, llmKey)
                                    gen.generate(
                                        project = com.yg.aitthub.tts.dialogue.DialogueGenerator.newProject(
                                            title = fileName.ifBlank { "对话" },
                                            sourceText = sourceText,
                                            configA = a.configId, voiceA = a.voiceId,
                                            configB = b.configId, voiceB = b.voiceId,
                                        ),
                                        sourceText = sourceText,
                                        llmConfig = st.llm,
                                        llmKey = llmKey,
                                    )
                                }.onSuccess {
                                    hasAudio = true
                                }
                            }
                        },
                    )
                    if (running) {
                        LinearProgressIndicator(
                            progress = { progress.fraction },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    Text(
                        "${progress.stage}  ${progress.detail}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // ---- 播放 ----
            if (hasAudio || result != null) {
                item { SectionLabel("5 · 播放") }
                item {
                    EditorialCard {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            InkButton(
                                text = if (playing) "暂停" else "播放",
                                onClick = {
                                    val audio = result ?: return@InkButton
                                    if (playing) {
                                        player.pause(); playing = false
                                    } else {
                                        runCatching {
                                            player.play(
                                                com.yg.aitthub.tts.core.TtsAudio(audio, "audio/wav")
                                            ) { playing = false }
                                            playing = true
                                        }
                                    }
                                },
                                modifier = Modifier.weight(1f),
                            )
                            IconButton(onClick = { player.stop(); playing = false }) {
                                Icon(Icons.Filled.Stop, "停止")
                            }
                        }
                    }
                }
            }

            // ---- 脚本预览 ----
            if (script.isNotEmpty()) {
                item { SectionLabel("脚本预览 · ${script.size} 句") }
                itemsIndexed(script) { i, line ->
                    DialogueLineRow(line, i)
                }
            }

            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}

@Composable
private fun VoicePickerRow(
    label: String,
    hint: String,
    voices: List<VoiceRecord>,
    selected: VoiceRecord?,
    onSelect: (VoiceRecord) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }

    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                Text(hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(
                selected?.name ?: "未选择",
                style = MaterialTheme.typography.bodySmall,
                color = if (selected == null) MaterialTheme.colorScheme.error
                else MaterialTheme.colorScheme.onSurface,
            )
        }
        if (expanded) {
            androidx.compose.foundation.layout.FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.padding(top = 6.dp),
            ) {
                voices.take(20).forEach { v ->
                    FilterChip(
                        selected = selected?.id == v.id,
                        onClick = { onSelect(v); expanded = false },
                        label = { Text(v.name, style = MaterialTheme.typography.labelSmall) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        ),
                    )
                }
            }
        }
        androidx.compose.material3.TextButton(onClick = { expanded = !expanded }) {
            Text(if (expanded) "收起" else "选择音色", style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
private fun DialogueLineRow(line: DialogueLine, index: Int) {
    val isA = line.speaker == "A"
    Row(
        Modifier
            .fillMaxWidth()
            .background(
                if (isA) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                else Color.Transparent,
                RoundedCornerShape(10.dp),
            )
            .padding(10.dp),
    ) {
        Box(
            Modifier
                .size(22.dp)
                .background(
                    if (isA) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary,
                    RoundedCornerShape(6.dp),
                ),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                line.speaker,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onPrimary,
            )
        }
        Spacer(Modifier.width(8.dp))
        Text(
            line.text,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.weight(1f),
        )
    }
}
