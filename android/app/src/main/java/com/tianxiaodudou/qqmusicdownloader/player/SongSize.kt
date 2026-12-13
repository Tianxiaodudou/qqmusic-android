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
        // size_new 的档位顺序服务端并不保证：之前会把母带的 200+MB 显示成 Hi-Res，误导很大。
        // 这两档宁可不显示大小（"—"），也不能给错数字。
        Settings.Quality.HIRES -> 0L
        Settings.Quality.MASTER -> 0L
        Settings.Quality.DOLBY -> song.sizeDolby.toLong()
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
        // 用十进制 MB（1000 进制），和系统文件管理器 / 下载管理显示的大小一致；
        // 内嵌的标签+封面只有几十 KB，不影响这个量级。
        val mb = bytes / 1000.0 / 1000.0
        return if (mb >= 100) String.format("%.0f MB", mb) else String.format("%.1f MB", mb)
    }
}
