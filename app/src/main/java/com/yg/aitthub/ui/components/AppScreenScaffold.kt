package com.yg.aitthub.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.dp
import com.yg.aitthub.ui.theme.Motion

/**
 * 二级页面统一骨架。
 *
 * 抽取理由：13 处返回箭头、7 处 `containerColor = background`、7 处
 * `contentPadding(16/16/20/108)` 在页面里各抄了一遍，任何一处漏改都会让
 * 返回热区、底栏留白或标题排版不一致。这里给 t3/t4 一个唯一入口：
 *
 * - 返回箭头统一 48dp 触控目标、统一中文无障碍标签「返回」
 * - 顶栏背景跟画布走（与已有页面一致），不引入新的材质层级
 * - contentPadding 已把系统 insets 与 16/20/108 的标准留白合成好，
 *   `LazyColumn(contentPadding = padding)` 即可，不再各页写魔法数字
 *
 * 保留各页面自由度：背景光场由调用方在 content 里组合；
 * `onBack` 由调用方决定是 popBackStack 还是先停播放器，行为契约不变。
 *
 * 用法：
 * ```
 * AppScreenScaffold(title = "参数", onBack = { nav.popBackStack() }) { pad ->
 *     Box(Modifier.fillMaxSize()) {
 *         GlowBackground()
 *         LazyColumn(contentPadding = pad) { ... }
 *     }
 * }
 * ```
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppScreenScaffold(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    actions: @Composable RowScope.() -> Unit = {},
    content: @Composable (contentPadding: PaddingValues) -> Unit,
) {
    Scaffold(
        modifier = modifier,
        topBar = {
            AppTopBar(
                title = title,
                subtitle = subtitle,
                onBack = onBack,
                actions = actions,
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { insets ->
        val layoutDirection = LocalLayoutDirection.current
        // 合成 insets + 标准留白：t3/t4 直接拿到可用的 contentPadding。
        val padding = PaddingValues(
            start = Motion.SCREEN_GUTTER.dp + insets.calculateStartPadding(layoutDirection),
            end = Motion.SCREEN_GUTTER.dp + insets.calculateEndPadding(layoutDirection),
            top = Motion.SCREEN_TOP.dp + insets.calculateTopPadding(),
            bottom = Motion.SCREEN_BOTTOM.dp + insets.calculateBottomPadding(),
        )
        content(padding)
    }
}

/** 统一顶栏：48dp 返回热区 + 中文无障碍标签。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppTopBar(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    TopAppBar(
        modifier = modifier,
        title = {
            Column {
                Text(title, style = MaterialTheme.typography.titleLarge)
                if (subtitle != null) {
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        navigationIcon = {
            IconButton(
                onClick = onBack,
                // Material IconButton 默认 48dp 盒子恰好满足 HIG 最小触控目标。
                modifier = Modifier.size(Motion.TOUCH_TARGET.dp),
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "返回",
                )
            }
        },
        actions = actions,
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.background,
            titleContentColor = MaterialTheme.colorScheme.onBackground,
            navigationIconContentColor = MaterialTheme.colorScheme.onBackground,
            actionIconContentColor = MaterialTheme.colorScheme.onBackground,
        ),
    )
}

/** 供不使用 Scaffold 的页面直接取用的标准内容 padding。 */
val AppScreenContentPadding = PaddingValues(
    start = Motion.SCREEN_GUTTER.dp,
    end = Motion.SCREEN_GUTTER.dp,
    top = Motion.SCREEN_TOP.dp,
    bottom = Motion.SCREEN_BOTTOM.dp,
)
