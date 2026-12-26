package pro.luyc.sayitkb

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

class Prefs(context: Context) {
    private val sp = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    var vocabulary: String
        get() = sp.getString("vocabulary", "") ?: ""
        set(v) = sp.edit().putString("vocabulary", v).apply()

    var cleanupPrompt: String
        get() {
            val saved = sp.getString("cleanup_prompt", null)
            // 沒存過，或存的是舊版預設（沒自己改過）：用目前的預設
            return if (saved == null || saved.trim() == Prompts.LEGACY_DEFAULT_CLEANUP.trim()) Prompts.DEFAULT_CLEANUP
            else saved
        }
        set(v) {
            // 跟預設一樣就不另外存，以後預設更新時才會跟著更新
            val e = sp.edit()
            if (v.trim() == Prompts.DEFAULT_CLEANUP.trim()) e.remove("cleanup_prompt") else e.putString("cleanup_prompt", v)
            e.apply()
        }

    var cleanupEnabled: Boolean
        get() = sp.getBoolean("cleanup_enabled", true)
        set(v) = sp.edit().putBoolean("cleanup_enabled", v).apply()

    var autoSwitchBack: Boolean
        get() = sp.getBoolean("auto_switch_back", true)
        set(v) = sp.edit().putBoolean("auto_switch_back", v).apply()

    var bubbleX: Int
        get() = sp.getInt("bubble_x", -1)
        set(v) = sp.edit().putInt("bubble_x", v).apply()

    var bubbleY: Int
        get() = sp.getInt("bubble_y", -1)
        set(v) = sp.edit().putInt("bubble_y", v).apply()

    /** 詞彙：可用換行、逗號、頓號分隔。 */
    fun terms(): List<String> =
        vocabulary.split(Regex("[,，、;；\\n]"))
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()

    // ---------- API keys（各家分開存、都加密） ----------

    private fun keyName(p: LlmProvider) =
        if (p == LlmProvider.GROQ) "api_key_enc" else "api_key_enc_${p.id}"

    fun saveApiKey(key: String, p: LlmProvider) {
        sp.edit().putString(keyName(p), SecretBox.encrypt(key.trim())).apply()
    }

    fun clearApiKey(p: LlmProvider) {
        sp.edit().remove(keyName(p)).apply()
    }

    fun apiKey(p: LlmProvider): String? {
        val enc = sp.getString(keyName(p), null) ?: return null
        return runCatching { SecretBox.decrypt(enc) }.getOrNull()?.takeIf { it.isNotBlank() }
    }

    fun hasKey(p: LlmProvider): Boolean = apiKey(p) != null

    // ---------- AI 整理服務 ----------

    var llmProvider: LlmProvider
        get() = LlmProvider.of(sp.getString("llm_provider", null))
        set(v) = sp.edit().putString("llm_provider", v.id).apply()

    fun model(p: LlmProvider): String =
        sp.getString("llm_model_${p.id}", null)?.takeIf { it.isNotBlank() } ?: p.defaultModel

    fun setModel(p: LlmProvider, m: String) {
        sp.edit().putString("llm_model_${p.id}", m.trim()).apply()
    }

    /** 泡泡只在鍵盤打開時顯示（需要自動填入服務才偵測得到鍵盤）。 */
    var bubbleOnlyWithKeyboard: Boolean
        get() = sp.getBoolean("bubble_only_with_keyboard", true)
        set(v) = sp.edit().putBoolean("bubble_only_with_keyboard", v).apply()

    var guideSeen: Boolean
        get() = sp.getBoolean("guide_seen", false)
        set(v) = sp.edit().putBoolean("guide_seen", v).apply()

    var autoStartBubble: Boolean
        get() = sp.getBoolean("auto_start_bubble", false)
        set(v) = sp.edit().putBoolean("auto_start_bubble", v).apply()

    // ---------- 使用統計 ----------

    val daysUsed: Int get() = sp.getInt("stat_days", 0)
    val charsTotal: Long get() = sp.getLong("stat_chars", 0L)
    val dictations: Int get() = sp.getInt("stat_count", 0)
    val firstUseDay: String get() = sp.getString("stat_first_day", "") ?: ""

    /** 每次成功輸入後呼叫：累計字數、次數，以及「有使用的天數」（同一天只算一次）。 */
    @Synchronized
    fun recordUse(text: String) {
        val today = java.time.LocalDate.now().toString()
        val chars = text.count { !it.isWhitespace() }
        val e = sp.edit()
        if (sp.getString("stat_last_day", null) != today) {
            e.putInt("stat_days", daysUsed + 1)
            e.putString("stat_last_day", today)
        }
        if (firstUseDay.isEmpty()) e.putString("stat_first_day", today)
        e.putLong("stat_chars", charsTotal + chars)
        e.putInt("stat_count", dictations + 1)
        e.apply()
    }

    // ---------- 語音轉文字服務（步驟 3 選的那一家） ----------

    val sttProvider: LlmProvider
        get() = LlmProvider.of(sp.getString("stt_provider", null)).takeIf { it in LlmProvider.stt } ?: LlmProvider.GROQ

    /**
     * 換主要服務。AI 整理原本跟主要服務同一家、或那一家還沒有 key 時，一起換過去，
     * 這樣只要一把 key 就能用；已經另外設定好別家（例如 Claude）的不動。
     */
    fun chooseMainProvider(p: LlmProvider) {
        val old = sttProvider
        if (p !in LlmProvider.stt || p == old) return
        val moveCleanup = llmProvider == old || !hasKey(llmProvider)
        sp.edit().putString("stt_provider", p.id).apply()
        if (moveCleanup) llmProvider = p
    }

    private fun sttModelKey(p: LlmProvider) =
        if (p == LlmProvider.GROQ) "whisper_model" else "stt_model_${p.id}"

    fun sttModel(p: LlmProvider = sttProvider): String {
        val options = Models.forStt(p)
        val saved = sp.getString(sttModelKey(p), null)
        return (options.firstOrNull { it.id == saved } ?: options.first()).id
    }

    fun setSttModel(p: LlmProvider, m: String) = sp.edit().putString(sttModelKey(p), m).apply()

    /** 泡泡不透明度 20–100（%）。 */
    var bubbleAlpha: Int
        get() = sp.getInt("bubble_alpha", 50)
        set(v) = sp.edit().putInt("bubble_alpha", v.coerceIn(20, 100)).apply()

    /** 主要服務（步驟 3）的 key 設好了沒。 */
    fun hasApiKey(): Boolean = hasKey(sttProvider)
}

/** 用 Android Keystore（硬體保護的金鑰）加密 API key 後才存檔；程式碼與 log 都不會出現明文。 */
object SecretBox {
    private const val ALIAS = "sayitkb_api_key"
    private const val TRANSFORM = "AES/GCM/NoPadding"

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(
            KeyGenParameterSpec.Builder(
                ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return gen.generateKey()
    }

    fun encrypt(plain: String): String {
        val c = Cipher.getInstance(TRANSFORM)
        c.init(Cipher.ENCRYPT_MODE, key())
        val ct = c.doFinal(plain.toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(c.iv, Base64.NO_WRAP) + ":" +
            Base64.encodeToString(ct, Base64.NO_WRAP)
    }

    fun decrypt(stored: String): String {
        val parts = stored.split(":", limit = 2)
        require(parts.size == 2)
        val c = Cipher.getInstance(TRANSFORM)
        c.init(
            Cipher.DECRYPT_MODE, key(),
            GCMParameterSpec(128, Base64.decode(parts[0], Base64.NO_WRAP))
        )
        return String(c.doFinal(Base64.decode(parts[1], Base64.NO_WRAP)), Charsets.UTF_8)
    }
}
