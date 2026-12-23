package com.vknxworks.authctrl.data

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.PersistableBundle

/**
 * Copies codes. Each copy is marked as sensitive (Android then hides it in the clipboard preview and keyboards'
 * clipboard suggestions) and is cleared again after the chosen time, unless something else was copied since.
 */
class CodeClipboard(context: Context) {
    private val app = context.applicationContext
    private val cm = app.getSystemService(ClipboardManager::class.java)
    private val handler = Handler(Looper.getMainLooper())
    private var clearTask: Runnable? = null

    fun copy(text: String, clearAfterMs: Long) {
        val clip = ClipData.newPlainText(LABEL, text)
        clip.description.extras = PersistableBundle().apply { putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true) }
        runCatching { cm?.setPrimaryClip(clip) }
        clearTask?.let(handler::removeCallbacks)
        clearTask = null
        if (clearAfterMs > 0) {
            val task = Runnable { clearIfOurs() }
            clearTask = task
            handler.postDelayed(task, clearAfterMs)
            ClipboardClearJob.schedule(app, clearAfterMs)
        } else {
            ClipboardClearJob.cancel(app)
        }
    }

    /**
     * Clears the clipboard if it still holds AuthCtrl's code. When AuthCtrl isn't on screen Android doesn't let it
     * look at the clipboard; then it's cleared all the same (the code is the likeliest thing on it).
     */
    fun clearIfOurs() {
        clearTask?.let(handler::removeCallbacks)
        clearTask = null
        ClipboardClearJob.cancel(app)
        val cm = cm ?: return
        runCatching {
            val desc = cm.primaryClipDescription
            if (desc == null || desc.label == LABEL) cm.clearPrimaryClip()
        }
    }

    private companion object {
        const val LABEL = "AuthCtrl"
    }
}
