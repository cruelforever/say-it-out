package pro.luyc.sayitkb

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.ScrollView
import android.widget.TextView

/**
 * 使用教學：每一項設定一張卡片，寫清楚「開了有什麼用、不開會怎樣、怎麼開」，
 * 按鈕直接跳到對應的系統頁面；從系統頁面回來時狀態自動更新。
 */
class GuideActivity : Activity() {

    private class Item(
        val title: String,
        val why: String,
        val how: String,
        val done: () -> Boolean?, // null＝系統不讓 app 查詢狀態
        val button: String,
        val optional: Boolean = false,
        val isKey: Boolean = false,
        val action: () -> Unit
    )

    private lateinit var prefs: Prefs
    private lateinit var col: LinearLayout

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)
        prefs.guideSeen = true
        col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(12), dp(16), dp(32))
        }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            fitsSystemWindows = true
        }
        root.addView(ScrollView(this).apply { addView(col) }, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        setContentView(root)
    }

    override fun onResume() {
        super.onResume()
        render()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        // 使用者之前選過「不允許」時系統不會再跳視窗，改帶他去應用程式資訊頁手動打開
        val permission = permissions.firstOrNull()
        if (permission != null && grantResults.firstOrNull() != android.content.pm.PackageManager.PERMISSION_GRANTED &&
            !shouldShowRequestPermissionRationale(permission)
        ) {
            if (requestCode == REQ_MIC) Setup.openAppInfo(this) else Setup.openNotifications(this)
        }
        render()
    }

    private fun basics() = listOf(
        Item(
            "麥克風",
            "用來錄下你說的話。只有你按下錄音時才會收音，錄音會傳到你選的 AI 服務轉成文字。",
            "按下面的按鈕，選「使用應用程式時允許」。",
            { Setup.micOk(this) }, "允許使用麥克風"
        ) { requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), REQ_MIC) },
        Item(
            "AI 服務和 API key",
            "語音轉文字靠 AI 公司的服務，需要你自己的 key（像一把個人鑰匙），用量算在你自己的帳號。選一家就好，之後可以再換。",
            "① 按「申請 key」：${Setup.keySteps(prefs.sttProvider)}\n② 回到這個 app，按「貼上 key」，貼到「步驟 3」並按「儲存 key」。",
            { prefs.hasApiKey() }, "貼上 key", isKey = true
        ) { openSettings("key") }
    )

    private fun bubbleItems(): List<Item> {
        val list = mutableListOf<Item>()
        // 查不到有沒有解鎖過；兩個受限權限都開好了，就代表已經解鎖
        if (Setup.needsUnlock && !(Setup.overlayOk(this) && Setup.autofillOk(this))) list += Item(
            "先解鎖受限制的設定",
            "自己下載安裝的 app，Android 會先鎖住下面兩個權限。只需要解鎖一次。",
            "按下面的按鈕 → 右上角 ⋮ →「允許受限制的設定」。\n如果 ⋮ 裡沒有這一項，先按一次下面的權限按鈕，被擋下來之後再回來就會出現。",
            { null }, "開啟應用程式資訊"
        ) { Setup.openAppInfo(this) }
        list += Item(
            "顯示在其他應用程式上層",
            "讓麥克風泡泡能浮在 LINE、Gmail 這些 app 上面。沒開就沒有泡泡，只能用語音鍵盤。",
            "按下面的按鈕，把 Say It Out 的開關打開，再按返回。",
            { Setup.overlayOk(this) }, "前往開啟"
        ) { Setup.openOverlay(this) }
        list += Item(
            "自動填入（建議開啟）",
            "開了之後：講完話，字會直接出現在輸入框；泡泡只在鍵盤打開時出現，也會自動避開鍵盤。\n沒開的話：文字放進剪貼簿，要自己貼上，泡泡也會一直顯示。",
            "按下面的按鈕，看完說明並同意後，在清單裡找「Say It Out 自動填入」打開。有些手機會放在「已安裝的應用程式」或「已下載的應用程式」裡面。",
            { Setup.autofillOk(this) }, "前往開啟"
        ) { Setup.askThenOpenAccessibility(this) }
        if (Build.VERSION.SDK_INT >= 33) list += Item(
            "通知",
            "泡泡啟動時，通知欄會有「關閉泡泡」按鈕。沒開也能用，把泡泡拖到畫面下方的 ✕ 一樣能關。",
            "按下面的按鈕，選「允許」。",
            { Setup.notificationsOk(this) }, "允許通知"
        ) { requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), REQ_NOTIF) }
        return list
    }

    private fun extras() = listOf(
        Item(
            "AI 整理換成別家",
            "轉好的文字會再請 AI 去贅詞、補標點，平常跟上面選的同一家。想用 Claude 整理，或轉文字和整理各用一家，可以在這裡換。",
            "按下面的按鈕，在「② AI 整理服務」選一家，貼上那家的 key。",
            { prefs.llmProvider != prefs.sttProvider && prefs.hasKey(prefs.llmProvider) }, "選擇整理服務", optional = true
        ) { openSettings("ai") },
        Item(
            "語音鍵盤",
            "不想用泡泡時的另一種方式：像切換注音、英文一樣，切到只有麥克風的鍵盤。",
            "按下面的按鈕，打開「Say It Out 語音鍵盤」。系統會提醒「可能收集你輸入的文字」，這是所有第三方鍵盤都有的標準警告。",
            { Setup.keyboardOk(this) }, "前往開啟", optional = true
        ) { Setup.openKeyboards(this) },
        Item(
            "常用字登記",
            "把常被聽錯的詞加進去，會更容易寫對。例如：家人姓名、公司名稱、綽號、工作專有名詞等等。",
            "按下面的按鈕，輸入一個詞，按「新增」。",
            { prefs.terms().isNotEmpty() }, "新增常用字", optional = true
        ) { openSettings("vocab") }
    )

    private fun render() {
        col.removeAllViews()
        val basics = basics()
        val bubble = bubbleItems()
        val ready = basics.all { it.done() == true } && Setup.overlayOk(this)

        col.addView(text("使用教學", 24f, bold = true))
        col.addView(text(
            if (ready) "必要的設定都完成了，可以開始用。"
            else "照順序把還沒完成的打開。按鈕會直接帶你到手機的設定頁，按返回就會回到這裡。", 15f, top = 4))

        group("一、基本（一定要完成）")
        basics.forEach { card(it) }
        group("二、麥克風泡泡（建議）")
        bubble.forEach { card(it) }

        group("三、開始使用")
        col.addView(box().apply {
            addView(text("① 啟動泡泡，然後點一下要打字的地方，叫出鍵盤。\n② 點一下麥克風泡泡，開始說話。\n③ 泡泡變成鍵盤圖案時再點一下，稍等幾秒，字就打好了。\n④ 泡泡可以拖動；拖到畫面下方的 ✕ 就會關掉。", 15f))
            addView(button(if (BubbleService.running) "泡泡已經啟動了" else "啟動泡泡", ready && !BubbleService.running) {
                BubbleLauncherActivity.start(this@GuideActivity)
                postDelayed({ render() }, 600)
            })
            if (!ready) addView(text("完成麥克風、API key 和「顯示在其他應用程式上層」之後，就能啟動泡泡。", 13f, top = 4))
        }, cardParams())

        group("四、其他（選用）")
        extras().forEach { card(it) }

        col.addView(button("前往完整設定", true) { openSettings(null) })
    }

    private fun card(item: Item) {
        val done = item.done()
        col.addView(box().apply {
            addView(LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                addView(text(item.title, 17f, bold = true), LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                addView(text(when (done) { true -> "✅ 完成"; false -> if (item.optional) "選用" else "尚未完成"; null -> "只需一次" }, 13f))
            })
            addView(text(item.why, 15f, top = 6))
            if (item.isKey && done == true) {
                addView(text("目前使用：${prefs.sttProvider.short}", 14f, top = 8))
                addView(button("換一家或更換 key", true) { item.action() })
            }
            if (done != true) {
                if (item.isKey) addView(providerPicker())
                addView(text("怎麼開：\n${item.how}", 14f, top = 8))
                if (item.isKey) {
                    addView(button("申請 key（開啟 ${prefs.sttProvider.short} 網站）", true) {
                        Setup.openWeb(this@GuideActivity, prefs.sttProvider.keyUrl)
                    })
                }
                addView(button(item.button, true) { item.action() })
            }
        }, cardParams())
    }

    /** 選轉文字的服務；選了之後整頁重畫，下面的申請步驟跟著換。 */
    private fun providerPicker() = RadioGroup(this).apply {
        setPadding(0, dp(6), 0, 0)
        for ((i, p) in LlmProvider.stt.withIndex()) {
            val m = Setup.mainOption(p)
            addView(RadioButton(context).apply {
                id = 4000 + i
                text = "${m.name}\n${m.note}"
                textSize = 15f
                setPadding(paddingLeft, dp(4), paddingRight, dp(4))
            })
        }
        check(4000 + LlmProvider.stt.indexOf(prefs.sttProvider))
        setOnCheckedChangeListener { _, id ->
            LlmProvider.stt.getOrNull(id - 4000)?.let { prefs.chooseMainProvider(it); post { render() } }
        }
    }

    private fun openSettings(target: String?) {
        startActivity(Intent(this, SettingsActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .putExtra(SettingsActivity.EXTRA_TARGET, target))
    }

    // ---------- 小工具 ----------

    private fun group(t: String) = col.addView(text(t, 18f, bold = true, top = 22))

    private fun box() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(14), dp(12), dp(14), dp(12))
        background = GradientDrawable().apply {
            cornerRadius = dp(12).toFloat()
            setColor(0x12000000)
        }
    }

    private fun cardParams() = LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
    ).apply { topMargin = dp(10) }

    private fun text(t: String, size: Float, bold: Boolean = false, top: Int = 0) = TextView(this).apply {
        text = t
        textSize = size
        setLineSpacing(0f, 1.15f)
        val c = obtainStyledAttributes(intArrayOf(android.R.attr.textColorPrimary))
        c.getColorStateList(0)?.let { setTextColor(it) }
        c.recycle()
        if (bold) setTypeface(typeface, Typeface.BOLD)
        setPadding(0, dp(top), 0, 0)
    }

    private fun button(label: String, enabled: Boolean, onClick: View.() -> Unit) = Button(this).apply {
        text = label
        isAllCaps = false
        isEnabled = enabled
        setOnClickListener { it.onClick() }
    }

    companion object {
        private const val REQ_MIC = 1
        private const val REQ_NOTIF = 2
    }
}
