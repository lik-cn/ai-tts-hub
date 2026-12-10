package com.yg.aitthub.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.yg.aitthub.App
import com.yg.aitthub.audio.PreviewPlayer
import com.yg.aitthub.data.io.TextImporter
import com.yg.aitthub.ui.components.AppScreenScaffold
import com.yg.aitthub.ui.components.GlassSection
import kotlinx.coroutines.launch

/**
 * 对话播讲页 —— 骨架 + 编排。
 *
 * 流程：导入/粘贴文本 → 选两个音色 → 配 AI 服务 → 生成 → 播放/导出
 *
 * 状态与六个区块拆到 [DialogueSections.kt]（[DialogueUiState] 与各 Section），
 * 本文件只负责：持有状态、收集 Flow、载角色池、组织 LazyColumn 顺序。
 * 生成触发条件、五段流程顺序、BGM 已混入的事实与 AI 不改写原文的提示词均未改动。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DialogueScreen(nav: NavController) {
    val ctx = LocalContext.current
    val app = ctx.applicationContext as App
    val st by app.repo.state.collectAsStateWithLifecycle(initialValue = app.repo.state.value)
    val gen = remember { app.dialogue }
    val progress by gen.progress.collectAsStateWithLifecycle()
    val script by gen.script.collectAsStateWithLifecycle()
    val result by gen.result.collectAsStateWithLifecycle()
    // 生成态来自 Generator 的显式 StateFlow，不再用 stage.contains("生成") 四段字符串推断。
    val running by gen.isRunning.collectAsStateWithLifecycle()

    val player = remember { PreviewPlayer(ctx.cacheDir) }
    // 播放状态直接来自播放器，避免两套真相
    val playing by player.isPlayingFlow.collectAsStateWithLifecycle()

    DisposableEffect(Unit) {
        onDispose { player.stop() }
    }

    val scope = rememberCoroutineScope()

    var ui by remember {
        mutableStateOf(DialogueUiState(llmKey = app.repo.llmKey()))
    }
    val allVoices = st.voices

    // 从选中的角色池载入设定
    fun loadFromPool() {
        val poolId = st.selectedRolePoolId ?: return
        val pool = st.rolePools.firstOrNull { it.id == poolId } ?: return
        fun findVoice(configId: String, voiceId: String) =
            allVoices.firstOrNull { it.configId == configId && it.voiceId == voiceId }
        ui = ui.copy(
            narratorVoice = findVoice(pool.narrator.configId, pool.narrator.voiceId),
            roles = pool.roles.map { r ->
                RoleDraft(
                    name = r.name,
                    voice = findVoice(r.configId, r.voiceId),
                )
            },
            isMultiSpeakerMode = true,
        )
    }

    // 进入页面时自动载入选中的角色池
    LaunchedEffect(st.selectedRolePoolId) {
        if (st.selectedRolePoolId != null) loadFromPool()
    }

    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    TextImporter.import(ctx, uri)
                }.onSuccess { r ->
                    ui = ui.copy(
                        sourceText = r.text,
                        fileName = "${r.sourceName} · ${r.charCount} 字 · ${r.encoding}",
                    )
                }.onFailure { e ->
                    ui = ui.copy(fileName = "导入失败：${e.message}")
                }
            }
        }
    }

    AppScreenScaffold(
        title = "对话播讲",
        subtitle = "两个音色，把文字讲成对谈",
        onBack = { player.stop(); nav.popBackStack() },
    ) { pad ->
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = pad,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // ---- 1 · 内容 ----
            item { GlassSection("1 · 内容") }
            item {
                ContentCard(
                    ui = ui,
                    onPickFile = {
                        picker.launch(arrayOf("text/plain", "text/markdown", "text/html", "application/epub+zip"))
                    },
                    onSourceTextChange = { text -> ui = ui.copy(sourceText = text) },
                )
            }

            // ---- 2 · 说话人 ----
            item { GlassSection("2 · 说话人") }
            item {
                SpeakerCard(
                    ui = ui,
                    allVoices = allVoices,
                    rolePoolCount = st.rolePools.size,
                    onManagePool = { nav.navigate("rolepools") },
                    onChange = { transform -> ui = transform(ui) },
                )
            }

            // ---- 3 · AI 服务 ----
            item { GlassSection("3 · AI 改写服务") }
            item {
                LlmCard(
                    ui = ui,
                    llm = st.llm,
                    app = app,
                    scope = scope,
                    onOpenSettings = { nav.navigate("llm") },
                    onChange = { transform -> ui = transform(ui) },
                )
            }

            // ---- 4 · 生成 ----
            item { GlassSection("4 · 生成") }
            item {
                AutoEmotionCard(
                    ui = ui,
                    onChange = { transform -> ui = transform(ui) },
                )
            }
            item {
                GenerateCard(
                    ui = ui,
                    running = running,
                    progress = progress,
                    gen = gen,
                    llm = st.llm,
                    app = app,
                    scope = scope,
                    onChange = { transform -> ui = transform(ui) },
                )
            }

            // ---- 5 · 播放 ----
            if (ui.hasAudio || result != null) {
                item { GlassSection("5 · 播放") }
                item {
                    PlaybackCard(
                        result = result,
                        playing = playing,
                        ui = ui,
                        player = player,
                        onChange = { transform -> ui = transform(ui) },
                    )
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
