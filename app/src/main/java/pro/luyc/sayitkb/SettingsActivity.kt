package pro.luyc.sayitkb

import android.Manifest
import android.app.StatusBarManager
import android.content.ComponentName
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.Icon
import android.widget.CheckBox
import android.widget.HorizontalScrollView
import android.app.Activity
import android.app.AlertDialog
import android.provider.OpenableColumns
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.text.SpannableString
import android.text.style.RelativeSizeSpan
import android.view.Gravity
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast

class SettingsActivity : Activity() {

    private lateinit var prefs: Prefs
    private lateinit var micState: TextView
    private lateinit var imeState: TextView
    private lateinit var keyState: TextView
    private lateinit var overlayState: TextView
    private lateinit var a11yState: TextView
    private lateinit var bubbleSwitch: Switch
    private lateinit var statsView: TextView
    private lateinit var guideButton: Button
    private lateinit var keyHeader: View
    private lateinit var vocabHeader: View
    private lateinit var scroll: ScrollView
    private var updatingSwitch = false
    private val sections = mutableListOf<Pair<String, View>>()
    private lateinit var alphaLabel: TextView
    private lateinit var providerGroup: RadioGroup
    private lateinit var modelInput: EditText
    private lateinit var modelGroup: RadioGroup
    private lateinit var llmKeyState: TextView
    private lateinit var llmKeyInput: EditText
    private lateinit var keyInput: EditText
    private lateinit var llmKeyRow: LinearLayout
    private lateinit var mainGroup: RadioGroup
    private lateinit var llmApplyButton: Button
    private lateinit var mainHint: TextView
    private lateinit var applyKeyButton: Button
    private lateinit var sttHeader: TextView
    private lateinit var sttGroup: RadioGroup
    private lateinit var aiHeader: TextView
    private lateinit var vocabInput: EditText
    private lateinit var vocabSearch: EditText
    private lateinit var vocabCount: TextView
    private lateinit var vocabList: LinearLayout
    private lateinit var promptInput: EditText
    private lateinit var cleanupSwitch: Switch
    private lateinit var autoSwitch: Switch

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)

        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(32))
        }

        // 1. 麥克風
        col.addView(section("基本設定", "步驟 1：授權麥克風"))
        micState = info()
        col.addView(micState)
        col.addView(button("授權麥克風") {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), REQ_MIC)
        })

        // 2. 啟用鍵盤
        col.addView(header("步驟 2：啟用 Say It Out 語音鍵盤"))
        imeState = info()
        col.addView(imeState)
        col.addView(button("開啟系統鍵盤設定") {
            startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
        })
        col.addView(info("系統會警告「可能收集你輸入的文字」，這是所有第三方鍵盤都會出現的標準警告。"))

        // 3. API key
        keyHeader = header("步驟 3：選一家 AI 服務，貼上 key")
        col.addView(keyHeader)
        col.addView(info("只要一家的一把 key 就能用，轉文字和 AI 整理都靠它。"))
        mainGroup = RadioGroup(this).apply {
            for ((i, p) in LlmProvider.stt.withIndex()) addView(optionButton(4000 + i, Setup.mainOption(p)))
            check(4000 + LlmProvider.stt.indexOf(prefs.sttProvider))
            setOnCheckedChangeListener { _, id ->
                val p = LlmProvider.stt.getOrNull(id - 4000) ?: return@setOnCheckedChangeListener
                dropFocus()
                prefs.chooseMainProvider(p)
                keyInput.setText("")
                buildSttOptions()
                providerGroup.check(1000 + prefs.llmProvider.ordinal)
                refresh()
            }
        }
        col.addView(mainGroup)
        mainHint = info()
        col.addView(mainHint)
        applyKeyButton = button("") { Setup.openWeb(this, prefs.sttProvider.keyUrl) }
        col.addView(applyKeyButton)
        keyState = info()
        col.addView(keyState)
        keyInput = EditText(this).apply {
            isSingleLine = true // 要放在 inputType 前面，不然會把密碼黑點蓋掉、變成明碼
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        }
        col.addView(keyInput)
        val keyRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        keyRow.addView(button("儲存 key") { saveKey() }, weight())
        keyRow.addView(button("清除 key") {
            prefs.clearApiKey(prefs.sttProvider); refresh(); toast("已清除")
        }, weight())
        col.addView(keyRow)
        col.addView(info("key 用手機的 Android Keystore 加密保存，不會顯示，也只會傳給它所屬的那一家服務。\n想用 Claude？Claude 在這個 app 只能做「AI 整理」：先在這裡設好一家，再到下面的「AI 服務」選 Claude。"))

        // 泡泡模式
        col.addView(section("泡泡", "泡泡模式（不用切換輸入法）"))
        col.addView(info("畫面上常駐一顆麥克風泡泡：點一下開始說話，再點一下送出。可以拖曳移動位置。需要先完成上面的步驟 1 和 3。"))
        if (Setup.needsUnlock) {
            col.addView(info("⚠ Android 13 以上自己安裝的 app，要先解鎖才能授權：按「開啟本 app 的應用程式資訊」→ 右上角 ⋮ →「允許受限制的設定」。"))
            col.addView(button("開啟本 app 的應用程式資訊（解鎖用）") { Setup.openAppInfo(this) })
        }
        overlayState = info()
        col.addView(overlayState)
        col.addView(button("授權「顯示在其他應用程式上層」") {
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
        })
        if (Build.VERSION.SDK_INT >= 33) {
            col.addView(button("允許通知（通知列才會出現「關閉泡泡」）") {
                requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), REQ_NOTIF)
            })
        }
        col.addView(info("泡泡的開關在畫面最上方。有開「自動填入」的話，鍵盤跳出時泡泡會自動往上避開，鍵盤收起再回到原位。"))

        alphaLabel = info("泡泡透明度：${100 - prefs.bubbleAlpha}%（越高越透明）")
        col.addView(alphaLabel)
        col.addView(SeekBar(this).apply {
            max = 80 // 透明度 0%–80%
            progress = 100 - prefs.bubbleAlpha
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, value: Int, fromUser: Boolean) {
                    alphaLabel.text = "泡泡透明度：$value%（越高越透明）"
                    prefs.bubbleAlpha = 100 - value
                    if (BubbleService.running) {
                        startService(Intent(this@SettingsActivity, BubbleService::class.java)
                            .setAction(BubbleService.ACTION_STYLE))
                    }
                }
                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) {}
            })
        })

        col.addView(Switch(this).apply {
            text = "只在鍵盤打開時顯示泡泡"
            isChecked = prefs.bubbleOnlyWithKeyboard
            setOnCheckedChangeListener { _, on ->
                prefs.bubbleOnlyWithKeyboard = on
                if (BubbleService.running) {
                    startService(Intent(this@SettingsActivity, BubbleService::class.java)
                        .setAction(BubbleService.ACTION_STYLE))
                }
            }
        })
        col.addView(info("鍵盤收起來時泡泡自動隱藏，叫出鍵盤才出現。需要先開「自動填入」才偵測得到鍵盤；沒開的話泡泡會一直顯示。錄音或處理中不會隱藏。"))

        col.addView(header("快速啟動泡泡"))
        col.addView(info("① 主畫面／app 列表的「Say It Out 泡泡」圖示：點一下開、再點一下關。\n② 長按「Say It Out 泡泡」或「Say It Out」圖示 → 啟動泡泡／關閉泡泡。\n③ 通知欄快速設定的「Say It Out 泡泡」磚。"))
        if (Build.VERSION.SDK_INT >= 33) {
            col.addView(button("把「Say It Out 泡泡」磚加到快速設定") { requestAddTile() })
        } else {
            col.addView(info("快速設定磚：下拉通知欄 → 鉛筆圖示 → 把「Say It Out 泡泡」拖進上方。"))
        }

        col.addView(section("自動填入", "自動填入（選用）"))
        col.addView(info("沒開：泡泡把文字放進剪貼簿，你點輸入框貼上。\n開了：泡泡直接把文字填進目前的輸入框。\n這需要「無障礙」權限，用來填字和判斷鍵盤位置，不監看畫面文字。"))
        a11yState = info()
        col.addView(a11yState)
        col.addView(info("按下面的按鈕，在清單裡找到「Say It Out 自動填入」並打開。"))
        col.addView(button("開啟無障礙設定") {
            Setup.askThenOpenAccessibility(this)
        })

        // AI 整理服務
        aiHeader = section("AI 服務", "AI 整理服務")
        col.addView(aiHeader)
        col.addView(info("講完的話分兩步處理：①轉成文字（用步驟 3 選的那一家）②AI 整理（可以換成別家）。兩步都可以選模型。價格是每 100 萬 token（輸入／輸出）的美元，一次語音輸入通常只用幾百 token，費用極低。"))
        sttHeader = header("")
        col.addView(sttHeader)
        sttGroup = RadioGroup(this)
        col.addView(sttGroup)
        buildSttOptions()
        col.addView(header("② AI 整理服務"))
        providerGroup = RadioGroup(this)
        for ((i, p) in LlmProvider.values().withIndex()) {
            providerGroup.addView(RadioButton(this).apply {
                id = 1000 + i
                text = p.label
            })
        }
        providerGroup.check(1000 + prefs.llmProvider.ordinal)
        providerGroup.setOnCheckedChangeListener { _, checkedId ->
            val p = LlmProvider.values()[checkedId - 1000]
            dropFocus()
            prefs.llmProvider = p
            buildModelOptions(p)
            refresh()
        }
        col.addView(providerGroup)
        col.addView(info("模型："))
        modelGroup = RadioGroup(this)
        col.addView(modelGroup)
        modelInput = EditText(this).apply {
            hint = "輸入模型名稱（例：新出的模型代號）"
            isSingleLine = true
            textSize = 14f
            visibility = View.GONE
        }
        col.addView(modelInput)
        buildModelOptions(prefs.llmProvider)
        llmKeyState = info()
        col.addView(llmKeyState)
        llmApplyButton = button("") { Setup.openWeb(this, prefs.llmProvider.keyUrl) }
        col.addView(llmApplyButton)
        llmKeyInput = EditText(this).apply {
            isSingleLine = true // 要放在 inputType 前面，不然會把密碼黑點蓋掉、變成明碼
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        }
        col.addView(llmKeyInput)
        llmKeyRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        llmKeyRow.addView(button("儲存這家的 key") { saveLlmKey() }, weight())
        llmKeyRow.addView(button("清除這家的 key") {
            prefs.clearApiKey(prefs.llmProvider); refresh(); toast("已清除")
        }, weight())
        col.addView(llmKeyRow)

        // 4. 常用字
        vocabHeader = section("常用字", "常用字登記")
        col.addView(vocabHeader)
        col.addView(info("把常被聽錯的詞登記在這裡，會更容易寫對。例如：家人姓名、公司名稱、綽號、工作專有名詞等等。\n一次輸入一個，按「新增」就會自動儲存。"))
        val addRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val newTermInput = EditText(this).apply {
            hint = "輸入一個常用字"
            isSingleLine = true
            imeOptions = EditorInfo.IME_ACTION_DONE
        }
        val addAction = { addTerm(newTermInput) }
        newTermInput.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_DONE) { addAction(); true } else false
        }
        addRow.addView(newTermInput, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        addRow.addView(button("新增") { addAction() })
        col.addView(addRow)
        // 字典本體：隱藏的文字框當資料來源，畫面上顯示可搜尋、可逐筆編輯／刪除的清單
        vocabInput = multiline(prefs.vocabulary, 1).apply { visibility = View.GONE }
        col.addView(vocabInput)
        vocabSearch = EditText(this).apply {
            hint = "🔍 搜尋字典"
            isSingleLine = true
            addTextChangedListener(object : android.text.TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun afterTextChanged(s: android.text.Editable?) { renderVocabList() }
            })
        }
        col.addView(vocabSearch)
        vocabCount = info()
        col.addView(vocabCount)
        vocabList = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        col.addView(vocabList)
        renderVocabList()
        val vocabRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        vocabRow.addView(button("匯入字典") { pickImportFile() }, weight())
        vocabRow.addView(button("匯出字典") { pickExportFile() }, weight())
        vocabRow.addView(button("清空字典") { confirmClearVocab() }, weight())
        col.addView(vocabRow)
        col.addView(info("格式跟電腦版 SayIt 相容：可以匯入電腦版匯出的 .json，也可以匯入 .txt（一行一個）或 .csv（取第一欄）。"))

        // 5. 開關
        col.addView(section("行為", "行為"))
        cleanupSwitch = Switch(this).apply {
            text = "AI 整理（去贅詞、補標點、修同音字）"
            isChecked = prefs.cleanupEnabled
        }
        col.addView(cleanupSwitch)
        autoSwitch = Switch(this).apply {
            text = "送出後自動切回原本的鍵盤"
            isChecked = prefs.autoSwitchBack
        }
        col.addView(autoSwitch)

        // 6. 提示詞
        col.addView(section("提示詞", "AI 整理提示詞"))
        col.addView(info("預設改寫自 SayIt（MIT 授權）的繁中校對規則，會補句尾標點、數字加千分位、依語意分段。可以自己改，改完按「儲存設定」。"))
        promptInput = multiline(prefs.cleanupPrompt, 8).apply { textSize = 13f }
        col.addView(promptInput)
        col.addView(button("還原預設提示詞") {
            promptInput.setText(Prompts.DEFAULT_CLEANUP)
        })

        col.addView(button("儲存設定") { saveSettings() }.apply {
            setTypeface(typeface, Typeface.BOLD)
        })

        // 7. 測試區
        col.addView(section("測試", "測試區"))
        col.addView(info("點下面的框，切到 Say It Out 語音鍵盤講一段話試試看。"))
        col.addView(multiline("", 4).apply { hint = "在這裡測試" })

        col.addView(section("隱私", "隱私權"))
        col.addView(info("錄音和文字只會傳給你選用的 AI 服務。沒有廣告、沒有追蹤，開發者收不到你的內容。"))
        col.addView(button("查看隱私權政策") { showRaw("隱私權政策", R.raw.privacy_policy) })

        col.addView(section("授權", "授權聲明"))
        col.addView(info("Say It Out 是開放原始碼軟體，採用 MIT 授權，© 2026 盧育成 (LuYC), Yuchen Lu。可以自由使用、修改、散布，只要保留著作權聲明。"))
        col.addView(button("查看 Say It Out 授權全文") { showRaw("Say It Out 授權（MIT）", R.raw.license) })
        if (BuildConfig.SOURCE_URL.isNotEmpty()) {
            col.addView(button("查看原始碼（GitHub）") { Setup.openWeb(this, BuildConfig.SOURCE_URL) })
        }
        col.addView(info("Say It Out 參考並沿用了開源專案 SayIt（chenjackle45/SayIt，MIT 授權，著作權人 Tai-Cheng Chen）的繁中校對提示詞與部分做法，不是 SayIt 官方版；麥克風圖形來自 Material Icons（Apache 2.0）。"))
        col.addView(button("查看第三方授權聲明全文") { showRaw("第三方授權聲明", R.raw.third_party_notices) })
        col.addView(info("\nSay It Out ${versionLabel()}\n轉文字與整理：見「AI 服務」\n內建簡轉繁：${if (Hant.available) "可用" else "這台手機沒有，改靠 AI 整理轉繁"}"))

        // 贊助：只有完整版、而且設定了贊助網址才出現（Google Play 不允許 app 內連到外部付款頁）
        if (!BuildConfig.IS_PLAY && BuildConfig.SPONSOR_URL.isNotEmpty()) {
            col.addView(section("贊助", "贊助這個程式"))
            col.addView(info("Say It Out 可以免費使用。用得開心的話，歡迎贊助，金額由你自由填寫。贊助完全自願，不會解鎖額外功能，也不影響使用。"))
            col.addView(button("前往贊助頁") { Setup.openWeb(this, BuildConfig.SPONSOR_URL) })
        }

        scroll = ScrollView(this).apply { addView(col) }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            fitsSystemWindows = true
        }
        root.addView(pinnedBar())
        root.addView(scroll, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
        ))
        setContentView(root)
        publishDynamicShortcuts()

        // 「打開 app 就自動啟動泡泡」
        if (prefs.autoStartBubble && !BubbleService.running && BubbleLauncherActivity.missing(this, prefs) == null) {
            startBubble()
        }

        // 第一次打開：先帶到使用教學
        if (savedInstanceState == null && !prefs.guideSeen) {
            startActivity(Intent(this, GuideActivity::class.java))
        }
        jumpTo(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        jumpTo(intent)
    }

    /** 從使用教學過來時，直接捲到要設定的那一段。 */
    private fun jumpTo(i: Intent?) {
        val target = when (i?.getStringExtra(EXTRA_TARGET)) {
            "key" -> keyHeader
            "vocab" -> vocabHeader
            "ai" -> aiHeader
            else -> return
        }
        scroll.post { scroll.scrollTo(0, target.top) }
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    // ---------- 字典匯入／匯出 ----------

    private fun pickExportFile() {
        val date = java.time.LocalDate.now().toString().replace("-", "")
        startActivityForResult(
            Intent(Intent.ACTION_CREATE_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE)
                .setType("application/json")
                .putExtra(Intent.EXTRA_TITLE, "say-it-out-dictionary-$date.json"),
            REQ_EXPORT
        )
    }

    private fun pickImportFile() {
        startActivityForResult(
            Intent(Intent.ACTION_OPEN_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE)
                .setType("*/*")
                .putExtra(Intent.EXTRA_MIME_TYPES, arrayOf(
                    "application/json", "text/plain", "text/csv",
                    "text/comma-separated-values", "application/octet-stream"
                )),
            REQ_IMPORT
        )
    }

    @Deprecated("Activity API")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        val uri = data?.data ?: return
        if (resultCode != RESULT_OK) return
        when (requestCode) {
            REQ_EXPORT -> exportTo(uri)
            REQ_IMPORT -> importFrom(uri)
        }
    }

    private fun currentTerms(): List<String> =
        VocabTransfer.dedupe(vocabInput.text.toString().split(Regex("[,，、;；\\n]")))

    private fun exportTo(uri: Uri) {
        val terms = currentTerms()
        runCatching {
            contentResolver.openOutputStream(uri, "wt")!!.use {
                it.write(VocabTransfer.export(terms).toByteArray(Charsets.UTF_8))
            }
        }.onSuccess { toast("已匯出 ${terms.size} 個詞") }
            .onFailure { toast("匯出失敗：${it.message}") }
    }

    private fun importFrom(uri: Uri) {
        val name = runCatching {
            contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull() ?: ""
        val incoming = runCatching {
            val text = contentResolver.openInputStream(uri)!!.use {
                if (it.available() > 2 * 1024 * 1024) throw IllegalArgumentException("檔案太大（超過 2 MB）")
                it.readBytes().toString(Charsets.UTF_8)
            }
            VocabTransfer.parse(name, text)
        }.getOrElse {
            toast("匯入失敗：${it.message}")
            return
        }
        if (incoming.isEmpty()) {
            toast("檔案裡沒有詞條")
            return
        }
        val existing = currentTerms()
        val added = VocabTransfer.dedupe(existing + incoming).size - existing.size
        AlertDialog.Builder(this)
            .setTitle("匯入 ${incoming.size} 個詞")
            .setMessage("目前有 ${existing.size} 個詞。\n合併：保留現有的，新增 $added 個。\n取代：清掉現有的，換成檔案裡的。")
            .setPositiveButton("合併") { _, _ -> applyTerms(VocabTransfer.dedupe(existing + incoming)) }
            .setNegativeButton("取代") { _, _ -> applyTerms(incoming) }
            .setNeutralButton("取消", null)
            .show()
    }

    // ---------- 字典清單：搜尋、逐筆編輯、刪除（照 SayIt v0.15.0 #81 的做法） ----------

    private fun renderVocabList() {
        val all = currentTerms()
        val q = vocabSearch.text.toString().trim()
        val shown = if (q.isEmpty()) all else all.filter { it.contains(q, ignoreCase = true) }
        vocabList.removeAllViews()
        vocabCount.text = when {
            all.isEmpty() -> "字典目前是空的"
            q.isEmpty() -> "共 ${all.size} 個詞"
            else -> "共 ${all.size} 個詞，符合「$q」的有 ${shown.size} 個"
        }
        for (term in shown.take(MAX_VOCAB_ROWS)) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, dp(2), 0, dp(2))
            }
            row.addView(TextView(this).apply {
                text = term
                textSize = 15f
            }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            row.addView(smallButton("編輯") { editTerm(term) })
            row.addView(smallButton("刪除") { deleteTerm(term) })
            vocabList.addView(row)
        }
        if (shown.size > MAX_VOCAB_ROWS) {
            vocabList.addView(info("只顯示前 $MAX_VOCAB_ROWS 個，請用上面的搜尋縮小範圍。"))
        }
    }

    private fun smallButton(label: String, onClick: () -> Unit) = Button(this, null, android.R.attr.buttonStyleSmall).apply {
        text = label
        isAllCaps = false
        setOnClickListener { onClick() }
    }

    private fun editTerm(old: String) {
        val input = EditText(this).apply {
            setText(old)
            isSingleLine = true
            setSelection(old.length)
        }
        AlertDialog.Builder(this)
            .setTitle("編輯常用字")
            .setView(LinearLayout(this).apply {
                setPadding(dp(20), dp(8), dp(20), 0)
                addView(input, LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            })
            .setPositiveButton("儲存") { _, _ ->
                val new = input.text.toString().trim().replace(Regex("\\s+"), " ")
                val terms = currentTerms()
                when {
                    new.isEmpty() -> toast("常用字不能是空的；要刪掉請按「刪除」")
                    new == old -> {}
                    terms.any { it != old && it.equals(new, ignoreCase = true) } ->
                        toast("「$new」已經在字典裡了")
                    else -> applyTerms(terms.map { if (it == old) new else it }, "已把「$old」改成「$new」")
                }
            }
            .setNegativeButton("取消", null)
            .show()
    }

    private fun deleteTerm(term: String) {
        AlertDialog.Builder(this)
            .setMessage("要從字典刪除「$term」嗎？")
            .setPositiveButton("刪除") { _, _ ->
                applyTerms(currentTerms().filter { it != term }, "已刪除「$term」")
            }
            .setNegativeButton("取消", null)
            .show()
    }

    /** 新增單一詞彙：去空白、檢查重複（大小寫視為相同），加到字典最後並立即儲存。 */
    private fun addTerm(input: EditText) {
        val term = input.text.toString().trim().replace(Regex("\\s+"), " ")
        if (term.isEmpty()) { toast("請先輸入常用字"); return }
        val existing = currentTerms()
        if (existing.any { it.equals(term, ignoreCase = true) }) {
            toast("「$term」已經在字典裡了")
            return
        }
        applyTerms(existing + term, "已新增「$term」（共 ${existing.size + 1} 個詞）")
        input.setText("")
    }

    private fun confirmClearVocab() {
        val existing = currentTerms()
        if (existing.isEmpty()) {
            toast("字典目前已經是空的")
            return
        }
        AlertDialog.Builder(this)
            .setTitle("清空字典")
            .setMessage("確定要把目前 ${existing.size} 個詞全部清空嗎？清空後無法復原（建議先匯出備份）。")
            .setPositiveButton("全部清空") { _, _ ->
                applyTerms(emptyList(), "字典已全部清空（0 個詞）")
                if (vocabSearch.text.isNotEmpty()) vocabSearch.setText("")
            }
            .setNegativeButton("取消", null)
            .show()
    }

    private fun applyTerms(terms: List<String>, message: String? = null) {
        vocabInput.setText(terms.joinToString("\n"))
        prefs.vocabulary = vocabInput.text.toString()
        renderVocabList()
        toast(message ?: "字典已更新並儲存（${terms.size} 個詞）")
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        refresh()
    }

    private fun refresh() {
        val micOk = checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        micState.text = if (micOk) "✅ 已授權" else "❌ 尚未授權"

        val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
        val imeOk = imm.enabledInputMethodList.any { it.packageName == packageName }
        imeState.text = if (imeOk) "✅ 已啟用" else "❌ 尚未啟用：在清單裡打開「Say It Out 語音鍵盤」"

        val main = prefs.sttProvider
        mainGroup.check(4000 + LlmProvider.stt.indexOf(main)) // 在使用教學換過的話，回來要跟著變
        keyState.text = if (prefs.hasApiKey()) "✅ ${main.short} key 已設定" else "❌ ${main.short} key 尚未設定"
        setHint(keyInput, main.keyPrompt)
        mainHint.text = Setup.keySteps(main)
        applyKeyButton.text = "申請 key（開啟 ${main.short} 網站）"
        overlayState.text = if (Settings.canDrawOverlays(this)) "✅ 已授權顯示在上層" else "❌ 尚未授權顯示在上層"
        statsView.text = if (prefs.dictations == 0) "還沒有使用紀錄"
        else "已使用 ${prefs.daysUsed} 天（自 ${prefs.firstUseDay.replace('-', '/')} 起）・共輸入 ${"%,d".format(prefs.charsTotal)} 字・${prefs.dictations} 次"
        updatingSwitch = true
        bubbleSwitch.isChecked = BubbleService.running
        bubbleSwitch.text = if (BubbleService.running) "🟢 Say It Out 泡泡：開" else "⚪ Say It Out 泡泡：關"
        updatingSwitch = false
        val p = prefs.llmProvider
        if (p == main) {
            llmKeyState.text = "跟步驟 3 同一家，直接沿用那把 key"
            llmKeyInput.visibility = View.GONE
            llmKeyRow.visibility = View.GONE
            llmApplyButton.visibility = View.GONE
        } else {
            llmKeyState.text = (if (prefs.hasKey(p)) "✅ ${p.short} key 已設定" else "❌ ${p.short} key 尚未設定（沒設定時會直接送出原文）") +
                if (p == LlmProvider.GEMINI) "\n${Setup.GEMINI_NOTICE}" else ""
            llmKeyInput.visibility = View.VISIBLE
            llmKeyRow.visibility = View.VISIBLE
            llmApplyButton.visibility = View.VISIBLE
            llmApplyButton.text = "申請 key（開啟 ${p.short} 網站）"
            setHint(llmKeyInput, p.keyPrompt)
        }
        val todo = listOf(Setup.micOk(this), prefs.hasApiKey(), Setup.overlayOk(this), Setup.autofillOk(this)).count { !it }
        guideButton.text = if (todo == 0) "使用教學" else "使用教學（還有 $todo 項沒開）"
        a11yState.text = if (Setup.autofillOk(this)) "✅ 自動填入已開啟" else "⚪ 自動填入未開啟（使用剪貼簿）"
    }

    // ---------- 最上方固定列：泡泡開關＋目錄 ----------

    private fun pinnedBar(): View {
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(8), dp(16), dp(8))
            setBackgroundColor(0x14000000)
        }
        bubbleSwitch = Switch(this).apply {
            textSize = 17f
            setTypeface(typeface, Typeface.BOLD)
            setOnCheckedChangeListener { _, on ->
                if (updatingSwitch) return@setOnCheckedChangeListener
                if (on) startBubble() else {
                    stopService(Intent(this@SettingsActivity, BubbleService::class.java))
                }
                postDelayed({ refresh() }, 500)
            }
        }
        bar.addView(bubbleSwitch)
        statsView = TextView(this).apply {
            textSize = 13f
            compoundDrawablePadding = dp(6)
            gravity = Gravity.CENTER_VERTICAL
            setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.ic_trend, 0, 0, 0)
            compoundDrawableTintList = textColors
        }
        bar.addView(statsView)
        bar.addView(CheckBox(this).apply {
            text = "打開本 app 時自動啟動泡泡"
            textSize = 13f
            isChecked = prefs.autoStartBubble
            setOnCheckedChangeListener { _, on -> prefs.autoStartBubble = on }
        })
        guideButton = button("使用教學") { startActivity(Intent(this, GuideActivity::class.java)) }
        bar.addView(guideButton)
        val chips = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        for ((label, target) in sections) {
            chips.addView(TextView(this).apply {
                text = label
                textSize = 14f
                setPadding(dp(12), dp(6), dp(12), dp(6))
                background = GradientDrawable().apply {
                    cornerRadius = dp(16).toFloat()
                    setColor(0x22000000)
                }
                setOnClickListener { scroll.smoothScrollTo(0, (target.top - dp(8)).coerceAtLeast(0)) }
            }, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { marginEnd = dp(6) })
        }
        bar.addView(HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            setPadding(0, dp(4), 0, 0)
            addView(chips)
        })
        return bar
    }

    private fun showRaw(title: String, res: Int) {
        val text = runCatching {
            resources.openRawResource(res).bufferedReader(Charsets.UTF_8).use { it.readText() }
        }.getOrDefault("讀取失敗")
        val tv = TextView(this).apply {
            this.text = text
            textSize = 13f
            setTextIsSelectable(true)
            setPadding(dp(20), dp(12), dp(20), dp(12))
        }
        AlertDialog.Builder(this)
            .setTitle(title)
            .setView(ScrollView(this).apply { addView(tv) })
            .setPositiveButton("關閉", null)
            .show()
    }

    private fun requestAddTile() {
        if (Build.VERSION.SDK_INT < 33) return
        val sbm = getSystemService(StatusBarManager::class.java)
        sbm.requestAddTileService(
            ComponentName(this, BubbleTileService::class.java),
            "Say It Out 泡泡",
            Icon.createWithResource(this, R.drawable.ic_mic),
            mainExecutor
        ) { result ->
            val msg = when (result) {
                StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED -> "已加到快速設定"
                StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED -> "快速設定裡已經有了"
                StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_NOT_ADDED -> "沒有加入"
                else -> "這支手機不支援自動加入，請手動：下拉通知欄 → 鉛筆圖示 → 拖進「Say It Out 泡泡」"
            }
            toast(msg)
        }
    }

    /** 長按「Say It Out 泡泡」圖示也能看到啟動／關閉捷徑。 */
    private fun publishDynamicShortcuts() {
        runCatching {
            val sm = getSystemService(ShortcutManager::class.java) ?: return
            val target = ComponentName(this, BubbleLauncherActivity::class.java)
            fun sc(id: String, label: String, action: String) = ShortcutInfo.Builder(this, id)
                .setShortLabel(label)
                .setIcon(Icon.createWithResource(this, R.drawable.ic_bubble_launcher))
                .setActivity(target)
                .setIntent(Intent(action).setClass(this, BubbleLauncherActivity::class.java))
                .build()
            sm.setDynamicShortcuts(listOf(
                sc("dyn_start", "啟動泡泡", BubbleLauncherActivity.ACTION_START),
                sc("dyn_stop", "關閉泡泡", BubbleLauncherActivity.ACTION_STOP_UI)
            ))
        }
    }

    private fun startBubble() {
        when {
            checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED ->
                toast("請先完成步驟 1：授權麥克風")
            !prefs.hasApiKey() -> toast("請先完成步驟 3：設定 ${prefs.sttProvider.short} API key")
            !Settings.canDrawOverlays(this) -> toast("請先授權「顯示在其他應用程式上層」")
            else -> {
                // 必須在 app 開著的時候啟動，Android 才允許泡泡在背景使用麥克風
                startForegroundService(Intent(this, BubbleService::class.java))
            }
        }
    }

    /** 放開輸入框並收起鍵盤。游標還留在某個輸入框時，下面的選項一變，畫面就會跳回那個輸入框。 */
    private fun dropFocus() {
        val v = currentFocus ?: return
        (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager).hideSoftInputFromWindow(v.windowToken, 0)
        v.clearFocus()
    }

    private fun setHint(e: EditText, h: String) {
        if (e.hint?.toString() != h) e.hint = h
    }

    // ---------- 模型選項 ----------

    private fun optionButton(viewId: Int, m: ModelOption) = RadioButton(this).apply {
        id = viewId
        val full = "${m.name}\n${m.note}"
        text = SpannableString(full).apply {
            setSpan(RelativeSizeSpan(0.82f), m.name.length + 1, full.length, 0)
        }
        setPadding(paddingLeft, dp(4), paddingRight, dp(4))
    }

    /** ① 轉文字的模型清單，跟著步驟 3 選的服務變。 */
    private fun buildSttOptions() {
        val p = prefs.sttProvider
        val options = Models.forStt(p)
        sttHeader.text = "① 轉文字模型（${p.short}）"
        sttGroup.setOnCheckedChangeListener(null)
        sttGroup.clearCheck() // 先清掉，不然新清單的同一個位置不會亮
        sttGroup.removeAllViews()
        for ((i, m) in options.withIndex()) sttGroup.addView(optionButton(3000 + i, m))
        sttGroup.check(3000 + options.indexOfFirst { it.id == prefs.sttModel(p) })
        sttGroup.setOnCheckedChangeListener { _, id ->
            options.getOrNull(id - 3000)?.let { prefs.setSttModel(p, it.id); toast("轉文字模型：${it.name}") }
        }
    }

    /** key 明顯是別家的就不存，免得把 key 傳給不對的公司。回傳 true＝擋下。 */
    private fun wrongKey(k: String, p: LlmProvider): Boolean {
        val owner = LlmProvider.ofKey(k)
        if (owner != null && owner != p) {
            Toast.makeText(this, "這是 ${owner.short} 的 key，這裡要貼 ${p.short} 的，沒有儲存", Toast.LENGTH_LONG).show()
            return true
        }
        if (owner == null && p.keyHint.isNotEmpty()) toast("提醒：${p.short} key 通常是 ${p.keyHint} 開頭，已照樣儲存")
        return false
    }

    private fun buildModelOptions(p: LlmProvider) {
        val options = Models.forProvider(p)
        modelGroup.setOnCheckedChangeListener(null)
        modelGroup.clearCheck() // 先清掉，不然新清單的同一個位置不會亮
        modelGroup.removeAllViews()
        for ((i, m) in options.withIndex()) modelGroup.addView(optionButton(2000 + i, m))
        modelGroup.addView(optionButton(2999, ModelOption(Models.CUSTOM, "自訂", "手動輸入模型名稱（有新模型、清單還沒更新時用）")))
        val saved = prefs.model(p)
        val idx = options.indexOfFirst { it.id == saved }
        if (idx >= 0) {
            modelGroup.check(2000 + idx)
            modelInput.visibility = View.GONE
        } else {
            modelGroup.check(2999)
            modelInput.setText(saved)
            modelInput.visibility = View.VISIBLE
        }
        modelGroup.setOnCheckedChangeListener { _, id ->
            if (id == 2999) {
                modelInput.visibility = View.VISIBLE
            } else if (id >= 2000) {
                modelInput.visibility = View.GONE
                options.getOrNull(id - 2000)?.let { prefs.setModel(p, it.id); toast("整理模型：${it.name}") }
            }
        }
    }

    private fun saveCustomModelIfAny() {
        if (modelGroup.checkedRadioButtonId == 2999) {
            val m = modelInput.text.toString().trim()
            if (m.isNotEmpty()) prefs.setModel(prefs.llmProvider, m)
        }
    }

    private fun saveLlmKey() {
        val p = prefs.llmProvider
        val k = llmKeyInput.text.toString().trim()
        if (k.isEmpty()) { toast("請先貼上 key"); return }
        if (wrongKey(k, p)) return
        prefs.saveApiKey(k, p)
        saveCustomModelIfAny()
        llmKeyInput.setText("")
        dropFocus()
        refresh()
        toast("${p.short} key 已加密儲存")
    }

    private fun saveKey() {
        val k = keyInput.text.toString().trim()
        if (k.isEmpty()) { toast("請先貼上 key"); return }
        val p = prefs.sttProvider
        if (wrongKey(k, p)) return
        prefs.saveApiKey(k, p)
        keyInput.setText("")
        dropFocus()
        refresh()
        toast("${p.short} key 已加密儲存")
    }

    private fun saveSettings() {
        prefs.vocabulary = vocabInput.text.toString()
        prefs.cleanupPrompt = promptInput.text.toString().ifBlank { Prompts.DEFAULT_CLEANUP }
        saveCustomModelIfAny()
        prefs.cleanupEnabled = cleanupSwitch.isChecked
        prefs.autoSwitchBack = autoSwitch.isChecked
        toast("設定已儲存（常用字 ${prefs.terms().size} 個）")
    }

    private fun versionLabel(): String = runCatching {
        packageManager.getPackageInfo(packageName, 0).versionName
    }.getOrNull() ?: ""

    // ---------- 小工具 ----------

    private fun section(nav: String, title: String): TextView =
        header(title).also { sections.add(nav to it) }

    private fun header(t: String) = TextView(this).apply {
        text = t
        textSize = 18f
        setTypeface(typeface, Typeface.BOLD)
        setPadding(0, dp(20), 0, dp(4))
    }

    private fun info(t: String = "") = TextView(this).apply {
        text = t
        textSize = 14f
        setPadding(0, dp(2), 0, dp(4))
    }

    private fun button(label: String, onClick: () -> Unit) = Button(this).apply {
        text = label
        isAllCaps = false
        setOnClickListener { onClick() }
    }

    private fun multiline(initial: String, lines: Int) = EditText(this).apply {
        setText(initial)
        inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
        minLines = lines
        gravity = Gravity.TOP or Gravity.START
        isSingleLine = false
    }

    private fun weight() = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)

    private fun toast(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()

    companion object {
        private const val REQ_MIC = 1
        const val EXTRA_TARGET = "target"
        private const val REQ_NOTIF = 2
        private const val REQ_EXPORT = 3
        private const val MAX_VOCAB_ROWS = 200
        private const val REQ_IMPORT = 4
    }
}
