package com.tianxiaodudou.qqmusicdownloader.net

import okhttp3.Request
import java.util.concurrent.Callable
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * CDN 节点路由。
 *
 * QQ 的音频 purl 是相对路径，必须拼在一个「节点根地址」上：
 * - 官方客户端 / 参考实现用 `music.audioCdnDispatch.cdnDispatch / GetCdnDispatch` 下发的 sip 列表，
 *   挑一个就近节点拼 `host + purl`；
 * - 我们之前三处写死 `https://dl.stream.qqmusic.qq.com/`，跨网时单连接只有 100~300KB/s。
 *
 * 这里统一收口：
 * - sip 列表缓存 8 分钟（dispatch 优先，vkey 响应里的 sip 作为补充）；
 * - 下载路径要「最快」，做一次 3×32KB 的小探测（总等待 ≤900ms）；
 * - 播放路径不阻塞：先用已知最优节点直接开播，后台异步刷新排名。
 */
object CdnRouter {

    private const val TTL = 8 * 60_000L
    private const val FALLBACK = "https://dl.stream.qqmusic.qq.com/"
    private const val PROBE_RANGE = "bytes=0-32767"
    private const val PROBE_BYTES = 32 * 1024L
    private const val PROBE_TIMEOUT_MS = 900L

    @Volatile
    private var hosts: List<String> = emptyList()

    @Volatile
    private var hostsAt = 0L

    /** host -> KB/s（越大越快）。只在内存里，重启重新测。 */
    private val scores = ConcurrentHashMap<String, Long>()
    private val probing = AtomicBoolean(false)
    private val pool = Executors.newFixedThreadPool(3) { r ->
        Thread(r, "cdn-probe").apply { isDaemon = true }
    }

    fun reset() {
        hosts = emptyList()
        hostsAt = 0L
        scores.clear()
    }

    fun hostOf(base: String): String = base.substringAfter("://").substringBefore('/')

    /**
     * purl 拼成完整直链。
     * @param seed vkey 响应里自带的 sip（dispatch 拿不到时兜底）
     * @param preferFastest 下载用 true（同步小探测），播放用 false（不阻塞）
     */
    fun urlFor(raw: String, seed: List<String> = emptyList(), preferFastest: Boolean = true): String {
        if (raw.isBlank()) return raw
        if (raw.startsWith("http")) return raw
        val list = ensureHosts(seed)
        if (list.isEmpty()) return FALLBACK + raw.trimStart('/')
        val path = raw.trimStart('/')
        if (preferFastest) {
            rankSync(list, path)
        } else if (list.none { scores.containsKey(it) }) {
            rankAsync(list, path)
        }
        return bestHost(list) + path
    }

    @Synchronized
    private fun ensureHosts(seed: List<String>): List<String> {
        val now = System.currentTimeMillis()
        if (hosts.isNotEmpty() && now - hostsAt < TTL) return hosts
        val dispatch = runCatching { Extras.cdnSips() }.getOrDefault(emptyList())
        val list = ArrayList<String>()
        for (raw in dispatch + seed) {
            val u = normalize(raw) ?: continue
            if (!list.contains(u)) list.add(u)
        }
        if (list.isNotEmpty()) {
            hosts = list
            hostsAt = now
            Diag.log("cdn", "dispatch sips=" + list.size + " " + list.joinToString(",") { hostOf(it) })
        }
        return hosts
    }

    private fun normalize(base: String): String? {
        if (base.isBlank()) return null
        var u = base.trim()
        if (u.startsWith("http://")) u = "https://" + u.removePrefix("http://")
        if (!u.startsWith("https://")) return null
        if (!u.endsWith("/")) u += "/"
        return u
    }

    private fun bestHost(list: List<String>): String {
        var best = list[0]
        var bestScore = scores[best] ?: Long.MIN_VALUE
        for (h in list) {
            val s = scores[h] ?: continue
            if (s > bestScore) {
                best = h
                bestScore = s
            }
        }
        return best
    }

    private fun rankAsync(list: List<String>, path: String) {
        if (!probing.compareAndSet(false, true)) return
        Thread {
            try {
                rankSync(list, path)
            } finally {
                probing.set(false)
            }
        }.apply {
            isDaemon = true
            name = "cdn-rank"
            start()
        }
    }

    @Volatile
    private var scoresAt = 0L

    /** 最多测 3 个节点，每个 32KB；总等待不超过 PROBE_TIMEOUT_MS；5 分钟内不重复测。 */
    private fun rankSync(list: List<String>, path: String) {
        if (System.currentTimeMillis() - scoresAt < 5 * 60_000L && list.any { scores.containsKey(it) }) return
        val cands = list.take(3)
        val tasks = cands.map { h -> h to pool.submit(Callable<Long> { measure(h + path) }) }
        val deadline = System.currentTimeMillis() + PROBE_TIMEOUT_MS
        for ((h, f) in tasks) {
            val left = deadline - System.currentTimeMillis()
            if (left <= 0) {
                f.cancel(true)
                continue
            }
            val kbps = runCatching { f.get(left, TimeUnit.MILLISECONDS) }.getOrNull() ?: continue
            if (kbps > 0) scores[h] = kbps
        }
        scoresAt = System.currentTimeMillis()
        Diag.log(
            "cdn",
            "rank " + cands.joinToString(",") { hostOf(it) + "=" + (scores[it] ?: -1) + "KB/s" },
        )
    }

    /** 拉 32KB 测持续吞吐（KB/s），失败返回 -1。 */
    private fun measure(url: String): Long {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", QqClient.userAgent())
            .header("Range", PROBE_RANGE)
            .build()
        val start = System.nanoTime()
        return runCatching {
            QqClient.http.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use -1L
                var total = 0L
                resp.body.byteStream().use { input ->
                    val buf = ByteArray(8 * 1024)
                    var idle = 0
                    while (total < PROBE_BYTES) {
                        val n = input.read(buf)
                        if (n <= 0) {
                            idle++
                            if (idle > 1) break
                            continue
                        }
                        total += n
                    }
                }
                val ms = (System.nanoTime() - start) / 1_000_000
                if (total <= 0 || ms <= 0) -1L else total * 1000 / ms
            }
        }.getOrDefault(-1L)
    }
}
