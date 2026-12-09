package com.okapi.manager

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import java.util.Calendar

/** Rappels : début de mois (rapports à recueillir) et veille de la date limite du S-10 (20 septembre). */
class Reminder : BroadcastReceiver() {
    override fun onReceive(ctx: Context, i: Intent) {
        val prefs = ctx.getSharedPreferences("ui", 0)
        if (prefs.getBoolean("notif", true)) {
            val kind = i.getStringExtra("kind") ?: "mois"
            val prev = Calendar.getInstance().apply { add(Calendar.MONTH, -1) }
            val mois = Labels.moisLong(String.format("%04d-%02d-01", prev.get(Calendar.YEAR), prev.get(Calendar.MONTH) + 1))
            val (titre, texte) = if (kind == "s10")
                "Rapport S-10" to "Le rapport d'analyse annuelle est à envoyer avant le 20 septembre."
            else "Rapports de $mois" to "C'est le début du mois : pensez à recueillir les rapports de prédication."
            val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (Build.VERSION.SDK_INT >= 26) nm.createNotificationChannel(NotificationChannel("rappels", "Rappels", NotificationManager.IMPORTANCE_DEFAULT))
            val open = PendingIntent.getActivity(ctx, 1, Intent(ctx, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            val n = NotificationCompat.Builder(ctx, "rappels").setSmallIcon(android.R.drawable.ic_popup_reminder)
                .setContentTitle(titre).setContentText(texte).setContentIntent(open).setAutoCancel(true).build()
            try { nm.notify(if (kind == "s10") 20 else 10, n) } catch (_: SecurityException) {}
        }
        Notify.schedule(ctx)
    }
}

object Notify {
    fun schedule(ctx: Context) {
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val now = Calendar.getInstance()
        fun at(y: Int, m: Int, d: Int) = Calendar.getInstance().apply { set(y, m, d, 8, 0, 0); set(Calendar.MILLISECOND, 0) }
        var mois = at(now.get(Calendar.YEAR), now.get(Calendar.MONTH), 1)
        if (!mois.after(now)) mois = at(now.get(Calendar.YEAR), now.get(Calendar.MONTH) + 1, 1)
        var s10 = at(now.get(Calendar.YEAR), Calendar.SEPTEMBER, 19)
        if (!s10.after(now)) s10 = at(now.get(Calendar.YEAR) + 1, Calendar.SEPTEMBER, 19)
        val (t, kind) = if (mois.before(s10)) mois to "mois" else s10 to "s10"
        val pi = PendingIntent.getBroadcast(ctx, 7, Intent(ctx, Reminder::class.java).putExtra("kind", kind), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        am.set(AlarmManager.RTC, t.timeInMillis, pi)
    }
}
