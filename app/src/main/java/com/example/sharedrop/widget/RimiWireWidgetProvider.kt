package com.example.sharedrop.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.example.MainActivity
import com.example.R

/**
 * Home Screen quick-action widget providing one-tap shortcuts to Send, Receive, and Web Share.
 */
class RimiWireWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        appWidgetIds.forEach { widgetId ->
            val views = RemoteViews(context.packageName, R.layout.widget_rimiwire_quick_actions)
            views.setOnClickPendingIntent(
                R.id.widget_btn_send,
                createActionIntent(context, MainActivity.QUICK_ACTION_SEND, 3101)
            )
            views.setOnClickPendingIntent(
                R.id.widget_btn_receive,
                createActionIntent(context, MainActivity.QUICK_ACTION_RECEIVE, 3102)
            )
            views.setOnClickPendingIntent(
                R.id.widget_btn_webshare,
                createActionIntent(context, MainActivity.QUICK_ACTION_WEB_SHARE, 3103)
            )
            views.setOnClickPendingIntent(
                R.id.widget_root,
                createActionIntent(context, MainActivity.QUICK_ACTION_HOME, 3100)
            )
            appWidgetManager.updateAppWidget(widgetId, views)
        }
    }

    private fun createActionIntent(context: Context, action: String, requestCode: Int): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(MainActivity.EXTRA_QUICK_ACTION, action)
        }
        return PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
