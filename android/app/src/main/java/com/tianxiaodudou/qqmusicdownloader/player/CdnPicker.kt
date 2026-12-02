package com.tianxiaodudou.qqmusicdownloader.player

import com.tianxiaodudou.qqmusicdownloader.net.CdnRouter

/**
 * 兼容层：早期这里自己用 256KB×4 做同步测速，慢网下光探测就要好几秒。
 * 现在节点选择统一交给 [CdnRouter]（dispatch sip + 32KB 小探测 + 后台刷新），这里只做转发。
 */
object CdnPicker {

    fun hostOf(base: String): String = CdnRouter.hostOf(base)

    fun urlOf(base: String, raw: String): String =
        if (raw.startsWith("http")) raw else base.trimEnd('/') + "/" + raw.trimStart('/')

    /** sips 是 vkey 响应里带的节点，raw 是 purl；返回拼好的直链。 */
    fun pick(sips: List<String>, raw: String, fallback: String): String {
        if (raw.isEmpty()) return fallback
        return CdnRouter.urlFor(raw, sips, preferFastest = false)
    }
}
