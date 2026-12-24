package pro.luyc.sayitkb

import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID

class GroqException(message: String) : Exception(message)

/** 可選的 AI 整理服務。轉文字（Whisper）一律用 Groq。 */
enum class LlmProvider(val id: String, val label: String, val defaultModel: String, val keyHint: String) {
    GROQ("groq", "Groq（預設，最快）", "openai/gpt-oss-120b", "gsk_"),
    ANTHROPIC("anthropic", "Claude", "claude-haiku-5-5", "sk-ant-"),
    OPENAI("openai", "OpenAI", "gpt-6-luna", "sk-");

    companion object {
        fun of(id: String?): LlmProvider = values().firstOrNull { it.id == id } ?: GROQ
    }
}

/** Groq 轉文字（Whisper）。參數照 SayIt 桌面版。 */
object GroqClient {
    private const val BASE = "https://api.groq.com/openai/v1"
    const val WHISPER_MODEL = "whisper-large-v3"

    fun transcribe(apiKey: String, audio: File, prompt: String?, model: String = WHISPER_MODEL): String {
        val boundary = "----SayItKb" + UUID.randomUUID().toString().replace("-", "")
        val body = ByteArrayOutputStream()

        fun field(name: String, value: String) {
            body.write("--$boundary\r\n".toByteArray())
            body.write("Content-Disposition: form-data; name=\"$name\"\r\n\r\n".toByteArray())
            body.write(value.toByteArray(Charsets.UTF_8))
            body.write("\r\n".toByteArray())
        }

        field("model", model)
        field("language", "zh")
        field("response_format", "json")
        field("temperature", "0")
        if (!prompt.isNullOrBlank()) field("prompt", prompt)

        body.write("--$boundary\r\n".toByteArray())
        body.write(
            "Content-Disposition: form-data; name=\"file\"; filename=\"audio.m4a\"\r\n".toByteArray()
        )
        body.write("Content-Type: audio/mp4\r\n\r\n".toByteArray())
        body.write(audio.readBytes())
        body.write("\r\n--$boundary--\r\n".toByteArray())

        val json = Http.post(
            "Groq",
            "$BASE/audio/transcriptions",
            mapOf("Authorization" to "Bearer $apiKey"),
            "multipart/form-data; boundary=$boundary",
            body.toByteArray(),
            readTimeoutMs = 60_000
        )
        return JSONObject(json).optString("text", "").trim()
    }
}

/** AI 整理：Groq / Claude / OpenAI 三選一。各家參數照 SayIt 的 llmProvider.ts。 */
object LlmClient {

    fun cleanup(provider: LlmProvider, apiKey: String, model: String, systemPrompt: String, raw: String): String {
        val text = when (provider) {
            LlmProvider.ANTHROPIC -> anthropic(apiKey, model, systemPrompt, raw)
            else -> openAiCompatible(provider, apiKey, model, systemPrompt, raw)
        }
        return text.replace(Regex("<think>[\\s\\S]*?</think>"), "").trim()
    }

    private fun openAiCompatible(
        provider: LlmProvider, apiKey: String, model: String, systemPrompt: String, raw: String
    ): String {
        val messages = JSONArray()
            .put(JSONObject().put("role", "system").put("content", systemPrompt))
            .put(JSONObject().put("role", "user").put("content", raw))
        val req = JSONObject().put("model", model).put("messages", messages)
        val url: String
        if (provider == LlmProvider.OPENAI) {
            url = "https://api.openai.com/v1/chat/completions"
            // GPT-5.x 是推理模型：不接受自訂 temperature，用 reasoning_effort=none 關掉推理（SayIt 實測）
            req.put("reasoning_effort", "none")
            req.put("max_completion_tokens", 4096)
        } else {
            url = "https://api.groq.com/openai/v1/chat/completions"
            req.put("temperature", 0.1)
            req.put("max_tokens", 4096)
            if (model.startsWith("openai/gpt-oss")) {
                // gpt-oss：不回傳推理、推理強度最低（SayIt 同設定）
                req.put("include_reasoning", false)
                req.put("reasoning_effort", "low")
            } else if (model.startsWith("qwen/")) {
                req.put("reasoning_effort", "none")
            }
        }
        val json = Http.post(
            provider.label, url,
            mapOf("Authorization" to "Bearer $apiKey"),
            "application/json; charset=utf-8",
            req.toString().toByteArray(Charsets.UTF_8),
            readTimeoutMs = 30_000
        )
        return JSONObject(json)
            .getJSONArray("choices").getJSONObject(0)
            .getJSONObject("message").optString("content", "")
    }

    private fun anthropic(apiKey: String, model: String, systemPrompt: String, raw: String): String {
        val req = JSONObject()
            .put("model", model)
            .put("max_tokens", 4096)
            .put("temperature", 0.1)
            .put("system", systemPrompt)
            .put("messages", JSONArray().put(JSONObject().put("role", "user").put("content", raw)))
        val json = Http.post(
            "Claude", "https://api.anthropic.com/v1/messages",
            mapOf("x-api-key" to apiKey, "anthropic-version" to "2023-06-01"),
            "application/json; charset=utf-8",
            req.toString().toByteArray(Charsets.UTF_8),
            readTimeoutMs = 30_000
        )
        val content = JSONObject(json).getJSONArray("content")
        val sb = StringBuilder()
        for (i in 0 until content.length()) {
            val block = content.getJSONObject(i)
            if (block.optString("type") == "text") sb.append(block.optString("text"))
        }
        return sb.toString()
    }
}

internal object Http {
    fun post(
        service: String,
        url: String,
        headers: Map<String, String>,
        contentType: String,
        payload: ByteArray,
        readTimeoutMs: Int
    ): String {
        val conn = URL(url).openConnection() as HttpURLConnection
        try {
            conn.requestMethod = "POST"
            conn.connectTimeout = 15_000
            conn.readTimeout = readTimeoutMs
            conn.doOutput = true
            for ((k, v) in headers) conn.setRequestProperty(k, v)
            conn.setRequestProperty("Content-Type", contentType)
            conn.setFixedLengthStreamingMode(payload.size)
            conn.outputStream.use { it.write(payload) }

            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
            if (code !in 200..299) throw GroqException(describeError(service, code, text))
            return text
        } catch (e: GroqException) {
            throw e
        } catch (e: java.net.SocketTimeoutException) {
            throw GroqException("$service 連線逾時，請檢查網路")
        } catch (e: java.io.IOException) {
            throw GroqException("$service 網路錯誤：${e.message ?: e.javaClass.simpleName}")
        } finally {
            conn.disconnect()
        }
    }

    private fun describeError(service: String, code: Int, body: String): String {
        val apiMsg = runCatching {
            JSONObject(body).getJSONObject("error").optString("message")
        }.getOrNull()?.takeIf { it.isNotBlank() }
        return when (code) {
            401 -> "$service API key 無效（401），請到設定頁重新貼上"
            404 -> "$service 找不到這個模型（404），請檢查模型名稱"
            413 -> "錄音檔太大（413），請講短一點"
            429 -> "$service 用量暫時達上限（429），稍後再試"
            else -> "$service 錯誤 $code：" + (apiMsg ?: body.take(120))
        }
    }
}
