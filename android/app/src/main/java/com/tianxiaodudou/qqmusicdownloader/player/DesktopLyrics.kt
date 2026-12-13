package com.tianxiaodudou.qqmusicdownloader.player

import android.content.Context
import androidx.compose.ui.graphics.toArgb
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager

/**
 * 桌面歌词悬浮窗：两行（当前句 + 下一句），同一字号，逐字染色，超长横向滚动。
 * 窗口贴合文字，不允许拖出屏幕。
 */
object DesktopLyrics {

    private const val PREFS = "desktop_lyrics"
    private const val K_X = "x"
    private const val K_Y = "y"

    private var view: LyricView? = null
    private var params: WindowManager.LayoutParams? = null
    private var wm: WindowManager? = null
    private val handler = Handler(Looper.getMainLooper())

    /**
     * 播放页（App 内全屏歌词）打开时临时隐藏：屏幕上已经有同样的大字歌词，
     * 桌面上不用再叠一块。退出播放页自动恢复，不改「桌面歌词」开关本身。
     */
    @Volatile
    var suppressed: Boolean = false
        set(value) {
            field = value
            handler.post { ticker.run() }
        }

    private val ticker = object : Runnable {
        override fun run() {
            val v = view
            if (v != null) {
                // 没在播放、或者正在看 App 内的歌词页时隐藏，避免重复/残影
                if (PlayerController.playing && !suppressed) {
                    v.visibility = View.VISIBLE
                    v.refreshFromPlayer()
                } else {
                    v.visibility = View.GONE
                }
            }
            handler.postDelayed(this, 80)
        }
    }

    fun setEnabled(ctx: Context, on: Boolean) {
        if (on && !Settings.canDrawOverlays(ctx)) return
        if (on) show(ctx) else hide()
    }

    fun isShowing(): Boolean = view != null

    fun refresh(ctx: Context) {
        if (view == null) return
        hide()
        show(ctx)
    }

    private fun show(ctx: Context) {
        if (view != null) return
        val w = ctx.getSystemService(Context.WINDOW_SERVICE) as? WindowManager ?: return
        wm = w
        val prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val v = LyricView(ctx)
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            android.graphics.PixelFormat.TRANSLUCENT,
        )
        lp.gravity = Gravity.TOP or Gravity.START
        lp.x = prefs.getInt(K_X, 0)
        lp.y = prefs.getInt(K_Y, 240)
        if (com.tianxiaodudou.qqmusicdownloader.net.Settings.lyricsClickThrough(ctx)) {
            lp.flags = lp.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        }
        v.attach(w, lp, prefs)
        runCatching { w.addView(v, lp) }.onFailure { return }
        view = v
        params = lp
        v.clampInto(lp)
        runCatching { w.updateViewLayout(v, lp) }
        LyricsRuntime.start()
        handler.post(ticker)
    }

    private fun hide() {
        handler.removeCallbacks(ticker)
        val v = view ?: return
        runCatching { wm?.removeView(v) }
        view = null
        params = null
    }

    /** 桌面歌词绘制：字号 / 行数 / 对齐 / 透明度 / 偏移 / 背景均可自定义。 */
    private class LyricView(ctx: Context) : View(ctx) {

        private val appCtx = ctx
        private val colors = com.tianxiaodudou.qqmusicdownloader.ui.theme.ThemeStore.colors
        private val density = resources.displayMetrics.density
        private val screenW = resources.displayMetrics.widthPixels
        private val screenH = resources.displayMetrics.heightPixels

        private val padH = 6f * density
        private val padV = 4f * density
        private val glow = 4f * density
        private val gap = 2f * density
        private var textSize = 18f * density

        private val framePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = colors.brand.toArgb()
        }

        private val back = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.argb(
                210,
                (colors.surface2.red * 255).toInt(),
                (colors.surface2.green * 255).toInt(),
                (colors.surface2.blue * 255).toInt(),
            )
        }
        private val dimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colors.lyricInactive.toArgb()
            typeface = Typeface.DEFAULT_BOLD
        }
        private val sungPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colors.lyricSung.toArgb()
            typeface = Typeface.DEFAULT_BOLD
        }
        private val nextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colors.textSecondary.toArgb()
            typeface = Typeface.DEFAULT_BOLD
        }
        private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val round = RectF()

        private var line = ""
        private var nextLine = ""
        private var progress = 0f
        private var lineWidth = 0f
        private var nextWidth = 0f
        private var scroll = 0f
        private var lastStep = 0L

        private var words: List<com.tianxiaodudou.qqmusicdownloader.net.LyricApi.Word> = emptyList()
        private var translation = ""
        private var locked = false
        private val gesture = android.view.GestureDetector(
            appCtx,
            object : android.view.GestureDetector.SimpleOnGestureListener() {
                override fun onLongPress(e: MotionEvent) {
                    val settings = com.tianxiaodudou.qqmusicdownloader.net.Settings
                    val next = !settings.lyricsLocked(appCtx)
                    settings.setLyricsLocked(appCtx, next)
                    locked = next
                    android.widget.Toast.makeText(
                        appCtx,
                        if (next) "桌面歌词已锁定位置，长按解锁" else "桌面歌词已解锁",
                        android.widget.Toast.LENGTH_SHORT,
                    ).show()
                }
            },
        )

        private var lines = 2
        private var align = "center"
        private var overall = 1f
        private var offsetMs = 0L
        private var bgShade: android.graphics.Shader? = null
        private var bgBitmap: android.graphics.Bitmap? = null

        private var win: WindowManager? = null
        private var lp: WindowManager.LayoutParams? = null
        private var prefs: android.content.SharedPreferences? = null

        fun attach(wm: WindowManager, params: WindowManager.LayoutParams, p: android.content.SharedPreferences) {
            win = wm
            lp = params
            prefs = p
            applyConfig()
            loadBackground()
        }

        private fun applyConfig() {
            textSize = com.tianxiaodudou.qqmusicdownloader.net.Settings.lyricsSize(appCtx) * density
            dimPaint.textSize = textSize
            sungPaint.textSize = textSize
            nextPaint.textSize = textSize
            lines = com.tianxiaodudou.qqmusicdownloader.net.Settings.lyricsLines(appCtx)
            align = com.tianxiaodudou.qqmusicdownloader.net.Settings.lyricsAlign(appCtx)
            overall = com.tianxiaodudou.qqmusicdownloader.net.Settings.lyricsAlpha(appCtx) / 100f
            offsetMs = com.tianxiaodudou.qqmusicdownloader.net.Settings.lyricsOffset(appCtx).toLong()
            locked = com.tianxiaodudou.qqmusicdownloader.net.Settings.lyricsLocked(appCtx)
        }

        /** 背景图/渐变（跟随背景设置的「桌面歌词」页）。 */
        private fun loadBackground() {
            bgShade = null
            bgBitmap = null
            val settings = com.tianxiaodudou.qqmusicdownloader.net.Settings
            when (settings.bgMode(appCtx, "lyrics")) {
                "preset" -> {
                    val preset = com.tianxiaodudou.qqmusicdownloader.ui.BgPresets.list
                        .firstOrNull { it.id == settings.bgPreset(appCtx, "lyrics") }
                        ?: com.tianxiaodudou.qqmusicdownloader.ui.BgPresets.list.first()
                    val colorsArray = preset.colors.map { android.graphics.Color.parseColor(String.format("#%08X", it)) }.toIntArray()
                    bgShade = android.graphics.LinearGradient(
                        0f, 0f, screenW.toFloat(), (textSize * 2 + gap + padV * 2).coerceAtLeast(1f), colorsArray, null,
                        android.graphics.Shader.TileMode.CLAMP,
                    )
                }
                "image" -> {
                    val uri = settings.bgUri(appCtx, "lyrics")
                    if (uri.isNotEmpty()) {
                        runCatching {
                            appCtx.contentResolver.openInputStream(android.net.Uri.parse(uri))?.use { input ->
                                bgBitmap = android.graphics.BitmapFactory.decodeStream(input)
                            }
                        }
                        bgBitmap?.let {
                            bgShade = android.graphics.BitmapShader(it, android.graphics.Shader.TileMode.CLAMP, android.graphics.Shader.TileMode.CLAMP)
                        }
                    }
                }
            }
        }

        private val maxTextWidth: Float get() = (screenW - (padH + glow) * 2 - 16f * density)

        /** 直接按播放进度算当前句/下一句，避免两层 ticker 叠加造成换行延迟。 */
        fun refreshFromPlayer() {
            applyConfig()
            val cur = LyricsRuntime.lines
            if (cur.isEmpty()) {
                applyText("", "", "", emptyList(), 0f)
                return
            }
            val t = PlayerController.positionNow() + offsetMs
            var i = -1
            for (k in cur.indices) {
                val startAt = cur[k].words.firstOrNull()?.startMs?.toLong() ?: cur[k].timeMs.toLong()
                if (startAt <= t) i = k else break
            }
            if (i < 0) {
                applyText("", if (lines > 1) cur[0].text else "", "", emptyList(), 0f)
                return
            }
            val lineObj = cur[i]
            val nextStart = cur.getOrNull(i + 1)?.words?.firstOrNull()?.startMs?.toLong()
                ?: cur.getOrNull(i + 1)?.timeMs?.toLong()
                ?: (lineObj.timeMs + 5000L)
            val nextText = if (lines > 1) cur.getOrNull(i + 1)?.text.orEmpty() else ""
            applyText(lineObj.text, nextText, lineObj.translation, lineObj.words, progressOf(lineObj, t, nextStart))
        }

        private fun progressOf(lineObj: com.tianxiaodudou.qqmusicdownloader.net.LyricApi.Line, t: Long, nextStart: Long): Float {
            val total = lineObj.words.sumOf { it.text.length }
            if (total == 0) {
                val s = lineObj.timeMs.toLong()
                val e = maxOf(nextStart, s + 2000L)
                return ((t - s).toFloat() / (e - s)).coerceIn(0f, 1f)
            }
            var sung = 0f
            for (w in lineObj.words) {
                val s = w.startMs.toLong()
                val e = s + w.durMs
                if (t >= e) sung += w.text.length
                else if (t > s) {
                    sung += w.text.length * ((t - s).toFloat() / w.durMs.coerceAtLeast(1))
                    break
                } else break
            }
            return (sung / total).coerceIn(0f, 1f)
        }

        private fun applyText(
            current: String,
            next: String,
            tran: String = "",
            wordList: List<com.tianxiaodudou.qqmusicdownloader.net.LyricApi.Word> = emptyList(),
            p: Float = 0f,
        ) {
            val changed = current != line || next != nextLine || tran != translation
            if (!changed && kotlin.math.abs(p - progress) < 0.003f) return
            if (changed) {
                line = current
                nextLine = next
                translation = tran
                words = wordList
                scroll = 0f
                lineWidth = dimPaint.measureText(line)
                nextWidth = nextPaint.measureText(nextLine)
                requestLayout()
            }
            progress = p
            invalidate()
        }

        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            val lineCount = if (lines > 1) 2 else 1
            val widest = if (lineCount > 1) maxOf(lineWidth, nextWidth) else lineWidth
            val w = (minOf(widest, maxTextWidth) + (padH + glow) * 2)
                .toInt().coerceAtLeast((24 * density).toInt())
            val h = (textSize * lineCount + (if (lineCount > 1) gap else 0f) + (padV + glow) * 2).toInt()
            setMeasuredDimension(w, h)
        }

        fun clampInto(p: WindowManager.LayoutParams) {
            val w = measuredWidth.takeIf { it > 0 } ?: (maxTextWidth + (padH + glow) * 2).toInt()
            val lineCount = if (lines > 1) 2 else 1
            val h = measuredHeight.takeIf { it > 0 } ?: (textSize * lineCount + (padV + glow) * 2).toInt()
            p.x = p.x.coerceIn(0, (screenW - w).coerceAtLeast(0))
            p.y = p.y.coerceIn(0, (screenH - h).coerceAtLeast(0))
        }

        private fun stepScroll() {
            if (lineWidth <= maxTextWidth) return
            val now = System.currentTimeMillis()
            if (now - lastStep < 33) return
            lastStep = now
            scroll += 1.4f * density
            val overflow = lineWidth - maxTextWidth
            if (scroll > overflow + 20f * density) scroll = 0f
        }

        override fun onDraw(canvas: Canvas) {
            val inset = glow * 0.6f
            round.set(inset, inset, width - inset, height - inset)
            val radius = 9f * density

            // 背景：跟随主题（半透明卡片）/ 内置渐变 / 本地图片
            val settings = com.tianxiaodudou.qqmusicdownloader.net.Settings
            val bgAlpha = settings.bgAlpha(appCtx, "lyrics") / 100f
            val bgMode = settings.bgMode(appCtx, "lyrics")
            if (bgMode != "theme" && bgShade != null) {
                bgPaint.shader = bgShade
                bgPaint.alpha = (255 * bgAlpha * overall).toInt()
                canvas.drawRoundRect(round, radius, radius, bgPaint)
            } else {
                back.alpha = (255 * overall).toInt()
                canvas.drawRoundRect(round, radius, radius, back)
            }

            // 荧光描边
            val glowLayers = arrayOf(3.2f to 40, 2.2f to 80, 1.3f to 140)
            for ((w, a) in glowLayers) {
                framePaint.strokeWidth = w * density
                framePaint.alpha = (a * overall).toInt()
                canvas.drawRoundRect(round, radius, radius, framePaint)
            }
            framePaint.strokeWidth = 1.1f * density
            framePaint.alpha = (235 * overall).toInt()
            canvas.drawRoundRect(round, radius, radius, framePaint)

            val leftBase = padH + glow
            val lineCount = if (lines > 1) 2 else 1
            val baseline1 = glow + padV + textSize * 0.92f
            val baseline2 = baseline1 + gap + textSize * 0.95f

            val shown = line.ifEmpty { "桌面歌词 · 等待播放" }
            val overflow = lineWidth > maxTextWidth
            stepScroll()
            val offset = if (overflow) scroll else 0f

            fun xFor(paint: Paint, text: String): Float = when {
                overflow -> leftBase - offset
                align == "left" -> leftBase
                align == "right" -> width - leftBase - paint.measureText(text)
                else -> (width - paint.measureText(text)) / 2f
            }

            canvas.save()
            canvas.clipRect(0f, 0f, width.toFloat(), height.toFloat())
            val x1 = xFor(dimPaint, shown)
            dimPaint.alpha = (255 * overall).toInt()
            val nowMs = PlayerController.positionNow() + offsetMs
            if (words.isNotEmpty() && line.isNotEmpty()) {
                // 真正的逐字高亮：按每个字的起止时间着色
                var x = x1
                for (w in words) {
                    val wStart = w.startMs.toLong()
                    val wEnd = wStart + w.durMs
                    canvas.drawText(w.text, x, baseline1, dimPaint)
                    val frac = when {
                        nowMs >= wEnd -> 1f
                        nowMs <= wStart -> 0f
                        else -> ((nowMs - wStart).toFloat() / w.durMs.coerceAtLeast(1)).coerceIn(0f, 1f)
                    }
                    if (frac > 0f) {
                        canvas.save()
                        canvas.clipRect(x, 0f, x + dimPaint.measureText(w.text) * frac, height.toFloat())
                        sungPaint.alpha = (255 * overall).toInt()
                        canvas.drawText(w.text, x, baseline1, sungPaint)
                        canvas.restore()
                    }
                    x += dimPaint.measureText(w.text)
                }
            } else {
                canvas.drawText(shown, x1, baseline1, dimPaint)
                if (line.isNotEmpty() && progress > 0f) {
                    canvas.save()
                    canvas.clipRect(x1, 0f, x1 + lineWidth * progress, height.toFloat())
                    sungPaint.alpha = (255 * overall).toInt()
                    canvas.drawText(shown, x1, baseline1, sungPaint)
                    canvas.restore()
                }
            }
            if (lineCount > 1) {
                // 有翻译显示翻译，没有就显示下一句
                val sub = translation.ifEmpty { nextLine }
                if (sub.isNotEmpty()) {
                    nextPaint.alpha = (255 * overall).toInt()
                    canvas.drawText(sub, xFor(nextPaint, sub), baseline2, nextPaint)
                }
            }
            canvas.restore()
            if (overflow) postInvalidateOnAnimation()
        }

        override fun onTouchEvent(event: MotionEvent): Boolean {
            gesture.onTouchEvent(event)
            if (locked) return true
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    downX = event.rawX
                    downY = event.rawY
                    return true
                }
                MotionEvent.ACTION_MOVE -> {
                    val p = lp ?: return false
                    p.x += (event.rawX - downX).toInt()
                    p.y += (event.rawY - downY).toInt()
                    downX = event.rawX
                    downY = event.rawY
                    clampInto(p)
                    runCatching { win?.updateViewLayout(this, p) }
                    return true
                }
                MotionEvent.ACTION_UP -> {
                    clampInto(lp ?: return true)
                    prefs?.edit()?.putInt("x", lp?.x ?: 0)?.putInt("y", lp?.y ?: 0)?.apply()
                    return true
                }
            }
            return super.onTouchEvent(event)
        }

        private var downX = 0f
        private var downY = 0f
    }
}
