package com.osama.towerscannerplus

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import java.util.Calendar

/**
 * جدولة المكالمة اليومية المجدولة (v1.7).
 *
 * - منبّه دقيق يومي في الساعة والدقيقة المحفوظتين.
 * - عند الإقلاع (BOOT_COMPLETED) يعيد المستقبِل الجدولة تلقائياً.
 * - إن لم يسمح النظام بالمنبهات الدقيقة (أندرويد 12+) يستخدم منبهاً
 *   غير دقيق قد يتأخر دقائق — يُطلب الإذن من شاشة الإعدادات.
 */
object ScheduledCallScheduler {

    const val ACTION_SCHEDULED_CALL = "com.osama.towerscannerplus.SCHEDULED_CALL"
    private const val REQUEST_CODE = 9101

    fun alarmIntent(context: Context): PendingIntent {
        val intent = Intent(context, ScheduledCallReceiver::class.java)
        intent.action = ACTION_SCHEDULED_CALL
        return PendingIntent.getBroadcast(
            context, REQUEST_CODE, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    /** أقرب وقت قادم للساعة:الدقيقة المحفوظتين (اليوم إن لم يمر، وإلا غداً). */
    fun nextTriggerMillis(hour: Int, minute: Int): Long {
        val now = Calendar.getInstance()
        val trigger = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        if (trigger.timeInMillis <= now.timeInMillis) {
            trigger.add(Calendar.DAY_OF_YEAR, 1)
        }
        return trigger.timeInMillis
    }

    fun schedule(context: Context) {
        val prefs = CallPrefs(context)
        if (!prefs.schedEnabled) return
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val trigger = nextTriggerMillis(prefs.schedHour, prefs.schedMinute)
        val pi = alarmIntent(context)
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && am.canScheduleExactAlarms()) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, trigger, pi)
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, trigger, pi)
            } else {
                am.setExact(AlarmManager.RTC_WAKEUP, trigger, pi)
            }
        } catch (_: SecurityException) {
            // بلا إذن المنبه الدقيق: منبه غير دقيق كاحتياط.
            try {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, trigger, pi)
            } catch (_: Exception) {
            }
        } catch (_: Exception) {
        }
    }

    fun cancel(context: Context) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        try {
            am.cancel(alarmIntent(context))
        } catch (_: Exception) {
        }
    }

    /** هل يسمح النظام للمنبهات الدقيقة؟ (أندرويد 12+). */
    fun canScheduleExact(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        return try {
            val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            am.canScheduleExactAlarms()
        } catch (_: Exception) {
            false
        }
    }

    /** وصف موعد التشغيل القادم للعرض، مثل "اليوم 14:30" أو "غداً 02:00". */
    fun describeNext(context: Context): String {
        val prefs = CallPrefs(context)
        val trigger = nextTriggerMillis(prefs.schedHour, prefs.schedMinute)
        val cal = Calendar.getInstance().apply { timeInMillis = trigger }
        val today = Calendar.getInstance()
        val dayWord = if (cal.get(Calendar.DAY_OF_YEAR) == today.get(Calendar.DAY_OF_YEAR) &&
            cal.get(Calendar.YEAR) == today.get(Calendar.YEAR)
        ) "اليوم" else "غداً"
        val hh = String.format("%02d", cal.get(Calendar.HOUR_OF_DAY))
        val mm = String.format("%02d", cal.get(Calendar.MINUTE))
        return "$dayWord $hh:$mm"
    }
}
