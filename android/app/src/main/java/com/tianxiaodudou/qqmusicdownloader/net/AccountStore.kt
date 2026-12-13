package com.tianxiaodudou.qqmusicdownloader.net

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * 已登录的多个账号（未过期的都留着，切换账号/退出登录都不会删）。
 * 过期的账号在点击校验失败或启动校验失败时直接移除。
 */
object AccountStore {

    private const val PREFS = "login_accounts"
    private const val KEY = "list"

    fun list(ctx: Context): List<Session> {
        val raw = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, "[]") ?: "[]"
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                arr.optJSONObject(i)?.let { fromJson(it) }
            }.filter { it.uin.isNotEmpty() && it.musickey.isNotEmpty() }
        }.getOrDefault(emptyList())
    }

    /** 新增/更新（按 uin 去重） */
    fun upsert(ctx: Context, s: Session) {
        val all = list(ctx).toMutableList()
        all.removeAll { it.uin == s.uin }
        all.add(0, s) // 最近登录的排前面
        save(ctx, all)
    }

    fun remove(ctx: Context, uin: String) {
        val all = list(ctx).filterNot { it.uin == uin }
        save(ctx, all)
    }

    private fun save(ctx: Context, list: List<Session>) {
        val arr = JSONArray()
        list.forEach { arr.put(toJson(it)) }
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, arr.toString()).apply()
    }

    private fun toJson(s: Session): JSONObject = JSONObject()
        .put("uin", s.uin)
        .put("musickey", s.musickey)
        .put("nickname", s.nickname)
        .put("encryptUin", s.encryptUin)
        .put("refreshKey", s.refreshKey)
        .put("refreshToken", s.refreshToken)
        .put("accessToken", s.accessToken)
        .put("openid", s.openid)
        .put("unionid", s.unionid)
        .put("loginType", s.loginType)
        .put("expireAt", s.expireAt)

    private fun fromJson(o: JSONObject): Session = Session(
        uin = o.optString("uin"),
        musickey = o.optString("musickey"),
        nickname = o.optString("nickname"),
        encryptUin = o.optString("encryptUin"),
        refreshKey = o.optString("refreshKey"),
        refreshToken = o.optString("refreshToken"),
        accessToken = o.optString("accessToken"),
        openid = o.optString("openid"),
        unionid = o.optString("unionid"),
        loginType = o.optInt("loginType", 1),
        expireAt = o.optLong("expireAt", 0L),
    )
}
