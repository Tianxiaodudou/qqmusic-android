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

            audio.commit()
            // 封面：jaudiotagger 对 FLAC 的 PICTURE 块支持不可靠，FLAC 自己写块，其它容器仍走库
            val cover = coverFile(context, song)
            if (cover != null) {
                runCatching {
                    if (file.extension.equals("flac", true)) {
                        val jpeg = cover.readBytes()
                        val bmp = android.graphics.BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size)
                        writeFlacPicture(file, jpeg, bmp?.width ?: 0, bmp?.height ?: 0)
                    } else {
                        val a2 = AudioFileIO.read(file)
                        a2.tagOrCreateAndSetDefault.let {
                            it.deleteArtworkField()
                            it.setField(ArtworkFactory.createArtworkFromFile(cover))
                        }
                        a2.commit()
                    }
                }
                cover.delete()
            }
        }
    }

    /** 直接改 FLAC 的 PICTURE 块（type 6），播放器/系统图库都能看到封面。 */
    private fun writeFlacPicture(file: File, jpeg: ByteArray, width: Int, height: Int) {
        runCatching {
            val bytes = file.readBytes()
            if (bytes.size < 8) return
            if (bytes[0] != 'f'.code.toByte() || bytes[1] != 'L'.code.toByte()) return
            var pos = 4
            var last = false
            val blocks = ArrayList<Pair<Int, ByteArray>>()
            while (!last && pos + 4 <= bytes.size) {
                val head = bytes[pos].toInt() and 0xFF
                last = (head and 0x80) != 0
                val type = head and 0x7F
                val len = ((bytes[pos + 1].toInt() and 0xFF) shl 16) or
                    ((bytes[pos + 2].toInt() and 0xFF) shl 8) or
                    (bytes[pos + 3].toInt() and 0xFF)
                if (pos + 4 + len > bytes.size) return
                val data = bytes.copyOfRange(pos + 4, pos + 4 + len)
                if (type != 6) blocks.add(type to data)
                pos += 4 + len
            }
            val audio = bytes.copyOfRange(pos, bytes.size)

            val mime = "image/jpeg".toByteArray(Charsets.US_ASCII)
            val pic = java.io.ByteArrayOutputStream()
            fun u32(v: Int) {
                pic.write((v ushr 24) and 0xFF); pic.write((v ushr 16) and 0xFF)
                pic.write((v ushr 8) and 0xFF); pic.write(v and 0xFF)
            }
            u32(3); u32(mime.size); pic.write(mime); u32(0)
            u32(width); u32(height); u32(24); u32(0)
            u32(jpeg.size); pic.write(jpeg)
            blocks.add(6 to pic.toByteArray())

            val out = java.io.ByteArrayOutputStream()
            out.write(byteArrayOf('f'.code.toByte(), 'L'.code.toByte(), 'a'.code.toByte(), 'C'.code.toByte()))
            blocks.forEachIndexed { i, (type, data) ->
                out.write(if (i == blocks.size - 1) 0x80 or type else type)
                out.write((data.size ushr 16) and 0xFF)
                out.write((data.size ushr 8) and 0xFF)
                out.write(data.size and 0xFF)
                out.write(data)
            }
            out.write(audio)
            file.writeBytes(out.toByteArray())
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
