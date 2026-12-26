package pro.luyc.sayitkb

import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import android.os.SystemClock
import java.io.File

/** 錄音器：鍵盤和泡泡共用。 */
class AudioRecorder(private val context: Context) {
    private var recorder: MediaRecorder? = null
    var file: File? = null
        private set
    private var startedAt = 0L

    val isRecording: Boolean get() = recorder != null
    val elapsedMs: Long get() = if (startedAt == 0L) 0L else SystemClock.elapsedRealtime() - startedAt

    /** 開始錄音。成功回傳 null，失敗回傳錯誤訊息。 */
    fun start(onMaxReached: () -> Unit): String? {
        val f = File(context.cacheDir, "rec-${SystemClock.elapsedRealtime()}.m4a")
        val r = if (Build.VERSION.SDK_INT >= 31) MediaRecorder(context)
        else @Suppress("DEPRECATION") MediaRecorder()
        return try {
            r.setAudioSource(MediaRecorder.AudioSource.VOICE_RECOGNITION)
            r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            r.setAudioSamplingRate(16_000)
            r.setAudioChannels(1)
            r.setAudioEncodingBitRate(48_000)
            r.setMaxDuration(MAX_RECORD_MS)
            r.setOnInfoListener { _, what, _ ->
                if (what == MediaRecorder.MEDIA_RECORDER_INFO_MAX_DURATION_REACHED) onMaxReached()
            }
            r.setOutputFile(f.absolutePath)
            r.prepare()
            r.start()
            recorder = r
            file = f
            startedAt = SystemClock.elapsedRealtime()
            null
        } catch (e: Exception) {
            r.release()
            f.delete()
            "麥克風啟動失敗：${e.message ?: e.javaClass.simpleName}"
        }
    }

    /** 停止錄音；回傳是否留下可用的檔案。 */
    fun stop(): Boolean {
        val r = recorder ?: return false
        recorder = null
        return try {
            r.stop(); true
        } catch (e: RuntimeException) {
            false // 錄太短時 stop() 會丟例外
        } finally {
            r.release()
        }
    }

    fun cancel() {
        if (recorder != null) stop()
        file?.delete()
        file = null
        startedAt = 0L
    }

    companion object {
        const val MAX_RECORD_MS = 5 * 60 * 1000 // 5 分鐘，遠低於 Groq、OpenAI 的 25 MB 上限
        const val MIN_RECORD_MS = 400L
    }
}

/** 轉文字＋整理的整條流程。在背景執行緒呼叫（會阻塞）。 */
object Dictation {

    class Outcome(val text: String?, val status: String)

    fun run(prefs: Prefs, audio: File, durationMs: Long, onProgress: (String) -> Unit): Outcome {
        val outcome = runInner(prefs, audio, durationMs, onProgress)
        outcome.text?.let { runCatching { prefs.recordUse(it) } }
        return outcome
    }

    private fun runInner(prefs: Prefs, audio: File, durationMs: Long, onProgress: (String) -> Unit): Outcome {
        val stt = prefs.sttProvider
        val apiKey = prefs.apiKey(stt) ?: return Outcome(null, "還沒設定 ${stt.short} API key")
        val terms = prefs.terms()
        try {
            val raw = Hant.convert(
                SttClient.transcribe(stt, apiKey, audio, terms, prefs.sttModel(stt))
            ).trim()

            // 幻覺防護（SayIt 第一層）：不到 1 秒卻吐出一長串字，視為幻覺
            if (raw.isEmpty() || (durationMs < 1000 && raw.length > 10)) {
                return Outcome(null, "沒聽到內容，沒有送出")
            }
            if (!prefs.cleanupEnabled) return Outcome(raw, "完成")

            val provider = prefs.llmProvider
            val llmKey = prefs.apiKey(provider)
                ?: return Outcome(raw, "完成（${provider.short} 的 API key 還沒設定，已用原文）")
            onProgress("整理中…")
            return try {
                val prompt = prefs.cleanupPrompt
                val cleaned = Prompts.stripTranscriptTag(LlmClient.cleanup(
                    provider, llmKey, prefs.model(provider),
                    Prompts.buildSystemPrompt(prompt, terms), Prompts.wrapTranscript(prompt, raw)
                ))
                // 校對只會加標點，長度暴增 2 倍以上代表 AI 在「回答」而不是整理（SayIt 同規則）
                if (cleaned.isNotEmpty() && cleaned.length <= raw.length * 2) Outcome(cleaned, "完成")
                else Outcome(raw, "完成（整理結果異常，已改用原文）")
            } catch (e: Exception) {
                Outcome(raw, "完成（整理失敗，已改用原文：${e.message}）")
            }
        } catch (e: Exception) {
            return Outcome(null, "失敗：${e.message ?: e.javaClass.simpleName}")
        } finally {
            audio.delete()
        }
    }
}
