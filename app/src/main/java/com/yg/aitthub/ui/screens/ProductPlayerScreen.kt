package com.yg.aitthub.ui.screens

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.yg.aitthub.App
import com.yg.aitthub.data.model.ProductPlayMode
import com.yg.aitthub.ui.components.GlassPanel
import com.yg.aitthub.ui.components.LiquidBackdrop
import com.yg.aitthub.ui.components.ParamSlider
import com.yg.aitthub.ui.components.PlayerScrubber
import com.yg.aitthub.ui.components.SoundWave
import com.yg.aitthub.ui.components.StaggerIn
import com.yg.aitthub.ui.theme.LocalReduceMotion
import com.yg.aitthub.ui.theme.MonoStyle
import com.yg.aitthub.ui.theme.Motion
import com.yg.aitthub.ui.theme.SpecularTop
import com.yg.aitthub.ui.theme.SpecularTopDark
import com.yg.aitthub.util.formatDuration

private val SECTION_GAP = 20.dp
private val SUB_GAP = 8.dp
// “声学仪器”刻度：调速区两侧的语义锚点，避免只有一根滑杆悬浮在面板里。
private val SPEED_TICKS = listOf("0.25x", "1x", "3x")

/**
 * 成品播放器页 — 五区布局（TopBar / CoverArea / TrackInfo / Transport / Utilities）。
 *
 * 全部状态来自 ProductPlayer 的 StateFlow；布局与动效遵循 docs/PLAYER_DESIGN.md、
 * docs/MOTION_REDESIGN.md。速度草稿与进度草稿必须"松手才提交"，见下方注释。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProductPlayerScreen(nav: NavController) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val app = ctx.applicationContext as App
    val player = app.productPlayer
    val reduce = LocalReduceMotion.current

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
            // ① TopBar（56dp）：返回 · 正在播放 · 定时
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(56.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = { nav.popBackStack() }) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回")
                }
                Text(
                    "正在播放",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.Center,
                )
                IconButton(onClick = { showSleep = true }) {
                    Icon(
                        Icons.Filled.Timer,
                        "定时",
                        tint = if (sleep > 0) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Spacer(Modifier.height(SUB_GAP))

            // ② CoverArea：weight(1f) 吸收剩余空间，矮屏先压缩封面。
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                StaggerIn(index = 0) {
                    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth()) {
                        val side = minOf(maxWidth - 48.dp, 320.dp).coerceAtLeast(180.dp)
                        GlassPanel(
                            modifier = Modifier.size(side),
                            padding = 0,
                            corner = 32,
                            strong = true,
                        ) {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                SoundWave(
                                    color = MaterialTheme.colorScheme.secondary,
                                    active = playing,
                                    barCount = 13,
                                    barWidth = 5.dp,
                                    maxHeight = 112.dp,
                                )
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            // ③ TrackInfo：左对齐的标题 + 低透明度音色，信息层级一眼分明。
            StaggerIn(index = 1) {
                Column(
                    Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                    horizontalAlignment = Alignment.Start,
                ) {
                    Text(
                        current?.title ?: "未选择成品",
                        style = MaterialTheme.typography.displaySmall.copy(fontSize = 26.sp),
                        textAlign = TextAlign.Start,
                        maxLines = 2,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        current?.voiceName?.takeIf { it.isNotBlank() } ?: "AI TTS · Hub",
                        style = MonoStyle.copy(fontSize = 13.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                        textAlign = TextAlign.Start,
                    )
                }
            }

            Spacer(Modifier.height(SECTION_GAP))

            // ④ Transport：进度条 + 主控按钮。
            Column(Modifier.fillMaxWidth()) {
                PlayerScrubber(
                    progress = shownProgress,
                    positionMs = position,
                    durationMs = duration,
                    onScrub = { progressDraft = it },
                    onScrubFinished = {
                        // 松手才提交 seek：绝不每帧 player.seekTo，避免音频抖动。
                        player.seekTo(it)
                        progressDraft = null
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(12.dp))
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ControlIconButton(onClick = { player.previous() }, description = "上一首", size = 56) {
                        Icon(Icons.Filled.SkipPrevious, "上一首", Modifier.size(32.dp))
                    }
                    Spacer(Modifier.width(24.dp))
                    // 72dp 主控：玻璃材质 + 镜面边 + 按压物理，单一热区。
                    val interaction = remember { MutableInteractionSource() }
                    val pressed by interaction.collectIsPressedAsState()
                    // 主播放按钮 0.96 缩放（MOTION_REDESIGN §2.1 播放器控制），
                    // 比大面板 PRESS_PANEL 更明显；press 弹簧临界阻尼、按下即响应。
                    val playScale by animateFloatAsState(
                        targetValue = if (pressed && !reduce) 0.96f else 1f,
                        animationSpec = Motion.press(),
                        label = "playScale",
                    )
                    // 镜面边：上亮下暗，和玻璃面板同一套材质语言。
                    val edgeTop = if (isSystemInDarkTheme()) SpecularTopDark else SpecularTop
                    val playEdge = BorderStroke(
                        1.dp,
                        Brush.linearGradient(listOf(edgeTop, edgeTop.copy(alpha = 0.05f))),
                    )
                    // 静态光晕：只在播放时显示一圈极淡同色 halo，不做动画、不闪，
                    // 尊重 LocalReduceMotion（这只是状态色，不参与任何动效）。
                    Box(Modifier.size(88.dp), contentAlignment = Alignment.Center) {
                        if (playing && !preparing) {
                            Box(
                                Modifier
                                    .size(88.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.10f)),
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(72.dp)
                                .scale(playScale)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary)
                                .border(playEdge, CircleShape)
                                .clickable(interactionSource = interaction, indication = null, onClick = { player.toggle() }),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (preparing) {
                                CircularProgressIndicator(
                                    Modifier.size(30.dp),
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    strokeWidth = 3.dp,
                                )
                            } else {
                                Crossfade(
                                    targetState = playing,
                                    animationSpec = if (reduce) {
                                        tween(0)
                                    } else {
                                        tween(Motion.FADE_OUT)
                                    },
                                    label = "playIcon",
                                ) { isPlaying ->
                                    Icon(
                                        if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                        if (isPlaying) "暂停" else "播放",
                                        Modifier.size(38.dp),
                                        tint = MaterialTheme.colorScheme.onPrimary,
                                    )
                                }
                            }
                        }
                    }
                    Spacer(Modifier.width(24.dp))
                    ControlIconButton(onClick = { player.next() }, description = "下一首", size = 56) {
                        Icon(Icons.Filled.SkipNext, "下一首", Modifier.size(32.dp))
                    }
                }
            }

            Spacer(Modifier.weight(0.35f).height(SECTION_GAP))

            // ⑤ Utilities：工具台分组——模式/停止一行，调速独占一行，定时是小胶囊。
            GlassPanel(corner = 20, padding = 16) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Start,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ControlIconButton(onClick = {
                        val next = when (mode) {
                            ProductPlayMode.SEQUENCE -> ProductPlayMode.RANDOM
                            ProductPlayMode.RANDOM -> ProductPlayMode.SINGLE
                            ProductPlayMode.SINGLE -> ProductPlayMode.SEQUENCE
                        }
                        player.setMode(next)
                    }, description = mode.label, size = 40) {
                        Crossfade(targetState = mode, animationSpec = tween(Motion.FEEDBACK), label = "modeIcon") { m ->
                            Icon(
                                when (m) {
                                    ProductPlayMode.SEQUENCE -> Icons.Filled.Repeat
                                    ProductPlayMode.RANDOM -> Icons.Filled.Shuffle
                                    ProductPlayMode.SINGLE -> Icons.Filled.RepeatOne
                                },
                                m.label,
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(mode.label, style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.width(20.dp))
                    ControlIconButton(onClick = { player.stop() }, description = "停止", size = 40) {
                        Icon(Icons.Filled.Stop, "停止")
                    }
                    Spacer(Modifier.width(8.dp))
                    Text("停止", style = MaterialTheme.typography.bodySmall)
                }

                Spacer(Modifier.height(14.dp))

                ParamSlider(
                    label = "播放速度",
                    value = speedDraft,
                    range = 0.25f..3.0f,
                    display = "${String.format("%.2f", speedDraft)}x",
                    // 拖动过程只更新本地显示，松手才真正变速：
                    // setSpeed 会重跑整段 PCM 的 WSOLA，拖动时每帧调用会瞬间堆积
                    // 多个几百万采样的 DSP 任务，直接把 App 拖崩。
                    onChange = { speedDraft = it },
                    onChangeFinished = { player.setSpeed(speedDraft) },
                )
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    SPEED_TICKS.forEach { tick ->
                        Text(
                            tick,
                            style = MonoStyle.copy(fontSize = 10.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                        )
                    }
                }

                if (sleep > 0) {
                    Spacer(Modifier.height(SUB_GAP))
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.08f))
                            .padding(horizontal = 12.dp, vertical = 5.dp),
                    ) {
                        Text(
                            "定时关闭 · 剩余 ${formatDuration(sleep * 1000L)}",
                            style = MonoStyle.copy(fontSize = 11.sp),
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
        }
    }

    // 定时弹窗（保留 AlertDialog 现状）
    if (showSleep) {
        AlertDialog(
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
                        OutlinedTextField(
                            value = customMinutes,
                            onValueChange = { customMinutes = it.filter { c -> c.isDigit() }.take(3) },
                            label = { Text("自定义（分钟）") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.width(8.dp))
                        TextButton(onClick = {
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

/**
 * 次级控制按钮：统一用玻璃按压语言替代 Material 默认 ripple。
 * 按下即响应，减弱动效时只保留颜色。
 */
@Composable
private fun ControlIconButton(
    onClick: () -> Unit,
    description: String,
    size: Int,
    content: @Composable () -> Unit,
) {
    val reduce = LocalReduceMotion.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && !reduce) Motion.PRESS_PILL else 1f,
        animationSpec = Motion.press(),
        label = "controlScale",
    )
    val alpha by animateFloatAsState(
        targetValue = if (pressed) 1f else 0.75f,
        animationSpec = tween(Motion.FEEDBACK),
        label = "controlAlpha",
    )
    Box(
        modifier = Modifier
            .size(size.dp)
            .scale(scale)
            .clip(CircleShape)
            .semantics(mergeDescendants = true) { contentDescription = description }
            .clickable(interactionSource = interaction, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.graphicsLayer { this.alpha = alpha }, contentAlignment = Alignment.Center) {
            content()
        }
    }
}
