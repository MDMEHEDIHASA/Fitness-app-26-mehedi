package com.unh.fitnesstracker.wear

import android.os.VibrationEffect
import android.os.Vibrator
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.WearableListenerService

class WearListenerService : WearableListenerService() {
    override fun onMessageReceived(messageEvent: MessageEvent) {
        when (messageEvent.path) {
            "/watch/vibrate", "/workout/start", "/workout/pause", "/workout/stop" -> vibrate()
        }
        WatchBridge.lastCommand = messageEvent.path
    }

    private fun vibrate() {
        val vibrator = getSystemService(Vibrator::class.java) ?: return
        vibrator.vibrate(VibrationEffect.createOneShot(200, VibrationEffect.DEFAULT_AMPLITUDE))
    }
}

object WatchBridge {
    @Volatile
    var lastCommand: String = ""
}
