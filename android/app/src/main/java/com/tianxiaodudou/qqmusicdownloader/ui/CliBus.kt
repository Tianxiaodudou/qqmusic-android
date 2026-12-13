package com.tianxiaodudou.qqmusicdownloader.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * 命令行 → UI 的单向通道：`CliBridge` 调 [nav]，`AppRoot` 监听 [navTicket] 后切页，
 * 手机画面跟着命令变化。
 */
object CliBus {

    var navTarget by mutableStateOf("")
        private set

    var navTicket by mutableIntStateOf(0)
        private set

    /** AppRoot 每次切 tab 上报，供 state 命令查询。 */
    var currentTab by mutableStateOf("home")

    /** 命令行要求打开「下载管理」时自增，AppRoot 监听后置 showDownloads = true。 */
    var downloadsTicket by mutableIntStateOf(0)
        private set

    fun openDownloads() {
        downloadsTicket++
    }

    fun nav(to: String) {
        if (to.isBlank()) return
        navTarget = to
        navTicket++
    }
}
