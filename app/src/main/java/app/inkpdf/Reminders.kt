package app.inkpdf

import android.Manifest
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import app.inkpdf.model.Due
import app.inkpdf.model.Table
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * "Due today" messages for tables that ask for them. One alarm is kept, for the next morning that has
 * something due; no exact-alarm permission is needed, so the phone may deliver it a little late.
 */
object Reminders {
    private const val HOUR = 9
    private const val CHANNEL = "due"
    private const val PREFS = "reminders"

    private fun due(context: Context): List<Due> =
        File(context.filesDir, "books").listFiles { f -> f.name.endsWith(".table") }.orEmpty().flatMap { file ->
            val table = runCatching { Table.decode(file.readBytes()) }.getOrNull()
            if (table?.remind == true) table.due() else emptyList()
        }

    /** Sets the one alarm to the next morning with something due, or clears it. Reads files. */
    fun schedule(context: Context) {
        val alarms = context.getSystemService(AlarmManager::class.java)
        val ring = PendingIntent.getBroadcast(
            context, 0, Intent(context, DueReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val now = LocalDateTime.now()
        val next = due(context).map { it.day.atTime(HOUR, 0) }.filter { it.isAfter(now) }.minOrNull()
        if (next == null) alarms.cancel(ring)
        else alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(), ring)
    }

    fun language(context: Context, arabic: Boolean) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean("arabic", arabic).apply()

    fun allowed(context: Context) =
        Build.VERSION.SDK_INT < 33 || context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    /** Says what is due today, once a day. */
    fun announce(context: Context) {
        if (LocalDateTime.now().hour < HOUR || !allowed(context)) return
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val today = LocalDate.now()
        if (prefs.getLong("said", 0) == today.toEpochDay()) return
        val items = due(context).filter { it.day == today }
        if (items.isEmpty()) return
        val arabic = prefs.getBoolean("arabic", false)
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, if (arabic) "المواعيد" else "Due dates", NotificationManager.IMPORTANCE_DEFAULT),
        )
        val title = if (arabic) "مستحق اليوم: ${items.size}" else "Due today: ${items.size}"
        val words = items.joinToString("\n") { it.words }
        val open = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
        )
        manager.notify(
            1,
            Notification.Builder(context, CHANNEL).setSmallIcon(R.drawable.ic_due).setContentTitle(title)
                .setContentText(words.replace("\n", " · ")).setStyle(Notification.BigTextStyle().bigText(words))
                .setContentIntent(open).setAutoCancel(true).build(),
        )
        prefs.edit().putLong("said", today.toEpochDay()).apply()
    }
}

/** Woken by the alarm, and after a restart, an update or a change of clock, which all drop alarms. */
class DueReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        Thread {
            try {
                Reminders.announce(context)
                Reminders.schedule(context)
            } finally {
                pending.finish()
            }
        }.start()
    }
}
