package com.yg.aitthub.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.yg.aitthub.audio.PreviewPlayer
import com.yg.aitthub.data.model.VoiceSettings
import com.yg.aitthub.tts.ProviderRegistry
import com.yg.aitthub.ui.EmptyState
import com.yg.aitthub.ui.components.ParamSlider
import com.yg.aitthub.ui.components.GlassPanel
import com.yg.aitthub.ui.components.GlassSection
import com.yg.aitthub.ui.components.SoundWave
import com.yg.aitthub.ui.components.StaggerIn
import com.yg.aitthub.ui.components.UnsupportedNote
import com.yg.aitthub.ui.rememberMainViewModel

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PreviewScreen(nav: NavController) {
    val vm = rememberMainViewModel()
    val busy by vm.previewBusy.collectAsStateWithLifecycle()
    val ctx = LocalContext.current
    val app = ctx.applicationContext as com.yg.aitthub.App

    val player = remember { PreviewPlayer(ctx.cacheDir) }
    // 直接观察播放器内部状态，避免「界面变量」和「播放器实际状态」两套真相
    val playing by player.isPlayingFlow.collectAsStateWithLifecycle()
    val preparing by player.isPreparingFlow.collectAsStateWithLifecycle()
    var hasAudio by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        onDispose { player.stop() }
    }

    val activeCtx = com.yg.aitthub.ui.rememberActiveContext()
    val config = activeCtx.config
    val voice = activeCtx.voice

    if (config == null || voice == null) {
        EmptyState("请先选择 API 与音色")
        return
    }

    val caps = ProviderRegistry.require(config.providerId).capabilities
    val saved = activeCtx.settings

    var text by remember {
        mutableStateOf("这是一段测试文本。你可以听出不同的语气与节奏，确认效果后再让阅读软件调用。")
    }
    var speed by remember(voice.voiceId) { mutableStateOf(saved?.speed ?: 1.0f) }
    // 不勾「独立调整」时语速由全局值决定，这里必须跟着全局走，
    // 否则预览页拖滑块改的是看不见的 speed，听感毫无变化。
    var independent by remember(voice.voiceId) {
        mutableStateOf(saved?.independentSpeed ?: false)
    }
    var globalSpeed by remember(config.id) { mutableStateOf(config.globalSpeed) }
    var pitch by remember(voice.voiceId) { mutableStateOf(saved?.pitch ?: 1.0f) }
    var volume by remember(voice.voiceId) { mutableStateOf(saved?.volume ?: 0.5f) }
    var emotion by remember(voice.voiceId) { mutableStateOf(saved?.emotionOrNull()) }
    var intensity by remember(voice.voiceId) { mutableStateOf(saved?.emotionIntensity ?: 0.5f) }
    var instructions by remember(voice.voiceId) { mutableStateOf(saved?.instructions ?: "") }
    val extras = saved?.extras ?: emptyMap()

    fun settings() = VoiceSettings(
        configId = config.id,
        voiceId = voice.voiceId,
        speed = speed,
        independentSpeed = independent,
        pitch = pitch,
        volume = volume,
        emotionKey = emotion?.key,
        emotionIntensity = if (caps.emotionIntensity) intensity else null,
        instructions = instructions.takeIf { it.isNotBlank() },
        extras = extras,
    )

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("试听中心", style = MaterialTheme.typography.titleLarge) },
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
            modifier = Modifier.padding(pad).fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // 播放器卡片
            item {
                StaggerIn(0) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .background(
                                MaterialTheme.colorScheme.surface,
                                RoundedCornerShape(16.dp),
                            )
                            .border(
                                1.dp,
                                MaterialTheme.colorScheme.outline,
                                RoundedCornerShape(16.dp),
                            )
                            .padding(20.dp),
                    ) {
                        Column {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        voice.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Medium,
                                    )
                                    Text(
                                        "${ProviderRegistry.require(config.providerId).displayName} · ${config.model}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                // 播放中的声波
                                AnimatedVisibility(
                                    visible = playing,
                                    enter = fadeIn(tween(180)) + scaleIn(tween(180)),
                                    exit = fadeOut(tween(140)) + scaleOut(tween(140)),
                                ) {
                                    SoundWave(
                                        color = MaterialTheme.colorScheme.primary,
                                        active = true,
                                        barCount = 5,
                                        barWidth = 3.dp,
                                        maxHeight = 26.dp,
                                    )
                                }
                            }

                            Spacer(Modifier.height(14.dp))

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Button(
                                    onClick = {
                                        if (busy) {
                                            vm.cancelPreview()
                                            return@Button
                                        }
                                        vm.preview(config, voice, settings(), text) { audio ->
                                            // playing 由 PreviewPlayer 的 StateFlow 驱动，
                                            // 这里不再手动维护，避免「界面状态」与「播放器状态」两套真相
                                            player.play(audio) { hasAudio = false }
                                            hasAudio = true
                                        }
                                    },
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(9999.dp),
                                ) {
                                    if (busy) {
                                        CircularProgressIndicator(
                                            Modifier.size(15.dp),
                                            strokeWidth = 2.dp,
                                            color = MaterialTheme.colorScheme.onPrimary,
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text("取消")
                                    } else {
                                        Icon(Icons.Filled.PlayArrow, null, Modifier.size(18.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text(if (hasAudio) "重新试听" else "试听")
                                    }
                                }

                                FilledTonalIconButton(
                                    onClick = {
                                        if (playing) player.pause()
                                        else if (hasAudio) player.resume()
                                    },
                                    // 准备中不允许点，否则 resume 打在未 prepared 的实例上
                                    enabled = hasAudio && !preparing,
                                    shape = CircleShape,
                                ) {
                                    if (preparing) {
                                        CircularProgressIndicator(
                                            Modifier.size(16.dp),
                                            strokeWidth = 2.dp,
                                        )
                                    } else {
                                        Icon(
                                            if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                            "暂停/继续",
                                            Modifier.size(18.dp),
                                        )
                                    }
                                }

                                FilledTonalIconButton(
                                    onClick = {
                                        player.stop()
                                        hasAudio = false   // 释放后禁止再 resume，否则崩溃
                                    },
                                    enabled = hasAudio,
                                    shape = CircleShape,
                                ) {
                                    Icon(Icons.Filled.Stop, "停止", Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }

            // 文本输入
            item {
                StaggerIn(1) {
                    OutlinedTextField(
                        value = text,
                        onValueChange = { text = it },
                        label = { Text("测试文本") },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 3,
                        supportingText = { Text("${text.length} 字") },
                    )
                }
            }

            // 参数
            item { StaggerIn(2) { GlassSection("快速调参") } }
            item {
                StaggerIn(3) {
                    GlassPanel {
                        if (caps.speed) {
                            ParamSlider(
                                label = if (independent) "语速（独立）" else "语速（全局）",
                                value = if (independent) speed else globalSpeed,
                                range = caps.speedRange,
                                display = String.format(
                                    "%.2fx",
                                    if (independent) speed else globalSpeed,
                                ),
                                onChange = {
                                    if (independent) speed = it else globalSpeed = it
                                },
                                onChangeFinished = {
                                    if (!independent) {
                                        app.repo.setGlobalSpeed(config.id, globalSpeed)
                                    }
                                },
                            )
                        }
                        if (caps.emotions != null) {
                            Text(
                                "情绪",
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            Spacer(Modifier.height(4.dp))
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                caps.emotions.forEach { e ->
                                    FilterChip(
                                        selected = emotion == e,
                                        onClick = { emotion = if (emotion == e) null else e },
                                        label = {
                                            Text(e.label, style = MaterialTheme.typography.labelMedium)
                                        },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                        ),
                                    )
                                }
                            }
                            if (caps.emotionIntensity) {
                                Spacer(Modifier.height(6.dp))
                                ParamSlider(
                                    label = "情绪强度",
                                    value = intensity,
                                    range = 0f..1f,
                                    display = "${(intensity * 100).toInt()}%",
                                    onChange = { intensity = it },
                                )
                            }
                        } else {
                            UnsupportedNote("该厂商不支持情绪控制。")
                        }
                        if (caps.instructions) {
                            Spacer(Modifier.height(8.dp))
                            OutlinedTextField(
                                value = instructions,
                                onValueChange = { instructions = it },
                                label = { Text("风格指令（可选）") },
                                modifier = Modifier.fillMaxWidth(),
                                minLines = 2,
                            )
                        }
                    }
                }
            }

            item {
                StaggerIn(4) {
                    Text(
                        "试听会真实调用所选 API 并产生费用，不走缓存。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            item {
                StaggerIn(5) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            shape = androidx.compose.foundation.shape.RoundedCornerShape(9999.dp),
                            onClick = { vm.saveSettings(settings()) },
                            modifier = Modifier.weight(1f),
                        ) { Text("设为默认") }
                        Button(
                            shape = androidx.compose.foundation.shape.RoundedCornerShape(9999.dp),
                            onClick = { nav.navigate("server") },
                            modifier = Modifier.weight(1f),
                        ) { Text("去配 Legado") }
                    }
                }
            }

            item { Spacer(Modifier.height(20.dp)) }
        }
    }
}
