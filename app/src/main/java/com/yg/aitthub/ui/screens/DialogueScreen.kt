package com.yg.aitthub.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.yg.aitthub.data.model.NarrationMode
import com.yg.aitthub.ui.StudioViewModel
import com.yg.aitthub.ui.components.ExperienceSurface
import com.yg.aitthub.ui.components.ExperienceAlertDialog as AlertDialog
import com.yg.aitthub.ui.components.LocalStudioBottomInset
import com.yg.aitthub.ui.components.GlassSection
import com.yg.aitthub.ui.navigateTab
import com.yg.aitthub.ui.rememberMainViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DialogueScreen(nav: NavController, model: StudioViewModel) {
    val state by model.studio.collectAsStateWithLifecycle()
    val progress by model.progress.collectAsStateWithLifecycle()
    val settings by rememberMainViewModel().state.collectAsStateWithLifecycle()
    val draft = state.draft
    val chapter = state.chapters.getOrNull(state.selectedChapter)
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) model.importText(uri)
    }
    var showChapters by remember { mutableStateOf(false) }
    var showMusic by remember { mutableStateOf(false) }
    var showSource by remember { mutableStateOf(false) }
    var confirmCancel by remember { mutableStateOf(false) }
    LaunchedEffect(settings.selectedRolePoolId, state.importing, state.producing) {
        settings.selectedRolePoolId?.let(model::applyRolePool)
    }

    val voicesReady = when (draft.mode) {
        NarrationMode.SINGLE -> draft.narratorVoice != null
        NarrationMode.DUO -> draft.voiceA != null && draft.voiceB != null
        NarrationMode.MULTI -> draft.narratorVoice != null && draft.roles.any { it.voice != null && it.name.isNotBlank() }
    }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            Modifier.widthIn(max = 720.dp).fillMaxSize(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 22.dp, bottom = 22.dp + LocalStudioBottomInset.current),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item("heading") {
                Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    Text("制作", style = MaterialTheme.typography.displaySmall, modifier = Modifier.semantics { heading() })
                    Text(if (state.configuring) "第 2 步 / 配置演播" else "第 1 步 / 确认原文",
                        color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
                    Text("每章保存为一条音频。AI 只负责安排演播，不改写正文。", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (!state.configuring) {
                item("source") {
                    ContentCard(draft, onPickFile = {
                        if (!state.importing) picker.launch(arrayOf("text/plain", "text/markdown", "text/html", "application/epub+zip"))
                    }, onSourceTextChange = { text -> model.edit { it.copy(sourceText = text) } })
                }
                if (state.importing) item("importing") { LinearProgressIndicator(Modifier.fillMaxWidth()) }
                item("configure") {
                    Button(onClick = model::configure, enabled = draft.sourceText.isNotBlank() && !state.importing,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text("确认原文并配置演播") }
                }
            } else if (state.producing) {
                item("running") {
                    ExperienceSurface(Modifier.fillMaxWidth(), corner = 22.dp) {
                        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text(state.activeTitle, style = MaterialTheme.typography.titleLarge)
                            Text(progress.stage.ifBlank { "正在准备" })
                            if (progress.total > 0) {
                                LinearProgressIndicator(progress = { progress.fraction }, modifier = Modifier.fillMaxWidth())
                                Text("${progress.current.coerceIn(0, progress.total)} / ${progress.total}", style = MaterialTheme.typography.labelMedium)
                            } else LinearProgressIndicator(Modifier.fillMaxWidth())
                            if (progress.detail.isNotBlank()) Text(progress.detail, style = MaterialTheme.typography.bodySmall)
                            OutlinedButton(onClick = { confirmCancel = true }) { Text("取消制作") }
                        }
                    }
                }
            } else {
                item("chapter") {
                    ExperienceSurface(Modifier.fillMaxWidth(), corner = 20.dp) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("制作章节", style = MaterialTheme.typography.titleMedium)
                            OutlinedButton(onClick = { showChapters = true }, modifier = Modifier.fillMaxWidth()) {
                                Text(chapter?.title ?: "选择章节", Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Icon(Icons.Default.ExpandMore, null)
                            }
                            Text("共 ${state.chapters.size} 章 · 当前 ${chapter?.text?.length ?: 0} 字", style = MaterialTheme.typography.bodySmall)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TextButton(onClick = model::editSource) { Text("修改导入内容") }
                                TextButton(onClick = { showSource = true }, enabled = chapter != null) { Text("核对本章") }
                            }
                        }
                    }
                }
                item("cast-label") { GlassSection("演播人员") }
                item("cast") { SpeakerCard(draft, settings.voices, settings.rolePools.size, { nav.navigate("rolepools") }, model::edit) }
                if (settings.voices.isEmpty()) item("add-voices") { OutlinedButton(onClick = { nav.navigate("api") }) { Text("配置语音接口") } }
                if (draft.mode == NarrationMode.SINGLE) item("single-ai") {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("使用 AI 编排情绪与音效", Modifier.weight(1f))
                        Switch(checked = draft.singleWithAi, onCheckedChange = { enabled -> model.edit { it.copy(singleWithAi = enabled) } })
                    }
                }
                if (draft.mode != NarrationMode.SINGLE || draft.singleWithAi) item("arrange") {
                    Text("本章分段后将发送给 ${settings.llm.model} 编排，语音由所选音色的接口合成。", style = MaterialTheme.typography.bodySmall)
                    AutoEmotionCard(draft, model::edit)
                }
                item("soundtrack") {
                    ExperienceSurface(Modifier.fillMaxWidth(), corner = 20.dp) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("本章配乐", style = MaterialTheme.typography.titleMedium)
                            Text("仅使用你选的音乐。开启 AI 编排后可自动匹配音效。", style = MaterialTheme.typography.bodySmall)
                            OutlinedButton(onClick = { showMusic = true }, modifier = Modifier.fillMaxWidth()) {
                                Text(settings.bgm.tracks.firstOrNull { it.id == draft.bgmId }?.title ?: "不使用配乐",
                                    Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Icon(Icons.Default.ExpandMore, null)
                            }
                            if (settings.bgm.tracks.isEmpty()) TextButton(onClick = { nav.navigate("bgm") }) { Text("导入音乐") }
                        }
                    }
                }
                if (state.completed) item("completed") {
                    FilledTonalButton(onClick = { nav.navigateTab("products") }, modifier = Modifier.fillMaxWidth()) { Text("制作完成 · 打开成品库") }
                } else item("generate") {
                    Button(onClick = model::start, enabled = voicesReady && chapter != null, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                        Text("制作本章")
                    }
                }
                item("llm") { TextButton(onClick = { nav.navigate("llm") }) { Text("AI 编排设置") } }
            }
        }
    }
    if (showChapters) StudioChoice("选择章节", state.chapters.mapIndexed { i, it -> "${i + 1}. ${it.title}" }, { showChapters = false }) {
        model.selectChapter(it); showChapters = false
    }
    if (showMusic) StudioChoice("选择本章配乐", listOf("不使用配乐") + settings.bgm.tracks.map { it.title }, { showMusic = false }) {
        val id = settings.bgm.tracks.getOrNull(it - 1)?.id
        model.edit { draft -> draft.copy(bgmId = id) }; showMusic = false
    }
    if (showSource && chapter != null) AlertDialog(onDismissRequest = { showSource = false }, title = { Text(chapter.title) },
        text = { Text(chapter.text, Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState())) },
        confirmButton = { TextButton(onClick = { showSource = false }) { Text("关闭") } })
    if (confirmCancel) AlertDialog(onDismissRequest = { confirmCancel = false }, title = { Text("取消本章制作？") },
        text = { Text("草稿会保留。已经发出的语音请求可能已产生费用。") },
        confirmButton = { TextButton(onClick = { model.cancel(); confirmCancel = false }) { Text("取消制作") } },
        dismissButton = { TextButton(onClick = { confirmCancel = false }) { Text("继续制作") } })
    state.error?.let { error ->
        AlertDialog(onDismissRequest = model::dismissError, title = { Text("操作未完成") },
            text = { Text(error, Modifier.heightIn(max = 280.dp).verticalScroll(rememberScrollState())) },
            confirmButton = { TextButton(onClick = model::dismissError) { Text("返回修改") } },
            dismissButton = if (state.configuring) ({ TextButton(onClick = { model.dismissError(); nav.navigate("llm") }) { Text("编排设置") } }) else null)
    }
}

@Composable
private fun StudioChoice(title: String, labels: List<String>, dismiss: () -> Unit, choose: (Int) -> Unit) {
    AlertDialog(onDismissRequest = dismiss, title = { Text(title) }, text = {
        Column(Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState())) {
            labels.forEachIndexed { index, label ->
                TextButton(onClick = { choose(index) }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                    Text(label, Modifier.fillMaxWidth(), maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }, confirmButton = { TextButton(onClick = dismiss) { Text("关闭") } })
}
