package com.willian.agenda

import android.app.Application
import com.willian.agenda.alarm.Notifications
import com.willian.agenda.ui.AppTheme
import com.willian.agenda.ui.CrashLog

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        CrashLog.install(this)
        AppTheme.applySavedMode(this)
        Notifications.createChannels(this)
    }
}
