package com.yg.aitthub.ui.screens

import android.text.format.DateFormat
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.yg.aitthub.App
import com.yg.aitthub.audio.ProductPlaybackService
import com.yg.aitthub.data.model.AppState
import com.yg.aitthub.data.model.FinishedAudio
import com.yg.aitthub.ui.components.BookCover
import com.yg.aitthub.ui.components.ExperienceAlertDialog as AlertDialog
import com.yg.aitthub.ui.components.LocalStudioBottomInset
import com.yg.aitthub.ui.components.experienceMaterial
import com.yg.aitthub.ui.theme.Motion
import com.yg.aitthub.util.formatDuration
import com.yg.aitthub.util.formatSize
import kotlinx.coroutines.launch

private enum class ShelfFilter(val label: String) {
    BOOKS("按书分组"), RECENT("最近生成"), DIALOGUE("对话播讲"), PREVIEW("试听")
}

private data class ShelfItem(
    val audio: FinishedAudio,
    val group: String,
    val book: String,
    val order: Int,
    val chapter: String = "",
) {
    val playable get() = audio.fileName.endsWith(".wav", ignoreCase = true)
}

// 迁移后旧记录仍然存在，先按 ID 合并再排除回收站，防止已删除章节重新出现。
private fun AppState.shelfItems(): List<ShelfItem> {
    val legacy = products.associateBy { it.id }
    val modern = finishedProducts.associateBy { it.id }
    val trashed = trash.mapTo(mutableSetOf()) { it.productId }
    val bookMap = books.associateBy { it.id }
    val chapterMap = chapters.associateBy { it.id }
    return buildList<ShelfItem> {
        modern.values.forEach { p ->
            if (p.trashedAt != null || p.id in trashed) return@forEach
            val chapter = chapterMap[p.chapterId]
            val old = legacy[p.id]
            val audio = FinishedAudio(
                id = p.id, title = p.title.ifBlank { chapter?.title ?: "未命名成品" },
                text = chapter?.text?.takeIf { it.isNotBlank() } ?: old?.text ?: p.textPreview,
                source = p.sourceTag.ifBlank { old?.source ?: "chapter" },
                providerId = p.providerIds.firstOrNull().orEmpty(),
                voiceName = p.voiceNames.joinToString("、").ifBlank { old?.voiceName.orEmpty() },
                createdAt = p.createdAt, sizeBytes = p.sizeBytes, durationMs = p.durationMs,
                fileName = p.fileName,
            )
            add(ShelfItem(audio, "book:${p.bookId}", bookMap[p.bookId]?.title ?: "未分组",
                chapter?.order ?: Int.MAX_VALUE, chapter?.title.orEmpty()))
        }
        legacy.values.forEach { audio ->
            if (audio.id !in modern && audio.id !in trashed) {
                val source = if (audio.source == "dialogue") "对话播讲" else "试听"
                add(ShelfItem(audio, "source:${audio.source}", source, Int.MAX_VALUE))
            }
        }
    }.sortedByDescending { it.audio.createdAt }
}

/** 首页与成品库共用的可播放条目，按生成时间倒序。 */
internal fun libraryTracks(st: AppState): List<FinishedAudio> =
    st.shelfItems().filter { it.playable }.map { it.audio }

@Composable
fun ProductsScreen(nav: NavController) {
    val ctx = LocalContext.current
    val app = ctx.applicationContext as App
    val state by app.repo.state.collectAsStateWithLifecycle()
    val player = app.productPlayer
    val current by player.current.collectAsStateWithLifecycle()
    val playing by player.playing.collectAsStateWithLifecycle()
    val preparing by player.preparing.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val shelf = remember(state.products, state.finishedProducts, state.books, state.chapters, state.trash) {
        state.shelfItems()
    }
    var filter by rememberSaveable { mutableStateOf(ShelfFilter.BOOKS) }
    var query by rememberSaveable { mutableStateOf("") }
    var searching by rememberSaveable { mutableStateOf(false) }
    var selecting by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf(emptySet<String>()) }
    var pendingDelete by remember { mutableStateOf(emptySet<String>()) }
    val listState = rememberLazyListState()
    val groups = remember(shelf, filter, query) {
        val term = query.trim()
        val matches = shelf.filter { item ->
            val audio = item.audio
            val matchSource = when (filter) {
                ShelfFilter.DIALOGUE -> audio.source == "dialogue"
                ShelfFilter.PREVIEW -> audio.source == "preview"
                else -> true
            }
            matchSource && (term.isEmpty() || audio.title.contains(term, true) ||
                item.book.contains(term, true) || item.chapter.contains(term, true) ||
                audio.voiceName.contains(term, true) || DateFormat.format("yyyy-MM-dd", audio.createdAt).contains(term))
        }
        if (filter == ShelfFilter.BOOKS) {
            matches.groupBy { it.group }.mapValues { (_, rows) -> rows.sortedBy { it.order } }
        } else matches.groupBy { DateFormat.format("yyyy-MM-dd", it.audio.createdAt).toString() }
    }
    val visible = remember(groups) { groups.values.flatten() }
    val queue = remember(visible) { visible.filter { it.playable }.map { it.audio } }
    fun finishSelection() {
        selected = emptySet()
        selecting = false
    }
    fun clearSearch() {
        searching = false
        query = ""
    }
    BackHandler(enabled = selecting || searching) {
        if (selecting) finishSelection() else clearSearch()
    }
    LaunchedEffect(visible) {
        if (selecting) {
            selected = selected.intersect(visible.map { it.audio.id }.toSet())
            if (visible.isEmpty()) finishSelection()
        }
    }
    val colors = MaterialTheme.colorScheme
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().padding(horizontal = Motion.SCREEN_GUTTER.dp)) {
            Row(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (selecting) {
                    IconButton(onClick = ::finishSelection) { Icon(Icons.Default.Close, "退出多选") }
                    Text("已选 ${selected.size} 项", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                    val all = selected.size == visible.size
                    TextButton(onClick = {
                        selected = if (all) emptySet() else visible.mapTo(mutableSetOf()) { it.audio.id }
                    }) { Text(if (all) "取消全选" else "全选") }
                    IconButton(enabled = selected.isNotEmpty(), onClick = { pendingDelete = selected }) {
                        Icon(Icons.Default.Delete, "删除所选", tint = if (selected.isEmpty()) colors.outline else colors.error)
                    }
                } else {
                    Column(Modifier.weight(1f)) {
                        Text("成品库", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                        val total = remember(shelf) { shelf.sumOf { it.audio.durationMs.coerceAtLeast(0) } }
                        Text("${shelf.size} 条成品" + if (total > 0) "  ·  ${formatDuration(total)}" else "",
                            style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                    }
                    if (shelf.isNotEmpty()) {
                        IconButton(onClick = { if (searching) clearSearch() else searching = true }) {
                            Icon(if (searching) Icons.Default.Close else Icons.Default.Search,
                                if (searching) "关闭搜索" else "搜索成品")
                        }
                        TextButton(enabled = visible.isNotEmpty(), onClick = { selecting = true }) { Text("多选") }
                    }
                }
            }
            if (shelf.isNotEmpty() && !selecting) {
                if (searching) {
                    OutlinedTextField(query, {
                        query = it
                        listState.requestScrollToItem(0)
                    }, Modifier.fillMaxWidth(), singleLine = true, shape = CircleShape,
                        placeholder = { Text("书名、章节、音色、日期") },
                        leadingIcon = { Icon(Icons.Default.Search, null) },
                        trailingIcon = {
                            if (query.isNotEmpty()) IconButton(onClick = { query = "" }) {
                                Icon(Icons.Default.Clear, "清空搜索")
                            }
                        })
                }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(ShelfFilter.entries) { option ->
                        FilterChip(selected = filter == option, onClick = {
                            filter = option
                            listState.requestScrollToItem(0)
                        }, shape = CircleShape, label = { Text(option.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = colors.primary, selectedLabelColor = colors.onPrimary,
                                containerColor = colors.surfaceVariant.copy(alpha = .65f),
                            ), border = null)
                    }
                }
            }
            LazyColumn(state = listState, modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(bottom = Motion.SCREEN_BOTTOM.dp + LocalStudioBottomInset.current),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (visible.isEmpty()) item {
                    Column(Modifier.fillMaxWidth().padding(vertical = 42.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        if (shelf.isEmpty()) BookCover("成品库", Modifier.size(100.dp, 128.dp))
                        else Icon(Icons.Default.Search, null, Modifier.size(40.dp), tint = colors.primary)
                        Spacer(Modifier.height(16.dp))
                        Text(if (shelf.isEmpty()) "还没有成品" else "没有匹配的成品", style = MaterialTheme.typography.titleMedium)
                        if (shelf.isEmpty()) {
                            Text("试听或对话播讲后，音频会自动保存到这里。", Modifier.padding(top = 6.dp),
                                textAlign = TextAlign.Center, color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                        } else TextButton(onClick = { clearSearch(); filter = ShelfFilter.BOOKS }) { Text("查看全部") }
                    }
                }
                groups.forEach { (group, rows) ->
                    item(key = "heading:$group") {
                        Row(Modifier.padding(top = 14.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(if (filter == ShelfFilter.BOOKS) rows.first().book else group,
                                Modifier.weight(1f), style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${rows.size} 条", style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
                        }
                    }
                    items(rows, key = { "audio:${it.audio.id}" }) { item ->
                        val audio = item.audio
                        val active = current?.id == audio.id
                        fun toggleSelection() {
                            selecting = true
                            selected = if (audio.id in selected) selected - audio.id else selected + audio.id
                        }
                        ProductRow(item, selecting, audio.id in selected, active, playing, preparing,
                            showBook = filter != ShelfFilter.BOOKS,
                            onLongClick = ::toggleSelection,
                            onClick = {
                                when {
                                    selecting -> toggleSelection()
                                    !item.playable -> Toast.makeText(ctx, "当前播放器仅支持 WAV 音频", Toast.LENGTH_SHORT).show()
                                    else -> {
                                        if (!active || player.queueSnapshot() != queue) {
                                            player.setQueue(queue, queue.indexOfFirst { it.id == audio.id })
                                        } else if (!playing && !preparing) player.play()
                                        ProductPlaybackService.start(ctx)
                                        nav.navigate("product_player") { launchSingleTop = true }
                                    }
                                }
                            })
                    }
                }
            }
        }
    }
    if (pendingDelete.isNotEmpty()) {
        AlertDialog(onDismissRequest = { pendingDelete = emptySet() },
            title = { Text("删除 ${pendingDelete.size} 条成品？") },
            text = { Text("选中的音频文件会从设备中永久移除，删除后无法恢复。") },
            dismissButton = { TextButton(onClick = { pendingDelete = emptySet() }) { Text("取消") } },
            confirmButton = {
                TextButton(onClick = {
                    val ids = pendingDelete
                    pendingDelete = emptySet()
                    finishSelection()
                    scope.launch {
                        app.products.deleteMany(ids)
                        val removedCurrent = player.current.value?.id in ids
                        player.removeFromQueue(ids)
                        if (removedCurrent && player.current.value == null) ProductPlaybackService.stop(ctx)
                    }
                }) { Text("确认删除", color = colors.error) }
            })
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ProductRow(
    item: ShelfItem, selecting: Boolean, checked: Boolean, active: Boolean, playing: Boolean,
    preparing: Boolean, showBook: Boolean, onLongClick: () -> Unit, onClick: () -> Unit,
) {
    val audio = item.audio
    val colors = MaterialTheme.colorScheme
    val status = when {
        !item.playable -> "暂不支持播放"
        !active -> ""
        preparing -> "准备中"
        playing -> "播放中"
        else -> "已暂停"
    }
    Row(Modifier.fillMaxWidth()
        .experienceMaterial(selected = checked || (active && !selecting), corner = 16.dp)
        .semantics { stateDescription = if (selecting) (if (checked) "已选" else "未选") else status }
        .combinedClickable(onClick = onClick, onLongClick = onLongClick,
            onLongClickLabel = if (selecting) "切换选择" else "多选")
        .padding(horizontal = 6.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        BookCover(audio.title, Modifier.size(56.dp, 72.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(audio.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold,
                maxLines = 1, overflow = TextOverflow.Ellipsis, color = if (active) colors.primary else colors.onSurface)
            val details = listOfNotNull(if (showBook) item.book else null,
                item.chapter.takeIf { it.isNotBlank() && it != audio.title }, audio.voiceName.takeIf { it.isNotBlank() },
                status.takeIf { it.isNotEmpty() }).joinToString(" · ")
            if (details.isNotEmpty()) Text(details, style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("${formatDuration(audio.durationMs)} · ${formatSize(audio.sizeBytes)} · ${DateFormat.format("MM/dd HH:mm", audio.createdAt)}",
                style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) {
            when {
                selecting -> Checkbox(checked, onCheckedChange = null)
                !item.playable -> Text(audio.fileName.substringAfterLast('.').uppercase(), style = MaterialTheme.typography.labelSmall)
                else -> Icon(if (active && playing) Icons.Default.Equalizer else Icons.Default.PlayArrow,
                    null, Modifier.size(34.dp).background(if (active) colors.primary else colors.surfaceVariant, CircleShape).padding(6.dp),
                    tint = if (active) colors.onPrimary else colors.onSurfaceVariant)
            }
        }
    }
}
