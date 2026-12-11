package com.nih.outingreminder;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

import java.util.Calendar;

public class ReminderReceiver extends BroadcastReceiver {

    static final String CHANNEL_ID = "outing_reminder_channel";
    static final int NOTIFICATION_ID = 1001;
    static final int REQUEST_CODE = 2001;

    @Override
    public void onReceive(Context context, Intent intent) {
        int total = MainActivity.countTotal(context);
        int unchecked = MainActivity.countUnchecked(context);

        String content;
        if (total == 0) {
            content = "你的出门清单还是空的，快去添加今天要带的物品吧";
        } else if (unchecked == 0) {
            content = "全部物品都已带齐，可以放心出门了";
        } else {
            content = "还有 " + unchecked + " 样物品没带（共 " + total + " 样），出门前检查一下";
        }

        NotificationManager nm =
                (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_ID, "出门提醒", NotificationManager.IMPORTANCE_DEFAULT);
            channel.setDescription("每天定时提醒检查出门物品");
            nm.createNotificationChannel(channel);
        }

        Intent openIntent = new Intent(context, MainActivity.class);
        openIntent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            flags |= PendingIntent.FLAG_IMMUTABLE;
        }
        PendingIntent pi = PendingIntent.getActivity(context, 0, openIntent, flags);

        Notification.Builder builder;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            builder = new Notification.Builder(context, CHANNEL_ID);
        } else {
            builder = new Notification.Builder(context);
        }
        Notification notification = builder
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle("出门前检查一下")
                .setContentText(content)
                .setStyle(new Notification.BigTextStyle().bigText(content))
                .setContentIntent(pi)
                .setAutoCancel(true)
                .setDefaults(Notification.DEFAULT_ALL)
                .build();
        nm.notify(NOTIFICATION_ID, notification);

        // 精确闹钟是一次性的：触发后若提醒仍开启，顺手约下一天；
        // 非精确 setRepeating 路径不需要这一步。
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            android.app.AlarmManager am =
                    (android.app.AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
            if (am != null && am.canScheduleExactAlarms()) {
                android.content.SharedPreferences prefs = context.getSharedPreferences(
                        MainActivity.PREFS, Context.MODE_PRIVATE);
                if (prefs.getBoolean(MainActivity.KEY_REMINDER_ON, false)) {
                    schedule(context, prefs.getInt(MainActivity.KEY_HOUR, 7),
                            prefs.getInt(MainActivity.KEY_MINUTE, 30));
                }
            }
        }
    }

    /** 每天在 hour:minute 触发一次提醒。
     * 目标 API 34：精确闹钟是特殊权限。能拿到 SCHEDULE_EXACT_ALARM 时用
     * setExactAndAllowWhileIdle 精确触发一次（触发后由 onReceive 再约下一天）；
     * 拿不到时降级为 setRepeating 非精确每日重复（可能晚几分钟，不崩），
     * 提醒页已有对应说明文字。 */
    static void schedule(Context context, int hour, int minute) {
        AlarmManager am = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        Intent intent = new Intent(context, ReminderReceiver.class);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            flags |= PendingIntent.FLAG_IMMUTABLE;
        }
        PendingIntent pi = PendingIntent.getBroadcast(context, REQUEST_CODE, intent, flags);

        Calendar cal = Calendar.getInstance();
        cal.set(Calendar.HOUR_OF_DAY, hour);
        cal.set(Calendar.MINUTE, minute);
        cal.set(Calendar.SECOND, 0);
        cal.set(Calendar.MILLISECOND, 0);
        if (cal.getTimeInMillis() <= System.currentTimeMillis()) {
            cal.add(Calendar.DAY_OF_YEAR, 1); // 今天的时间已过，从明天开始
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && am.canScheduleExactAlarms()) {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, cal.getTimeInMillis(), pi);
        } else {
            am.setRepeating(AlarmManager.RTC_WAKEUP, cal.getTimeInMillis(),
                    AlarmManager.INTERVAL_DAY, pi);
        }
    }

    static void cancel(Context context) {
        AlarmManager am = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        Intent intent = new Intent(context, ReminderReceiver.class);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            flags |= PendingIntent.FLAG_IMMUTABLE;
        }
        PendingIntent pi = PendingIntent.getBroadcast(context, REQUEST_CODE, intent, flags);
        am.cancel(pi);
        pi.cancel();
    }
}
