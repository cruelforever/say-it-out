package pro.luyc.sayitkb

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.inputmethodservice.InputMethodService
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.LinearLayout
import android.widget.TextView
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * 只有麥克風的語音鍵盤。
 * - 按住說話、放開送出（按超過 0.5 秒＝按住模式）
 * - 點一下開始、再點一下結束（點擊模式）
 * 流程：錄音 → 語音轉文字 → 簡轉繁 → AI 整理 → 送進目前的輸入框。
 */
class MicKeyboardService : InputMethodService() {

    private lateinit var prefs: Prefs
    private val main = Handler(Looper.getMainLooper())
    private val worker: ExecutorService = Executors.newSingleThreadExecutor()

    private val recorder by lazy { AudioRecorder(this) }
    private var pressStartedAt = 0L
    private var busy = false

    private var statusView: TextView? = null
    private var micView: TextView? = null

    private val idleHint = "按住說話、放開送出\n或點一下開始，再點一下結束"

    override fun onCreate() {
        super.onCreate()
        prefs = Prefs(this)
    }

    override fun onDestroy() {
        cancelRecording()
        worker.shutdownNow()
        super.onDestroy()
    }

    // ---------- 介面 ----------

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    override fun onCreateInputView(): View {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setBackgroundColor(Color.parseColor("#202124"))
            setPadding(dp(12), dp(10), dp(12), dp(10))
            // Android 15 以上畫面會延伸到導覽列後面，把按鍵往上讓開
            if (android.os.Build.VERSION.SDK_INT >= 30) setOnApplyWindowInsetsListener { v, insets ->
                val nav = insets.getInsets(android.view.WindowInsets.Type.navigationBars()).bottom
                v.setPadding(dp(12), dp(10), dp(12), dp(10) + nav)
                insets
            }
        }

        val status = TextView(this).apply {
            text = idleHint
            setTextColor(Color.parseColor("#E8EAED"))
            textSize = 14f
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, dp(8))
        }
        statusView = status
        root.addView(status, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ))

        val mic = TextView(this).apply {
            text = "🎤"
            textSize = 40f
            gravity = Gravity.CENTER
            background = circle(IDLE_COLOR)
            setOnTouchListener { _, ev -> onMicTouch(ev); true }
        }
        micView = mic
        root.addView(mic, LinearLayout.LayoutParams(dp(112), dp(112)).apply {
            bottomMargin = dp(10)
        })

        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        row.addView(smallKey("⌨ 切回") { switchBack() }, rowParams())
        row.addView(smallKey("空白") { currentInputConnection?.commitText(" ", 1) }, rowParams())
        row.addView(smallKey("⌫") { sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL) }, rowParams())
        row.addView(smallKey("↵") { pressEnter() }, rowParams())
        row.addView(smallKey("⚙") { openSettings() }, rowParams())
        root.addView(row, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ))
        return root
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        if (!busy && !recorder.isRecording) setStatus(readinessMessage() ?: idleHint)
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        // 鍵盤被收起時，正在錄的音直接丟掉，不送出
        cancelRecording()
        super.onFinishInputView(finishingInput)
    }

    private fun circle(color: Int) = GradientDrawable().apply {
        shape = GradientDrawable.OVAL
        setColor(color)
    }

    private fun smallKey(label: String, onClick: () -> Unit) = TextView(this).apply {
        text = label
        textSize = 16f
        setTextColor(Color.parseColor("#E8EAED"))
        gravity = Gravity.CENTER
        background = GradientDrawable().apply {
            cornerRadius = dp(8).toFloat()
            setColor(Color.parseColor("#3C4043"))
        }
        setPadding(0, dp(12), 0, dp(12))
        setOnClickListener { onClick() }
    }

    private fun rowParams() = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        .apply { setMargins(dp(3), 0, dp(3), 0) }

    private fun setStatus(msg: String) {
        statusView?.text = msg
    }

    // ---------- 按鍵 ----------

    private fun onMicTouch(ev: MotionEvent) {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                if (busy) return
                if (!recorder.isRecording) {
                    if (startRecording()) pressStartedAt = SystemClock.elapsedRealtime()
                } else {
                    // 點擊模式下的第二次點擊：結束並送出
                    pressStartedAt = 0L
                    stopAndProcess()
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (recorder.isRecording && pressStartedAt > 0L) {
                    val held = SystemClock.elapsedRealtime() - pressStartedAt
                    pressStartedAt = 0L
                    if (held >= HOLD_THRESHOLD_MS) {
                        stopAndProcess()
                    } else {
                        setStatus("錄音中…再點一下結束")
                    }
                }
            }
        }
    }

    private fun pressEnter() {
        val ei = currentInputEditorInfo
        val action = (ei?.imeOptions ?: 0) and EditorInfo.IME_MASK_ACTION
        val noEnterAction = ((ei?.imeOptions ?: 0) and EditorInfo.IME_FLAG_NO_ENTER_ACTION) != 0
        if (ei != null && !noEnterAction &&
            action != EditorInfo.IME_ACTION_NONE && action != EditorInfo.IME_ACTION_UNSPECIFIED
        ) {
            currentInputConnection?.performEditorAction(action)
        } else {
            sendDownUpKeyEvents(KeyEvent.KEYCODE_ENTER)
        }
    }

    private fun switchBack() {
        if (!switchToPreviousInputMethod()) {
            (getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager)
                .showInputMethodPicker()
        }
    }

    private fun openSettings() {
        startActivity(Intent(this, SettingsActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    private fun readinessMessage(): String? = when {
        checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED ->
            "還沒授權麥克風：按 ⚙ 到設定頁授權"
        !prefs.hasApiKey() -> "還沒設定 ${prefs.sttProvider.short} API key：按 ⚙ 到設定頁貼上"
        else -> null
    }

    // ---------- 錄音 ----------

    private fun startRecording(): Boolean {
        readinessMessage()?.let { setStatus(it); return false }
        val err = recorder.start { main.post { if (recorder.isRecording) stopAndProcess() } }
        if (err != null) {
            setStatus(err)
            return false
        }
        micView?.background = circle(RECORDING_COLOR)
        setStatus("錄音中…")
        return true
    }

    private fun cancelRecording() {
        if (recorder.isRecording) {
            recorder.cancel()
            micView?.background = circle(IDLE_COLOR)
            setStatus(idleHint)
        }
    }

    private fun stopAndProcess() {
        val durationMs = recorder.elapsedMs
        val ok = recorder.stop()
        micView?.background = circle(IDLE_COLOR)
        val file = recorder.file
        if (!ok || file == null || durationMs < AudioRecorder.MIN_RECORD_MS) {
            recorder.cancel()
            setStatus("錄音太短，沒有送出")
            return
        }
        val autoSwitch = prefs.autoSwitchBack
        busy = true
        micView?.background = circle(BUSY_COLOR)
        setStatus("辨識中…")
        worker.execute {
            val outcome = Dictation.run(prefs, file, durationMs) { msg -> main.post { setStatus(msg) } }
            main.post {
                finish(outcome.status, outcome.text, autoSwitch && outcome.status == "完成")
            }
        }
    }

    private fun finish(status: String, text: String?, switchAfter: Boolean) {
        busy = false
        micView?.background = circle(IDLE_COLOR)
        if (text != null) {
            val ic = currentInputConnection
            if (ic == null) {
                setStatus("找不到輸入框，文字沒有送出")
                return
            }
            ic.commitText(text, 1)
        }
        setStatus(status)
        if (switchAfter) switchBack()
    }

    companion object {
        private const val HOLD_THRESHOLD_MS = 500L
        private val IDLE_COLOR = Color.parseColor("#8AB4F8")
        private val RECORDING_COLOR = Color.parseColor("#F28B82")
        private val BUSY_COLOR = Color.parseColor("#FDD663")
    }
}
