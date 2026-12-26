package org.lain.engine.client.render.ui.hud

import icyllis.modernui.core.Context
import icyllis.modernui.core.Core
import icyllis.modernui.graphics.drawable.ColorDrawable
import icyllis.modernui.view.KeyEvent
import icyllis.modernui.view.MotionEvent
import icyllis.modernui.view.View
import icyllis.modernui.view.ViewGroup
import icyllis.modernui.view.WindowManager
import icyllis.modernui.widget.FrameLayout
import org.lain.engine.client.GameSession
import org.lain.engine.client.render.ui.chat.ChatFieldView
import org.lain.engine.util.Color

class HudLayer(internal val context: Context) : FrameLayout(context) {
    var interactive = false
        private set

    init {
        isClickable = false
        isFocusable = false
        descendantFocusability = FOCUS_BLOCK_DESCENDANTS
        layoutParams = WindowManager.LayoutParams().apply {
            flags = WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        }
    }

    fun setInteractive(enabled: Boolean) {
        Core.checkUiThread()
        if (interactive == enabled) return
        if (!enabled) {
            // Сначала доставляем отмену текущему получателю, затем закрываем доступ к вводу.
            val cancel = MotionEvent.obtain(Core.timeNanos(), MotionEvent.ACTION_CANCEL, 0f, 0f, 0)
            try {
                super.dispatchTouchEvent(cancel)
            } finally {
                cancel.recycle()
            }
            val exit = MotionEvent.obtain(Core.timeNanos(), MotionEvent.ACTION_HOVER_EXIT, 0f, 0f, 0)
            try {
                super.dispatchGenericMotionEvent(exit)
            } finally {
                exit.recycle()
            }
            cancelPendingInputEvents()
            findFocus()?.clearFocus()
            resetInteraction(this)
        }
        interactive = enabled
        descendantFocusability = if (enabled) FOCUS_AFTER_DESCENDANTS else FOCUS_BLOCK_DESCENDANTS
        val params = layoutParams as WindowManager.LayoutParams
        params.flags = params.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
        params.flags = if (enabled) params.flags and WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE.inv()
            else params.flags or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        layoutParams = params
    }

    override fun dispatchTouchEvent(event: MotionEvent): Boolean =
        interactive && super.dispatchTouchEvent(event)

    override fun dispatchGenericMotionEvent(event: MotionEvent): Boolean =
        interactive && super.dispatchGenericMotionEvent(event)

    override fun dispatchKeyEvent(event: KeyEvent): Boolean =
        interactive && super.dispatchKeyEvent(event)

    private fun resetInteraction(view: View) {
        view.isPressed = false
        view.isHovered = false
        if (view is ViewGroup) repeat(view.childCount) { resetInteraction(view.getChildAt(it)) }
    }
}
