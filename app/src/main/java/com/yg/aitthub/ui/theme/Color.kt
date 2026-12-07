package com.yg.aitthub.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * 「柔光玻璃」配色。
 *
 * 规范依据：awesome-design-md / mintlify（浅色大气渐变 + 黑胶囊 CTA）
 * 叠加：framer 的半透明表面手法（translucent surface + 浅边 + 悬浮）
 *
 * 视觉来源是用户提供的参考图：
 * - 暖米色画布 + 斜射光束 + 蓝紫青三色柔光
 * - 半透明磨砂玻璃面板浮在上面
 * - 纯黑胶囊主按钮
 */

// ---- 画布：mintlify 的 hero-sky-to 暖色端 + 更暖的米色 ----
/** 主画布：暖米白（参考图底色） */
val Canvas = Color(0xFFF0E8DE)
/** 浅一档，用于分区交替 */
val CanvasSoft = Color(0xFFF7F2EB)
/** 深一档，用于边缘压暗 */
val CanvasDeep = Color(0xFFE4D9CC)

// ---- 大气渐变：mintlify hero-sky 的冷端 → 暖端 ----
/** 天蓝冷端（mintlify hero-sky-from 提亮） */
val SkyFrom = Color(0xFF8FB0D0)
/** 暖米端（mintlify hero-sky-to） */
val SkyTo = Color(0xFFF5E9D8)

// ---- 柔光三色：参考图的光晕来源 ----
val GlowViolet = Color(0xFF6B5BFE)
val GlowBlue = Color(0xFF4A7DFF)
val GlowCyan = Color(0xFF3EC8E0)
/** 左下角暖补光 */
val GlowWarm = Color(0xFFF0D0B0)

val GlowPalette = listOf(GlowViolet, GlowBlue, GlowCyan)

// ---- 玻璃表面：framer translucent + 参考图的磨砂感 ----
/** 主要面板：高白度半透明，透出背后光晕 */
val GlassFill = Color(0xD9FFFFFF)      // 85% 白
/** 次级面板 */
val GlassFillSoft = Color(0xBFFFFFFF)  // 75% 白
/** 强调面板（选中态） */
val GlassFillStrong = Color(0xF2FFFFFF)
/** 玻璃边缘高光：模拟折射亮边 */
val GlassEdge = Color(0x8CFFFFFF)
val GlassEdgeSoft = Color(0x40FFFFFF)
/** 玻璃内侧暗边，增加厚度感 */
val GlassInnerShadow = Color(0x0F000000)

// ---- 文字：mintlify ink / slate / stone ----
val Ink = Color(0xFF0A0A0A)
val InkSoft = Color(0xFF3A3A3C)
val Muted = Color(0xFF888888)
val MutedSoft = Color(0xFFA8A8AA)

// ---- 控件 ----
/** 输入框浅底（参考图里的灰白输入条） */
val FieldFill = Color(0xFFF2F0ED)
val FieldFillAlt = Color(0xFFEAE7E3)
/** 黑胶囊主按钮：mintlify primary */
val PillBlack = Color(0xFF0A0A0A)
val PillBlackPressed = Color(0xFF000000)
/** 次要胶囊 */
val PillGhost = Color(0x4DFFFFFF)

// ---- 强调：mintlify brand-green 与 brand-tag ----
val AccentGreen = Color(0xFF00D4A4)
val AccentGreenDeep = Color(0xFF00B48A)
val AccentBlue = Color(0xFF3772CF)

// ---- 语义 ----
val Danger = Color(0xFFD45656)
val Success = Color(0xFF1BA673)
val Warning = Color(0xFFC37D0D)

// ---- 分隔线：mintlify hairline ----
val Hairline = Color(0xFFE5E5E5)
val HairlineSoft = Color(0xFFEDEDED)

// ---- 深色模式：mintlify canvas-dark + surface-code ----
val DarkCanvas = Color(0xFF0A0A0A)
val DarkCanvasSoft = Color(0xFF141414)
val DarkGlass = Color(0xCC1C1C1E)
val DarkGlassSoft = Color(0xB31C1C1E)
val DarkField = Color(0xFF242426)
val DarkInk = Color(0xFFFFFFFF)
val DarkMuted = Color(0xFFB3B3B3)
val DarkPill = Color(0xFFFFFFFF)
val DarkPillText = Color(0xFF0A0A0A)
val DarkHairline = Color(0xFF1F1F1F)

// ---- 主题内部引用 ----
val Color_White = Color(0xFFFFFFFF)
val Color_OutlineLight = Color(0xFFE5E5E5)
val Color_OutlineSoft = Color(0xFFEDEDED)
val Color_OutlineDark = Color(0xFF2A2A2C)
val Color_OutlineDarkSoft = Color(0xFF1F1F1F)
val Color_ErrorSoft = Color(0xFFFDE8E8)
val Color_ErrorSoftDark = Color(0xFF3B1A1C)
