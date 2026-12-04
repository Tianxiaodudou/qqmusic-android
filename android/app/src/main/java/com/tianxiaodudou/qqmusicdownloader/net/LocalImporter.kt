package com.tianxiaodudou.qqmusicdownloader.net

import android.content.Context

/**
 * 本地曲库导入：扫描下载目录，把「文件名里带 mid」的音频补登记进 [LocalLibrary] 和下载历史。
 *
 * 兼容两种命名，旧文件不用重新下载也能识别：
 * - `歌名_歌手_mid.ext`（当前格式）
 * - `歌名-歌手-mid.ext`（v2.90 ~ v2.98 的格式）
 */
object LocalImporter {

    /** 贪婪匹配歌名，最后两段是歌手与 mid。 */
    private val NAME_RE = Regex("""^(.+)[_-]([^_-]+)[_-]([0-9A-Za-z]{10,20})$""")
    private val AUDIO_EXT = setOf("mp3", "flac", "ogg", "m4a", "mp4")

    @Volatile
    private var lastScanAt = 0L

    /** 扫描一次，返回登记/更新了多少个文件；60 秒内重复调用直接返回 0。 */
    fun scan(context: Context, force: Boolean = false): Int {
        val tree = DirStore.get(context) ?: return 0
        val now = System.currentTimeMillis()
        if (!force && now - lastScanAt < 60_000L) return 0
        lastScanAt = now
        var count = 0
        for (doc in runCatching { DirStore.list(context, tree) }.getOrDefault(emptyList())) {
            val ext = doc.name.substringAfterLast('.', "").lowercase()
            if (ext.isEmpty() || ext !in AUDIO_EXT) continue
            val m = NAME_RE.matchEntire(doc.name.substringBeforeLast('.')) ?: continue
            val title = m.groupValues[1].trim()
            val artist = m.groupValues[2].trim()
            val mid = m.groupValues[3]
            if (title.isEmpty()) continue
            val quality = qualityOf(ext)
            val old = LocalLibrary.info(context, mid)
            // 已经登记过且大小/路径都没变，就不用再写一遍
            if (old != null && old.size == doc.size && old.uri == doc.uri.toString()) continue
            LocalLibrary.add(context, mid, quality, doc.uri, doc.name, doc.size)
            History.addRaw(
                context = context,
                mid = mid,
                title = title,
                artist = artist,
                path = doc.name,
                quality = quality.label,
                size = doc.size,
                uri = doc.uri.toString(),
            )
            count++
        }
        return count
    }

    /** 扩展名推断档位（本地文件读不到精确码率，按容器给一个合理值）。 */
    private fun qualityOf(ext: String): Settings.Quality = when (ext) {
        "flac" -> Settings.Quality.LOSSLESS
        "ogg" -> Settings.Quality.HIRES
        "mp4", "m4a" -> Settings.Quality.DOLBY
        else -> Settings.Quality.HIGH
    }
}
