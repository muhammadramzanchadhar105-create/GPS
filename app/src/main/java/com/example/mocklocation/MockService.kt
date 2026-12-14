package com.example.mocklocation

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.location.Criteria
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.widget.Toast

/**
 * Foreground service: mock location chalata hai aur notification bar me
 * "Stop" aur "Developer Mode OFF" ke buttons dikhata hai.
 */
class MockService : Service() {

    companion object {
        const val ACTION_START = "com.example.mocklocation.START"
        const val ACTION_STOP = "com.example.mocklocation.STOP"
        const val ACTION_DEV_OFF = "com.example.mocklocation.DEV_OFF"
        private const val CHANNEL = "mock_running"
        private const val NOTIF_ID = 1

        @Volatile var running = false
        @Volatile var lat = 0.0
        @Volatile var lng = 0.0
        var lastError: String? = null
        var listener: (() -> Unit)? = null

        fun start(ctx: Context, lat: Double, lng: Double) {
            val i = Intent(ctx, MockService::class.java).setAction(ACTION_START)
                .putExtra("lat", lat).putExtra("lng", lng)
            if (Build.VERSION.SDK_INT >= 26) ctx.startForegroundService(i) else ctx.startService(i)
        }

        fun stop(ctx: Context) {
            if (!running) return
            ctx.startService(Intent(ctx, MockService::class.java).setAction(ACTION_STOP))
        }
    }

    private val providers = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
    private val handler = Handler(Looper.getMainLooper())

    private val ticker = object : Runnable {
        override fun run() {
            if (!running) return
            if (pushLocation()) {
                handler.postDelayed(this, 1000)
            } else {
                fail("Mock location band ho gaya - setup dobara check karein")
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                lat = intent.getDoubleExtra("lat", lat)
                lng = intent.getDoubleExtra("lng", lng)
                showNotification()
                if (!running) beginMock()
            }
            ACTION_STOP -> endMock()
            ACTION_DEV_OFF -> {
                endMock()
                if (DevSetup.canWriteSecure(this)) {
                    DevSetup.setDev(this, false)
                    toast("Developer Mode band kar diya")
                } else {
                    toast("Developer Mode band karne ke liye adb permission chahiye")
                }
                listener?.invoke()
            }
            else -> { // system ne restart kiya
                if (!running) stopSelf()
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        removeProviders()
        running = false
        handler.removeCallbacks(ticker)
        super.onDestroy()
    }

    // ---------------------------------------------------------------- logic

    private fun beginMock() {
        val lm = getSystemService(Context.LOCATION_SERVICE) as LocationManager
        try {
            for (p in providers) {
                try { lm.removeTestProvider(p) } catch (_: Exception) { }
                lm.addTestProvider(
                    p, false, false, false, false, true, true, true,
                    Criteria.POWER_LOW, Criteria.ACCURACY_FINE
                )
                lm.setTestProviderEnabled(p, true)
            }
        } catch (e: SecurityException) {
            fail("Pehle Developer Options > Select mock location app me is app ko chunein")
            return
        }
        running = true
        handler.post(ticker)
        listener?.invoke()
    }

    private fun endMock() {
        running = false
        handler.removeCallbacks(ticker)
        removeProviders()
        stopForeground(true)
        stopSelf()
        listener?.invoke()
    }

    private fun fail(msg: String) {
        lastError = msg
        endMock()
    }

    private fun removeProviders() {
        val lm = getSystemService(Context.LOCATION_SERVICE) as LocationManager
        for (p in providers) {
            try { lm.removeTestProvider(p) } catch (_: Exception) { }
        }
    }

    private fun pushLocation(): Boolean {
        val lm = getSystemService(Context.LOCATION_SERVICE) as LocationManager
        return try {
            for (p in providers) {
                val l = Location(p).apply {
                    latitude = lat
                    longitude = lng
                    altitude = 0.0
                    accuracy = 3f
                    time = System.currentTimeMillis()
                    elapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos()
                }
                lm.setTestProviderLocation(p, l)
            }
            true
        } catch (e: SecurityException) {
            false
        } catch (e: IllegalArgumentException) {
            false
        }
    }

    // ---------------------------------------------------------- notification

    private fun showNotification() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL, "Mock location", NotificationManager.IMPORTANCE_LOW)
            )
        }
        fun pi(action: String, code: Int) = PendingIntent.getService(
            this, code, Intent(this, MockService::class.java).setAction(action),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        fun act(title: String, pending: PendingIntent) = Notification.Action.Builder(
            Icon.createWithResource(this, android.R.drawable.ic_menu_close_clear_cancel),
            title, pending
        ).build()

        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val b = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(this, CHANNEL)
        else @Suppress("DEPRECATION") Notification.Builder(this)
        val n = b.setSmallIcon(android.R.drawable.ic_menu_mylocation)
            .setContentTitle("Fake Location chal rahi hai")
            .setContentText("$lat, $lng")
            .setContentIntent(open)
            .setOngoing(true)
            .addAction(act("Stop", pi(ACTION_STOP, 1)))
            .addAction(act("Developer Mode OFF", pi(ACTION_DEV_OFF, 2)))
            .build()

        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIF_ID, n, android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIF_ID, n)
        }
    }

    private fun toast(s: String) = Toast.makeText(applicationContext, s, Toast.LENGTH_LONG).show()
}
