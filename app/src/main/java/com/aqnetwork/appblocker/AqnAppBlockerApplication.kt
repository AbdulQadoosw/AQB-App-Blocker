package com.aqnetwork.appblocker

import android.app.Application
import com.aqnetwork.appblocker.data.AppRuleRepository

class AqnAppBlockerApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        AppRuleRepository.initialize(this)
    }
}
