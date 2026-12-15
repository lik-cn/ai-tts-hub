package com.yg.aitthub.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController

private enum class MaterialPool(val label: String) {
    MUSIC("音乐池"),
    SOUND("音效池"),
}

/**
 * 素材页 —— 底栏 tab。
 *
 * 规格 §2/§3：音乐池与音效池分段切换，两个池的所有操作都保留；
 * 主界面已处理系统栏与底栏，这里不重复标题、返回键与动态背景。
 * 分段索引与各池面板状态在导航回退/重组时保存，切回来仍在原位置。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
public fun MaterialsScreen(nav: NavController) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val app = ctx.applicationContext as com.yg.aitthub.App
    val st by app.repo.state.collectAsStateWithLifecycle()

    var section by rememberSaveable { mutableIntStateOf(0) }
    val musicState = rememberBgmPanelState(st.bgm.config)
    val soundState = rememberSoundPanelState()

    Column(Modifier.fillMaxSize()) {
        SecondaryTabRow(
            selectedTabIndex = section,
            containerColor = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.primary,
        ) {
            MaterialPool.entries.forEachIndexed { index, pool ->
                Tab(
                    selected = section == index,
                    onClick = { section = index },
                    icon = {
                        Icon(
                            if (pool == MaterialPool.MUSIC) Icons.Filled.LibraryMusic else Icons.Filled.MusicNote,
                            contentDescription = null,
                        )
                    },
                    text = {
                        Text(
                            pool.label,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            fontWeight = if (section == index) FontWeight.SemiBold else FontWeight.Medium,
                        )
                    },
                )
            }
        }

        Column(
            Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(top = 8.dp),
        ) {
            when (section) {
                0 -> BgmPanel(nav, embedded = true, state = musicState)
                else -> SoundPanel(nav, embedded = true, state = soundState)
            }
        }
    }
}
