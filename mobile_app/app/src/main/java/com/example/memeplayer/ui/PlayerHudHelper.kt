package com.example.memeplayer.ui

import android.os.Handler
import android.os.Looper
import android.view.View
import android.widget.TextView

/**
 * PlayerHudHelper: Manages showing and auto-hiding temporary HUD messages.
 * Does not contain player commands or business logic.
 */
class PlayerHudHelper(
    private val hudView: TextView,
    private val handler: Handler = Handler(Looper.getMainLooper()),
    private val defaultTimeoutMs: Long = 1200L
) {
    private val hideRunnable = Runnable {
        hudView.visibility = View.GONE
    }

    fun show(message: CharSequence, timeoutMs: Long = defaultTimeoutMs) {
        handler.removeCallbacks(hideRunnable)
        hudView.text = message
        hudView.visibility = View.VISIBLE
        handler.postDelayed(hideRunnable, timeoutMs)
    }

    fun hideImmediate() {
        handler.removeCallbacks(hideRunnable)
        hudView.visibility = View.GONE
    }
}
