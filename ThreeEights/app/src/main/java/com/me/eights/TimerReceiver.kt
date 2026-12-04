package com.me.eights

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class TimerReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Timers.ACTION_SWITCH) {
            Timers.tap(context, intent.getIntExtra("idx", Timers.SELF))
        } else {
            Timers.refresh(context) // alarm fired, boot, time change, app update
        }
    }
}
