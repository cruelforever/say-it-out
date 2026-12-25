# 第三方授權聲明（Third-Party Notices）

本專案部分內容來自以下開源專案。依各自授權條款，附上原始著作權聲明與授權全文。

## SayIt（chenjackle45/SayIt）— MIT License

來源：https://github.com/chenjackle45/SayIt

使用範圍：
- `app/src/main/java/pro/luyc/sayitkb/Prompts.kt` ：預設提示詞改寫自 SayIt 的繁中（zh-TW）校對提示詞；`LEGACY_DEFAULT_CLEANUP` 逐字保留 SayIt 舊版原文
- 詞彙附加格式、Groq／Claude／OpenAI 的 API 參數設定、防幻覺規則、字典匯入／匯出的 JSON 格式：參考 SayIt 的做法，在 Android 上重新撰寫

```
MIT License

Copyright (c) 2026 Tai-Cheng Chen

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all
copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
SOFTWARE.
```

## Material Icons（Google）— Apache License 2.0

`app/src/main/res/drawable/ic_mic.xml` 的麥克風圖形取自 Material Icons 的「mic」。授權全文：https://www.apache.org/licenses/LICENSE-2.0
