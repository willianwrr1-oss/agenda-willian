package com.willian.agenda

import android.app.Application
import com.willian.agenda.alarm.Notifications
import com.willian.agenda.ui.AppTheme
import com.willian.agenda.ui.CrashLog
import com.willian.agenda.ui.Lang

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        CrashLog.install(this)
        AppTheme.applySavedMode(this)
        Lang.applySaved(this)
        Notifications.createChannels(this)
    }
}
