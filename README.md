# Say It Out（Android 語音鍵盤＋泡泡）

Android 版的 SayIt 風格語音輸入：一個只有麥克風的語音鍵盤，講完會整理成繁體中文，直接送進目前在打字的 app。

流程：錄音 → 語音轉文字（Groq、Gemini 或 OpenAI）→ 簡轉繁 → AI 整理（Groq、Gemini、OpenAI 或 Claude）→ 輸入框

## 安裝（手機）
1. 到這個 repo 的 [Releases](../../releases)，下載最新的 `SayItKeyboard-N.apk` 並安裝。第一次安裝時要允許瀏覽器「安裝不明應用程式」。
2. 打開「Say It Out」app，照步驟 1～3 設定：授權麥克風 → 啟用鍵盤 → 選一家 AI 服務（Groq、Gemini 或 OpenAI），貼上那家的 API key。
3. 平常一樣用 Gboard 打字；要講話時點鍵盤切換鈕（地球或鍵盤圖示）切到「Say It Out 語音鍵盤」。

## 使用
- **按住**大麥克風講話，放開就送出。
- 或**點一下**開始錄音，講完**再點一下**結束。
- 下排按鍵：⌨ 切回原本的鍵盤、空白、⌫ 刪除、↵ 換行或送出、⚙ 設定。
- 預設送出後會自動切回原本的鍵盤，可以在設定頁關掉。

## 泡泡模式（不用切換輸入法）
- 在設定頁授權「顯示在其他應用程式上層」，然後按「啟動泡泡」。泡泡一定要從設定頁啟動，Android 才會允許它在背景使用麥克風。
- 在任何 app 裡，**點一下泡泡**開始錄音（泡泡變紅），**再點一下**送出（泡泡變橘色，代表處理中）。泡泡可以拖曳移動位置。
- 送字有兩種方式：
  - 預設會把文字放進剪貼簿，你點 Gboard 的剪貼簿建議就能貼上。
  - 如果開了「自動填入」（無障礙權限），會直接把文字填進輸入框。Android 13 以上要先到應用程式資訊頁 → 右上角 ⋮ →「允許受限制的設定」，才打得開這個權限。
- 要關掉泡泡：**把泡泡拖到畫面下方的 ✕ 再放開**；或按通知列上的「關閉泡泡」；或在設定頁按「關閉泡泡」。
- 快速啟動泡泡，有三種方式：
  - 主畫面的「Say It Out 泡泡」圖示：點一下開，再點一下關。
  - 長按「Say It Out」app 圖示，選「啟動泡泡」或「關閉泡泡」。
  - 從通知欄的「快速設定」，點「Say It Out 泡泡」磚來開關。第一次要先在設定頁按「把磚加到快速設定」。
- 設定頁最上方固定有泡泡開關，也可以勾選「打開本 app 時自動啟動泡泡」。

## 隱私
- 需要自備 Groq、Google Gemini 或 OpenAI 的 API key（擇一）。key 只存在你的手機上，用 Android Keystore 加密保存。
- 錄音會傳到你選用的 Groq、Gemini 或 OpenAI 轉成文字，文字會傳到你選用的 AI 服務整理。開發者沒有伺服器，收不到你的內容。Gemini 免費方案的內容會被 Google 用來改進產品。
- 完整內容見 [隱私權政策](./PRIVACY.md)。

## 自己編譯
需要 JDK 17、Android SDK 36、Gradle 8.11.1：
```
gradle assembleFullRelease
```
沒有提供簽章檔時會用 Android 的測試簽章，所以自己編的版本不能直接覆蓋官方版，要先解除安裝。

## 贊助
這個 App 可以免費使用。用得開心的話，歡迎[贊助](https://p.ecpay.com.tw/BCE3BD8)，完全自願。

## 授權與致謝
- © 2026 盧育成 (LuYC), Yuchen Lu，採用 [MIT 授權](./LICENSE)。
- AI 整理的提示詞、詞彙的帶法和防幻覺規則，取自或改寫自 [SayIt](https://github.com/chenjackle45/SayIt)（MIT License，Copyright (c) 2026 Tai-Cheng Chen）。感謝原作者。
- 完整的第三方授權聲明見 [THIRD_PARTY_NOTICES.md](./THIRD_PARTY_NOTICES.md)。
- 這不是 SayIt 的官方 Android 版。
