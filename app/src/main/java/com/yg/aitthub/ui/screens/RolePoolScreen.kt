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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.yg.aitthub.data.model.PoolRole
import com.yg.aitthub.data.model.RolePool
import com.yg.aitthub.data.model.VoiceRecord
import com.yg.aitthub.ui.components.BlackPill
import com.yg.aitthub.ui.components.GhostPill
import com.yg.aitthub.ui.components.GlassField
import com.yg.aitthub.ui.components.GlassPanel
import com.yg.aitthub.ui.components.GlassRow
import com.yg.aitthub.ui.components.GlassSection
import com.yg.aitthub.ui.components.GlowBackground
import com.yg.aitthub.ui.components.StaggerIn
import com.yg.aitthub.ui.rememberMainViewModel
import com.yg.aitthub.ui.theme.GlowCyan
import com.yg.aitthub.ui.theme.GlowViolet
import kotlinx.coroutines.launch
import java.util.UUID

/**
 * 角色池：按书籍/项目分组保存角色设定。
 *
 * 每个池有自己的旁白 + N 个角色，用户只填名称+选音色，
 * 保存后下次打开软件直接用，不用重填。
 */
@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun RolePoolScreen(nav: NavController) {
    val ctx = LocalContext.current
    val app = ctx.applicationContext as com.yg.aitthub.App
    val vm = rememberMainViewModel()
    val st by vm.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()

    var editing by remember { mutableStateOf<RolePool?>(null) }
    var showCreate by remember { mutableStateOf(false) }

    Box(Modifier.fillMaxSize()) {
        GlowBackground()

        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 100.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                StaggerIn(0) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { nav.popBackStack() }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回")
                        }
                        Column(Modifier.weight(1f)) {
                            Text("角色池", style = MaterialTheme.typography.titleLarge)
                            Text(
                                "${st.rolePools.size} 个分组",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        GhostPill(
                            text = "新建",
                            height = 36,
                            onClick = { showCreate = true },
                        )
                    }
                }
            }

            item {
                StaggerIn(1) {
                    GlassPanel(padding = 16, corner = 20) {
                        Text(
                            "每个池保存一本书的角色设定：旁白 + 若干角色。保存后下次打开直接用，不用重填。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            if (st.rolePools.isEmpty()) {
                item {
                    StaggerIn(2) {
                        GlassPanel(padding = 24, corner = 22) {
                            Text("还没有角色池", style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.height(6.dp))
                            Text(
                                "点击右上角「新建」，为你的书创建一个角色分组",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            } else {
                items(st.rolePools, key = { it.id }) { pool ->
                    StaggerIn(2) {
                        GlassPanel(padding = 18, corner = 22) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    Modifier
                                        .size(38.dp)
                                        .background(
                                            GlowViolet.copy(alpha = 0.22f),
                                            RoundedCornerShape(12.dp),
                                        ),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        pool.name.take(1),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        pool.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Medium,
                                    )
                                    Text(
                                        "旁白 ${pool.narrator.name} · ${pool.roles.size} 个角色",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                TextButton(onClick = { editing = pool }) {
                                    Text("编辑", style = MaterialTheme.typography.labelMedium)
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                GhostPill(
                                    text = "用于对话",
                                    height = 36,
                                    onClick = {
                                        scope.launch {
                                            // 保存完成后再导航，避免对话页读到旧的选中池
                                            app.repo.saveSelectedRolePool(pool.id)
                                            nav.navigate("dialogue")
                                        }
                                    },
                                    modifier = Modifier.weight(1f),
                                )
                                TextButton(onClick = {
                                    scope.launch { app.repo.deleteRolePool(pool.id) }
                                }) {
                                    Text(
                                        "删除",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.error,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(20.dp)) }
        }
    }

    if (showCreate) {
        CreatePoolDialog(
            onDismiss = { showCreate = false },
            onCreate = { name ->
                scope.launch {
                    val narrator = PoolRole("", "", "")
                    val pool = RolePool(
                        id = UUID.randomUUID().toString(),
                        name = name,
                        narrator = narrator,
                    )
                    app.repo.saveRolePool(pool)
                    showCreate = false
                    editing = pool
                }
            },
        )
    }

    editing?.let { pool ->
        PoolEditorDialog(
            pool = pool,
            voices = st.voices,
            onDismiss = { editing = null },
            onSave = { updated ->
                scope.launch {
                    app.repo.saveRolePool(updated)
                    editing = null
                }
            },
        )
    }
}


/**
 * 角色池编辑器：旁白 + 角色列表。
 * 每个角色只需填名字、选音色。
 */
@Composable
private fun PoolEditorDialog(
    pool: RolePool,
    voices: List<VoiceRecord>,
    onDismiss: () -> Unit,
    onSave: (RolePool) -> Unit,
) {
    var name by remember { mutableStateOf(pool.name) }
    var narrator by remember { mutableStateOf(pool.narrator) }
    var roles by remember { mutableStateOf(pool.roles) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("编辑角色池") },
        text = {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                item {
                    GlassField(
                        value = name,
                        onValueChange = { name = it },
                        label = "分组名称",
                        placeholder = "如：三国演义",
                    )
                }
                item {
                    Text(
                        "旁白（唯一）",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Medium,
                    )
                }
                item {
                    RoleEditorRow(
                        label = "旁白名称",
                        role = narrator,
                        voices = voices,
                        onChange = { narrator = it },
                    )
                }
                item {
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            "角色 · ${roles.size}",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Medium,
                        )
                        TextButton(onClick = {
                            roles = roles + PoolRole("", "", "")
                        }) {
                            Icon(Icons.Filled.Add, null, Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("添加", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
                items(roles.withIndex().toList(), key = { it.index }) { indexed ->
                    val role = indexed.value
                    val idx = indexed.index
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RoleEditorRow(
                            label = "角色名称",
                            role = role,
                            voices = voices,
                            onChange = { updated ->
                                roles = roles.mapIndexed { i, r -> if (i == idx) updated else r }
                            },
                        )
                        IconButton(onClick = { roles = roles.filterIndexed { i, _ -> i != idx } }) {
                            Icon(
                                Icons.Filled.Delete, "删除",
                                Modifier.size(16.dp),
                                tint = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onSave(
                        pool.copy(
                            name = name.trim(),
                            narrator = narrator,
                            roles = roles.filter { it.name.isNotBlank() && it.voiceId.isNotBlank() },
                            updatedAt = System.currentTimeMillis(),
                        )
                    )
                },
                enabled = name.isNotBlank(),
            ) { Text("保存") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

/** 单个角色编辑行：名称 + 音色选择 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun RoleEditorRow(
    label: String,
    role: PoolRole,
    voices: List<VoiceRecord>,
    onChange: (PoolRole) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    var search by remember { mutableStateOf("") }
    val selectedVoice = voices.firstOrNull { it.configId == role.configId && it.voiceId == role.voiceId }

    Column(Modifier.fillMaxWidth()) {
        OutlinedTextField(
            value = role.name,
            onValueChange = { onChange(role.copy(name = it)) },
            label = { Text(label) },
            placeholder = { Text("如：诸葛亮") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyMedium,
        )
        TextButton(onClick = { expanded = !expanded }) {
            Text(
                selectedVoice?.name ?: "选择音色",
                style = MaterialTheme.typography.labelMedium,
            )
        }
        if (expanded) {
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                placeholder = { Text("搜索音色名称 / Voice ID") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                textStyle = MaterialTheme.typography.bodySmall,
                leadingIcon = {
                    Icon(
                        androidx.compose.material.icons.Icons.Filled.Search, null,
                        Modifier.size(16.dp),
                    )
                },
            )
            androidx.compose.foundation.layout.FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.padding(vertical = 4.dp),
            ) {
                val matches = voices.filter { v ->
                    search.isBlank() || v.name.contains(search, true) ||
                            v.voiceId.contains(search, true) ||
                            v.tags.any { it.contains(search, true) }
                }
                matches.take(60).forEach { v ->
                    androidx.compose.material3.FilterChip(
                        selected = v.configId == role.configId && v.voiceId == role.voiceId,
                        onClick = {
                            onChange(role.copy(configId = v.configId, voiceId = v.voiceId))
                            expanded = false
                            search = ""
                        },
                        label = { Text(v.name, style = MaterialTheme.typography.labelSmall) },
                    )
                }
            }
            val matchesSize = voices.filter { v ->
                search.isBlank() || v.name.contains(search, true) ||
                        v.voiceId.contains(search, true) ||
                        v.tags.any { it.contains(search, true) }
            }.size
            if (matchesSize > 60) {
                Text(
                    "仅显示前 60 个，输入关键词缩小范围",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun CreatePoolDialog(onDismiss: () -> Unit, onCreate: (String) -> Unit) {
    var name by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("新建角色池") },
        text = {
            GlassField(
                value = name,
                onValueChange = { name = it },
                placeholder = "如：三国演义 / 书籍A",
                label = "分组名称",
            )
        },
        confirmButton = {
            TextButton(onClick = { if (name.isNotBlank()) onCreate(name.trim()) }, enabled = name.isNotBlank()) {
                Text("创建")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}
