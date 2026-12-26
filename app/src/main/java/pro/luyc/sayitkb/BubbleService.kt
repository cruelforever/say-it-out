package pro.luyc.sayitkb

import android.animation.ValueAnimator
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import kotlin.math.abs

/**
 * 浮動麥克風泡泡：在任何 app 上點一下開始錄音、再點一下送出，不用切換輸入法。
 * 以「麥克風」類型的前景服務執行（一定要從設定頁啟動，Android 才允許背景使用麥克風）。
 * 送字：有開「自動填入」就直接填進輸入框，否則放進剪貼簿。
 */
class BubbleService : Service() {

    private lateinit var prefs: Prefs
    private lateinit var wm: WindowManager
    private val main = Handler(Looper.getMainLooper())
    private val worker: ExecutorService = Executors.newSingleThreadExecutor()
    private val recorder by lazy { AudioRecorder(this) }

    private var bubble: ImageView? = null
    private var params: WindowManager.LayoutParams? = null
    private var busy = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        prefs = Prefs(this)
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (intent?.action == ACTION_STYLE) {
            bubble?.alpha = prefs.bubbleAlpha / 100f
            if (bubble != null) {
                updateVisibility()
                return START_NOT_STICKY
            }
        }
        try {
            val n = buildNotification()
            if (Build.VERSION.SDK_INT >= 30) {
                startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
            } else {
                startForeground(NOTIF_ID, n)
            }
        } catch (e: Exception) {
            toast("泡泡啟動失敗：${e.message ?: e.javaClass.simpleName}")
            stopSelf()
            return START_NOT_STICKY
        }
        if (bubble == null) addBubble()
        InsertService.keyboardListener = { top -> main.post { onKeyboardChanged(top) } }
        main.postDelayed({ onKeyboardChanged(InsertService.keyboardTop) }, 300)
        running = true
        BubbleTileService.refresh(this)
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        running = false
        InsertService.keyboardListener = null
        moveAnim?.cancel()
        BubbleTileService.refresh(this)
        recorder.cancel()
        worker.shutdownNow()
        hideCloseTarget()
        bubble?.let { runCatching { wm.removeView(it) } }
        bubble = null
        super.onDestroy()
    }

    // ---------- 通知 ----------

    private fun buildNotification(): Notification {
        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        if (nm.getNotificationChannel(CHANNEL_ID) == null) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Say It Out 泡泡", NotificationManager.IMPORTANCE_LOW)
            )
        }
        val stopIntent = PendingIntent.getService(
            this, 1,
            Intent(this, BubbleService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val openIntent = PendingIntent.getActivity(
            this, 2,
            Intent(this, SettingsActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle("Say It Out 泡泡運作中")
            .setContentText("點泡泡開始說話，再點一下送出")
            .setContentIntent(openIntent)
            .addAction(Notification.Action.Builder(
                Icon.createWithResource(this, android.R.drawable.ic_menu_close_clear_cancel),
                "關閉泡泡", stopIntent
            ).build())
            .setOngoing(true)
            .build()
    }

    // ---------- 泡泡 ----------

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun circle(color: Int) = GradientDrawable().apply {
        shape = GradientDrawable.OVAL
        setColor(color)
        setStroke(dp(1), Color.parseColor("#80FFFFFF"))
    }

    private fun setState(color: Int, iconRes: Int) {
        bubble?.background = circle(color)
        bubble?.setImageResource(iconRes)
    }

    private fun addBubble() {
        val size = dp(BUBBLE_DP)
        val metrics = resources.displayMetrics
        val lp = WindowManager.LayoutParams(
            size, size,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            // 不搶焦點：點泡泡時，原本 app 的輸入框仍保持聚焦，鍵盤也不會收起
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = prefs.bubbleX.takeIf { it >= 0 } ?: (metrics.widthPixels - size - dp(8))
            y = prefs.bubbleY.takeIf { it >= 0 } ?: (metrics.heightPixels * 2 / 5)
        }
        val v = ImageView(this).apply {
            setImageResource(R.drawable.ic_bubble_mic)
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            setPadding(dp(12), dp(12), dp(12), dp(12))
            alpha = prefs.bubbleAlpha / 100f
            background = circle(IDLE_COLOR)
            setOnTouchListener(DragOrTap())
        }
        wm.addView(v, lp)
        bubble = v
        params = lp
    }

    // ---------- 拖到下方 ✕ 關閉 ----------

    private var closeTarget: TextView? = null

    private fun screenSize(): Pair<Int, Int> {
        if (Build.VERSION.SDK_INT >= 30) {
            val b = wm.currentWindowMetrics.bounds
            return b.width() to b.height()
        }
        val m = resources.displayMetrics
        return m.widthPixels to m.heightPixels
    }

    private fun showCloseTarget() {
        if (closeTarget != null) return
        val size = dp(CLOSE_DP)
        val lp = WindowManager.LayoutParams(
            size, size,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            y = dp(CLOSE_MARGIN_DP)
        }
        val v = TextView(this).apply {
            text = "✕"
            textSize = 24f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#99000000"))
                setStroke(dp(2), Color.WHITE)
            }
        }
        runCatching { wm.addView(v, lp) }.onSuccess { closeTarget = v }
    }

    private fun hideCloseTarget() {
        closeTarget?.let { runCatching { wm.removeView(it) } }
        closeTarget = null
    }

    /** 手指（以螢幕絕對座標）是否在 ✕ 附近。 */
    private fun overCloseTarget(rawX: Float, rawY: Float): Boolean {
        val (w, h) = screenSize()
        val cx = w / 2f
        val cy = h - dp(CLOSE_MARGIN_DP) - dp(CLOSE_DP) / 2f
        val dx = rawX - cx
        val dy = rawY - cy
        val r = dp(CLOSE_HIT_DP).toFloat()
        return dx * dx + dy * dy <= r * r
    }

    private fun highlightClose(on: Boolean) {
        val v = closeTarget ?: return
        (v.background as? GradientDrawable)?.setColor(
            Color.parseColor(if (on) "#D93025" else "#99000000")
        )
        v.scaleX = if (on) 1.25f else 1f
        v.scaleY = if (on) 1.25f else 1f
    }

    /** 拖曳移動位置；拖到下方 ✕ 放開就關閉；沒有拖曳就當成點擊。 */
    private inner class DragOrTap : View.OnTouchListener {
        private var downX = 0f
        private var downY = 0f
        private var startX = 0
        private var startY = 0
        private var dragging = false

        override fun onTouch(v: View, ev: MotionEvent): Boolean {
            val lp = params ?: return false
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = ev.rawX; downY = ev.rawY
                    startX = lp.x; startY = lp.y
                    dragging = false
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = ev.rawX - downX
                    val dy = ev.rawY - downY
                    if (!dragging && (abs(dx) > dp(8) || abs(dy) > dp(8))) {
                        dragging = true
                        showCloseTarget()
                    }
                    if (dragging) {
                        lp.x = (startX + dx).toInt().coerceAtLeast(0)
                        lp.y = (startY + dy).toInt().coerceAtLeast(0)
                        runCatching { wm.updateViewLayout(v, lp) }
                        highlightClose(overCloseTarget(ev.rawX, ev.rawY))
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    if (dragging) {
                        val close = ev.actionMasked == MotionEvent.ACTION_UP &&
                            overCloseTarget(ev.rawX, ev.rawY)
                        hideCloseTarget()
                        if (close) {
                            toast("泡泡已關閉")
                            stopSelf()
                        } else {
                            prefs.bubbleX = lp.x
                            prefs.bubbleY = lp.y
                            restoreY = null // 使用者自己選的新位置，鍵盤收起時不再回彈
                        }
                    } else if (ev.actionMasked == MotionEvent.ACTION_UP) {
                        onTap()
                    }
                }
            }
            return true
        }
    }

    // ---------- 跟著鍵盤上下移動（需要開啟自動填入） ----------

    private var restoreY: Int? = null
    private var moveAnim: ValueAnimator? = null

    // ---------- 只在鍵盤打開時顯示 ----------

    private var shown = true

    /**
     * 決定泡泡要不要顯示：
     * - 設定關掉、或自動填入沒開（偵測不到鍵盤）→ 一直顯示
     * - 錄音中或處理中 → 一定顯示（不能讓使用者找不到泡泡結束錄音）
     * - 其他時候 → 鍵盤在畫面上才顯示
     */
    private fun updateVisibility() {
        val v = bubble ?: return
        val lp = params ?: return
        val canDetect = InsertService.instance != null
        val want = !prefs.bubbleOnlyWithKeyboard || !canDetect || busy ||
            recorder.isRecording || InsertService.keyboardTop != null
        if (want == shown) return
        shown = want
        v.visibility = if (want) View.VISIBLE else View.GONE
        // 隱藏時連觸控都讓出去，避免看不見的泡泡擋住底下的按鈕
        lp.flags = if (want) WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        else WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        runCatching { wm.updateViewLayout(v, lp) }
    }

    private fun onKeyboardChanged(keyboardTop: Int?) {
        updateVisibility()
        val v = bubble ?: return
        val lp = params ?: return
        if (keyboardTop != null) {
            val loc = IntArray(2)
            v.getLocationOnScreen(loc)
            val bubbleBottom = loc[1] + v.height
            val limit = keyboardTop - dp(12)
            if (bubbleBottom > limit) {
                if (restoreY == null) restoreY = lp.y
                animateTo((lp.y - (bubbleBottom - limit)).coerceAtLeast(0))
            }
        } else {
            restoreY?.let { animateTo(it) }
            restoreY = null
        }
    }

    private fun animateTo(targetY: Int) {
        val v = bubble ?: return
        val lp = params ?: return
        moveAnim?.cancel()
        moveAnim = ValueAnimator.ofInt(lp.y, targetY).apply {
            duration = 200
            addUpdateListener {
                lp.y = it.animatedValue as Int
                runCatching { wm.updateViewLayout(v, lp) }
            }
            start()
        }
    }

    private fun onTap() {
        if (busy) {
            toast("還在處理上一段，請稍等")
            return
        }
        if (recorder.isRecording) {
            stopAndProcess()
            return
        }
        if (!prefs.hasApiKey()) {
            toast("還沒設定 ${prefs.sttProvider.short} API key：打開 Say It Out 設定頁")
            return
        }
        val err = recorder.start { main.post { if (recorder.isRecording) stopAndProcess() } }
        if (err != null) {
            toast(err)
            return
        }
        setState(RECORDING_COLOR, R.drawable.ic_bubble_keyboard)
    }

    private fun stopAndProcess() {
        val durationMs = recorder.elapsedMs
        val ok = recorder.stop()
        val file = recorder.file
        if (!ok || file == null || durationMs < AudioRecorder.MIN_RECORD_MS) {
            recorder.cancel()
            setState(IDLE_COLOR, R.drawable.ic_bubble_mic)
            toast("錄音太短，沒有送出")
            updateVisibility()
            return
        }
        busy = true
        setState(BUSY_COLOR, R.drawable.ic_bubble_busy)
        worker.execute {
            val outcome = Dictation.run(prefs, file, durationMs) { }
            main.post { deliver(outcome) }
        }
    }

    private fun deliver(outcome: Dictation.Outcome) {
        busy = false
        setState(IDLE_COLOR, R.drawable.ic_bubble_mic)
        main.postDelayed({ updateVisibility() }, 1500)
        val text = outcome.text
        if (text == null) {
            toast(outcome.status)
            return
        }
        val filler = InsertService.instance
        if (filler != null && runCatching { filler.insert(text) }.getOrDefault(false)) {
            if (outcome.status != "完成") toast(outcome.status)
            return
        }
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("Say It Out", text))
        val hint = if (filler == null) "已複製到剪貼簿，點輸入框貼上"
        else "找不到可填入的輸入框，已複製到剪貼簿"
        toast(if (outcome.status == "完成") hint else "$hint\n${outcome.status}")
    }

    private fun toast(msg: String) {
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
    }

    companion object {
        const val ACTION_STOP = "pro.luyc.sayitkb.STOP_BUBBLE"
        const val ACTION_STYLE = "pro.luyc.sayitkb.STYLE_BUBBLE"
        private const val CHANNEL_ID = "bubble"
        private const val NOTIF_ID = 1
        private const val BUBBLE_DP = 56
        private const val CLOSE_DP = 64
        private const val CLOSE_MARGIN_DP = 48
        private const val CLOSE_HIT_DP = 72
        private val IDLE_COLOR = Color.parseColor("#2B2B2B")
        private val RECORDING_COLOR = Color.parseColor("#D93025")
        private val BUSY_COLOR = Color.parseColor("#F29900")

        @Volatile
        var running = false
            private set
    }
}
