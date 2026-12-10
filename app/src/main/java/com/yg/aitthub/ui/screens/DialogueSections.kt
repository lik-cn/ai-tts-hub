package com.yg.aitthub.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.yg.aitthub.App
import com.yg.aitthub.audio.PreviewPlayer
import com.yg.aitthub.data.model.DialogueLine
import com.yg.aitthub.data.model.DialogueProgress
import com.yg.aitthub.data.model.DialogueSpeaker
import com.yg.aitthub.data.model.LlmConfig
import com.yg.aitthub.data.model.VoiceRecord
import com.yg.aitthub.tts.core.Emotion
import com.yg.aitthub.tts.core.TtsAudio
import com.yg.aitthub.tts.dialogue.DialogueGenerator
import com.yg.aitthub.tts.dialogue.TextChunker
import com.yg.aitthub.ui.components.BlackPill
import com.yg.aitthub.ui.components.GhostPill
import com.yg.aitthub.ui.components.GlassPanel
import com.yg.aitthub.ui.components.filterVoices
import com.yg.aitthub.ui.theme.MonoStyle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import java.util.UUID

/**
 * 对话播讲页的私有子组件与 UI 状态。
 *
 * 从 DialogueScreen.kt 拆出的理由：原单文件 714 行，状态、编排、六个区块和两种
 * 复用行混在一起，任何一处改动都要在几百行里定位。这里按「区块」切开，
 * 每个 Section 只依赖自己的数据与回调，DialogueScreen 退化为骨架 + 编排。
 * 所有文案、流程顺序、生成触发条件与 BGM 事实均逐字保留。
 */

/** 多人对话里一个可编辑角色。提到文件级，避免定义落在 Composable 内部。 */
internal data class RoleDraft(
    val id: String = UUID.randomUUID().toString(),
    val name: String = "",
    val voice: VoiceRecord? = null,
)

/** 对话页全部可变 UI 状态，集中成一份不可变快照。 */
internal data class DialogueUiState(
    val sourceText: String = "",
    val fileName: String = "",
    /** 历史命名 multiMode：true=多人（旁白+角色），false=双人（旧模式）。 */
    val isMultiSpeakerMode: Boolean = true,
    val narratorVoice: VoiceRecord? = null,
    val roles: List<RoleDraft> = listOf(RoleDraft(name = "角色1"), RoleDraft(name = "角色2")),
    val voiceA: VoiceRecord? = null,
    val voiceB: VoiceRecord? = null,
    val llmKey: String = "",
    val autoEmotion: Boolean = true,
    val paused: Boolean = false,
    val hasAudio: Boolean = false,
)

/**
 * 状态更新器：收变换函数而非整份快照。
 * 子组件只需改自己那个字段，不必捕获可能过期的 ui 快照再整体写回。
 */
internal typealias DialogueUiUpdater = (transform: (DialogueUiState) -> DialogueUiState) -> Unit

/** 1 · 内容：导入文件 + 粘贴文本。 */
@Composable
internal fun ContentCard(
    ui: DialogueUiState,
    onPickFile: () -> Unit,
    onSourceTextChange: (String) -> Unit,
) {
    GlassPanel {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GhostPill(
                    text = "导入文件",
                    onClick = onPickFile,
                    modifier = Modifier.weight(1f),
                )
            }
            if (ui.fileName.isNotBlank()) {
                Text(
                    ui.fileName,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            OutlinedTextField(
                value = ui.sourceText,
                onValueChange = onSourceTextChange,
                placeholder = { Text("或者直接粘贴文本…") },
                modifier = Modifier.fillMaxWidth().height(180.dp),
                supportingText = { Text("${ui.sourceText.length} 字") },
            )
        }
    }
}

/** 2 · 说话人：角色池入口、模式切换、旁白/角色/双人音色。 */
@Composable
internal fun SpeakerCard(
    ui: DialogueUiState,
    allVoices: List<VoiceRecord>,
    rolePoolCount: Int,
    onManagePool: () -> Unit,
    onChange: DialogueUiUpdater,
) {
    GlassPanel {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (rolePoolCount > 0) {
                GhostPill(
                    text = "管理角色池（$rolePoolCount 个分组）",
                    onClick = onManagePool,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = ui.isMultiSpeakerMode,
                    onClick = { onChange { it.copy(isMultiSpeakerMode = true) } },
                    label = { Text("多人对话", style = MaterialTheme.typography.labelMedium) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.secondary.copy(alpha = 0.18f),
                    ),
                )
                FilterChip(
                    selected = !ui.isMultiSpeakerMode,
                    onClick = { onChange { it.copy(isMultiSpeakerMode = false) } },
                    label = { Text("双人（旧）", style = MaterialTheme.typography.labelMedium) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.secondary.copy(alpha = 0.18f),
                    ),
                )
            }

            if (ui.isMultiSpeakerMode) {
                Text(
                    "旁白唯一，角色不限数量。你只填名字、选音色，AI 只负责切分与分配，原文一字不改；若检测到改写会自动阻止并重试。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                VoicePickerRow(
                    label = "旁白（叙述/过渡）",
                    hint = "唯一，不可删除",
                    voices = allVoices,
                    selected = ui.narratorVoice,
                    onSelect = { voice -> onChange { it.copy(narratorVoice = voice) } },
                )

                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))

                Text("角色 · ${ui.roles.size}", style = MaterialTheme.typography.titleSmall)
                ui.roles.forEachIndexed { idx, role ->
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        OutlinedTextField(
                            value = role.name,
                            onValueChange = { newName ->
                                onChange { state ->
                                    state.copy(roles = state.roles.mapIndexed { i, r ->
                                        if (i == idx) r.copy(name = newName) else r
                                    })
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
                                onChange { state ->
                                    state.copy(roles = state.roles.filterIndexed { i, _ -> i != idx })
                                }
                            },
                            enabled = ui.roles.size > 1,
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
                        onSelect = { voice ->
                            onChange { state ->
                                state.copy(roles = state.roles.mapIndexed { i, r ->
                                    if (i == idx) r.copy(voice = voice) else r
                                })
                            }
                        },
                    )
                }

                GhostPill(
                    text = "+ 添加角色",
                    onClick = {
                        onChange { state ->
                            state.copy(roles = state.roles + RoleDraft(name = "角色${state.roles.size + 1}"))
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            } else {
                VoicePickerRow(
                    label = "主持人 A",
                    hint = "提问、引导",
                    voices = allVoices,
                    selected = ui.voiceA,
                    onSelect = { voice -> onChange { it.copy(voiceA = voice) } },
                )
                VoicePickerRow(
                    label = "主持人 B",
                    hint = "解答、展开",
                    voices = allVoices,
                    selected = ui.voiceB,
                    onSelect = { voice -> onChange { it.copy(voiceB = voice) } },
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

/** 3 · AI 改写服务：展示服务信息、编辑 Key、保存、跳转设置。 */
@Composable
internal fun LlmCard(
    ui: DialogueUiState,
    llm: LlmConfig,
    app: App,
    scope: CoroutineScope,
    onOpenSettings: () -> Unit,
    onChange: DialogueUiUpdater,
) {
    GlassPanel {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                "${llm.baseUrl}  ·  ${llm.model}",
                style = MonoStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedTextField(
                value = ui.llmKey,
                onValueChange = { value -> onChange { it.copy(llmKey = value) } },
                label = { Text("API Key") },
                placeholder = { Text("sk-…") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                textStyle = MonoStyle,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GhostPill(
                    text = "保存 Key",
                    onClick = { scope.launch { app.repo.saveLlmConfig(llm, ui.llmKey) } },
                    modifier = Modifier.weight(1f),
                )
                GhostPill(
                    text = "服务设置",
                    onClick = onOpenSettings,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

/** 4a · 自动情绪开关。 */
@Composable
internal fun AutoEmotionCard(
    ui: DialogueUiState,
    onChange: DialogueUiUpdater,
) {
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
            Switch(
                checked = ui.autoEmotion,
                onCheckedChange = { enabled -> onChange { it.copy(autoEmotion = enabled) } },
            )
        }
        if (ui.autoEmotion) {
            Spacer(Modifier.height(10.dp))
            Text(
                "厂商不支持原生情绪参数时，会自动转成风格指令；都不支持则忽略。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** 4b · 生成按钮 + 进度。生成触发条件与五段流程编排逐字保留。 */
@Composable
internal fun GenerateCard(
    ui: DialogueUiState,
    running: Boolean,
    progress: DialogueProgress,
    gen: DialogueGenerator,
    llm: LlmConfig,
    app: App,
    scope: CoroutineScope,
    onChange: DialogueUiUpdater,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val canGenerate = !running && ui.sourceText.length > 50 && ui.llmKey.isNotBlank() &&
                if (ui.isMultiSpeakerMode) {
                    ui.narratorVoice != null && ui.roles.any { it.voice != null && it.name.isNotBlank() }
                } else {
                    ui.voiceA != null && ui.voiceB != null
                }

        BlackPill(
            text = if (running) "生成中…" else "开始生成对话",
            enabled = canGenerate,
            loading = running,
            onClick = {
                scope.launch {
                    runCatching {
                        app.repo.saveLlmConfig(llm, ui.llmKey)
                        val project = if (ui.isMultiSpeakerMode) {
                            val narrator = ui.narratorVoice ?: return@launch
                            val speakerList = mutableListOf<DialogueSpeaker>()
                            speakerList += DialogueSpeaker(
                                name = "旁白",
                                configId = narrator.configId,
                                voiceId = narrator.voiceId,
                                isNarrator = true,
                            )
                            ui.roles.forEach { r ->
                                val v = r.voice ?: return@forEach
                                if (r.name.isBlank()) return@forEach
                                speakerList += DialogueSpeaker(
                                    name = r.name.trim(),
                                    configId = v.configId,
                                    voiceId = v.voiceId,
                                )
                            }
                            DialogueGenerator.newMultiProject(
                                title = ui.fileName.ifBlank { "对话" },
                                sourceText = ui.sourceText,
                                speakers = speakerList,
                                autoEmotion = ui.autoEmotion,
                            )
                        } else {
                            val a = ui.voiceA ?: return@launch
                            val b = ui.voiceB ?: return@launch
                            DialogueGenerator.newProject(
                                title = ui.fileName.ifBlank { "对话" },
                                sourceText = ui.sourceText,
                                configA = a.configId, voiceA = a.voiceId,
                                configB = b.configId, voiceB = b.voiceId,
                                autoEmotion = ui.autoEmotion,
                            )
                        }
                        gen.generate(
                            project = project,
                            sourceText = ui.sourceText,
                            llmConfig = llm,
                            llmKey = ui.llmKey,
                        )
                    }.onSuccess { onChange { it.copy(hasAudio = true) } }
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

/** 5 · 播放。BGM 事实注释逐字保留。 */
@Composable
internal fun PlaybackCard(
    result: ByteArray?,
    playing: Boolean,
    ui: DialogueUiState,
    player: PreviewPlayer,
    onChange: DialogueUiUpdater,
) {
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
                        player.pause(); onChange { it.copy(paused = true) }
                    } else if (ui.paused) {
                        // 暂停后继续，从当前位置播
                        player.resume(); onChange { it.copy(paused = false) }
                    } else {
                        // 注意：背景音乐已经在合成阶段混进这条音频（DialogueGenerator
                        // 的 mixBackgroundMusic），这里绝不能再起一个实时播放器，
                        // 否则两套 BGM 叠加 = 几首歌同时响。
                        runCatching {
                            player.play(TtsAudio(audio, "audio/wav")) {
                                onChange { it.copy(paused = false) }
                            }
                            onChange { it.copy(paused = false) }
                        }
                    }
                },
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = { player.stop(); onChange { it.copy(paused = false) } }) {
                Icon(Icons.Filled.Stop, "停止")
            }
        }
    }
}

/** 音色选择行：过滤规则统一走 [filterVoices]，只算一次。 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun VoicePickerRow(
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
                    Icon(Icons.Filled.Search, null, Modifier.size(16.dp))
                },
                textStyle = MaterialTheme.typography.bodySmall,
            )
            val matches = filterVoices(voices, search)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.padding(top = 8.dp),
            ) {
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
            if (matches.size > 60) {
                Text(
                    "仅显示前 60 个，输入关键词缩小范围",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
        TextButton(onClick = { expanded = !expanded }) {
            Text(if (expanded) "收起" else "选择音色", style = MaterialTheme.typography.labelMedium)
        }
    }
}

/** 脚本预览单行：情绪标签 + 实际会念的内容。 */
@Composable
internal fun DialogueLineRow(line: DialogueLine, index: Int) {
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
            val emo = Emotion.fromKey(line.emotionKey)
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
            // 显示实际会念的内容：引导语在合成前会被擦掉，预览也照实显示
            Text(
                TextChunker.stripLeadIns(line.text).trim().ifEmpty { line.text },
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}
