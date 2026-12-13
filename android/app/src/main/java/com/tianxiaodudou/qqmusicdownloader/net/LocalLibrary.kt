package com.tianxiaodudou.qqmusicdownloader.net

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import org.json.JSONObject

/**
 * 本地曲库索引：mid → 已下载文件的 document uri + 实际音质档位 + 文件大小。
 *
 * 下载成功时登记；播放时 [playable] 会先确认文件还能打开（用户可能把文件删了），
 * 音质不低于当前设置就用本地文件。列表里 [info] 只查索引、不做 IO，适合每行渲染。
 */
object LocalLibrary {

    data class Entry(
        val mid: String,
        val quality: Int,
        val uri: String,
        val name: String,
        val size: Long = 0L,
    )

    private const val PREFS = "local_library"
    private const val KEY = "entries"

    /** UI 订阅用：新增 / 删除后自增，列表读它就会重组。 */
    var version by mutableIntStateOf(0)
        private set

    @Volatile
    private var cache: HashMap<String, Entry>? = null

    private fun load(context: Context): HashMap<String, Entry> {
        cache?.let { return it }
        synchronized(this) {
            cache?.let { return it }
            val map = HashMap<String, Entry>()
            runCatching {
                val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, "{}") ?: "{}"
                val obj = JSONObject(raw)
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val mid = keys.next()
                    val o = obj.optJSONObject(mid) ?: continue
                    map[mid] = Entry(
                        mid = mid,
                        quality = o.optInt("q", -1),
                        uri = o.optString("uri"),
                        name = o.optString("name"),
                        size = o.optLong("size"),
                    )
                }
            }
            cache = map
            return map
        }
    }

    /** 下载完成时登记（quality 用 Settings.Quality.ordinal 存，越大越高）。 */
    fun add(context: Context, mid: String, quality: Settings.Quality, uri: Uri, name: String, size: Long) {
        synchronized(this) {
            val map = load(context)
            map[mid] = Entry(mid, quality.ordinal, uri.toString(), name, size)
            save(context, map)
        }
        version++
    }

    fun remove(context: Context, mid: String) {
        synchronized(this) {
            val map = load(context)
            if (map.remove(mid) != null) save(context, map)
        }
        version++
    }

    /** 当前索引里的全部 mid（扫描时用来清掉已不存在的文件）。 */
    fun mids(context: Context): Set<String> = load(context).keys.toHashSet()

    /** 本地有没有这首歌（只看索引，不检查文件；列表/边听边存用）。 */
    fun info(context: Context, mid: String): Entry? = load(context)[mid]

    /** 音质档位 → 中文标签（不在索引里就返回「本地」）。 */
    fun qualityLabel(ordinal: Int): String = when (ordinal) {
        0 -> "标准"
        1 -> "高品质"
        2 -> "无损"
        3 -> "Hi-Res"
        4 -> "母带"
        5 -> "杜比"
        else -> "本地"
    }

    /** 本地有可播放文件且音质不低于 wanted 时返回条目，否则 null。 */
    fun playable(context: Context, mid: String, wanted: Settings.Quality): Entry? {
        val e = load(context)[mid] ?: return null
        if (e.quality < wanted.ordinal) return null
        val uri = runCatching { Uri.parse(e.uri) }.getOrNull() ?: return null
        // 文件可能已被用户删掉：能打开才用，打不开就顺手把索引也清了
        val ok = runCatching {
            context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { true } ?: false
        }.getOrDefault(false)
        if (!ok) {
            remove(context, mid)
            return null
        }
        return e
    }

    private fun save(context: Context, map: Map<String, Entry>) {
        val obj = JSONObject()
        map.values.forEach { e ->
            obj.put(
                e.mid,
                JSONObject()
                    .put("q", e.quality)
                    .put("uri", e.uri)
                    .put("name", e.name)
                    .put("size", e.size),
            )
        }
        runCatching {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, obj.toString()).apply()
        }
    }
}
