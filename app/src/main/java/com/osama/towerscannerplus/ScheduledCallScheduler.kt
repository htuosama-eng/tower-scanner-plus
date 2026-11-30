package com.osama.towerscannerplus

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import java.util.Calendar

/**
 * جدولة المكالمة اليومية المجدولة (v1.7: وقت واحد، v1.8: نافذة من–إلى).
 *
 * - منبّه دقيق يومي عند بداية النافذة؛ خلال النافذة تراقب الخدمة البرج
 *   المثبّت وتتصل عند الوصول إليه، فإن انتهت النافذة دون ذلك تتخطى اليوم.
 * - النافذة قد تعبر منتصف الليل (مثلاً 22:00–02:00).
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

    /** أقرب وقت قادم لبداية النافذة (اليوم إن لم تمر، وإلا غداً). */
    fun nextWindowStartMillis(fromHour: Int, fromMinute: Int): Long {
        val now = Calendar.getInstance()
        val trigger = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, fromHour)
            set(Calendar.MINUTE, fromMinute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        if (trigger.timeInMillis <= now.timeInMillis) {
            trigger.add(Calendar.DAY_OF_YEAR, 1)
        }
        return trigger.timeInMillis
    }

    /**
     * نهاية النافذة التي تبدأ عند startMs (مللي ثانية).
     * إن كانت النهاية <= البداية فالنافذة تعبر منتصف الليل.
     * إن تساوت البداية والنهاية فالنافذة يوم كامل.
     */
    fun windowEndMillis(
        startMs: Long, fromHour: Int, fromMinute: Int, toHour: Int, toMinute: Int
    ): Long {
        val startMin = fromHour * 60 + fromMinute
        val toMin = toHour * 60 + toMinute
        var durMin = toMin - startMin
        if (durMin <= 0) durMin += 24 * 60
        return startMs + durMin * 60_000L
    }

    fun schedule(context: Context) {
        val prefs = CallPrefs(context)
        if (!prefs.schedEnabled) return
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val trigger = nextWindowStartMillis(prefs.schedFromHour, prefs.schedFromMinute)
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

    /** وصف النافذة القادمة للعرض، مثل "اليوم 14:00 – 16:00" أو "غداً 22:00 – 02:00". */
    fun describeNext(context: Context): String {
        val prefs = CallPrefs(context)
        val start = nextWindowStartMillis(prefs.schedFromHour, prefs.schedFromMinute)
        val end = windowEndMillis(
            start, prefs.schedFromHour, prefs.schedFromMinute,
            prefs.schedToHour, prefs.schedToMinute
        )
        val cal = Calendar.getInstance().apply { timeInMillis = start }
        val today = Calendar.getInstance()
        val dayWord = if (cal.get(Calendar.DAY_OF_YEAR) == today.get(Calendar.DAY_OF_YEAR) &&
            cal.get(Calendar.YEAR) == today.get(Calendar.YEAR)
        ) "اليوم" else "غداً"
        val sh = String.format("%02d", cal.get(Calendar.HOUR_OF_DAY))
        val sm = String.format("%02d", cal.get(Calendar.MINUTE))
        val endCal = Calendar.getInstance().apply { timeInMillis = end }
        val eh = String.format("%02d", endCal.get(Calendar.HOUR_OF_DAY))
        val em = String.format("%02d", endCal.get(Calendar.MINUTE))
        return "$dayWord $sh:$sm – $eh:$em"
    }

    /** تنسيق وقت (ساعة:دقيقة) من مللي ثانية. */
    fun formatTime(millis: Long): String {
        val cal = Calendar.getInstance().apply { timeInMillis = millis }
        return String.format(
            "%02d:%02d",
            cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE)
        )
    }
}
