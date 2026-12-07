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
import androidx.compose.foundation.lazy.itemsIndexed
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
import com.yg.aitthub.data.io.MusicImporter
import com.yg.aitthub.data.model.PlayMode
import com.yg.aitthub.ui.components.BlackPill
import com.yg.aitthub.ui.components.GhostPill
import com.yg.aitthub.ui.components.GlassPanel
import com.yg.aitthub.ui.components.GlassSection
import com.yg.aitthub.ui.components.GlowBackground
import com.yg.aitthub.ui.components.StaggerIn
import com.yg.aitthub.ui.rememberMainViewModel
import com.yg.aitthub.ui.theme.GlowBlue
import com.yg.aitthub.ui.theme.GlowCyan
import com.yg.aitthub.ui.theme.GlowViolet
import com.yg.aitthub.ui.theme.MonoStyle
import kotlinx.coroutines.launch

/**
 * 背景音乐 —— 主功能页。
 *
 * 页面按功能层级组织：
 * 1. 背景音乐总开关与音量（这是核心功能）
 * 2. 曲库：为背景音乐提供素材（这是功能的一个方面）
 * 3. 独立播放控制：试听曲库里的歌
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BgmScreen(nav: NavController) {
    val ctx = LocalContext.current
    val app = ctx.applicationContext as com.yg.aitthub.App
    val vm = rememberMainViewModel()
    val st by vm.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()

    val player = remember { MusicPlayer(ctx) }
    val current by player.current.collectAsStateWithLifecycle()
    val playing by player.playing.collectAsStateWithLifecycle()
    val progress by player.progress.collectAsStateWithLifecycle()

    DisposableEffect(Unit) {
        onDispose { player.release() }
    }

    val library = st.bgm
    var mode by remember { mutableStateOf(library.config.mode) }
    var bgmEnabled by remember { mutableStateOf(library.config.enabled) }
    var bgmVolume by remember { mutableStateOf(library.config.bgmVolume) }

    // 文件选择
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
        GlowBackground()

        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 100.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // 顶栏
            item {
                StaggerIn(0) {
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
                        GhostPill(
                            text = "添加",
                            height = 36,
                            onClick = { picker.launch(MusicImporter.MIME_FILTER) },
                        )
                    }
                }
            }

            // 背景音乐
            item {
                StaggerIn(3) {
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
                                checked = bgmEnabled,
                                onCheckedChange = {
                                    bgmEnabled = it
                                    scope.launch {
                                        app.repo.saveBgm(
                                            library.config.copy(enabled = it, modeKey = mode.key)
                                        )
                                    }
                                },
                            )
                        }

                        if (bgmEnabled) {
                            Spacer(Modifier.height(12.dp))
                            Text(
                                "背景音量 ${(bgmVolume * 100).toInt()}%",
                                style = MaterialTheme.typography.bodySmall,
                            )
                            Slider(
                                value = bgmVolume,
                                onValueChange = { bgmVolume = it },
                                valueRange = 0f..1f,
                                onValueChangeFinished = {
                                    scope.launch {
                                        app.repo.saveBgm(
                                            library.config.copy(bgmVolume = bgmVolume, modeKey = mode.key)
                                        )
                                    }
                                },
                                colors = SliderDefaults.colors(
                                    thumbColor = MaterialTheme.colorScheme.primary,
                                    activeTrackColor = MaterialTheme.colorScheme.primary,
                                    inactiveTrackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f),
                                ),
                            )
                            Text(
                                "系统 TTS 引擎朗读时音频由系统播放，无法混音。背景音乐只在「音乐池播放」与「对话播讲」时生效。",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            // 播放器
            item {
                StaggerIn(1) {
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
            }

            // 曲目列表
            item { GlassSection("曲库素材 · ${library.tracks.size} 首") }

            if (library.tracks.isEmpty()) {
                item {
                    StaggerIn(4) {
                        GlassPanel(padding = 24, corner = 22) {
                            Text(
                                "曲库是空的",
                                style = MaterialTheme.typography.titleMedium,
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                "从本地添加音频素材\n支持 mp3 / m4a / flac / wav / ogg",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            } else {
                itemsIndexed(library.tracks, key = { _, t -> t.id }) { i, track ->
                    StaggerIn(i + 4) {
                        val isCurrent = current?.id == track.id
                        GlassPanel(
                            onClick = {
                                player.playPool(library.tracks, mode, startAt = i, volume = 0.8f)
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
                                IconButton(
                                    onClick = { scope.launch { app.repo.removeTrack(track.id) } },
                                    modifier = Modifier.size(34.dp),
                                ) {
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
            }

            if (library.tracks.isNotEmpty()) {
                item {
                    StaggerIn(20) {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            BlackPill(
                                text = "全部播放",
                                onClick = {
                                    player.playPool(library.tracks, mode, volume = 0.8f)
                                },
                                modifier = Modifier.weight(1f),
                            )
                            GhostPill(
                                text = "清空",
                                onClick = {
                                    player.stop()
                                    scope.launch { app.repo.clearTracks() }
                                },
                            )
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(20.dp)) }
        }
    }
}

private fun trackColor(name: String): Color {
    val palette = listOf(GlowViolet, GlowBlue, GlowCyan, Color(0xFFF4C5A8), Color(0xFFC8B8E0))
    val h = name.hashCode().let { if (it < 0) -it else it }
    return palette[h % palette.size]
}
