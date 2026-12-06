package com.yg.aitthub.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * ElevenLabs 风格配色（依据 awesome-design-md / design-md/elevenlabs）。
 *
 * 核心原则（规范硬约束）：
 * 1. 暖白画布 + 暖黑墨色，不使用饱和品牌色做 CTA
 * 2. 五种柔和渐变色球（薄荷/蜜桃/薰衣草/天蓝/玫瑰）仅作氛围装饰
 * 3. 渐变色不得用作按钮填充、文字颜色或卡片背景
 * 4. 主按钮是「墨色胶囊」，次按钮是透明描边胶囊
 */

// ---- 基础 ----
val Ink = Color(0xFF0C0A09)            // 最深，display 文字
val InkPrimary = Color(0xFF292524)     // 主按钮底
val InkPrimaryActive = Color(0xFF0C0A09)

val Body = Color(0xFF4E4E4E)           // 正文
val BodyStrong = Color(0xFF292524)     // 强调正文
val Muted = Color(0xFF777169)          // 副标题
val MutedSoft = Color(0xFFA8A29E)      // 禁用

// ---- 画布与表面 ----
val Canvas = Color(0xFFF5F5F5)         // 页面底
val CanvasSoft = Color(0xFFFAFAFA)     // 交替带
val SurfaceCard = Color(0xFFFFFFFF)    // 卡片
val SurfaceStrong = Color(0xFFF0EFED)  // 徽章、图标底
val SurfaceDark = Color(0xFF0C0A09)    // 深色 hero
val SurfaceDarkElevated = Color(0xFF1C1917)

// ---- 分隔线 ----
val Hairline = Color(0xFFE7E5E4)
val HairlineSoft = Color(0xFFF0EFED)
val HairlineStrong = Color(0xFFD6D3D1)

// ---- 文字 ----
val OnPrimary = Color(0xFFFFFFFF)
val OnDark = Color(0xFFFFFFFF)
val OnDarkSoft = Color(0xFFA8A29E)

// ---- 氛围渐变（仅装饰）----
val GradientMint = Color(0xFFA7E5D3)
val GradientPeach = Color(0xFFF4C5A8)
val GradientLavender = Color(0xFFC8B8E0)
val GradientSky = Color(0xFFA8C8E8)
val GradientRose = Color(0xFFE8B8C4)

/** 五种色球的色值表，供随机/按序取用 */
val OrbPalette = listOf(
    GradientMint,
    GradientPeach,
    GradientLavender,
    GradientSky,
    GradientRose,
)

// ---- 语义 ----
val SemanticSuccess = Color(0xFF16A34A)
val SemanticError = Color(0xFFDC2626)
val SemanticWarning = Color(0xFFCA8A04)

// ---- 深色模式映射（保持规范的比例关系，不引入新色相）----
val DarkCanvas = Color(0xFF0C0A09)
val DarkCanvasSoft = Color(0xFF1C1917)
val DarkSurfaceCard = Color(0xFF1C1917)
val DarkSurfaceStrong = Color(0xFF292524)
val DarkHairline = Color(0xFF292524)
val DarkTextPrimary = Color(0xFFF5F5F5)
val DarkTextBody = Color(0xFFD6D3D1)
val DarkTextMuted = Color(0xFFA8A29E)

// ---- 补充：错误容器 ----
val Color_ErrorContainerLight = Color(0xFFFEE2E2)
val Color_ErrorContainerDark = Color(0xFF3B1212)
val Color_DarkPrimary = Color(0xFFF5F5F5)
