package com.yg.aitthub.ui.screens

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
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.yg.aitthub.audio.PreviewPlayer
import com.yg.aitthub.data.model.SoundEffect
import com.yg.aitthub.data.model.VoiceSettings
import com.yg.aitthub.ui.components.GlassField
import com.yg.aitthub.ui.components.GlassPanel
import com.yg.aitthub.ui.components.GlowBackground
import com.yg.aitthub.ui.components.StaggerIn
import com.yg.aitthub.ui.rememberMainViewModel
import com.yg.aitthub.ui.theme.GlowCyan
import com.yg.aitthub.ui.theme.GlowViolet


/**
 * 音效库：从 MultiTTS 分离出的音效（打雷、打斗、环境声等）。
 *
 * 独立于人声音色管理，试听、朗读、对话播讲里都能用。
 */
@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun SoundLibraryScreen(nav: NavController) {
    val ctx = LocalContext.current
    val app = ctx.applicationContext as com.yg.aitthub.App
    val st by app.repo.state.collectAsStateWithLifecycle()

    val player = remember { PreviewPlayer(ctx.cacheDir) }
    val scope = rememberCoroutineScope()
    androidx.compose.runtime.DisposableEffect(Unit) {
        onDispose { player.stop() }
    }

    var query by remember { mutableStateOf("") }
    var categoryFilter by remember { mutableStateOf<String?>(null) }

    val effects = st.soundEffects
    val categories = effects.mapNotNull { it.category }.distinct().sorted()

    val filtered = effects.filter { e ->
        (query.isBlank() || e.name.contains(query, true) ||
                (e.desc?.contains(query, true) == true) ||
                (e.category?.contains(query, true) == true)) &&
                (categoryFilter == null || e.category == categoryFilter)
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
                                "${effects.size} 个音效",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            item {
                StaggerIn(1) {
                    GlassPanel(padding = 16, corner = 20) {
                        Text(
                            "音效来自 MultiTTS 转发器，可在试听、朗读和对话播讲中使用。",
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
                            "在 API 页添加 MultiTTS 转发器并拉取音色，音效会自动进入这里",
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
                                    .background(
                                        if (effect.name.contains("雷") || effect.name.contains("雨"))
                                            GlowCyan.copy(alpha = 0.24f)
                                        else GlowViolet.copy(alpha = 0.24f),
                                        CircleShape,
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    effect.name.take(1),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    effect.name,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                )
                                listOfNotNull(effect.category, effect.desc?.take(24))
                                    .joinToString(" · ")
                                    .takeIf { it.isNotBlank() }
                                    ?.let {
                                        Text(
                                            it,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                            }
                            IconButton(onClick = {
                                scope.launch {
                                    runCatching {
                                        val cfg = st.configs.firstOrNull { it.id == effect.configId }
                                            ?: return@launch
                                        val voice = app.repo.voicesFor(cfg.id)
                                            .firstOrNull { it.voiceId == effect.voiceId }
                                            ?: return@launch
                                        val params = app.engine.paramsOf(cfg, voice, null)
                                        val audio = app.engine.synthesize(
                                            cfg, voice, params, "音效", useCache = true,
                                        )
                                        player.play(audio) {}
                                    }
                                }
                            }) {
                                Icon(
                                    Icons.Filled.PlayArrow, "试听",
                                    Modifier.size(20.dp),
                                    tint = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(20.dp)) }
        }
    }
}
