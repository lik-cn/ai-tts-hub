package com.yg.aitthub.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.yg.aitthub.server.TtsServerService
import com.yg.aitthub.ui.components.GhostPill
import com.yg.aitthub.ui.components.GlassPanel
import com.yg.aitthub.ui.components.StatusDot
import com.yg.aitthub.ui.components.GlassSection
import com.yg.aitthub.ui.components.StaggerIn
import com.yg.aitthub.ui.rememberMainViewModel
import com.yg.aitthub.ui.theme.MonoStyle

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ServerScreen(nav: NavController) {
    val vm = rememberMainViewModel()
    val st by vm.state.collectAsStateWithLifecycle()
    val ctx = LocalContext.current
    val clipboard = LocalClipboardManager.current

    var running by remember { mutableStateOf(false) }
    var portText by remember { mutableStateOf(st.server.port.toString()) }
    var showRules by remember { mutableStateOf(false) }

    val port = portText.toIntOrNull() ?: st.server.port

    var reachable by remember { mutableStateOf<Boolean?>(null) }
    LaunchedEffect(running, port) {
        if (running) {
            kotlinx.coroutines.delay(400)
            reachable = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                runCatching {
                    val c = java.net.URL("http://127.0.0.1:$port/health")
                        .openConnection() as java.net.HttpURLConnection
                    c.connectTimeout = 1500
                    c.readTimeout = 1500
                    val ok = c.responseCode == 200
                    c.disconnect()
                    ok
                }.getOrDefault(false)
            }
        } else {
            reachable = null
        }
    }

    val statusColor by animateColorAsState(
        targetValue = if (running) MaterialTheme.colorScheme.secondary
        else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = tween(420),
        label = "statusColor",
    )

    val getRule = """{
  "name": "AI-TTS-Hub (GET)",
  "url": "http://127.0.0.1:$port/tts?text={{speakText}}&speed={{speakSpeed}}",
  "contentType": "audio/.*",
  "concurrentTasks": 1
}"""

    val postRule = """{
  "name": "AI-TTS-Hub (POST)",
  "url": "http://127.0.0.1:$port/tts,{\"method\":\"POST\",\"body\":\"{{speakText}}\"}",
  "contentType": "audio/.*",
  "concurrentTasks": 1
}"""

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("本地服务", style = MaterialTheme.typography.titleLarge) },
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
            // 状态卡
            item {
                StaggerIn(0) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .background(
                                MaterialTheme.colorScheme.surface,
                                RoundedCornerShape(16.dp),
                            )
                            .border(
                                1.dp,
                                if (running) MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)
                                else MaterialTheme.colorScheme.outline,
                                RoundedCornerShape(16.dp),
                            )
                            .padding(20.dp),
                    ) {
                        Column {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (running) {
                                    StatusDot(color = MaterialTheme.colorScheme.primary, size = 7.dp)
                                    Spacer(Modifier.width(10.dp))
                                } else {
                                    Box(
                                        Modifier
                                            .size(10.dp)
                                            .background(statusColor.copy(alpha = 0.4f), CircleShape),
                                    )
                                    Spacer(Modifier.width(10.dp))
                                }
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        if (running) "服务运行中" else "服务已停止",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        if (running && reachable == true) "健康检查通过"
                                        else if (running) "正在检查…"
                                        else "点击下方按钮启动",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            Spacer(Modifier.height(12.dp))
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .background(
                                        MaterialTheme.colorScheme.surfaceVariant,
                                        RoundedCornerShape(12.dp),
                                    )
                                    .padding(horizontal = 12.dp, vertical = 9.dp),
                            ) {
                                Text(
                                    "http://127.0.0.1:$port/tts",
                                    style = MonoStyle,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    }
                }
            }

            item {
                StaggerIn(1) {
                    OutlinedTextField(
                        value = portText,
                        onValueChange = { portText = it.filter { c -> c.isDigit() }.take(5) },
                        label = { Text("端口") },
                        supportingText = { Text("1024-65535，Legado 规则需与此一致") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        enabled = !running,
                    )
                }
            }

            // ---- 后台保活 ----
            // ColorOS 对后台有第二层管控：即便前台服务在跑，
            // 没允许自启动 / 没忽略电池优化，锁屏后依然会被掐。
            item {
                StaggerIn(2) {
                    val ignoringBattery = remember {
                        com.yg.aitthub.util.KeepAlive.isIgnoringBatteryOptimizations(ctx)
                    }
                    var batteryGranted by remember { mutableStateOf(ignoringBattery) }

                    if (!batteryGranted) {
                        GlassPanel(padding = 18, corner = 22) {
                            Text(
                                "让服务在后台活下来",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Spacer(Modifier.height(5.dp))
                            Text(
                                if (com.yg.aitthub.util.KeepAlive.isColorOs()) {
                                    "ColorOS 会在锁屏后清理未授权的后台。允许忽略电池优化并打开自启动，服务才不会断。"
                                } else {
                                    "允许忽略电池优化，避免锁屏后服务被系统回收。"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.height(12.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                GhostPill(
                                    text = "忽略电池优化",
                                    onClick = {
                                        if (!com.yg.aitthub.util.KeepAlive
                                                .requestIgnoreBatteryOptimizations(ctx)
                                        ) {
                                            // 已授权或系统不支持时，兜底跳应用详情
                                            com.yg.aitthub.util.KeepAlive.openAppDetails(ctx)
                                        }
                                        batteryGranted = com.yg.aitthub.util.KeepAlive
                                            .isIgnoringBatteryOptimizations(ctx)
                                    },
                                )
                                GhostPill(
                                    text = "自启动管理",
                                    onClick = {
                                        if (!com.yg.aitthub.util.KeepAlive
                                                .openAutoStartSettings(ctx)
                                        ) {
                                            com.yg.aitthub.util.KeepAlive.openAppDetails(ctx)
                                        }
                                    },
                                )
                            }
                        }
                    }
                }
            }

            item {
                StaggerIn(2) {
                    Button(
                        onClick = {
                            if (running) {
                                TtsServerService.stop(ctx)
                                running = false
                            } else {
                                val p = portText.toIntOrNull() ?: 18080
                                vm.saveServer(st.server.copy(port = p))
                                TtsServerService.start(ctx)
                                running = true
                            }
                        },
                        modifier = Modifier.fillMaxWidth().height(50.dp),
                        shape = RoundedCornerShape(9999.dp),
                        colors = if (running) ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer,
                        ) else ButtonDefaults.buttonColors(),
                    ) {
                        Icon(
                            if (running) Icons.Filled.Stop else Icons.Filled.PlayArrow,
                            null, Modifier.size(19.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(if (running) "停止服务" else "启动服务")
                    }
                }
            }

            item { StaggerIn(3) { GlassSection("Legado 朗读规则") } }
            item {
                StaggerIn(4) {
                    GlassPanel(onClick = { showRules = !showRules }) {
                        Column {
                            Text(
                                if (showRules) "收起规则" else "展开导入规则",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                "保存后从 Legado 语音引擎导入",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            item {
                AnimatedVisibility(
                    visible = showRules,
                    enter = fadeIn(tween(240)) + expandVertically(tween(260)),
                    exit = fadeOut(tween(160)) + shrinkVertically(tween(200)),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        RuleBlock(
                            title = "方案 A · GET（推荐）",
                            desc = "{{speakText}} 文本 · {{speakSpeed}} 语速",
                            json = getRule,
                            onCopy = { clipboard.setText(AnnotatedString(getRule)) },
                        )
                        RuleBlock(
                            title = "方案 B · POST 纯文本",
                            desc = "长文本用，不受 URL 长度限制",
                            json = postRule,
                            onCopy = { clipboard.setText(AnnotatedString(postRule)) },
                        )
                    }
                }
            }

            item {
                StaggerIn(5) {
                    GlassPanel {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("工作方式", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "使用当前选中的 API 与音色\n" +
                                        "Legado 传入的语速优先",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(20.dp)) }
        }
    }
}

@Composable
private fun RuleBlock(
    title: String,
    desc: String,
    json: String,
    onCopy: () -> Unit,
) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        ),
        shape = RoundedCornerShape(16.dp),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onCopy, modifier = Modifier.size(30.dp)) {
                    Icon(
                        Icons.Filled.ContentCopy, "复制",
                        Modifier.size(15.dp),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
            }
            Text(
                desc,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Box(
                Modifier
                    .fillMaxWidth()
                    .background(
                        MaterialTheme.colorScheme.background.copy(alpha = 0.6f),
                        RoundedCornerShape(12.dp),
                    )
                    .padding(10.dp),
            ) {
                Text(json, style = MonoStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
