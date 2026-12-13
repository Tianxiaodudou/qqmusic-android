package com.tianxiaodudou.qqmusicdownloader.net

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import org.json.JSONObject
import java.io.File

/**
 * 本地设置：音质、播放速度、歌词全局样式、单曲歌词偏移、均衡器预设、缓存清理。
 * 全部落在 SharedPreferences，进程重启后仍然生效。
 */
object Settings {

    enum class Quality(
        val label: String,
        val detail: String,
        /** 普通直链的码率代码；空表示只能走加密链接。 */
        val code: String,
        /** EVkey 加密链接的代码（mflac/mgg/mmp4）。 */
        val encryptedCode: String = "",
        val encryptedExt: String = "",
        val outputExt: String = "",
    ) {
        STANDARD("标准", "128kbps · MP3", "M500"),
        HIGH("高品质", "320kbps · MP3", "M800"),
        LOSSLESS("SQ 无损", "FLAC · 需会员", "F000", "F0M0", ".mflac", "flac"),
        HIRES("Hi-Res", "OGG 640 · 需会员", "O801", "O8M1", ".mgg", "ogg"),
        MASTER("臻品母带", "FLAC · 需超级会员", "AI00", "AIM0", ".mflac", "flac"),
        DOLBY("杜比全景声", "MP4 · 需超级会员", "D004", "D0M4", ".mmp4", "mp4"),
        ;

        companion object {
            /**
             * 实际音质从高到低：无损 FLAC(1411kbps) 高于 Hi-Res 的 OGG(640kbps)，
             * 所以「无损」必须排在 Hi-Res 前面，否则会员会被降级去下 OGG。
             */
            val BY_QUALITY: List<Quality> = listOf(DOLBY, MASTER, LOSSLESS, HIRES, HIGH, STANDARD)
        }
    }

    /** 歌词样式（偏好类，全局生效；与「歌词同步」的单曲时间偏移是两回事）。 */
    data class LyricStyle(
        val scale: Float = 1f,
        val center: Boolean = true,
        val showTrans: Boolean = true,
        val showRoma: Boolean = false,
    )

    private const val PREFS = "settings"
    private const val K_QUALITY = "quality"
    private const val K_SPEED = "speed"
    private const val K_OFFSETS = "lyric_offsets"
    private const val K_SCALE = "style_scale"
    private const val K_CENTER = "style_center"
    private const val K_TRANS = "style_trans"
    private const val K_ROMA = "style_roma"
    private const val K_AUTO_DOWNGRADE = "auto_downgrade"
    private const val K_LISTEN_SAVE = "listen_and_save"
    private const val K_DESKTOP_LYRICS = "desktop_lyrics"
    private const val K_BT_LYRICS = "bt_lyrics"
    private const val K_THEME = "theme_mode"
    private const val K_OFFLOAD = "audio_offload"
    private const val K_PCM_TIER = "pcm_buffer_tier"
    private const val K_LOAD_TIER = "load_buffer_tier"
    private const val K_GLITCH_LOG = "glitch_log"
    private const val K_OFFLOAD_MP3 = "offload_prefer_mp3"

    /** 首页/搜索的每页条数：固定 15，向下滚动继续加载。 */
    const val PAGE_SIZE = 15

    /** 首页模块：key、标题。显隐可配置，条数固定。 */
    data class HomeModule(val key: String, val title: String)

    val HOME_MODULES = listOf(
        HomeModule("feed", "为你推荐"),
        HomeModule("songlists", "推荐歌单"),
        HomeModule("newsongs", "新歌速递"),
        HomeModule("radar", "每日推荐"),
        HomeModule("albums", "新碟上架"),
        HomeModule("singers", "热门歌手"),
        HomeModule("hot", "热搜榜"),
        HomeModule("charts", "排行榜"),
        HomeModule("guess", "猜你喜欢"),
    )

    /** 硬件音频卸载开关（默认开）：开=压缩帧直送 DSP，省 CPU；关=走应用解码的普通路径。 */
    fun audioOffload(context: Context): Boolean = prefs(context).getBoolean(K_OFFLOAD, true)

    fun setAudioOffload(context: Context, on: Boolean) {
        prefs(context).edit().putBoolean(K_OFFLOAD, on).apply()
    }

    /** AudioTrack（PCM）缓冲档位，默认 12 倍。 */
    fun pcmBufferTier(context: Context): Int = prefs(context).getInt(K_PCM_TIER, 5).coerceIn(0, 10)

    fun setPcmBufferTier(context: Context, tier: Int) {
        prefs(context).edit().putInt(K_PCM_TIER, tier.coerceIn(0, 10)).apply()
    }

    /** LoadControl 缓冲档位，默认 60s/240s。 */
    fun loadBufferTier(context: Context): Int = prefs(context).getInt(K_LOAD_TIER, 4).coerceIn(0, 10)

    fun setLoadBufferTier(context: Context, tier: Int) {
        prefs(context).edit().putInt(K_LOAD_TIER, tier.coerceIn(0, 10)).apply()
    }

    /**
     * 卸载优先：设备 HAL 只支持 MP3 卸载时，播放统一用 320k MP3（M800），
     * 让 CPU 不参与解码与混音。下载仍按用户选的音质走，不受影响。
     */
    fun offloadPreferMp3(context: Context): Boolean = prefs(context).getBoolean(K_OFFLOAD_MP3, false)

    fun setOffloadPreferMp3(context: Context, on: Boolean) {
        prefs(context).edit().putBoolean(K_OFFLOAD_MP3, on).apply()
    }


    /** 卡顿日志探测（默认关）。开启后会记录音频 underrun 等事件，便于事后分析。 */
    fun glitchLog(context: Context): Boolean = prefs(context).getBoolean(K_GLITCH_LOG, false)

    fun setGlitchLog(context: Context, on: Boolean) {
        prefs(context).edit().putBoolean(K_GLITCH_LOG, on).apply()
    }

    /** 主题模式：跟随系统 / 日间 / 夜间（默认跟随系统）。 */
    fun themeMode(context: Context): com.tianxiaodudou.qqmusicdownloader.ui.theme.ThemeMode =
        when (prefs(context).getString(K_THEME, "system")) {
            "light" -> com.tianxiaodudou.qqmusicdownloader.ui.theme.ThemeMode.LIGHT
            "dark" -> com.tianxiaodudou.qqmusicdownloader.ui.theme.ThemeMode.DARK
            else -> com.tianxiaodudou.qqmusicdownloader.ui.theme.ThemeMode.SYSTEM
        }

    fun setThemeMode(context: Context, mode: com.tianxiaodudou.qqmusicdownloader.ui.theme.ThemeMode) {
        val v = when (mode) {
            com.tianxiaodudou.qqmusicdownloader.ui.theme.ThemeMode.LIGHT -> "light"
            com.tianxiaodudou.qqmusicdownloader.ui.theme.ThemeMode.DARK -> "dark"
            else -> "system"
        }
        prefs(context).edit().putString(K_THEME, v).apply()
    }

    // ---------------- 分页背景（每个页面可单独设置） ----------------

    /** 背景变化后自增，页面据此重组。 */
    var bgVersion by androidx.compose.runtime.mutableIntStateOf(0)
        private set

    private fun bgKey(page: String, field: String) = "bg_" + field + "_" + page

    /** 页面没单独设置时继承 global；global 兜底 theme。 */
    private fun inherited(context: Context, page: String, field: String, global: String): String {
        val v = prefs(context).getString(bgKey(page, field), "inherit") ?: "inherit"
        if (v == "inherit") {
            if (page == "global") return global
            val g = prefs(context).getString(bgKey("global", field), global) ?: global
            return if (g == "inherit") global else g
        }
        return v
    }

    /** theme = 跟随主题；preset = 内置渐变；image = 本地图片；inherit = 跟随全局 */
    fun bgMode(context: Context, page: String): String = inherited(context, page, "mode", "theme")

    fun setBgMode(context: Context, page: String, v: String) {
        prefs(context).edit().putString(bgKey(page, "mode"), v).apply()
        bgVersion++
    }

    fun bgPreset(context: Context, page: String): String = inherited(context, page, "preset", "aurora")

    fun setBgPreset(context: Context, page: String, v: String) {
        prefs(context).edit().putString(bgKey(page, "preset"), v).apply()
        bgVersion++
    }

    fun setBgUri(context: Context, page: String, v: String) {
        prefs(context).edit().putString(bgKey(page, "uri"), v).apply()
        bgVersion++
    }

    fun setBgAlpha(context: Context, page: String, v: Int) {
        prefs(context).edit().putInt(bgKey(page, "alpha"), v.coerceIn(0, 100)).apply()
        bgVersion++
    }

    fun setBgBlur(context: Context, page: String, v: Int) {
        prefs(context).edit().putInt(bgKey(page, "blur"), v.coerceIn(0, 25)).apply()
        bgVersion++
    }

    fun bgUri(context: Context, page: String): String {
        val p = prefs(context)
        val k = bgKey(page, "uri")
        if (p.contains(k)) return p.getString(k, "") ?: ""
        if (page == "global") return ""
        val g = p.getString(bgKey("global", "uri"), "") ?: ""
        return g
    }

    /** 0~100 */
    fun bgAlpha(context: Context, page: String): Int {
        val p = prefs(context)
        val k = bgKey(page, "alpha")
        if (p.contains(k)) return p.getInt(k, 100).coerceIn(0, 100)
        if (page == "global") return 100
        val gk = bgKey("global", "alpha")
        return if (p.contains(gk)) p.getInt(gk, 100).coerceIn(0, 100) else 100
    }

    /** 0~25（dp） */
    fun bgBlur(context: Context, page: String): Int {
        val p = prefs(context)
        val k = bgKey(page, "blur")
        if (p.contains(k)) return p.getInt(k, 0).coerceIn(0, 25)
        if (page == "global") return 0
        val gk = bgKey("global", "blur")
        return if (p.contains(gk)) p.getInt(gk, 0).coerceIn(0, 25) else 0
    }


    /** 蓝牙歌词：把当前歌词行写进 MediaMetadata 的 Title（非标准协议，默认关闭）。 */
    fun btLyrics(context: Context): Boolean = prefs(context).getBoolean(K_BT_LYRICS, false)

    fun setBtLyrics(context: Context, on: Boolean) {
        prefs(context).edit().putBoolean(K_BT_LYRICS, on).apply()
    }

    /** 桌面歌词悬浮窗开关（默认关闭）。 */
    fun desktopLyrics(context: Context): Boolean =
        prefs(context).getBoolean(K_DESKTOP_LYRICS, false)

    fun setDesktopLyrics(context: Context, on: Boolean) {
        prefs(context).edit().putBoolean(K_DESKTOP_LYRICS, on).apply()
    }

    // ---------------- 桌面歌词样式 ----------------

    var lyricsVersion by androidx.compose.runtime.mutableIntStateOf(0)
        private set

    private fun bumpLyrics() {
        lyricsVersion++
    }

    /** 字号 12~32（默认 18） */
    fun lyricsSize(context: Context): Int = prefs(context).getInt("lyrics_size", 18)
    fun setLyricsSize(context: Context, v: Int) {
        prefs(context).edit().putInt("lyrics_size", v.coerceIn(12, 32)).apply()
        bumpLyrics()
    }

    /** 行数 1 或 2（默认 2：当前 + 下一行） */
    fun lyricsLines(context: Context): Int = prefs(context).getInt("lyrics_lines", 2)
    fun setLyricsLines(context: Context, v: Int) {
        prefs(context).edit().putInt("lyrics_lines", if (v <= 1) 1 else 2).apply()
        bumpLyrics()
    }

    /** 对齐：left / center / right（默认 center） */
    fun lyricsAlign(context: Context): String = prefs(context).getString("lyrics_align", "center") ?: "center"
    fun setLyricsAlign(context: Context, v: String) {
        prefs(context).edit().putString("lyrics_align", v).apply()
        bumpLyrics()
    }

    /** 整体透明度 30~100（默认 100） */
    fun lyricsAlpha(context: Context): Int = prefs(context).getInt("lyrics_alpha", 100)
    fun setLyricsAlpha(context: Context, v: Int) {
        prefs(context).edit().putInt("lyrics_alpha", v.coerceIn(30, 100)).apply()
        bumpLyrics()
    }

    /** 歌词偏移毫秒（-3000~3000，默认 0） */
    fun lyricsOffset(context: Context): Int = prefs(context).getInt("lyrics_offset", 0)
    fun setLyricsOffset(context: Context, v: Int) {
        prefs(context).edit().putInt("lyrics_offset", v.coerceIn(-3000, 3000)).apply()
        bumpLyrics()
    }

    /** 锁定位置（锁定时不可拖动，长按切换） */
    fun lyricsLocked(context: Context): Boolean = prefs(context).getBoolean("lyrics_locked", false)
    fun setLyricsLocked(context: Context, on: Boolean) {
        prefs(context).edit().putBoolean("lyrics_locked", on).apply()
        bumpLyrics()
    }

    /** 点击穿透（开启后歌词不接收触摸，需在设置里关闭） */
    fun lyricsClickThrough(context: Context): Boolean = prefs(context).getBoolean("lyrics_click_through", false)
    fun setLyricsClickThrough(context: Context, on: Boolean) {
        prefs(context).edit().putBoolean("lyrics_click_through", on).apply()
        bumpLyrics()
    }

    /** 背景使用 "lyrics" 页的 bg_* 配置（已在分页背景里） */


    /** 播放缓冲卡顿时是否允许自动降一档音质（默认允许）。 */
    /** 边听边存：播放时自动把这首歌下载到本地（等价于同步下载）。 */
    fun listenAndSave(context: Context): Boolean = prefs(context).getBoolean(K_LISTEN_SAVE, false)

    fun setListenAndSave(context: Context, on: Boolean) {
        prefs(context).edit().putBoolean(K_LISTEN_SAVE, on).apply()
    }

    fun autoDowngrade(context: Context): Boolean =
        prefs(context).getBoolean(K_AUTO_DOWNGRADE, true)

    fun setAutoDowngrade(context: Context, on: Boolean) {
        prefs(context).edit().putBoolean(K_AUTO_DOWNGRADE, on).apply()
    }

    fun homeEnabled(context: Context, key: String): Boolean =
        prefs(context).getBoolean("home_" + key + "_on", true)

    fun setHomeEnabled(context: Context, key: String, on: Boolean) {
        prefs(context).edit().putBoolean("home_" + key + "_on", on).apply()
    }

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun quality(context: Context): Quality = when (prefs(context).getString(K_QUALITY, "lossless")) {
        "standard" -> Quality.STANDARD
        "high" -> Quality.HIGH
        "hires" -> Quality.HIRES
        "master" -> Quality.MASTER
        "dolby" -> Quality.DOLBY
        "auto", "lossless" -> Quality.LOSSLESS
        else -> Quality.LOSSLESS
    }

    fun setQuality(context: Context, q: Quality) {
        val raw = when (q) {
            Quality.STANDARD -> "standard"
            Quality.HIGH -> "high"
            Quality.LOSSLESS -> "lossless"
            Quality.HIRES -> "hires"
            Quality.MASTER -> "master"
            Quality.DOLBY -> "dolby"
        }
        prefs(context).edit().putString(K_QUALITY, raw).apply()
    }

    fun speed(context: Context): Float =
        prefs(context).getFloat(K_SPEED, 1f).coerceIn(0.5f, 2f)

    fun setSpeed(context: Context, v: Float) {
        prefs(context).edit().putFloat(K_SPEED, v.coerceIn(0.5f, 2f)).apply()
    }

    /** 单曲歌词偏移（毫秒）。正值表示歌词整体往后挪。 */
    fun lyricOffset(context: Context, mid: String): Int {
        if (mid.isEmpty()) return 0
        val raw = prefs(context).getString(K_OFFSETS, null) ?: return 0
        return runCatching { JSONObject(raw).optInt(mid, 0) }.getOrDefault(0)
    }

    fun setLyricOffset(context: Context, mid: String, ms: Int) {
        if (mid.isEmpty()) return
        val p = prefs(context)
        val obj = runCatching { JSONObject(p.getString(K_OFFSETS, null) ?: "{}") }.getOrElse { JSONObject() }
        if (ms == 0) obj.remove(mid) else obj.put(mid, ms)
        p.edit().putString(K_OFFSETS, obj.toString()).apply()
    }

    fun offsetCount(context: Context): Int {
        val raw = prefs(context).getString(K_OFFSETS, null) ?: return 0
        return runCatching { JSONObject(raw).length() }.getOrDefault(0)
    }

    fun clearOffsets(context: Context) {
        prefs(context).edit().remove(K_OFFSETS).apply()
    }

    fun lyricStyle(context: Context): LyricStyle {
        val p = prefs(context)
        return LyricStyle(
            scale = p.getFloat(K_SCALE, 1f).coerceIn(0.8f, 1.35f),
            center = p.getBoolean(K_CENTER, true),
            showTrans = p.getBoolean(K_TRANS, true),
            showRoma = p.getBoolean(K_ROMA, false),
        )
    }

    fun setLyricStyle(context: Context, s: LyricStyle) {
        prefs(context).edit()
            .putFloat(K_SCALE, s.scale.coerceIn(0.8f, 1.35f))
            .putBoolean(K_CENTER, s.center)
            .putBoolean(K_TRANS, s.showTrans)
            .putBoolean(K_ROMA, s.showRoma)
            .apply()
    }

    fun resetLyricStyle(context: Context) {
        prefs(context).edit()
            .remove(K_SCALE).remove(K_CENTER).remove(K_TRANS).remove(K_ROMA)
            .apply()
    }

    /** 清掉无损解密缓存与封面临时文件，返回释放的字节数。 */
    fun clearCache(context: Context): Long {
        var freed = 0L
        // 播放缓存 / 多连接音频缓存整目录清掉，再清 cacheDir 下的零散文件
        for (name in listOf("lossless", "audio_cache", "media_cache", "update")) {
            val d = File(context.cacheDir, name)
            if (!d.exists()) continue
            freed += runCatching { d.walkTopDown().filter { it.isFile }.sumOf { it.length() } }.getOrDefault(0L)
            runCatching { d.deleteRecursively() }
        }
        val dirs = listOf(File(context.cacheDir, "lossless"), context.cacheDir)
        for (dir in dirs) {
            val files = dir.listFiles() ?: continue
            for (f in files) {
                if (dir == context.cacheDir && !f.name.endsWith(".jpg") &&
                    !f.name.endsWith(".mp3") && !f.name.endsWith(".mflac")
                ) continue
                freed += f.length()
                f.delete()
            }
        }
        return freed
    }
}
