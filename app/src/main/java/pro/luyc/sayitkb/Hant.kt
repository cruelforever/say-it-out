package pro.luyc.sayitkb

import android.icu.text.Transliterator

/**
 * 簡體 → 繁體（字元級）。SayIt 桌面版用 OpenCC；手機版改用 Android 內建 ICU，
 * 不加任何外部套件。若這台手機的 ICU 沒帶 Hans-Hant 資料，就原樣回傳（交給 AI 整理那步轉繁）。
 */
object Hant {
    private val transliterator: Transliterator? by lazy {
        runCatching { Transliterator.getInstance("Hans-Hant") }.getOrNull()
    }

    val available: Boolean get() = transliterator != null

    fun convert(text: String): String {
        if (text.isEmpty()) return text
        return transliterator?.let { runCatching { it.transliterate(text) }.getOrNull() } ?: text
    }
}
