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
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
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
import com.yg.aitthub.audio.MusicPlayer
import com.yg.aitthub.audio.PreviewPlayer
import com.yg.aitthub.data.io.TextImporter
import com.yg.aitthub.data.model.DialogueLine
import com.yg.aitthub.data.model.DialogueSpeaker
import com.yg.aitthub.data.model.LlmConfig
import com.yg.aitthub.data.model.VoiceRecord
import com.yg.aitthub.ui.components.GlassPanel
import com.yg.aitthub.ui.components.GlowBackground
import com.yg.aitthub.ui.components.BlackPill
import com.yg.aitthub.ui.components.GhostPill
import com.yg.aitthub.ui.components.GlassSection
import com.yg.aitthub.ui.theme.MonoStyle
import com.yg.aitthub.ui.theme.Motion
import kotlinx.coroutines.launch

/**
 * 对话播讲页。
 *
 * 流程：导入/粘贴文本 → 选两个音色 → 配 AI 服务 → 生成 → 播放/导出
 */
@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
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
    // 背景音乐播放器：与主音频并存，由音量差区分层次
    val bgm = remember { MusicPlayer(ctx) }
    var playing by remember { mutableStateOf(false) }
    var paused by remember { mutableStateOf(false) }
    var hasAudio by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        onDispose {
            player.stop()
            bgm.release()
        }
    }

    val scope = rememberCoroutineScope()

    // 文本
    var sourceText by remember { mutableStateOf("") }
    var fileName by remember { mutableStateOf("") }

    // 多人对话：旁白 + 角色列表（用户只填名称+音色，AI 按内容分配台词）
    val allVoices = st.voices

    // 模式：true=多人（旁白+角色），false=双人（旧模式）
    var multiMode by remember { mutableStateOf(true) }

    // 旁白音色（唯一）
    var narratorVoice by remember { mutableStateOf<VoiceRecord?>(null) }

    // 角色列表：每个角色一个可编辑项
    data class RoleDraft(
        val id: String = java.util.UUID.randomUUID().toString(),
        val name: String = "",
        val voice: VoiceRecord? = null,
    )
    var roles by remember {
        mutableStateOf(
            listOf(RoleDraft(name = "角色1"), RoleDraft(name = "角色2"))
        )
    }

    // 旧双人模式音色
    var voiceA by remember { mutableStateOf<VoiceRecord?>(null) }
    var voiceB by remember { mutableStateOf<VoiceRecord?>(null) }

    // 从选中的角色池载入设定
    fun loadFromPool() {
        val poolId = st.selectedRolePoolId ?: return
        val pool = st.rolePools.firstOrNull { it.id == poolId } ?: return
        fun findVoice(configId: String, voiceId: String) =
            allVoices.firstOrNull { it.configId == configId && it.voiceId == voiceId }
        narratorVoice = findVoice(pool.narrator.configId, pool.narrator.voiceId)
        roles = pool.roles.map { r ->
            RoleDraft(
                name = r.name,
                voice = findVoice(r.configId, r.voiceId),
            )
        }
        multiMode = true
    }

    // 进入页面时自动载入选中的角色池
    LaunchedEffect(st.selectedRolePoolId) {
        if (st.selectedRolePoolId != null) loadFromPool()
    }

    // AI 服务
    var llmKey by remember { mutableStateOf(app.repo.llmKey()) }

    // 让 AI 根据内容自动选情绪
    var autoEmotion by remember { mutableStateOf(true) }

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
            item { GlassSection("1 · 内容") }
            item {
                GlassPanel {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            GhostPill(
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

            // ---- 说话人 ----
            item { GlassSection("2 · 说话人") }
            item {
                GlassPanel {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        // 从角色池载入
                        if (st.rolePools.isNotEmpty()) {
                            GhostPill(
                                text = "管理角色池（${st.rolePools.size} 个分组）",
                                onClick = { nav.navigate("rolepools") },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }

                        // 模式切换
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = multiMode,
                                onClick = { multiMode = true },
                                label = { Text("多人对话", style = MaterialTheme.typography.labelMedium) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.secondary.copy(alpha = 0.18f),
                                ),
                            )
                            FilterChip(
                                selected = !multiMode,
                                onClick = { multiMode = false },
                                label = { Text("双人（旧）", style = MaterialTheme.typography.labelMedium) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.secondary.copy(alpha = 0.18f),
                                ),
                            )
                        }

                        if (multiMode) {
                            Text(
                                "旁白唯一，角色不限数量。你只填名字、选音色，谁说什么由 AI 根据内容决定。",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )

                            // 旁白（唯一）
                            VoicePickerRow(
                                label = "旁白（叙述/过渡）",
                                hint = "唯一，不可删除",
                                voices = allVoices,
                                selected = narratorVoice,
                                onSelect = { narratorVoice = it },
                            )

                            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))

                            // 角色列表
                            Text(
                                "角色 · ${roles.size}",
                                style = MaterialTheme.typography.titleSmall,
                            )
                            roles.forEachIndexed { idx, role ->
                                Row(
                                    Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    OutlinedTextField(
                                        value = role.name,
                                        onValueChange = { newName ->
                                            roles = roles.mapIndexed { i, r ->
                                                if (i == idx) r.copy(name = newName) else r
                                            }
                                        },
                                        label = { Text("角色名") },
                                        placeholder = { Text("如：诸葛亮") },
                                        modifier = Modifier.weight(1f),
                                        singleLine = true,
                                        textStyle = MaterialTheme.typography.bodyMedium,
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    IconButton(
                                        onClick = {
                                            roles = roles.filterIndexed { i, _ -> i != idx }
                                        },
                                        enabled = roles.size > 1,
                                    ) {
                                        Icon(
                                            Icons.Filled.Delete, "删除角色",
                                            Modifier.size(16.dp),
                                            tint = MaterialTheme.colorScheme.error,
                                        )
                                    }
                                }
                                VoicePickerRow(
                                    label = "  · ${role.name.ifBlank { "角色${idx + 1}" }} 的音色",
                                    hint = "",
                                    voices = allVoices,
                                    selected = role.voice,
                                    onSelect = { v ->
                                        roles = roles.mapIndexed { i, r ->
                                            if (i == idx) r.copy(voice = v) else r
                                        }
                                    },
                                )
                            }

                            GhostPill(
                                text = "+ 添加角色",
                                onClick = {
                                    roles = roles + RoleDraft(name = "角色${roles.size + 1}")
                                },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        } else {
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
                        }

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
            item { GlassSection("3 · AI 改写服务") }
            item {
                GlassPanel {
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
                            GhostPill(
                                text = "保存 Key",
                                onClick = {
                                    scope.launch {
                                        app.repo.saveLlmConfig(st.llm, llmKey)
                                    }
                                },
                                modifier = Modifier.weight(1f),
                            )
                            GhostPill(
                                text = "服务设置",
                                onClick = { nav.navigate("llm") },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }

            // ---- 生成 ----
            item { GlassSection("4 · 生成") }
            item {
                GlassPanel(padding = 18, corner = 22) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                "AI 自动选情绪",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                            )
                            Spacer(Modifier.height(3.dp))
                            Text(
                                "每句台词按内容判断情绪，如提问用自然、讲解用严肃",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        androidx.compose.material3.Switch(
                            checked = autoEmotion,
                            onCheckedChange = { autoEmotion = it },
                        )
                    }
                    if (autoEmotion) {
                        Spacer(Modifier.height(10.dp))
                        Text(
                            "厂商不支持原生情绪参数时，会自动转成风格指令；都不支持则忽略。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val canGenerate = !running && sourceText.length > 50 && llmKey.isNotBlank() &&
                            if (multiMode) {
                                narratorVoice != null && roles.any { it.voice != null && it.name.isNotBlank() }
                            } else {
                                voiceA != null && voiceB != null
                            }

                    BlackPill(
                        text = if (running) "生成中…" else "开始生成对话",
                        enabled = canGenerate,
                        loading = running,
                        onClick = {
                            scope.launch {
                                runCatching {
                                    app.repo.saveLlmConfig(st.llm, llmKey)
                                    val project = if (multiMode) {
                                        val narrator = narratorVoice ?: return@launch
                                        val speakerList = mutableListOf<DialogueSpeaker>()
                                        speakerList += DialogueSpeaker(
                                            name = "旁白",
                                            configId = narrator.configId,
                                            voiceId = narrator.voiceId,
                                            isNarrator = true,
                                        )
                                        roles.forEach { r ->
                                            val v = r.voice ?: return@forEach
                                            if (r.name.isBlank()) return@forEach
                                            speakerList += DialogueSpeaker(
                                                name = r.name.trim(),
                                                configId = v.configId,
                                                voiceId = v.voiceId,
                                            )
                                        }
                                        com.yg.aitthub.tts.dialogue.DialogueGenerator.newMultiProject(
                                            title = fileName.ifBlank { "对话" },
                                            sourceText = sourceText,
                                            speakers = speakerList,
                                            autoEmotion = autoEmotion,
                                        )
                                    } else {
                                        val a = voiceA ?: return@launch
                                        val b = voiceB ?: return@launch
                                        com.yg.aitthub.tts.dialogue.DialogueGenerator.newProject(
                                            title = fileName.ifBlank { "对话" },
                                            sourceText = sourceText,
                                            configA = a.configId, voiceA = a.voiceId,
                                            configB = b.configId, voiceB = b.voiceId,
                                            autoEmotion = autoEmotion,
                                        )
                                    }
                                    gen.generate(
                                        project = project,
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
                item { GlassSection("5 · 播放") }
                item {
                    GlassPanel {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            BlackPill(
                                text = if (playing) "暂停" else "播放",
                                onClick = {
                                    val audio = result ?: return@BlackPill
                                    if (playing) {
                                        player.pause(); playing = false; paused = true
                                    } else if (paused && !player.isPlaying) {
                                        // 暂停后继续，从当前位置播
                                        player.resume(); playing = true; paused = false
                                    } else {
                                        runCatching {
                                            player.play(
                                                com.yg.aitthub.tts.core.TtsAudio(audio, "audio/wav")
                                            ) {
                                                playing = false
                                                bgm.fadeOutAndStop()
                                            }
                                            playing = true
                                            paused = false
                                            // 启动背景音乐（仅在开启且池非空时）
                                            val m = app.repo.bgmSnapshot()
                                            if (m.config.enabled && m.tracks.isNotEmpty()) {
                                                bgm.startAsBgm(
                                                    tracks = m.tracks,
                                                    mode = m.config.mode,
                                                    volume = m.config.bgmVolume,
                                                )
                                            }
                                        }
                                    }
                                },
                                modifier = Modifier.weight(1f),
                            )
                            IconButton(onClick = {
                                player.stop(); playing = false; paused = false
                                bgm.fadeOutAndStop()
                            }) {
                                Icon(Icons.Filled.Stop, "停止")
                            }
                        }
                    }
                }
            }

            // ---- 脚本预览 ----
            if (script.isNotEmpty()) {
                item { GlassSection("脚本预览 · ${script.size} 句") }
                itemsIndexed(script) { i, line ->
                    DialogueLineRow(line, i)
                }
            }

            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun VoicePickerRow(
    label: String,
    hint: String,
    voices: List<VoiceRecord>,
    selected: VoiceRecord?,
    onSelect: (VoiceRecord) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    var search by remember { mutableStateOf("") }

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
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                placeholder = { Text("搜索音色名称 / Voice ID") },
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                singleLine = true,
                leadingIcon = {
                    Icon(androidx.compose.material.icons.Icons.Filled.Search, null, Modifier.size(16.dp))
                },
                textStyle = MaterialTheme.typography.bodySmall,
            )
            androidx.compose.foundation.layout.FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.padding(top = 8.dp),
            ) {
                val matches = voices.filter { v ->
                    search.isBlank() || v.name.contains(search, true) ||
                            v.voiceId.contains(search, true) ||
                            v.tags.any { it.contains(search, true) }
                }
                matches.take(60).forEach { v ->
                    FilterChip(
                        selected = selected?.id == v.id,
                        onClick = { onSelect(v); expanded = false; search = "" },
                        label = { Text(v.name, style = MaterialTheme.typography.labelSmall) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        ),
                    )
                }
            }
            val matchesSize = voices.filter { v ->
                search.isBlank() || v.name.contains(search, true) ||
                        v.voiceId.contains(search, true) ||
                        v.tags.any { it.contains(search, true) }
            }.size
            if (matchesSize > 60) {
                Text(
                    "仅显示前 60 个，输入关键词缩小范围",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
        androidx.compose.material3.TextButton(onClick = { expanded = !expanded }) {
            Text(if (expanded) "收起" else "选择音色", style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
private fun DialogueLineRow(line: DialogueLine, index: Int) {
    val isNarrator = line.speaker == "旁白" || line.speaker == "A"
    Row(
        Modifier
            .fillMaxWidth()
            .background(
                if (isNarrator) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                else Color.Transparent,
                RoundedCornerShape(10.dp),
            )
            .padding(10.dp),
    ) {
        Box(
            Modifier
                .background(
                    if (isNarrator) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary,
                    RoundedCornerShape(8.dp),
                )
                .padding(horizontal = 8.dp, vertical = 4.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                line.speaker,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onPrimary,
                maxLines = 1,
            )
        }
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            // 情绪标签：AI 判断的结果，一眼能看到
            val emo = com.yg.aitthub.tts.core.Emotion.fromKey(line.emotionKey)
            if (emo != null) {
                Box(
                    Modifier
                        .background(
                            MaterialTheme.colorScheme.secondary.copy(alpha = 0.14f),
                            RoundedCornerShape(6.dp),
                        )
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                ) {
                    Text(
                        emo.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary,
                    )
                }
                Spacer(Modifier.height(4.dp))
            }
            Text(
                line.text,
                    style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}
