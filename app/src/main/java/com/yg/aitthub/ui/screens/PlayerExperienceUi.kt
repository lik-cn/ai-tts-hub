package com.yg.aitthub.ui.screens

import android.media.AudioManager
import android.content.Context
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.yg.aitthub.data.model.*
import com.yg.aitthub.ui.components.BookCover
import com.yg.aitthub.ui.components.ExperienceSurface
import com.yg.aitthub.ui.components.ExperienceAlertDialog as AlertDialog
import com.yg.aitthub.ui.theme.*

@Composable
internal fun PlayerDisplay(title: String, text: String, height: Dp, playing: Boolean, config: PlayerExperience,
    compact: Boolean = false) {
    val reduce = LocalReduceMotion.current || !config.motionEnabled || LocalExperience.current.lowPowerEffects
    val profile = LocalExperienceMotion.current
    when (config.coverMode) {
        CoverMode.LYRICS -> ReadingSurface(text, height, config.lyricsMode)
        CoverMode.VINYL -> VinylCover(title, height, playing && !reduce)
        else -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Crossfade(title, animationSpec = tween(if (reduce) 0 else profile.cover), label = "artwork") {
                BookCover(it, Modifier.size(height).clip(MaterialTheme.shapes.large))
            }
            if (config.coverMode == CoverMode.VISUALIZER && !compact) Text("当前音频未提供频谱数据，已显示封面", style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
        }
    }
}

@Composable
internal fun ReadingSurface(text: String, height: Dp, mode: LyricsMode) {
    ExperienceSurface(Modifier.fillMaxWidth().height(height), inset = true) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(if (mode == LyricsMode.KARAOKE) "无逐字时间戳 · 静态原文" else "无同步时间戳 · 手动阅读",
                style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(text.ifBlank { "这段音频没有附带原文。" },
                style = if (mode == LyricsMode.FOCUS) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface)
        }
    }
}

@Composable
private fun VinylCover(title: String, diameter: Dp, active: Boolean) {
    val owner = LocalLifecycleOwner.current
    var visible by remember(owner) { mutableStateOf(owner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) }
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, _ -> visible = owner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED) }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
    var angle by remember { mutableFloatStateOf(0f) }
    val speed by animateFloatAsState(if (active && visible) 1f else 0f, tween(LocalExperienceMotion.current.cover), label = "vinylSpeed")
    val currentSpeed by rememberUpdatedState(speed)
    LaunchedEffect(active, visible) {
        if (!visible) return@LaunchedEffect
        var last = withFrameNanos { it }
        do {
            withFrameNanos { now ->
                angle = (angle + ((now - last) / 1_000_000_000f) * 36f * currentSpeed) % 360f
                last = now
            }
        } while (active || currentSpeed > .001f)
    }
    Box(Modifier.size(diameter).graphicsLayer { rotationZ = angle }.clip(CircleShape).background(Color(0xFF202126)), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            repeat(18) { i -> drawCircle(Color.White.copy(alpha = .045f), size.minDimension * (.22f + i * .015f), style = Stroke(1.dp.toPx())) }
        }
        BookCover(title, Modifier.size(diameter * .38f).clip(CircleShape))
        Box(Modifier.size(8.dp).clip(CircleShape).background(MaterialTheme.colorScheme.background))
    }
}

@Composable
internal fun PlayerExperienceDialog(applied: PlayerExperience, dismiss: () -> Unit, apply: (PlayerExperience) -> Unit) {
    var draft by remember(applied) { mutableStateOf(applied) }
    AlertDialog(onDismissRequest = dismiss, title = { Text("播放器外观") }, text = {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("布局与封面可独立选择，不影响播放。")
            Text("布局", style = MaterialTheme.typography.titleSmall)
            PlayerLayout.entries.forEach { v -> FilterChip(draft.layout == v, { draft = draft.copy(layout = v) }, label = { Text(v.label) }) }
            Text("封面模式", style = MaterialTheme.typography.titleSmall)
            CoverMode.entries.forEach { v -> FilterChip(draft.coverMode == v, { draft = draft.copy(coverMode = v) }, label = { Text(v.label) }) }
            Text("原文显示", style = MaterialTheme.typography.titleSmall)
            LyricsMode.entries.forEach { v -> FilterChip(draft.lyricsMode == v, { draft = draft.copy(lyricsMode = v) }, label = { Text(v.label) }) }
            Text("当前原文无时间戳，所有阅读模式均为静态降级。", style = MaterialTheme.typography.bodySmall)
            Row(verticalAlignment = Alignment.CenterVertically) { Text("封面氛围", Modifier.weight(1f)); Switch(draft.albumAmbientEnabled, { draft = draft.copy(albumAmbientEnabled = it) }) }
            Row(verticalAlignment = Alignment.CenterVertically) { Text("阅读氛围背景", Modifier.weight(1f)); Switch(draft.dynamicLyricsBackgroundEnabled, { draft = draft.copy(dynamicLyricsBackgroundEnabled = it) }) }
            Text("背景强度", style = MaterialTheme.typography.titleSmall)
            BackgroundIntensity.entries.forEach { v -> FilterChip(draft.backgroundIntensity == v, { draft = draft.copy(backgroundIntensity = v) }, label = { Text(v.label) }) }
            Row(verticalAlignment = Alignment.CenterVertically) { Text("播放动效", Modifier.weight(1f)); Switch(draft.motionEnabled, { draft = draft.copy(motionEnabled = it) }) }
            TextButton(onClick = { draft = PlayerExperience() }) { Text("恢复默认") }
        }
    }, confirmButton = { TextButton(onClick = { apply(draft) }) { Text("应用") } },
        dismissButton = { TextButton(onClick = dismiss) { Text("取消") } })
}

@Composable
internal fun MusicVolume() {
    val context = LocalContext.current
    val audio = remember(context) { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
    var volume by remember { mutableFloatStateOf(audio.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat()) }
    Column {
        Text("媒体音量", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Slider(value = volume, onValueChange = { volume = it }, valueRange = 0f..max.toFloat(),
            onValueChangeFinished = { audio.setStreamVolume(AudioManager.STREAM_MUSIC, volume.toInt(), 0) }, modifier = Modifier.fillMaxWidth())
    }
}
