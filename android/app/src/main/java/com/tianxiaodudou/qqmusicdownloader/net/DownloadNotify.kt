package com.tianxiaodudou.qqmusicdownloader.net

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat

/**
 * 下载结果通知：App 在后台时也能看到「下载完成 / 失败」。
 * 前台操作另有 Toast；通知带点击进入 App。
 */
object DownloadNotify {

    private const val CHANNEL_ID = "download_result"
    private var seq = 1000

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        if (nm.getNotificationChannel(CHANNEL_ID) != null) return
        val ch = NotificationChannel(CHANNEL_ID, "下载结果", NotificationManager.IMPORTANCE_DEFAULT)
        ch.description = "歌曲下载完成或失败时提醒"
        runCatching { nm.createNotificationChannel(ch) }
    }

    fun done(context: Context, title: String, detail: String) = post(context, "下载完成：" + title, detail)

    fun failed(context: Context, title: String, reason: String) = post(context, "下载失败：" + title, reason)

    @SuppressLint("MissingPermission")
    private fun post(context: Context, title: String, detail: String) {
        runCatching {
            ensureChannel(context)
            val open = PendingIntent.getActivity(
                context,
                0,
                Intent(context, com.tianxiaodudou.qqmusicdownloader.MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            val n = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.stat_sys_download_done)
                .setContentTitle(title)
                .setContentText(detail)
                .setStyle(NotificationCompat.BigTextStyle().bigText(detail))
                .setAutoCancel(true)
                .setContentIntent(open)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .build()
            // 没给通知权限时系统会直接丢弃，不抛异常，这里也只是兜底
            NotificationManagerCompat.from(context).notify(seq++, n)
        }
    }
}
