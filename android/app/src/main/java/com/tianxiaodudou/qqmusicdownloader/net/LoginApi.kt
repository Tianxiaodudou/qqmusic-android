package com.tianxiaodudou.qqmusicdownloader.net

import okhttp3.FormBody
import org.json.JSONObject
import kotlin.random.Random

/**
 * QQ 扫码登录（与网页端/官方客户端同一套 ptlogin 流程）：
 * 取二维码 -> 轮询扫码状态 -> check_sig 换 p_skey -> oauth2 授权换 code -> QQLogin 换 musickey。
 */
object LoginApi {

    private const val APPID = "716027609"
    private const val THIRD_AID = "100497308"
    private const val REFERER = "https://xui.ptlogin2.qq.com/"

    class Qr(val image: ByteArray, val qrsig: String)

    sealed interface State {
        data object Waiting : State
        data object Scanned : State
        data object Expired : State
        data object Cancelled : State
        class Failed(val message: String) : State
        class LoggedIn(val session: Session) : State
    }

    @Volatile
    private var qrsig: String = ""

    fun qrShow(): Qr {
        val url = "https://ssl.ptlogin2.qq.com/ptqrshow" +
            "?appid=" + APPID +
            "&e=2&l=M&s=3&d=72&v=4" +
            "&t=" + Random.nextDouble() +
            "&daid=383&pt_3rd_aid=" + THIRD_AID
        QqClient.get(url, mapOf("Referer" to REFERER)).use { resp ->
            val body = resp.body.bytes()
            var sig = ""
            for (h in resp.headers("Set-Cookie")) {
                val i = h.indexOf("qrsig=")
                if (i >= 0) sig = h.substring(i + 6).substringBefore(';')
            }
            if (sig.isEmpty()) throw QqError("未拿到 qrsig，二维码无效")
            qrsig = sig
            return Qr(body, sig)
        }
    }

    fun poll(): State {
        val token = QqClient.hash33(qrsig)
        val url = "https://ssl.ptlogin2.qq.com/ptqrlogin" +
            "?u1=" + enc("https://y.qq.com/portal/wx_redirect.html?login_type=1&surl=https://y.qq.com/") +
            "&ptqrtoken=" + token +
            "&ptredirect=0&h=1&t=1&g=1&from_ui=1&ptlang=2052" +
            "&action=0-0-" + System.currentTimeMillis() +
            "&js_ver=20102616&js_type=1&pt_uistyle=40" +
            "&aid=" + APPID + "&daid=383&pt_3rd_aid=" + THIRD_AID + "&has_onekey=1"
        val (code0, text) = QqClient.get(url, mapOf("Referer" to REFERER)).use { resp ->
            resp.code to resp.body.string()
        }
        if (code0 != 200 || text.isEmpty()) {
            // 实测：境外 IP / VPN 下 ptqrlogin 会直接回 403 空响应，扫码永远“没反应”
            Diag.log("login", "ptqrlogin http=" + code0 + " len=" + text.length)
            throw QqError(
                "扫码接口 HTTP " + code0 + if (code0 == 403) "（可能被 VPN/代理拦截，关掉 VPN 再试）" else "（响应为空）",
            )
        }
        // 与 fpk 一样先取出 ptuiCB(...) 整体，再按单引号切参数：
        // 严格匹配 6 段的正则在昵称带引号、或参数间有空格时会整体失配，
        // 异常被上层吃掉后就会永远停在「已扫码」。
        val body = Regex("""ptuiCB\((.*?)\)""").find(text)?.groupValues?.get(1)
            ?: run {
                // 原始响应落盘，线上才看得到 QQ 到底回了什么
                Diag.log("login", "poll raw(" + text.length + "): " + text.take(240).replace("\n", " "))
                throw QqError("无法解析扫码状态")
            }
        val args = Regex("""'(.*?)'""").findAll(body).map { it.groupValues[1] }.toList()
        if (args.size < 5) throw QqError("扫码状态参数不完整")
        val code = args[0]
        val redirect = args[2]
        val nick = if (args.size > 5) args[5] else ""
        Diag.log("login", "ptuiCB code=" + code + " args=" + args.size)
        return when (code) {
            "0" -> try {
                State.LoggedIn(authorize(redirect, nick))
            } catch (e: Exception) {
                Diag.log("login", "authorize failed: " + e)
                State.Failed(e.message ?: "换取登录态的某一步失败了")
            }
            "1", "67" -> State.Scanned
            "2", "65" -> State.Expired
            "3" -> State.Cancelled
            "66" -> State.Waiting
            else -> State.Waiting
        }
    }

    /**
     * QQ 扫码成功后走网页版真实链路：ptuiCB 给的跳转会带到
     * y.qq.com/portal/wx_redirect.html?...&code=xxx，这个 code 直接喂给
     * music.login.LoginServer/Login（与微信同一条，tmeLoginType=2）。
     * 之前走 graph.qq.com 的 oauth 需要 p_skey，那一跳很容易 302 但不下发 cookie。
     */
    private fun authorize(redirect: String, nick: String): Session {
        if (redirect.isEmpty()) throw QqError("授权跳转地址为空")
        var code = ""
        var finalUrl = ""
        runCatching {
            QqClient.getAnonymous(redirect, mapOf("Referer" to REFERER), followRedirects = true).use { resp ->
                finalUrl = resp.request.url.toString()
                val i = finalUrl.indexOf("code=")
                if (i >= 0) code = finalUrl.substring(i + 5).substringBefore('&')
            }
        }
        Diag.log("login", "authorize redirect=" + redirect.take(160) + " final=" + finalUrl.take(160) + " code=" + code.take(20))
        if (code.isEmpty()) {
            // 兜底：y.qq.com 登录后可能直接把 qm_keyst 下发到 cookie 里
            val key = QqClient.cookie("qm_keyst") ?: QqClient.cookie("qqmusic_key")
            val uin = QqClient.cookie("uin").orEmpty().removePrefix("o")
            if (!key.isNullOrEmpty() && uin.isNotEmpty()) return Session(uin, key, nick)
            throw QqError("扫码确认后没有拿到 code（当前跳转：" + finalUrl.take(80) + "）")
        }
        // 换 key 的接口与上游 _authorize_qq_qr 一致：QQConnectLogin/QQLogin（只传 code）。
        val data = QqClient.cgi(
            "QQConnectLogin.LoginServer",
            "QQLogin",
            JSONObject().put("code", code),
            mapOf("tmeLoginType" to "2"),
        )
        return toSession(data, nick, loginType = 2)
    }


    // ---------------- 微信扫码 ----------------

    class WxQr(val image: ByteArray, val uuid: String)

    fun wxQrShow(): WxQr {
        val url = "https://open.weixin.qq.com/connect/qrconnect" +
            "?appid=wx48db31d50e334801" +
            "&redirect_uri=" + enc("https://y.qq.com/portal/wx_redirect.html?login_type=2&surl=https://y.qq.com/") +
            "&response_type=code&scope=snsapi_login&state=STATE" +
            "&href=" + enc("https://y.qq.com/mediastyle/music_v17/src/css/popup_wechat.css#wechat_redirect")
        val html = QqClient.get(url, mapOf("Referer" to "https://y.qq.com/")).use { it.body.string() }
        // 页面里 uuid 会出现在 ?uuid=xxx 和 /connect/qrcode/xxx 两处，优先按路径取
        val uuid = Regex("""/connect/qrcode/([0-9a-zA-Z_-]{10,})""").find(html)?.groupValues?.get(1)
            ?: Regex("""uuid=([0-9a-zA-Z_-]{10,})""").find(html)?.groupValues?.get(1)
            ?: throw QqError("获取微信 uuid 失败")
        val img = QqClient.get(
            "https://open.weixin.qq.com/connect/qrcode/" + uuid,
            mapOf("Referer" to "https://open.weixin.qq.com/connect/qrconnect"),
        ).use { it.body.bytes() }
        return WxQr(img, uuid)
    }

    fun wxPoll(uuid: String): State {
        val url = "https://lp.open.weixin.qq.com/connect/l/qrconnect?uuid=" + uuid + "&_=" + System.currentTimeMillis()
        val text = QqClient.get(url, mapOf("Referer" to "https://open.weixin.qq.com/")).use { it.body.string() }
        val err = Regex("""wx_errcode\s*=\s*(\d+)""").find(text)?.groupValues?.get(1) ?: return State.Waiting
        val code = Regex("""wx_code\s*=\s*'([^']*)'""").find(text)?.groupValues?.get(1).orEmpty()
        return when (err) {
            "405" -> {
                if (code.isEmpty()) State.Waiting else State.LoggedIn(wxAuthorize(code))
            }
            "404" -> State.Scanned
            "403" -> State.Expired
            else -> State.Waiting
        }
    }

    private fun wxAuthorize(code: String): Session {
        val data = QqClient.cgi(
            "music.login.LoginServer",
            "Login",
            JSONObject().put("code", code).put("strAppid", "wx48db31d50e334801"),
            mapOf("tmeLoginType" to "1"),
        )
        return toSession(data, "微信用户", loginType = 1)
    }

    // ---------------- 手机验证码 ----------------

    sealed class SmsResult {
        data object Ok : SmsResult()
        data class NeedCaptcha(val url: String) : SmsResult()
        data class Fail(val message: String) : SmsResult()
    }

    fun sendSms(phone: String): SmsResult {
        val p = JSONObject().put("tmeAppid", "qqmusic").put("areaCode", "86").put("phoneNo", phone)
        return try {
            QqClient.cgi("music.login.LoginServer", "SendPhoneAuthCode", p, mapOf("tmeLoginMethod" to "3"))
            SmsResult.Ok
        } catch (e: Exception) {
            val msg = e.message.orEmpty()
            val data = (e as? QqError)?.data
            Diag.log("login", "sendSms error: " + msg + " data=" + (data?.toString() ?: ""))
            val url = data?.optString("securityURL").orEmpty()
            when {
                msg.contains("20276") && url.isNotEmpty() -> SmsResult.NeedCaptcha(url)
                msg.contains("20276") -> SmsResult.Fail("需要滑块验证，但接口没返回验证地址，稍后再试")
                msg.contains("100001") -> SmsResult.Fail("发送太频繁，过几分钟再试")
                else -> SmsResult.Fail("发送失败：" + msg)
            }
        }
    }

    sealed class LoginResult {
        data class Ok(val session: Session) : LoginResult()
        data class NeedCaptcha(val url: String) : LoginResult()
        data class Fail(val message: String) : LoginResult()
    }

    fun smsLogin(phone: String, code: String): LoginResult {
        val p = JSONObject().put("code", code).put("loginMode", 1).put("phoneNo", phone)
        return try {
            val data = QqClient.cgi(
                "music.login.LoginServer",
                "Login",
                p,
                mapOf("tmeLoginMethod" to "3", "tmeLoginType" to "0"),
            )
            LoginResult.Ok(toSession(data, "手机用户", loginType = 0))
        } catch (e: Exception) {
            val msg = e.message.orEmpty()
            val data = (e as? QqError)?.data
            Diag.log("login", "smsLogin error: " + msg + " data=" + (data?.toString() ?: ""))
            val url = data?.optString("securityURL").orEmpty()
            when {
                msg.contains("20274") && url.isNotEmpty() -> LoginResult.NeedCaptcha(url)
                // 上游错误码表：20274 = 账号绑定缺失（没绑微信/QQ/邮箱，腾讯不允许直接登录）
                msg.contains("20274") -> LoginResult.Fail(
                    "这个手机号账号缺少绑定（未绑定微信/QQ/邮箱），请用微信扫码登录，" +
                        "或先在官方 App 里完成绑定后再试",
                )
                msg.contains("20271") -> LoginResult.Fail("验证码错误，请重新输入")
                msg.contains("20272") -> LoginResult.Fail("账号绑定异常，请去官方 App 检查")
                msg.contains("104604") -> LoginResult.Fail("登录太频繁，过几分钟再试")
                else -> LoginResult.Fail("登录失败：" + msg)
            }
        }
    }

    private fun toSession(data: JSONObject, fallbackNick: String, loginType: Int = 1): Session {
        val musicid = pick(data, "musicid", "musicId", "uin") ?: throw QqError("登录返回缺少 musicid")
        val musickey = pick(data, "musickey", "musicKey", "qm_keyst") ?: throw QqError("登录返回缺少 musickey")
        return Session(
            uin = musicid,
            musickey = musickey,
            nickname = fallbackNick,
            encryptUin = pick(data, "encryptUin", "encrypt_uin", "encryptuin").orEmpty(),
            refreshKey = pick(data, "refresh_key", "refreshKey").orEmpty(),
            refreshToken = pick(data, "refresh_token", "refreshToken").orEmpty(),
            accessToken = pick(data, "access_token", "accessToken").orEmpty(),
            openid = pick(data, "openid", "openId", "open_id").orEmpty(),
            unionid = pick(data, "unionid", "unionId").orEmpty(),
            loginType = loginType,
            expireAt = pick(data, "expired_in", "expiredIn", "expired_at")?.toLongOrNull() ?: 0L,
        )
    }

    /**
     * 用登录时保存的 refresh_key / refresh_token 续期。
     * 扫码链路字段不全时返回 null（调用方保持原会话，不强制登出）。
     */
    fun refresh(s: Session): Session? {
        if (s.refreshKey.isEmpty() && s.refreshToken.isEmpty()) return null
        val p = JSONObject()
            .put("openid", s.openid)
            .put("access_token", s.accessToken)
            .put("refresh_token", s.refreshToken)
            .put("expired_in", s.expireAt)
            .put("musicid", s.uin)
            .put("str_musicid", s.uin)
            .put("musickey", s.musickey)
            .put("refresh_key", s.refreshKey)
            .put("unionid", s.unionid)
            .put("loginMode", 2)
        val data = QqClient.cgi(
            "music.login.LoginServer",
            "Login",
            p,
            mapOf("tmeLoginType" to s.loginType.toString()),
            retryAuth = false,
        )
        val fresh = toSession(data, s.nickname, s.loginType)
        return fresh.copy(
            encryptUin = fresh.encryptUin.ifEmpty { s.encryptUin },
            refreshKey = fresh.refreshKey.ifEmpty { s.refreshKey },
            refreshToken = fresh.refreshToken.ifEmpty { s.refreshToken },
            accessToken = fresh.accessToken.ifEmpty { s.accessToken },
            openid = fresh.openid.ifEmpty { s.openid },
            unionid = fresh.unionid.ifEmpty { s.unionid },
        )
    }

    /** 启动/进「我的」时调用：登录态无效就自动续期，成功写回本地。 */
    suspend fun ensureFresh(context: android.content.Context): Boolean =
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            val s = QqClient.session ?: return@withContext false
            if (runCatching { Extras.checkLogin() }.getOrDefault(false)) return@withContext true
            val fresh = runCatching { refresh(s) }.getOrNull() ?: return@withContext false
            Session.save(context, fresh)
            runCatching { Extras.checkLogin() }.getOrDefault(false)
        }

    private fun pick(o: JSONObject, vararg keys: String): String? {
        for (k in keys) {
            val v = o.opt(k)
            if (v != null && v != JSONObject.NULL && v.toString().isNotEmpty() && v.toString() != "0") return v.toString()
        }
        for (nested in listOf("result", "data", "baseInfo", "creds")) {
            val sub = o.optJSONObject(nested) ?: continue
            pick(sub, *keys)?.let { return it }
        }
        return null
    }

    private fun param(query: String, key: String): String? {
        for (pair in query.split('&')) {
            val i = pair.indexOf('=')
            if (i > 0 && pair.substring(0, i) == key) return pair.substring(i + 1)
        }
        return null
    }

    private fun enc(s: String): String = java.net.URLEncoder.encode(s, "UTF-8")
}
