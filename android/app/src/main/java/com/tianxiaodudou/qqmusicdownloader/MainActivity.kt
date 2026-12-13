package com.tianxiaodudou.qqmusicdownloader

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import com.tianxiaodudou.qqmusicdownloader.net.QqClient
import com.tianxiaodudou.qqmusicdownloader.net.Session
import com.tianxiaodudou.qqmusicdownloader.ui.AppRoot
import com.tianxiaodudou.qqmusicdownloader.ui.theme.QQMusicTheme

class MainActivity : ComponentActivity() {

    // 媒体通知（媒体会话的前台服务通知）需要通知权限，Android 13+ 必须运行时申请
    private val notificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        QqClient.init(applicationContext)
        com.tianxiaodudou.qqmusicdownloader.net.Diag.init(this)
        QqClient.session = Session.load(this)
        com.tianxiaodudou.qqmusicdownloader.ui.theme.ThemeStore.init(this)
        askNotificationPermission()
        enableEdgeToEdge()
        handleCliIntent(intent)
        com.tianxiaodudou.qqmusicdownloader.ui.CliBridge.start(this)
        setContent {
            QQMusicTheme {
                Box(Modifier.fillMaxSize().semantics { testTagsAsResourceId = true }) {
                    AppRoot()
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleCliIntent(intent)
    }

    /**
     * 命令行下载入口（纯 adb 驱动，不依赖 UI）：
     *   adb shell am start -n <pkg>/.MainActivity --es download_playlist <歌单id> [--ei download_limit 2]
     * 用于自动化验证「下载最终拿到什么音质」。
     */
    private fun handleCliIntent(intent: Intent?) {
        val playlistId = intent?.getStringExtra("download_playlist")?.trim().orEmpty()
        if (playlistId.isEmpty()) return
        val limit = (intent?.getIntExtra("download_limit", 100) ?: 100).coerceIn(1, 500)
        val app = applicationContext
        Thread {
            runCatching {
                val item = com.tianxiaodudou.qqmusicdownloader.net.PlaylistApi.Item(playlistId, "0", "", 0)
                val songs = com.tianxiaodudou.qqmusicdownloader.net.PlaylistApi.songs(item, page = 1, num = limit)
                val take = songs.take(limit)
                com.tianxiaodudou.qqmusicdownloader.player.TrackCatalog.putAll(take)
                com.tianxiaodudou.qqmusicdownloader.net.Downloader.attach(app)
                com.tianxiaodudou.qqmusicdownloader.net.Downloader.enqueueAll(app, take)
                com.tianxiaodudou.qqmusicdownloader.net.Diag.log(
                    "cli",
                    "download_playlist id=" + playlistId + " songs=" + take.size,
                )
            }.onFailure {
                com.tianxiaodudou.qqmusicdownloader.net.Diag.log("cli", "download_playlist failed: " + it.message)
            }
        }.start()
    }

    private fun askNotificationPermission() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        val granted = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.POST_NOTIFICATIONS,
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted) notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
}
