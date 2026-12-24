package pro.luyc.sayitkb

import android.accessibilityservice.AccessibilityService
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.graphics.Rect
import android.os.Bundle
import android.view.accessibility.AccessibilityWindowInfo
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

/**
 * 「自動填入」：只在泡泡送字的那一刻，找出目前聚焦的輸入框並把文字填進去。
 * 不監看、不記錄任何畫面內容（onAccessibilityEvent 什麼都不做）。
 */
class InsertService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        // 泡泡已經開著時才打開自動填入：立刻通知一次，讓泡泡馬上判斷要不要隱藏
        checkKeyboard()
        keyboardListener?.invoke(keyboardTop)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType == AccessibilityEvent.TYPE_WINDOWS_CHANGED) checkKeyboard()
    }

    /** 只讀「鍵盤視窗的位置」，讓泡泡避開；不讀任何畫面文字。 */
    private fun checkKeyboard() {
        val top = runCatching {
            windows.firstOrNull { it.type == AccessibilityWindowInfo.TYPE_INPUT_METHOD }
                ?.let { w -> Rect().also { w.getBoundsInScreen(it) }.top }
        }.getOrNull()
        if (top != keyboardTop) {
            keyboardTop = top
            keyboardListener?.invoke(top)
        }
    }

    override fun onInterrupt() {}

    override fun onUnbind(intent: Intent?): Boolean {
        instance = null
        // 自動填入被關掉：偵測不到鍵盤了，通知泡泡改回一直顯示
        keyboardTop = null
        keyboardListener?.invoke(null)
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        instance = null
        super.onDestroy()
    }

    /** 嘗試把文字填進目前的輸入框；找不到輸入框或填不進去回傳 false。 */
    fun insert(text: String): Boolean {
        val node = findFocusedInput() ?: return false

        // 方法一：放進剪貼簿後在游標處「貼上」，最接近手動貼上的效果
        val before = currentText(node)
        val cm = getSystemService(CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("Say It Out", text))
        if (node.performAction(AccessibilityNodeInfo.ACTION_PASTE)) {
            // 有些 app 回報「貼上成功」卻什麼都沒做：重新讀一次輸入框確認。
            // 讀不到內容（app 不公開文字）時就相信它，避免重複填入。
            node.refresh()
            val after = currentText(node)
            if (before == null || after == null || after != before) return true
        }

        // 方法二：直接改寫輸入框內容，把文字插在游標位置
        val current = before ?: ""
        var start = node.textSelectionStart
        var end = node.textSelectionEnd
        if (start < 0 || start > current.length) start = current.length
        if (end < start || end > current.length) end = start
        val newText = current.substring(0, start) + text + current.substring(end)
        val setArgs = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, newText)
        }
        if (!node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, setArgs)) return false
        val pos = start + text.length
        val selArgs = Bundle().apply {
            putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT, pos)
            putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT, pos)
        }
        node.performAction(AccessibilityNodeInfo.ACTION_SET_SELECTION, selArgs)
        return true
    }

    /** 輸入框目前的文字；顯示提示字（空白框）時回傳 ""；app 不公開時回傳 null。 */
    private fun currentText(node: AccessibilityNodeInfo): String? =
        if (node.isShowingHintText) "" else node.text?.toString()

    private fun findFocusedInput(): AccessibilityNodeInfo? {
        rootInActiveWindow?.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
            ?.takeIf { it.isEditable }?.let { return it }
        for (w in windows) {
            w.root?.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
                ?.takeIf { it.isEditable }?.let { return it }
        }
        return null
    }

    companion object {
        @Volatile
        var instance: InsertService? = null
            private set

        /** 鍵盤上緣在螢幕上的 y 座標；鍵盤沒出現時是 null。 */
        @Volatile
        var keyboardTop: Int? = null
            private set

        @Volatile
        var keyboardListener: ((Int?) -> Unit)? = null
    }
}
