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
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.yg.aitthub.ui.components.BlackPill
import com.yg.aitthub.ui.components.GhostPill
import com.yg.aitthub.ui.components.GlassField
import com.yg.aitthub.ui.components.GlassPanel
import com.yg.aitthub.ui.components.GlowBackground
import com.yg.aitthub.ui.components.StaggerIn
import com.yg.aitthub.ui.rememberMainViewModel
import kotlinx.coroutines.launch
import com.yg.aitthub.ui.theme.GlowCyan
import com.yg.aitthub.ui.theme.GlowBlue
import com.yg.aitthub.data.model.VoiceRecord
import com.yg.aitthub.ui.theme.GlowViolet
import com.yg.aitthub.ui.theme.MonoStyle

@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun VoiceScreen(nav: NavController) {
    val vm = rememberMainViewModel()
    val st by vm.state.collectAsStateWithLifecycle()
    val loading by vm.voicesLoading.collectAsStateWithLifecycle()

    val config = com.yg.aitthub.ui.rememberActiveContext().config
    val app = androidx.compose.ui.platform.LocalContext.current.applicationContext as com.yg.aitthub.App

    var query by remember { mutableStateOf("") }
    var langFilter by remember { mutableStateOf<String?>(null) }
    var showManual by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    Box(Modifier.fillMaxSize()) {
        GlowBackground()

        if (config == null) {
            Column(Modifier.fillMaxSize().padding(32.dp), verticalArrangement = Arrangement.Center) {
                Text("请先添加 API 配置", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(6.dp))
                Text(
                    "音色列表依附于具体 API 与模型",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            return@Box
        }

        // 走仓库索引，O(1) 拿该配置下的音色，不再全表扫描。
        // 不用 remember(voices) 缓存：那会触发 List.equals 深比较近 2000 条，
        // 比直接拿索引还慢。
        val voices = app.repo.voicesFor(config.id)
        val langs = voices.mapNotNull { it.language }.distinct().sorted()

        // 用 derivedStateOf 收敛：输入框每敲一个字都会改 query，
        // 但只有结果真的变了才触发列表重组。
        // key 用索引版本号（Int）而非 voices 列表本身：
        // 后者会让 Compose 做近 2000 条记录的深比较。
        val filtered by remember(app.repo.indexVersion, query, langFilter) {
            derivedStateOf {
                val q = query.trim()
                var list = voices
                if (q.isNotEmpty()) {
                    list = list.filter { v ->
                        v.name.contains(q, true) ||
                                v.voiceId.contains(q, true) ||
                                (v.description?.contains(q, true) == true) ||
                                v.tags.any { it.contains(q, true) }
                    }
                }
                if (langFilter != null) {
                    list = list.filter { it.language == langFilter }
                }
                // 未筛选时把收藏和最近使用顶到前面，但不隐藏其余音色
                if (q.isEmpty() && langFilter == null) {
                    val usage = st.voiceUsage
                    val favSet = usage.favorites.toSet()
                    val recentOrder = usage.recent.withIndex().associate { it.value to it.index }
                    list.sortedWith(
                        compareByDescending<VoiceRecord> { it.id in favSet }
                            .thenBy { recentOrder[it.id] ?: Int.MAX_VALUE }
                    )
                } else {
                    list
                }
            }
        }

        // 分页：近 2000 条一次性塞进 LazyColumn 会让首屏组合耗时暴涨。
        // 每次多渲染一页，滚到底自动加载。
        var page by remember(config.id, query, langFilter) { mutableStateOf(1) }
        val pageSize = 60
        val visible = filtered.take(page * pageSize)
        val hasMore = visible.size < filtered.size

        val listState = androidx.compose.foundation.lazy.rememberLazyListState()

        // 接近底部时自动加载下一页。
        // 放在 Composable 层而不是 item 内部：item 被回收会中断协程，
        // 而在 item 里自增 page 还会因为重组反复触发。
        LaunchedEffect(listState, filtered.size, hasMore) {
            snapshotFlow {
                val info = listState.layoutInfo
                val last = info.visibleItemsInfo.lastOrNull()?.index ?: 0
                last to info.totalItemsCount
            }.collect { (last, total) ->
                if (hasMore && total > 0 && last >= total - 6) {
                    page += 1
                }
            }
        }

        LazyColumn(
            Modifier.fillMaxSize(),
            state = listState,
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 108.dp),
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
                            Text("音色", style = MaterialTheme.typography.titleLarge)
                            Text(
                                "${config.name} · ${voices.size} 个",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        IconButton(onClick = { vm.refreshVoices(config) }, enabled = !loading) {
                            if (loading) {
                                CircularProgressIndicator(Modifier.size(17.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.Filled.Refresh, "刷新")
                            }
                        }
                    }
                }
            }

            // 搜索
            item {
                StaggerIn(1) {
                    GlassField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = "搜索名称或 Voice ID",
                        trailing = { Icon(Icons.Filled.Search, null, Modifier.size(18.dp)) },
                    )
                }
            }

            // 语言筛选
            if (langs.size > 1) {
                item {
                    StaggerIn(2) {
                        androidx.compose.foundation.layout.FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            FilterChip(
                                selected = langFilter == null,
                                onClick = { langFilter = null },
                                label = { Text("全部", style = MaterialTheme.typography.labelSmall) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.secondary.copy(alpha = 0.18f),
                                ),
                            )
                            langs.take(6).forEach { l ->
                                FilterChip(
                                    selected = langFilter == l,
                                    onClick = { langFilter = if (langFilter == l) null else l },
                                    label = { Text(l, style = MaterialTheme.typography.labelSmall) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.secondary.copy(alpha = 0.18f),
                                    ),
                                )
                            }
                        }
                    }
                }
            }

            // 手动添加
            item {
                StaggerIn(3) {
                    GhostPill(
                        text = "手动添加 Voice ID",
                        onClick = { showManual = true },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            // 音色列表
            if (filtered.isEmpty()) {
                item {
                    GlassPanel(padding = 24, corner = 22) {
                        Text(
                            if (voices.isEmpty()) "还没有音色" else "没有匹配的音色",
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            if (voices.isEmpty()) "点击右上角刷新自动获取" else "换个关键词试试",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            } else {
                items(visible, key = { it.id }) { v ->
                    val selected = st.active.voiceId == v.voiceId && st.active.configId == config.id
                    GlassPanel(
                        onClick = { vm.selectVoice(config.id, v.voiceId) },
                        padding = 14,
                        corner = 20,
                        strong = selected,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                Modifier
                                    .size(40.dp)
                                    .background(voiceColor(v.name).copy(alpha = 0.24f), CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    v.name.take(1).uppercase(),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        v.name,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                    )
                                    if (selected) {
                                        Spacer(Modifier.width(6.dp))
                                        Icon(
                                            Icons.Filled.Check, null,
                                            Modifier.size(13.dp),
                                            tint = MaterialTheme.colorScheme.secondary,
                                        )
                                    }
                                }
                                Text(
                                    v.voiceId,
                                    style = MonoStyle,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                val sub = listOfNotNull(v.language, v.gender, v.description?.take(20))
                                    .joinToString(" · ")
                                if (sub.isNotBlank()) {
                                    Text(
                                        sub,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            IconButton(
                                onClick = { scope.launch { vm.toggleFavorite(v.id) } },
                            ) {
                                Icon(
                                    if (v.id in st.voiceUsage.favorites)
                                        androidx.compose.material.icons.Icons.Filled.Star
                                    else androidx.compose.material.icons.Icons.Filled.StarBorder,
                                    "收藏",
                                    Modifier.size(18.dp),
                                    tint = if (v.id in st.voiceUsage.favorites)
                                        MaterialTheme.colorScheme.tertiary
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            IconButton(
                                onClick = {
                                    vm.selectVoice(config.id, v.voiceId)
                                    nav.navigate("preview")
                                },
                            ) {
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

            // 加载更多：由列表状态驱动，不在 item 里副作用自增
            if (hasMore) {
                item {
                    Box(
                        Modifier.fillMaxWidth().padding(vertical = 18.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    }
                }
            } else if (filtered.isNotEmpty()) {
                item {
                    Text(
                        "共 ${filtered.size} 个音色",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    )
                }
            }

            item { Spacer(Modifier.height(20.dp)) }
        }
    }

    if (showManual) {
        ManualVoiceSheet(
            onDismiss = { showManual = false },
            onAdd = { vid, nm, desc, lang ->
                vm.addManualVoice(config!!, vid, nm, desc, lang)
                showManual = false
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ManualVoiceSheet(
    onDismiss: () -> Unit,
    onAdd: (String, String, String?, String?) -> Unit,
) {
    var vid by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var desc by remember { mutableStateOf("") }
    var lang by remember { mutableStateOf("zh") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            Modifier.padding(horizontal = 20.dp).padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("手动添加音色", style = MaterialTheme.typography.titleLarge)
            Text(
                "Voice ID 请查阅厂商文档",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            GlassField(vid, { vid = it }, "Voice ID *", label = "Voice ID", mono = true)
            GlassField(name, { name = it }, "显示名称", label = "名称")
            GlassField(desc, { desc = it }, "描述", label = "描述")
            GlassField(lang, { lang = it }, "zh", label = "语言代码")
            BlackPill(
                text = "添加",
                enabled = vid.isNotBlank(),
                onClick = {
                    onAdd(
                        vid.trim(),
                        name.trim(),
                        desc.takeIf { it.isNotBlank() },
                        lang.takeIf { it.isNotBlank() },
                    )
                },
            )
        }
    }
}

private fun voiceColor(name: String): Color {
    val palette = listOf(GlowViolet, GlowCyan, GlowBlue, Color(0xFFF4C5A8), Color(0xFFC8B8E0))
    val h = name.hashCode().let { if (it < 0) -it else it }
    return palette[h % palette.size]
}
