package com.yg.aitthub.ui.theme

import androidx.compose.ui.graphics.Color

// 有声书工作室。画布略暖，排版用墨色，深青仅标记操作和当前选择。
val Canvas = Color(0xFFF6F6F0)
val CanvasSoft = Color(0xFFFBFBF7)
val CanvasDeep = Color(0xFFE6EAE4)
val DarkCanvas = Color(0xFF101918)
val DarkCanvasSoft = Color(0xFF16211F)
val DarkCanvasDeep = Color(0xFF0C1312)

val TintBlue = Color(0xFF487E83)
val TintIndigo = Color(0xFF406367)
val TintTeal = Color(0xFF72B9AB)
val TintPink = Color(0xFFC87378)
val TintGreen = Color(0xFF37846F)
val TintOrange = Color(0xFFB37432)
val LightField = listOf(TintTeal, TintBlue, TintIndigo)

// 透明材质限于普通列表面板，菜单、对话框等浮层用不透明 surface。
val GlassFill = Color(0xE6FFFFFF)
val GlassFillSoft = Color(0xC7FFFFFF)
val GlassFillStrong = Color(0xFFFFFFFF)
val DarkGlass = Color(0xEB1B2927)
val DarkGlassSoft = Color(0xCC1B2927)
val DarkGlassStrong = Color(0xFF223330)
val SpecularTop = Color(0xD9FFFFFF)
val SpecularBottom = Color(0x167C918B)
val SpecularTopDark = Color(0x24D2F0E9)
val SpecularBottomDark = Color(0x10D2F0E9)
val InnerGlow = Color(0x40FFFFFF)
val InnerShade = Color(0x0A0C2723)

val Ink = Color(0xFF162B28)
val InkSoft = Color(0xFF334844)
val Muted = Color(0xFF51645F)
val MutedSoft = Color(0xFF5A6966)
val DarkInk = Color(0xFFF1F6F2)
val DarkInkSoft = Color(0xFFD7E5DE)
val DarkMuted = Color(0xFFB0C3BD)

val FieldFill = Color(0xFFEBF0EB)
val FieldFillAlt = Color(0xFFDCE8E2)
val DarkField = Color(0xFF263633)
val PillBlack = Color(0xFF08645B)
val PillBlackPressed = Color(0xFF034C45)
val DarkPill = Color(0xFF87DFCD)
val DarkPillText = Color(0xFF082F29)
val PillGhost = FieldFill

val AccentGreen = Color(0xFF187553)
val AccentGreenDeep = Color(0xFF0D5840)
val AccentBlue = Color(0xFF315F63)
val AccentTeal = Color(0xFF14675B)
val Danger = Color(0xFFAC3037)
val Success = AccentGreen
val Warning = Color(0xFF91520D)
val Hairline = Color(0x25162B28)
val HairlineSoft = Color(0x15162B28)
val DarkHairline = Color(0x29E1F2EB)

val Color_White = Color.White
val Color_OutlineLight = Color(0xFF71837E)
val Color_OutlineSoft = Color(0xFFD9E1DB)
val Color_OutlineDark = Color(0xFF8DA49E)
val Color_OutlineDarkSoft = Color(0xFF354641)
val Color_ErrorSoft = Color(0xFFFFE4E2)
val Color_ErrorSoftDark = Color(0xFF512125)

// 保留已有页面引用的名称。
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

// APPLE 保留独立的系统蓝和浅色分组列表。
val AppleBlue = Color(0xFF0066CC)
val AppleBlueDeep = Color(0xFF00509E)
val AppleInk = Color(0xFF1D1D1F)
val AppleMuted = Color(0xFF5C606A)
val AppleCanvas = Color(0xFFF4F5F8)
val AppleCard = Color.White
val AppleFill = Color(0xFFEDEFF4)
val AppleHairline = Color(0xFFDDE0E6)

// DARK 保持紧凑的几何比例，与系统深色模式独立。
val ToolCanvas = Color(0xFF0C1112)
val ToolCard = Color(0xFF171F20)
val ToolRaised = Color(0xFF222E30)
val ToolAccent = Color(0xFF80D8C9)
val ToolAccentSoft = Color(0xFF1F423E)
val ToolInk = Color(0xFFF0F5F3)
val ToolMuted = Color(0xFFACBFBB)
val ToolHairline = Color(0xFF879B98)
val ToolHairlineSoft = Color(0xFF314041)

// 播放器皮肤与工作室主题独立。
val SpotifyGreen = Color(0xFF1ED760)
val SpotifyBase = Color(0xFF121212)
val SpotifySurface = Color(0xFF181818)
val SpotifyElevated = Color(0xFF1F1F1F)
val SpotifyText = Color(0xFFFFFFFF)
val SpotifyMuted = Color(0xFFB3B3B3)
val SpotifyBorder = Color(0xFF7C7C7C)
val SpotifyNegative = Color(0xFFF3727F)

val NeteaseRed = Color(0xFFEC4141)
val NeteaseDeepRed = Color(0xFF7A1C20)
val NeteaseNight = Color(0xFF111114)
val NeteaseSurface = Color(0xCC1A1A20)
val NeteaseInk = Color(0xFFF5F5F7)
val NeteaseMuted = Color(0xFFB8B8C0)
val NeteaseHairline = Color(0x33FFFFFF)
