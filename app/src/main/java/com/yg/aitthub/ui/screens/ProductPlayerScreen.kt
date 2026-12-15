package com.yg.aitthub.ui.screens

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateOffsetAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.yg.aitthub.App
import com.yg.aitthub.audio.ProductPlaybackService
import com.yg.aitthub.audio.ProductPlayer
import com.yg.aitthub.data.model.FinishedAudio
import com.yg.aitthub.data.model.ProductPlayMode
import com.yg.aitthub.ui.components.BookCover
import com.yg.aitthub.ui.components.ParamSlider
import com.yg.aitthub.ui.components.PlayerScrubber
import com.yg.aitthub.ui.theme.LocalReduceMotion
import com.yg.aitthub.ui.theme.Motion
import com.yg.aitthub.util.formatDuration
import kotlin.math.abs

private enum class PlayerPanel { SPEED, TIMER, QUEUE, TEXT }

@Composable
fun ProductPlayerScreen(nav: NavController) {
    val context = LocalContext.current
    val player = (context.applicationContext as App).productPlayer
    val current by player.current.collectAsStateWithLifecycle()
    val playing by player.playing.collectAsStateWithLifecycle()
    val preparing by player.preparing.collectAsStateWithLifecycle()
    val speed by player.speed.collectAsStateWithLifecycle()
    val mode by player.mode.collectAsStateWithLifecycle()
    val sleep by player.sleepRemaining.collectAsStateWithLifecycle()
    val colors = MaterialTheme.colorScheme
    var panel by remember { mutableStateOf<PlayerPanel?>(null) }
    val collapse: () -> Unit = { nav.popBackStack() }
    val track = current
    if (track == null) {
        Column(Modifier.fillMaxSize().background(colors.background),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Text("目前没有播放的成品", style = MaterialTheme.typography.titleMedium)
            TextButton(onClick = collapse) { Text("返回") }
        }
        return
    }
    val queue = remember(track.id, preparing) { player.queueSnapshot() }
    val index = remember(queue, track.id) { queue.indexOfFirst { it.id == track.id } }
    val status = when {
        preparing -> "正在准备"
        playing -> "正在播放"
        else -> "已暂停"
    }
    val scroll = rememberScrollState()
    BoxWithConstraints(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(
        colors.primaryContainer.copy(alpha = .65f), colors.background, colors.background,
    ))), contentAlignment = Alignment.TopCenter) {
        val width = minOf(maxWidth, 520.dp)
        val coverHeight = minOf(width * .94f, maxHeight - 368.dp, 396.dp).coerceAtLeast(132.dp)
        Column(Modifier.width(width).verticalScroll(scroll)
            .padding(horizontal = if (width < 360.dp) 12.dp else 22.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = collapse) { Icon(Icons.Default.KeyboardArrowDown, "收起播放器", Modifier.size(32.dp)) }
                Text(if (index >= 0) "$status   ${index + 1} / ${queue.size}" else status,
                    Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.labelLarge,
                    color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                IconButton(onClick = { panel = PlayerPanel.TIMER }) {
                    Icon(Icons.Default.Timer, "定时关闭", tint = if (sleep > 0) colors.primary else colors.onSurface)
                }
            }
            PlayerArtwork(track.title, coverHeight, queue.size > 1, player, collapse)
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(track.title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold,
                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                    val source = when (track.source) {
                        "dialogue" -> "对话播讲"
                        "preview" -> "试听"
                        else -> "有声书"
                    }
                    Text(listOf(track.voiceName, source).filter { it.isNotBlank() }.joinToString(" · "),
                        style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                IconButton(onClick = { panel = PlayerPanel.TEXT }, enabled = track.text.isNotBlank()) {
                    Icon(Icons.Default.TextSnippet, "查看朗读文本")
                }
            }
            key(track.id, preparing) { PlaybackTimeline(player, preparing) }
            Spacer(Modifier.height(12.dp))
            Transport(player, queue.size > 1, playing, preparing)
            Spacer(Modifier.height(14.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween) {
                IconButton(onClick = {
                    player.setMode(when (mode) {
                        ProductPlayMode.SEQUENCE -> ProductPlayMode.RANDOM
                        ProductPlayMode.RANDOM -> ProductPlayMode.SINGLE
                        ProductPlayMode.SINGLE -> ProductPlayMode.SEQUENCE
                    })
                }) {
                    Icon(when (mode) {
                        ProductPlayMode.SEQUENCE -> Icons.Default.Repeat
                        ProductPlayMode.RANDOM -> Icons.Default.Shuffle
                        ProductPlayMode.SINGLE -> Icons.Default.RepeatOne
                    }, "当前${mode.label}播放，切换播放模式", tint = colors.primary)
                }
                FilledTonalButton(onClick = { panel = PlayerPanel.SPEED }, enabled = !preparing,
                    contentPadding = PaddingValues(horizontal = 14.dp)) { Text("${speed}×") }
                IconButton(onClick = { panel = PlayerPanel.QUEUE }, enabled = queue.isNotEmpty()) {
                    Icon(Icons.Default.QueueMusic, "播放队列，共 ${queue.size} 条")
                }
                IconButton(onClick = {
                    player.stop()
                    ProductPlaybackService.stop(context)
                    collapse()
                }) { Icon(Icons.Default.Stop, "停止播放") }
            }
            if (sleep > 0) {
                TextButton(onClick = { panel = PlayerPanel.TIMER }) { Text("定时关闭 · 剩余 ${formatDuration(sleep * 1000L)}") }
            }
            Spacer(Modifier.height(12.dp))
        }
    }
    val dismiss: () -> Unit = { panel = null }
    when (panel) {
        PlayerPanel.SPEED -> SpeedPanel(speed, preparing, player, dismiss)
        PlayerPanel.TIMER -> TimerPanel(sleep, player, dismiss)
        PlayerPanel.QUEUE -> QueuePanel(queue, index, player, dismiss)
        PlayerPanel.TEXT -> AlertDialog(onDismissRequest = dismiss,
            title = { Text(track.title, maxLines = 2, overflow = TextOverflow.Ellipsis) },
            text = { key(track.id) { Text(track.text, Modifier.verticalScroll(rememberScrollState())) } },
            confirmButton = { TextButton(onClick = dismiss) { Text("完成") } })
        null -> Unit
    }
}

/** 限定手势区域，避免与进度条及工具区争抢。拖动跟手，未越过阈值时无过冲复位。 */
@Composable
private fun PlayerArtwork(title: String, height: Dp, canSkip: Boolean, player: ProductPlayer, collapse: () -> Unit) {
    val reduce = LocalReduceMotion.current
    var drag by remember(title) { mutableStateOf<Offset?>(null) }
    val offset by animateOffsetAsState(
        targetValue = if (reduce) Offset.Zero else drag ?: Offset.Zero,
        animationSpec = if (reduce || drag != null) snap() else Motion.move(), label = "coverDrag",
    )
    Box(Modifier.fillMaxWidth().height(height + 24.dp).pointerInput(title, canSkip) {
        val threshold = 64.dp.toPx()
        detectDragGestures(onDragStart = { drag = Offset.Zero }, onDragCancel = { drag = null },
            onDragEnd = {
                val delta = drag ?: Offset.Zero
                drag = null
                when {
                    delta.y > threshold && delta.y > abs(delta.x) -> collapse()
                    canSkip && abs(delta.x) > threshold && abs(delta.x) > abs(delta.y) ->
                        if (delta.x < 0) player.next() else player.previous()
                }
            }, onDrag = { change, amount ->
                change.consume()
                drag = (drag ?: Offset.Zero) + amount
            })
    }, contentAlignment = Alignment.Center) {
        Crossfade(title, animationSpec = tween(if (reduce) 0 else Motion.FADE), label = "cover",
            modifier = Modifier.graphicsLayer {
                translationX = if (canSkip) offset.x * .45f else 0f
                translationY = offset.y.coerceAtLeast(0f) * .55f
            }) { name ->
            BookCover(name, Modifier.size(height * .78f, height).shadow(12.dp, RoundedCornerShape(12.dp)))
        }
    }
}

/** 独立收集高频进度，避免整页跟随进度重组。草稿由进度条持有。 */
@Composable
private fun PlaybackTimeline(player: ProductPlayer, preparing: Boolean) {
    val progress by player.progress.collectAsStateWithLifecycle()
    val position by player.positionMs.collectAsStateWithLifecycle()
    val duration by player.durationMs.collectAsStateWithLifecycle()
    PlayerScrubber(progress, position, if (preparing) 0L else duration,
        onScrub = {}, onScrubFinished = player::seekTo, modifier = Modifier.fillMaxWidth())
}

@Composable
private fun Transport(player: ProductPlayer, canSkip: Boolean, playing: Boolean, preparing: Boolean) {
    val colors = MaterialTheme.colorScheme
    val reduce = LocalReduceMotion.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed && !reduce) Motion.PRESS_PILL else 1f,
        animationSpec = if (reduce) snap() else Motion.press(), label = "playScale")
    val duration by player.durationMs.collectAsStateWithLifecycle()
    fun jump(delta: Long) {
        if (duration > 0L) player.seekTo((player.positionMs.value + delta).coerceIn(0L, duration).toFloat() / duration)
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = player::previous, enabled = canSkip) { Icon(Icons.Default.SkipPrevious, "上一首", Modifier.size(30.dp)) }
        IconButton(onClick = { jump(-15_000L) }, enabled = !preparing && duration > 0,
            modifier = Modifier.semantics { contentDescription = "后退 15 秒" }) { Text("−15", fontWeight = FontWeight.Bold) }
        Box(Modifier.size(72.dp).graphicsLayer { scaleX = scale; scaleY = scale }.clip(CircleShape)
            .background(colors.primary).semantics { contentDescription = when {
                preparing -> "正在准备"
                playing -> "暂停"
                else -> "播放"
            } }.clickable(interactionSource = interaction, indication = null, enabled = !preparing,
                role = Role.Button, onClick = player::toggle), contentAlignment = Alignment.Center) {
            if (preparing) {
                if (reduce) Icon(Icons.Default.HourglassEmpty, null, tint = colors.onPrimary)
                else CircularProgressIndicator(Modifier.size(30.dp), color = colors.onPrimary, strokeWidth = 3.dp)
            } else Crossfade(playing, animationSpec = tween(if (reduce) 0 else Motion.FEEDBACK), label = "playIcon") { active ->
                Icon(if (active) Icons.Default.Pause else Icons.Default.PlayArrow, null, Modifier.size(40.dp), tint = colors.onPrimary)
            }
        }
        IconButton(onClick = { jump(15_000L) }, enabled = !preparing && duration > 0,
            modifier = Modifier.semantics { contentDescription = "前进 15 秒" }) { Text("+15", fontWeight = FontWeight.Bold) }
        IconButton(onClick = player::next, enabled = canSkip) { Icon(Icons.Default.SkipNext, "下一首", Modifier.size(30.dp)) }
    }
}

@Composable
private fun SpeedPanel(speed: Float, preparing: Boolean, player: ProductPlayer, dismiss: () -> Unit) {
    var speedDraft by remember(speed) { mutableFloatStateOf(speed) }
    AlertDialog(onDismissRequest = dismiss, title = { Text("播放速度") }, text = {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            // WSOLA 重新处理整段音频，仅在松手或明确点选快捷档时提交。
            ParamSlider(label = "倍速", value = speedDraft, range = .25f..3f, enabled = !preparing,
                display = "%.2f×".format(speedDraft), onChange = { speedDraft = it },
                onChangeFinished = { player.setSpeed(speedDraft) })
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("0.25×"); Text("3×")
            }
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(1f, 1.25f, 1.5f, 1.75f, 2f).forEach { rate ->
                    item { FilterChip(selected = rate == speed, enabled = !preparing,
                        onClick = { speedDraft = rate; player.setSpeed(rate) }, shape = CircleShape,
                        label = { Text("$rate×") }) }
                }
            }
        }
    }, confirmButton = { TextButton(onClick = dismiss) { Text("完成") } })
}

@Composable
private fun TimerPanel(sleep: Int, player: ProductPlayer, dismiss: () -> Unit) {
    var custom by remember { mutableStateOf("") }
    val minutes = custom.toIntOrNull() ?: 0
    AlertDialog(onDismissRequest = dismiss, title = { Text("定时关闭") }, text = {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(if (sleep > 0) "剩余 ${formatDuration(sleep * 1000L)}" else "到时自动暂停播放")
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(15, 30, 45, 60, 90).forEach { min ->
                    item { FilterChip(selected = false, shape = CircleShape, label = { Text("$min 分钟") },
                        onClick = { player.setSleepTimer(min * 60); dismiss() }) }
                }
            }
            OutlinedTextField(value = custom, onValueChange = { custom = it.filter(Char::isDigit).take(3) },
                label = { Text("自定义分钟数") }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
            if (sleep > 0) TextButton(onClick = { player.setSleepTimer(0); dismiss() }) { Text("取消定时") }
        }
    }, confirmButton = {
        TextButton(enabled = minutes > 0, onClick = { player.setSleepTimer(minutes * 60); dismiss() }) { Text("确定") }
    }, dismissButton = { TextButton(onClick = dismiss) { Text("关闭") } })
}

@Composable
private fun QueuePanel(queue: List<FinishedAudio>, index: Int, player: ProductPlayer, dismiss: () -> Unit) {
    AlertDialog(onDismissRequest = dismiss, title = { Text("播放队列 · ${queue.size}") }, text = {
        LazyColumn(Modifier.heightIn(max = 420.dp), state = rememberLazyListState(index.coerceAtLeast(0))) {
            itemsIndexed(queue, key = { _, item -> item.id }) { i, item ->
                Row(Modifier.fillMaxWidth().clickable {
                    if (i != index) player.setQueue(queue, i)
                    dismiss()
                }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    BookCover(item.title, Modifier.size(36.dp, 46.dp))
                    Text(item.title, Modifier.weight(1f).padding(horizontal = 10.dp), maxLines = 2,
                        overflow = TextOverflow.Ellipsis, fontWeight = if (i == index) FontWeight.Bold else FontWeight.Normal,
                        color = if (i == index) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
                    if (i == index) Icon(Icons.Default.Equalizer, "当前条目", tint = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }, confirmButton = { TextButton(onClick = dismiss) { Text("完成") } })
}
