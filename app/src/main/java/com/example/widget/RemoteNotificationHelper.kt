package com.example.widget

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import com.example.ir.ButtonSection
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Posts and dismisses a sleek persistent **Quick Remote Notification Bar**
 * with Power, Mute, Vol −, and Vol + actions tied to the active remote.
 */
object RemoteNotificationHelper {
    const val CHANNEL_ID = "pulse_ir_quick_remote"
    const val NOTIFICATION_ID = 4401

    const val ACTION_POWER = "com.example.pulseir.NOTIF_POWER"
    const val ACTION_MUTE = "com.example.pulseir.NOTIF_MUTE"
    const val ACTION_VOL_UP = "com.example.pulseir.NOTIF_VOL_UP"
    const val ACTION_VOL_DOWN = "com.example.pulseir.NOTIF_VOL_DOWN"

    fun show(context: Context, remoteName: String = "PulseIR Remote") {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        ensureChannel(manager)

        val openIntent = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_tile_power)
            .setContentTitle(remoteName)
            .setContentText(context.getString(R.string.notif_remote_subtitle))
            .setContentIntent(openIntent)
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .addAction(0, "Power", actionIntent(context, ACTION_POWER, 1))
            .addAction(0, "Mute", actionIntent(context, ACTION_MUTE, 2))
            .addAction(0, "Vol –", actionIntent(context, ACTION_VOL_DOWN, 3))
            .addAction(0, "Vol +", actionIntent(context, ACTION_VOL_UP, 4))
            .build()

        runCatching { manager.notify(NOTIFICATION_ID, notification) }
    }

    fun dismiss(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        manager.cancel(NOTIFICATION_ID)
    }

    private fun actionIntent(context: Context, action: String, reqCode: Int): PendingIntent {
        val intent = Intent(context, RemoteNotificationReceiver::class.java).setAction(action)
        return PendingIntent.getBroadcast(
            context,
            reqCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun ensureChannel(manager: NotificationManager) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Quick Remote Bar",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Persistent remote controls for your active PulseIR device"
                setShowBadge(false)
            }
            manager.createNotificationChannel(channel)
        }
    }
}

class RemoteNotificationReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val section = when (intent.action) {
            RemoteNotificationHelper.ACTION_POWER -> ButtonSection.POWER
            RemoteNotificationHelper.ACTION_MUTE -> ButtonSection.MUTE
            RemoteNotificationHelper.ACTION_VOL_UP -> ButtonSection.VOLUME_UP
            RemoteNotificationHelper.ACTION_VOL_DOWN -> ButtonSection.VOLUME_DOWN
            else -> return
        }
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                PulseIrWidgetProvider.transmitSectionForActiveRemote(context, section)
            } finally {
                pendingResult.finish()
            }
        }
    }
}
