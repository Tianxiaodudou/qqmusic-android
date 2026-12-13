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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.tianxiaodudou.qqmusicdownloader.net.Downloader
import com.tianxiaodudou.qqmusicdownloader.net.History
import com.tianxiaodudou.qqmusicdownloader.net.LocalImporter
import com.tianxiaodudou.qqmusicdownloader.net.LocalLibrary
import com.tianxiaodudou.qqmusicdownloader.ui.theme.AppTheme

private enum class Filter(val label: String) {
    ALL("全部"),
    ACTIVE("进行中"),
    DONE("已完成"),
    FAILED("失败"),
}

/** 一条记录：任务或历史，统一用同一套行样式渲染。 */
private data class RowItem(val task: Downloader.Task?, val history: History.Item?)

/**
 * 下载管理：任务和历史合并成一个列表（同一样式），
 * 顶部统计 + 全部开始/全部暂停/一键清除（已完成、失败、历史记录一起清）。
 */
@Composable
fun DownloadsScreen() {
    val context = LocalContext.current
    var filter by remember { mutableStateOf(Filter.ALL) }
    var historyTick by remember { mutableIntStateOf(0) }

    LaunchedEffect(Unit) {
        Downloader.attach(context)
        // 把下载目录里已有的文件（含旧命名）补登记；同时清掉已被删掉的记录
        val found = withContext(Dispatchers.IO) { runCatching { LocalImporter.scan(context) }.getOrDefault(0) }
        if (found > 0) historyTick += 1
    }

    val all = Downloader.tasks.toList()
    val running = all.count { it.state == Downloader.State.RUNNING }
    val queued = all.count { it.state == Downloader.State.QUEUED }
    val paused = all.count { it.state == Downloader.State.PAUSED }
    val done = all.count { it.state == Downloader.State.DONE }
    val failed = all.count { it.state == Downloader.State.FAILED }
    val history = remember(historyTick, all.size) { History.list(context) }

    // 任务 + 历史合并成一份：同一个 mid 以任务为准，历史只补任务里没有的记录
    val rows = remember(all, history) {
        val map = LinkedHashMap<String, RowItem>()
        history.forEach { h -> map[h.mid] = RowItem(null, h) }
        all.forEach { t -> map[t.mid] = RowItem(t, map[t.mid]?.history) }
        map.values.sortedWith(compareBy({ rankOf(it.task) }, { -(it.history?.time ?: 0L) }))
    }

    Column(Modifier.fillMaxSize()) {
        HeaderBar(
            running = running,
            queued = queued,
            paused = paused,
            done = done,
            failed = failed,
            historyCount = history.size,
            onPauseAll = { Downloader.pauseAll() },
            onResumeAll = { Downloader.resumeAll() },
            onClearAll = {
                // 一键清除：已完成/失败/已取消的任务 + 全部历史记录
                Downloader.clearFinished()
                History.clear(context)
                historyTick += 1
            },
        )
        if (rows.isEmpty()) {
            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                EmptyState("还没有下载记录\n在歌曲右侧点「下载」就会出现在这里")
            }
            return@Column
        }

        val shown = rows.filter { row ->
            when (filter) {
                Filter.ALL -> true
                Filter.ACTIVE -> row.task?.let {
                    it.state == Downloader.State.RUNNING ||
                        it.state == Downloader.State.QUEUED ||
                        it.state == Downloader.State.PAUSED
                } == true
                Filter.DONE -> row.task?.state == Downloader.State.DONE || row.task == null
                Filter.FAILED -> row.task?.state == Downloader.State.FAILED
            }
        }

        LazyColumn(Modifier.fillMaxWidth().weight(1f)) {
            item {
                Row(
                    Modifier.fillMaxWidth().padding(
                        horizontal = AppTheme.dimens.pagePadding,
                        vertical = AppTheme.dimens.spacingSm,
                    ),
                    horizontalArrangement = Arrangement.spacedBy(AppTheme.dimens.spacingSm),
                ) {
                    Filter.entries.forEach { f ->
                        AppChip(text = f.label, selected = filter == f, onClick = { filter = f })
                    }
                }
            }
            if (shown.isEmpty()) {
                item {
                    EmptyState(
                        "这个分类下没有记录",
                        modifier = Modifier.fillMaxWidth().padding(AppTheme.dimens.spacingXl),
                    )
                }
            }
            items(shown, key = { it.task?.mid ?: it.history?.mid ?: it.hashCode().toString() }) { row ->
                DownloadRow(row) { historyTick += 1 }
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
    historyCount: Int,
    onPauseAll: () -> Unit,
    onResumeAll: () -> Unit,
    onClearAll: () -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(horizontal = AppTheme.dimens.pagePadding)) {
        Text(
            "下载中 " + running + " · 等待 " + queued + " · 暂停 " + paused +
                " · 完成 " + done + " · 失败 " + failed + " · 历史 " + historyCount,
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
                text = "一键清除",
                enabled = done + failed > 0 || historyCount > 0,
                onClick = onClearAll,
            )
        }
    }
}

/** 任务/历史统一行：无封面，两行文字高度；字段用小胶囊分隔。 */
@Composable
private fun DownloadRow(row: RowItem, onChanged: () -> Unit) {
    val context = LocalContext.current
    val task = row.task
    val h = row.history
    val mid = task?.mid ?: h?.mid ?: return
    val title = task?.title ?: h?.title ?: ""
    val artist = task?.artist ?: h?.artist ?: ""
    val quality = task?.quality ?: h?.quality ?: ""
    val size = task?.totalBytes?.takeIf { it > 0 } ?: (h?.size ?: 0L)
    val state = task?.state

    // 本地是否存在：先查曲库索引（扫描会 prune），旧记录再兜底查 uri
    var exists by remember(h?.uri, mid) { mutableStateOf<Boolean?>(null) }
    LaunchedEffect(h?.uri, mid) {
        if (LocalLibrary.info(context, mid) != null) {
            exists = true
            return@LaunchedEffect
        }
        val uri = h?.uri.orEmpty()
        exists = if (uri.isEmpty()) {
            null
        } else {
            withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openAssetFileDescriptor(Uri.parse(uri), "r")?.use { true } ?: false
                }.getOrDefault(false)
            }
        }
    }

    val colors = AppTheme.colors
    Column(
        Modifier.fillMaxWidth()
            .padding(horizontal = AppTheme.dimens.pagePadding, vertical = AppTheme.dimens.spacing1)
            .clip(AppTheme.shapes.cardLarge)
            .background(colors.surface1)
            .padding(horizontal = AppTheme.dimens.spacingMd, vertical = AppTheme.dimens.spacing2),
    ) {
        // 第一行：歌名 + 状态胶囊 + 操作
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                title,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = AppTheme.typography.body,
                color = colors.textPrimary,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(AppTheme.dimens.spacingXs))
            val fg = when (state) {
                Downloader.State.DONE -> colors.success
                Downloader.State.FAILED -> colors.error
                Downloader.State.PAUSED, Downloader.State.QUEUED -> colors.textSecondary
                else -> colors.brand
            }
            val bg = when (state) {
                Downloader.State.DONE -> colors.brandBorder
                Downloader.State.FAILED -> colors.errorSoft
                Downloader.State.PAUSED, Downloader.State.QUEUED -> colors.surface3
                else -> colors.brandBorder
            }
            MiniChip(if (state != null) state.label else "历史", fg, bg, compact = true)
            if (task != null) TaskActions(task)
        }
        // 第二行：歌手 / 音质 / 大小 / 文件状态，各自一个小胶囊
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (artist.isNotEmpty()) {
                MiniChip(artist, colors.textSecondary, colors.surface3, compact = true)
            }
            if (quality.isNotEmpty()) {
                MiniChip(quality, colors.brand, colors.brandBorder, compact = true)
            }
            if (size > 0) {
                MiniChip(fmtBytes(size), colors.textSecondary, colors.surface3, compact = true)
            }
            when (exists) {
                true -> MiniChip("文件在", colors.success, colors.brandBorder, compact = true)
                false -> MiniChip("已删除", colors.error, colors.errorSoft, compact = true)
                null -> if (h != null && task == null) MiniChip("旧记录", colors.textTertiary, colors.surface3, compact = true)
            }
            Spacer(Modifier.weight(1f))
            if (task == null) {
                AppTextButton(text = "删除", onClick = {
                    h?.let { History.remove(context, it.path, it.time) }
                    onChanged()
                })
            }
        }
        if (state == Downloader.State.RUNNING || state == Downloader.State.QUEUED || state == Downloader.State.PAUSED) {
            AppLinearProgress(
                progress = if (state == Downloader.State.QUEUED) 0f else (task?.progress ?: 0f),
                modifier = Modifier.fillMaxWidth().padding(top = AppTheme.dimens.spacingXs),
            )
        }
        if (task != null && state == Downloader.State.FAILED && task.error.isNotEmpty()) {
            Text(
                task.error,
                style = AppTheme.typography.caption,
                color = colors.error,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = AppTheme.dimens.spacingXs),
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

private fun rankOf(t: Downloader.Task?): Int = when (t?.state) {
    Downloader.State.RUNNING -> 0
    Downloader.State.QUEUED -> 1
    Downloader.State.PAUSED -> 2
    Downloader.State.FAILED -> 3
    Downloader.State.DONE -> 4
    null -> 5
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

private fun fmtBytes(bytes: Long): String {
    if (bytes <= 0L) return "0 B"
    val kb = bytes / 1024.0
    if (kb < 1024) return if (kb < 10) String.format("%.1f KB", kb) else String.format("%.0f KB", kb)
    val mb = kb / 1024.0
    if (mb < 1024) return if (mb < 10) String.format("%.1f MB", mb) else String.format("%.0f MB", mb)
    return String.format("%.2f GB", mb / 1024.0)
}
