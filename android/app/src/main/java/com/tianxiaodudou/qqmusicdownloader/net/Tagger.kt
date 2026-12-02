package com.tianxiaodudou.qqmusicdownloader.net

import android.content.Context
import okhttp3.Request
import org.jaudiotagger.audio.AudioFileIO
import org.jaudiotagger.tag.FieldKey
import org.jaudiotagger.tag.images.ArtworkFactory
import java.io.File

/** 把歌名/歌手/专辑/封面/歌词写进音频文件本身，系统与第三方播放器都能看到。 */
object Tagger {

    /**
     * 把标题 / 歌手 / 专辑 / 专辑艺人 / 曲目号 / 年份 / 来源 / 封面 / 歌词写进音频文件本身。
     * 每个字段单独 runCatching：某些容器（ogg/mp4）对个别字段支持不好，不能因为一个字段失败整首标签都丢。
     */
    fun tag(context: Context, file: File, song: MusicApi.Song, lyrics: String = "", quality: String = "") {
        runCatching {
            val audio = AudioFileIO.read(file)
            val tag = audio.tagOrCreateAndSetDefault
            fun put(key: FieldKey, value: String) {
                if (value.isBlank()) return
                runCatching { tag.setField(key, value) }
            }
            put(FieldKey.TITLE, song.name)
            put(FieldKey.ARTIST, song.singers)
            put(FieldKey.ALBUM_ARTIST, song.singers)
            put(FieldKey.ALBUM, song.album)
            if (song.track > 0) put(FieldKey.TRACK, song.track.toString())
            val year = song.date.take(4)
            if (year.length == 4 && year.all { it.isDigit() }) put(FieldKey.YEAR, year)
            put(
                FieldKey.COMMENT,
                "QQ音乐下载器 · " + song.mid + (if (quality.isNotEmpty()) " · " + quality else ""),
            )
            if (lyrics.isNotEmpty()) put(FieldKey.LYRICS, lyrics)

            val cover = coverFile(context, song)
            if (cover != null) {
                runCatching {
                    tag.deleteArtworkField()
                    tag.setField(ArtworkFactory.createArtworkFromFile(cover))
                }
                cover.delete()
            }
            audio.commit()
        }
    }

    private fun coverFile(context: Context, song: MusicApi.Song): File? {
        if (song.albumMid.isEmpty()) return null
        val url = "https://y.gtimg.cn/music/photo_new/T002R500x500M000" + song.albumMid + ".jpg"
        val dst = File(context.cacheDir, "cover_" + song.mid + ".jpg")
        return runCatching {
            val req = Request.Builder().url(url).header("User-Agent", QqClient.userAgent()).build()
            QqClient.http.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val bytes = resp.body.bytes()
                if (bytes.size < 512) return null
                dst.writeBytes(bytes)
            }
            dst
        }.getOrNull()
    }

    /** 把歌词拼成标准 LRC 文本，便于内嵌。 */
    fun toLrc(mid: String): String {
        val lines = runCatching { LyricApi.fetch(mid) }.getOrNull() ?: return ""
        if (lines.isEmpty()) return ""
        val sb = StringBuilder()
        for (l in lines) {
            val sec = l.timeMs / 1000
            sb.append('[')
                .append((sec / 60).toString().padStart(2, '0')).append(':')
                .append((sec % 60).toString().padStart(2, '0')).append('.')
                .append((l.timeMs % 1000).toString().padStart(3, '0'))
                .append(']').append(l.text).append('\n')
        }
        return sb.toString()
    }
}
