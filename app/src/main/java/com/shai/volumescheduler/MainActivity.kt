package com.shai.volumescheduler

import android.app.Activity
import android.app.AlertDialog
import android.app.NotificationManager
import android.app.TimePickerDialog
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {

    private lateinit var list: LinearLayout
    private lateinit var status: TextView
    private lateinit var tempHolder: LinearLayout
    private var dark = false
    private val green = Color.parseColor("#2E7D32")
    private val bg get() = Color.parseColor(if (dark) "#101512" else "#F4FAF5")
    private val card get() = Color.parseColor(if (dark) "#1B241E" else "#FFFFFF")
    private val fg get() = Color.parseColor(if (dark) "#E6EDE7" else "#14211A")
    private val sub get() = Color.parseColor(if (dark) "#9DB0A2" else "#55665A")
    private val accent get() = Color.parseColor(if (dark) "#66BB6A" else "#2E7D32")

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun half() = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        .apply { setMargins(dp(3), dp(3), dp(3), dp(3)) }

    private fun btn(t: String, filled: Boolean, f: () -> Unit): Button = Button(this).apply {
        text = t
        isAllCaps = false
        setTextColor(if (filled) Color.WHITE else accent)
        background = GradientDrawable().apply {
            cornerRadius = dp(12).toFloat()
            if (filled) setColor(green) else { setColor(Color.TRANSPARENT); setStroke(dp(1), accent) }
        }
        setOnClickListener { f() }
    }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        dark = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        window.statusBarColor = Color.parseColor("#1B5E20")

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(bg)
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }
        root.addView(TextView(this).apply {
            text = "מתזמן צליל"
            setTextColor(Color.WHITE)
            textSize = 20f
            typeface = Typeface.DEFAULT_BOLD
            setBackgroundColor(green)
            setPadding(dp(16), dp(12), dp(16), dp(12))
        })

        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(10), dp(12), dp(24))
        }
        status = TextView(this).apply {
            setTextColor(fg)
            textSize = 14f
            setPadding(dp(4), dp(4), dp(4), dp(8))
        }
        content.addView(status)

        val row1 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        row1.addView(btn("הרשאת נא לא להפריע", false) {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
        }, half())
        row1.addView(btn("סנכרן עכשיו", false) {
            if (Scheduler.tempActive(this)) {
                Toast.makeText(this, "שקט זמני פעיל. בטל אותו קודם", Toast.LENGTH_SHORT).show()
            } else {
                Scheduler.applyLatest(this, "ידני")
                Toast.makeText(this, "הוחל המצב לפי החוקים", Toast.LENGTH_SHORT).show()
            }
        }, half())
        content.addView(row1)

        val row2 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        row2.addView(btn("יומן", false) { showLog() }, half())
        row2.addView(btn("עדכון", false) { Updater.check(this) }, half())
        row2.addView(btn("סוללה", false) {
            startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
        }, half())
        content.addView(row2)

        tempHolder = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        content.addView(tempHolder)

        list = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(10), 0, dp(6))
        }
        content.addView(list)

        content.addView(btn("+ הוסף חוק", true) { editor(null) }, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ))
        content.addView(TextView(this).apply {
            text = "גרסה ${BuildConfig.VERSION_NAME}"
            setTextColor(sub)
            textSize = 12f
            gravity = Gravity.CENTER
            setPadding(0, dp(16), 0, 0)
        })

        root.addView(ScrollView(this).apply { addView(content) })
        setContentView(root)
    }

    override fun onResume() {
        super.onResume()
        Scheduler.catchUp(this, "פתיחת האפליקציה")
        Scheduler.scheduleAll(this)
        refresh()
    }

    private fun refresh() {
        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        val sb = StringBuilder(
            if (nm.isNotificationPolicyAccessGranted)
                "✓ ניתנה הרשאת 'נא לא להפריע'"
            else
                "⚠ חסרה הרשאת 'נא לא להפריע'. בלעדיה אי אפשר לעבור משקט לרגיל"
        )
        val tu = Scheduler.tempUntil(this)
        if (tu > System.currentTimeMillis()) {
            sb.append("\n🔕 שקט זמני עד ").append(fmtTime(tu))
        } else {
            Scheduler.nextRule(this)?.let { (r, t) ->
                sb.append("\nהשינוי הבא: ").append(dayLabel(t)).append(" ")
                    .append(r.timeText()).append(" ← ").append(r.modeText())
            }
        }
        status.text = sb.toString()

        tempHolder.removeAllViews()
        val tlp = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { setMargins(dp(3), dp(10), dp(3), dp(3)) }
        if (Scheduler.tempActive(this)) {
            tempHolder.addView(btn("בטל שקט זמני", false) {
                Scheduler.endTemp(this, "בוטל ידנית")
                refresh()
            }, tlp)
        } else {
            tempHolder.addView(btn("שקט זמני", true) { tempDialog() }, tlp)
        }
        list.removeAllViews()
        val rules = Store.load(this).sortedBy { it.hour * 60 + it.minute }
        if (rules.isEmpty()) {
            list.addView(TextView(this).apply {
                text = "עדיין אין חוקים. לחץ על \"הוסף חוק\""
                setTextColor(sub)
                setPadding(dp(4), dp(10), dp(4), dp(10))
            })
        }
        rules.forEach { list.addView(ruleView(it)) }
    }

    private fun ruleView(r: Rule): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(12))
            background = GradientDrawable().apply { setColor(card); cornerRadius = dp(14).toFloat() }
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(0, dp(5), 0, dp(5)) }
        }
        val time = TextView(this).apply {
            text = r.timeText()
            textSize = 26f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(accent)
        }
        val info = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), 0, dp(14), 0)
        }
        info.addView(TextView(this).apply { text = r.details(); setTextColor(fg); textSize = 16f })
        info.addView(TextView(this).apply { text = r.daysText(); setTextColor(sub); textSize = 13f })
        val sw = Switch(this).apply {
            isChecked = r.enabled
            setOnCheckedChangeListener { _, on -> upsert(r.copy(enabled = on)) }
        }
        row.addView(time)
        row.addView(info, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(sw)
        row.setOnClickListener { editor(r) }
        return row
    }

    private fun upsert(r: Rule) {
        val l = Store.load(this)
        val i = l.indexOfFirst { it.id == r.id }
        if (i >= 0) l[i] = r else l.add(r)
        Store.save(this, l)
        Scheduler.scheduleAll(this)
    }

    private fun remove(id: Long) {
        Scheduler.cancel(this, id)
        Store.save(this, Store.load(this).filter { it.id != id })
        Scheduler.scheduleAll(this)
    }

    private fun volRow(box: LinearLayout, label: String, init: Int): Pair<CheckBox, SeekBar> {
        val cb = CheckBox(this).apply { isChecked = init >= 0 }
        val sb = SeekBar(this).apply { max = 100; progress = if (init >= 0) init else 80 }
        fun upd() {
            cb.text = if (cb.isChecked) "$label: ${sb.progress}%" else "$label: ללא שינוי"
            sb.isEnabled = cb.isChecked
        }
        cb.setOnCheckedChangeListener { _, _ -> upd() }
        sb.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar?, p: Int, u: Boolean) = upd()
            override fun onStartTrackingTouch(s: SeekBar?) {}
            override fun onStopTrackingTouch(s: SeekBar?) {}
        })
        upd()
        box.addView(cb)
        box.addView(sb)
        return Pair(cb, sb)
    }

    private fun editor(old: Rule?) {
        var h = old?.hour ?: 7
        var m = old?.minute ?: 0
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setPadding(dp(20), dp(12), dp(20), dp(4))
        }

        val timeBtn = Button(this).apply {
            text = String.format(java.util.Locale.US, "%02d:%02d", h, m)
            textSize = 28f
        }
        timeBtn.setOnClickListener {
            TimePickerDialog(this, { _, hh, mm ->
                h = hh; m = mm
                timeBtn.text = String.format(java.util.Locale.US, "%02d:%02d", h, m)
            }, h, m, true).show()
        }
        box.addView(timeBtn)

        val names = listOf("א", "ב", "ג", "ד", "ה", "ו", "ש")
        val daysRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }
        val dayBoxes = names.mapIndexed { i, n ->
            CheckBox(this).apply { text = n; isChecked = ((old?.days ?: 127) and (1 shl i)) != 0 }
                .also { daysRow.addView(it, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)) }
        }
        box.addView(daysRow)

        val rg = RadioGroup(this).apply { orientation = RadioGroup.HORIZONTAL }
        listOf("רגיל", "רטט", "שקט").forEachIndexed { i, t ->
            rg.addView(RadioButton(this).apply { text = t; id = 100 + i })
        }
        rg.check(100 + (old?.mode ?: 0))
        box.addView(rg)

        val (rc, rs) = volRow(box, "עוצמת צלצול", old?.ringVol ?: 80)
        val (mc, ms) = volRow(box, "עוצמת מדיה", old?.mediaVol ?: -1)

        fun build(): Rule {
            var d = 0
            dayBoxes.forEachIndexed { i, cb -> if (cb.isChecked) d = d or (1 shl i) }
            if (d == 0) d = 127
            return Rule(
                old?.id ?: (System.currentTimeMillis() / 1000), h, m, d,
                rg.checkedRadioButtonId - 100,
                if (rc.isChecked) rs.progress else -1,
                if (mc.isChecked) ms.progress else -1,
                old?.enabled ?: true
            )
        }

        box.addView(Button(this).apply {
            text = "החל עכשיו (בדיקה)"
            setOnClickListener {
                Scheduler.apply(this@MainActivity, build(), "בדיקה")
                Toast.makeText(this@MainActivity, "הוחל", Toast.LENGTH_SHORT).show()
            }
        })

        val dlg = AlertDialog.Builder(this)
            .setView(ScrollView(this).apply { addView(box) })
            .setPositiveButton("שמור") { _, _ -> upsert(build()); refresh() }
            .setNegativeButton("בטל", null)
        if (old != null) dlg.setNeutralButton("מחק") { _, _ -> remove(old.id); refresh() }
        dlg.show()
    }

    private fun fmtTime(t: Long): String =
        java.text.SimpleDateFormat("HH:mm", java.util.Locale.US).format(java.util.Date(t))

    private fun dayLabel(t: Long): String {
        val start = java.util.Calendar.getInstance().apply {
            set(java.util.Calendar.HOUR_OF_DAY, 0)
            set(java.util.Calendar.MINUTE, 0)
            set(java.util.Calendar.SECOND, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis
        val days = ((t - start) / 86400000L).toInt()
        val c = java.util.Calendar.getInstance().apply { timeInMillis = t }
        return when (days) {
            0 -> "היום"
            1 -> "מחר"
            else -> "ביום " + listOf("א", "ב", "ג", "ד", "ה", "ו", "ש")[c.get(java.util.Calendar.DAY_OF_WEEK) - 1]
        }
    }

    private fun tempDialog() {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setPadding(dp(20), dp(12), dp(20), dp(4))
        }
        val rg = RadioGroup(this).apply { orientation = RadioGroup.HORIZONTAL }
        listOf("שקט", "רטט").forEachIndexed { i, t ->
            rg.addView(RadioButton(this).apply { text = t; id = 200 + i })
        }
        rg.check(200)
        box.addView(rg)

        lateinit var dlg: AlertDialog
        val go = { minutes: Int ->
            Scheduler.startTemp(this, if (rg.checkedRadioButtonId == 201) 1 else 2, minutes)
            dlg.dismiss()
            refresh()
            Toast.makeText(this, "שקט זמני עד " + fmtTime(Scheduler.tempUntil(this)), Toast.LENGTH_LONG).show()
        }

        fun row(vararg opts: Pair<Int, String>): LinearLayout {
            val r = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            opts.forEach { (mins, label) ->
                r.addView(Button(this).apply {
                    text = label
                    setOnClickListener { go(mins) }
                }, half())
            }
            return r
        }
        box.addView(row(60 to "שעה", 120 to "שעתיים"))
        box.addView(row(180 to "3 שעות", 240 to "4 שעות"))

        val custom = EditText(this).apply {
            hint = "אחר: מספר שעות (למשל 1.5)"
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
        }
        box.addView(custom)
        box.addView(Button(this).apply {
            text = "התחל"
            setOnClickListener {
                val v = custom.text.toString().replace(',', '.').toDoubleOrNull()
                val mins = if (v == null) 0 else Math.round(v * 60).toInt()
                if (mins in 1..1440) go(mins)
                else Toast.makeText(this@MainActivity, "הכנס בין 0.1 ל-24 שעות", Toast.LENGTH_SHORT).show()
            }
        })

        dlg = AlertDialog.Builder(this)
            .setTitle("שקט זמני")
            .setView(ScrollView(this).apply { addView(box) })
            .setNegativeButton("בטל", null)
            .create()
        dlg.show()
    }

    private fun showLog() {
        val t = Store.logText(this).ifBlank { "היומן ריק" }
        AlertDialog.Builder(this)
            .setTitle("יומן פעולות")
            .setMessage(t)
            .setPositiveButton("סגור", null)
            .show()
    }
}
