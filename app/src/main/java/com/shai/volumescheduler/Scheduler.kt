package com.shai.volumescheduler

import android.app.AlarmManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.Build
import java.util.Calendar

object Scheduler {

    private fun pi(c: Context, id: Long): PendingIntent {
        val i = Intent(c, AlarmReceiver::class.java).putExtra("id", id)
        return PendingIntent.getBroadcast(
            c, id.toInt(), i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun at(rule: Rule, base: Long, offsetDays: Int): Pair<Long, Boolean> {
        val cal = Calendar.getInstance()
        cal.timeInMillis = base
        cal.add(Calendar.DAY_OF_YEAR, offsetDays)
        cal.set(Calendar.HOUR_OF_DAY, rule.hour)
        cal.set(Calendar.MINUTE, rule.minute)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        val dow = cal.get(Calendar.DAY_OF_WEEK) - 1 // 0 = ראשון
        return Pair(cal.timeInMillis, (rule.days and (1 shl dow)) != 0)
    }

    fun nextTrigger(rule: Rule, from: Long): Long {
        for (off in 0..7) {
            val (t, ok) = at(rule, from, off)
            if (ok && t > from) return t
        }
        return -1L
    }

    fun lastTrigger(rule: Rule, now: Long): Long {
        for (off in 0 downTo -7) {
            val (t, ok) = at(rule, now, off)
            if (ok && t <= now) return t
        }
        return -1L
    }

    fun cancel(c: Context, id: Long) {
        val am = c.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        am.cancel(pi(c, id))
    }

    private fun backupPi(c: Context): PendingIntent {
        val i = Intent(c, AlarmReceiver::class.java).putExtra("backup", true)
        return PendingIntent.getBroadcast(
            c, 2, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun showPi(c: Context): PendingIntent =
        PendingIntent.getActivity(
            c, 3, Intent(c, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

    fun scheduleAll(c: Context) {
        val am = c.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val now = System.currentTimeMillis()
        if (sp(c).getLong("applied_t", 0L) == 0L) sp(c).edit().putLong("applied_t", now).apply()
        var soonest = -1L
        for (r in Store.load(c)) {
            val p = pi(c, r.id)
            val t = if (r.enabled) nextTrigger(r, now) else -1L
            if (t < 0) {
                am.cancel(p)
            } else {
                // setAlarmClock: הסוג האמין ביותר, לא נחסם ע"י Doze או חיסכון בסוללה
                try {
                    am.setAlarmClock(AlarmManager.AlarmClockInfo(t, showPi(c)), p)
                } catch (e: Exception) {
                    am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, t, p)
                }
                if (soonest < 0 || t < soonest) soonest = t
            }
        }
        // התראת גיבוי 3 דקות אחרי השינוי הקרוב: אם הראשונה לא קרתה, זו תתקן
        val bp = backupPi(c)
        if (soonest > 0) {
            setAt(c, soonest + 3 * 60_000L, bp)
        } else {
            am.cancel(bp)
        }
        val key = "sched_$soonest"
        if (sp(c).getString("last_sched", "") != key) {
            sp(c).edit().putString("last_sched", key).apply()
            if (soonest > 0) {
                Store.log(c, "תוזמן שינוי הבא ל-" +
                    java.text.SimpleDateFormat("dd/MM HH:mm", java.util.Locale.US).format(java.util.Date(soonest)))
            }
        }
    }

    /** מחיל את החוק האחרון שזמנו עבר ועדיין לא הוחל (אם ההתראה המקורית התפספסה). */
    fun catchUp(c: Context, why: String) {
        if (tempActive(c)) return
        val now = System.currentTimeMillis()
        var best: Rule? = null
        var bestT = 0L
        for (r in Store.load(c)) {
            if (!r.enabled) continue
            val t = lastTrigger(r, now)
            if (t > bestT) { bestT = t; best = r }
        }
        val applied = sp(c).getLong("applied_t", 0L)
        if (best != null && bestT > applied) {
            apply(c, best, why)
            sp(c).edit().putLong("applied_t", bestT).apply()
        }
    }

    // ---- שקט זמני ----
    private fun sp(c: Context) = c.getSharedPreferences("vs", Context.MODE_PRIVATE)

    fun tempUntil(c: Context): Long = sp(c).getLong("temp_until", 0L)

    fun tempActive(c: Context): Boolean = tempUntil(c) > System.currentTimeMillis()

    private fun tempPi(c: Context): PendingIntent {
        val i = Intent(c, AlarmReceiver::class.java).putExtra("temp", true)
        return PendingIntent.getBroadcast(
            c, 1, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun setAt(c: Context, t: Long, p: PendingIntent) {
        val am = c.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        if (Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()) {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, t, p)
        } else {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, t, p)
        }
    }

    private fun applyTempState(c: Context) {
        val am = c.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val vibrate = sp(c).getInt("temp_mode", 2) == 1
        try {
            am.ringerMode = if (vibrate) AudioManager.RINGER_MODE_VIBRATE else AudioManager.RINGER_MODE_SILENT
        } catch (e: Exception) {
            try {
                am.ringerMode = AudioManager.RINGER_MODE_VIBRATE
                Store.log(c, "שקט זמני: חסרה הרשאת 'נא לא להפריע', הוחל רטט במקום שקט")
            } catch (e2: Exception) {
                Store.log(c, "שקט זמני נכשל: ${e2.message}")
            }
        }
    }

    /** mode: 1 = רטט, 2 = שקט. */
    fun startTemp(c: Context, mode: Int, minutes: Int) {
        val am = c.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val ed = sp(c).edit()
        if (!tempActive(c)) ed.putInt("temp_prev", am.ringerMode)
        val until = System.currentTimeMillis() + minutes * 60_000L
        ed.putLong("temp_until", until).putInt("temp_mode", mode).apply()
        applyTempState(c)
        setAt(c, until, tempPi(c))
        Store.log(c, "שקט זמני התחיל ל-$minutes דקות")
    }

    fun resumeTemp(c: Context) {
        applyTempState(c)
        setAt(c, tempUntil(c), tempPi(c))
    }

    fun endTemp(c: Context, why: String) {
        val prev = sp(c).getInt("temp_prev", AudioManager.RINGER_MODE_NORMAL)
        sp(c).edit().putLong("temp_until", 0L).apply()
        val am = c.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        am.cancel(tempPi(c))
        val applied = Store.load(c).any { it.enabled } && applyLatest(c, why)
        if (!applied) {
            try {
                (c.getSystemService(Context.AUDIO_SERVICE) as AudioManager).ringerMode = prev
            } catch (e: Exception) {
            }
            Store.log(c, "$why ← חזרה למצב הקודם")
        }
        scheduleAll(c)
    }

    fun nextRule(c: Context): Pair<Rule, Long>? {
        val now = System.currentTimeMillis()
        var best: Pair<Rule, Long>? = null
        for (r in Store.load(c)) {
            if (!r.enabled) continue
            val t = nextTrigger(r, now)
            val b = best
            if (t > 0 && (b == null || t < b.second)) best = Pair(r, t)
        }
        return best
    }

    /** מחיל את החוק האחרון שהזמן שלו עבר (לשימוש אחרי הדלקת הטלפון או בלחיצה ידנית). */
    fun applyLatest(c: Context, why: String): Boolean {
        val now = System.currentTimeMillis()
        var best: Rule? = null
        var bestT = 0L
        for (r in Store.load(c)) {
            if (!r.enabled) continue
            val t = lastTrigger(r, now)
            if (t > bestT) { bestT = t; best = r }
        }
        if (best != null) {
            apply(c, best, why)
            sp(c).edit().putLong("applied_t", bestT).apply()
            return true
        }
        Store.log(c, "$why: אין חוק פעיל להחלה")
        return false
    }

    fun apply(c: Context, r: Rule, why: String) {
        val am = c.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val nm = c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val problems = StringBuilder()

        if (r.mode == 0) {
            try {
                if (nm.isNotificationPolicyAccessGranted &&
                    nm.currentInterruptionFilter != NotificationManager.INTERRUPTION_FILTER_ALL
                ) nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALL)
            } catch (e: Exception) {
                problems.append(" [DND: ${e.message}]")
            }
        }

        try {
            am.ringerMode = when (r.mode) {
                0 -> AudioManager.RINGER_MODE_NORMAL
                1 -> AudioManager.RINGER_MODE_VIBRATE
                else -> AudioManager.RINGER_MODE_SILENT
            }
        } catch (e: Exception) {
            problems.append(" [מצב צלצול: ${e.message}]")
        }

        if (r.mode == 0 && r.ringVol >= 0) {
            try {
                val max = am.getStreamMaxVolume(AudioManager.STREAM_RING)
                val v = Math.max(1, Math.round(max * r.ringVol / 100f))
                am.setStreamVolume(AudioManager.STREAM_RING, v, 0)
            } catch (e: Exception) {
                problems.append(" [עוצמת צלצול: ${e.message}]")
            }
        }

        if (r.mediaVol >= 0) {
            try {
                val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                am.setStreamVolume(AudioManager.STREAM_MUSIC, Math.round(max * r.mediaVol / 100f), 0)
            } catch (e: Exception) {
                problems.append(" [עוצמת מדיה: ${e.message}]")
            }
        }

        val actual = when (am.ringerMode) {
            AudioManager.RINGER_MODE_NORMAL -> "רגיל"
            AudioManager.RINGER_MODE_VIBRATE -> "רטט"
            else -> "שקט"
        }
        Store.log(c, "$why ${r.timeText()} ← ${r.modeText()} (בפועל: $actual)$problems")
    }
}
