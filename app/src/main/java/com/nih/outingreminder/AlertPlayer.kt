package com.nih.outingreminder

import android.content.Context
import android.hardware.camera2.CameraAccessException
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator

/**
 * v1.3 · 强提醒三件套：震动 + 响铃 + 闪光，全部循环，直到显式 stop() 为止。
 * v2.0：Java 原样翻译成 Kotlin，行为不变。每一项独立 try/catch。
 */
object AlertPlayer {
    private var vibrator: Vibrator? = null
    private var mediaPlayer: MediaPlayer? = null
    private var torchThread: Thread? = null
    @Volatile private var torchRunning = false
    @Volatile private var playing = false
    private var torchCameraId: String? = null

    fun isPlaying(): Boolean = playing

    @Synchronized
    fun start(context: Context) {
        stop(context)
        playing = true
        val app = context.applicationContext
        startVibration(app)
        startRing(app)
        startTorch(app)
    }

    @Synchronized
    fun stop(context: Context?) {
        playing = false
        torchRunning = false
        torchThread?.interrupt()
        torchThread = null
        try { vibrator?.cancel() } catch (_: Exception) {}
        vibrator = null
        try {
            mediaPlayer?.let { if (it.isPlaying) it.stop(); it.release() }
        } catch (_: Exception) {}
        mediaPlayer = null
        try {
            if (context != null && torchCameraId != null) {
                val cm = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager
                cm?.setTorchMode(torchCameraId!!, false)
            }
        } catch (_: Exception) {}
    }

    private fun startVibration(context: Context) {
        try {
            val v = context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator ?: return
            if (!v.hasVibrator()) return
            vibrator = v
            val pattern = longArrayOf(0, 500, 500, 500)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                v.vibrate(VibrationEffect.createWaveform(pattern, 0))
            } else {
                @Suppress("DEPRECATION")
                v.vibrate(pattern, 0)
            }
        } catch (_: Exception) {}
    }

    private fun startRing(context: Context) {
        try {
            var uri: Uri? = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            if (uri == null) uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            if (uri == null) uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
            if (uri == null) return
            val mp = MediaPlayer()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                mp.setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
            } else {
                @Suppress("DEPRECATION")
                mp.setAudioStreamType(android.media.AudioManager.STREAM_ALARM)
            }
            mp.setDataSource(context, uri)
            mp.isLooping = true
            mp.prepare()
            mp.start()
            mediaPlayer = mp
        } catch (_: Exception) {
            try { mediaPlayer?.release() } catch (_: Exception) {}
            mediaPlayer = null
        }
    }

    /** 手电闪烁：亮 500ms / 灭 500ms 循环，最长 30 秒；无闪光灯或无相机权限时跳过。 */
    private fun startTorch(context: Context) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M &&
                context.checkSelfPermission(android.Manifest.permission.CAMERA) !=
                android.content.pm.PackageManager.PERMISSION_GRANTED
            ) return
            val cm = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager ?: return
            var id: String? = null
            for (cid in cm.cameraIdList) {
                val c = cm.getCameraCharacteristics(cid)
                if (c.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true) { id = cid; break }
            }
            if (id == null) return
            torchCameraId = id
            torchRunning = true
            torchThread = Thread {
                val deadline = System.currentTimeMillis() + 30_000L
                var on = false
                while (torchRunning && System.currentTimeMillis() < deadline) {
                    try {
                        on = !on
                        cm.setTorchMode(id, on)
                        Thread.sleep(500)
                    } catch (_: InterruptedException) {
                        break
                    } catch (_: Exception) {
                        break
                    }
                }
                try { cm.setTorchMode(id, false) } catch (_: Exception) {}
                torchRunning = false
            }.also { it.start() }
        } catch (_: Exception) {}
    }
}
