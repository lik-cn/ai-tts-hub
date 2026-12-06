package com.yg.aitthub.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.yg.aitthub.data.model.VoiceSettings
import com.yg.aitthub.tts.ProviderRegistry
import com.yg.aitthub.ui.EmptyState
import com.yg.aitthub.ui.components.ParamSlider
import com.yg.aitthub.ui.components.EditorialCard
import com.yg.aitthub.ui.components.SectionLabel
import com.yg.aitthub.ui.components.StaggerIn
import com.yg.aitthub.ui.components.UnsupportedNote
import com.yg.aitthub.ui.rememberMainViewModel
import com.yg.aitthub.ui.theme.MonoStyle
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ParamsScreen(nav: NavController) {
    val vm = rememberMainViewModel()
    val st by vm.state.collectAsStateWithLifecycle()

    val config = st.configs.firstOrNull { it.id == st.active.configId } ?: st.configs.firstOrNull()
    val voice = st.voices.firstOrNull {
        it.configId == config?.id && it.voiceId == st.active.voiceId
    } ?: st.voices.firstOrNull { it.configId == config?.id }

    if (config == null || voice == null) {
        EmptyState("请先选择 API 与音色", "参数面板依附于具体音色")
        return
    }

    val caps = ProviderRegistry.require(config.providerId).capabilities
    val saved = st.settings.firstOrNull { it.configId == config.id && it.voiceId == voice.voiceId }

    var speed by remember(voice.voiceId) { mutableStateOf(saved?.speed ?: 1.0f) }
    var pitch by remember(voice.voiceId) { mutableStateOf(saved?.pitch ?: 1.0f) }
    var volume by remember(voice.voiceId) { mutableStateOf(saved?.volume ?: 0.5f) }
    var emotion by remember(voice.voiceId) { mutableStateOf(saved?.emotionOrNull()) }
    var intensity by remember(voice.voiceId) { mutableStateOf(saved?.emotionIntensity ?: 0.5f) }
    var instructions by remember(voice.voiceId) { mutableStateOf(saved?.instructions ?: "") }
    var extrasText by remember(voice.voiceId) {
        mutableStateOf((saved?.extras ?: emptyMap()).entries.joinToString("\n") { "${it.key}=${it.value}" })
    }

    fun currentSettings() = VoiceSettings(
        configId = config.id,
        voiceId = voice.voiceId,
        speed = speed,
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

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("语音参数", style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    IconButton(onClick = { nav.popBackStack() }) {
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
            item {
                StaggerIn(0) {
                    EditorialCard(onClick = {}) {
                        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    voice.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    voice.voiceId,
                                    style = MonoStyle,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    ProviderRegistry.require(config.providerId).displayName,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            OutlinedButton(onClick = { nav.navigate("voices") }) {
                                Text("换音色", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }
            }

            // 情绪
            item { StaggerIn(1) { SectionLabel("情绪") } }
            item {
                StaggerIn(2) {
                    if (caps.emotions == null) {
                        UnsupportedNote("该厂商不支持情绪控制，情绪参数不会被发送到 API。")
                    } else {
                        EditorialCard(onClick = {}) {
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
                            Spacer(Modifier.height(6.dp))
                            if (caps.emotionIntensity) {
                                ParamSlider(
                                    label = "情绪强度",
                                    value = intensity,
                                    range = 0f..1f,
                                    display = "${(intensity * 100).roundToInt()}%",
                                    onChange = { intensity = it },
                                )
                            } else {
                                UnsupportedNote("该厂商不提供强度参数，按情绪类型整体生效。")
                            }
                        }
                    }
                }
            }

            // 语速
            item { StaggerIn(3) { SectionLabel("语速与音色") } }
            item {
                StaggerIn(4) {
                    EditorialCard(onClick = {}) {
                        if (caps.speed) {
                            ParamSlider(
                                label = "语速",
                                value = speed,
                                range = caps.speedRange,
                                display = String.format("%.2fx", speed),
                                onChange = { speed = it },
                            )
                        } else {
                            UnsupportedNote("该厂商无独立语速参数，可通过「风格指令」描述。")
                        }
                        if (caps.pitch) {
                            ParamSlider(
                                label = "音调",
                                value = pitch,
                                range = caps.pitchRange,
                                display = String.format("%.2fx", pitch),
                                onChange = { pitch = it },
                            )
                        } else {
                            UnsupportedNote("该厂商不支持音调调节。")
                        }
                        if (caps.volume) {
                            ParamSlider(
                                label = "音量",
                                value = volume,
                                range = caps.volumeRange,
                                display = "${(volume * 100).roundToInt()}%",
                                onChange = { volume = it },
                            )
                        } else {
                            UnsupportedNote("该厂商不支持音量调节。")
                        }
                    }
                }
            }

            // 风格指令
            item { StaggerIn(5) { SectionLabel("风格指令") } }
            item {
                StaggerIn(6) {
                    if (caps.instructions) {
                        OutlinedTextField(
                            value = instructions,
                            onValueChange = { instructions = it },
                            placeholder = { Text("例：语速偏快，语气轻松，适合小说旁白") },
                            modifier = Modifier.fillMaxWidth(),
                            minLines = 3,
                            supportingText = { Text("自然语言控制语气，与情绪选项叠加") },
                        )
                    } else {
                        UnsupportedNote("该厂商不支持自然语言风格指令。")
                    }
                }
            }

            // 厂商特有参数
            if (caps.extraParamHints.isNotEmpty()) {
                item { StaggerIn(7) { SectionLabel("厂商特有参数") } }
                item {
                    StaggerIn(8) {
                        Column {
                            Text(
                                caps.extraParamHints.joinToString("  ·  "),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.height(6.dp))
                            OutlinedTextField(
                                value = extrasText,
                                onValueChange = { extrasText = it },
                                placeholder = { Text("format=mp3\nsample_rate=24000") },
                                modifier = Modifier.fillMaxWidth(),
                                minLines = 2,
                                supportingText = { Text("每行 key=value，仅当前厂商生效") },
                            )
                        }
                    }
                }
            }

            item {
                StaggerIn(9) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            shape = androidx.compose.foundation.shape.RoundedCornerShape(9999.dp),
                            onClick = { vm.saveSettings(currentSettings()) },
                            modifier = Modifier.weight(1f),
                        ) { Text("保存默认") }
                        OutlinedButton(
                            shape = androidx.compose.foundation.shape.RoundedCornerShape(9999.dp),
                            onClick = {
                                vm.saveSettings(currentSettings())
                                nav.navigate("preview")
                            },
                            modifier = Modifier.weight(1f),
                        ) { Text("保存并试听") }
                    }
                }
            }

            item { Spacer(Modifier.height(20.dp)) }
        }
    }
}
