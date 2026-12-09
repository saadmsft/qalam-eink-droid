package com.qalam.core.eink.hardware

import android.view.KeyEvent

enum class HardwarePageAction {
    NEXT,
    PREV
}

/**
 * Intercepts Boox Go 7 physical page-turn buttons in both "Page Turn" and "Volume" side-button modes.
 */
object BooxKeyDispatcher {
    fun handleKeyEvent(
        event: KeyEvent,
        isTextInputActive: Boolean,
        invertButtons: Boolean,
        onPageAction: (HardwarePageAction) -> Unit
    ): Boolean {
        if (isTextInputActive) return false
        val isNext = event.keyCode == KeyEvent.KEYCODE_VOLUME_DOWN ||
            event.keyCode == KeyEvent.KEYCODE_PAGE_DOWN
        val isPrev = event.keyCode == KeyEvent.KEYCODE_VOLUME_UP ||
            event.keyCode == KeyEvent.KEYCODE_PAGE_UP
        if (!isNext && !isPrev) return false

        if (event.action == KeyEvent.ACTION_DOWN) {
            val raw = if (isNext) HardwarePageAction.NEXT else HardwarePageAction.PREV
            val resolved = if (invertButtons) {
                if (raw == HardwarePageAction.NEXT) HardwarePageAction.PREV else HardwarePageAction.NEXT
            } else {
                raw
            }
            onPageAction(resolved)
        }
        return true
    }
}
