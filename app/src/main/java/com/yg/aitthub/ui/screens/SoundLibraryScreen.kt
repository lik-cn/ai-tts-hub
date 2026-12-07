package com.yg.aitthub.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.yg.aitthub.data.model.SoundEffect
import com.yg.aitthub.ui.components.GhostPill
import com.yg.aitthub.ui.components.GlassField
import com.yg.aitthub.ui.components.GlassPanel
import com.yg.aitthub.ui.components.GlowBackground
import com.yg.aitthub.ui.components.StaggerIn
import com.yg.aitthub.ui.rememberMainViewModel
import com.yg.aitthub.ui.theme.GlowCyan
import com.yg.aitthub.ui.theme.GlowViolet
import kotlinx.coroutines.launch
import java.util.UUID

/**
 * 音效库：本地音频文件导入。
 *
 * 不再从 MultiTTS 转发器拉取音效——那些音效靠特殊信号触发，
 * 通过 /forward 传文本只会得到朗读，没法用。
 * 现在直接导入本地音频文件，用 MediaPlayer 播放。
 * 试听、朗读、对话播讲里都能用。
 */
@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun SoundLibraryScreen(nav: NavController) {
    val ctx = LocalContext.current
    val app = ctx.applicationContext as com.yg.aitthub.App
    val vm = rememberMainViewModel()
    val st by app.repo.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()

    // 文件选择：音频文件
    // 单个音频文件导入
    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            scope.launch {
                val tracks = com.yg.aitthub.data.io.MusicImporter.import(ctx, uris)
                val effects = tracks.map { t ->
                    SoundEffect(
                        id = UUID.randomUUID().toString(),
                        uri = t.uri,
                        name = t.title,
                        category = "导入音效",
                        durationMs = t.durationMs,
                        sizeBytes = t.sizeBytes,
                    )
                }
                effects.forEach { app.repo.addSoundEffect(it) }
            }
        }
    }

    // zip 音效包批量导入
    val packPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    val result = com.yg.aitthub.data.io.SoundPackImporter.import(ctx, uri)
                    result.effects.forEach { app.repo.addSoundEffect(it) }
                    result
                }.onSuccess { result ->
                    android.widget.Toast.makeText(
                        ctx,
                        "已导入 ${result.total} 个音效" + if (result.skipped > 0) "，跳过 ${result.skipped}" else "",
                        android.widget.Toast.LENGTH_SHORT,
                    ).show()
                }.onFailure { e ->
                    android.widget.Toast.makeText(
                        ctx, "导入失败：${e.message}", android.widget.Toast.LENGTH_SHORT,
                    ).show()
                }
            }
        }
    }

    val player = remember { android.media.MediaPlayer() }
    var playingId by remember { mutableStateOf<String?>(null) }
    DisposableEffect(Unit) {
        onDispose { runCatching { player.release() } }
    }

    var query by remember { mutableStateOf("") }
    var categoryFilter by remember { mutableStateOf<String?>(null) }
    var editingCategory by remember { mutableStateOf<SoundEffect?>(null) }
    var categoryInput by remember { mutableStateOf("") }

    val effects = st.soundEffects
    val categories = effects.mapNotNull { it.category }.distinct().sorted()

    val filtered = effects.filter { e ->
        (query.isBlank() || e.name.contains(query, true) ||
                (e.category?.contains(query, true) == true)) &&
                (categoryFilter == null || e.category == categoryFilter)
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
            // 先设监听再 start，避免极短音效的竞态
            player.setOnCompletionListener { playingId = null }
            player.setOnErrorListener { _, _, _ -> stopPlayback(); true }
            // 异步准备，避免阻塞主线程
            player.prepareAsync()
            player.setOnPreparedListener { it.start() }
            playingId = effect.id
        }
    }

    Box(Modifier.fillMaxSize()) {
        GlowBackground()

        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 100.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                StaggerIn(0) {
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
                        IconButton(onClick = {
                            packPicker.launch(arrayOf("application/zip", "application/x-zip-compressed", "*/*"))
                        }) {
                            Text("包", style = MaterialTheme.typography.labelSmall)
                        }
                        IconButton(onClick = {
                            picker.launch(com.yg.aitthub.data.io.MusicImporter.MIME_FILTER)
                        }) {
                            Icon(Icons.Filled.Add, "导入音效")
                        }
                    }
                }
            }

            item {
                StaggerIn(1) {
                    GlassPanel(padding = 16, corner = 20) {
                        Text(
                            "导入本地音频文件作为音效。可用于试听、朗读和对话播讲。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            item {
                GlassField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = "搜索音效名称/分类",
                )
            }

            if (categories.size > 1) {
                item {
                    androidx.compose.foundation.layout.FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        FilterChip(
                            selected = categoryFilter == null,
                            onClick = { categoryFilter = null },
                            label = { Text("全部", style = MaterialTheme.typography.labelSmall) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.secondary.copy(alpha = 0.18f),
                            ),
                        )
                        categories.take(10).forEach { cat ->
                            FilterChip(
                                selected = categoryFilter == cat,
                                onClick = { categoryFilter = if (categoryFilter == cat) null else cat },
                                label = { Text(cat, style = MaterialTheme.typography.labelSmall) },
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
                        Text("音效库是空的", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "右上角 + 导入单个音频，或点「包」批量导入 MultiTTS 音效 zip",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            } else {
                items(filtered, key = { it.id }) { effect ->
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
                                )
                                Text(
                                    listOfNotNull(
                                        effect.category,
                                        com.yg.aitthub.data.io.MusicImporter.formatSize(effect.sizeBytes).takeIf { it.isNotBlank() },
                                    ).joinToString(" · "),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                                editingCategory = effect
                                categoryInput = effect.category ?: ""
                            }) {
                                Text("分类", style = MaterialTheme.typography.labelSmall)
                            }
                            IconButton(onClick = {
                                if (playingId == effect.id) stopPlayback()
                                scope.launch { app.repo.removeSoundEffect(effect.id) }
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
    }

    editingCategory?.let { effect ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { editingCategory = null },
            title = { Text("设置分类") },
            text = {
                GlassField(
                    value = categoryInput,
                    onValueChange = { categoryInput = it },
                    placeholder = "如：天气 / 打斗 / 环境",
                    label = "分类名",
                )
            },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = {
                    scope.launch {
                        app.repo.updateSoundEffect(effect.copy(category = categoryInput.trim().takeIf { it.isNotBlank() }))
                        editingCategory = null
                    }
                }) { Text("保存") }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(onClick = { editingCategory = null }) { Text("取消") }
            },
        )
    }
}
