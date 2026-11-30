package com.osama.towerscannerplus

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build

/**
 * مستقبِل المكالمة المجدولة (v1.7).
 *
 * - عند المنبّه: يعيد جدولة الغد أولاً (حتى لا تضيع إن تعطل شيء)،
 *   ثم يشغّل خدمة الأتمتة بإجراء المكالمة المجدولة.
 * - عند إقلاع الهاتف: يعيد الجدولة إن كانت المكالمة المجدولة مفعّلة.
 */
class ScheduledCallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        when (intent?.action) {
            Intent.ACTION_BOOT_COMPLETED -> {
                val prefs = CallPrefs(context)
                if (prefs.schedEnabled) {
                    ScheduledCallScheduler.schedule(context)
                }
            }
            ScheduledCallScheduler.ACTION_SCHEDULED_CALL -> {
                val prefs = CallPrefs(context)
                if (!prefs.schedEnabled) return
                // أعد جدولة الغد أولاً.
                ScheduledCallScheduler.schedule(context)
                val svc = Intent(context, CallAutomationService::class.java)
                svc.action = CallAutomationService.ACTION_SCHEDULED_CALL
                try {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        context.startForegroundService(svc)
                    } else {
                        context.startService(svc)
                    }
                } catch (_: Exception) {
                }
            }
        }
    }
}
