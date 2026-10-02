package com.willian.agenda

import android.app.Application
import com.willian.agenda.alarm.Notifications
import com.willian.agenda.ui.AppTheme

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        AppTheme.applySavedMode(this)
        Notifications.createChannels(this)
    }
}
