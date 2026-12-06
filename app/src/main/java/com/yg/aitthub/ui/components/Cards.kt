package com.yg.aitthub.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.yg.aitthub.ui.theme.Motion

/**
 * 卡片：规范 feature-card。
 * 白底 + 1px hairline + 16dp 圆角，无阴影。
 * 按压时极轻微缩放（0.99），保持克制。
 */
@Composable
fun EditorialCard(
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    highlighted: Boolean = false,
    padding: Int = 20,
    content: @Composable ColumnScope.() -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.99f else 1f,
        animationSpec = Motion.press(),
        label = "press",
    )

    val shape = RoundedCornerShape(16.dp)
    val bg = if (highlighted) MaterialTheme.colorScheme.primaryContainer
    else MaterialTheme.colorScheme.surface
    val borderColor = if (highlighted) MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
    else MaterialTheme.colorScheme.outline

    if (onClick != null) {
        Card(
            onClick = onClick,
            modifier = modifier.fillMaxWidth().scale(scale),
            interactionSource = interaction,
            shape = shape,
            colors = CardDefaults.cardColors(containerColor = bg),
            border = BorderStroke(1.dp, borderColor),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        ) {
            Column(Modifier.padding(padding.dp), content = content)
        }
    } else {
        Card(
            modifier = modifier.fillMaxWidth(),
            shape = shape,
            colors = CardDefaults.cardColors(containerColor = bg),
            border = BorderStroke(1.dp, borderColor),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        ) {
            Column(Modifier.padding(padding.dp), content = content)
        }
    }
}

/**
 * 色球卡：规范 gradient-orb-card。
 * 24dp 圆角、浅底、内部漂浮柔和色球，内容居中或左对齐。
 * 色球是纯装饰，不可用作按钮底或文字色。
 */
@Composable
fun OrbCard(
    orbColors: List<Color>,
    modifier: Modifier = Modifier,
    padding: Int = 24,
    content: @Composable ColumnScope.() -> Unit,
) {
    Box(
        modifier
            .fillMaxWidth()
            .background(
                MaterialTheme.colorScheme.surface,
                RoundedCornerShape(24.dp),
            )
            .border(
                1.dp,
                MaterialTheme.colorScheme.outline,
                RoundedCornerShape(24.dp),
            ),
    ) {
        // 色球铺满整卡（matchParentSize 不参与测量，只做背景层），透明度低不压文字
        AtmosphericOrbs(
            modifier = Modifier.matchParentSize(),
            colors = orbColors,
        )
        Column(
            Modifier.padding(padding.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            content = content,
        )
    }
}

/**
 * 分区标题：规范 caption-uppercase 风格。
 * 大写小字 + 宽字距 + 上下留白，像杂志栏目名。
 * 左侧不再加彩色竖线（那太「卡片式仪表盘」）。
 */
@Composable
fun SectionLabel(
    text: String,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier.fillMaxWidth().padding(top = 8.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        trailing?.invoke()
    }
}

/**
 * 信息行：左标签右值。标签用 muted，值用 ink。
 */
@Composable
fun InfoRow(
    label: String,
    value: String,
    mono: Boolean = false,
    valueColor: Color = Color.Unspecified,
) {
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Text(
            label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(56.dp),
        )
        Text(
            value,
            style = if (mono) com.yg.aitthub.ui.theme.MonoStyle
            else MaterialTheme.typography.bodySmall,
            color = if (valueColor == Color.Unspecified) MaterialTheme.colorScheme.onSurface
            else valueColor,
        )
    }
}

/**
 * 徽章：规范 badge-pill。胶囊形、浅底、大写小字。
 */
@Composable
fun BadgePill(
    text: String,
    modifier: Modifier = Modifier,
    background: Color = Color.Unspecified,
    textColor: Color = Color.Unspecified,
) {
    Box(
        modifier
            .background(
                if (background == Color.Unspecified) MaterialTheme.colorScheme.surfaceVariant
                else background,
                RoundedCornerShape(9999.dp),
            )
            .padding(horizontal = 10.dp, vertical = 4.dp),
    ) {
        Text(
            text.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = if (textColor == Color.Unspecified) MaterialTheme.colorScheme.onSurface
            else textColor,
        )
    }
}
