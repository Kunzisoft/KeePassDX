package com.kunzisoft.keepass.receivers

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.kunzisoft.keepass.utils.DexUtil
import com.kunzisoft.keepass.utils.MagikeyboardUtil

class DexModeReceiver : BroadcastReceiver() {
    override fun onReceive(
        context: Context?,
        intent: Intent?
    ) {
        if ((context == null) || (intent == null)) return
        val isDex = DexUtil.isDexMode(context.resources.configuration)
        val enabled = when (intent.action) {
            "android.app.action.ENTER_KNOX_DESKTOP_MODE" -> {
                if (!isDex) {
                    Log.w(TAG, "Received ENTER_KNOX_DESKTOP_MODE but device is not in DeX mode, ignoring")
                    return
                }
                Log.i(TAG, "Entered DeX mode")
                false
            }
            "android.app.action.EXIT_KNOX_DESKTOP_MODE" -> {
                if (isDex) {
                    Log.w(TAG, "Received EXIT_KNOX_DESKTOP_MODE but device is still in DeX mode, ignoring")
                    return
                }
                Log.i(TAG, "Left DeX mode")
                true
            }
            else -> return
        }

        MagikeyboardUtil.setEnabled(context, enabled)
    }

    companion object {
        private val TAG = DexModeReceiver::class.java.name
    }
}