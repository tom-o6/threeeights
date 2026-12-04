package com.me.eights

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context

class TimerWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, mgr: AppWidgetManager, ids: IntArray) {
        Timers.refresh(context)
    }
    override fun onEnabled(context: Context) {
        Timers.refresh(context)
    }
}
