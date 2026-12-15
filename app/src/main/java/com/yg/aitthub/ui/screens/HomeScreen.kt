package com.yg.aitthub.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.yg.aitthub.App
import com.yg.aitthub.audio.ProductPlaybackService
import com.yg.aitthub.ui.StudioViewModel
import com.yg.aitthub.ui.components.BookCover
import com.yg.aitthub.ui.navigateTab
import com.yg.aitthub.util.formatDuration

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun HomeScreen(nav: NavController, studio: StudioViewModel) {
    val context = LocalContext.current
    val app = context.applicationContext as App
    val state by app.repo.state.collectAsStateWithLifecycle()
    val work by studio.studio.collectAsStateWithLifecycle()
    val progress by studio.progress.collectAsStateWithLifecycle()
    val tracks = remember(state.products, state.finishedProducts, state.books, state.chapters, state.trash) { libraryTracks(state) }
    val recent = remember(tracks) { tracks.sortedByDescending { it.createdAt }.take(4) }
    val current by app.productPlayer.current.collectAsStateWithLifecycle()
    val colors = MaterialTheme.colorScheme
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(Modifier.widthIn(max = 720.dp).fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 22.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)) {
            item("title") {
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text("有声书工作室", style = MaterialTheme.typography.displaySmall.copy(fontFamily = FontFamily.Serif),
                        modifier = Modifier.semantics { heading() })
                    Text("导入原文、制作章节，再接着听。", color = colors.onSurfaceVariant)
                }
            }
            item("studio") {
                Card(colors = CardDefaults.cardColors(containerColor = colors.primaryContainer, contentColor = colors.onPrimaryContainer)) {
                    Column(Modifier.fillMaxWidth().padding(19.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            BookCover(work.activeTitle.ifBlank { work.draft.fileName.ifBlank { "工作室" } }, Modifier.size(72.dp, 92.dp))
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                Text(when {
                                    work.producing -> "正在制作"
                                    work.draft.sourceText.isNotBlank() -> "继续制作"
                                    else -> "制作第一章"
                                }, style = MaterialTheme.typography.titleLarge)
                                Text(if (work.producing) work.activeTitle else work.draft.fileName.ifBlank { "导入本地文件或直接粘贴正文" },
                                    maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                        if (work.producing && progress.total > 0) {
                            LinearProgressIndicator(progress = { progress.fraction }, modifier = Modifier.fillMaxWidth())
                        }
                        Button(onClick = { nav.navigateTab("dialogue") }) {
                            Text(if (work.producing) "查看进度" else if (work.draft.sourceText.isNotBlank()) "继续编辑" else "导入或粘贴")
                        }
                    }
                }
            }
            if (current != null) item("continue") {
                FilledTonalButton(onClick = { nav.navigate("product_player") { launchSingleTop = true } }, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Default.GraphicEq, null, Modifier.size(18.dp))
                    Text(" 当前收听：${current?.title.orEmpty()}", Modifier.padding(start = 6.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            item("library-heading") {
                Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("最近成品", style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
                        Text("${tracks.size} 条音频", color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                    }
                    TextButton(onClick = { nav.navigateTab("products") }) { Text("成品库") }
                }
            }
            if (recent.isEmpty()) item("empty") {
                Surface(color = colors.surfaceVariant, shape = MaterialTheme.shapes.medium) {
                    Text("还没有完成的章节。制作结束后会自动保存到成品库。",
                        Modifier.fillMaxWidth().padding(16.dp), color = colors.onSurfaceVariant)
                }
            }
            items(recent, key = { it.id }) { track ->
                Surface(onClick = {
                    val index = tracks.indexOfFirst { it.id == track.id }
                    if (index >= 0) {
                        app.productPlayer.setQueue(tracks, index)
                        ProductPlaybackService.start(context)
                        nav.navigate("product_player") { launchSingleTop = true }
                    }
                }, color = colors.surface, shape = MaterialTheme.shapes.medium) {
                    Row(Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        BookCover(track.title, Modifier.size(42.dp, 52.dp))
                        Column(Modifier.weight(1f).padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(track.title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
                            Text(formatDuration(track.durationMs), color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                        }
                        Icon(Icons.Default.PlayArrow, "播放", tint = colors.primary)
                    }
                }
            }
            item("materials") {
                OutlinedButton(onClick = { nav.navigateTab("materials") }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                    Icon(Icons.Default.LibraryMusic, null, Modifier.size(20.dp))
                    Text("音乐与音效素材", Modifier.padding(start = 8.dp))
                }
            }
        }
    }
}
