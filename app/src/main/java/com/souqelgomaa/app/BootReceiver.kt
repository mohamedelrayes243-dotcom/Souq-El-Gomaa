package com.souqelgomaa.app

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build

// يرجّع خدمة الإشعارات بعد إعادة تشغيل الموبايل أو تحديث التطبيق
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED && intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        initFirebase(c)
        runCatching { scheduleAlerts(c) }
        if (auth.currentUser == null) return
        val service = Intent(c, AlertService::class.java)
        runCatching { if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(service) else c.startService(service) }
    }
}
