package com.nih.outingreminder

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.wifi.WifiInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.IBinder

/**
 * v1.3 · WiFi 断开守护：前台服务 + ConnectivityManager.NetworkCallback。
 * v2.0：Java 原样翻译成 Kotlin，防误触规则全部保留：
 * 1. 只在“曾经连上 WiFi、然后断开”时触发；2. 10 分钟内只触发一次；
 * 3. 清单为空或全部已带齐时不触发；
 * 4. 家里 WiFi 识别：读不到 SSID（没给定位权限）时降级为断开任意 WiFi 都触发。
 */
class WifiWatchService : Service() {
    companion object {
        const val ACTION_TEST = "com.nih.outingreminder.ACTION_TEST_WIFI_ALERT"
        const val ACTION_STOP = "com.nih.outingreminder.ACTION_STOP_WIFI_ALERT"
        const val CHANNEL_WATCH = "wifi_watch_channel"
        const val CHANNEL_ALERT = "wifi_alert_channel"
        const val NOTIF_WATCH_ID = 3001
        const val NOTIF_ALERT_ID = 3002
        const val COOLDOWN_MS = 10L * 60L * 1000L // 10 分钟

        fun start(context: Context) {
            val intent = Intent(context, WifiWatchService::class.java)
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) context.startForegroundService(intent)
                else context.startService(intent)
            } catch (_: Exception) {}
        }

        fun stop(context: Context) {
            try { context.stopService(Intent(context, WifiWatchService::class.java)) } catch (_: Exception) {}
        }

        fun test(context: Context) {
            val intent = Intent(context, WifiWatchService::class.java).apply { action = ACTION_TEST }
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) context.startForegroundService(intent)
                else context.startService(intent)
            } catch (_: Exception) {}
        }

        /** 读当前 WiFi 的 SSID；没给定位权限或读不到时返回 null，调用方降级处理。 */
        fun readSsid(context: Context): String? {
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M &&
                    context.checkSelfPermission(android.Manifest.permission.ACCESS_FINE_LOCATION) !=
                    PackageManager.PERMISSION_GRANTED
                ) return null
                val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager ?: return null
                val info: WifiInfo = wm.connectionInfo ?: return null
                var ssid = info.ssid
                if (ssid == null || ssid == "<unknown ssid>") return null
                if (ssid.length >= 2 && ssid.startsWith("\"") && ssid.endsWith("\"")) {
                    ssid = ssid.substring(1, ssid.length - 1)
                }
                return ssid.ifEmpty { null }
            } catch (_: Exception) {
                return null
            }
        }
    }

    private var callback: ConnectivityManager.NetworkCallback? = null
    private var wasWifiConnected = false
    private var lastSsid: String? = null
    private var registered = false

    override fun onCreate() {
        super.onCreate()
        createChannels()
        startForeground(NOTIF_WATCH_ID, buildWatchNotification())
        Store.prefs(this).edit().putBoolean(Store.KEY_WIFI_RUNNING, true).apply()
        registerCallback()
        if (isWifiConnectedNow()) {
            wasWifiConnected = true
            lastSsid = readCurrentSsid()
            maybeSaveHomeSsid()
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent != null) {
            when (intent.action) {
                ACTION_TEST -> { triggerAlert(true); return START_STICKY }
                ACTION_STOP -> { AlertPlayer.stop(this); return START_STICKY }
            }
        }
        if (!registered) registerCallback()
        return START_STICKY
    }

    override fun onDestroy() {
        super.onDestroy()
        unregisterCallback()
        Store.prefs(this).edit().putBoolean(Store.KEY_WIFI_RUNNING, false).apply()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun registerCallback() {
        if (registered) return
        val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
        val request = NetworkRequest.Builder()
            .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
            .build()
        callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                wasWifiConnected = true
                lastSsid = readCurrentSsid()
                maybeSaveHomeSsid()
            }

            override fun onLost(network: Network) {
                if (!wasWifiConnected) return
                wasWifiConnected = false
                val home = prefs().getString(Store.KEY_HOME_SSID, "")
                if (!home.isNullOrEmpty() && !lastSsid.isNullOrEmpty() && home != lastSsid) return
                if (shouldTrigger()) triggerAlert(false)
            }
        }
        try {
            cm.registerNetworkCallback(request, callback!!)
            registered = true
        } catch (_: Exception) {}
    }

    private fun unregisterCallback() {
        if (!registered || callback == null) return
        try {
            val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            cm?.unregisterNetworkCallback(callback!!)
        } catch (_: Exception) {}
        registered = false
        callback = null
    }

    private fun prefs(): SharedPreferences = Store.prefs(this)

    private fun shouldTrigger(): Boolean {
        val prefs = prefs()
        val last = prefs.getLong(Store.KEY_WIFI_LAST_TRIGGER, 0)
        if (System.currentTimeMillis() - last < COOLDOWN_MS) return false
        val total = Store.countTotal(this)
        if (total == 0) return false
        if (Store.countUnchecked(this) == 0) return false
        return true
    }

    private fun triggerAlert(isTest: Boolean) {
        prefs().edit().putLong(Store.KEY_WIFI_LAST_TRIGGER, System.currentTimeMillis()).apply()
        val unchecked = Store.countUnchecked(this)
        val total = Store.countTotal(this)
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        val alertIntent = Intent(this, WifiAlertActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(WifiAlertActivity.EXTRA_TEST, isTest)
        }
        var flags = PendingIntent.FLAG_UPDATE_CURRENT
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) flags = flags or PendingIntent.FLAG_IMMUTABLE
        val fullScreenPi = PendingIntent.getActivity(this, 0, alertIntent, flags)
        val text = if (total == 0) "WiFi 已断开，你可能要出门了，检查一下有没有忘带的东西"
        else "WiFi 已断开，你可能要出门了，还差 $unchecked 样没带"
        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, CHANNEL_ALERT)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
        }
        val notification = builder
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setContentTitle("出门前检查一下！")
            .setContentText(text)
            .setStyle(Notification.BigTextStyle().bigText(text))
            .setContentIntent(fullScreenPi)
            .setFullScreenIntent(fullScreenPi, true)
            .setCategory(Notification.CATEGORY_ALARM)
            .setPriority(Notification.PRIORITY_MAX)
            .setAutoCancel(true)
            .build()
        try { nm?.notify(NOTIF_ALERT_ID, notification) } catch (_: Exception) {}
        try { startActivity(alertIntent) } catch (_: Exception) {}
    }

    private fun createChannels() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val watch = NotificationChannel(CHANNEL_WATCH, "出门守护", NotificationManager.IMPORTANCE_LOW)
        watch.description = "断开 WiFi 时提醒你检查物品的守护服务正在运行"
        nm.createNotificationChannel(watch)
        val alert = NotificationChannel(CHANNEL_ALERT, "出门强提醒", NotificationManager.IMPORTANCE_HIGH)
        alert.description = "断开 WiFi 时的震动、响铃、闪光与全屏强提醒"
        alert.setBypassDnd(true)
        nm.createNotificationChannel(alert)
    }

    private fun buildWatchNotification(): Notification {
        val open = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        var flags = PendingIntent.FLAG_UPDATE_CURRENT
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) flags = flags or PendingIntent.FLAG_IMMUTABLE
        val pi = PendingIntent.getActivity(this, 0, open, flags)
        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, CHANNEL_WATCH)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
        }
        return builder
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("出门守护已开启")
            .setContentText("断开 WiFi 时会提醒你检查物品")
            .setContentIntent(pi)
            .setOngoing(true)
            .build()
    }

    private fun isWifiConnectedNow(): Boolean {
        return try {
            val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                val net = cm.activeNetwork ?: return false
                val caps = cm.getNetworkCapabilities(net)
                caps != null && caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
            } else {
                @Suppress("DEPRECATION")
                val info = cm.activeNetworkInfo
                info != null && info.isConnected && info.type == ConnectivityManager.TYPE_WIFI
            }
        } catch (_: Exception) {
            false
        }
    }

    private fun readCurrentSsid(): String? = readSsid(this)

    private fun maybeSaveHomeSsid() {
        val prefs = prefs()
        if (!prefs.getString(Store.KEY_HOME_SSID, "").isNullOrEmpty()) return
        if (!lastSsid.isNullOrEmpty()) {
            prefs.edit().putString(Store.KEY_HOME_SSID, lastSsid).apply()
        }
    }
}
