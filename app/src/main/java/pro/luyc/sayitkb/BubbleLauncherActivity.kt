package pro.luyc.sayitkb

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast

/**
 * 看不見的跳板畫面：負責開／關泡泡，然後馬上結束。
 * 從這裡（前景畫面）啟動，Android 才允許泡泡在背景使用麥克風。
 *
 * - 主畫面「Say It Out 泡泡」圖示、快速設定磚：開↔關切換
 * - 長按 app 圖示的「啟動泡泡」／「關閉泡泡」：只開／只關
 */
class BubbleLauncherActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        when (intent?.action) {
            ACTION_START -> start(this)
            ACTION_STOP_UI -> stop(this)
            else -> if (BubbleService.running) stop(this) else start(this)
        }
        finish()
        overridePendingTransition(0, 0)
    }

    companion object {
        const val ACTION_START = "pro.luyc.sayitkb.START_BUBBLE"
        const val ACTION_STOP_UI = "pro.luyc.sayitkb.STOP_BUBBLE_UI"
        const val ACTION_TOGGLE = "pro.luyc.sayitkb.TOGGLE_BUBBLE"

        /** 還缺什麼設定；都齊了回傳 null。 */
        fun missing(context: Context, prefs: Prefs): String? = when {
            context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED ->
                "請先在設定頁授權麥克風"
            !prefs.hasApiKey() -> "請先在設定頁貼上 ${prefs.sttProvider.short} API key"
            !Settings.canDrawOverlays(context) -> "請先在設定頁授權「顯示在其他應用程式上層」"
            else -> null
        }

        fun start(activity: Activity) {
            if (BubbleService.running) return
            val problem = missing(activity, Prefs(activity))
            if (problem != null) {
                Toast.makeText(activity, problem, Toast.LENGTH_LONG).show()
                activity.startActivity(Intent(activity, SettingsActivity::class.java))
                return
            }
            activity.startForegroundService(Intent(activity, BubbleService::class.java))
        }

        fun stop(activity: Activity) {
            if (!BubbleService.running) return
            activity.stopService(Intent(activity, BubbleService::class.java))
            Toast.makeText(activity, "泡泡已關閉", Toast.LENGTH_SHORT).show()
        }
    }
}
