package com.me.eights

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.widget.Chronometer
import android.widget.TextView

class MainActivity : Activity() {
    private val rows = intArrayOf(R.id.a_row0, R.id.a_row1, R.id.a_row2)
    private val labels = intArrayOf(R.id.a_label0, R.id.a_label1, R.id.a_label2)
    private val times = intArrayOf(R.id.a_time0, R.id.a_time1, R.id.a_time2)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)

        for (i in 0..2) findViewById<android.view.View>(rows[i]).setOnClickListener {
            Timers.tap(this, i); bind()
        }
        findViewById<TextView>(R.id.a_reset).setOnClickListener { Timers.resetDay(this); bind() }
    }

    override fun onResume() {
        super.onResume()
        Timers.refresh(this)
        bind()
    }

    private fun bind() {
        val now = System.currentTimeMillis()
        val el = SystemClock.elapsedRealtime()
        val run = Timers.running(this)
        for (i in 0..2) {
            val on = i == run
            val alpha = if (on) 1f else 0.4f
            findViewById<TextView>(labels[i]).apply { text = Timers.NAMES[i]; this.alpha = alpha }
            findViewById<Chronometer>(times[i]).apply {
                isCountDown = true
                base = el + Timers.remaining(this@MainActivity, i, now) + 999
                this.alpha = alpha
                if (on) start() else stop()
            }
        }
    }
}
