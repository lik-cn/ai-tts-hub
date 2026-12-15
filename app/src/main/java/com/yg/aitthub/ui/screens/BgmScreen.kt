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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.yg.aitthub.audio.MusicPlayer
import com.yg.aitthub.data.io.MusicImporter
import com.yg.aitthub.data.model.BgmConfig
import com.yg.aitthub.data.model.PlayMode
import com.yg.aitthub.ui.components.AppScreenContentPadding
import com.yg.aitthub.ui.components.BlackPill
import com.yg.aitthub.ui.components.GhostPill
import com.yg.aitthub.ui.components.GlassField
import com.yg.aitthub.ui.components.GlassPanel
import com.yg.aitthub.ui.components.GlassSection
import com.yg.aitthub.ui.components.GlowBackground
import com.yg.aitthub.ui.theme.GlowBlue
import com.yg.aitthub.ui.theme.GlowCyan
import com.yg.aitthub.ui.theme.GlowViolet
import com.yg.aitthub.ui.theme.MonoStyle
import kotlinx.coroutines.launch

/** 音乐池面板的可保存状态：切换素材页分段时不丢。 */
internal class BgmPanelState(
    val modeKey: MutableState<String>,
    val enabled: MutableState<Boolean>,
    val volume: MutableState<Float>,
    val fadeMs: MutableState<Int>,
    val repeat: MutableState<Int>,
    val renamingId: MutableState<String>,
    val renameInput: MutableState<String>,
)

@Composable
internal fun rememberBgmPanelState(base: BgmConfig): BgmPanelState {
    val modeKey = rememberSaveable { mutableStateOf(base.modeKey) }
    val enabled = rememberSaveable { mutableStateOf(base.enabled) }
    val volume = rememberSaveable { mutableStateOf(base.bgmVolume) }
    val fadeMs = rememberSaveable { mutableStateOf(base.fadeMs) }
    val repeat = rememberSaveable { mutableStateOf(base.singleRepeat) }
    val renamingId = rememberSaveable { mutableStateOf("") }
    val renameInput = rememberSaveable { mutableStateOf("") }
    return remember(modeKey, enabled, volume, fadeMs, repeat, renamingId, renameInput) {
        BgmPanelState(modeKey, enabled, volume, fadeMs, repeat, renamingId, renameInput)
    }
}

/**
 * 背景音乐 —— 独立路由入口，签名保持不变。
 */
@Composable
fun BgmScreen(nav: NavController) {
    val ctx = LocalContext.current
    val app = ctx.applicationContext as com.yg.aitthub.App
    val st by app.repo.state.collectAsStateWithLifecycle()
    val panelState = rememberBgmPanelState(st.bgm.config)
    BgmPanel(nav, embedded = false, state = panelState)
}

/**
 * 音乐池内容。
 *
 * embedded=true 时供素材页内嵌：不画标题/返回键与动态背景，主界面已处理系统栏。
 * embedded=false 时保留独立 bgm 路由的完整页面外观。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BgmPanel(nav: NavController, embedded: Boolean, state: BgmPanelState) {
    val ctx = LocalContext.current
    val app = ctx.applicationContext as com.yg.aitthub.App
    val st by app.repo.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()

    val player = remember { MusicPlayer(ctx) }
    val current by player.current.collectAsStateWithLifecycle()
    val playing by player.playing.collectAsStateWithLifecycle()
    val progress by player.progress.collectAsStateWithLifecycle()

    DisposableEffect(Unit) {
        onDispose { player.release() }
    }

    val library = st.bgm
    val mode = PlayMode.fromKey(state.modeKey.value)

    fun persistConfig() {
        scope.launch {
            app.repo.saveBgm(
                library.config.copy(
                    enabled = state.enabled.value,
                    bgmVolume = state.volume.value,
                    modeKey = state.modeKey.value,
                    fadeMs = state.fadeMs.value.coerceIn(0, 5000),
                    singleRepeat = state.repeat.value.coerceIn(0, 99),
                )
            )
        }
    }

    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            scope.launch {
                val tracks = MusicImporter.import(ctx, uris)
                app.repo.addTracks(tracks)
            }
        }
    }

    Box(Modifier.fillMaxSize()) {
        if (!embedded) GlowBackground()

        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = AppScreenContentPadding,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (!embedded) {
                item {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { player.stop(); nav.popBackStack() }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回")
                        }
                        Column(Modifier.weight(1f)) {
                            Text("背景音乐", style = MaterialTheme.typography.titleLarge)
                            Text(
                                "${library.tracks.size} 首素材",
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
                        text = "导入音乐",
                        height = 40,
                        onClick = { picker.launch(MusicImporter.MIME_FILTER) },
                        modifier = Modifier.weight(1f),
                    )
                    BlackPill(
                        text = "全部播放",
                        height = 40,
                        enabled = library.tracks.isNotEmpty(),
                        onClick = { player.playPool(library.tracks, mode, volume = state.volume.value) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            item {
                GlassPanel(padding = 18, corner = 22) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                "朗读时垫背景音乐",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                            )
                            Spacer(Modifier.height(3.dp))
                            Text(
                                "仅在 App 内播放时有效",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = state.enabled.value,
                            onCheckedChange = {
                                state.enabled.value = it
                                persistConfig()
                            },
                        )
                    }

                    Spacer(Modifier.height(12.dp))
                    Text("播放模式", style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        PlayMode.entries.forEach { m ->
                            FilterChip(
                                selected = mode == m,
                                onClick = {
                                    state.modeKey.value = m.key
                                    persistConfig()
                                },
                                label = { Text(m.label, style = MaterialTheme.typography.labelSmall) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.secondary.copy(alpha = 0.18f),
                                ),
                            )
                        }
                    }

                    Spacer(Modifier.height(12.dp))
                    Text(
                        "背景音量 ${(state.volume.value * 100).toInt()}%",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Slider(
                        value = state.volume.value,
                        onValueChange = { state.volume.value = it },
                        valueRange = 0f..1f,
                        onValueChangeFinished = { persistConfig() },
                        colors = SliderDefaults.colors(
                            thumbColor = MaterialTheme.colorScheme.primary,
                            activeTrackColor = MaterialTheme.colorScheme.primary,
                            inactiveTrackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f),
                        ),
                    )

                    Text(
                        "淡入淡出 ${state.fadeMs.value}ms",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Slider(
                        value = state.fadeMs.value.toFloat(),
                        onValueChange = { state.fadeMs.value = it.toInt().coerceIn(0, 5000) },
                        valueRange = 0f..5000f,
                        onValueChangeFinished = { persistConfig() },
                        colors = SliderDefaults.colors(
                            thumbColor = MaterialTheme.colorScheme.primary,
                            activeTrackColor = MaterialTheme.colorScheme.primary,
                            inactiveTrackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f),
                        ),
                    )

                    Spacer(Modifier.height(4.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "单曲循环次数",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(onClick = {
                            state.repeat.value = (state.repeat.value + 1).coerceAtMost(99)
                            persistConfig()
                        }) { Text("＋") }
                        Text(
                            if (state.repeat.value == 0) "无限" else "${state.repeat.value} 次",
                            style = MonoStyle,
                        )
                        IconButton(onClick = {
                            state.repeat.value = (state.repeat.value - 1).coerceAtLeast(0)
                            persistConfig()
                        }) { Text("－") }
                    }

                    Text(
                        "系统 TTS 引擎朗读时音频由系统播放，无法混音。背景音乐只在「音乐池播放」与「对话播讲」时生效。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            item {
                GlassPanel(padding = 20, corner = 26, strong = current != null) {
                    if (current == null) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                Modifier
                                    .size(44.dp)
                                    .background(
                                        GlowViolet.copy(alpha = 0.2f),
                                        RoundedCornerShape(14.dp),
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    Icons.Filled.LibraryMusic, null,
                                    Modifier.size(20.dp),
                                    tint = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    "未在播放",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Medium,
                                )
                                Text(
                                    if (library.tracks.isEmpty()) "先添加音乐文件"
                                    else "点下方曲目开始播放",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    } else {
                        Text(
                            current!!.title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            "${current!!.durationText} · ${MusicImporter.formatSize(current!!.sizeBytes)}",
                            style = MonoStyle,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )

                        Spacer(Modifier.height(12.dp))
                        LinearProgressIndicator(
                            progress = { progress },
                            modifier = Modifier.fillMaxWidth().height(3.dp),
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f),
                        )

                        Spacer(Modifier.height(12.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            IconButton(onClick = { player.previous() }) {
                                Icon(Icons.Filled.SkipPrevious, "上一首")
                            }
                            IconButton(
                                onClick = { player.toggle() },
                                modifier = Modifier
                                    .size(52.dp)
                                    .background(MaterialTheme.colorScheme.primary, CircleShape),
                            ) {
                                Icon(
                                    if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                    if (playing) "暂停" else "播放",
                                    Modifier.size(24.dp),
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                )
                            }
                            IconButton(onClick = { player.next() }) {
                                Icon(Icons.Filled.SkipNext, "下一首")
                            }
                            Spacer(Modifier.weight(1f))
                            IconButton(onClick = { player.stop() }) {
                                Icon(Icons.Filled.Stop, "停止")
                            }
                        }
                    }
                }
            }

            item { GlassSection("曲库素材 · ${library.tracks.size} 首") }

            if (library.tracks.isEmpty()) {
                item {
                    GlassPanel(padding = 24, corner = 22) {
                        Text("曲库是空的", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "点上方「导入音乐」添加本地音频\n支持 mp3 / m4a / flac / wav / ogg",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            } else {
                items(library.tracks, key = { it.id }) { track ->
                    val isCurrent = current?.id == track.id
                    GlassPanel(
                        onClick = {
                            val idx = library.tracks.indexOf(track)
                            player.playPool(
                                library.tracks,
                                mode,
                                startAt = idx,
                                volume = state.volume.value,
                            )
                        },
                        padding = 12,
                        corner = 18,
                        strong = isCurrent,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                Modifier
                                    .size(36.dp)
                                    .background(
                                        trackColor(track.title).copy(alpha = 0.22f),
                                        RoundedCornerShape(11.dp),
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    if (isCurrent && playing) Icons.Filled.Pause
                                    else Icons.Filled.PlayArrow,
                                    null,
                                    Modifier.size(17.dp),
                                    tint = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    track.title,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    listOfNotNull(
                                        track.durationText.takeIf { it != "--:--" },
                                        MusicImporter.formatSize(track.sizeBytes).takeIf { it.isNotBlank() },
                                    ).joinToString(" · "),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            IconButton(onClick = {
                                state.renamingId.value = track.id
                                state.renameInput.value = track.title
                            }) { Text("改名", style = MaterialTheme.typography.labelSmall) }
                            IconButton(onClick = { scope.launch { app.repo.removeTrack(track.id) } }) {
                                Icon(
                                    Icons.Filled.Delete, "移除",
                                    Modifier.size(16.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }

            if (library.tracks.isNotEmpty()) {
                item {
                    GhostPill(
                        text = "清空曲库",
                        height = 40,
                        onClick = {
                            player.stop()
                            scope.launch { app.repo.clearTracks() }
                        },
                    )
                }
            }

            item { Spacer(Modifier.height(20.dp)) }
        }
    }

    val renamingTrack = library.tracks.firstOrNull { it.id == state.renamingId.value }
    if (renamingTrack != null) {
        AlertDialog(
            shape = MaterialTheme.shapes.large,
            onDismissRequest = { state.renamingId.value = "" },
            title = { Text("重命名曲目") },
            text = {
                GlassField(
                    value = state.renameInput.value,
                    onValueChange = { state.renameInput.value = it },
                    placeholder = "曲目标题",
                    label = "标题",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val title = state.renameInput.value.trim().ifBlank { renamingTrack.title }
                    scope.launch {
                        app.repo.renameTrack(renamingTrack.id, title)
                    }
                    state.renamingId.value = ""
                }) { Text("保存") }
            },
            dismissButton = {
                TextButton(onClick = { state.renamingId.value = "" }) { Text("取消") }
            },
        )
    }
}

private fun trackColor(name: String): Color {
    val palette = listOf(GlowViolet, GlowBlue, GlowCyan, Color(0xFFF4C5A8), Color(0xFFC8B8E0))
    val h = name.hashCode().let { if (it < 0) -it else it }
    return palette[h % palette.size]
}
