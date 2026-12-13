package com.tianxiaodudou.qqmusicdownloader.net

import android.content.Context
import android.content.ContentValues
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.widget.Toast
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.snapshots.SnapshotStateList
import com.tianxiaodudou.qqmusicdownloader.player.TrackCatalog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import okhttp3.Request
import org.json.JSONArray
import com.tianxiaodudou.qqmusicdownloader.player.AudioStats
import com.tianxiaodudou.qqmusicdownloader.player.PlayerController
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream

/**
 * 下载管理：队列 + 并发上限 + 暂停/继续/重试/取消 + 断点续传 + 进度与速度 + 失败原因。
 *
 * 线程模型：
 * - 任务列表只在主线程读写（[onMain]），下载本身跑在 Dispatchers.IO；
 * - 进度/速度回调按 400ms 节流后投递回主线程，避免高频重组把界面拖卡；
 * - 临时文件放 cacheDir/download，按 mid 命名，继续时用 Range 续传（腾讯 CDN 支持 206）。
 *
 * 加密档位（mflac/mgg/mmp4）先整首拉取再按 QMC2 解密，和播放链路同一套逻辑；
 * 拿不到加密资源（多为账户无权限）时自动退到普通直链。
 */
object Downloader {

    /** 任务状态；列表页据此决定按钮与文案。 */
    enum class State(val label: String) {
        QUEUED("等待中"),
        RUNNING("下载中"),
        PAUSED("已暂停"),
        DONE("已完成"),
        FAILED("失败"),
    }

    data class Task(
        val mid: String,
        val title: String,
        val artist: String,
        val album: String = "",
        val albumMid: String = "",
        val state: State = State.QUEUED,
        val progress: Float = 0f,
        val doneBytes: Long = 0L,
        val totalBytes: Long = 0L,
        /** 字节/秒，只在下载中有效。 */
        val speed: Long = 0L,
        val path: String = "",
        val error: String = "",
        /** 实际拿到的音质档位（逐级降级后可能低于设置值）。 */
        val quality: String = "",
        val createdAt: Long = 0L,
    ) {
        val id: String get() = mid
    }


    /** 一次成功下载的产物：给历史记录与本地曲库用。 */
    data class Saved(
        val path: String,
        val uri: android.net.Uri,
        val quality: Settings.Quality,
        val size: Long,
        /** true = 本地已有同等或更高品质，本次没有真正下载 */
        val skipped: Boolean = false,
    )

    /** 同时下载数：再多会把带宽切碎，反而更慢。 */
    const val MAX_RUNNING = 2

    private const val PREFS = "download_tasks"
    private const val KEY = "tasks"
    private const val TICK_MS = 400L

    val tasks: SnapshotStateList<Task> = mutableStateListOf()

    private val main = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val jobs = HashMap<String, Job>()
    private val songs = HashMap<String, MusicApi.Song>()

    @Volatile
    private var appContext: Context? = null
    private var restored = false

    // ---------------- 公开操作（都在主线程执行） ----------------

    /** 下载页进入时调用：恢复上次的任务列表。 */
    fun attach(context: Context) {
        appContext = context.applicationContext
        onMain { restoreIfNeeded(context.applicationContext) }
    }

    /** 加入下载队列；同一首已在排队/下载中时忽略，失败或已完成的重新排队。 */
    fun enqueue(context: Context, song: MusicApi.Song) {
        val app = context.applicationContext
        appContext = app
        onMain {
            restoreIfNeeded(app)
            // 本地已有不低于「要下载的档位」（按音质上限算）就直接跳过，不建任务
            val local = LocalLibrary.info(app, song.mid)
            if (local != null && local.quality >= Settings.quality(app).ordinal) {
                toast("本地已有 " + LocalLibrary.qualityLabel(local.quality) + "，无需下载")
                return@onMain
            }
            songs[song.mid] = song
            val i = tasks.indexOfFirst { it.mid == song.mid }
            if (i >= 0) {
                val t = tasks[i]
                if (t.state == State.QUEUED || t.state == State.RUNNING) {
                    toast("已在下载队列：" + song.name)
                    return@onMain
                }
                tasks[i] = t.copy(
                    state = State.QUEUED,
                    progress = 0f,
                    doneBytes = 0L,
                    totalBytes = 0L,
                    speed = 0L,
                    path = "",
                    error = "",
                )
                deleteTemp(song.mid)
                toast("已重新加入下载队列：" + song.name)
            } else {
                tasks.add(
                    0,
                    Task(
                        mid = song.mid,
                        title = song.name,
                        artist = song.singers,
                        album = song.album,
                        albumMid = song.albumMid,
                        state = State.QUEUED,
                        createdAt = System.currentTimeMillis(),
                    ),
                )
                toast("已加入下载队列：" + song.name)
            }
            persist()
            pump()
        }
    }

    /** 批量加入下载队列（歌单「全部下载」）：一次整理、一次落盘，已在队列里的跳过。 */
    fun enqueueAll(context: Context, list: List<MusicApi.Song>) {
        if (list.isEmpty()) return
        val app = context.applicationContext
        appContext = app
        onMain {
            restoreIfNeeded(app)
            val base = System.currentTimeMillis()
            var seq = 0
            var skipped = 0
            for (song in list) {
                val local = LocalLibrary.info(app, song.mid)
                if (local != null && local.quality >= Settings.quality(app).ordinal) {
                    skipped++
                    continue
                }
                songs[song.mid] = song
                val i = tasks.indexOfFirst { it.mid == song.mid }
                if (i >= 0) {
                    val t = tasks[i]
                    if (t.state == State.QUEUED || t.state == State.RUNNING) continue
                    tasks[i] = t.copy(
                        state = State.QUEUED,
                        progress = 0f,
                        doneBytes = 0L,
                        totalBytes = 0L,
                        speed = 0L,
                        path = "",
                        error = "",
                    )
                    deleteTemp(song.mid)
                } else {
                    tasks.add(
                        0,
                        Task(
                            mid = song.mid,
                            title = song.name,
                            artist = song.singers,
                            album = song.album,
                            albumMid = song.albumMid,
                            state = State.QUEUED,
                            // 先加入的先下：pump 按 createdAt 升序排队
                            createdAt = base + seq * 1000L,
                        ),
                    )
                    seq++
                }
            }
            persist()
            pump()
            if (skipped > 0) toast("已跳过 " + skipped + " 首（本地已有同等或更高品质）")
        }
    }

    /** 暂停：保留临时文件，继续时按 Range 续传。 */
    fun pause(mid: String) = onMain {
        jobs.remove(mid)?.cancel()
        update(mid) { it.copy(state = State.PAUSED, speed = 0L) }
        persist()
        pump()
    }

    /** 继续（已暂停）或重试（失败）：重新排队。 */
    fun resume(mid: String) = onMain {
        update(mid) { it.copy(state = State.QUEUED, speed = 0L, error = "") }
        persist()
        pump()
    }

    /** 重试：清掉临时文件从头来，避免接在坏数据后面。 */
    fun retry(mid: String) = onMain {
        jobs.remove(mid)?.cancel()
        deleteTemp(mid)
        update(mid) {
            it.copy(state = State.QUEUED, speed = 0L, progress = 0f, doneBytes = 0L, totalBytes = 0L, error = "")
        }
        persist()
        pump()
    }

    /** 取消并移除任务（已下载的文件不动）。 */
    fun cancel(mid: String) = onMain {
        jobs.remove(mid)?.cancel()
        tasks.removeAll { it.mid == mid }
        songs.remove(mid)
        deleteTemp(mid)
        persist()
        pump()
    }

    /** 全部暂停。 */
    fun pauseAll() = onMain {
        tasks.filter { it.state == State.QUEUED || it.state == State.RUNNING }.forEach { t ->
            jobs.remove(t.mid)?.cancel()
            update(t.mid) { it.copy(state = State.PAUSED, speed = 0L) }
        }
        persist()
    }

    /** 全部开始：暂停/失败/等待的一起排队。 */
    fun resumeAll() = onMain {
        tasks.forEach { t ->
            if (t.state == State.PAUSED || t.state == State.FAILED) {
                update(t.mid) { it.copy(state = State.QUEUED, speed = 0L, error = "") }
            }
        }
        persist()
        pump()
    }

    /** 清空已完成（只清列表，文件已经在目标目录里了）。 */
    fun clearFinished() = onMain {
        tasks.removeAll { it.state == State.DONE }
        persist()
    }

    /** 删除失败的记录。 */
    fun clearFailed() = onMain {
        tasks.filter { it.state == State.FAILED }.forEach { deleteTemp(it.mid) }
        tasks.removeAll { it.state == State.FAILED }
        persist()
    }

    // ---------------- 调度 ----------------

    private fun pump() {
        var running = tasks.count { it.state == State.RUNNING }
        if (running >= MAX_RUNNING) return
        val ctx = appContext ?: return
        // 先来先下：按加入时间排队，切歌时不会插队
        tasks.filter { it.state == State.QUEUED }.sortedBy { it.createdAt }.forEach { t ->
            if (running >= MAX_RUNNING) return@forEach
            running++
            launchTask(ctx, t.mid)
        }
    }

    private fun launchTask(context: Context, mid: String) {
        update(mid) { it.copy(state = State.RUNNING, speed = 0L, error = "") }
        val job = scope.launch {
            try {
                val song = songs[mid] ?: throw IllegalStateException("缺少歌曲信息，请重新下载")
                TrackCatalog.put(song)
                val saved = downloadOne(context, song)
                onMain {
                    update(mid) {
                        it.copy(
                            state = State.DONE,
                            progress = 1f,
                            speed = 0L,
                            path = saved.path,
                            quality = saved.quality.label,
                            error = "",
                        )
                    }
                    persist()
                }
                // 边听边存/手动下载完成：如果正是当前播放的这首，立刻把播放页标签刷成「本地」
                if (PlayerController.current?.mid == mid) {
                    AudioStats.localPlayback = true
                }
                if (!saved.skipped) {
                    History.add(context, song, saved.path, saved.quality.label, saved.size, saved.uri.toString())
                    // 完成提示：前台 Toast + 后台通知（App 不在前台时也能看到）
                    toast("下载完成：" + song.name)
                    DownloadNotify.done(context, song.name, saved.quality.label + " · " + saved.path)
                }
            } catch (e: CancellationException) {
                // 暂停/取消：状态由调用方设置，这里不要覆盖
            } catch (e: Exception) {
                val msg = e.message?.takeIf { it.isNotBlank() } ?: "未知错误"
                onMain {
                    update(mid) { it.copy(state = State.FAILED, speed = 0L, error = msg) }
                    persist()
                }
                toast("下载失败：" + msg)
                DownloadNotify.failed(context, songs[mid]?.name ?: mid, msg)
            } finally {
                if (jobs[mid] == currentCoroutineContext()[Job]) jobs.remove(mid)
                onMain { pump() }
            }
        }
        jobs[mid] = job
    }

    // ---------------- 下载本体 ----------------

    /**
     * 下载一首歌：从最高音质（杜比 → 母带 → Hi-Res → 无损 → 高品质 → 标准）逐级往下试，
     * 哪一档真正拿到资源就存哪一档；文件名固定 `歌名-歌手-mid.后缀`。
     */
    private suspend fun downloadOne(context: Context, song: MusicApi.Song): Saved {
        val mid = song.mid
        var lastError = "没有可用音质"
        for (quality in com.tianxiaodudou.qqmusicdownloader.player.SongSize.downloadOrder(song)) {
            // 本地已有不低于这一档的文件：不用再下（比如设置母带，但账号只给到无损）
            val local = LocalLibrary.info(context, mid)
            if (local != null && local.quality >= quality.ordinal) {
                onMain {
                    update(mid) {
                        it.copy(
                            state = State.DONE,
                            progress = 1f,
                            speed = 0L,
                            path = local.name,
                            quality = LocalLibrary.qualityLabel(local.quality),
                        )
                    }
                }
                toast("本地已有 " + LocalLibrary.qualityLabel(local.quality) + "，跳过下载")
                return Saved(
                    path = local.name,
                    uri = android.net.Uri.parse(local.uri),
                    quality = Settings.Quality.entries[local.quality],
                    size = local.size,
                    skipped = true,
                )
            }
            onMain { update(mid) { it.copy(quality = quality.label) } }
            val got = runCatching { downloadQuality(context, song, quality) }
            if (got.isFailure) {
                lastError = got.exceptionOrNull()?.message ?: "未知错误"
                Diag.log("dl", "quality " + quality.label + " failed mid=" + mid + " " + lastError)
                // 这一档留下的半截文件不能给下一档续传，清掉重来
                deleteTemp(mid)
                continue
            }
            val (src, ext) = got.getOrThrow()
            val mime = when (ext) {
                "mp3" -> "audio/mpeg"
                "flac" -> "audio/flac"
                "ogg" -> "audio/ogg"
                "mp4" -> "audio/mp4"
                else -> "audio/" + ext
            }
            onMain { update(mid) { it.copy(progress = 1f, doneBytes = src.length(), speed = 0L) } }
            runCatching { Tagger.tag(context, src, song, Tagger.toLrc(mid), quality.label) }
            // 文件名固定「歌名_歌手_mid.后缀」，扫描目录时按这个格式还原曲目信息
            val name = safeName(song.name) + "_" + safeName(song.singers) + "_" + mid + "." + ext
            val oldLocal = LocalLibrary.info(context, mid)
            val written = export(context, name, mime, src)
            val size = src.length()
            // 登记到本地库：下次放这首歌优先用这个文件
            LocalLibrary.add(context, mid, quality, written.uri, name, size)
            // 旧的是更低品质：把旧文件删掉，避免同一首歌留两份
            if (oldLocal != null && oldLocal.quality < quality.ordinal && oldLocal.uri != written.uri.toString()) {
                runCatching { DirStore.delete(context, android.net.Uri.parse(oldLocal.uri)) }
                History.removeByPath(context, oldLocal.name)
            }
            runCatching { src.delete() }
            return Saved(written.displayPath, written.uri, quality, size)
        }
        throw IllegalStateException("所有音质都拿不到资源（最后一档：" + lastError + "）")
    }

    /**
     * 单一音质档位：**先走明文直链**（和播放同一条通道，母带/Hi-Res 的整曲 FLAC/OGG 直链就在这），
     * 拿不到再走加密音源（mflac/mgg/mmp4）+ QMC2 解密。
     * 之前只走加密通道，服务端对加密请求可能悄悄给低一档的文件，结果「能听 100MB 母带、下载只有 20MB」。
     */
    private suspend fun downloadQuality(context: Context, song: MusicApi.Song, quality: Settings.Quality): Pair<File, String> {
        val mid = song.mid
        runCatching {
            val url = MusicApi.streamUrlOf(song, quality.code)
                ?: throw IllegalStateException("没有 " + quality.label + " 明文直链")
            val ext = plainExt(quality)
            val out = tempFile(context, mid, ext)
            // 边听边存：播放器已经完整缓存过这一档，直接导出，避免二次拉流
            if (com.tianxiaodudou.qqmusicdownloader.player.MediaCache.copyCached(context, url, out)) {
                Diag.log("dl", "从播放缓存导出 " + quality.label + " mid=" + mid)
                return out to ext
            }
            fetch(mid, url, out)
            return out to ext
        }.onFailure { Diag.log("dl", "plain " + quality.label + " failed mid=" + mid + " " + it.message) }

        if (quality.encryptedCode.isNotEmpty()) {
            val pair = MusicApi.losslessOf(song, quality.encryptedCode, quality.encryptedExt)
                ?: throw IllegalStateException("没有 " + quality.label + " 资源（可能需要会员）")
            val ext = quality.outputExt.ifEmpty { "flac" }
            return downloadEncrypted(context, mid, pair, ext) to ext
        }
        throw IllegalStateException("拿不到 " + quality.label + " 下载地址")
    }

    /** 明文直链的后缀：由档位代码推导。 */
    private fun plainExt(q: Settings.Quality): String = when {
        q.code.startsWith("M") -> "mp3"
        q.code.startsWith("F") || q.code.startsWith("AI") || q.code.startsWith("Q0") -> "flac"
        q.code.startsWith("O8") || q.code.startsWith("O6") -> "ogg"
        q.code.startsWith("D0") || q.code.startsWith("DT") -> "mp4"
        else -> "mp3"
    }

    /** 加密音源：拉原始文件 → QMC2 解密 → 写回可播放文件。 */
    private suspend fun downloadEncrypted(context: Context, mid: String, pair: Pair<String, String>, ext: String): File {
        val raw = tempFile(context, mid, "src")
        fetch(mid, pair.first, raw)
        val out = tempFile(context, mid, ext)
        try {
            val buf = raw.readBytes()
            if (buf.size < 1024) throw IllegalStateException("音源文件过小，可能被 CDN 拒绝")
            val key = Qmc2.deriveKey(pair.second)
            if (key != null) {
                val head = String(buf, 0, 4, Charsets.ISO_8859_1)
                if (head != "fLaC" && head != "OggS" && head != "ftyp") Qmc2.decrypt(buf, key, 0)
            }
            out.writeBytes(buf)
        } finally {
            runCatching { raw.delete() }
        }
        return out
    }

    /**
     * 拉一个 URL 到 dest，支持断点续传；每 400ms 回报一次进度。
     * 取消（暂停/删除）由协程取消驱动，这里用 ensureActive 立刻刹车，不留半截连接。
     */
    private suspend fun fetch(mid: String, url: String, dest: File) {
        val resumeFrom = if (dest.exists()) dest.length() else 0L
        val builder = Request.Builder().url(url).header("User-Agent", QqClient.userAgent())
        if (resumeFrom > 0) builder.header("Range", "bytes=" + resumeFrom + "-")
        QqClient.http.newCall(builder.build()).execute().use { resp ->
            // 续传时服务器回 416：本地已经是完整文件，直接当完成（重试按钮会先清临时文件）
            if (resp.code == 416 && resumeFrom > 0) return
            if (!resp.isSuccessful) throw IllegalStateException("服务器返回 " + resp.code)
            val body = resp.body
            val append = resumeFrom > 0 && resp.code == 206
            if (resumeFrom > 0 && !append) runCatching { dest.delete() }
            val start = if (append) resumeFrom else 0L
            val length = body.contentLength()
            val total = if (length > 0) start + length else -1L
            FileOutputStream(dest, append).use { out ->
                body.byteStream().use { input ->
                    val buf = ByteArray(64 * 1024)
                    var done = start
                    var markBytes = done
                    var markAt = System.currentTimeMillis()
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val n = input.read(buf)
                        if (n <= 0) break
                        out.write(buf, 0, n)
                        done += n
                        val now = System.currentTimeMillis()
                        if (now - markAt >= TICK_MS) {
                            emit(mid, done, total, (done - markBytes) * 1000L / (now - markAt))
                            markBytes = done
                            markAt = now
                        }
                    }
                    emit(mid, done, if (total > 0) total else done, 0L)
                }
            }
        }
    }

    private fun tempFile(context: Context, mid: String, ext: String): File {
        val dir = File(context.cacheDir, "download").apply { mkdirs() }
        return File(dir, mid + "." + ext)
    }

    private fun deleteTemp(mid: String) {
        val ctx = appContext ?: return
        File(ctx.cacheDir, "download").listFiles()?.forEach { f ->
            if (f.name.startsWith(mid + ".")) runCatching { f.delete() }
        }
    }

    /** 导出到用户选的目录（SAF）；没选过目录就明确提示，不写进私有目录假装成功。 */
    private fun export(context: Context, name: String, mime: String, src: File): DirStore.Written {
        val tree = DirStore.get(context)
        if (tree != null) return DirStore.write(context, tree, name, mime, src)
        throw IllegalStateException("还没选下载目录：请到「我的 → 下载目录」选一个文件夹")
    }

    @Suppress("unused")
    private fun exportLegacy(context: Context, name: String, mime: String, src: File): String {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Audio.Media.DISPLAY_NAME, name)
                put(MediaStore.Audio.Media.MIME_TYPE, mime)
                put(MediaStore.Audio.Media.RELATIVE_PATH, Environment.DIRECTORY_MUSIC + "/QQ音乐下载器")
                put(MediaStore.Audio.Media.IS_MUSIC, 1)
                put(MediaStore.Audio.Media.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values)
                ?: throw IllegalStateException("系统拒绝写入音乐目录")
            resolver.openOutputStream(uri)?.use { out -> src.inputStream().copyTo(out) }
                ?: throw IllegalStateException("写入失败")
            values.clear()
            values.put(MediaStore.Audio.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            return "音乐/QQ音乐下载器/" + name
        }
        val dir = File(context.getExternalFilesDir(Environment.DIRECTORY_MUSIC), "QQ音乐下载器")
        if (!dir.exists()) dir.mkdirs()
        val dst = File(dir, name)
        src.copyTo(dst, overwrite = true)
        return dst.absolutePath
    }

    private fun safeName(raw: String): String =
        raw.replace(Regex("""[\\/:*?"<>|]"""), "_").trim().ifEmpty { "未知" }

    // ---------------- 列表状态（主线程） ----------------

    private fun update(mid: String, f: (Task) -> Task) {
        val i = tasks.indexOfFirst { it.mid == mid }
        if (i >= 0) tasks[i] = f(tasks[i])
    }

    private fun emit(mid: String, done: Long, total: Long, speed: Long) {
        main.post {
            update(mid) {
                it.copy(
                    doneBytes = done,
                    totalBytes = if (total > 0) total else it.totalBytes,
                    progress = if (total > 0) (done.toFloat() / total).coerceIn(0f, 1f) else 0f,
                    speed = speed,
                )
            }
        }
    }

    private fun onMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) block() else main.post { block() }
    }

    private fun toast(text: String) {
        val ctx = appContext ?: return
        main.post { runCatching { Toast.makeText(ctx, text, Toast.LENGTH_LONG).show() } }
    }

    // ---------------- 持久化（重启后列表还在） ----------------

    private fun persist() {
        val ctx = appContext ?: return
        val arr = JSONArray()
        tasks.forEach { t ->
            val s = songs[t.mid]
            arr.put(
                JSONObject()
                    .put("mid", t.mid)
                    .put("title", t.title)
                    .put("artist", t.artist)
                    .put("album", t.album)
                    .put("albumMid", t.albumMid)
                    .put("mediaMid", s?.mediaMid.orEmpty())
                    .put("id", s?.id ?: 0)
                    .put("state", t.state.name)
                    .put("path", t.path)
                    .put("error", t.error)
                    .put("createdAt", t.createdAt)
                    .put("total", t.totalBytes)
                    .put("done", t.doneBytes),
            )
        }
        runCatching {
            ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, arr.toString()).apply()
        }
    }

    private fun restoreIfNeeded(context: Context) {
        if (restored) return
        restored = true
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null) ?: return
        runCatching {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val mid = o.optString("mid")
                if (mid.isEmpty()) continue
                if (tasks.any { it.mid == mid }) continue
                val saved = runCatching { State.valueOf(o.optString("state")) }.getOrDefault(State.PAUSED)
                // 上次没下完的：进程已经没了，改判为暂停，让用户点「继续」续传
                val state = when (saved) {
                    State.DONE, State.FAILED -> saved
                    else -> State.PAUSED
                }
                songs[mid] = MusicApi.Song(
                    id = o.optInt("id"),
                    mid = mid,
                    name = o.optString("title"),
                    singers = o.optString("artist"),
                    album = o.optString("album"),
                    albumMid = o.optString("albumMid"),
                    interval = 0,
                    mediaMid = o.optString("mediaMid"),
                )
                tasks.add(
                    Task(
                        mid = mid,
                        title = o.optString("title"),
                        artist = o.optString("artist"),
                        album = o.optString("album"),
                        albumMid = o.optString("albumMid"),
                        state = state,
                        progress = if (state == State.DONE) 1f else o.optDouble("progress", 0.0).toFloat(),
                        doneBytes = o.optLong("done"),
                        totalBytes = o.optLong("total"),
                        path = o.optString("path"),
                        error = o.optString("error"),
                        createdAt = o.optLong("createdAt"),
                    ),
                )
            }
        }
    }
}
