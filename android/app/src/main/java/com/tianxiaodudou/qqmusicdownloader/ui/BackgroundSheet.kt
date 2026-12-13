package com.tianxiaodudou.qqmusicdownloader.ui

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import com.tianxiaodudou.qqmusicdownloader.net.Settings
import com.tianxiaodudou.qqmusicdownloader.ui.theme.AppTheme

/** 可单独设置背景的页面 */
val BG_PAGES = listOf(
    "global" to "全局默认",
    "home" to "首页",
    "search" to "搜索",
    "library" to "歌单",
    "mine" to "我的",
    "player" to "播放页",
    "downloads" to "下载管理",
    "lyrics" to "桌面歌词",
)

/** 分页背景设置：可先设「全局默认」，再给某个页面单独覆盖。 */
@Composable
fun BackgroundSheet(onDismiss: () -> Unit) {
    val context = LocalContext.current
    var page by remember { mutableStateOf("global") }
    val version = Settings.bgVersion
    var mode by remember(version, page) { mutableStateOf(Settings.bgMode(context, page)) }
    var preset by remember(version, page) { mutableStateOf(Settings.bgPreset(context, page)) }
    var alpha by remember(version, page) { mutableIntStateOf(Settings.bgAlpha(context, page)) }
    var blur by remember(version, page) { mutableIntStateOf(Settings.bgBlur(context, page)) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }
            Settings.setBgUri(context, page, uri.toString())
            Settings.setBgMode(context, page, "image")
            mode = "image"
        }
    }

    Column(
        Modifier.fillMaxWidth()
            .background(AppTheme.colors.bgElevated.copy(alpha = 0.97f))
            .verticalScroll(rememberScrollState()),
    ) {
        Column(Modifier.padding(AppTheme.dimens.spacingMd)) {
            Text(
                "页面背景",
                fontSize = AppTheme.typography.sectionTitle.fontSize,
                fontWeight = FontWeight.SemiBold,
                color = AppTheme.colors.textPrimary,
            )
            Text(
                "先设「全局默认」，再按页面单独覆盖；每页可自定义图片、透明度、模糊度",
                fontSize = AppTheme.typography.caption.fontSize,
                color = AppTheme.colors.textSecondary,
                modifier = Modifier.padding(top = AppTheme.dimens.spacing1),
            )

            Spacer(Modifier.height(AppTheme.dimens.spacingSm))
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(AppTheme.dimens.spacingXs),
            ) {
                BG_PAGES.forEach { (id, name) ->
                    AppChip(text = name, selected = page == id, onClick = {
                        page = id
                        mode = Settings.bgMode(context, id)
                        preset = Settings.bgPreset(context, id)
                        alpha = Settings.bgAlpha(context, id)
                        blur = Settings.bgBlur(context, id)
                    })
                }
            }

            Spacer(Modifier.height(AppTheme.dimens.spacingSm))
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(AppTheme.dimens.spacingXs),
            ) {
                if (page != "global") {
                    AppChip(text = "跟随全局", selected = mode == "inherit", onClick = {
                        Settings.setBgMode(context, page, "inherit")
                        mode = "inherit"
                        preset = Settings.bgPreset(context, page)
                        alpha = Settings.bgAlpha(context, page)
                        blur = Settings.bgBlur(context, page)
                    })
                }
                AppChip(text = "跟随主题", selected = mode == "theme", onClick = {
                    Settings.setBgMode(context, page, "theme")
                    mode = "theme"
                })
                AppChip(text = "内置渐变", selected = mode == "preset", onClick = {
                    Settings.setBgMode(context, page, "preset")
                    mode = "preset"
                })
                AppChip(text = "本地图片", selected = mode == "image", onClick = {
                    if (Settings.bgUri(context, page).isEmpty()) picker.launch(arrayOf("image/*"))
                    else {
                        Settings.setBgMode(context, page, "image")
                        mode = "image"
                    }
                })
            }

            Spacer(Modifier.height(AppTheme.dimens.spacingMd))
            Text("预设背景", color = AppTheme.colors.textSecondary, fontSize = AppTheme.typography.caption.fontSize)
            Spacer(Modifier.height(AppTheme.dimens.spacingSm))
            BgPresets.list.chunked(4).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(AppTheme.dimens.spacingSm)) {
                    row.forEach { p ->
                        Column(
                            Modifier
                                .clickable {
                                    Settings.setBgPreset(context, page, p.id)
                                    Settings.setBgMode(context, page, "preset")
                                    preset = p.id
                                    mode = "preset"
                                }
                                .clip(AppTheme.shapes.cardSmall)
                                .padding(AppTheme.dimens.spacing1),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Box(
                                Modifier
                                    .size(AppTheme.dimens.coverLg)
                                    .clip(RoundedCornerShape(AppTheme.dimens.coverRadius))
                                    .background(Brush.linearGradient(p.colors.map { Color(it) })),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (preset == p.id && mode == "preset") {
                                    Text("✓", color = Color.White, fontWeight = FontWeight.Bold)
                                }
                            }
                            Text(
                                p.name,
                                fontSize = AppTheme.typography.caption.fontSize,
                                color = AppTheme.colors.textSecondary,
                                modifier = Modifier.padding(top = AppTheme.dimens.spacing1),
                            )
                        }
                    }
                }
                Spacer(Modifier.height(AppTheme.dimens.spacingSm))
            }

            Spacer(Modifier.height(AppTheme.dimens.spacingXs))
            AppSecondaryButton(onClick = { picker.launch(arrayOf("image/*")) }) {
                Text(if (mode == "image") "更换本地图片" else "从相册/文件选择图片")
            }

            Spacer(Modifier.height(AppTheme.dimens.spacingMd))
            Text(
                "透明度 " + alpha + "%",
                color = AppTheme.colors.textSecondary,
                fontSize = AppTheme.typography.caption.fontSize,
            )
            Slider(
                value = alpha.toFloat(),
                onValueChange = {
                    alpha = it.toInt()
                    Settings.setBgAlpha(context, page, alpha)
                },
                valueRange = 0f..100f,
            )
            Text(
                "模糊度 " + blur,
                color = AppTheme.colors.textSecondary,
                fontSize = AppTheme.typography.caption.fontSize,
            )
            Slider(
                value = blur.toFloat(),
                onValueChange = {
                    blur = it.toInt()
                    Settings.setBgBlur(context, page, blur)
                },
                valueRange = 0f..25f,
            )

            Spacer(Modifier.height(AppTheme.dimens.spacingSm))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                AppTextButton(text = "关闭", onClick = onDismiss)
            }
            Spacer(Modifier.height(AppTheme.dimens.spacingXl))
        }
    }
}
