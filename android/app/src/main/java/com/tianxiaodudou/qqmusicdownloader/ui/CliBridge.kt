package com.tianxiaodudou.qqmusicdownloader.ui

import android.app.Activity
import android.content.Context
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityNodeInfo
import com.tianxiaodudou.qqmusicdownloader.net.Downloader
import com.tianxiaodudou.qqmusicdownloader.net.PlaylistApi
import com.tianxiaodudou.qqmusicdownloader.player.AudioStats
import com.tianxiaodudou.qqmusicdownloader.player.PlayerController
import com.tianxiaodudou.qqmusicdownloader.player.TrackCatalog
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.lang.ref.WeakReference

/**
 * 命令行控制桥（纯 adb，不需要截图 / 图形界面）。
 *
 * 协议：
 * - 命令文件：`/sdcard/Android/data/<包名>/files/cli/in.json`（写一行 JSON）
 * - 结果文件：同目录 `out.json`（App 执行后覆盖写回，带 cmd/time/ok）
 *
 * 支持的命令：
 * ```
 * {"cmd":"state"}                                  当前页 / 正在播放（本地还是在线）/ 队列 / 下载任务
 * {"cmd":"log","lines":80}                         最近 diag 日志
 * {"cmd":"dump"}                                   界面可点击元素（文本 + 屏幕坐标，用于 input tap）
 * {"cmd":"nav","to":"mine"}                        切底部 tab：home/search/library/mine
 * {"cmd":"openPlaylist","id":"<id>","name":"..."}  打开歌单页
 * {"cmd":"downloadPlaylist","id":"<id>","limit":2} 下载歌单前 N 首（后台，异步返回）
 * {"cmd":"play","at":0} / {"cmd":"toggle"}         播放队列 / 暂停恢复
 * ```
 */
object CliBridge {

    private const val DIR = "cli"
    private val main = Handler(Looper.getMainLooper())
    private var activity: WeakReference<Activity>? = null
    @Volatile
    private var started = false

    fun start(act: Activity) {
        activity = WeakReference(act)
        if (started) return
        started = true
        val app = act.applicationContext
        Thread {
            while (true) {
                runCatching { poll(app) }
                Thread.sleep(250)
            }
        }.apply {
            isDaemon = true
            this.name = "cli-bridge"
            start()
        }
    }

    private fun dir(ctx: Context): File =
        File(ctx.getExternalFilesDir(null) ?: ctx.filesDir, DIR).apply { mkdirs() }

    private fun writeResult(ctx: Context, obj: JSONObject) {
        runCatching { File(dir(ctx), "out.json").writeText(obj.toString()) }
    }

    private fun poll(ctx: Context) {
        val inFile = File(dir(ctx), "in.json")
        if (!inFile.exists()) return
        val raw = runCatching { inFile.readText() }.getOrDefault("")
        inFile.delete()
        if (raw.isBlank()) return
        val cmd = runCatching { JSONObject(raw) }.getOrNull() ?: return
        val name = cmd.optString("cmd")
        if (name == "downloadPlaylist" || name == "redownloadPlaylist") {
            // 网络请求放后台线程，避免卡住 UI
            Thread {
                val res = runCatching { execDownload(ctx, cmd) }.getOrElse {
                    JSONObject().put("ok", false).put("error", it.message ?: "error")
                }
                res.put("cmd", name).put("time", System.currentTimeMillis())
                writeResult(ctx, res)
            }.apply { isDaemon = true; this.name = "cli-download"; start() }
            writeResult(ctx, JSONObject().put("ok", true).put("async", true).put("cmd", name))
            return
        }
        main.post {
            val res = runCatching { exec(ctx, cmd) }.getOrElse {
                JSONObject().put("ok", false).put("error", it.message ?: "error")
            }
            res.put("cmd", name).put("time", System.currentTimeMillis())
            writeResult(ctx, res)
        }
    }

    private fun exec(ctx: Context, cmd: JSONObject): JSONObject = when (cmd.optString("cmd")) {
        "state" -> JSONObject().put("ok", true).put("data", stateJson())
        "log" -> JSONObject().put("ok", true).put("data", tailLog(ctx, cmd.optInt("lines", 80)))
        "dump" -> JSONObject().put("ok", true).put("data", dump())
        "nav" -> {
            val to = cmd.optString("to")
            CliBus.nav(to)
            JSONObject().put("ok", true).put("data", to)
        }
        "openPlaylist" -> {
            val id = cmd.optString("id")
            if (id.isEmpty()) {
                JSONObject().put("ok", false).put("error", "missing id")
            } else {
                Nav.push(Route.Playlist(id, cmd.optString("name")))
                JSONObject().put("ok", true)
            }
        }
        "vip" -> {
            val p = com.tianxiaodudou.qqmusicdownloader.net.UserApi.current()
            val acc = JSONObject()
                .put("isVip", com.tianxiaodudou.qqmusicdownloader.net.UserApi.Account.isVip)
                .put("isSuper", com.tianxiaodudou.qqmusicdownloader.net.UserApi.Account.isSuper)
            val prof = p?.let {
                JSONObject()
                    .put("vipLabel", it.vipLabel)
                    .put("vipLevel", it.vipLevel)
                    .put("musicLevel", it.musicLevel)
                    .put("normalEnd", it.normalVipEnd)
                    .put("svipEnd", it.svipEnd)
                    .put("superEnd", it.superVipEnd)
            } ?: JSONObject.NULL
            JSONObject().put("ok", true).put("data", JSONObject().put("account", acc).put("profile", prof))
        }
        "openDownloads" -> {
            CliBus.openDownloads()
            JSONObject().put("ok", true)
        }
        "play" -> {
            PlayerController.playAt(cmd.optInt("at", 0))
            JSONObject().put("ok", true)
        }
        "toggle" -> {
            PlayerController.toggle()
            JSONObject().put("ok", true)
        }
        "pause" -> {
            PlayerController.pause()
            JSONObject().put("ok", true)
        }
        else -> JSONObject().put("ok", false).put("error", "unknown cmd")
    }

    private fun execDownload(ctx: Context, cmd: JSONObject): JSONObject {
        val id = cmd.optString("id")
        if (id.isEmpty()) return JSONObject().put("ok", false).put("error", "missing id")
        val limit = cmd.optInt("limit", 2).coerceIn(1, 200)
        val clear = cmd.optBoolean("clear", false)
        val songs = PlaylistApi.songs(PlaylistApi.Item(id, "0", "", 0), page = 1, num = limit).take(limit)
        var deleted = 0
        if (clear) {
            // 先把这些歌的旧文件删掉（含旧命名），再重新排队下载
            deleted = com.tianxiaodudou.qqmusicdownloader.net.LocalImporter.deleteByMids(
                ctx,
                songs.mapTo(HashSet()) { it.mid },
            )
        }
        TrackCatalog.putAll(songs)
        Downloader.attach(ctx)
        Downloader.enqueueAll(ctx, songs)
        // 让手机画面切到「下载管理」，用户能直接看到进度
        main.post { CliBus.openDownloads() }
        return JSONObject().put("ok", true).put(
            "data",
            JSONObject()
                .put("count", songs.size)
                .put("deleted", deleted)
                .put("mids", JSONArray(songs.map { it.mid })),
        )
    }

    private fun stateJson(): JSONObject {
        val downloads = JSONArray()
        Downloader.tasks.toList().forEach { t ->
            downloads.put(
                JSONObject()
                    .put("mid", t.mid)
                    .put("title", t.title)
                    .put("state", t.state.name)
                    .put("quality", t.quality)
                    .put("progress", t.progress.toDouble())
                    .put("path", t.path)
                    .put("error", t.error),
            )
        }
        val p = PlayerController.current
        val playing = JSONObject()
        if (p != null) {
            playing.put("mid", p.mid)
                .put("name", p.name)
                .put("playing", PlayerController.playing)
                .put("local", AudioStats.localPlayback)
                .put("posMs", PlayerController.positionNow())
        }
        return JSONObject()
            .put("tab", CliBus.currentTab)
            .put("playing", playing)
            .put("queue", PlayerController.queue.size)
            .put("downloads", downloads)
    }

    private fun tailLog(ctx: Context, lines: Int): String {
        val f = File(ctx.getExternalFilesDir(null) ?: ctx.filesDir, "diag.log")
        if (!f.exists()) return ""
        return runCatching {
            val all = f.readLines()
            all.takeLast(lines.coerceIn(1, 500)).joinToString("\n")
        }.getOrDefault("")
    }

    /** 界面上可点击元素的文本 + 屏幕坐标（配合 `adb shell input tap x y`）。 */
    private fun dump(): JSONArray {
        val out = JSONArray()
        val act = activity?.get() ?: return out
        val root = runCatching { act.window.decorView.createAccessibilityNodeInfo() }.getOrNull() ?: return out
        fun walk(n: AccessibilityNodeInfo?, depth: Int) {
            if (n == null || depth > 40) return
            val text = n.text?.toString().orEmpty()
            val desc = n.contentDescription?.toString().orEmpty()
            if (n.isClickable) {
                val r = Rect()
                runCatching { n.getBoundsInScreen(r) }
                out.put(
                    JSONObject()
                        .put("text", text.take(40))
                        .put("desc", desc.take(40))
                        .put("x", r.centerX())
                        .put("y", r.centerY()),
                )
            }
            for (i in 0 until n.childCount) walk(n.getChild(i), depth + 1)
        }
        walk(root, 0)
        return out
    }
}
