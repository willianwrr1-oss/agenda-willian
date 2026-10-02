package com.willian.agenda.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import com.willian.agenda.data.ActivityDb

class CalendarWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) {
        ids.forEach { update(ctx, mgr, it) }
    }

    override fun onAppWidgetOptionsChanged(ctx: Context, mgr: AppWidgetManager, id: Int, newOptions: Bundle?) {
        update(ctx, mgr, id)
    }

    override fun onDeleted(ctx: Context, ids: IntArray) {
        ids.forEach { WidgetPrefs.delete(ctx, it) }
    }

    override fun onReceive(ctx: Context, intent: Intent) {
        super.onReceive(ctx, intent)
        when (intent.action) {
            ACTION_PREV, ACTION_NEXT, ACTION_TODAY -> {
                val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
                if (id != AppWidgetManager.INVALID_APPWIDGET_ID) {
                    val cur = WidgetPrefs.offset(ctx, id)
                    val next = when (intent.action) {
                        ACTION_PREV -> cur - 1
                        ACTION_NEXT -> cur + 1
                        else -> 0
                    }
                    WidgetPrefs.setOffset(ctx, id, next)
                    update(ctx, AppWidgetManager.getInstance(ctx), id)
                }
            }
            Intent.ACTION_DATE_CHANGED, Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED -> updateAll(ctx)
        }
    }

    companion object {
        const val ACTION_PREV = "com.willian.agenda.widget.PREV"
        const val ACTION_NEXT = "com.willian.agenda.widget.NEXT"
        const val ACTION_TODAY = "com.willian.agenda.widget.TODAY"

        fun update(ctx: Context, mgr: AppWidgetManager, id: Int) {
            val s = WidgetPrefs.load(ctx, id)
            val rv = WidgetRenderer.build(ctx, id, s, WidgetPrefs.offset(ctx, id), ActivityDb.of(ctx).all().filter { !it.done })
            mgr.updateAppWidget(id, rv)
        }

        /**
         * Atualiza agora e de novo logo depois. Alguns launchers (como o One UI da Samsung)
         * descartam a primeira atualização feita enquanto o app está na frente.
         */
        fun refresh(ctx: Context) {
            val app = ctx.applicationContext
            updateAll(app)
            val mgr = AppWidgetManager.getInstance(app)
            val ids = mgr.getAppWidgetIds(ComponentName(app, CalendarWidgetProvider::class.java))
            if (ids.isNotEmpty()) {
                app.sendBroadcast(
                    Intent(AppWidgetManager.ACTION_APPWIDGET_UPDATE)
                        .setClass(app, CalendarWidgetProvider::class.java)
                        .putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids)
                )
                Handler(Looper.getMainLooper()).postDelayed({ updateAll(app) }, 1500L)
            }
        }

        fun updateAll(ctx: Context) {
            val mgr = AppWidgetManager.getInstance(ctx)
            val ids = mgr.getAppWidgetIds(ComponentName(ctx, CalendarWidgetProvider::class.java))
            ids.forEach { update(ctx, mgr, it) }
        }
    }
}
