package com.tianxiaodudou.qqmusicdownloader.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import com.tianxiaodudou.qqmusicdownloader.net.Settings
import com.tianxiaodudou.qqmusicdownloader.ui.theme.AppTheme

/** 桌面歌词样式：字号 / 行数 / 对齐 / 透明度 / 偏移。背景在「页面背景 → 桌面歌词」里设。 */
@Composable
fun LyricsStyleSheet(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val version = Settings.lyricsVersion
    var size by remember(version) { mutableIntStateOf(Settings.lyricsSize(context)) }
    var lines by remember(version) { mutableIntStateOf(Settings.lyricsLines(context)) }
    var align by remember(version) { mutableStateOf(Settings.lyricsAlign(context)) }
    var alpha by remember(version) { mutableIntStateOf(Settings.lyricsAlpha(context)) }
    var offset by remember(version) { mutableIntStateOf(Settings.lyricsOffset(context)) }
    var locked by remember(version) { mutableStateOf(Settings.lyricsLocked(context)) }
    var clickThrough by remember(version) { mutableStateOf(Settings.lyricsClickThrough(context)) }

    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
        Column(Modifier.padding(AppTheme.dimens.spacingMd)) {
            Text(
                "桌面歌词样式",
                fontSize = AppTheme.typography.sectionTitle.fontSize,
                fontWeight = FontWeight.SemiBold,
                color = AppTheme.colors.textPrimary,
            )
            Text(
                "背景图片/渐变/模糊度在「页面背景 → 桌面歌词」里设置",
                fontSize = AppTheme.typography.caption.fontSize,
                color = AppTheme.colors.textSecondary,
                modifier = Modifier.padding(top = AppTheme.dimens.spacing1),
            )

            Spacer(Modifier.height(AppTheme.dimens.spacingMd))
            Text("字号 " + size, color = AppTheme.colors.textSecondary, fontSize = AppTheme.typography.caption.fontSize)
            Slider(
                value = size.toFloat(),
                onValueChange = {
                    size = it.toInt()
                    Settings.setLyricsSize(context, size)
                },
                valueRange = 12f..32f,
            )

            Text("行数", color = AppTheme.colors.textSecondary, fontSize = AppTheme.typography.caption.fontSize)
            Row(horizontalArrangement = Arrangement.spacedBy(AppTheme.dimens.spacingXs)) {
                AppChip(text = "1 行", selected = lines == 1, onClick = {
                    lines = 1
                    Settings.setLyricsLines(context, 1)
                })
                AppChip(text = "2 行（当前+下一句）", selected = lines == 2, onClick = {
                    lines = 2
                    Settings.setLyricsLines(context, 2)
                })
            }

            Spacer(Modifier.height(AppTheme.dimens.spacingSm))
            Text("对齐", color = AppTheme.colors.textSecondary, fontSize = AppTheme.typography.caption.fontSize)
            Row(horizontalArrangement = Arrangement.spacedBy(AppTheme.dimens.spacingXs)) {
                AppChip(text = "左", selected = align == "left", onClick = {
                    align = "left"
                    Settings.setLyricsAlign(context, "left")
                })
                AppChip(text = "中", selected = align == "center", onClick = {
                    align = "center"
                    Settings.setLyricsAlign(context, "center")
                })
                AppChip(text = "右", selected = align == "right", onClick = {
                    align = "right"
                    Settings.setLyricsAlign(context, "right")
                })
            }

            Spacer(Modifier.height(AppTheme.dimens.spacingMd))
            Text("透明度 " + alpha + "%", color = AppTheme.colors.textSecondary, fontSize = AppTheme.typography.caption.fontSize)
            Slider(
                value = alpha.toFloat(),
                onValueChange = {
                    alpha = it.toInt()
                    Settings.setLyricsAlpha(context, alpha)
                },
                valueRange = 30f..100f,
            )

            Text(
                "时间偏移 " + String.format("%.1f", offset / 1000f) + "s",
                color = AppTheme.colors.textSecondary,
                fontSize = AppTheme.typography.caption.fontSize,
            )
            Slider(
                value = offset.toFloat(),
                onValueChange = {
                    offset = it.toInt()
                    Settings.setLyricsOffset(context, offset)
                },
                valueRange = -3000f..3000f,
            )

            Spacer(Modifier.height(AppTheme.dimens.spacingSm))
            Text("交互", color = AppTheme.colors.textSecondary, fontSize = AppTheme.typography.caption.fontSize)
            Row(horizontalArrangement = Arrangement.spacedBy(AppTheme.dimens.spacingXs)) {
                AppChip(text = "锁定位置", selected = locked, onClick = {
                    locked = !locked
                    Settings.setLyricsLocked(context, locked)
                })
                AppChip(text = "点击穿透", selected = clickThrough, onClick = {
                    clickThrough = !clickThrough
                    Settings.setLyricsClickThrough(context, clickThrough)
                })
            }
            Text(
                "锁定后长按歌词可解锁；点击穿透后歌词不再接收触摸，需回到这里关闭",
                color = AppTheme.colors.textSecondary,
                fontSize = AppTheme.typography.caption.fontSize,
                modifier = Modifier.padding(top = AppTheme.dimens.spacing1),
            )

            Spacer(Modifier.height(AppTheme.dimens.spacingSm))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                AppTextButton(text = "关闭", onClick = onDismiss)
            }
            Spacer(Modifier.height(AppTheme.dimens.spacingXl))
        }
    }
}
