package com.yg.aitthub.ui.components

import com.yg.aitthub.data.model.VisualStyle

/** API 31 has RenderNode invalidation issues; use the conservative Haze 1.5.3 platform floor. */
internal fun canUseBackdropBlur(
    style: VisualStyle,
    lowPowerEffects: Boolean,
    sdkInt: Int,
    hardwareAccelerated: Boolean,
): Boolean = style == VisualStyle.GLASS && !lowPowerEffects && sdkInt >= 32 && hardwareAccelerated
