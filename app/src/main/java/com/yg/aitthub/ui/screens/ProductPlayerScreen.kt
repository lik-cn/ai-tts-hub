package com.yg.aitthub.ui.screens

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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.yg.aitthub.App
import com.yg.aitthub.data.model.ProductPlayMode
import com.yg.aitthub.ui.components.LiquidBackdrop
import com.yg.aitthub.ui.theme.MonoStyle
import com.yg.aitthub.util.formatDuration

/**
 * 成品播放器页。
 *
 * 音乐播放器形态：大字标题 + 大播放按钮 + 进度条 + 上一首/下一首。
 * 附加：调速（0.25..3.0）、定时（固定档 + 自定义）、播放模式。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProductPlayerScreen(nav: NavController) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val app = ctx.applicationContext as App
    val player = app.productPlayer

    val current by player.current.collectAsStateWithLifecycle()
    val playing by player.playing.collectAsStateWithLifecycle()
    val preparing by player.preparing.collectAsStateWithLifecycle()
    val progress by player.progress.collectAsStateWithLifecycle()
    val position by player.positionMs.collectAsStateWithLifecycle()
    val duration by player.durationMs.collectAsStateWithLifecycle()
    val speed by player.speed.collectAsStateWithLifecycle()
    val mode by player.mode.collectAsStateWithLifecycle()
    val sleep by player.sleepRemaining.collectAsStateWithLifecycle()

    var showSleep by remember { mutableStateOf(false) }
    var customMinutes by remember { mutableStateOf("") }
    // 速度草稿：拖动时只动它，松手才提交给播放器。
    // 外部（播放器）速度变化时同步回来，避免显示与实际脱节。
    var speedDraft by remember(speed) { mutableStateOf(speed) }
    // 进度草稿：拖动时由手指驱动，松手才回落到播放器的真实进度。
    // 否则 seek 后 StateFlow 立刻回推 progress，滑块会被拽回去、抖动。
    var progressDraft by remember { mutableStateOf<Float?>(null) }
    val shownProgress = progressDraft ?: progress

    Box(Modifier.fillMaxSize()) {
        LiquidBackdrop()

        Column(
            Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp, vertical = 16.dp),
        ) {
            // 顶栏
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                androidx.compose.material3.IconButton(onClick = { nav.popBackStack() }) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回")
                }
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("正在播放", style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(onClick = { showSleep = true }) {
                    Icon(
                        Icons.Filled.Timer,
                        "定时",
                        tint = if (sleep > 0) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Spacer(Modifier.height(32.dp))

            // 封面占位：声波圆
            Box(
                Modifier
                    .size(180.dp)
                    .align(Alignment.CenterHorizontally)
                    .clip(RoundedCornerShape(36.dp))
                    .background(MaterialTheme.colorScheme.secondary.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                com.yg.aitthub.ui.components.SoundWave(
                    color = MaterialTheme.colorScheme.secondary,
                    active = playing,
                    barCount = 7,
                    barWidth = 5.dp,
                    maxHeight = 64.dp,
                )
            }

            Spacer(Modifier.height(28.dp))

            // 标题
            Text(
                current?.title ?: "未选择成品",
                style = MaterialTheme.typography.headlineMedium,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
                maxLines = 2,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                current?.voiceName?.takeIf { it.isNotBlank() } ?: "AI TTS Hub",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )

            Spacer(Modifier.height(24.dp))

            // 进度条
            Slider(
                value = shownProgress,
                onValueChange = {
                    progressDraft = it
                    player.seekTo(it)
                },
                onValueChangeFinished = { progressDraft = null },
                modifier = Modifier.fillMaxWidth(),
                colors = SliderDefaults.colors(
                    thumbColor = MaterialTheme.colorScheme.primary,
                    activeTrackColor = MaterialTheme.colorScheme.primary,
                    inactiveTrackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f),
                ),
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(formatDuration(position), style = MonoStyle)
                Text(formatDuration(duration), style = MonoStyle)
            }

            Spacer(Modifier.height(16.dp))

            // 主控制：上一首 / 播放 / 下一首
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = { player.previous() }, modifier = Modifier.size(56.dp)) {
                    Icon(Icons.Filled.SkipPrevious, "上一首", Modifier.size(32.dp))
                }
                Spacer(Modifier.width(20.dp))
                Box(
                    Modifier
                        .size(72.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary),
                    contentAlignment = Alignment.Center,
                ) {
                    if (preparing) {
                        CircularProgressIndicator(
                            Modifier.size(30.dp),
                            color = MaterialTheme.colorScheme.onPrimary,
                            strokeWidth = 3.dp,
                        )
                    } else {
                        IconButton(onClick = { player.toggle() }) {
                            Icon(
                                if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                if (playing) "暂停" else "播放",
                                Modifier.size(38.dp),
                                tint = MaterialTheme.colorScheme.onPrimary,
                            )
                        }
                    }
                }
                Spacer(Modifier.width(20.dp))
                IconButton(onClick = { player.next() }, modifier = Modifier.size(56.dp)) {
                    Icon(Icons.Filled.SkipNext, "下一首", Modifier.size(32.dp))
                }
            }

            Spacer(Modifier.height(16.dp))

            // 模式行：播放模式 + 停止
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = {
                    val next = when (mode) {
                        ProductPlayMode.SEQUENCE -> ProductPlayMode.RANDOM
                        ProductPlayMode.RANDOM -> ProductPlayMode.SINGLE
                        ProductPlayMode.SINGLE -> ProductPlayMode.SEQUENCE
                    }
                    player.setMode(next)
                }) {
                    Icon(
                        when (mode) {
                            ProductPlayMode.SEQUENCE -> Icons.Filled.Repeat
                            ProductPlayMode.RANDOM -> Icons.Filled.Shuffle
                            ProductPlayMode.SINGLE -> Icons.Filled.RepeatOne
                        },
                        mode.label,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
                Text(mode.label, style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.width(24.dp))
                IconButton(onClick = { player.stop() }) {
                    Icon(Icons.Filled.Stop, "停止")
                }
            }

            Spacer(Modifier.height(20.dp))

            // 调速
            Text("播放速度 · ${String.format("%.2f", speedDraft)}x",
                style = MaterialTheme.typography.titleSmall)
            Slider(
                value = speedDraft,
                // 拖动过程只更新本地显示，松手才真正变速：
                // setSpeed 会重跑整段 PCM 的 WSOLA，拖动时每帧调用会瞬间堆积
                // 多个几百万采样的 DSP 任务，直接把 App 拖崩。
                onValueChange = { speedDraft = it },
                onValueChangeFinished = { player.setSpeed(speedDraft) },
                valueRange = 0.25f..3.0f,
                modifier = Modifier.fillMaxWidth(),
                colors = SliderDefaults.colors(
                    thumbColor = MaterialTheme.colorScheme.secondary,
                    activeTrackColor = MaterialTheme.colorScheme.secondary,
                ),
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("0.25x", style = MonoStyle)
                Text("1.0x", style = MonoStyle)
                Text("3.0x", style = MonoStyle)
            }

            // 定时状态提示
            if (sleep > 0) {
                Spacer(Modifier.height(12.dp))
                Text(
                    "定时关闭：剩余 ${formatDuration(sleep * 1000L)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = TextAlign.Center,
                )
            }
        }
    }

    // 定时弹窗
    if (showSleep) {
        androidx.compose.material3.AlertDialog(
            shape = MaterialTheme.shapes.large,
            onDismissRequest = { showSleep = false },
            title = { Text("定时关闭") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("选择时间，到点自动暂停播放")
                    listOf(15, 30, 45, 60, 90).forEach { min ->
                        FilterChip(
                            selected = sleep == min * 60,
                            onClick = {
                                player.setSleepTimer(min * 60)
                                showSleep = false
                            },
                            label = { Text("$min 分钟") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.secondary.copy(alpha = 0.18f),
                            ),
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        androidx.compose.material3.OutlinedTextField(
                            value = customMinutes,
                            onValueChange = { customMinutes = it.filter { c -> c.isDigit() }.take(3) },
                            label = { Text("自定义（分钟）") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.width(8.dp))
                        androidx.compose.material3.TextButton(onClick = {
                            customMinutes.toIntOrNull()?.let { player.setSleepTimer(it * 60) }
                            showSleep = false
                        }) { Text("确定") }
                    }
                    if (sleep > 0) {
                        TextButton(onClick = {
                            player.setSleepTimer(0)
                            showSleep = false
                        }) { Text("取消定时") }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSleep = false }) { Text("关闭") }
            },
        )
    }
}
