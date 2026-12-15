package com.shai.volumescheduler

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.core.content.FileProvider
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

object Updater {
    const val REPO = "0548494151es-png/VolumeScheduler"

    fun check(act: Activity) {
        fun say(t: String) = act.runOnUiThread { Toast.makeText(act, t, Toast.LENGTH_LONG).show() }
        say("בודק עדכון...")
        Thread {
            try {
                val con = URL("https://api.github.com/repos/$REPO/releases/latest")
                    .openConnection() as HttpURLConnection
                con.connectTimeout = 15000
                con.readTimeout = 15000
                con.setRequestProperty("Accept", "application/vnd.github+json")
                if (con.responseCode != 200) {
                    say("אין גישה לעדכונים (קוד ${con.responseCode}). העדכון מהאפליקציה עובד רק אם הריפו ציבורי")
                    return@Thread
                }
                val j = JSONObject(con.inputStream.bufferedReader().readText())
                val ver = j.getString("tag_name").removePrefix("v").toIntOrNull() ?: 0
                if (ver <= BuildConfig.VERSION_CODE) {
                    say("הגרסה שלך עדכנית")
                    return@Thread
                }
                val assets = j.getJSONArray("assets")
                var url: String? = null
                for (k in 0 until assets.length()) {
                    val a = assets.getJSONObject(k)
                    if (a.getString("name").endsWith(".apk")) url = a.getString("browser_download_url")
                }
                if (url == null) {
                    say("לא נמצא קובץ APK בגרסה החדשה")
                    return@Thread
                }
                say("מוריד גרסה $ver...")
                val f = File(act.getExternalFilesDir(null), "update.apk")
                val dl = URL(url).openConnection() as HttpURLConnection
                dl.connectTimeout = 15000
                dl.readTimeout = 30000
                dl.inputStream.use { input -> f.outputStream().use { out -> input.copyTo(out) } }
                act.runOnUiThread { install(act, f) }
            } catch (e: Exception) {
                say("שגיאה בעדכון: ${e.message}")
            }
        }.start()
    }

    private fun install(act: Activity, f: File) {
        if (Build.VERSION.SDK_INT >= 26 && !act.packageManager.canRequestPackageInstalls()) {
            Toast.makeText(act, "אשר התקנה ממקור זה, ואז לחץ שוב על עדכון", Toast.LENGTH_LONG).show()
            act.startActivity(
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${act.packageName}"))
            )
            return
        }
        val uri = FileProvider.getUriForFile(act, "${act.packageName}.fp", f)
        act.startActivity(
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        )
    }
}
