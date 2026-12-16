package com.yg.aitthub.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.yg.aitthub.App
import com.yg.aitthub.audio.ProductPlaybackService
import com.yg.aitthub.ui.StudioViewModel
import com.yg.aitthub.ui.components.BookCover
import com.yg.aitthub.ui.components.ExperienceSurface
import com.yg.aitthub.ui.components.LocalStudioBottomInset
import com.yg.aitthub.ui.navigateTab
import com.yg.aitthub.util.formatDuration

@Composable
internal fun HomeScreen(nav: NavController, studio: StudioViewModel) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val app = context.applicationContext as App
    val state by app.repo.state.collectAsStateWithLifecycle()
    val work by studio.studio.collectAsStateWithLifecycle()
    val progress by studio.progress.collectAsStateWithLifecycle()
    val tracks = remember(state.products, state.finishedProducts, state.books, state.chapters, state.trash) { libraryTracks(state) }
    val recent = remember(tracks) { tracks.sortedByDescending { it.createdAt }.take(5) }
    val current by app.productPlayer.current.collectAsStateWithLifecycle()
    val colors = MaterialTheme.colorScheme

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 22.dp, end = 22.dp, top = 22.dp, bottom = 28.dp + LocalStudioBottomInset.current),
        verticalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        item("masthead") {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("AI TTS HUB", style = MaterialTheme.typography.labelMedium, color = colors.primary, fontWeight = FontWeight.Bold)
                    Text("声音工作台", style = MaterialTheme.typography.headlineLarge, modifier = Modifier.semantics { heading() })
                    Text("把文字，做成可以继续听的声音。", style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                }
                Box(Modifier.size(48.dp).clip(CircleShape).background(colors.primaryContainer), contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.GraphicEq, contentDescription = "声音工作台", tint = colors.onPrimaryContainer, modifier = Modifier.size(25.dp))
                }
            }
        }
        item("workbench") {
            val title = when {
                work.producing -> "正在制作"
                work.draft.sourceText.isNotBlank() -> "继续上次的制作"
                else -> "开始一段新制作"
            }
            val detail = when {
                work.producing -> work.activeTitle.ifBlank { work.draft.fileName }
                work.draft.sourceText.isNotBlank() -> work.draft.fileName.ifBlank { "草稿已保留，继续配置演播" }
                else -> "导入原文，选择音色，逐章生成有声书"
            }
            ExperienceSurface(Modifier.fillMaxWidth(), selected = true, corner = 30.dp) {
                Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        BookCover(work.activeTitle.ifBlank { work.draft.fileName.ifBlank { "声音工作台" } }, Modifier.size(74.dp, 92.dp))
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                            Text(if (work.producing) "STUDIO · ACTIVE" else "STUDIO · YOUR NEXT STORY", style = MaterialTheme.typography.labelSmall,
                                color = colors.onPrimaryContainer, fontWeight = FontWeight.Bold)
                            Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                            Text(detail, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    if (work.producing) {
                        if (progress.total > 0) LinearProgressIndicator(progress = { progress.fraction }, Modifier.fillMaxWidth())
                        Text(if (progress.detail.isNotBlank()) progress.detail else progress.stage.ifBlank { "正在准备音频" }, style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
                    }
                    Button(onClick = { nav.navigateTab("dialogue") }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                        Text(when { work.producing -> "查看制作进度"; work.draft.sourceText.isNotBlank() -> "继续编辑"; else -> "导入或粘贴原文" })
                        Spacer(Modifier.width(8.dp)); Icon(Icons.Default.ArrowForward, contentDescription = null)
                    }
                }
            }
        }
        if (current != null) item("now-playing") {
            ExperienceSurface(Modifier.fillMaxWidth(), corner = 22.dp) {
                Row(Modifier.fillMaxWidth().heightIn(min = 72.dp).padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    BookCover(current!!.title, Modifier.size(48.dp, 54.dp))
                    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                        Text("接着收听", style = MaterialTheme.typography.labelSmall, color = colors.primary)
                        Text(current!!.title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
                    }
                    IconButton(onClick = { nav.navigate("product_player") { launchSingleTop = true } }) {
                        Icon(Icons.Default.Headphones, "打开播放器", tint = colors.primary)
                    }
                }
            }
        }
        item("recent-heading") {
            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("最近完成", style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
                    Text(if (tracks.isEmpty()) "完成的章节会留在这里" else "${tracks.size} 段 · 最近制作的声音", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                }
                TextButton(onClick = { nav.navigateTab("products") }) { Text("全部成品") }
            }
        }
        if (recent.isEmpty()) item("empty-recent") {
            ExperienceSurface(Modifier.fillMaxWidth(), inset = true, corner = 18.dp) {
                Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.LibraryMusic, null, tint = colors.onSurfaceVariant)
                    Text("还没有完成的章节。制作结束后会自动保存到成品库。", Modifier.padding(start = 12.dp), color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
        items(recent, key = { it.id }) { track ->
            ExperienceSurface(
                Modifier.fillMaxWidth(),
                corner = 20.dp,
                onClick = {
                    val index = tracks.indexOfFirst { it.id == track.id }
                    if (index >= 0) {
                        app.productPlayer.setQueue(tracks, index)
                        ProductPlaybackService.start(context)
                        nav.navigate("product_player") { launchSingleTop = true }
                    }
                },
            ) {
                Row(Modifier.fillMaxWidth().heightIn(min = 76.dp).padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    BookCover(track.title, Modifier.size(46.dp, 56.dp))
                    Column(Modifier.weight(1f).padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(track.title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
                        Text("${formatDuration(track.durationMs)}  ·  ${track.voiceName.ifBlank { "有声书" }}", color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Icon(Icons.Default.PlayArrow, "播放 ${track.title}", tint = colors.primary)
                }
            }
        }
        item("materials-link") {
            OutlinedButton(onClick = { nav.navigateTab("materials") }, modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp)) {
                Icon(Icons.Default.LibraryMusic, null, Modifier.size(20.dp))
                Text("管理音乐与音效素材", Modifier.padding(start = 8.dp))
            }
        }
    }
}
