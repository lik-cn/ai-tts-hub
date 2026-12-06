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

/** 统一取 ViewModel（单例，跨页面共享状态）。 */
@Composable
fun rememberMainViewModel(): MainViewModel {
    val ctx = LocalContext.current
    val app = ctx.applicationContext as App
    return viewModel(factory = object : ViewModelProvider.Factory {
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

/** 空状态占位。 */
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
