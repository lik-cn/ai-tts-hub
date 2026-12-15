package com.yg.aitthub.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.yg.aitthub.data.io.MusicImporter
import com.yg.aitthub.data.io.SoundPackImporter
import com.yg.aitthub.data.model.SoundEffect
import com.yg.aitthub.data.model.SoundEffectV2
import com.yg.aitthub.ui.components.AppScreenContentPadding
import com.yg.aitthub.ui.components.GhostPill
import com.yg.aitthub.ui.components.GlassField
import com.yg.aitthub.ui.components.GlassPanel
import com.yg.aitthub.ui.components.GlowBackground
import com.yg.aitthub.ui.theme.GlowCyan
import kotlinx.coroutines.launch
import java.util.UUID

/** 音效池面板的可保存状态。 */
internal class SoundPanelState(
    val query: MutableState<String>,
    val category: MutableState<String>,
    val editingId: MutableState<String>,
    val editName: MutableState<String>,
    val editCategory: MutableState<String>,
    val editTags: MutableState<String>,
    val editHint: MutableState<String>,
    val editingV2: MutableState<Boolean>,
)

@Composable
internal fun rememberSoundPanelState(): SoundPanelState {
    val query = rememberSaveable { mutableStateOf("") }
    val category = rememberSaveable { mutableStateOf("") }
    val editingId = rememberSaveable { mutableStateOf("") }
    val editName = rememberSaveable { mutableStateOf("") }
    val editCategory = rememberSaveable { mutableStateOf("") }
    val editTags = rememberSaveable { mutableStateOf("") }
    val editHint = rememberSaveable { mutableStateOf("") }
    val editingV2 = rememberSaveable { mutableStateOf(false) }
    return remember(query, category, editingId, editName, editCategory, editTags, editHint, editingV2) {
        SoundPanelState(query, category, editingId, editName, editCategory, editTags, editHint, editingV2)
    }
}

/**
 * 音效库 —— 独立路由入口，签名保持不变。
 */
@Composable
fun SoundLibraryScreen(nav: NavController) {
    val ctx = LocalContext.current
    val app = ctx.applicationContext as com.yg.aitthub.App
    val state = rememberSoundPanelState()
    SoundPanel(nav, embedded = false, state = state)
}

/**
 * 音效池内容。
 *
 * embedded=true 时供素材页内嵌：不画标题/返回键与动态背景，保留搜索、分类、导入、试听、
 * 重命名、标签、AI 备注、删除；V2 字段经 repo 双写 API 保存，不碰仓储内部。
 */
@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
internal fun SoundPanel(nav: NavController, embedded: Boolean, state: SoundPanelState) {
    val ctx = LocalContext.current
    val app = ctx.applicationContext as com.yg.aitthub.App
    val st by app.repo.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            scope.launch {
                val tracks = MusicImporter.import(ctx, uris)
                val imported = tracks.map { t ->
                    SoundEffect(
                        id = UUID.randomUUID().toString(),
                        uri = t.uri,
                        name = t.title,
                        category = "导入音效",
                        durationMs = t.durationMs,
                        sizeBytes = t.sizeBytes,
                    )
                }
                app.repo.replaceSoundEffects(app.repo.stateSnapshot().soundEffects + imported)
            }
        }
    }

    val packPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                try {
                    val result = SoundPackImporter.import(ctx, uri)
                    app.repo.replaceSoundEffects(
                        app.repo.stateSnapshot().soundEffects + result.effects
                    )
                    snackbarHostState.showSnackbar(
                        "已导入 ${result.total} 个音效" + if (result.skipped > 0) "，跳过 ${result.skipped}" else ""
                    )
                } catch (e: Exception) {
                    snackbarHostState.showSnackbar("导入失败：${e.message}")
                }
            }
        }
    }

    val player = remember { android.media.MediaPlayer() }
    var playingId by remember { mutableStateOf<String?>(null) }
    DisposableEffect(Unit) {
        onDispose { runCatching { player.release() } }
    }

    val effects = st.soundEffects
    val effectV2 = st.soundPool.associateBy { it.id }
    val categories = effects.mapNotNull { it.category }.distinct().sorted()
    val filtered = effects.filter { e ->
        (state.query.value.isBlank() || e.name.contains(state.query.value, true) ||
                (e.category?.contains(state.query.value, true) == true)) &&
                (state.category.value.isEmpty() || e.category == state.category.value)
    }

    fun stopPlayback() {
        runCatching { if (player.isPlaying) player.stop() }
        runCatching { player.reset() }
        playingId = null
    }

    fun play(effect: SoundEffect) {
        if (playingId == effect.id) {
            stopPlayback()
            return
        }
        stopPlayback()
        runCatching {
            val sourceUri = if (effect.uri.startsWith("/")) {
                android.net.Uri.fromFile(java.io.File(effect.uri))
            } else {
                android.net.Uri.parse(effect.uri)
            }
            player.setDataSource(ctx, sourceUri)
            player.setOnCompletionListener { playingId = null }
            player.setOnErrorListener { _, _, _ -> stopPlayback(); true }
            player.prepareAsync()
            player.setOnPreparedListener { it.start() }
            playingId = effect.id
        }
    }

    Box(Modifier.fillMaxSize()) {
        if (!embedded) GlowBackground()

        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = AppScreenContentPadding,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (!embedded) {
                item {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { nav.popBackStack() }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回")
                        }
                        Column(Modifier.weight(1f)) {
                            Text("音效库", style = MaterialTheme.typography.titleLarge)
                            Text(
                                "${effects.size} 个音效 · 本地文件",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GhostPill(
                        text = "导入文件",
                        height = 40,
                        onClick = { picker.launch(MusicImporter.MIME_FILTER) },
                        modifier = Modifier.weight(1f),
                    )
                    GhostPill(
                        text = "导入音效包",
                        height = 40,
                        onClick = {
                            packPicker.launch(arrayOf("application/zip", "application/x-zip-compressed", "*/*"))
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            item {
                GlassField(
                    value = state.query.value,
                    onValueChange = { state.query.value = it },
                    placeholder = "搜索音效名称/分类/标签",
                )
            }

            if (categories.isNotEmpty()) {
                item {
                    androidx.compose.foundation.layout.FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        FilterChip(
                            selected = state.category.value.isEmpty(),
                            onClick = { state.category.value = "" },
                            label = { Text("全部", style = MaterialTheme.typography.labelSmall) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.secondary.copy(alpha = 0.18f),
                            ),
                        )
                        categories.forEach { cat ->
                            FilterChip(
                                selected = state.category.value == cat,
                                onClick = {
                                    state.category.value = if (state.category.value == cat) "" else cat
                                },
                                label = {
                                    Text(
                                        cat,
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.secondary.copy(alpha = 0.18f),
                                ),
                            )
                        }
                    }
                }
            }

            if (effects.isEmpty()) {
                item {
                    GlassPanel(padding = 24, corner = 22) {
                        Text("音效池是空的", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "点「导入文件」添加单个音频，或点「导入音效包」批量导入 MultiTTS zip",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            } else if (filtered.isEmpty()) {
                item {
                    GlassPanel(padding = 24, corner = 22) {
                        Text("没有匹配的音效", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "换个关键词，或点「全部」清除分类筛选",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            } else {
                items(filtered, key = { it.id }) { effect ->
                    val v2 = effectV2[effect.id]
                    val meta = listOfNotNull(
                        effect.category,
                        v2?.tags?.takeIf { it.isNotEmpty() }?.joinToString(" / "),
                        effect.durationMs.takeIf { it > 0 }?.let {
                            "${it / 1000}s"
                        },
                        MusicImporter.formatSize(effect.sizeBytes).takeIf { it.isNotBlank() },
                    ).joinToString(" · ")
                    GlassPanel(padding = 12, corner = 18) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                Modifier
                                    .size(38.dp)
                                    .background(GlowCyan.copy(alpha = 0.22f), CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    if (playingId == effect.id) Icons.Filled.Stop else Icons.Filled.PlayArrow,
                                    null,
                                    Modifier.size(18.dp),
                                    tint = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    effect.name,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    meta,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            IconButton(onClick = { play(effect) }) {
                                Icon(
                                    if (playingId == effect.id) Icons.Filled.Stop else Icons.Filled.PlayArrow,
                                    if (playingId == effect.id) "停止" else "播放",
                                    Modifier.size(20.dp),
                                )
                            }
                            IconButton(onClick = {
                                state.editingId.value = effect.id
                                state.editingV2.value = false
                                state.editName.value = effect.name
                                state.editCategory.value = effect.category ?: ""
                                state.editTags.value = v2?.tags?.joinToString(" / ") ?: ""
                                state.editHint.value = v2?.aiHint ?: ""
                            }) { Text("编辑", style = MaterialTheme.typography.labelSmall) }
                            IconButton(onClick = {
                                if (playingId == effect.id) stopPlayback()
                                scope.launch {
                                    app.repo.removeSoundEffect(effect.id)
                                    app.repo.removeSoundEffectV2(effect.id)
                                }
                            }) {
                                Icon(
                                    Icons.Filled.Delete, "删除",
                                    Modifier.size(16.dp),
                                    tint = MaterialTheme.colorScheme.error,
                                )
                            }
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(20.dp)) }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier.align(Alignment.BottomCenter),
        )
    }

    if (state.editingId.value.isNotBlank()) {
        val effect = effects.firstOrNull { it.id == state.editingId.value }
        if (effect != null) {
            AlertDialog(
                shape = MaterialTheme.shapes.large,
                onDismissRequest = { state.editingId.value = "" },
                title = { Text("编辑音效") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        GlassField(
                            value = state.editName.value,
                            onValueChange = { state.editName.value = it },
                            placeholder = "音效名称",
                            label = "名称",
                        )
                        GlassField(
                            value = state.editCategory.value,
                            onValueChange = { state.editCategory.value = it },
                            placeholder = "如：天气 / 打斗 / 环境",
                            label = "分类",
                        )
                        GlassField(
                            value = state.editTags.value,
                            onValueChange = { state.editTags.value = it },
                            placeholder = "用 / 分隔多个标签",
                            label = "标签",
                        )
                        GlassField(
                            value = state.editHint.value,
                            onValueChange = { state.editHint.value = it },
                            placeholder = "告诉 AI 什么场景适合用它",
                            label = "AI 挑选备注",
                        )
                        TextButton(onClick = { state.editingV2.value = !state.editingV2.value }) {
                            Text(if (state.editingV2.value) "编辑 V2 元数据" else "编辑基础信息")
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        val name = state.editName.value.trim().ifBlank { effect.name }
                        val cat = state.editCategory.value.trim().ifBlank { effect.category }
                        scope.launch {
                            app.repo.updateSoundEffect(effect.copy(name = name, category = cat))
                            val base = st.soundPool.firstOrNull { it.id == effect.id }
                                ?: SoundEffectV2(
                                    id = effect.id,
                                    name = name,
                                    category = cat ?: "未分类",
                                    uri = effect.uri,
                                    durationMs = effect.durationMs,
                                    sizeBytes = effect.sizeBytes,
                                )
                            app.repo.upsertSoundEffectV2(
                                base.copy(
                                    name = name,
                                    category = cat ?: "未分类",
                                    tags = state.editTags.value.split("/")
                                        .map { it.trim() }.filter { it.isNotEmpty() },
                                    aiHint = state.editHint.value.trim(),
                                )
                            )
                            state.editingId.value = ""
                        }
                    }) { Text("保存") }
                },
                dismissButton = {
                    TextButton(onClick = { state.editingId.value = "" }) { Text("取消") }
                },
            )
        }
    }
}
