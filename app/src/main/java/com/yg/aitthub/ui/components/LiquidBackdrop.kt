package com.yg.aitthub.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.unit.dp
import com.yg.aitthub.ui.theme.GlassFill
import com.yg.aitthub.ui.theme.GlassFillStrong
import com.yg.aitthub.ui.theme.LightField
import com.yg.aitthub.ui.theme.SpecularBottom
import com.yg.aitthub.ui.theme.StyleTokens

/** 固定纸面；海玻璃只留一层极淡的色调，不再调度全屏循环动画。 */
@Suppress("UNUSED_PARAMETER") // 保留 animate 供已有调用点具名传参。
@Composable
fun LiquidBackdrop(
    modifier: Modifier = Modifier,
    colors: List<Color> = LightField,
    animate: Boolean = true,
    intensity: Float = 1f,
) {
    val scheme = MaterialTheme.colorScheme
    val tint = colors.firstOrNull()
    val alpha = 0.025f * intensity.coerceIn(0f, 1f)
    val paper = if (StyleTokens.current().useGlassBackdrop && tint != null && alpha > 0f) {
        tint.copy(alpha = alpha).compositeOver(scheme.background)
    } else {
        scheme.background
    }
    Box(modifier.fillMaxSize().background(paper))
}

/** 保留独立 Modifier 入口，使用单层填充和描边。 */
fun Modifier.liquidGlass(
    corner: Int = 26,
    strong: Boolean = false,
    fillOverride: Color? = null,
): Modifier {
    val shape = RoundedCornerShape(corner.dp)
    val fill = fillOverride ?: if (strong) GlassFillStrong else GlassFill
    return clip(shape).background(fill, shape).border(1.dp, SpecularBottom, shape)
}
