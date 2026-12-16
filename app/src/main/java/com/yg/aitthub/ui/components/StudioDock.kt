package com.yg.aitthub.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.yg.aitthub.data.model.VisualStyle
import com.yg.aitthub.ui.theme.LocalExperience
import com.yg.aitthub.ui.theme.LocalExperienceMotion
import com.yg.aitthub.ui.theme.LocalReduceMotion
import com.yg.aitthub.ui.theme.Motion

data class DockItem(val label: String, val icon: ImageVector)

/** Same live component in the shell and in the isolated appearance preview. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun StudioDock(
    items: List<DockItem>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: ((Int) -> Unit)? = null,
    itemOverlay: @Composable (Int) -> Unit = {},
) {
    if (items.isEmpty()) return
    val colors = MaterialTheme.colorScheme
    val reduce = LocalReduceMotion.current
    val glass = LocalExperience.current.visualStyle == VisualStyle.GLASS
    val motion = LocalExperienceMotion.current
    val fontScale = LocalDensity.current.fontScale
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val step = maxWidth / items.size
        val stacked = step < 76.dp || fontScale > 1.25f
        val indicator by animateDpAsState(step * selectedIndex.coerceIn(items.indices) + 3.dp,
            if (reduce) snap() else Motion.dock(motion.springDamping), label = "dock selection")
        ExperienceSurface(Modifier.fillMaxWidth(), corner = 30.dp, backdropBlur = true) {
            Box(Modifier.fillMaxWidth()) {
                Box(Modifier.matchParentSize()) {
                    Box(Modifier.offset(x = indicator).width((step - 6.dp).coerceAtLeast(0.dp))
                        .fillMaxHeight().padding(vertical = 5.dp)
                        .experienceMaterial(inset = !glass, selected = true, corner = if (glass) 25.dp else 18.dp))
                }
                Row(Modifier.fillMaxWidth().heightIn(min = 68.dp).selectableGroup(),
                    verticalAlignment = Alignment.CenterVertically) {
                    items.forEachIndexed { index, item ->
                        val active = index == selectedIndex
                        val tint by animateColorAsState(if (active) colors.onPrimaryContainer else colors.onSurfaceVariant,
                            if (reduce) snap() else Motion.standard(), label = "dock tint")
                        val scale by animateFloatAsState(if (active && !reduce) 1.08f else 1f,
                            if (reduce) snap() else Motion.press(), label = "dock icon")
                        val icon: @Composable () -> Unit = {
                            Icon(item.icon, null, Modifier.size(22.dp).graphicsLayer { scaleX = scale; scaleY = scale }, tint)
                        }
                        val label: @Composable () -> Unit = {
                            AnimatedVisibility(active,
                                enter = if (reduce) EnterTransition.None else
                                    (if (stacked) expandVertically(Motion.move()) else expandHorizontally(Motion.move())) + fadeIn(),
                                exit = if (reduce) ExitTransition.None else
                                    (if (stacked) shrinkVertically(Motion.move()) else shrinkHorizontally(Motion.move())) + fadeOut()) {
                                Text(item.label, Modifier.padding(start = if (stacked) 0.dp else 5.dp)
                                    .clearAndSetSemantics {}, color = tint,
                                    style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        Box(Modifier.weight(1f)) {
                            val target = Modifier.fillMaxWidth().heightIn(min = 58.dp)
                                .semantics { selected = active; contentDescription = item.label }
                                .combinedClickable(role = Role.Tab,
                                    onLongClickLabel = if (onLongClick == null) null else "快捷操作",
                                    onLongClick = onLongClick?.let { action -> { action(index) } },
                                    onClick = { onSelect(index) }).padding(horizontal = 3.dp, vertical = 6.dp)
                            if (stacked) {
                                Column(target, horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center) { icon(); label() }
                            } else {
                                Row(target, horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically) { icon(); label() }
                            }
                            itemOverlay(index)
                        }
                    }
                }
            }
        }
    }
}
