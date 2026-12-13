package com.tianxiaodudou.qqmusicdownloader.ui

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.tianxiaodudou.qqmusicdownloader.BuildConfig
import com.tianxiaodudou.qqmusicdownloader.net.DirStore
import com.tianxiaodudou.qqmusicdownloader.net.Downloader
import com.tianxiaodudou.qqmusicdownloader.net.Extras
import com.tianxiaodudou.qqmusicdownloader.net.History
import com.tianxiaodudou.qqmusicdownloader.net.LoginApi
import com.tianxiaodudou.qqmusicdownloader.net.MusicApi
import com.tianxiaodudou.qqmusicdownloader.net.Session
import com.tianxiaodudou.qqmusicdownloader.net.Settings
import com.tianxiaodudou.qqmusicdownloader.net.Updater
import com.tianxiaodudou.qqmusicdownloader.net.UserApi
import com.tianxiaodudou.qqmusicdownloader.player.PlayerController
import com.tianxiaodudou.qqmusicdownloader.ui.player.PlayerScreen
import com.tianxiaodudou.qqmusicdownloader.ui.player.QueueSheet
import com.tianxiaodudou.qqmusicdownloader.ui.player.coverUrl
import com.tianxiaodudou.qqmusicdownloader.ui.player.fmtMs
import com.tianxiaodudou.qqmusicdownloader.ui.theme.AppTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class Tab(val label: String) {
    Home("首页"),
    Search("搜索"),
    Library("歌单"),
    Mine("我的"),
}

@Composable
fun AppRoot() {
    val context = LocalContext.current
    var session by remember { mutableStateOf(Session.load(context)) }
    // 切换账号：不清当前登录态，只是回到登录/账号选择页
    var showAccountPicker by remember { mutableStateOf(false) }
    PlayerController.attach(context)
    // 启动时校验登录票据：失效就直接回登录页，避免带着过期 cookie 一路报错
    LaunchedEffect(Unit) {
        if (session == null) return@LaunchedEffect
        val ok = runCatching { LoginApi.ensureFresh(context) }.getOrDefault(false)
        if (ok) {
            // 迁移：老版本没账号列表，启动时把当前账号补进去
            session?.let { com.tianxiaodudou.qqmusicdownloader.net.AccountStore.upsert(context, it) }
        }
        if (!ok) {
            val dead = session
            com.tianxiaodudou.qqmusicdownloader.player.PlayerController.stopAndClear()
            com.tianxiaodudou.qqmusicdownloader.net.QqClient.session = null
            Session.clear(context)
            // 过期账号直接删掉
            if (dead != null) com.tianxiaodudou.qqmusicdownloader.net.AccountStore.remove(context, dead.uin)
            session = null
        }
    }
    val current = session

    if (current == null || showAccountPicker) {
        LoginScreen(
            onLoggedIn = { s ->
                // 必须落盘：之前只更新内存，进程一重启就要重新扫码。
                Session.save(context, s)
                com.tianxiaodudou.qqmusicdownloader.net.AccountStore.upsert(context, s)
                session = s
                showAccountPicker = false
            },
            onCancel = if (current != null) ({ showAccountPicker = false }) else null,
        )
    } else {
        MainScaffold(current, onSwitchAccount = { showAccountPicker = true }, onLogout = {
            // 退出登录必须把播放也停掉，否则服务继续放着、系统媒体键还能切歌
            com.tianxiaodudou.qqmusicdownloader.player.PlayerController.stopAndClear()
            Session.clear(context)
            session = null
        })
    }
}

@Composable
private fun MainScaffold(session: Session, onSwitchAccount: () -> Unit, onLogout: () -> Unit) {
    val context = LocalContext.current
    var tab by rememberSaveable { mutableStateOf(Tab.Home) }
    // 命令行控制：CliBridge 改 CliBus.nav，这里跟着切页（手机画面同步变化）
    LaunchedEffect(CliBus.navTicket) {
        tab = when (CliBus.navTarget) {
            "home" -> Tab.Home
            "search" -> Tab.Search
            "library" -> Tab.Library
            "mine" -> Tab.Mine
            else -> tab
        }
    }
    LaunchedEffect(tab) {
        CliBus.currentTab = when (tab) {
            Tab.Home -> "home"
            Tab.Search -> "search"
            Tab.Library -> "library"
            Tab.Mine -> "mine"
        }
    }
    var showPlayer by remember { mutableStateOf(false) }
    // 从迷你播放器点「播放列表」时，打开播放器后直接弹队列面板
    var showQueueSheet by remember { mutableStateOf(false) }
    var showDownloads by remember { mutableStateOf(false) }
    // 命令行：redownloadPlaylist 等会要求直接打开「下载管理」，用户能看着进度
    LaunchedEffect(CliBus.downloadsTicket) {
        if (CliBus.downloadsTicket > 0) showDownloads = true
    }
    val scope = rememberCoroutineScope()

    // 顺手把账号资料拉一次：既预热「我的」页，也能补上加密 uin（收藏歌单要用）
    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) {
            runCatching { LoginApi.ensureFresh(context) }
            runCatching { UserApi.fetch(context) }
        }
    }

    var dirLabel by remember { mutableStateOf(DirStore.get(context)?.lastPathSegment?.take(40) ?: "") }
    val pickDir = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            DirStore.save(context, uri)
            dirLabel = uri.lastPathSegment?.take(40) ?: "已选择"
        }
    }

    // 轻量提示条（用于“为什么不能播放”这类原因说明）
    var notice by remember { mutableStateOf("") }
    fun showNotice(text: String) { notice = text }
    // 播放失败（含账户无权限）时，在列表/桌面也弹一条提示，而不是只在播放页里的一行小字
    LaunchedEffect(Unit) {
        PlayerController.onPlaybackError = { msg -> showNotice(msg) }
    }
    LaunchedEffect(notice) {
        if (notice.isNotEmpty()) {
            kotlinx.coroutines.delay(3500)
            notice = ""
        }
    }

    // 不做任何预判：任何歌都直接进播放页尝试。取不到音源时由 PlayerController 报原因。
    fun playAt(list: List<MusicApi.Song>, i: Int) {
        if (i !in list.indices) return
        Nav.clear()
        PlayerController.play(list, i)
        showPlayer = true
    }

    // 统一返回链：下载管理 -> 播放页 -> 详情页栈 -> 回到首页标签；到了首页才交给系统退出。
    val canBack = showDownloads || showPlayer || Nav.stack.isNotEmpty() || tab != Tab.Home
    BackHandler(enabled = canBack) {
        when {
            showDownloads -> showDownloads = false
            showPlayer -> showPlayer = false
            Nav.stack.isNotEmpty() -> Nav.pop()
            else -> tab = Tab.Home
        }
    }

    Box(Modifier.fillMaxSize()) {
        if (notice.isNotEmpty()) {
            Box(Modifier.fillMaxSize().padding(horizontal = AppTheme.dimens.pagePadding)) {
                Text(
                    notice,
                    color = AppTheme.colors.textPrimary,
                    fontSize = AppTheme.typography.bodySmall.fontSize,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = AppTheme.dimens.coverLg)
                        .clip(AppTheme.shapes.dialog)
                        .background(AppTheme.colors.surface1)
                        .padding(horizontal = AppTheme.dimens.spacingMd, vertical = AppTheme.dimens.spacingSm),
                )
            }
        }
        Scaffold(
            containerColor = androidx.compose.ui.graphics.Color.Transparent,
            bottomBar = {
                Column {
                    // 全局播放器常驻，不再随是否有歌曲而隐藏
                    MiniPlayer(
                        onOpen = { showPlayer = true },
                        onQueue = { showQueueSheet = true },
                    )
                    NavigationBar(containerColor = if (com.tianxiaodudou.qqmusicdownloader.net.Settings.bgMode(context, "global") != "theme") androidx.compose.ui.graphics.Color.Transparent else AppTheme.colors.bgElevated, tonalElevation = AppTheme.dimens.none) {
                        Tab.entries.forEach { item ->
                            // 搜索入口已挪到首页右上角，底栏不再占位
                            if (item == Tab.Search) return@forEach
                            NavigationBarItem(
                                modifier = Modifier.testTag("tab_" + item.name.lowercase()),
                                selected = tab == item,
                                onClick = {
                                    // 首页按钮合并刷新：已在首页就刷新，否则先回首页
                                    if (item == Tab.Home && tab == Tab.Home) {
                                        HomeConfig.refresh()
                                        Toast.makeText(context, "正在刷新首页…", Toast.LENGTH_SHORT).show()
                                    } else {
                                        tab = item
                                    }
                                },
                                icon = {
                                    Icon(
                                        when (item) {
                                            Tab.Home -> Icons.Rounded.Home
                                            Tab.Search -> Icons.Rounded.Search
                                            Tab.Library -> Icons.Rounded.LibraryMusic
                                            Tab.Mine -> Icons.Rounded.Person
                                        },
                                        contentDescription = item.label,
                                        modifier = Modifier.size(AppTheme.dimens.iconLg),
                                    )
                                },
                                label = { Text(item.label, fontSize = AppTheme.typography.badge.fontSize) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.primary,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = AppTheme.colors.brandSoft,
                                ),
                            )
                        }
                    }
                }
            },
        ) { inner ->
            Box(Modifier.fillMaxSize().padding(inner)) {
                val pageKey = when (tab) {
                    Tab.Home -> "home"
                    Tab.Search -> "search"
                    Tab.Library -> "library"
                    Tab.Mine -> "mine"
                }
                AppBackground(pageKey) {
                when (tab) {
                    Tab.Home -> HomeScreen(
                        onPlay = { list, i -> playAt(list, i) },
                        onDownload = { Downloader.enqueue(context, it) },
                        onSearch = { kw ->
                            SearchBus.submit(kw)
                            tab = Tab.Search
                        },
                        onOpenSearch = { tab = Tab.Search },
                    )
                    Tab.Search -> SearchScreen(onPlay = { list, i -> playAt(list, i) }, onDownload = { Downloader.enqueue(context, it) })
                    Tab.Library -> LibraryScreen(onPlay = { list, i -> playAt(list, i) }, onDownload = { Downloader.enqueue(context, it) })
                    Tab.Mine -> MinePage(
                        session = session,
                        dirLabel = dirLabel,
                        onPickDir = { pickDir.launch(null) },
                        onDownloads = { showDownloads = true },
                        onSwitchAccount = onSwitchAccount,
                        onLogout = onLogout,
                    )
                }
                }
            }
        }

        if (showQueueSheet) {
            AppSheet(onDismiss = { showQueueSheet = false }) {
                QueueSheet(
                    queue = PlayerController.queue,
                    index = PlayerController.index,
                    playing = PlayerController.playing,
                    onPick = { i ->
                        PlayerController.playAt(i)
                        showQueueSheet = false
                    },
                    onRemove = { i -> PlayerController.removeAt(i) },
                    onClear = {
                        PlayerController.clearQueue()
                        showQueueSheet = false
                    },
                    onShuffleAll = {
                        PlayerController.changeMode(PlayerController.Mode.SHUFFLE)
                        if (PlayerController.queue.isNotEmpty()) PlayerController.playAt(0)
                    },
                )
            }
        }

        if (showDownloads && !showPlayer) {
            AppBackground("downloads") {
            Box(Modifier.fillMaxSize()) {
                Column(Modifier.fillMaxSize().statusBarsPadding()) {
                    Row(Modifier.fillMaxWidth().height(AppTheme.dimens.topBarHeight).padding(horizontal = AppTheme.dimens.spacingXs), verticalAlignment = Alignment.CenterVertically) {
                        AppIconButton(onClick = { showDownloads = false }, modifier = Modifier.size(AppTheme.dimens.touchTarget)) {
                            Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "返回")
                        }
                        Text("下载管理", fontSize = AppTheme.typography.sectionTitle.fontSize, fontWeight = FontWeight.SemiBold)
                    }
                    DownloadsScreen()
                }
            }
            }
        }

        if (Nav.stack.isNotEmpty()) {
            RouteHost(
                onPlay = { list, i -> playAt(list, i) },
                onDownload = { Downloader.enqueue(context, it) },
            )
        }

        AnimatedVisibility(
            visible = showPlayer,
            enter = slideInVertically(initialOffsetY = { it }) + fadeIn(tween(160)),
            exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(tween(140)),
        ) {
            AppBackground("player") {
                PlayerScreen(onExit = { showPlayer = false })
            }
        }
    }
}

@Composable
private fun MiniPlayer(onOpen: () -> Unit, onQueue: () -> Unit) {
    val song = PlayerController.current
    val miniCtx = androidx.compose.ui.platform.LocalContext.current
    val miniBgActive = com.tianxiaodudou.qqmusicdownloader.net.Settings.bgMode(miniCtx, "global") != "theme"
    val dur = PlayerController.durationMs
    val pos = PlayerController.positionMs
    Column(
        Modifier.fillMaxWidth().background(
            if (miniBgActive) androidx.compose.ui.graphics.Color.Transparent else AppTheme.colors.surface1,
        ),
    ) {
        Box(Modifier.fillMaxWidth().height(AppTheme.dimens.trackThin).background(AppTheme.colors.progressTrack)) {
            if (dur > 0) {
                Box(Modifier.fillMaxWidth((pos.toFloat() / dur).coerceIn(0f, 1f)).height(AppTheme.dimens.trackThin).background(MaterialTheme.colorScheme.primary))
            }
        }
        Row(
            Modifier.fillMaxWidth().clickable(onClick = onOpen).padding(horizontal = AppTheme.dimens.spacingMd, vertical = AppTheme.dimens.spacingSm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val cover = if (song == null) "" else coverUrl(song.albumMid, 300)
            Box(
                Modifier.size(AppTheme.dimens.coverSm).clip(AppTheme.shapes.cover).background(AppTheme.colors.coverPlaceholder),
                contentAlignment = Alignment.Center,
            ) {
                if (cover.isNotEmpty()) {
                    AsyncImage(model = cover, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                } else {
                    Text("♪", color = AppTheme.colors.textSecondary, style = AppTheme.typography.title)
                }
            }
            Spacer(Modifier.width(AppTheme.dimens.spacing10))
            Column(Modifier.weight(1f)) {
                Text(
                    song?.name ?: "未在播放",
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                    style = AppTheme.typography.bodySmall, color = AppTheme.colors.textPrimary,
                )
                Text(
                    when {
                        song == null -> "点这里打开播放器"
                        PlayerController.loading -> "正在准备音源…"
                        else -> song.singers
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    fontSize = AppTheme.typography.badge.fontSize,
                    color = AppTheme.colors.textSecondary,
                )
            }
            AppIconButton(onClick = { PlayerController.prev() }, modifier = Modifier.size(AppTheme.dimens.touchTarget)) {
                Icon(Icons.Rounded.SkipPrevious, contentDescription = "上一首", tint = AppTheme.colors.textPrimary)
            }
            AppIconButton(onClick = { PlayerController.toggle() }, modifier = Modifier.size(AppTheme.dimens.touchTarget)) {
                Icon(
                    if (PlayerController.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = "播放/暂停",
                    tint = AppTheme.colors.textPrimary,
                )
            }
            AppIconButton(onClick = { PlayerController.next() }, modifier = Modifier.size(AppTheme.dimens.touchTarget)) {
                Icon(Icons.Rounded.SkipNext, contentDescription = "下一首", tint = AppTheme.colors.textPrimary)
            }
            AppIconButton(onClick = onQueue, modifier = Modifier.size(AppTheme.dimens.touchTarget)) {
                Icon(Icons.AutoMirrored.Rounded.QueueMusic, contentDescription = "播放列表", tint = AppTheme.colors.textPrimary)
            }
        }
    }
}

/** 实时音频状态卡片：当前文件、音质、格式、卸载、缓冲。 */
@Composable
private fun AudioStatusCard(context: android.content.Context) {
    val song = PlayerController.current
    val stats = com.tianxiaodudou.qqmusicdownloader.player.AudioStats
    val pcmTier = com.tianxiaodudou.qqmusicdownloader.player.AudioTuning.pcmTier(context)
    val loadTier = com.tianxiaodudou.qqmusicdownloader.player.AudioTuning.loadTier(context)
    val actualQ = com.tianxiaodudou.qqmusicdownloader.player.SongSize.qualityOfLabel(PlayerController.actualQuality)
    val sizeText = remember(song?.mid, actualQ) {
        val s = song ?: return@remember "—"
        val q = actualQ ?: return@remember "—"
        com.tianxiaodudou.qqmusicdownloader.player.SongSize.fmt(
            com.tianxiaodudou.qqmusicdownloader.player.SongSize.bytesOf(s, q),
        )
    }
    Column(
        Modifier.fillMaxWidth().padding(horizontal = AppTheme.dimens.pagePadding, vertical = AppTheme.dimens.spacingSm)
            .clip(AppTheme.shapes.cardMedium).background(AppTheme.colors.surface1)
            .padding(AppTheme.dimens.spacingMd),
    ) {
        Text("音频状态", fontSize = AppTheme.typography.caption.fontSize, color = AppTheme.colors.textSecondary)
        Spacer(Modifier.height(AppTheme.dimens.spacingSm))
        StatLine("文件", song?.name ?: "未在播放")
        StatLine("音质", PlayerController.actualQuality.ifEmpty { "—" })
        StatLine("文件大小", sizeText + if (actualQ != null) "（实际播放：" + actualQ.label + "）" else "")
        // 选择器里的档位大小和实际播放的可能不是一个文件（例如开了「卸载优先」会实际播 320k MP3）
        run {
            val capQ = Settings.quality(context)
            val capSize = com.tianxiaodudou.qqmusicdownloader.player.SongSize.fmt(
                song?.let { com.tianxiaodudou.qqmusicdownloader.player.SongSize.bytesOf(it, capQ) } ?: 0L,
            )
            StatLine("音质上限", capQ.label + " · " + capSize)
        }
        StatLine("码率", if (stats.bitrateKbps > 0) stats.bitrateKbps.toString() + " kbps（PCM）" else "—")
        StatLine("位数", if (stats.encoding == 4) "32-bit float" else if (stats.encoding == 2) "16-bit" else "—")
        StatLine("声道", if (stats.channels > 0) stats.channels.toString() else "—")
        StatLine("编码", stats.codecMime.ifEmpty { "—" })
        StatLine("硬件卸载", if (stats.offload) "已激活（DSP 直出）" else "未激活（应用解码 + 混音）")
        StatLine("卸载支持", "MP3 " + (if (stats.offloadMp3) "✓" else "✗") + " / AAC " + (if (stats.offloadAac) "✓" else "✗") + " / FLAC " + (if (stats.offloadFlac) "✓" else "✗"))
        if (!stats.offload && song != null) {
            Text(
                stats.offloadHint(),
                fontSize = AppTheme.typography.caption.fontSize,
                color = AppTheme.colors.textSecondary,
                modifier = Modifier.padding(top = AppTheme.dimens.spacing3),
            )
        }
        StatLine("PCM 缓冲", if (stats.bufferMs > 0) stats.bufferMs.toString() + " ms / " + stats.bufferBytes / 1024 + " KB（" + pcmTier.mult + "×）" else pcmTier.label)
        StatLine("LoadControl", loadTier.label)
        StatLine("采样率", if (stats.sampleRate > 0) stats.sampleRate.toString() + " Hz" else "—")
        StatLine("输出路由", stats.routeName.ifEmpty { "—" })
        StatLine("音频会话", if (stats.sessionId != 0) stats.sessionId.toString() else "—")
        StatLine("播放来源", if (stats.localPlayback) "本地已下载（音质达标）" else "在线流")
        StatLine("缓冲余量", stats.bufferAheadMs.toString() + " ms")
        StatLine("实时下行", stats.netKbps.toString() + " KB/s")
        StatLine("卡顿计数", if (stats.underrunCount > 0) stats.underrunCount.toString() + " 次（最近 " + android.text.format.DateFormat.format("HH:mm:ss", stats.lastUnderrunAt) + "）" else "0")
        StatLine("Sink 错误", stats.sinkErrors.toString() + " · 时间戳跳变 " + stats.timestampJumps)
    }
}

@Composable
private fun StatLine(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = AppTheme.dimens.spacing3), verticalAlignment = Alignment.CenterVertically) {
        Text(label, fontSize = AppTheme.typography.caption.fontSize, color = AppTheme.colors.textSecondary, modifier = Modifier.width(AppTheme.dimens.qrSize * 0.45f))
        Text(value, fontSize = AppTheme.typography.bodySmall.fontSize, color = AppTheme.colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** 档位选择对话框：每个档位都有说明。 */
@Composable
private fun TierDialog(
    title: String,
    intro: String,
    options: List<Pair<String, String>>,
    current: Int,
    onPick: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(Modifier.heightIn(max = AppTheme.dimens.detailCover).verticalScroll(rememberScrollState())) {
                Text(intro, fontSize = AppTheme.typography.caption.fontSize, color = AppTheme.colors.textSecondary)
                Spacer(Modifier.height(AppTheme.dimens.spacingSm))
                options.forEachIndexed { i, (label, desc) ->
                    Column(
                        Modifier.fillMaxWidth().clickable { onPick(i) }.padding(vertical = AppTheme.dimens.spacingMd),
                    ) {
                        Text(
                            (if (i == current) "● " else "○ ") + label,
                            fontSize = AppTheme.typography.title.fontSize,
                            color = if (i == current) AppTheme.colors.brand else AppTheme.colors.textPrimary,
                        )
                        Text(desc, fontSize = AppTheme.typography.caption.fontSize, color = AppTheme.colors.textSecondary)
                    }
                }
            }
        },
        confirmButton = { AppTextButton("关闭") { onDismiss() } },
    )
}

@Composable
private fun MinePage(
    session: Session,
    dirLabel: String,
    onPickDir: () -> Unit,
    onDownloads: () -> Unit,
    onSwitchAccount: () -> Unit,
    onLogout: () -> Unit,
) {
    val context = LocalContext.current
    var toast by remember { mutableStateOf("") }
    var offsetCount by remember { mutableStateOf(Settings.offsetCount(context)) }
    var profile by remember { mutableStateOf<UserApi.Profile?>(null) }
    var showAbout by remember { mutableStateOf(false) }
    var showBg by remember { mutableStateOf(false) }
    var showLyricsStyle by remember { mutableStateOf(false) }
    var checking by remember { mutableStateOf(false) }
    var update by remember { mutableStateOf<Updater.Release?>(null) }
    var downloading by remember { mutableStateOf(false) }
    var progress by remember { mutableIntStateOf(0) }
    var updateError by remember { mutableStateOf("") }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val main = remember { android.os.Handler(android.os.Looper.getMainLooper()) }
    var loginState by remember { mutableStateOf("检查中…") }
    // 「我的」页分组折叠：默认全收起，同一时间只允许展开一个
    var openSection by remember { mutableStateOf("") }
    var autoDowngrade by remember { mutableStateOf(Settings.autoDowngrade(context)) }
    var offload by remember { mutableStateOf(Settings.audioOffload(context)) }
    var offloadMp3 by remember { mutableStateOf(Settings.offloadPreferMp3(context)) }
    var showPcm by remember { mutableStateOf(false) }
    var showLoad by remember { mutableStateOf(false) }
    var glitchLog by remember { mutableStateOf(Settings.glitchLog(context)) }
    var desktopLyrics by remember { mutableStateOf(Settings.desktopLyrics(context)) }
    var btLyrics by remember { mutableStateOf(Settings.btLyrics(context)) }
    var listenAndSave by remember { mutableStateOf(Settings.listenAndSave(context)) }
    var themeMode by remember { mutableStateOf(Settings.themeMode(context)) }
    var showTheme by remember { mutableStateOf(false) }
    // 悬浮窗权限走系统授权页，回来后再真正拉起悬浮歌词
    val overlayPermission = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        val ok = android.provider.Settings.canDrawOverlays(context)
        desktopLyrics = ok
        Settings.setDesktopLyrics(context, ok)
        com.tianxiaodudou.qqmusicdownloader.player.DesktopLyrics.setEnabled(context, ok)
        if (!ok) toast = "没有悬浮窗权限，桌面歌词无法显示"
    }
    fun toggleSection(key: String) { openSection = if (openSection == key) "" else key }

    LaunchedEffect(Unit) {
        val ok = runCatching { LoginApi.ensureFresh(context) }.getOrDefault(false)
        loginState = if (ok) "正常" else "已过期，点此重新登录"
        // 启动后台检查更新：有新版本才弹窗；失败 / 没有新版本什么都不做
        runCatching { Updater.latest(BuildConfig.VERSION_NAME) }.getOrNull()?.let { update = it }
        // 启动时补扫一次下载目录：旧命名的文件也能被识别成本地曲库
        withContext(Dispatchers.IO) { runCatching { com.tianxiaodudou.qqmusicdownloader.net.LocalImporter.scan(context) } }
    }

    fun checkUpdate() {
        if (checking || downloading) return
        checking = true
        scope.launch {
            val r = withContext(Dispatchers.IO) {
                runCatching { Updater.latest(BuildConfig.VERSION_NAME) }
            }
            checking = false
            r.onSuccess { rel ->
                if (rel == null) toast = "已是最新版本 v" + BuildConfig.VERSION_NAME else update = rel
            }.onFailure {
                toast = "检查更新失败：" + (it.message ?: "网络异常")
            }
        }
    }

    fun startDownload(rel: Updater.Release) {
        if (downloading) return
        downloading = true
        progress = 0
        scope.launch {
            // 任何异常都在这里收口：下载失败只提示，不让整个应用崩掉
            val f = runCatching {
                Updater.download(context, rel) { pr -> main.post { progress = pr } }
            }.getOrNull()
            downloading = false
            if (f == null) {
                toast = "下载失败，请检查网络后重试"
                update = null
            } else {
                val ok = runCatching { Updater.install(context, f) }.getOrDefault(false)
                update = null
                if (!ok) toast = "已下载完成，请在系统设置里允许安装后重试"
            }
        }
    }

    LaunchedEffect(Unit) {
        profile = withContext(kotlinx.coroutines.Dispatchers.IO) {
            runCatching { UserApi.fetch(context) }.getOrNull()
        }
    }
    val p = profile
    val nickname = p?.nickname?.ifEmpty { session.nickname } ?: session.nickname.ifEmpty { "已登录" }
    val avatar = p?.avatar?.ifEmpty { null } ?: UserApi.avatarOf(session.uin)
    val vipLabel = p?.vipLabel ?: "未开通"
    val isVip = p?.isVip == true
    val vipLevel = if (p != null) p.vipLevel else 0
    val musicLevel = if (p != null) p.musicLevel else 0

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(AppTheme.dimens.spacing20),
    ) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = AppTheme.dimens.pagePadding)
                .clip(AppTheme.shapes.dialog).background(CardBg).padding(AppTheme.dimens.pagePadding),
        ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AsyncImage(
                model = avatar,
                contentDescription = "头像",
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(AppTheme.dimens.coverLg).clip(CircleShape).background(AppTheme.colors.coverPlaceholder),
            )
            Spacer(Modifier.width(AppTheme.dimens.spacing14))
            Column(Modifier.weight(1f)) {
                Text(
                    text = nickname,
                    fontSize = AppTheme.typography.pageTitle.fontSize,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Spacer(Modifier.height(AppTheme.dimens.spacing3))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        vipLabel,
                        fontSize = AppTheme.typography.caption.fontSize,
                        color = if (isVip) AppTheme.colors.warning else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(if (isVip) AppTheme.colors.warningSoft else AppTheme.colors.chipBg)
                            .padding(horizontal = AppTheme.dimens.spacingSm, vertical = AppTheme.dimens.spacing3),
                    )
                    Spacer(Modifier.width(AppTheme.dimens.spacingSm))
                    Text(
                        if (isVip) "VIP Lv." + vipLevel else "听歌 Lv." + musicLevel,
                        fontSize = AppTheme.typography.caption.fontSize,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.width(AppTheme.dimens.spacingSm))
                    Text(
                        // loginType：2=QQ 扫码、1=微信、0=手机号
                        when (session.loginType) {
                            2 -> "QQ 登录"
                            1 -> "微信登录"
                            0 -> "手机号登录"
                            else -> "QQ 登录"
                        },
                        fontSize = AppTheme.typography.caption.fontSize,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(AppTheme.colors.chipBg)
                            .padding(horizontal = AppTheme.dimens.spacingSm, vertical = AppTheme.dimens.spacing3),
                    )
                }
            }
        }
        Spacer(Modifier.height(AppTheme.dimens.spacingSm))
        val dateFmt = remember { java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.getDefault()) }
        val normalEnd = p?.normalVipEnd ?: 0L
        val superEnd = p?.superVipEnd ?: 0L
        val svipEnd = p?.svipEnd ?: 0L
        val nowMs = System.currentTimeMillis()
        if (normalEnd > 0) {
            Text(
                "绿钻 " + dateFmt.format(java.util.Date(normalEnd)) + " 到期",
                fontSize = AppTheme.typography.caption.fontSize,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (svipEnd > 0) {
            val expired = svipEnd <= nowMs
            Text(
                "豪华绿钻 " + dateFmt.format(java.util.Date(svipEnd)) + (if (expired) " 已过期" else " 到期"),
                fontSize = AppTheme.typography.caption.fontSize,
                color = if (expired) MaterialTheme.colorScheme.onSurfaceVariant else AppTheme.colors.warning,
            )
        }
        if (superEnd > 0) {
            val expired = superEnd <= nowMs
            Text(
                "超级会员 " + dateFmt.format(java.util.Date(superEnd)) + (if (expired) " 已过期" else " 到期"),
                fontSize = AppTheme.typography.caption.fontSize,
                color = if (expired) MaterialTheme.colorScheme.onSurfaceVariant else AppTheme.colors.warning,
            )
        }
        if (normalEnd <= 0 && superEnd <= 0 && svipEnd <= 0) {
            Text(
                if (isVip) "会员到期时间未知" else "未开通会员 · 开通可听无损",
                fontSize = AppTheme.typography.caption.fontSize,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        }

        Spacer(Modifier.height(AppTheme.dimens.spacing6))
        FoldSection("内容与发现", openSection == "content", onToggle = { toggleSection("content") }) {
            MineRow("收藏的专辑", "收藏的数字专辑") { Nav.push(Route.FavLibrary(true)) }
            MineRow("关注与粉丝", "关注的歌手 / 用户、粉丝、好友") { Nav.push(Route.Social) }
            MineRow("首页模块", "各模块显示 / 隐藏与条数", divider = false) { Nav.push(Route.HomeModules) }
        }
        FoldSection("播放", openSection == "play", onToggle = { toggleSection("play") }) {
            MineRow(
                "硬件音频卸载",
                if (offload) "已开启 · 压缩帧直送 DSP，省 CPU（重放生效）" else "已关闭 · 走应用解码普通路径",
            ) {
                offload = !offload
                Settings.setAudioOffload(context, offload)
                toast = if (offload) "下次播放生效：已启用硬件卸载" else "下次播放生效：已改为普通解码路径"
            }
            MineRow(
                "卸载优先（播放用 MP3）",
                if (offloadMp3) "已开启 · 设备仅支持 MP3 卸载，播放统一 320k MP3（下载不受影响）" else "已关闭 · 按所选音质播放",
            ) {
                offloadMp3 = !offloadMp3
                Settings.setOffloadPreferMp3(context, offloadMp3)
                toast = if (offloadMp3) "已开启：下次播放起改用 320k MP3，可启用硬件卸载" else "已关闭：按音质上限播放"
            }
            MineRow("PCM 缓冲（AudioTrack）", com.tianxiaodudou.qqmusicdownloader.player.AudioTuning.pcmTier(context).label) { showPcm = true }
            MineRow("LoadControl 缓冲", com.tianxiaodudou.qqmusicdownloader.player.AudioTuning.loadTier(context).label) { showLoad = true }
            MineRow(
                "卡顿自动降音质",
                if (autoDowngrade) "卡住 6 秒自动降一档" else "卡顿也保持当前音质",
            ) {
                autoDowngrade = !autoDowngrade
                Settings.setAutoDowngrade(context, autoDowngrade)
            }
            MineRow(
                "边听边存",
                if (listenAndSave) "已开启 · 播放时自动下载到本地（已下载的跳过）" else "已关闭 · 只播不下",
            ) {
                val want = !listenAndSave
                if (want && com.tianxiaodudou.qqmusicdownloader.net.DirStore.get(context) == null) {
                    toast = "请先到「下载目录」选一个文件夹"
                } else {
                    listenAndSave = want
                    Settings.setListenAndSave(context, want)
                    toast = if (want) "已开启：播放时自动下载，下一首起生效" else "已关闭边听边存"
                }
            }
        }
        FoldSection("歌词与外观", openSection == "lyric", onToggle = { toggleSection("lyric") }) {
            MineRow(
                "歌词样式",
                "字号 " + Settings.lyricsSize(context) + " · " +
                    (if (Settings.lyricsLines(context) > 1) "2 行" else "1 行") + " · " +
                    when (Settings.lyricsAlign(context)) {
                        "left" -> "左对齐"
                        "right" -> "右对齐"
                        else -> "居中"
                    },
            ) { showLyricsStyle = true }
            MineRow(
                "页面背景",
                when (Settings.bgMode(context, "global")) {
                    "preset" -> "内置渐变：" + (BgPresets.list.firstOrNull { it.id == Settings.bgPreset(context, "global") }?.name ?: "")
                    "image" -> "本地图片 · 透明度 " + Settings.bgAlpha(context, "global") + "%"
                    else -> "跟随主题"
                },
            ) { showBg = true }
            MineRow(
                "桌面歌词",
                if (desktopLyrics) "已开启 · 悬浮窗可拖动" else "已关闭 · 需要悬浮窗权限",
            ) {
                val want = !desktopLyrics
                if (want && !android.provider.Settings.canDrawOverlays(context)) {
                    runCatching {
                        overlayPermission.launch(
                            android.content.Intent(
                                android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                android.net.Uri.parse("package:" + context.packageName),
                            )
                        )
                    }
                } else {
                    desktopLyrics = want
                    Settings.setDesktopLyrics(context, want)
                    com.tianxiaodudou.qqmusicdownloader.player.DesktopLyrics.setEnabled(context, want)
                }
            }
            MineRow(
                "蓝牙歌词",
                if (btLyrics) "已开启 · 车机标题显示当前歌词" else "已关闭 · 车机显示歌名",
            ) {
                btLyrics = !btLyrics
                Settings.setBtLyrics(context, btLyrics)
                com.tianxiaodudou.qqmusicdownloader.player.PlayerController.refreshMetadata()
            }
            MineRow("主题", themeMode.label) { showTheme = true }
            MineRow("清除歌词偏移", offsetCount.toString() + " 首已调整", divider = false) {
                Settings.clearOffsets(context)
                offsetCount = 0
                toast = "已清除"
            }
        }
        FoldSection("下载与存储", openSection == "storage", onToggle = { toggleSection("storage") }) {
            MineRow("下载管理", "下载的歌曲与历史记录") { onDownloads() }
            MineRow("下载目录", dirLabel.ifEmpty { "未选择" }) { onPickDir() }
            MineRow("清理缓存", "无损解密缓存与临时文件", divider = false) {
                val freed = Settings.clearCache(context)
                toast = "已清理 " + (freed / 1024 / 1024) + " MB"
            }
        }
        FoldSection("音频诊断", openSection == "diag", onToggle = { toggleSection("diag") }) {
            AudioStatusCard(context)
            MineRow(
                "卡顿日志探测",
                if (glitchLog) "已开启 · underrun 等事件写入 diag.log" else "已关闭 · 排查卡顿时再开（系统层日志需 root）",
                divider = false,
            ) {
                val want = !glitchLog
                glitchLog = want
                Settings.setGlitchLog(context, want)
                if (want) {
                    toast = "正在申请 root 权限…（Magisk/KernelSU 会弹授权框，请点允许）"
                    scope.launch {
                        val ok = withContext(Dispatchers.IO) {
                            com.tianxiaodudou.qqmusicdownloader.player.RootShell.request(context)
                        }
                        toast = if (ok) {
                            "已开启；root 已授权（" + com.tianxiaodudou.qqmusicdownloader.player.RootShell.manager + "），卡顿时会抓系统日志"
                        } else {
                            "已开启；未获得 root，只记录应用层日志（root 需在管理器里允许本应用）"
                        }
                    }
                } else {
                    toast = "已关闭卡顿日志"
                }
            }
        }
        FoldSection("账号与关于", openSection == "about", onToggle = { toggleSection("about") }) {
            MineRow("登录状态", loginState) {
                if (loginState.contains("过期")) onLogout()
            }
            MineRow(
                "检查更新",
                if (checking) "检查中…" else "当前 v" + BuildConfig.VERSION_NAME,
            ) { checkUpdate() }
            MineRow("关于", "版本、开源许可与反馈", divider = false) { showAbout = true }
        }

        if (toast.isNotEmpty()) {
            Spacer(Modifier.height(AppTheme.dimens.spacing10))
            Text(
                toast,
                fontSize = AppTheme.typography.bodySmall.fontSize,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = AppTheme.dimens.pagePadding),
            )
        }

        Spacer(Modifier.height(AppTheme.dimens.spacing18))
        Text(
            "QQ音乐播放器 " + BuildConfig.VERSION_NAME,
            fontSize = AppTheme.typography.caption.fontSize,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.fillMaxWidth().padding(horizontal = AppTheme.dimens.pagePadding),
        )
        Spacer(Modifier.height(AppTheme.dimens.spacing10))
        AppSecondaryButton(
            onClick = onSwitchAccount,
            modifier = Modifier.fillMaxWidth().padding(horizontal = AppTheme.dimens.pagePadding),
        ) { Text("切换账号") }
        Spacer(Modifier.height(AppTheme.dimens.spacingXs))
        AppSecondaryButton(
            onClick = {
                scope.launch { withContext(Dispatchers.IO) { runCatching { Extras.logout() } } }
                onLogout()
            },
            modifier = Modifier.fillMaxWidth().padding(horizontal = AppTheme.dimens.pagePadding),
        ) { Text("退出登录") }
    }


    if (showPcm) {
        TierDialog(
            title = "PCM 缓冲（AudioTrack）",
            intro = "解码后的 PCM 会先进入系统音频队列。队列越长，系统被相机/亮屏/桌面模糊抢 CPU 时越不容易断粮（咔哒声），代价是操作延迟变大。",
            options = com.tianxiaodudou.qqmusicdownloader.player.AudioTuning.PCM_TIERS.map { it.label to it.desc },
            current = Settings.pcmBufferTier(context),
            onPick = { i ->
                Settings.setPcmBufferTier(context, i)
                showPcm = false
                toast = "PCM 缓冲已改，重新播放后生效"
            },
            onDismiss = { showPcm = false },
        )
    }
    if (showLoad) {
        TierDialog(
            title = "LoadControl 缓冲",
            intro = "播放器提前下载/解码多少音频。越大越抗网络抖动，但也更吃内存、起播更慢。",
            options = com.tianxiaodudou.qqmusicdownloader.player.AudioTuning.LOAD_TIERS.map { it.label to it.desc },
            current = Settings.loadBufferTier(context),
            onPick = { i ->
                Settings.setLoadBufferTier(context, i)
                showLoad = false
                toast = "LoadControl 缓冲已改，重新播放后生效"
            },
            onDismiss = { showLoad = false },
        )
    }

    if (showTheme) {
        AlertDialog(
            onDismissRequest = { showTheme = false },
            title = { Text("主题") },
            text = {
                Column {
                    com.tianxiaodudou.qqmusicdownloader.ui.theme.ThemeMode.entries.forEach { opt ->
                        Row(
                            Modifier.fillMaxWidth()
                                .clickable {
                                    themeMode = opt
                                    com.tianxiaodudou.qqmusicdownloader.ui.theme.ThemeStore.set(context, opt)
                                    com.tianxiaodudou.qqmusicdownloader.player.DesktopLyrics.refresh(context)
                                    showTheme = false
                                }
                                .padding(vertical = AppTheme.dimens.spacingMd),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                if (themeMode == opt) "● " else "○ ",
                                color = if (themeMode == opt) AppTheme.colors.brand else AppTheme.colors.textSecondary,
                            )
                            Text(opt.label, style = AppTheme.typography.body)
                        }
                    }
                }
            },
            confirmButton = { AppTextButton("关闭") { showTheme = false } },
        )
    }

    if (showLyricsStyle) {
        AppSheet(onDismiss = { showLyricsStyle = false }) {
            LyricsStyleSheet(onDismiss = { showLyricsStyle = false })
        }
    }

    if (showBg) {
        AppSheet(onDismiss = { showBg = false }) {
            BackgroundSheet(onDismiss = { showBg = false })
        }
    }

    if (showAbout) {
        AlertDialog(
            onDismissRequest = { showAbout = false },
            title = { Text("关于") },
            text = {
                Column {
                    Text("QQ音乐播放器 " + BuildConfig.VERSION_NAME, fontSize = AppTheme.typography.body.fontSize)
                    Spacer(Modifier.height(AppTheme.dimens.spacing6))
                    Text(
                        "完全本地运行：登录、搜索、歌单、播放、歌词都在设备上完成，不经过任何中转服务器。\n\n开源许可：MIT License\n接口参考：QQMusicApi\n问题反馈：github.com/Tianxiaodudou/qqmusic-android/issues",
                        fontSize = AppTheme.typography.bodySmall.fontSize,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            confirmButton = { AppTextButton(onClick = { showAbout = false }) { Text("好") } },
        )
    }

    update?.let { rel ->
        AlertDialog(
            onDismissRequest = { if (!downloading) update = null },
            title = { Text("发现新版本 v" + rel.version) },
            text = {
                Column {
                    if (downloading) {
                        AppLinearProgress(progress / 100f, Modifier.fillMaxWidth())
                        Spacer(Modifier.height(AppTheme.dimens.spacingSm))
                        Text("正在下载 $progress%", fontSize = AppTheme.typography.bodySmall.fontSize, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        Text("更新日志", fontSize = AppTheme.typography.bodySmall.fontSize, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(AppTheme.dimens.spacingXs))
                        Box(
                            Modifier.heightIn(max = AppTheme.dimens.detailCover).verticalScroll(rememberScrollState()),
                        ) {
                            Text(
                                plainNotes(rel.notes).ifEmpty { "这次发布没有取到更新日志，点「浏览器下载」可以看完整说明" },
                                style = AppTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            },
            confirmButton = {
                if (downloading) {
                    AppTextButton(onClick = {}, enabled = false) { Text("下载中…") }
                } else {
                    AppTextButton(onClick = { startDownload(rel) }) { Text("立即更新") }
                }
            },
            dismissButton = {
                if (!downloading) {
                    AppTextButton(onClick = {
                        update = null
                        com.tianxiaodudou.qqmusicdownloader.ui.player.openUrl(
                            context,
                            "https://github.com/Tianxiaodudou/qqmusic-android/releases/latest",
                        )
                    }) { Text("浏览器下载") }
                }
            },
        )
    }

    if (updateError.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { updateError = "" },
            title = { Text("检查更新失败") },
            text = {
                Text(
                    updateError + "\n\n可以直接到 Release 页面下载最新安装包。",
                    fontSize = AppTheme.typography.bodySmall.fontSize,
                )
            },
            confirmButton = {
                AppTextButton(onClick = {
                    com.tianxiaodudou.qqmusicdownloader.ui.player.openUrl(
                        context,
                        "https://github.com/Tianxiaodudou/qqmusic-android/releases/latest",
                    )
                    updateError = ""
                }) { Text("打开浏览器") }
            },
            dismissButton = { AppTextButton(onClick = { updateError = "" }) { Text("关闭") } },
        )
    }
}

/** Release 正文是 Markdown，弹窗里去掉标题井号与加粗星号，保留分条。 */
private fun plainNotes(text: String): String {
    if (text.isBlank()) return ""
    val lines = text.lines().map { raw ->
        var t = raw.trimEnd()
        t = when {
            t.startsWith("###") -> t.removePrefix("###").trim()
            t.startsWith("##") -> t.removePrefix("##").trim()
            t.startsWith("#") -> t.removePrefix("#").trim()
            else -> t
        }
        t.replace("**", "").replace("`", "").trimEnd()
    }
    return lines.dropWhile { it.isBlank() }.joinToString("\n").trim()
}

@Composable
private fun MineRow(title: String, subtitle: String, divider: Boolean = true, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick)
            .padding(horizontal = AppTheme.dimens.pagePadding, vertical = AppTheme.dimens.spacingMd),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = AppTheme.typography.body.fontSize, color = MaterialTheme.colorScheme.onSurface)
            if (subtitle.isNotEmpty()) {
                Text(subtitle, fontSize = AppTheme.typography.caption.fontSize, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Text("›", style = AppTheme.typography.title, color = AppTheme.colors.textDisabled)
    }
    if (divider) AppDivider(color = AppTheme.colors.line, thickness = AppTheme.dimens.hairline)
}
