package com.example.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.example.MainActivity
import com.example.R
import com.example.data.AppDatabase
import com.example.data.AppPrefs
import com.example.ir.ButtonSection
import com.example.ir.IrManagerHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Lightweight dark hardware Home Screen Widget firing Power, Mute, Vol-, and Vol+
 * directly for the user's active remote via `ConsumerIrManager`.
 */
class PulseIrWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        for (widgetId in appWidgetIds) {
            updateWidget(context, appWidgetManager, widgetId)
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        val section = when (intent.action) {
            ACTION_POWER -> ButtonSection.POWER
            ACTION_MUTE -> ButtonSection.MUTE
            ACTION_VOL_DOWN -> ButtonSection.VOLUME_DOWN
            ACTION_VOL_UP -> ButtonSection.VOLUME_UP
            else -> return
        }
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                transmitSectionForActiveRemote(context.applicationContext, section)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION_POWER = "com.example.widget.ACTION_POWER"
        const val ACTION_MUTE = "com.example.widget.ACTION_MUTE"
        const val ACTION_VOL_DOWN = "com.example.widget.ACTION_VOL_DOWN"
        const val ACTION_VOL_UP = "com.example.widget.ACTION_VOL_UP"

        fun requestUpdateAll(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, PulseIrWidgetProvider::class.java))
            if (ids.isNotEmpty()) {
                for (id in ids) updateWidget(context, manager, id)
            }
        }

        private fun updateWidget(
            context: Context,
            manager: AppWidgetManager,
            widgetId: Int
        ) {
            val views = RemoteViews(context.packageName, R.layout.widget_pulse_ir)
            views.setOnClickPendingIntent(
                R.id.widget_remote_title,
                PendingIntent.getActivity(
                    context, 0, Intent(context, MainActivity::class.java),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            )
            views.setOnClickPendingIntent(R.id.widget_btn_power, actionIntent(context, ACTION_POWER, 1))
            views.setOnClickPendingIntent(R.id.widget_btn_mute, actionIntent(context, ACTION_MUTE, 2))
            views.setOnClickPendingIntent(R.id.widget_btn_vol_down, actionIntent(context, ACTION_VOL_DOWN, 3))
            views.setOnClickPendingIntent(R.id.widget_btn_vol_up, actionIntent(context, ACTION_VOL_UP, 4))

            CoroutineScope(Dispatchers.IO).launch {
                val dao = AppDatabase.getInstance(context).remoteDao()
                val activeId = AppPrefs.getActiveRemoteId(context)
                val remote = if (activeId > 0) dao.getRemoteWithButtons(activeId) else null
                val title = remote?.device?.name ?: dao.getFirstRemote()?.name ?: "PulseIR"
                views.setTextViewText(R.id.widget_remote_title, title)
                manager.updateAppWidget(widgetId, views)
            }
        }

        private fun actionIntent(context: Context, action: String, reqCode: Int): PendingIntent {
            val intent = Intent(context, PulseIrWidgetProvider::class.java).setAction(action)
            return PendingIntent.getBroadcast(
                context,
                reqCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        internal suspend fun transmitSectionForActiveRemote(context: Context, section: ButtonSection) {
            val dao = AppDatabase.getInstance(context).remoteDao()
            val activeId = AppPrefs.getActiveRemoteId(context)
            val remote = (if (activeId > 0) dao.getRemoteWithButtons(activeId) else null)
                ?: dao.getFirstRemote()?.let { dao.getRemoteWithButtons(it.id) }
                ?: return
            val btn = remote.sortedButtons.firstOrNull { it.buttonSection == section } ?: return
            IrManagerHelper(context).transmitButton(btn.label, btn.irFormat, btn.frequencyHz, btn.payload)
        }
    }
}
