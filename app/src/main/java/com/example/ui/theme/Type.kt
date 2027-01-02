package com.example.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp

// COUI 17（ColorOS 17）官方文本样式，见
// https://costben.github.io/coui17/zh_CN/guide/textstyles
//
// 官方样式            字号    字重        行高倍数     约合行高
// title1              32sp   SemiBold    1.2322em    39.4sp
// title2              24sp   SemiBold    1.2em       28.8sp
// title3              20sp   Medium      1.1831em    23.7sp
// title4              18sp   Medium      1.2381em    22.3sp
// headline1/2         16sp   Medium      1.158em     18.5sp
// main / paragraph    17sp   Normal      1.158em     19.7sp
// body1               16sp   Normal      1.158em     18.5sp
// body2               14sp   Normal      1.2245em    17.1sp
// footnote1           13sp   Normal      1.2245em    15.9sp
// footnote2           12sp   Normal      1.143em     13.7sp
// button              16sp   Medium      1.263em     20.2sp
// subtitle            14sp   Bold        1.2245em    17.1sp
//
// 行高统一使用 LineHeightStyle(Alignment.Top, Trim.None)，对应 COUI 的
// lineSpacingMultiplier 行为（额外行距落在文字下方且首尾不裁剪）。

private fun couiStyle(
    fontSize: TextUnit,
    lineHeight: TextUnit,
    fontWeight: FontWeight,
    fontFeatureSettings: String? = null,
): TextStyle = TextStyle(
    fontFamily = FontFamily.Default,
    fontWeight = fontWeight,
    fontSize = fontSize,
    lineHeight = lineHeight,
    letterSpacing = 0.sp,
    fontFeatureSettings = fontFeatureSettings,
    lineHeightStyle = LineHeightStyle(
        alignment = LineHeightStyle.Alignment.Top,
        trim = LineHeightStyle.Trim.None,
    ),
)

val Typography = Typography(
    // Material 3 未使用的 display 槽位也显式绑定到 COUI 字阶，避免回落到 M3 默认值。
    displayLarge = couiStyle(32.sp, 39.4.sp, FontWeight.SemiBold),
    displayMedium = couiStyle(32.sp, 39.4.sp, FontWeight.SemiBold),
    displaySmall = couiStyle(24.sp, 28.8.sp, FontWeight.SemiBold, "tnum"),

    // title1：页面标题（顶栏大标题在组件内按固定 32dp 绘制，不随字体缩放）
    headlineLarge = couiStyle(32.sp, 39.4.sp, FontWeight.SemiBold),
    // title2：核心指标数值（等宽数字）
    headlineMedium = couiStyle(24.sp, 28.8.sp, FontWeight.SemiBold, "tnum"),
    // title3
    headlineSmall = couiStyle(20.sp, 23.7.sp, FontWeight.Medium),
    // title4：弹窗标题
    titleLarge = couiStyle(18.sp, 22.3.sp, FontWeight.Medium),
    // headline2：列表标题 / 强调正文
    titleMedium = couiStyle(16.sp, 18.5.sp, FontWeight.Medium),
    // subtitle
    titleSmall = couiStyle(14.sp, 17.1.sp, FontWeight.Bold),
    // body1：标准正文 / 输入框文本
    bodyLarge = couiStyle(16.sp, 18.5.sp, FontWeight.Normal),
    // body2：次要正文 / 日志正文
    bodyMedium = couiStyle(14.sp, 17.1.sp, FontWeight.Normal),
    // footnote1：说明文字
    bodySmall = couiStyle(13.sp, 15.9.sp, FontWeight.Normal),
    // button：按钮文字（16sp Medium）
    labelLarge = couiStyle(16.sp, 20.2.sp, FontWeight.Medium),
    // COUI SmallTitle：12sp Medium，用于分区小标题
    labelMedium = couiStyle(12.sp, 16.sp, FontWeight.Medium),
    // footnote2：微标签、元信息（等宽数字）；不再使用 11sp
    labelSmall = couiStyle(12.sp, 13.7.sp, FontWeight.Normal, "tnum"),
)
