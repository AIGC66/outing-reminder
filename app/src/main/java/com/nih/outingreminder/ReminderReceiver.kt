package com.nih.outingreminder

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import java.util.Calendar

/**
 * v2.0：Java 原样翻译成 Kotlin。每日提醒：
 * 精确闹钟能拿到时 setExactAndAllowWhileIdle（触发后由 onReceive 再约下一天），
 * 拿不到时降级 setRepeating 非精确每日重复（可能晚几分钟，不崩）。
 */
class ReminderReceiver : BroadcastReceiver() {
    companion object {
        const val CHANNEL_ID = "outing_reminder_channel"
        const val NOTIFICATION_ID = 1001
        const val REQUEST_CODE = 2001

        fun schedule(context: Context, hour: Int, minute: Int) {
            val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            val intent = Intent(context, ReminderReceiver::class.java)
            var flags = PendingIntent.FLAG_UPDATE_CURRENT
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) flags = flags or PendingIntent.FLAG_IMMUTABLE
            val pi = PendingIntent.getBroadcast(context, REQUEST_CODE, intent, flags)
            val cal = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, hour)
                set(Calendar.MINUTE, minute)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
                if (timeInMillis <= System.currentTimeMillis()) add(Calendar.DAY_OF_YEAR, 1)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && am.canScheduleExactAlarms()) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, cal.timeInMillis, pi)
            } else {
                am.setRepeating(AlarmManager.RTC_WAKEUP, cal.timeInMillis, AlarmManager.INTERVAL_DAY, pi)
            }
        }

        fun cancel(context: Context) {
            val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            val intent = Intent(context, ReminderReceiver::class.java)
            var flags = PendingIntent.FLAG_UPDATE_CURRENT
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) flags = flags or PendingIntent.FLAG_IMMUTABLE
            val pi = PendingIntent.getBroadcast(context, REQUEST_CODE, intent, flags)
            am.cancel(pi)
            pi.cancel()
        }
    }

    override fun onReceive(context: Context, intent: Intent?) {
        val total = Store.countTotal(context)
        val unchecked = Store.countUnchecked(context)
        val content = when {
            total == 0 -> "你的出门清单还是空的，快去添加今天要带的物品吧"
            unchecked == 0 -> "全部物品都已带齐，可以放心出门了"
            else -> "还有 $unchecked 样物品没带（共 $total 样），出门前检查一下"
        }
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(CHANNEL_ID, "出门提醒", NotificationManager.IMPORTANCE_DEFAULT)
            channel.description = "每天定时提醒检查出门物品"
            nm.createNotificationChannel(channel)
        }
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        var flags = PendingIntent.FLAG_UPDATE_CURRENT
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) flags = flags or PendingIntent.FLAG_IMMUTABLE
        val pi = PendingIntent.getActivity(context, 0, openIntent, flags)
        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(context, CHANNEL_ID)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(context)
        }
        val notification = builder
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("出门前检查一下")
            .setContentText(content)
            .setStyle(Notification.BigTextStyle().bigText(content))
            .setContentIntent(pi)
            .setAutoCancel(true)
            .setDefaults(Notification.DEFAULT_ALL)
            .build()
        nm.notify(NOTIFICATION_ID, notification)

        // 精确闹钟是一次性的：触发后若提醒仍开启，顺手约下一天。
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
            if (am != null && am.canScheduleExactAlarms()) {
                val prefs = Store.prefs(context)
                if (prefs.getBoolean(Store.KEY_REMINDER_ON, false)) {
                    schedule(context, prefs.getInt(Store.KEY_HOUR, 7), prefs.getInt(Store.KEY_MINUTE, 30))
                }
            }
        }
    }
}

/** 手机重启后恢复每日提醒与 WiFi 守护（与 v1.x 完全一致）。 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != Intent.ACTION_BOOT_COMPLETED) return
        val prefs = Store.prefs(context)
        if (prefs.getBoolean(Store.KEY_REMINDER_ON, false)) {
            ReminderReceiver.schedule(
                context,
                prefs.getInt(Store.KEY_HOUR, 7),
                prefs.getInt(Store.KEY_MINUTE, 30)
            )
        }
        if (prefs.getBoolean(Store.KEY_WIFI_ON, false)) {
            WifiWatchService.start(context)
        }
    }
}
