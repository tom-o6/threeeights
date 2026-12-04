package com.me.eights

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.SystemClock
import android.view.View
import android.widget.RemoteViews
import java.util.Calendar

object Timers {
    // ================= EDIT ME =================
    private const val H = 3_600_000L
    val NAMES = arrayOf("SLEEP", "SELF", "WORK")
    val BUDGET = longArrayOf(8 * H, 8 * H, 8 * H)   // daily budget per timer
    const val SELF = 1                              // index of the "default" timer
    const val RESET_HOUR = 0                        // new day starts at this hour (0 = midnight)
    // ===========================================

    const val ACTION_SWITCH = "com.me.eights.SWITCH"
    const val ACTION_TICK = "com.me.eights.TICK"
    private const val CHANNEL = "timers"
    private const val IMM = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT

    private val SLOT = intArrayOf(R.id.w_slot0, R.id.w_slot1, R.id.w_slot2)
    private val LABEL = intArrayOf(R.id.w_label0, R.id.w_label1, R.id.w_label2)
    private val TIME = intArrayOf(R.id.w_time0, R.id.w_time1, R.id.w_time2)
    private val DOT = intArrayOf(R.id.w_dot0, R.id.w_dot1, R.id.w_dot2)

    private fun p(c: Context) = c.getSharedPreferences("t", Context.MODE_PRIVATE)
    fun running(c: Context) = p(c).getInt("run", SELF)

    fun remaining(c: Context, i: Int, now: Long = System.currentTimeMillis()): Long {
        val p = p(c)
        val r = p.getLong("rem$i", BUDGET[i])
        return if (i == p.getInt("run", SELF)) r - (now - p.getLong("anchor", now)) else r
    }

    // ---------- public actions ----------
    /** Tap on a timer: start it. Tap on the running non-SELF timer: pause it (SELF takes over). */
    fun tap(c: Context, i: Int) {
        val now = System.currentTimeMillis()
        sync(c, now)
        val run = running(c)
        switchTo(c, if (i == run && i != SELF) SELF else i, now)
        refresh(c)
    }

    fun resetDay(c: Context) {
        val now = System.currentTimeMillis()
        init(c, now)
        doReset(c, now)
        refresh(c)
    }

    /** Call whenever anything may have changed. Fixes state, sets next alarm, redraws widget. */
    fun refresh(c: Context) {
        val now = System.currentTimeMillis()
        sync(c, now)
        try { schedule(c, now) } catch (e: Exception) { }
        updateWidgets(c, now)
    }

    // ---------- internals ----------
    private fun init(c: Context, now: Long) {
        val p = p(c)
        if (p.contains("anchor")) return
        p.edit().apply {
            for (i in 0..2) putLong("rem$i", BUDGET[i])
            putInt("run", SELF); putLong("anchor", now)
            putLong("bound", boundary(now)); putInt("done", 0)
        }.apply()
    }

    private fun doReset(c: Context, now: Long) {
        p(c).edit().apply {
            for (i in 0..2) putLong("rem$i", BUDGET[i])
            putLong("anchor", now); putLong("bound", boundary(now)); putInt("done", 0)
        }.apply()
    }

    private fun switchTo(c: Context, to: Int, now: Long) {
        val cur = running(c)
        val rem = remaining(c, cur, now)
        p(c).edit().putLong("rem$cur", rem).putInt("run", to).putLong("anchor", now).apply()
    }

    private fun sync(c: Context, now: Long) {
        init(c, now)
        val p = p(c)
        if (p.getLong("bound", 0) < boundary(now)) doReset(c, now)
        repeat(3) {
            val run = running(c)
            val done = p.getInt("done", 0)
            if (remaining(c, run, now) <= 0 && (done and (1 shl run)) == 0) {
                p.edit().putInt("done", done or (1 shl run)).apply()
                notifyZero(c, run)
                if (run != SELF) switchTo(c, SELF, now)
            }
        }
    }

    private fun boundary(now: Long): Long {
        val cal = Calendar.getInstance().apply {
            timeInMillis = now
            set(Calendar.HOUR_OF_DAY, RESET_HOUR)
            set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }
        if (cal.timeInMillis > now) cal.add(Calendar.DAY_OF_YEAR, -1)
        return cal.timeInMillis
    }

    private fun nextBoundary(b: Long) =
        Calendar.getInstance().apply { timeInMillis = b; add(Calendar.DAY_OF_YEAR, 1) }.timeInMillis

    private fun schedule(c: Context, now: Long) {
        val p = p(c)
        val run = running(c)
        var at = nextBoundary(p.getLong("bound", 0))
        if ((p.getInt("done", 0) and (1 shl run)) == 0) at = minOf(at, now + remaining(c, run, now))
        val am = c.getSystemService(AlarmManager::class.java)
        val pi = PendingIntent.getBroadcast(
            c, 100, Intent(c, TimerReceiver::class.java).setAction(ACTION_TICK), IMM
        )
        if (Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms())
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        else
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
    }

    private fun notifyZero(c: Context, i: Int) {
        val nm = c.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "Timers", NotificationManager.IMPORTANCE_HIGH)
        )
        val open = PendingIntent.getActivity(c, 0, Intent(c, MainActivity::class.java), IMM)
        val text = if (i == SELF) "Self time is used up (now in overtime)" else "Switched back to SELF"
        val n = Notification.Builder(c, CHANNEL)
            .setSmallIcon(R.drawable.ic_launcher)
            .setContentTitle("${NAMES[i]} hit 0:00")
            .setContentText(text)
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        nm.notify(i, n)
    }

    /** Draws the 3 timers. Running one uses a countdown Chronometer, so it ticks by itself. */
    fun updateWidgets(c: Context, now: Long = System.currentTimeMillis()) {
        val mgr = AppWidgetManager.getInstance(c)
        val ids = mgr.getAppWidgetIds(ComponentName(c, TimerWidget::class.java))
        if (ids.isEmpty()) return
        val rv = RemoteViews(c.packageName, R.layout.widget)
        val el = SystemClock.elapsedRealtime()
        val run = running(c)
        for (i in 0..2) {
            val on = i == run
            val color = if (on) 0xFFFFFFFF.toInt() else 0x66FFFFFF
            rv.setTextViewText(LABEL[i], NAMES[i])
            rv.setTextColor(LABEL[i], color)
            rv.setTextColor(TIME[i], color)
            rv.setChronometerCountDown(TIME[i], true)
            rv.setChronometer(TIME[i], el + remaining(c, i, now) + 999, null, on)
            rv.setViewVisibility(DOT[i], if (on) View.VISIBLE else View.INVISIBLE)
            val pi = PendingIntent.getBroadcast(
                c, i, Intent(c, TimerReceiver::class.java).setAction(ACTION_SWITCH).putExtra("idx", i), IMM
            )
            rv.setOnClickPendingIntent(SLOT[i], pi)
        }
        mgr.updateAppWidget(ids, rv)
    }
}
