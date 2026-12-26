package pro.luyc.sayitkb

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import android.widget.Toast

/** 各項設定「開了沒」的判斷，以及直接跳到對應系統頁面的捷徑。設定頁和教學頁共用。 */
object Setup {

    /** 主要服務的選項（步驟 3 和使用教學共用）。 */
    fun mainOption(p: LlmProvider) = when (p) {
        LlmProvider.OPENAI -> ModelOption(p.id, "OpenAI", "要先儲值才能用・語音每分鐘約 $0.0045 美元")
        LlmProvider.GEMINI -> ModelOption(p.id, "Google Gemini", "有免費方案，但免費方案的內容會被 Google 拿去改進產品")
        else -> ModelOption(p.id, "Groq（推薦）", "有免費方案・速度快・每天有次數上限")
    }

    fun keySteps(p: LlmProvider) = when (p) {
        LlmProvider.OPENAI -> "登入 OpenAI 開發者平台，先在 Billing 儲值，再按 Create new secret key，複製 sk- 開頭的那串字。\n注意：這跟 ChatGPT 的月費是分開的，訂閱 ChatGPT 不能拿來抵。"
        LlmProvider.GEMINI -> "用 Google 帳號登入 AI Studio，按「建立 API 金鑰」（Create API key），複製整串 key。\n$GEMINI_NOTICE"
        else -> "登入 Groq，按 Create API Key，複製 gsk_ 開頭的那串字。\n免費方案的次數上限會調整，以 Groq 網站公布的為準。"
    }

    const val GEMINI_NOTICE = "注意：用免費方案時，錄音和文字會被 Google 用來改進產品，也可能有人工審閱，請不要說個資或機密。Google 的條款也不允許用在醫療或臨床用途。"

    fun micOk(c: Context) =
        c.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    fun overlayOk(c: Context) = Settings.canDrawOverlays(c)

    fun notificationsOk(c: Context) = Build.VERSION.SDK_INT < 33 ||
        c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun keyboardOk(c: Context): Boolean {
        val imm = c.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        return imm.enabledInputMethodList.any { it.packageName == c.packageName }
    }

    /** 讀系統設定，不靠服務是否已連上（剛開啟的那一瞬間服務可能還沒連上）。 */
    fun autofillOk(c: Context): Boolean {
        if (InsertService.instance != null) return true
        val on = Settings.Secure.getString(
            c.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false
        val me = ComponentName(c, InsertService::class.java)
        return on.split(':').any { ComponentName.unflattenFromString(it) == me }
    }

    /** 自己下載 APK 安裝的版本，Android 13 以上要先手動解鎖；從商店安裝的不用。 */
    val needsUnlock: Boolean get() = !BuildConfig.IS_PLAY && Build.VERSION.SDK_INT >= 33

    fun openAppInfo(a: Activity) = open(a,
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${a.packageName}")))

    fun openOverlay(a: Activity) = open(a,
        Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${a.packageName}")))

    fun openKeyboards(a: Activity) = open(a, Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))

    fun openNotifications(a: Activity) = open(a,
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, a.packageName))

    fun openWeb(a: Activity, url: String) = open(a, Intent(Intent.ACTION_VIEW, Uri.parse(url)))

    /**
     * 開啟無障礙設定之前，先清楚說明用途並取得同意。
     * Google Play 規定要有獨立的說明，不能只寫在隱私權政策裡；完整版也一樣先說清楚。
     */
    fun askThenOpenAccessibility(a: Activity) {
        AlertDialog.Builder(a)
            .setTitle("開啟「自動填入」前請先看")
            .setMessage(
                "Say It Out 會使用 Android 的「無障礙服務」（AccessibilityService API），只做兩件事：\n\n" +
                    "1. 你講完話時，找到你正在打字的輸入框，把文字填進去。\n" +
                    "2. 判斷鍵盤有沒有打開、在什麼位置，讓泡泡自動出現、隱藏和避開。\n\n" +
                    "過程中會讀取該輸入框目前的文字，用來確認有沒有填成功。這些內容不會儲存，也不會傳出手機。\n\n" +
                    "不開也能用：文字會放進剪貼簿，由你自己貼上。\n\n" +
                    "同意的話，下一頁請找到「Say It Out 自動填入」並打開。"
            )
            .setPositiveButton("同意，前往設定") { _, _ -> open(a, Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
            .setNegativeButton("不同意", null)
            .show()
    }

    private fun open(a: Activity, i: Intent) {
        runCatching { a.startActivity(i) }.onFailure {
            Toast.makeText(a, "這支手機打不開這個頁面，請到系統「設定」裡找", Toast.LENGTH_LONG).show()
        }
    }
}
