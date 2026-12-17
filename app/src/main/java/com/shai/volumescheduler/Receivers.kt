package com.shai.volumescheduler

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        if (i.getBooleanExtra("temp", false)) {
            Scheduler.endTemp(c, "סיום שקט זמני")
            return
        }
        if (i.getBooleanExtra("backup", false)) {
            Scheduler.catchUp(c, "גיבוי")
            Scheduler.scheduleAll(c)
            return
        }
        val id = i.getLongExtra("id", -1L)
        val r = Store.load(c).firstOrNull { it.id == id }
        if (r != null && r.enabled && Scheduler.tempActive(c)) {
            Store.log(c, "דולג על חוק ${r.timeText()} (שקט זמני פעיל)")
        } else {
            Scheduler.catchUp(c, "שעון")
        }
        Scheduler.scheduleAll(c)
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        Scheduler.scheduleAll(c)
        val u = Scheduler.tempUntil(c)
        if (u > System.currentTimeMillis()) {
            Scheduler.resumeTemp(c)
        } else if (u > 0L) {
            Scheduler.endTemp(c, "סיום שקט זמני")
        } else if (i.action == Intent.ACTION_BOOT_COMPLETED) {
            Scheduler.applyLatest(c, "אחרי הדלקה")
        }
    }
}
