package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// COUI 17（ColorOS 17）官方颜色 Token
// 参考：https://costben.github.io/coui17/zh_CN/guide/colors
//
// 说明：
// - 页面背景 / 卡片的实际角色来自实现规范的两层表面体系：页面浅灰 + 卡片纯白（浅色），
//   页面深灰 + 卡片稍亮（深色）。这里 page 使用 COUI `surface` (#F7F7F7) 的浅灰值，
//   深色页面使用实现规范描述的 #1E1E1E 级，卡片使用官方 `surfaceContainer`。
// - 文本颜色按 COUI 的 onSurface / onSurfaceVariantSummary / onSurfaceVariantActions 对齐。

// ===== Light =====
val CouiBackgroundLight = Color(0xFFF7F7F7)
val CouiSurfaceLight = Color(0xFFFFFFFF)
val CouiSurfaceVariantLight = Color(0xFFF0F0F0)
val CouiSurfaceContainerHighLight = Color(0xFFE8E8E8)
val CouiCardBorderLight = Color(0xFFD9D9D9) // outline
val CouiPrimaryLight = Color(0xFF3482FF)
val CouiOnPrimaryLight = Color(0xFFFFFFFF)
val CouiPrimaryContainerLight = Color(0xFF5D9BFF)
val CouiOnPrimaryContainerLight = Color(0xFFFFFFFF)
val CouiTertiaryContainerLight = Color(0xFFEAF2FF)
val CouiOnTertiaryContainerLight = Color(0xFF3482FF)
val CouiTextPrimaryLight = Color(0xFF000000)
val CouiTextSecondaryLight = Color(0x99000000) // onSurfaceVariantSummary 60%
val CouiTextTertiaryLight = Color(0x66000000) // onSurfaceVariantActions 40%
val CouiOnBackgroundVariantLight = Color(0xFF8C93B0)
val CouiDividerLight = Color(0xFFE0E0E0)
val CouiSwitchTrackOffLight = Color(0x29000000) // controls
val CouiNavBarLight = Color(0xFFFFFFFF)
val CouiErrorLight = Color(0xFFE94634)
val CouiOnErrorLight = Color(0xFFFFFFFF)
val CouiErrorContainerLight = Color(0xFFFDF6F4)
val CouiOnErrorContainerLight = Color(0xFF410002)
val CouiDisabledOnSurfaceLight = Color(0xFFB2B2B2)

// ===== Dark =====
val CouiBackgroundDark = Color(0xFF1E1E1E)
val CouiSurfaceDark = Color(0xFF242424)
val CouiSurfaceVariantDark = Color(0xFF434343)
val CouiSurfaceContainerHighDark = Color(0xFF2D2D2D)
val CouiCardBorderDark = Color(0xFF404040) // outline
val CouiPrimaryDark = Color(0xFF277AF7)
val CouiOnPrimaryDark = Color(0xFFFFFFFF)
val CouiPrimaryContainerDark = Color(0xFF338FE4)
val CouiOnPrimaryContainerDark = Color(0xFFFFFFFF)
val CouiTertiaryContainerDark = Color(0xFF2B3B54)
val CouiOnTertiaryContainerDark = Color(0xFF4788FF)
val CouiTextPrimaryDark = Color(0xFFF2F2F2)
val CouiTextSecondaryDark = Color(0x80FFFFFF) // onSurfaceVariantSummary 50%
val CouiTextTertiaryDark = Color(0x66FFFFFF) // onSurfaceVariantActions 40%
val CouiOnBackgroundVariantDark = Color(0xFF787E96)
val CouiDividerDark = Color(0xFF393939)
val CouiSwitchTrackOffDark = Color(0x40FFFFFF) // controls
val CouiNavBarDark = Color(0xFF242424)
val CouiErrorDark = Color(0xFFF12522)
val CouiOnErrorDark = Color(0xFF690005)
val CouiErrorContainerDark = Color(0xFF2E0603)
val CouiOnErrorContainerDark = Color(0xFFFFDAD6)
val CouiDisabledOnSurfaceDark = Color(0xFF666666)

// ===== Project semantic extensions (not part of COUI 17 colorScheme) =====
// COUI 未定义 success / warning 语义色；以下为本项目自定义扩展，选用满足文本可读性的色值。
val CouiSuccessLight = Color(0xFF007A52)
val CouiSuccessContainerLight = Color(0xFFE4F8F0)
val CouiSuccessDark = Color(0xFF34D399)
val CouiSuccessContainerDark = Color(0xFF112E24)

val CouiWarningLight = Color(0xFFB45309)
val CouiWarningContainerLight = Color(0xFFFFF2E2)
val CouiWarningDark = Color(0xFFFFB866)
val CouiWarningContainerDark = Color(0xFF332210)
