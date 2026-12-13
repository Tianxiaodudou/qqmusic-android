package com.tianxiaodudou.qqmusicdownloader.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.tianxiaodudou.qqmusicdownloader.net.Settings

/** 内置渐变背景（优雅 / 简洁 / 炫酷各几套）。 */
data class BgPreset(val id: String, val name: String, val colors: List<Long>, val dark: Boolean)

object BgPresets {
    val list = listOf(
        BgPreset("aurora", "极光", listOf(0xFF0F2027, 0xFF203A43, 0xFF2C5364), true),
        BgPreset("midnight", "星夜", listOf(0xFF0B1026, 0xFF1B2A4A, 0xFF2E4A7D), true),
        BgPreset("carbon", "碳纤", listOf(0xFF141414, 0xFF232526, 0xFF414345), true),
        BgPreset("ocean", "深海", listOf(0xFF003973, 0xFF005B96, 0xFF00A8CC), true),
        BgPreset("sunset", "暮色", listOf(0xFFFF9A8B, 0xFFFF6A88, 0xFFC94B4B), false),
        BgPreset("sakura", "樱粉", listOf(0xFFFDEFF4, 0xFFFFD6E0, 0xFFF8BBD0), false),
        BgPreset("mint", "薄荷", listOf(0xFFE0F7FA, 0xFFB2EBF2, 0xFF80DEEA), false),
        BgPreset("lavender", "薰衣草", listOf(0xFFEDE7F6, 0xFFD1C4E9, 0xFFB39DDB), false),
    )
}

/**
 * 全局背景层：跟随主题 / 内置渐变 / 本地图片，支持透明度与模糊度。
 * 包在各个页面最外层即可，页面内容保持透明。
 */
@Composable
fun AppBackground(page: String, modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val context = LocalContext.current
    val version = Settings.bgVersion
    val mode = remember(version, page) { Settings.bgMode(context, page) }
    val alpha = remember(version, page) { Settings.bgAlpha(context, page) / 100f }
    val blurDp = remember(version, page) { Settings.bgBlur(context, page) }
    val presetId = remember(version, page) { Settings.bgPreset(context, page) }
    val imageUri = remember(version, page) { Settings.bgUri(context, page) }

    Box(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        when (mode) {
            "preset" -> {
                val preset = BgPresets.list.firstOrNull { it.id == presetId } ?: BgPresets.list.first()
                Box(
                    Modifier.fillMaxSize()
                        .alpha(alpha)
                        .then(if (blurDp > 0) Modifier.blur(blurDp.dp) else Modifier)
                        .background(Brush.linearGradient(preset.colors.map { Color(it) })),
                )
            }
            "image" -> {
                if (imageUri.isNotEmpty()) {
                    AsyncImage(
                        model = imageUri,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                            .alpha(alpha)
                            .then(if (blurDp > 0) Modifier.blur(blurDp.dp) else Modifier),
                    )
                }
            }
        }
        // 背景图/渐变上盖一层主题遮罩，保证文字与控件对比度
        if (mode != "theme") {
            val dark = com.tianxiaodudou.qqmusicdownloader.ui.theme.ThemeStore.dark
            Box(
                Modifier.fillMaxSize().background(
                    if (dark) Color.Black.copy(alpha = 0.30f) else Color.White.copy(alpha = 0.15f),
                ),
            )
        }
        content()
    }
}
