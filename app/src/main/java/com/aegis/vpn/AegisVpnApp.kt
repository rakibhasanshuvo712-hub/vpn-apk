package com.aegis.vpn

import android.app.Application
import com.aegis.vpn.vpn.NotificationHelper

class AegisVpnApp : Application() {
    override fun onCreate() {
        super.onCreate()
        NotificationHelper.ensureChannel(this)
    }
}
