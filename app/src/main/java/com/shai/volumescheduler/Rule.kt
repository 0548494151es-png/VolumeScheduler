package com.shai.volumescheduler

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

/** mode: 0 = רגיל, 1 = רטט, 2 = שקט. ringVol/mediaVol: -1 = ללא שינוי, אחרת אחוז 0-100. days: מסכת ביטים, ביט 0 = יום ראשון. */
data class Rule(
    val id: Long,
    val hour: Int,
    val minute: Int,
    val days: Int,
    val mode: Int,
    val ringVol: Int,
    val mediaVol: Int,
    val enabled: Boolean
) {
    fun toJson(): JSONObject = JSONObject()
        .put("id", id).put("h", hour).put("m", minute).put("d", days)
        .put("mode", mode).put("r", ringVol).put("v", mediaVol).put("e", enabled)

    fun timeText(): String = String.format(Locale.US, "%02d:%02d", hour, minute)

    fun modeText(): String = when (mode) {
        0 -> "רגיל"
        1 -> "רטט"
        else -> "שקט"
    }

    fun daysText(): String {
        if (days == 127) return "כל יום"
        val names = listOf("א", "ב", "ג", "ד", "ה", "ו", "ש")
        return names.filterIndexed { i, _ -> (days and (1 shl i)) != 0 }.joinToString(", ")
    }

    fun details(): String {
        val sb = StringBuilder(modeText())
        if (mode == 0 && ringVol >= 0) sb.append(" · צלצול $ringVol%")
        if (mediaVol >= 0) sb.append(" · מדיה $mediaVol%")
        return sb.toString()
    }

    companion object {
        fun fromJson(o: JSONObject) = Rule(
            o.getLong("id"), o.getInt("h"), o.getInt("m"), o.getInt("d"),
            o.getInt("mode"), o.getInt("r"), o.getInt("v"), o.getBoolean("e")
        )
    }
}

object Store {
    private fun sp(c: Context) = c.getSharedPreferences("vs", Context.MODE_PRIVATE)

    fun load(c: Context): MutableList<Rule> {
        val a = JSONArray(sp(c).getString("rules", "[]") ?: "[]")
        val l = mutableListOf<Rule>()
        for (i in 0 until a.length()) l.add(Rule.fromJson(a.getJSONObject(i)))
        return l
    }

    fun save(c: Context, l: List<Rule>) {
        val a = JSONArray()
        l.forEach { a.put(it.toJson()) }
        sp(c).edit().putString("rules", a.toString()).apply()
    }

    @Synchronized
    fun log(c: Context, text: String) {
        val stamp = java.text.SimpleDateFormat("dd/MM HH:mm:ss", Locale.US).format(java.util.Date())
        val old = sp(c).getString("log", "") ?: ""
        val lines = (listOf("$stamp  $text") + old.split("\n").filter { it.isNotBlank() }).take(50)
        sp(c).edit().putString("log", lines.joinToString("\n")).apply()
    }

    fun logText(c: Context): String = sp(c).getString("log", "") ?: ""
}
