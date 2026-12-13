package com.tianxiaodudou.qqmusicdownloader.ui

import android.graphics.BitmapFactory
import com.tianxiaodudou.qqmusicdownloader.ui.theme.AppTheme
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tianxiaodudou.qqmusicdownloader.net.LoginApi
import com.tianxiaodudou.qqmusicdownloader.net.Session
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class LoginMode(val label: String) { WX("微信扫码"), SMS("手机验证码") }

@Composable
fun LoginScreen(onLoggedIn: (Session) -> Unit, onCancel: (() -> Unit)? = null) {
    // QQ 扫码接口（ptqrlogin）现在稳定返回 403，入口已移除
    var mode by remember { mutableStateOf(LoginMode.WX) }
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()

    fun pick(s: Session) {
        scope.launch {
            val old = com.tianxiaodudou.qqmusicdownloader.net.QqClient.session
            Session.save(context, s)
            val ok = withContext(Dispatchers.IO) {
                runCatching { LoginApi.ensureFresh(context) }.getOrDefault(false)
            }
            if (ok) {
                onLoggedIn(s)
            } else {
                // 过期账号直接删掉
                com.tianxiaodudou.qqmusicdownloader.net.AccountStore.remove(context, s.uin)
                if (old != null) Session.save(context, old) else Session.clear(context)
                android.widget.Toast.makeText(context, "该账号登录已过期，请重新扫码", android.widget.Toast.LENGTH_SHORT).show()
            }
        }
    }

    Column(
        modifier = Modifier.fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(AppTheme.dimens.spacingXl)
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Top,
    ) {
        if (onCancel != null) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Start) {
                AppTextButton(text = "← 返回", onClick = onCancel)
            }
        }
        Text("QQ音乐下载器", fontSize = AppTheme.typography.pageTitle.fontSize, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onBackground)
        Spacer(Modifier.height(AppTheme.dimens.spacingXs))
        Text("登录 QQ 音乐账号", color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(AppTheme.dimens.pagePadding))
        SavedAccounts(onPick = { pick(it) })
        Row(horizontalArrangement = Arrangement.spacedBy(AppTheme.dimens.spacingSm)) {
            LoginMode.entries.forEach { m ->
                FilterChip(selected = mode == m, onClick = { mode = m }, label = { Text(m.label) })
            }
        }
        Spacer(Modifier.height(AppTheme.dimens.spacing18))
        when (mode) {
            LoginMode.WX -> QrBlock(onLoggedIn, wechat = true)
            LoginMode.SMS -> SmsBlock(onLoggedIn)
        }
    }
}

/** 已登录账号列表：点一下直接切过去，过期的点开时自动删掉。 */
@Composable
private fun SavedAccounts(onPick: (Session) -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var accounts by remember { mutableStateOf<List<Session>>(emptyList()) }
    LaunchedEffect(Unit) {
        accounts = com.tianxiaodudou.qqmusicdownloader.net.AccountStore.list(context)
    }
    if (accounts.isEmpty()) return
    Column(
        Modifier.fillMaxWidth().padding(bottom = AppTheme.dimens.spacing18),
        verticalArrangement = Arrangement.spacedBy(AppTheme.dimens.spacingSm),
    ) {
        Text("已登录账号", color = AppTheme.colors.textSecondary, fontSize = AppTheme.typography.bodySmall.fontSize)
        accounts.forEach { s ->
            var profile by remember(s.uin) {
                mutableStateOf<com.tianxiaodudou.qqmusicdownloader.net.UserApi.Profile?>(null)
            }
            LaunchedEffect(s.uin) {
                profile = withContext(Dispatchers.IO) {
                    com.tianxiaodudou.qqmusicdownloader.net.UserApi.fetchFor(context, s)
                }
            }
            Row(
                Modifier.fillMaxWidth()
                    .clip(AppTheme.shapes.cardSmall)
                    .background(AppTheme.colors.surface1)
                    .clickable { onPick(s) }
                    .padding(AppTheme.dimens.spacingSm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val avatarUrl = profile?.avatar?.takeIf { it.isNotEmpty() }
                    ?: com.tianxiaodudou.qqmusicdownloader.net.UserApi.avatarOf(s.uin)
                coil3.compose.AsyncImage(
                    model = avatarUrl,
                    contentDescription = null,
                    modifier = Modifier.size(AppTheme.dimens.coverSm)
                        .clip(androidx.compose.foundation.shape.CircleShape)
                        .background(AppTheme.colors.coverPlaceholder),
                )
                Spacer(Modifier.width(AppTheme.dimens.spacingSm))
                Column(Modifier.weight(1f)) {
                    val displayName = profile?.nickname?.takeIf { it.isNotBlank() }
                        ?: s.nickname.ifEmpty { "QQ用户" }
                    Text(
                        displayName,
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        color = AppTheme.colors.textPrimary,
                        fontSize = AppTheme.typography.body.fontSize,
                    )
                    val vip = profile?.let { p ->
                        (p.vipLabel.ifEmpty { "未开通" }) + if (p.vipLevel > 0) " Lv." + p.vipLevel else ""
                    } ?: ""
                    Text(
                        loginLabel(s.loginType) + " · " + maskUin(s.uin) + if (vip.isNotEmpty()) " · " + vip else "",
                        color = AppTheme.colors.textSecondary,
                        fontSize = AppTheme.typography.caption.fontSize,
                    )
                }
            }
        }
    }
}

private fun loginLabel(t: Int): String = when (t) {
    2 -> "QQ 登录"
    1 -> "微信登录"
    else -> "手机号登录"
}

private fun maskUin(uin: String): String =
    if (uin.length <= 6) uin else uin.take(4) + "***" + uin.takeLast(2)

@Composable
private fun QrBlock(onLoggedIn: (Session) -> Unit, wechat: Boolean) {
    var image by remember { mutableStateOf<ImageBitmap?>(null) }
    var status by remember { mutableStateOf("正在获取二维码…") }
    var reload by remember { mutableIntStateOf(0) }

    LaunchedEffect(reload, wechat) {
        image = null
        status = "正在获取二维码…"
        var uuid = ""
        val bytes = withContext(Dispatchers.IO) {
            runCatching {
                if (wechat) {
                    val q = LoginApi.wxQrShow()
                    uuid = q.uuid
                    q.image
                } else {
                    LoginApi.qrShow().image
                }
            }.getOrNull()
        }
        if (bytes == null) {
            status = "二维码获取失败，检查网络后重试"
            return@LaunchedEffect
        }
        image = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
        status = if (wechat) "打开微信扫一扫" else "打开手机 QQ 扫一扫"
        var failures = 0
        while (true) {
            delay(2000)
            var errText = ""
            val st = withContext(Dispatchers.IO) {
                runCatching { if (wechat) LoginApi.wxPoll(uuid) else LoginApi.poll() }
                    .onFailure {
                        errText = it.message ?: it.toString()
                        com.tianxiaodudou.qqmusicdownloader.net.Diag.log("login", "poll error: " + errText)
                    }
                    .getOrNull()
            }
            when (st) {
                null -> {
                    failures += 1
                    // 之前异常被静默吞掉，界面就一直停在“已扫码”什么都不动
                    if (failures >= 2 && errText.isNotEmpty()) {
                        status = "登录状态查询失败：" + errText.take(80)
                    }
                }
                is LoginApi.State.LoggedIn -> {
                    onLoggedIn(st.session)
                    return@LaunchedEffect
                }
                is LoginApi.State.Scanned -> status = "已扫码，请在手机上确认"
                is LoginApi.State.Expired -> {
                    status = "二维码已过期，正在刷新…"
                    reload += 1
                    return@LaunchedEffect
                }
                is LoginApi.State.Cancelled -> {
                    status = "已取消，点下面重新获取"
                    return@LaunchedEffect
                }
                is LoginApi.State.Failed -> {
                    com.tianxiaodudou.qqmusicdownloader.net.Diag.log("login", "state failed: " + st.message)
                    status = "登录失败：" + st.message
                    return@LaunchedEffect
                }
                else -> Unit
            }
        }
    }

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier.size(AppTheme.dimens.qrBox).clip(AppTheme.shapes.cardMedium).background(Color.White),
            contentAlignment = Alignment.Center,
        ) {
            val bmp = image
            if (bmp != null) Image(bitmap = bmp, contentDescription = "二维码", modifier = Modifier.size(AppTheme.dimens.qrSize))
            else Text("…", color = AppTheme.colors.textSecondary)
        }
        Spacer(Modifier.height(AppTheme.dimens.spacingMd))
        Text(status, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(AppTheme.dimens.spacingMd))
        AppSecondaryButton(onClick = { reload += 1 }) { Text("重新获取二维码") }
    }
}

@Composable
private fun SmsBlock(onLoggedIn: (Session) -> Unit) {
    var phone by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var captchaUrl by remember { mutableStateOf<String?>(null) }
    var countdown by remember { mutableIntStateOf(0) }
    var pendingLogin by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(countdown) {
        if (countdown > 0) {
            delay(1000)
            countdown -= 1
        }
    }

    fun sendCode() {
        if (busy) return
        busy = true
        scope.launch {
            val r = withContext(Dispatchers.IO) { LoginApi.sendSms(phone) }
            busy = false
            when (r) {
                is LoginApi.SmsResult.Ok -> {
                    status = "验证码已发送"
                    countdown = 60
                }
                is LoginApi.SmsResult.NeedCaptcha -> {
                    captchaUrl = r.url
                    pendingLogin = false
                    status = "请先完成滑块验证"
                }
                is LoginApi.SmsResult.Fail -> status = r.message
            }
        }
    }

    fun doLogin() {
        if (busy) return
        busy = true
        scope.launch {
            when (val r = withContext(Dispatchers.IO) { LoginApi.smsLogin(phone, code) }) {
                is LoginApi.LoginResult.Ok -> onLoggedIn(r.session)
                is LoginApi.LoginResult.NeedCaptcha -> {
                    captchaUrl = r.url
                    pendingLogin = true
                    status = "请先完成安全验证"
                }
                is LoginApi.LoginResult.Fail -> status = r.message
            }
            busy = false
        }
    }

    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
        AppInput(
            value = phone,
            onValueChange = { phone = it.filter { c -> c.isDigit() }.take(11) },
            singleLine = true,
            label = "手机号",
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(AppTheme.dimens.spacing10))
        AppSecondaryButton(
            enabled = !busy && phone.length >= 11 && countdown == 0,
            onClick = { sendCode() },
        ) { Text(if (countdown > 0) "重新发送(" + countdown + "s)" else "发送验证码") }
        Spacer(Modifier.height(AppTheme.dimens.spacing10))
        AppInput(
            value = code,
            onValueChange = { code = it.filter { c -> c.isDigit() }.take(6) },
            singleLine = true,
            label = "验证码",
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(AppTheme.dimens.spacing14))
        AppPrimaryButton(
            enabled = !busy && phone.length >= 11 && code.length >= 4,
            onClick = { doLogin() },
        ) { Text("登录") }
        if (status.isNotEmpty()) {
            Spacer(Modifier.height(AppTheme.dimens.spacing10))
            Text(status, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = AppTheme.typography.bodySmall.fontSize)
        }
    }

    captchaUrl?.let { url ->
        CaptchaDialog(
            url = url,
            onDone = {
                captchaUrl = null
                if (pendingLogin) doLogin() else sendCode()
            },
            onDismiss = { captchaUrl = null },
        )
    }
}
