package com.tianxiaodudou.qqmusicdownloader.net

import android.content.Context
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/** QQ 音乐接口基座：统一的 comm 参数 + 单请求转发。 */
object QqClient {

    private const val MUSICU = "https://u.y.qq.com/cgi-bin/musicu.fcg"
    private const val UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"
    private val JSON_TYPE = "application/json; charset=utf-8".toMediaType()

    lateinit var http: OkHttpClient
        private set

    @Volatile
    var session: Session? = null

    private var store: CookieStore? = null

    /** 应用上下文（guid 持久化要用）。 */
    private var appContext: android.content.Context? = null

    /** Web 端 cookie 失效后置位：后续请求直接走 authst / 匿名，少一次白跑。 */
    @Volatile
    private var webAuthBroken = false

    fun onSessionChanged() {
        webAuthBroken = false
    }

    private val noCookies = object : okhttp3.CookieJar {
        override fun saveFromResponse(url: okhttp3.HttpUrl, cookies: List<okhttp3.Cookie>) = Unit
        override fun loadForRequest(url: okhttp3.HttpUrl): List<okhttp3.Cookie> = emptyList()
    }

    fun init(context: Context) {
        appContext = context.applicationContext
        if (::http.isInitialized) return
        val jar = CookieStore(context.applicationContext)
        store = jar
        http = OkHttpClient.Builder()
            .cookieJar(jar)
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .writeTimeout(25, TimeUnit.SECONDS)
            .build()
    }

    /** 设备 guid：持久化到本地，重启不变（vkey 返回的 purl 带 guid，稳定标识更稳）。 */
    val guid: String by lazy {
        val sp = appContext?.getSharedPreferences("qq_guid", android.content.Context.MODE_PRIVATE)
        val old = sp?.getString("guid", null)
        if (!old.isNullOrEmpty() && old.length == 32) {
            old
        } else {
            val bytes = ByteArray(16)
            java.util.Random().nextBytes(bytes)
            val g = bytes.joinToString("") { String.format("%02X", it) }
            sp?.edit()?.putString("guid", g)?.apply()
            g
        }
    }

    fun hash33(s: String, seed: Int = 0): Int {
        var h = seed
        for (ch in s) h = (h shl 5) + h + ch.code
        return h and 0x7fffffff
    }

    fun gtk(): Int = session?.musickey?.takeIf { it.isNotEmpty() }?.let { hash33(it, 5381) } ?: 5381

    fun userAgent(): String = UA

    /** comm 的三种形态：Web（cookie + g_tk）、Android（authst 直接授权）、匿名（只读公开数据）。 */
    enum class CommStyle { WEB, ANDROID, ANON }

    /** 组装 comm。字段名不要改。 */
    fun comm(extra: Map<String, String> = emptyMap(), style: CommStyle = CommStyle.WEB): JSONObject {
        val s = if (style == CommStyle.ANON) null else session
        val uin = s?.uin ?: "0"
        val key = s?.musickey.orEmpty()
        val c = JSONObject()
        when (style) {
            CommStyle.ANDROID -> {
                c.put("ct", "11")
                c.put("cv", "20090008")
                c.put("v", "20090008")
                c.put("chid", "10003505")
                c.put("uin", uin)
                c.put("qq", uin)
                c.put("authst", key)
                c.put("tmeAppID", "qqmusic")
                c.put("tmeLoginType", "1")
                c.put("OpenUDID", guid)
                c.put("udid", guid)
                c.put("format", "json")
                c.put("inCharset", "utf-8")
                c.put("outCharset", "utf-8")
                c.put("notice", "0")
            }
            else -> {
                c.put("ct", "24")
                c.put("cv", "4747474")
                c.put("platform", "yqq.json")
                c.put("chid", "0")
                c.put("uin", uin)
                c.put("qq", uin)
                // Web 端仍然只靠 cookie 鉴权，保持和旧版本完全一致；
                // cookie 失效时由 cgi 的重试链切到 Android(authst) / 匿名。
                c.put("g_tk", gtk().toString())
                c.put("g_tk_new_20200303", gtk().toString())
                c.put("format", "json")
                c.put("inCharset", "utf-8")
                c.put("outCharset", "utf-8")
                c.put("notice", "0")
                c.put("need_new_code", "1")
            }
        }
        for ((k, v) in extra) c.put(k, v)
        return c
    }

    /**
     * 调一次 musicu.fcg，返回 req_0.data。
     * 登录态异常（1000 / 10004）时自动降级重试：Web -> Android(authst) -> 匿名，
     * 这样即使票据过期，首页公开内容也不会整块空白。
     */
    fun cgi(
        module: String,
        method: String,
        param: JSONObject,
        extraComm: Map<String, String> = emptyMap(),
        retryAuth: Boolean = true,
        style: CommStyle? = null,
    ): JSONObject {
        val styles = when {
            style != null -> listOf(style)
            !retryAuth || module.contains("Login") -> listOf(CommStyle.WEB)
            webAuthBroken -> listOf(CommStyle.ANDROID, CommStyle.ANON)
            else -> listOf(CommStyle.WEB, CommStyle.ANDROID, CommStyle.ANON)
        }
        var lastError: QqError? = null
        for (style in styles) {
            try {
                return once(module, method, param, extraComm, style)
            } catch (e: QqError) {
                lastError = e
                val msg = e.message.orEmpty()
                if (isAuthError(msg)) {
                    if (style == CommStyle.WEB) webAuthBroken = true
                    android.util.Log.w("QqClient", "auth degraded (" + style + ") " + module + "." + method + ": " + msg)
                    continue
                }
                // 非鉴权错误（104403 之类多来自 comm 版本不匹配）也换一种 comm 再试一次，
                // 不然歌手列表 / 专辑曲目这类接口在 Web comm 下会整块空掉。
                if (style != styles.last()) {
                    android.util.Log.w("QqClient", "retry (" + style + " -> next) " + module + "." + method + ": " + msg)
                    continue
                }
                throw e
            }
        }
        throw lastError ?: QqError("接口异常")
    }

    private fun isAuthError(message: String): Boolean =
        message.contains("10004") || message.contains("错误 1000") || message.contains("未登录") ||
            message.contains("登录态")

    private fun once(
        module: String,
        method: String,
        param: JSONObject,
        extraComm: Map<String, String>,
        style: CommStyle,
    ): JSONObject {
        val body = JSONObject()
        body.put("comm", comm(extraComm, style))
        body.put("req_0", JSONObject().put("module", module).put("method", method).put("param", param))
        val request = Request.Builder()
            .url(MUSICU)
            .post(body.toString().toRequestBody(JSON_TYPE))
            .header("User-Agent", UA)
            .header("Referer", "https://y.qq.com/")
            .build()
        // Web 端靠 cookie；authst / 匿名必须丢掉 cookie，否则过期 cookie 会继续把请求带成 10004
        val client = if (style == CommStyle.WEB) http else http.newBuilder().cookieJar(noCookies).build()
        client.newCall(request).execute().use { resp ->
            val text = resp.body.string()
            val root = JSONObject(text)
            val sub = root.optJSONObject("req_0")
            if (sub == null) {
                val msg = root.optString("errMsg", text.take(120))
                throw QqError("接口返回异常：" + msg)
            }
            val code = sub.optInt("code", -1)
            if (code != 0) {
                throw QqError("接口错误 " + code + "：" + sub.optString("msg", sub.optString("errMsg", "")), sub.optJSONObject("data"))
            }
            return sub.optJSONObject("data") ?: JSONObject()
        }
    }

    /**
     * 不带任何已有 cookie 的请求。ptlogin 的 check_sig 必须这样发：
     * jar 里残留的 qrsig / uin 会让服务端 302 但不下发 p_skey。
     * 响应里的 Set-Cookie 仍写回主 jar，供后续 oauth2 使用。
     */
    fun getAnonymous(url: String, headers: Map<String, String>, followRedirects: Boolean = false): okhttp3.Response {
        val jar = store
        val client = http.newBuilder()
            .followRedirects(followRedirects).followSslRedirects(followRedirects)
            .cookieJar(object : okhttp3.CookieJar {
                override fun saveFromResponse(url: okhttp3.HttpUrl, cookies: List<okhttp3.Cookie>) {
                    jar?.saveFromResponse(url, cookies)
                }
                override fun loadForRequest(url: okhttp3.HttpUrl): List<okhttp3.Cookie> = emptyList()
            })
            .build()
        val b = Request.Builder().url(url).header("User-Agent", UA)
        for ((k, v) in headers) b.header(k, v)
        return client.newCall(b.build()).execute()
    }

    /** 从持久化 jar 里取某个 cookie 的值（登录换 key 时要用 p_skey / skey）。 */
    fun cookie(name: String): String? = store?.value(name)

    fun post(url: String, body: okhttp3.RequestBody, headers: Map<String, String>): okhttp3.Response {
        val b = Request.Builder().url(url).post(body).header("User-Agent", UA)
        for ((k, v) in headers) b.header(k, v)
        val client = http.newBuilder().followRedirects(false).followSslRedirects(false).build()
        return client.newCall(b.build()).execute()
    }

    fun get(url: String, headers: Map<String, String>, followRedirects: Boolean = true): okhttp3.Response {
        val b = Request.Builder().url(url).header("User-Agent", UA)
        // 默认 Referer 只在不覆盖调用方的时候补，否则 ptlogin 这类接口会被改成 y.qq.com 而失败
        if (!headers.keys.any { it.equals("Referer", true) }) b.header("Referer", "https://y.qq.com/")
        for ((k, v) in headers) b.header(k, v)
        val req = b.build()
        val client = if (followRedirects) http else http.newBuilder().followRedirects(false).followSslRedirects(false).build()
        return client.newCall(req).execute()
    }
}

class QqError(message: String, val data: JSONObject? = null) : Exception(message)
