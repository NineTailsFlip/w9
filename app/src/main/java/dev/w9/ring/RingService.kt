package dev.w9.ring

import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import dev.w9.Notifications
import dev.w9.Prefs
import dev.w9.alarm.AlarmReceiver

/** Runs while something rings: a foreground service (of the type Android keeps for alarm apps)
 *  holding a wake lock, playing the sound, and showing the ringing notification whose
 *  full-screen intent puts [RingActivity] over the lock screen. */
class RingService : Service() {

    private val handler = Handler(Looper.getMainLooper())
    private lateinit var player: Player
    private lateinit var wakeLock: PowerManager.WakeLock
    private var playing: RingController.Item? = null

    private val autoSilence = Runnable { checkAutoSilence() }

    /** Closing the lid and the red key turn the screen off. */
    private val screenOff = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val item = RingController.top ?: return
            val sawIt = RingController.activityVisible ||
                SystemClock.elapsedRealtime() - RingController.activityHiddenAt < SCREEN_OFF_GRACE_MS
            if (!sawIt) return
            val action = RingKeys.fromSetting(Prefs.screenOff(this@RingService), item is RingController.TimerRing)
            RingController.act(this@RingService, item, action)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        player = Player(this)
        wakeLock = getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "W9:ring")
        wakeLock.acquire(MAX_WAKE_MS)
        registerReceiver(screenOff, IntentFilter(Intent.ACTION_SCREEN_OFF))
        RingController.service = this
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val item = RingController.top
        startForeground(
            Notifications.ID_RINGING,
            Notifications.ringing(this, item),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SYSTEM_EXEMPTED,
        )
        AlarmReceiver.releaseWakeLock()
        if (item == null) stopRinging() else refresh()
        return START_NOT_STICKY
    }

    /** The newest item rings: its sound, its notification, its screen. */
    fun refresh() {
        val item = RingController.top ?: return stopRinging()
        if (item != playing) {
            playing = item
            when (item) {
                is RingController.AlarmRing -> player.start(item.alarm.sound, item.alarm.vibrate, Prefs.gradualSeconds(this))
                is RingController.TimerRing -> player.start(Prefs.timerSound(this), Prefs.timerVibrate(this), 0)
            }
            Notifications.notify(this, Notifications.ID_RINGING, Notifications.ringing(this, item))
            showScreen()
        }
        scheduleAutoSilence()
    }

    fun stopRinging() {
        handler.removeCallbacks(autoSilence)
        player.stop()
        playing = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        handler.removeCallbacks(autoSilence)
        player.stop()
        unregisterReceiver(screenOff)
        if (wakeLock.isHeld) wakeLock.release()
        if (RingController.service === this) RingController.service = null
        super.onDestroy()
    }

    /** Over the lock screen the full-screen intent opens it; with W9 already in front, this
     *  does. Android refuses it from the background otherwise, and the notification stays. */
    private fun showScreen() {
        try {
            startActivity(RingActivity.intent(this))
        } catch (e: Exception) {
            android.util.Log.i("W9", "Ringing screen left to the notification", e)
        }
    }

    private fun scheduleAutoSilence() {
        handler.removeCallbacks(autoSilence)
        val minutes = Prefs.autoSilenceMinutes(this)
        if (minutes <= 0) return
        val first = RingController.current.minOfOrNull { it.startedAt } ?: return
        val delay = (first + minutes * 60_000L - SystemClock.elapsedRealtime()).coerceAtLeast(0)
        handler.postDelayed(autoSilence, delay)
    }

    private fun checkAutoSilence() {
        val limit = Prefs.autoSilenceMinutes(this) * 60_000L
        if (limit <= 0) return
        val now = SystemClock.elapsedRealtime()
        RingController.current.filter { now - it.startedAt >= limit - 500 }.forEach { RingController.autoSilence(this, it) }
        if (RingController.isRinging()) scheduleAutoSilence()
    }

    private companion object {
        const val SCREEN_OFF_GRACE_MS = 1_500L
        const val MAX_WAKE_MS = 2 * 60 * 60 * 1000L
    }
}

