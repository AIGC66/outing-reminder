package com.nih.outingreminder;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;

/** 手机重启后恢复每日提醒 */
public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null) return;
        if (!Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction())) return;
        SharedPreferences prefs = context.getSharedPreferences(
                MainActivity.PREFS, Context.MODE_PRIVATE);
        if (prefs.getBoolean(MainActivity.KEY_REMINDER_ON, false)) {
            int hour = prefs.getInt(MainActivity.KEY_HOUR, 7);
            int minute = prefs.getInt(MainActivity.KEY_MINUTE, 30);
            ReminderReceiver.schedule(context, hour, minute);
        }
        // v1.3：重启后如 WiFi 守护开关开着，恢复前台守护服务（与每日提醒开关无关）
        if (prefs.getBoolean(MainActivity.KEY_WIFI_ON, false)) {
            WifiWatchService.start(context);
        }
    }
}
