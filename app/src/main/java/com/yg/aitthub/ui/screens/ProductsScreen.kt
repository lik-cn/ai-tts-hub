package com.yg.aitthub.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.yg.aitthub.App
import com.yg.aitthub.data.model.FinishedAudio
import com.yg.aitthub.ui.components.BlackPill
import com.yg.aitthub.ui.components.GhostPill
import com.yg.aitthub.ui.components.GlassPanel
import com.yg.aitthub.ui.components.LiquidBackdrop
import com.yg.aitthub.ui.components.StaggerIn
import com.yg.aitthub.ui.theme.MonoStyle
import kotlinx.coroutines.launch

/**
 * 成品库页面。
 *
 * 交互：
 * - 单击某条 → 进入播放器页（连同整个队列）
 * - 长按某条 → 进入多选模式，勾选单个或多个
 * - 多选模式下点删除 → 确认弹窗 → 确认后才删
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProductsScreen(nav: NavController) {
    val ctx = LocalContext.current
    val app = ctx.applicationContext as App
    val st by app.repo.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()

    val products = st.products
    val player = app.productPlayer

    // 多选模式
    var selectMode by remember { mutableStateOf(false) }
    var selected = remember { mutableStateOf<Set<String>>(emptySet()) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    // 进入页面时清理孤儿文件
    LaunchedEffect(Unit) { app.products.cleanOrphans() }

    Box(Modifier.fillMaxSize()) {
        LiquidBackdrop()

        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp, end = 16.dp, top = 16.dp, bottom = 108.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // 顶栏
            item {
                StaggerIn(0) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = {
                            if (selectMode) {
                                selectMode = false
                                selected.value = emptySet()
                            } else {
                                nav.popBackStack()
                            }
                        }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回")
                        }
                        Column(Modifier.weight(1f)) {
                            Text(
                                if (selectMode) "已选 ${selected.value.size} 项" else "成品库",
                                style = MaterialTheme.typography.titleLarge,
                            )
                            Text(
                                "${products.size} 条成品 · 长期保留",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (!selectMode && products.isNotEmpty()) {
                            GhostPill(text = "多选", height = 36, onClick = { selectMode = true })
                        }
                    }
                }
            }

            // 空状态
            if (products.isEmpty()) {
                item {
                    StaggerIn(1) {
                        GlassPanel(padding = 28, corner = 24) {
                            Text(
                                "还没有成品",
                                style = MaterialTheme.typography.titleMedium,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                "试听或对话播讲后，成品会自动保存在这里",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
            }

            // 列表
            items(products, key = { it.id }) { p ->
                ProductRow(
                    product = p,
                    selectMode = selectMode,
                    checked = p.id in selected.value,
                    onCheck = {
                        selected.value = if (p.id in selected.value) {
                            selected.value - p.id
                        } else {
                            selected.value + p.id
                        }
                    },
                    onClick = {
                        if (selectMode) {
                            selected.value = if (p.id in selected.value) {
                                selected.value - p.id
                            } else {
                                selected.value + p.id
                            }
                        } else {
                            player.setQueue(products, products.indexOf(p))
                            com.yg.aitthub.audio.ProductPlaybackService.start(ctx)
                            nav.navigate("product_player")
                        }
                    },
                    onLongClick = {
                        selectMode = true
                        selected.value = setOf(p.id)
                    },
                )
            }

            // 多选操作栏
            if (selectMode && products.isNotEmpty()) {
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        GhostPill(
                            text = "全选",
                            modifier = Modifier.weight(1f),
                            onClick = { selected.value = products.map { it.id }.toSet() },
                        )
                        GhostPill(
                            text = "取消",
                            modifier = Modifier.weight(1f),
                            onClick = {
                                selectMode = false
                                selected.value = emptySet()
                            },
                        )
                        BlackPill(
                            text = "删除 (${selected.value.size})",
                            modifier = Modifier.weight(1f),
                            enabled = selected.value.isNotEmpty(),
                            height = 44,
                            onClick = { showDeleteConfirm = true },
                        )
                    }
                }
            }
        }
    }

    // 删除确认弹窗
    if (showDeleteConfirm) {
        AlertDialog(
            shape = MaterialTheme.shapes.large,
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("确认删除") },
            text = {
                Text(
                    "确定删除选中的 ${selected.value.size} 条成品吗？\n\n" +
                            "删除后无法恢复，音频文件会一并从设备中移除。"
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val ids = selected.value
                    scope.launch {
                        app.products.deleteMany(ids)
                        // 若正在播放的曲目被删，停止播放
                        if (player.current.value?.id in ids) player.stop()
                    }
                    showDeleteConfirm = false
                    selectMode = false
                    selected.value = emptySet()
                }) {
                    Text("确认删除", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text("取消") }
            },
        )
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun ProductRow(
    product: FinishedAudio,
    selectMode: Boolean,
    checked: Boolean,
    onCheck: () -> Unit,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    GlassPanel(padding = 14, corner = 20, strong = checked) {
        Row(
            Modifier.combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick,
            ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (selectMode) {
                androidx.compose.material3.Checkbox(
                    checked = checked,
                    onCheckedChange = { onCheck() },
                )
                Spacer(Modifier.width(8.dp))
            } else {
                Box(
                    Modifier
                        .size(40.dp)
                        .background(
                            MaterialTheme.colorScheme.secondary.copy(alpha = 0.16f),
                            CircleShape,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Filled.PlayArrow, null,
                        Modifier.size(20.dp),
                        tint = MaterialTheme.colorScheme.secondary,
                    )
                }
                Spacer(Modifier.width(12.dp))
            }

            Column(Modifier.weight(1f)) {
                Text(
                    product.title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                )
                Spacer(Modifier.height(3.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        com.yg.aitthub.util.formatDuration(product.durationMs),
                        style = MonoStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        if (product.source == "dialogue") "对话播讲" else "试听",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        com.yg.aitthub.util.formatSize(product.sizeBytes),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
