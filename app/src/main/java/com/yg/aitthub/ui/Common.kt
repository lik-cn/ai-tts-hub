package com.yg.aitthub.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.yg.aitthub.App
import com.yg.aitthub.data.model.ApiConfig
import com.yg.aitthub.data.model.VoiceRecord
import com.yg.aitthub.data.model.VoiceSettings

/** 统一取 ViewModel（单例，跨页面共享状态）。 */
@Composable
fun rememberMainViewModel(): MainViewModel {
    val ctx = LocalContext.current
    val app = ctx.applicationContext as App
    return viewModel(viewModelStoreOwner = ctx as androidx.activity.ComponentActivity, factory = object : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = MainViewModel(app) as T
    })
}

/** 全局消息条：把 ViewModel 的消息显示到 Snackbar。 */
@Composable
fun MessageHost(vm: MainViewModel, snackbar: SnackbarHostState) {
    val m by vm.msg.collectAsStateWithLifecycle()
    LaunchedEffect(m.text) {
        val t = m.text
        if (t != null) {
            snackbar.showSnackbar(t)
            vm.clearMsg()
        }
    }
}

/**
 * 空状态占位。
 *
 * HIG：空态应说明「为什么空」并给出下一步；调用方可通过 hint 提供可操作提示。
 * 默认值保持 null 不变，避免改变既有页面的可见文案。
 */
@Composable
fun EmptyState(text: String, hint: String? = null) {
    Column(
        modifier = Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(text, style = MaterialTheme.typography.titleMedium)
        if (hint != null) {
            Spacer(Modifier.height(8.dp))
            Text(
                hint,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                modifier = Modifier.widthIn(max = 260.dp),
            )
        }
    }
}

/** 记住一个 SnackbarHostState（页面内使用）。 */
@Composable
fun rememberSnackbar(): SnackbarHostState = remember { SnackbarHostState() }

/**
 * 当前生效的「配置 + 音色 + 参数」三元组。
 *
 * 抽取理由：
 * 1. 首页/音色页/参数页/试听页各自抄了一遍同样的三级 fallback 逻辑，
 *    其中任意一处写错就会出现「有配置却没音色」的悬空状态。
 * 2. 原实现每次都 `st.voices.firstOrNull { ... }` 线性扫描近 2000 条，
 *    而且发生在每次重组里。这里改用仓库索引，O(1)。
 */
data class ActiveContext(
    val config: ApiConfig?,
    val voice: VoiceRecord?,
    val settings: VoiceSettings?,
) {
    val ready: Boolean get() = config != null && voice != null
}

/**
 * 解析当前选择。
 *
 * fallback 顺序（顺序本身是产品决策，必须统一）：
 * 1. active 里记录的 config，找不到就用第一个配置
 * 2. active 里记录的 voice，找不到就用该配置下第一个音色
 * 3. 该音色上次保存的参数
 */
@Composable
fun rememberActiveContext(): ActiveContext {
    val vm = rememberMainViewModel()
    val st by vm.state.collectAsStateWithLifecycle()
    val app = LocalContext.current.applicationContext as App

    // 刻意不用 remember：
    // 若以 st.voices 作 key，Compose 会用 List.equals 做 1978 条记录的深比较，
    // 每次重组都比原来那次线性扫描还贵。而这三个查询走的是仓库索引，全是 O(1)，
    // 直接算反而更快、也不会有缓存失效问题。
    val config = st.configs.firstOrNull { it.id == st.active.configId }
        ?: st.configs.firstOrNull()

    val voice = config?.let { cfg ->
        st.active.voiceId?.let { app.repo.voiceOf(cfg.id, it) }
            ?: app.repo.voicesFor(cfg.id).firstOrNull()
    }

    val settings = if (config != null && voice != null) {
        app.repo.settingsFor(config.id, voice.voiceId)
    } else null

    return ActiveContext(config, voice, settings)
}
