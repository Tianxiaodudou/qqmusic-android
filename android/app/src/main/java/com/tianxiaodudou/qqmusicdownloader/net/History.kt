package com.tianxiaodudou.qqmusicdownloader.net

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * 下载记录：落在本地，最多保留 200 条。
 * 除了标题/歌手/路径，还记住 mid、实际音质、文件大小和 document uri，
 * 列表里据此显示「文件是否还在 / 什么音质 / 多大」。
 */
object History {

    data class Item(
        val title: String,
        val artist: String,
        val path: String,
        val time: Long,
        val mid: String = "",
        val quality: String = "",
        val size: Long = 0L,
        val uri: String = "",
    )

    private const val PREFS = "download_history"
    private const val KEY = "items"
    private const val MAX = 200

    fun list(context: Context): List<Item> {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                Item(
                    title = o.optString("title"),
                    artist = o.optString("artist"),
                    path = o.optString("path"),
                    time = o.optLong("time"),
                    mid = o.optString("mid"),
                    quality = o.optString("quality"),
                    size = o.optLong("size"),
                    uri = o.optString("uri"),
                )
            }
        }.getOrElse { emptyList() }
    }

    @Synchronized
    fun add(context: Context, song: MusicApi.Song, path: String, quality: String, size: Long, uri: String) {
        val items = ArrayList(list(context))
        items.add(
            0,
            Item(
                title = song.name,
                artist = song.singers,
                path = path,
                time = System.currentTimeMillis(),
                mid = song.mid,
                quality = quality,
                size = size,
                uri = uri,
            ),
        )
        while (items.size > MAX) items.removeAt(items.size - 1)
        save(context, items)
    }

    /** 补录一条历史（扫描本地目录时用）：同路径已存在就跳过，不重复。 */
    @Synchronized
    fun addRaw(
        context: Context,
        mid: String,
        title: String,
        artist: String,
        path: String,
        quality: String,
        size: Long,
        uri: String,
    ) {
        val items = ArrayList(list(context))
        if (items.any { it.path == path }) return
        items.add(0, Item(title, artist, path, System.currentTimeMillis(), mid, quality, size, uri))
        while (items.size > MAX) items.removeAt(items.size - 1)
        save(context, items)
    }

    /** 按路径删一条（扫描/清理本地文件时用）；path 可以是完整展示路径，也可以只是文件名。 */
    @Synchronized
    fun removeByPath(context: Context, path: String) {
        val items = ArrayList(list(context))
        val before = items.size
        items.removeAll { it.path == path || it.path.endsWith("/" + path) }
        if (items.size != before) save(context, items)
    }

    /** 删掉某一条历史；用 path + time 定位，避免列表刷新后下标错位删错。 */
    @Synchronized
    fun remove(context: Context, path: String, time: Long) {
        val items = ArrayList(list(context))
        val i = items.indexOfFirst { it.path == path && it.time == time }
        if (i < 0) return
        items.removeAt(i)
        save(context, items)
    }

    fun clear(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(KEY).apply()
    }

    private fun save(context: Context, items: List<Item>) {
        val arr = JSONArray()
        for (it in items) {
            arr.put(
                JSONObject()
                    .put("title", it.title)
                    .put("artist", it.artist)
                    .put("path", it.path)
                    .put("time", it.time)
                    .put("mid", it.mid)
                    .put("quality", it.quality)
                    .put("size", it.size)
                    .put("uri", it.uri)
            )
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, arr.toString()).apply()
    }
}
