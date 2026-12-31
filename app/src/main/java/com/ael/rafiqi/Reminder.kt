package com.ael.rafiqi

import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import java.time.ZonedDateTime

/**
 * One notification a day at the time the user chose, made by the phone itself. Phones delay alarms, so two aim at the same
 * minute, as in Re-Iman: the first to come shows it and sets the pair for the next day.
 */
object Reminder {
    private const val ID = 1

    private fun settings(context: Context) = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    /** Minutes after midnight, or null when there is no reminder. */
    fun time(context: Context) = settings(context).getInt("reminder", -1).takeIf { it >= 0 }

    fun set(context: Context, time: Int?) {
        settings(context).edit().putInt("reminder", time ?: -1).apply()
        schedule(context)
    }

    fun schedule(context: Context) {
        val alarms = context.getSystemService(AlarmManager::class.java)
        val time = time(context)
        if (time == null) return listOf(0, 1).forEach { alarms.cancel(tick(context, it)) }
        val now = ZonedDateTime.now()
        val today = now.toLocalDate().atTime(time / 60, time % 60).atZone(now.zone)
        val next = (if (today.isAfter(now)) today else today.plusDays(1)).toInstant().toEpochMilli()
        alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, tick(context, 0))
        alarms.setWindow(AlarmManager.RTC_WAKEUP, next, 10 * 60_000L, tick(context, 1))
    }

    private fun tick(context: Context, code: Int) =
        PendingIntent.getBroadcast(context, code, Intent(context, ReminderReceiver::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    /** Shown also when today's goal is reached, and says so: a reminder that stays away looks broken. */
    @SuppressLint("MissingPermission") // without the permission, Android drops the notification
    fun show(context: Context) {
        val history = historyFile(context).read()
        val today = today()
        val due = history.memory().values.sumOf { ayahs -> ayahs.values.count { it.due <= today } }
        val done = history.ayahsOn(today) >= settings(context).getInt("goal", 5)
        val notifications = context.getSystemService(NotificationManager::class.java)
        notifications.createNotificationChannel(NotificationChannel("daily", context.getString(R.string.reminder), NotificationManager.IMPORTANCE_DEFAULT))
        val open = Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        notifications.notify(
            ID,
            NotificationCompat.Builder(context, "daily").setSmallIcon(R.drawable.ic_mark).setColor(0xFF1B6E3C.toInt()).setAutoCancel(true).setOnlyAlertOnce(true)
                .setContentTitle(context.getString(if (done) R.string.goal_reached else R.string.reminder_title))
                .setContentText(if (due > 0 && !done) context.getString(R.string.reminder_due, due) else context.getString(R.string.reminder_text))
                .setContentIntent(PendingIntent.getActivity(context, 0, open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)).build(),
        )
    }
}

/** Without an action it is the reminder's own alarm; otherwise the phone started again, or its clock or the app changed. */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == null && Reminder.time(context) != null) Reminder.show(context.inLanguage())
        Reminder.schedule(context)
    }
}
