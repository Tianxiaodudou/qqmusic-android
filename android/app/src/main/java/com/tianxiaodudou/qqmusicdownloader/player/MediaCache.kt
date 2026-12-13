package com.tianxiaodudou.qqmusicdownloader.player

import android.content.Context
import android.net.Uri
import androidx.media3.common.C
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.SimpleCache
import com.tianxiaodudou.qqmusicdownloader.net.QqClient
import okhttp3.Request
import java.io.File

/**
 * 播放器 SimpleCache 的全局引用 + 「从播放缓存导出文件」。
 *
 * 边听边存时播放与下载共用同一份缓存：播放走 CacheDataSource 写入缓存，
 * 下载时如果这首歌已经完整缓存过，这里直接把缓存内容拷成文件（零额外流量）。
 */
object MediaCache {

    @Volatile
    var cache: SimpleCache? = null

    /** 把 url 在播放缓存里的完整内容拷到 dest；缓存不完整 / 不存在时返回 false。 */
    fun copyCached(ctx: Context, url: String, dest: File): Boolean {
        val c = cache ?: return false
        val len = contentLength(url)
        if (len <= 0) return false
        val cached = runCatching { c.isCached(url, 0, len) }.getOrDefault(false)
        if (!cached) return false
        return runCatching {
            val factory = CacheDataSource.Factory()
                .setCache(c)
                .setUpstreamDataSourceFactory(
                    DefaultHttpDataSource.Factory().setUserAgent(QqClient.userAgent()),
                )
            val source = factory.createDataSource()
            try {
                source.open(DataSpec(Uri.parse(url)))
                dest.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = source.read(buf, 0, buf.size)
                        if (n == C.RESULT_END_OF_INPUT) break
                        out.write(buf, 0, n)
                    }
                }
            } finally {
                runCatching { source.close() }
            }
            dest.length() == len
        }.getOrDefault(false)
    }

    /** 已缓存的字节数（用于把「缓存进度」显示成下载进度）。 */
    fun cachedBytes(url: String): Long = runCatching {
        val c = cache ?: return 0L
        c.getCachedBytes(url, 0, Long.MAX_VALUE)
    }.getOrDefault(0L)

    private fun contentLength(url: String): Long = runCatching {
        val req = Request.Builder().url(url).head().header("User-Agent", QqClient.userAgent()).build()
        QqClient.http.newCall(req).execute().use { r ->
            if (r.isSuccessful) r.body.contentLength() else -1L
        }
    }.getOrDefault(-1L)
}
