package com.yg.aitthub.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * Liquid Glass 配色。
 *
 * 设计依据：Apple Human Interface Guidelines 的材质与色彩章节。
 *
 * 三条原则：
 * 1. 画布是「空气」不是「纸」—— 中性、极浅、带一点冷调，
 *    让玻璃表面浮起来时有东西可透。
 * 2. 玻璃本身几乎无色，颜色来自它折射的东西。
 *    所以面板底色是白的高透明度，而非某种彩色。
 * 3. 彩色只用于「有含义的地方」：状态、强调、选中。
 *    大面积铺色会让玻璃失去层次。
 */

// ---------- 画布 ----------

/** 主画布：iOS 的 systemGroupedBackground，中性偏冷 */
val Canvas = Color(0xFFF2F2F7)
/** 浅一档，用于分层 */
val CanvasSoft = Color(0xFFF8F8FB)
/** 深一档，用于边缘与凹陷 */
val CanvasDeep = Color(0xFFE5E5EA)

/** 深色画布：不是纯黑，留一点呼吸 */
val DarkCanvas = Color(0xFF0B0B0F)
val DarkCanvasSoft = Color(0xFF141419)
val DarkCanvasDeep = Color(0xFF05050A)

// ---------- 折射光源 ----------
// Liquid Glass 的关键：玻璃后面要有东西可折射。
// 这些色只出现在背景光场里，透明度很低。

val TintBlue = Color(0xFF0A84FF)
val TintIndigo = Color(0xFF5E5CE6)
val TintTeal = Color(0xFF40C8E0)
val TintPink = Color(0xFFFF375F)
val TintGreen = Color(0xFF30D158)
val TintOrange = Color(0xFFFF9F0A)

/** 背景光场的默认色序：蓝 → 靛 → 青，冷调为主 */
val LightField = listOf(TintBlue, TintIndigo, TintTeal)

// ---------- 玻璃材质 ----------
// 三层叠加：底色（透）+ 边缘镜面（亮）+ 内侧高光（更亮）。

/** 主面板底色：白，高透明 */
val GlassFill = Color(0xA6FFFFFF)        // 65%
/** 次级面板 */
val GlassFillSoft = Color(0x8CFFFFFF)    // 55%
/** 强调面板（选中/浮起） */
val GlassFillStrong = Color(0xCCFFFFFF)  // 80%
/** 深色模式玻璃 */
val DarkGlass = Color(0x8C1C1C22)
val DarkGlassSoft = Color(0x731C1C22)
val DarkGlassStrong = Color(0xB31C1C22)

/** 镜面边：左上亮到右下暗，模拟光打在玻璃棱上 */
val SpecularTop = Color(0xF2FFFFFF)
val SpecularBottom = Color(0x33FFFFFF)
val SpecularTopDark = Color(0x40FFFFFF)
val SpecularBottomDark = Color(0x0DFFFFFF)

/** 内侧高光：紧贴边缘的一条更亮的线 */
val InnerGlow = Color(0x66FFFFFF)
/** 内侧阴影：玻璃的厚度 */
val InnerShade = Color(0x0A000000)

// ---------- 文字 ----------
// HIG：正文用高对比近黑，不用纯黑；次要信息降一档但不发灰到看不清。

val Ink = Color(0xFF1D1D1F)
val InkSoft = Color(0xFF3A3A3C)
val Muted = Color(0xFF6E6E73)
val MutedSoft = Color(0xFF8E8E93)

val DarkInk = Color(0xFFF5F5F7)
val DarkInkSoft = Color(0xFFD1D1D6)
val DarkMuted = Color(0xFF98989D)

// ---------- 控件 ----------

/** 输入框：比玻璃更实一点，因为要装文字 */
val FieldFill = Color(0x8CFFFFFF)
val FieldFillAlt = Color(0x66FFFFFF)
val DarkField = Color(0x8C2C2C33)

/** 主按钮：深色玻璃胶囊（不是纯黑，纯黑在浅底上太硬） */
val PillBlack = Color(0xFF1D1D1F)
val PillBlackPressed = Color(0xFF000000)
val DarkPill = Color(0xFFF5F5F7)
val DarkPillText = Color(0xFF1D1D1F)

/** 次要胶囊 */
val PillGhost = Color(0x66FFFFFF)

// ---------- 语义 ----------

val AccentGreen = Color(0xFF30D158)
val AccentGreenDeep = Color(0xFF248A3D)
val AccentBlue = Color(0xFF0A84FF)
val AccentTeal = Color(0xFF30B0C7)

val Danger = Color(0xFFFF453A)
val Success = Color(0xFF30D158)
val Warning = Color(0xFFFF9F0A)

// ---------- 分隔 ----------

val Hairline = Color(0x1F000000)
val HairlineSoft = Color(0x0F000000)
val DarkHairline = Color(0x2EFFFFFF)

// ---------- 主题内部引用（保留旧名，避免改动面扩散） ----------

val Color_White = Color(0xFFFFFFFF)
val Color_OutlineLight = Color(0x33000000)
val Color_OutlineSoft = Color(0x1A000000)
val Color_OutlineDark = Color(0x33FFFFFF)
val Color_OutlineDarkSoft = Color(0x1AFFFFFF)
val Color_ErrorSoft = Color(0x1AFF453A)
val Color_ErrorSoftDark = Color(0x33FF453A)

// 旧名兼容
val CanvasWarm = Canvas
val GlassEdge = SpecularTop
val GlassEdgeSoft = SpecularBottom
val GlassInnerShadow = InnerShade
val SkyFrom = TintBlue
val SkyTo = CanvasSoft
val GlowWarm = TintOrange
val GlowViolet = TintIndigo
val GlowBlue = TintBlue
val GlowCyan = TintTeal
val GlowPalette = LightField
