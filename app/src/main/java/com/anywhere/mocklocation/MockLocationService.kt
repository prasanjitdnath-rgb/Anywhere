package com.anywhere.mocklocation

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.location.Criteria
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import androidx.core.app.NotificationCompat

class MockLocationService : Service() {

    companion object {
        const val ACTION_START = "com.anywhere.mocklocation.START"
        const val ACTION_STOP = "com.anywhere.mocklocation.STOP"
        const val EXTRA_ID = "id"
        const val EXTRA_NAME = "name"
        const val EXTRA_LAT = "lat"
        const val EXTRA_LNG = "lng"

        private const val CHANNEL = "anywhere_mock"
        private const val NOTIF_ID = 1
        private val PROVIDERS = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)

        /** True when Anywhere is chosen as the "mock location app" in Developer options. */
        fun isMockAppSelected(ctx: Context): Boolean {
            val lm = ctx.getSystemService(Context.LOCATION_SERVICE) as LocationManager
            return try {
                lm.addTestProvider(
                    LocationManager.GPS_PROVIDER, false, false, false, false,
                    true, true, true, Criteria.POWER_LOW, Criteria.ACCURACY_FINE
                )
                lm.removeTestProvider(LocationManager.GPS_PROVIDER)
                true
            } catch (e: SecurityException) {
                false
            } catch (e: IllegalArgumentException) {
                true // provider already exists -> we are already allowed
            }
        }
    }

    private lateinit var lm: LocationManager
    private val handler = Handler(Looper.getMainLooper())
    private var current: SavedLocation? = null
    private var running = false

    private val tick = object : Runnable {
        override fun run() {
            if (!running) return
            pushLocation()
            handler.postDelayed(this, 1000L)
        }
    }

    override fun onCreate() {
        super.onCreate()
        lm = getSystemService(Context.LOCATION_SERVICE) as LocationManager
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                shutDown()
                return START_NOT_STICKY
            }
            ACTION_START -> {
                val loc = SavedLocation(
                    id = intent.getStringExtra(EXTRA_ID) ?: "",
                    name = intent.getStringExtra(EXTRA_NAME) ?: "Location",
                    lat = intent.getDoubleExtra(EXTRA_LAT, 0.0),
                    lng = intent.getDoubleExtra(EXTRA_LNG, 0.0)
                )
                current = loc
                try {
                    goForeground(loc.name)
                } catch (e: Exception) {
                    shutDown()
                    return START_NOT_STICKY
                }
                if (!running) {
                    if (!setUpProviders()) {
                        shutDown()
                        return START_NOT_STICKY
                    }
                    running = true
                    handler.post(tick)
                } else {
                    pushLocation()
                }
                MockState.activeId.value = loc.id
            }
            else -> stopSelf()
        }
        return START_NOT_STICKY
    }

    private fun setUpProviders(): Boolean = try {
        for (p in PROVIDERS) {
            try { lm.removeTestProvider(p) } catch (_: Exception) {}
            lm.addTestProvider(
                p, false, false, false, false,
                true, true, true, Criteria.POWER_LOW, Criteria.ACCURACY_FINE
            )
            lm.setTestProviderEnabled(p, true)
        }
        true
    } catch (e: Exception) {
        false
    }

    private fun pushLocation() {
        val c = current ?: return
        for (p in PROVIDERS) {
            try {
                val l = Location(p).apply {
                    latitude = c.lat
                    longitude = c.lng
                    altitude = 0.0
                    accuracy = 3f
                    speed = 0f
                    bearing = 0f
                    time = System.currentTimeMillis()
                    elapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos()
                    verticalAccuracyMeters = 3f
                    speedAccuracyMetersPerSecond = 0.5f
                    bearingAccuracyDegrees = 10f
                }
                lm.setTestProviderLocation(p, l)
            } catch (e: SecurityException) {
                shutDown() // user removed Anywhere as the mock app
                return
            } catch (_: Exception) {
            }
        }
    }

    private fun stopMocking() {
        running = false
        handler.removeCallbacks(tick)
        for (p in PROVIDERS) {
            try { lm.removeTestProvider(p) } catch (_: Exception) {}
        }
        MockState.activeId.value = null
    }

    private fun shutDown() {
        stopMocking()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        stopMocking()
        super.onDestroy()
    }

    private fun goForeground(name: String) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "Mock location", NotificationManager.IMPORTANCE_LOW)
        )
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        val stop = PendingIntent.getService(
            this, 1,
            Intent(this, MockLocationService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE
        )
        val n = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Anywhere is active")
            .setContentText(name)
            .setContentIntent(open)
            .setOngoing(true)
            .addAction(0, "Stop", stop)
            .build()
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
        } else {
            startForeground(NOTIF_ID, n)
        }
    }
}
