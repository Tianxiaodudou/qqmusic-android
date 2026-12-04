package com.tianxiaodudou.qqmusicdownloader.ui

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.tianxiaodudou.qqmusicdownloader.net.Downloader
import com.tianxiaodudou.qqmusicdownloader.net.History
import com.tianxiaodudou.qqmusicdownloader.net.LocalImporter
import com.tianxiaodudou.qqmusicdownloader.ui.theme.AppTheme

private enum class Filter(val label: String) {
    ALL("全部"),
    ACTIVE("进行中"),
    DONE("已完成"),
    FAILED("失败"),
}

/**
 * 下载管理：统计 + 批量操作 + 逐条（暂停/继续/重试/取消）+ 下载历史（可单条删除）。
 * 所有状态来自 [Downloader.tasks]，本页只读不写（除刷新历史）。
 */
@Composable
fun DownloadsScreen() {
    val context = LocalContext.current
    var filter by remember { mutableStateOf(Filter.ALL) }
    var historyTick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        Downloader.attach(context)
        // 把下载目录里已有的文件（含旧命名）补登记，本地有的不用重新下载
        val found = withContext(Dispatchers.IO) { runCatching { LocalImporter.scan(context) }.getOrDefault(0) }
        if (found > 0) historyTick += 1
    }

    val all = Downloader.tasks.toList()
    val running = all.count { it.state == Downloader.State.RUNNING }
    val queued = all.count { it.state == Downloader.State.QUEUED }
    val paused = all.count { it.state == Downloader.State.PAUSED }
    val done = all.count { it.state == Downloader.State.DONE }
    val failed = all.count { it.state == Downloader.State.FAILED }
    // 有任务完成就重新读一次历史（History 在 IO 线程落盘）
    val history = remember(historyTick, done) { History.list(context) }

    Column(Modifier.fillMaxSize()) {
        HeaderBar(
            running = running,
            queued = queued,
            paused = paused,
            done = done,
            failed = failed,
            onPauseAll = { Downloader.pauseAll() },
            onResumeAll = { Downloader.resumeAll() },
            onClearDone = {
                Downloader.clearFinished()
                historyTick += 1
            },
        )
        if (all.isEmpty() && history.isEmpty()) {
            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                EmptyState("还没有下载任务\n在歌曲右侧点「下载」就会排到这里")
            }
            return@Column
        }

        val shown = when (filter) {
            Filter.ALL -> all
            Filter.ACTIVE -> all.filter {
                it.state == Downloader.State.RUNNING || it.state == Downloader.State.QUEUED || it.state == Downloader.State.PAUSED
            }
            Filter.DONE -> all.filter { it.state == Downloader.State.DONE }
            Filter.FAILED -> all.filter { it.state == Downloader.State.FAILED }
        }

        LazyColumn(Modifier.fillMaxWidth().weight(1f)) {
            item {
                Row(
                    Modifier.fillMaxWidth().padding(
                        start = AppTheme.dimens.pagePadding,
                        end = AppTheme.dimens.pagePadding,
                        bottom = AppTheme.dimens.spacingSm,
                    ),
                    horizontalArrangement = Arrangement.spacedBy(AppTheme.dimens.spacingSm),
                ) {
                    Filter.entries.forEach { f ->
                        AppChip(text = f.label, selected = filter == f, onClick = { filter = f })
                    }
                }
            }
            if (shown.isEmpty()) {
                item { EmptyState("这个分类下没有任务", modifier = Modifier.fillMaxWidth().padding(AppTheme.dimens.spacingXl)) }
            }
            items(shown, key = { it.mid }) { task ->
                TaskRow(task)
            }
            if (history.isNotEmpty()) {
                item {
                    Row(
                        Modifier.fillMaxWidth().padding(AppTheme.dimens.pagePadding),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "下载历史",
                            style = AppTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = AppTheme.colors.textPrimary,
                        )
                        Spacer(Modifier.width(AppTheme.dimens.spacingSm))
                        Text(
                            history.size.toString(),
                            style = AppTheme.typography.caption,
                            color = AppTheme.colors.textTertiary,
                        )
                        Spacer(Modifier.weight(1f))
                        AppTextButton(text = "清空", onClick = {
                            History.clear(context)
                            historyTick += 1
                        })
                    }
                }
                items(history, key = { it.path + "#" + it.time }) { h ->
                    HistoryRow(h) {
                        History.remove(context, h.path, h.time)
                        historyTick += 1
                    }
                }
            }
            item { Spacer(Modifier.padding(AppTheme.dimens.spacingXl)) }
        }
    }
}

@Composable
private fun HeaderBar(
    running: Int,
    queued: Int,
    paused: Int,
    done: Int,
    failed: Int,
    onPauseAll: () -> Unit,
    onResumeAll: () -> Unit,
    onClearDone: () -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(horizontal = AppTheme.dimens.pagePadding)) {
        Text(
            "下载中 " + running + " · 等待 " + queued + " · 暂停 " + paused + " · 完成 " + done + " · 失败 " + failed,
            style = AppTheme.typography.bodySmall,
            color = AppTheme.colors.textSecondary,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(AppTheme.dimens.spacingXs)) {
            AppTextButton(
                text = "全部开始",
                enabled = paused + failed > 0,
                onClick = onResumeAll,
            )
            AppTextButton(
                text = "全部暂停",
                enabled = running + queued > 0,
                onClick = onPauseAll,
            )
            AppTextButton(
                text = "清空已完成",
                enabled = done > 0,
                onClick = onClearDone,
            )
        }
    }
}

/** 一条下载记录：标题 / 歌手 + 音质 · 大小 · 文件是否还在。 */
@Composable
private fun HistoryRow(h: History.Item, onDelete: () -> Unit) {
    val context = LocalContext.current
    // null = 旧记录（当时没记 uri），无法判断
    var exists by remember(h.uri) { mutableStateOf<Boolean?>(null) }
    LaunchedEffect(h.uri) {
        exists = if (h.uri.isEmpty()) {
            null
        } else {
            withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openAssetFileDescriptor(Uri.parse(h.uri), "r")?.use { true } ?: false
                }.getOrDefault(false)
            }
        }
    }
    Row(
        Modifier.fillMaxWidth()
            .padding(horizontal = AppTheme.dimens.pagePadding, vertical = AppTheme.dimens.spacing6),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                h.title,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = AppTheme.typography.body,
                color = AppTheme.colors.textPrimary,
            )
            Text(
                h.artist,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = AppTheme.typography.caption,
                color = AppTheme.colors.textSecondary,
            )
            Row(Modifier.padding(top = AppTheme.dimens.spacing2), verticalAlignment = Alignment.CenterVertically) {
                if (h.quality.isNotEmpty()) InfoChip(h.quality, AppTheme.colors.brand)
                if (h.size > 0) InfoChip(fmtBytes(h.size))
                when (exists) {
                    true -> InfoChip("文件在", AppTheme.colors.success)
                    false -> InfoChip("已删除", AppTheme.colors.error)
                    null -> InfoChip("旧记录", AppTheme.colors.textTertiary)
                }
            }
        }
        AppTextButton(text = "删除", onClick = onDelete)
    }
}

@Composable
private fun InfoChip(text: String, color: Color = AppTheme.colors.textSecondary) {
    Text(
        text,
        style = AppTheme.typography.badge,
        color = color,
        modifier = Modifier
            .padding(end = AppTheme.dimens.spacingXs)
            .clip(RoundedCornerShape(AppTheme.dimens.coverRadius))
            .background(AppTheme.colors.surface3)
            .padding(horizontal = AppTheme.dimens.spacingSm, vertical = AppTheme.dimens.spacing1),
    )
}

@Composable
private fun TaskRow(task: Downloader.Task) {
    val colors = AppTheme.colors
    val dims = AppTheme.dimens
    Column(
        Modifier.fillMaxWidth()
            .padding(horizontal = dims.pagePadding, vertical = dims.spacing6)
            .clip(AppTheme.shapes.cardLarge)
            .background(colors.surface1)
            .padding(dims.spacingMd),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SquareCover(url = coverOf(task.albumMid), dim = dims.coverMd)
            Spacer(Modifier.width(dims.spacingMd))
            Column(Modifier.weight(1f)) {
                Text(
                    task.title,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = AppTheme.typography.title,
                    color = colors.textPrimary,
                )
                val sub = if (task.album.isEmpty()) task.artist else task.artist + " · " + task.album
                Text(
                    sub,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = AppTheme.typography.caption,
                    color = colors.textSecondary,
                )
            }
            Spacer(Modifier.width(dims.spacingSm))
            StateBadge(task.state)
        }

        val active = task.state == Downloader.State.RUNNING ||
            task.state == Downloader.State.QUEUED ||
            task.state == Downloader.State.PAUSED
        if (active) {
            val p = when (task.state) {
                Downloader.State.PAUSED -> task.progress
                Downloader.State.QUEUED -> 0f
                else -> task.progress
            }
            AppLinearProgress(
                progress = p,
                modifier = Modifier.fillMaxWidth().padding(top = dims.spacingSm),
            )
        }

        Row(
            Modifier.fillMaxWidth().padding(top = dims.spacing6),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = detailText(task),
                style = AppTheme.typography.caption,
                color = colors.textSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            TaskActions(task)
        }

        if (task.state == Downloader.State.FAILED && task.error.isNotEmpty()) {
            Text(
                task.error,
                style = AppTheme.typography.caption,
                color = colors.error,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = dims.spacingXs),
            )
        }
        if (task.state == Downloader.State.DONE && task.path.isNotEmpty()) {
            Text(
                task.path,
                style = AppTheme.typography.caption,
                color = colors.textTertiary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = dims.spacingXs),
            )
        }
    }
}

@Composable
private fun TaskActions(task: Downloader.Task) {
    when (task.state) {
        Downloader.State.RUNNING -> {
            AppTextButton(text = "暂停", onClick = { Downloader.pause(task.mid) })
            AppTextButton(text = "取消", onClick = { Downloader.cancel(task.mid) })
        }
        Downloader.State.QUEUED -> AppTextButton(text = "取消", onClick = { Downloader.cancel(task.mid) })
        Downloader.State.PAUSED -> {
            AppTextButton(text = "继续", onClick = { Downloader.resume(task.mid) })
            AppTextButton(text = "删除", onClick = { Downloader.cancel(task.mid) })
        }
        Downloader.State.FAILED -> {
            AppTextButton(text = "重试", onClick = { Downloader.retry(task.mid) })
            AppTextButton(text = "删除", onClick = { Downloader.cancel(task.mid) })
        }
        Downloader.State.DONE -> {
            AppTextButton(text = "重新下载", onClick = { Downloader.retry(task.mid) })
            AppTextButton(text = "移除", onClick = { Downloader.cancel(task.mid) })
        }
    }
}

@Composable
private fun StateBadge(state: Downloader.State) {
    val colors = AppTheme.colors
    val bg = when (state) {
        Downloader.State.DONE -> colors.brandSoft
        Downloader.State.FAILED -> colors.errorSoft
        Downloader.State.PAUSED -> colors.surface3
        else -> colors.brandSoft
    }
    val fg = when (state) {
        Downloader.State.DONE -> colors.brand
        Downloader.State.FAILED -> colors.error
        Downloader.State.PAUSED -> colors.textSecondary
        else -> colors.brand
    }
    Text(
        state.label,
        style = AppTheme.typography.badge,
        color = fg,
        modifier = Modifier
            .clip(RoundedCornerShape(AppTheme.dimens.coverRadius))
            .background(bg)
            .padding(horizontal = AppTheme.dimens.spacingSm, vertical = AppTheme.dimens.spacing2),
    )
}

private fun detailText(task: Downloader.Task): String = when (task.state) {
    Downloader.State.RUNNING -> {
        val size = if (task.totalBytes > 0) {
            fmtBytes(task.doneBytes) + " / " + fmtBytes(task.totalBytes)
        } else {
            fmtBytes(task.doneBytes)
        }
        val speed = if (task.speed > 0) " · " + fmtBytes(task.speed) + "/s" else ""
        val percent = if (task.totalBytes > 0) " · " + (task.progress * 100).toInt() + "%" else ""
        (if (task.quality.isNotEmpty()) task.quality + " · " else "") + size + percent + speed
    }
    Downloader.State.QUEUED -> "排队中，前一个下完就轮到它"
    Downloader.State.PAUSED -> if (task.progress > 0f) "已下载 " + (task.progress * 100).toInt() + "%，点「继续」接着下" else "已暂停"
    Downloader.State.DONE -> if (task.quality.isNotEmpty()) "已保存到下载目录 · " + task.quality else "已保存到下载目录"
    Downloader.State.FAILED -> "下载失败，点「重试」再来一次"
}

private fun coverOf(albumMid: String): String =
    if (albumMid.isEmpty()) "" else "https://y.gtimg.cn/music/photo_new/T002R300x300M000" + albumMid + ".jpg"

private fun fmtBytes(bytes: Long): String {
    if (bytes <= 0L) return "0 B"
    val kb = bytes / 1024.0
    if (kb < 1024) return if (kb < 10) String.format("%.1f KB", kb) else String.format("%.0f KB", kb)
    val mb = kb / 1024.0
    if (mb < 1024) return if (mb < 10) String.format("%.1f MB", mb) else String.format("%.0f MB", mb)
    return String.format("%.2f GB", mb / 1024.0)
}
