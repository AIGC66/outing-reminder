package com.nih.outingreminder;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.NetworkRequest;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.IBinder;

/**
 * v1.3 · WiFi 断开守护：前台服务 + ConnectivityManager.NetworkCallback。
 * 不用已废弃的 CONNECTIVITY_CHANGE 广播。服务活着时即使应用退到后台、
 * 被划掉，也能收到 WiFi 断开事件。
 *
 * 防误触规则（全部在 shouldTrigger 里）：
 * 1. 只在“曾经连上 WiFi、然后断开”时触发：开机未连 WiFi、WiFi 本来就关着
 *    时 wasWifiConnected 为 false，不触发。
 * 2. 10 分钟内只触发一次，防 WiFi 抖动反复响。
 * 3. 清单为空或全部已带齐时不触发（没什么可提醒的）。
 * 4. 家里 WiFi 识别：开启时若能读到当前 SSID 就存为“家里 WiFi”，只在断开
 *    这个 SSID 时触发；读不到 SSID（没给定位权限）时降级为断开任意 WiFi 都触发。
 *
 * Android 14：foregroundServiceType="specialUse"，用途是“断开 WiFi 时出门提醒”，
 * Manifest 里有 PROPERTY_SPECIAL_USE_FGS_SUBTYPE 说明；服务常驻通知写明用途。
 */
public class WifiWatchService extends Service {

    static final String ACTION_TEST = "com.nih.outingreminder.ACTION_TEST_WIFI_ALERT";
    static final String ACTION_STOP = "com.nih.outingreminder.ACTION_STOP_WIFI_ALERT";
    static final String CHANNEL_WATCH = "wifi_watch_channel";
    static final String CHANNEL_ALERT = "wifi_alert_channel";
    static final int NOTIF_WATCH_ID = 3001;
    static final int NOTIF_ALERT_ID = 3002;
    static final long COOLDOWN_MS = 10L * 60L * 1000L; // 10 分钟

    private ConnectivityManager.NetworkCallback callback;
    private boolean wasWifiConnected = false;
    private String lastSsid = null; // 最近一次连上的 SSID（断开时用来比对“家里 WiFi”）
    private boolean registered = false;

    @Override
    public void onCreate() {
        super.onCreate();
        createChannels();
        startForeground(NOTIF_WATCH_ID, buildWatchNotification());
        getSharedPreferences(MainActivity.PREFS, Context.MODE_PRIVATE)
                .edit().putBoolean(MainActivity.KEY_WIFI_RUNNING, true).apply();
        registerCallback();
        // 服务启动时若正连着 WiFi，记下当前状态与 SSID，避免“开机未连”误判为断开
        if (isWifiConnectedNow()) {
            wasWifiConnected = true;
            lastSsid = readCurrentSsid();
            maybeSaveHomeSsid();
        }
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null) {
            if (ACTION_TEST.equals(intent.getAction())) {
                triggerAlert(true); // 测试：绕过冷却与清单检查，完整走一遍强提醒
                return START_STICKY;
            }
            if (ACTION_STOP.equals(intent.getAction())) {
                AlertPlayer.stop(this);
                return START_STICKY;
            }
        }
        // 服务被系统杀掉后重启：重新挂通知、重新注册回调
        if (!registered) registerCallback();
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        unregisterCallback();
        getSharedPreferences(MainActivity.PREFS, Context.MODE_PRIVATE)
                .edit().putBoolean(MainActivity.KEY_WIFI_RUNNING, false).apply();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    // ---------- NetworkCallback ----------

    private void registerCallback() {
        if (registered) return;
        ConnectivityManager cm = (ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE);
        if (cm == null) return;
        NetworkRequest request = new NetworkRequest.Builder()
                .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                .build();
        callback = new ConnectivityManager.NetworkCallback() {
            @Override
            public void onAvailable(Network network) {
                wasWifiConnected = true;
                lastSsid = readCurrentSsid();
                maybeSaveHomeSsid();
            }

            @Override
            public void onLost(Network network) {
                if (!wasWifiConnected) return; // 本来就没连：不触发
                wasWifiConnected = false;
                // 家里 WiFi 识别：存过家里 SSID 且这次断开的不是它，就不触发
                String home = getPrefs().getString(MainActivity.KEY_HOME_SSID, "");
                if (home != null && !home.isEmpty()
                        && lastSsid != null && !lastSsid.isEmpty()
                        && !home.equals(lastSsid)) {
                    return;
                }
                if (shouldTrigger()) triggerAlert(false);
            }
        };
        try {
            cm.registerNetworkCallback(request, callback);
            registered = true;
        } catch (Exception ignored) {}
    }

    private void unregisterCallback() {
        if (!registered || callback == null) return;
        try {
            ConnectivityManager cm = (ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm != null) cm.unregisterNetworkCallback(callback);
        } catch (Exception ignored) {}
        registered = false;
        callback = null;
    }

    // ---------- 触发判断 ----------

    /** 防误触 + 冷却 + 清单检查（测试触发不走这里）。 */
    private boolean shouldTrigger() {
        SharedPreferences prefs = getPrefs();
        long last = prefs.getLong(MainActivity.KEY_WIFI_LAST_TRIGGER, 0);
        if (System.currentTimeMillis() - last < COOLDOWN_MS) return false; // 10 分钟内只一次
        int total = MainActivity.countTotal(this);
        if (total == 0) return false; // 清单为空：没什么可提醒
        if (MainActivity.countUnchecked(this) == 0) return false; // 全部带齐：不用提醒
        return true;
    }

    /** 触发强提醒：记时间 → 发全屏通知（锁屏也能弹）→ 直接启动强弹窗 Activity。 */
    private void triggerAlert(boolean isTest) {
        getPrefs().edit()
                .putLong(MainActivity.KEY_WIFI_LAST_TRIGGER, System.currentTimeMillis())
                .apply();
        int unchecked = MainActivity.countUnchecked(this);
        int total = MainActivity.countTotal(this);

        NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        Intent alertIntent = new Intent(this, WifiAlertActivity.class);
        alertIntent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP
                | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        alertIntent.putExtra(WifiAlertActivity.EXTRA_TEST, isTest);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) flags |= PendingIntent.FLAG_IMMUTABLE;
        PendingIntent fullScreenPi = PendingIntent.getActivity(this, 0, alertIntent, flags);

        String text = total == 0
                ? "WiFi 已断开，你可能要出门了，检查一下有没有忘带的东西"
                : "WiFi 已断开，你可能要出门了，还差 " + unchecked + " 样没带";
        Notification.Builder builder;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            builder = new Notification.Builder(this, CHANNEL_ALERT);
        } else {
            builder = new Notification.Builder(this);
        }
        Notification notification = builder
                .setSmallIcon(android.R.drawable.ic_dialog_alert)
                .setContentTitle("出门前检查一下！")
                .setContentText(text)
                .setStyle(new Notification.BigTextStyle().bigText(text))
                .setContentIntent(fullScreenPi)
                .setFullScreenIntent(fullScreenPi, true)
                .setCategory(Notification.CATEGORY_ALARM)
                .setPriority(Notification.PRIORITY_MAX)
                .setAutoCancel(true)
                .build();
        if (nm != null) {
            try { nm.notify(NOTIF_ALERT_ID, notification); } catch (Exception ignored) {}
        }
        // 双通道：能直接启动就直接弹 Activity（锁屏由 Activity 自己亮屏）；
        // Android 14 后台启动受限时走上面的 fullScreenIntent 通知兜底。
        try {
            startActivity(alertIntent);
        } catch (Exception ignored) {}
    }

    // ---------- 通知 ----------

    private void createChannels() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return;
        NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;
        NotificationChannel watch = new NotificationChannel(CHANNEL_WATCH,
                "出门守护", NotificationManager.IMPORTANCE_LOW);
        watch.setDescription("断开 WiFi 时提醒你检查物品的守护服务正在运行");
        nm.createNotificationChannel(watch);
        NotificationChannel alert = new NotificationChannel(CHANNEL_ALERT,
                "出门强提醒", NotificationManager.IMPORTANCE_HIGH);
        alert.setDescription("断开 WiFi 时的震动、响铃、闪光与全屏强提醒");
        alert.setBypassDnd(true);
        nm.createNotificationChannel(alert);
    }

    private Notification buildWatchNotification() {
        Intent open = new Intent(this, MainActivity.class);
        open.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) flags |= PendingIntent.FLAG_IMMUTABLE;
        PendingIntent pi = PendingIntent.getActivity(this, 0, open, flags);
        Notification.Builder builder;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            builder = new Notification.Builder(this, CHANNEL_WATCH);
        } else {
            builder = new Notification.Builder(this);
        }
        return builder
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle("出门守护已开启")
                .setContentText("断开 WiFi 时会提醒你检查物品")
                .setContentIntent(pi)
                .setOngoing(true)
                .build();
    }

    // ---------- SSID ----------

    private SharedPreferences getPrefs() {
        return getSharedPreferences(MainActivity.PREFS, Context.MODE_PRIVATE);
    }

    /** 当前是否连着 WiFi（走 NetworkCapabilities，不依赖已废弃 API）。 */
    private boolean isWifiConnectedNow() {
        try {
            ConnectivityManager cm = (ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm == null) return false;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                android.net.Network net = cm.getActiveNetwork();
                if (net == null) return false;
                NetworkCapabilities caps = cm.getNetworkCapabilities(net);
                return caps != null && caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI);
            }
            //noinspection deprecation
            android.net.NetworkInfo info = cm.getActiveNetworkInfo();
            return info != null && info.isConnected()
                    && info.getType() == ConnectivityManager.TYPE_WIFI;
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * 读当前 WiFi 的 SSID。Android 上读 SSID 需要定位权限（且系统定位开关打开）；
     * 没给权限或读不到时返回 null，调用方按“任意 WiFi 断开都提醒”降级，不崩溃。
     */
    static String readSsid(Context context) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M
                    && context.checkSelfPermission(android.Manifest.permission.ACCESS_FINE_LOCATION)
                    != PackageManager.PERMISSION_GRANTED) {
                return null;
            }
            WifiManager wm = (WifiManager) context.getApplicationContext()
                    .getSystemService(Context.WIFI_SERVICE);
            if (wm == null) return null;
            WifiInfo info = wm.getConnectionInfo();
            if (info == null) return null;
            String ssid = info.getSSID();
            if (ssid == null || ssid.equals("<unknown ssid>")) return null;
            if (ssid.length() >= 2 && ssid.startsWith("\"") && ssid.endsWith("\"")) {
                ssid = ssid.substring(1, ssid.length() - 1);
            }
            return ssid.isEmpty() ? null : ssid;
        } catch (Exception e) {
            return null;
        }
    }

    private String readCurrentSsid() {
        return readSsid(this);
    }

    /** 开启时若能读到当前 SSID 且还没存过“家里 WiFi”，就把它存下来。 */
    private void maybeSaveHomeSsid() {
        SharedPreferences prefs = getPrefs();
        if (prefs.getString(MainActivity.KEY_HOME_SSID, "") != null
                && !prefs.getString(MainActivity.KEY_HOME_SSID, "").isEmpty()) return;
        if (lastSsid != null && !lastSsid.isEmpty()) {
            prefs.edit().putString(MainActivity.KEY_HOME_SSID, lastSsid).apply();
        }
    }

    // ---------- 对外启动 / 停止 ----------

    static void start(Context context) {
        Intent intent = new Intent(context, WifiWatchService.class);
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent);
            } else {
                context.startService(intent);
            }
        } catch (Exception ignored) {}
    }

    static void stop(Context context) {
        try {
            context.stopService(new Intent(context, WifiWatchService.class));
        } catch (Exception ignored) {}
    }

    static void test(Context context) {
        Intent intent = new Intent(context, WifiWatchService.class);
        intent.setAction(ACTION_TEST);
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent);
            } else {
                context.startService(intent);
            }
        } catch (Exception ignored) {}
    }
}
