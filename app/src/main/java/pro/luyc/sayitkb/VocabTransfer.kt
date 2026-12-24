package pro.luyc.sayitkb

import org.json.JSONArray
import org.json.JSONObject

/**
 * 字典匯入／匯出。格式與 SayIt 桌面版相容（chenjackle45/SayIt 的 vocabularyTransfer.ts）：
 * - 匯出：JSON {"format":"sayit-dictionary","version":1,"exportedAt":...,"terms":[{"term","weight","source"}]}
 * - 匯入：SayIt JSON；.csv 取第一欄；其他純文字用換行／逗號／頓號分隔
 */
object VocabTransfer {
    private const val FORMAT = "sayit-dictionary"
    const val MAX_ENTRIES = 5000

    fun export(terms: List<String>): String {
        val arr = JSONArray()
        for (t in terms) {
            arr.put(JSONObject().put("term", t).put("weight", 1).put("source", "manual"))
        }
        return JSONObject()
            .put("format", FORMAT)
            .put("version", 1)
            .put("exportedAt", java.time.Instant.now().toString())
            .put("terms", arr)
            .toString(2)
    }

    /** 解析匯入檔；回傳去重後的詞條。格式錯誤丟 IllegalArgumentException（訊息是中文）。 */
    fun parse(fileName: String, content: String): List<String> {
        val text = content.removePrefix("﻿")
        val raw: List<String> = when {
            fileName.endsWith(".json", true) || text.trimStart().startsWith("{") -> {
                val obj = runCatching { JSONObject(text) }.getOrElse {
                    throw IllegalArgumentException("JSON 格式錯誤")
                }
                val arr = obj.optJSONArray("terms")
                    ?: throw IllegalArgumentException("不是 SayIt 字典檔（找不到 terms）")
                (0 until arr.length()).mapNotNull { i ->
                    when (val item = arr.opt(i)) {
                        is JSONObject -> item.optString("term", "")
                        is String -> item
                        else -> null
                    }
                }
            }
            fileName.endsWith(".csv", true) -> text.lines().map {
                it.split(",").first().trim().removeSurrounding("\"")
            }
            else -> text.split(Regex("[,，、;；\\r\\n]"))
        }
        val result = dedupe(raw)
        if (result.size > MAX_ENTRIES) throw IllegalArgumentException("詞條超過 $MAX_ENTRIES 個，請拆成幾個檔案")
        return result
    }

    /** 去除空白、折疊內部空白，大小寫不同視為同一詞，保留先出現者。 */
    fun dedupe(terms: List<String>): List<String> {
        val seen = HashSet<String>()
        val out = ArrayList<String>()
        for (t in terms) {
            val term = t.trim().replace(Regex("\\s+"), " ")
            if (term.isEmpty()) continue
            if (seen.add(term.lowercase())) out.add(term)
        }
        return out
    }
}
