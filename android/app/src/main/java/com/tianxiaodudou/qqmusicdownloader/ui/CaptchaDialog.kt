package com.tianxiaodudou.qqmusicdownloader.ui

import android.annotation.SuppressLint
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.tianxiaodudou.qqmusicdownloader.ui.theme.AppTheme

/**
 * 腾讯半屏滑块验证（securityURL，halfScreen=true）。
 * 只显示验证那一小块，不是整个网页登录页；用户滑完点「继续」后由调用方重新发验证码。
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun CaptchaDialog(url: String, onDone: () -> Unit, onDismiss: () -> Unit) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Column(
            Modifier
                .fillMaxWidth(0.92f)
                .clip(AppTheme.shapes.cardLarge)
                .background(AppTheme.colors.surface1)
                .padding(AppTheme.dimens.spacingMd),
        ) {
            Text(
                "安全验证",
                color = AppTheme.colors.textPrimary,
                fontSize = AppTheme.typography.title.fontSize,
            )
            Spacer(Modifier.height(AppTheme.dimens.spacingXs))
            Text(
                "滑动完成验证后点下面的「继续」",
                color = AppTheme.colors.textSecondary,
                fontSize = AppTheme.typography.caption.fontSize,
            )
            Spacer(Modifier.height(AppTheme.dimens.spacingSm))
            AndroidView(
                factory = { ctx ->
                    WebView(ctx).apply {
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.userAgentString =
                            "Mozilla/5.0 (Linux; Android 13; Pixel 7) AppleWebKit/537.36 " +
                                "(KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36"
                        webViewClient = WebViewClient()
                        loadUrl(url)
                    }
                },
                modifier = Modifier.fillMaxWidth().height(AppTheme.dimens.qrBox),
            )
            Spacer(Modifier.height(AppTheme.dimens.spacingSm))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                AppTextButton(text = "取消", onClick = onDismiss)
                AppTextButton(text = "继续", onClick = onDone)
            }
        }
    }
}
