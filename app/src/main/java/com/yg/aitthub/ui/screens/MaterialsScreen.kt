package com.yg.aitthub.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material3.Icon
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
import com.yg.aitthub.ui.components.ExperienceSurface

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
@Composable
public fun MaterialsScreen(nav: NavController) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val app = ctx.applicationContext as com.yg.aitthub.App
    val st by app.repo.state.collectAsStateWithLifecycle()

    var section by rememberSaveable { mutableIntStateOf(0) }
    val musicState = rememberBgmPanelState(st.bgm.config)
    val soundState = rememberSoundPanelState()

    Column(Modifier.fillMaxSize()) {
        ExperienceSurface(
            Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp),
            corner = 22.dp,
        ) {
            androidx.compose.foundation.layout.Row(Modifier.fillMaxWidth().selectableGroup()) {
                MaterialPool.entries.forEachIndexed { index, pool ->
                    Tab(
                        modifier = Modifier.weight(1f),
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
