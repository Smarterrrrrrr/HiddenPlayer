package com.log.hiddenplayer.ui.theme

import androidx.compose.foundation.background
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight

/** 主题强调色预设（可在设置 → 主题颜色里切换），覆盖暖色 / 冷色 / 粉紫 / 中性色系 */
val ThemeColorPalette: List<Pair<String, Long>> = listOf(
    "琥珀金" to 0xFFF5B942L,
    "落日橙" to 0xFFFF8E4DL,
    "珊瑚橘" to 0xFFFF9F7AL,
    "番茄红" to 0xFFFF6B6BL,
    "玫瑰红" to 0xFFFF6F91L,
    "樱花粉" to 0xFFF9A8D4L,
    "莓果紫" to 0xFFE879F9L,
    "紫罗兰" to 0xFFB794F6L,
    "靛蓝" to 0xFF8B8CFFL,
    "晴空蓝" to 0xFF5B9DFFL,
    "湖水蓝" to 0xFF38BDF8L,
    "霓虹青" to 0xFF2DD4BFL,
    "薄荷绿" to 0xFF4ADE80L,
    "翡翠绿" to 0xFF34D399L,
    "青柠" to 0xFFA3E635L,
    "香槟金" to 0xFFE8C99BL,
    "冰川白" to 0xFFE2E8F0L,
    "石墨灰" to 0xFFAEB8C6L,
    "经典琥珀" to 0xFFF2C14EL,
)

@Composable
fun HiddenPlayerTheme(
    accentArgb: Long = 0xFFF5B942L,
    content: @Composable () -> Unit,
) {
    val scheme = remember(accentArgb) { buildColorScheme(accentArgb) }
    val typography = remember {
        Typography().let { base ->
            base.copy(
                headlineSmall = base.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
                titleLarge = base.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                titleMedium = base.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                labelLarge = base.labelLarge.copy(fontWeight = FontWeight.SemiBold),
            )
        }
    }
    MaterialTheme(
        colorScheme = scheme,
        typography = typography,
        content = content,
    )
}

/**
 * 整屏主题背景：顶部带强调色光晕，向下渐变为带同色系色调的深色底。
 * 设置、回收站、文件夹选择、锁屏等页面统一使用，保证换主题时整屏背景一起变化。
 */
@Composable
fun Modifier.appBackground(): Modifier {
    val bg = MaterialTheme.colorScheme.background
    val glow = MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)
    return background(
        Brush.verticalGradient(
            0f to glow,
            0.34f to bg,
            1f to bg,
        ),
    )
}

/**
 * 根据一个强调色生成整套深色配色：
 * - 强调色决定按钮、高亮、选中态与图标；
 * - 背景、卡片、弹窗、分割线都带有明显的同色系色调（而不是几乎不变的灰黑），
 *   切换主题时整屏背景、卡片层次会一起变化。
 */
private fun buildColorScheme(argb: Long) = run {
    val accent = Color(argb)
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(argb.toInt(), hsv)
    val hue = hsv[0]
    val sat = hsv[1]
    val neutral = sat < 0.20f
    val baseHue = if (neutral) 222f else hue
    val accentSat = if (neutral) 0.22f else sat
    // 背景色度：强调色越鲜艳，背景的同色系色调越明显；中性色则保持低饱和的冷灰
    val tone = if (neutral) 0.16f else (0.36f + sat * 0.28f).coerceIn(0.36f, 0.64f)
    fun tint(s: Float, l: Float): Color = Color.hsl(baseHue, s.coerceIn(0f, 1f), l)

    val onPrimary = if (accent.luminance() > 0.48f) Color(0xFF11151A) else Color.White
    darkColorScheme(
        primary = accent,
        onPrimary = onPrimary,
        primaryContainer = tint(accentSat * 0.55f + 0.20f, 0.30f),
        onPrimaryContainer = tint(accentSat * 0.40f + 0.10f, 0.93f),
        inversePrimary = tint(accentSat * 0.60f + 0.10f, 0.46f),
        secondary = tint(accentSat * 0.40f + 0.16f, 0.74f),
        onSecondary = Color(0xFF10151B),
        secondaryContainer = tint(accentSat * 0.35f + 0.10f, 0.26f),
        onSecondaryContainer = tint(accentSat * 0.35f + 0.14f, 0.91f),
        tertiary = if (neutral) Color(0xFF9CC2E8) else Color.hsl((hue + 52f) % 360f, 0.58f, 0.74f),
        onTertiary = Color(0xFF10151B),
        background = tint(tone, 0.095f),
        onBackground = tint(tone * 0.16f, 0.96f),
        surface = tint(tone * 0.92f, 0.145f),
        onSurface = tint(tone * 0.16f, 0.96f),
        surfaceVariant = tint(tone * 0.88f, 0.205f),
        onSurfaceVariant = tint(tone * 0.32f, 0.76f),
        surfaceBright = tint(tone * 1.02f, 0.31f),
        surfaceDim = tint(tone, 0.088f),
        surfaceContainerLowest = tint(tone, 0.08f),
        surfaceContainerLow = tint(tone * 0.95f, 0.118f),
        surfaceContainer = tint(tone * 0.94f, 0.148f),
        surfaceContainerHigh = tint(tone * 0.92f, 0.182f),
        surfaceContainerHighest = tint(tone * 0.90f, 0.22f),
        outline = tint(tone * 0.85f, 0.38f),
        outlineVariant = tint(tone * 0.85f, 0.27f),
        error = Color(0xFFFFB4AB),
        onError = Color(0xFF690005),
        errorContainer = Color(0xFF93000A),
        onErrorContainer = Color(0xFFFFDAD6),
    )
}
