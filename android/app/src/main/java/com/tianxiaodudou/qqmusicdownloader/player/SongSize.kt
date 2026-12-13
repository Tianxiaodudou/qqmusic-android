package com.tianxiaodudou.qqmusicdownloader.player

import com.tianxiaodudou.qqmusicdownloader.net.MusicApi
import com.tianxiaodudou.qqmusicdownloader.net.Settings

/**
 * 歌曲各音质档位的文件大小。
 *
 * 之前音质选择器和「音频状态卡片」各写了一套映射，卡片里 Hi-Res 落到 else 分支显示成了 FLAC 的大小，
 * 于是同一个 Hi-Res 曲目在面板里是 229MB、卡片里是 134MB。统一到这里，两边都调用同一份。
 */
object SongSize {

    /** 返回字节数，0 表示接口没给。 */
    fun bytesOf(song: MusicApi.Song, quality: Settings.Quality): Long = when (quality) {
        Settings.Quality.STANDARD -> song.size128.toLong()
        Settings.Quality.HIGH -> song.size320.toLong()
        Settings.Quality.LOSSLESS -> song.sizeFlac.toLong()
        // Hi-Res 有明确字段 size_hires；母带没有可靠字段（size_new 顺序不保证），宁可不显示
        Settings.Quality.HIRES -> song.sizeHires.toLong()
        Settings.Quality.MASTER -> 0L
        Settings.Quality.DOLBY -> song.sizeDolby.toLong()
    }

    /**
     * 下载顺序：按服务端给的**文件大小降序**（大的优先），母带放最后（账号常拿不到），
     * 没有大小字段的 Hi-Res 放在无损之后；最后补齐所有档位，保证不会漏试。
     */
    fun downloadOrder(song: MusicApi.Song): List<Settings.Quality> {
        val sizes = mapOf(
            Settings.Quality.DOLBY to song.sizeDolby,
            Settings.Quality.LOSSLESS to song.sizeFlac,
            Settings.Quality.HIRES to song.sizeHires,
            Settings.Quality.HIGH to song.size320,
            Settings.Quality.STANDARD to song.size128,
        )
        val out = ArrayList<Settings.Quality>()
        sizes.filter { it.value > 0 }
            .entries
            .sortedByDescending { it.value }
            .forEach { out.add(it.key) }
        if (song.sizeHires <= 0) {
            // Hi-Res 没有大小：按 OGG640 < FLAC无损 的常识放在无损后面
            val idx = out.indexOf(Settings.Quality.LOSSLESS).let { if (it >= 0) it + 1 else out.size }
            out.add(idx, Settings.Quality.HIRES)
        }
        out.add(Settings.Quality.MASTER)
        for (q in Settings.Quality.entries) if (q !in out) out.add(q)
        return out
    }

    /** 把「实际在播的音质」文案映射回档位；认不出来时返回 null。 */
    fun qualityOfLabel(label: String): Settings.Quality? = when {
        label.contains("母带") -> Settings.Quality.MASTER
        label.contains("Hi-Res", true) || label.contains("HIRES", true) -> Settings.Quality.HIRES
        label.contains("杜比") -> Settings.Quality.DOLBY
        label.contains("无损") -> Settings.Quality.LOSSLESS
        label.contains("高品质") || label.contains("320") -> Settings.Quality.HIGH
        label.contains("标准") || label.contains("128") -> Settings.Quality.STANDARD
        else -> null
    }

    fun fmt(bytes: Long): String {
        if (bytes <= 0) return "—"
        // 和手机（Android 文件管理器 / 系统设置）一致：按 1024 进制显示；
        // 内嵌的标签+封面只有几十 KB，不影响这个量级。
        val mb = bytes / 1024.0 / 1024.0
        return if (mb >= 100) String.format("%.0f MB", mb) else String.format("%.1f MB", mb)
    }
}
