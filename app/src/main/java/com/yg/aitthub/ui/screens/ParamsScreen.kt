package com.yg.aitthub.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.yg.aitthub.data.model.VoiceSettings
import com.yg.aitthub.tts.ProviderRegistry
import com.yg.aitthub.ui.components.BlackPill
import com.yg.aitthub.ui.components.GhostPill
import com.yg.aitthub.ui.components.GlassField
import com.yg.aitthub.ui.components.GlassPanel
import com.yg.aitthub.ui.components.GlassSection
import com.yg.aitthub.ui.components.GlowBackground
import com.yg.aitthub.ui.components.StaggerIn
import com.yg.aitthub.ui.rememberMainViewModel
import com.yg.aitthub.ui.theme.MonoStyle
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ParamsScreen(nav: NavController) {
    val vm = rememberMainViewModel()
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val app = ctx.applicationContext as com.yg.aitthub.App
    val st by vm.state.collectAsStateWithLifecycle()

    val config = st.configs.firstOrNull { it.id == st.active.configId } ?: st.configs.firstOrNull()
    val voice = st.voices.firstOrNull {
        it.configId == config?.id && it.voiceId == st.active.voiceId
    } ?: st.voices.firstOrNull { it.configId == config?.id }

    Box(Modifier.fillMaxSize()) {
        GlowBackground()

        if (config == null || voice == null) {
            Column(Modifier.fillMaxSize().padding(32.dp), verticalArrangement = Arrangement.Center) {
                Text("请先选择 API 与音色", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(6.dp))
                Text(
                    "参数面板依附于具体音色",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            return@Box
        }

        val caps = ProviderRegistry.require(config.providerId).capabilities
        val saved = st.settings.firstOrNull { it.configId == config.id && it.voiceId == voice.voiceId }

        var speed by remember(voice.voiceId) { mutableStateOf(saved?.speed ?: 1.0f) }
        var independentSpeed by remember(voice.voiceId) {
            mutableStateOf(saved?.independentSpeed ?: false)
        }
        var globalSpeed by remember { mutableStateOf(config.globalSpeed) }
        var pitch by remember(voice.voiceId) { mutableStateOf(saved?.pitch ?: 1.0f) }
        var volume by remember(voice.voiceId) { mutableStateOf(saved?.volume ?: 0.5f) }
        var emotion by remember(voice.voiceId) { mutableStateOf(saved?.emotionOrNull()) }
        var intensity by remember(voice.voiceId) { mutableStateOf(saved?.emotionIntensity ?: 0.5f) }
        var instructions by remember(voice.voiceId) { mutableStateOf(saved?.instructions ?: "") }
        var extrasText by remember(voice.voiceId) {
            mutableStateOf((saved?.extras ?: emptyMap()).entries.joinToString("\n") { "${it.key}=${it.value}" })
        }

        fun buildSettings() = VoiceSettings(
            configId = config.id,
            voiceId = voice.voiceId,
            speed = speed,
            independentSpeed = independentSpeed,
            pitch = pitch,
            volume = volume,
            emotionKey = emotion?.key,
            emotionIntensity = if (caps.emotionIntensity) intensity else null,
            instructions = instructions.takeIf { it.isNotBlank() },
            extras = extrasText.lines().mapNotNull { line ->
                val i = line.indexOf('=')
                if (i > 0) line.substring(0, i).trim() to line.substring(i + 1).trim() else null
            }.toMap(),
        )

        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 100.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // 顶栏
            item {
                StaggerIn(0) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { nav.popBackStack() }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回")
                        }
                        Column(Modifier.weight(1f)) {
                            Text("语音参数", style = MaterialTheme.typography.titleLarge)
                            Text(
                                voice.name,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        GhostPill(text = "换音色", height = 36, onClick = { nav.navigate("voices") })
                    }
                }
            }

            // 当前音色卡
            item {
                StaggerIn(1) {
                    GlassPanel(padding = 18, corner = 22, strong = true) {
                        Text(
                            ProviderRegistry.require(config.providerId).displayName,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            voice.name,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            voice.voiceId,
                            style = MonoStyle,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            // 情绪
            item {
                StaggerIn(2) {
                    GlassPanel(padding = 20, corner = 22) {
                        GlassSection("情绪")
                        Spacer(Modifier.height(10.dp))
                        if (caps.emotions == null) {
                            NotSupported("该厂商不支持情绪控制")
                        } else {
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
                                            selectedContainerColor = MaterialTheme.colorScheme.secondary.copy(alpha = 0.18f),
                                        ),
                                    )
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                            if (caps.emotionIntensity) {
                                GlassSlider(
                                    label = "情绪强度",
                                    value = intensity,
                                    range = 0f..1f,
                                    display = "${(intensity * 100).roundToInt()}%",
                                    onChange = { intensity = it },
                                )
                            } else {
                                NotSupported("该厂商不提供强度参数")
                            }
                        }
                    }
                }
            }

            // 语速与音色
            item {
                StaggerIn(3) {
                    GlassPanel(padding = 20, corner = 22) {
                        GlassSection("语速与音色")
                        Spacer(Modifier.height(10.dp))
                        if (caps.speed) {
                            // 全局语速（该 API 下所有音色共享）
                            GlassSlider(
                                label = "全局语速（本 API 下所有音色）",
                                value = globalSpeed,
                                range = caps.speedRange,
                                display = String.format("%.2fx", globalSpeed),
                                onChange = {
                                    globalSpeed = it
                                    // 内存即时生效 + 400ms 防抖落盘，避免每帧写盘导致崩溃
                                    app.repo.setGlobalSpeed(config.id, it)
                                },
                            )

                            Spacer(Modifier.height(8.dp))

                            // 该音色独立语速 + 右下角勾选框
                            Row(
                                Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    "本音色语速",
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.weight(1f),
                                )
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        "独立调整",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    androidx.compose.material3.Checkbox(
                                        checked = independentSpeed,
                                        onCheckedChange = { independentSpeed = it },
                                        modifier = Modifier.size(24.dp),
                                    )
                                }
                            }
                            GlassSlider(
                                label = if (independentSpeed) "语速（独立）" else "语速（跟随全局）",
                                value = if (independentSpeed) speed else globalSpeed,
                                range = caps.speedRange,
                                display = String.format(
                                    "%.2fx",
                                    if (independentSpeed) speed else globalSpeed,
                                ),
                                onChange = {
                                    // 不勾独立时，这个滑块操作的就是全局语速，
                                    // 否则拖动改的是看不见的 speed，显示值不动 = 像坏了
                                    if (independentSpeed) {
                                        speed = it
                                    } else {
                                        globalSpeed = it
                                        app.repo.setGlobalSpeed(config.id, it)
                                    }
                                },
                            )
                        } else {
                            NotSupported("该厂商无独立语速参数")
                        }
                        if (caps.pitch) {
                            GlassSlider(
                                label = "音调",
                                value = pitch,
                                range = caps.pitchRange,
                                display = String.format("%.2fx", pitch),
                                onChange = { pitch = it },
                            )
                        } else {
                            NotSupported("该厂商不支持音调调节")
                        }
                        if (caps.volume) {
                            GlassSlider(
                                label = "音量",
                                value = volume,
                                range = caps.volumeRange,
                                display = "${(volume * 100).roundToInt()}%",
                                onChange = { volume = it },
                            )
                        } else {
                            NotSupported("该厂商不支持音量调节")
                        }
                    }
                }
            }

            // 风格指令
            item {
                StaggerIn(4) {
                    GlassPanel(padding = 20, corner = 22) {
                        GlassSection("风格指令")
                        Spacer(Modifier.height(10.dp))
                        if (caps.instructions) {
                            GlassField(
                                value = instructions,
                                onValueChange = { instructions = it },
                                placeholder = "例：语速偏快，语气轻松，适合小说旁白",
                                singleLine = false,
                                minLines = 3,
                                supporting = "自然语言控制语气，与情绪叠加",
                            )
                        } else {
                            NotSupported("该厂商不支持自然语言风格指令")
                        }
                    }
                }
            }

            // 厂商特有参数
            if (caps.extraParamHints.isNotEmpty()) {
                item {
                    StaggerIn(5) {
                        GlassPanel(padding = 20, corner = 22) {
                            GlassSection("厂商特有参数")
                            Spacer(Modifier.height(6.dp))
                            Text(
                                caps.extraParamHints.joinToString("  ·  "),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.height(10.dp))
                            GlassField(
                                value = extrasText,
                                onValueChange = { extrasText = it },
                                placeholder = "format=mp3\nsample_rate=24000",
                                singleLine = false,
                                minLines = 2,
                                mono = true,
                                supporting = "每行 key=value",
                            )
                        }
                    }
                }
            }

            // 操作
            item {
                StaggerIn(6) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        BlackPill(
                            text = "保存并试听",
                            onClick = {
                                vm.saveSettings(buildSettings())
                                nav.navigate("preview")
                            },
                        )
                        GhostPill(
                            text = "仅保存",
                            onClick = { vm.saveSettings(buildSettings()) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }

            item { Spacer(Modifier.height(20.dp)) }
        }
    }
}

/** 玻璃风格滑块：细轨道、小圆点 */
@Composable
private fun GlassSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    display: String,
    onChange: (Float) -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                label,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f),
            )
            Text(
                display,
                style = MonoStyle,
                color = MaterialTheme.colorScheme.secondary,
                fontWeight = FontWeight.Medium,
            )
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = MaterialTheme.colorScheme.primary,
                activeTrackColor = MaterialTheme.colorScheme.primary,
                inactiveTrackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f),
            ),
        )
    }
}

/** 「不支持」提示：浅色底小条 */
@Composable
private fun NotSupported(text: String) {
    Row(
        Modifier
            .fillMaxWidth()
            .background(
                MaterialTheme.colorScheme.onSurface.copy(alpha = 0.04f),
                RoundedCornerShape(12.dp),
            )
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Text(
            text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
