package pro.luyc.sayitkb

/**
 * 可選模型清單（設定頁用選項選，不用手打）。
 * 清單與價格依：Groq 官方模型頁（2026-11-14 查）＋ SayIt 桌面版 0.14.3 的 modelRegistry.ts（2026-11-13）。
 * 價格單位：每 100 萬 token（輸入／輸出）美元；一次語音輸入通常只用幾百 token，費用極低。
 */
data class ModelOption(val id: String, val name: String, val note: String)

object Models {

    const val CUSTOM = "__custom__"

    private val groqStt = listOf(
        ModelOption("whisper-large-v3", "Whisper Large V3（預設）", "最準確・每小時錄音 $0.111"),
        ModelOption("whisper-large-v3-turbo", "Whisper Large V3 Turbo", "較快、便宜約 1/3・準確度略低・每小時 $0.04"),
    )

    /** OpenAI 官方建議的錄音轉文字模型（舊的 whisper-1、gpt-4o-transcribe 系列 2027-02-26 關閉）。 */
    private val openAiStt = listOf(
        ModelOption("gpt-transcribe", "GPT Transcribe（預設）", "每小時錄音 $0.27"),
    )

    /** 價格查自 Google 官方價目表（2026-12-26）；3.8 Flash 標 2027-01-01 起的價格。轉文字和整理用同一份。 */
    private val gemini = listOf(
        ModelOption("gemini-3.5-flash-lite", "Gemini 3.5 Flash-Lite（預設）", "最快・便宜・有免費方案（付費 $0.30／$2.50）"),
        ModelOption("gemini-3.8-flash", "Gemini 3.8 Flash", "品質較高・較慢・有免費方案（付費 $1.50／$7.50）"),
    )

    fun forStt(p: LlmProvider): List<ModelOption> = when (p) {
        LlmProvider.OPENAI -> openAiStt
        LlmProvider.GEMINI -> gemini
        else -> groqStt
    }

    fun forProvider(p: LlmProvider): List<ModelOption> = when (p) {
        LlmProvider.GROQ -> listOf(
            ModelOption("openai/gpt-oss-120b", "GPT OSS 120B（預設）", "穩定正式版・快・便宜（$0.15／$0.60）"),
            ModelOption("openai/gpt-oss-20b", "GPT OSS 20B", "最快・最便宜（$0.075／$0.30）・整理品質略低"),
            ModelOption("qwen/qwen3.8-27b", "Qwen3.8 27B（預覽版）", "電腦版 SayIt 目前的預設・較貴（$0.80／$4.00）・預覽版可能突然下架"),
        )
        LlmProvider.ANTHROPIC -> listOf(
            ModelOption("claude-haiku-5-5", "Claude Haiku 5.5（預設）", "新一代・快・便宜（$0.10／$0.50）"),
            ModelOption("claude-haiku-4-5-20251001", "Claude Haiku 4.5", "上一代・較貴（$1／$5）"),
        )
        LlmProvider.OPENAI -> listOf(
            ModelOption("gpt-6-luna", "GPT-6 Luna（預設）", "最快・最便宜（$0.10／$0.50）"),
            ModelOption("gpt-5.6-luna", "GPT-5.6 Luna", "品質較高・較貴（$0.20／$1.20）"),
        )
        LlmProvider.GEMINI -> gemini
    }
}
