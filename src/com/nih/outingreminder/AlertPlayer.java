package com.nih.outingreminder;

import android.content.Context;
import android.hardware.camera2.CameraAccessException;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraManager;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Build;
import android.os.VibrationEffect;
import android.os.Vibrator;

/**
 * v1.3 · 强提醒三件套：震动 + 响铃 + 闪光，全部循环，直到显式 stop() 为止。
 * 每一项都独立 try/catch：无闪光灯 / 没给相机权限 / 无闹钟声时跳过该项，
 * 其余两项照常，绝不崩溃。所有状态都存在静态字段里，Service 与
 * WifiAlertActivity 共用同一份播放状态，避免重复启动两套声音。
 */
public final class AlertPlayer {

    private static Vibrator vibrator;
    private static MediaPlayer mediaPlayer;
    private static Thread torchThread;
    private static volatile boolean torchRunning = false;
    private static volatile boolean playing = false;
    private static String torchCameraId;

    private AlertPlayer() {}

    public static synchronized boolean isPlaying() {
        return playing;
    }

    /** 开始三件套。已在播放时先停掉旧的再重开，避免叠加。 */
    public static synchronized void start(Context context) {
        stop(context);
        playing = true;
        Context app = context.getApplicationContext();
        startVibration(app);
        startRing(app);
        startTorch(app);
    }

    /** 停止三件套：停震动、停铃声、灭手电、停闪烁线程。任何一步失败都继续往下走。 */
    public static synchronized void stop(Context context) {
        playing = false;
        torchRunning = false;
        if (torchThread != null) {
            torchThread.interrupt();
            torchThread = null;
        }
        try {
            if (vibrator != null) vibrator.cancel();
        } catch (Exception ignored) {}
        vibrator = null;
        try {
            if (mediaPlayer != null) {
                if (mediaPlayer.isPlaying()) mediaPlayer.stop();
                mediaPlayer.release();
            }
        } catch (Exception ignored) {}
        mediaPlayer = null;
        // 灭手电：尽力做，失败也不崩
        try {
            if (context != null && torchCameraId != null) {
                CameraManager cm = (CameraManager) context.getSystemService(Context.CAMERA_SERVICE);
                if (cm != null) cm.setTorchMode(torchCameraId, false);
            }
        } catch (Exception ignored) {}
    }

    private static void startVibration(Context context) {
        try {
            vibrator = (Vibrator) context.getSystemService(Context.VIBRATOR_SERVICE);
            if (vibrator == null || !vibrator.hasVibrator()) return;
            long[] pattern = {0, 500, 500, 500};
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(VibrationEffect.createWaveform(pattern, 0));
            } else {
                //noinspection deprecation
                vibrator.vibrate(pattern, 0);
            }
        } catch (Exception ignored) {}
    }

    private static void startRing(Context context) {
        try {
            Uri uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM);
            if (uri == null) uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION);
            if (uri == null) uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE);
            if (uri == null) return;
            mediaPlayer = new MediaPlayer();
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                mediaPlayer.setAudioAttributes(new AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build());
            } else {
                //noinspection deprecation
                mediaPlayer.setAudioStreamType(android.media.AudioManager.STREAM_ALARM);
            }
            mediaPlayer.setDataSource(context, uri);
            mediaPlayer.setLooping(true);
            mediaPlayer.prepare();
            mediaPlayer.start();
        } catch (Exception ignored) {
            try {
                if (mediaPlayer != null) { mediaPlayer.release(); }
            } catch (Exception ignored2) {}
            mediaPlayer = null;
        }
    }

    /** 手电闪烁：亮 500ms / 灭 500ms 循环，最长 30 秒；无闪光灯或无相机权限时跳过。 */
    private static void startTorch(final Context context) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M
                    && context.checkSelfPermission(android.Manifest.permission.CAMERA)
                    != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                return; // 没给相机权限：跳过闪光，震动和响铃照常
            }
            CameraManager cm = (CameraManager) context.getSystemService(Context.CAMERA_SERVICE);
            if (cm == null) return;
            String id = null;
            for (String cid : cm.getCameraIdList()) {
                CameraCharacteristics c = cm.getCameraCharacteristics(cid);
                Boolean flash = c.get(CameraCharacteristics.FLASH_INFO_AVAILABLE);
                if (flash != null && flash) { id = cid; break; }
            }
            if (id == null) return; // 无闪光灯：跳过
            torchCameraId = id;
            final CameraManager fcm = cm;
            final String fid = id;
            torchRunning = true;
            torchThread = new Thread(new Runnable() {
                @Override public void run() {
                    long deadline = System.currentTimeMillis() + 30000L;
                    boolean on = false;
                    while (torchRunning && System.currentTimeMillis() < deadline) {
                        try {
                            on = !on;
                            fcm.setTorchMode(fid, on);
                            Thread.sleep(500);
                        } catch (InterruptedException e) {
                            break;
                        } catch (Exception e) {
                            break; // 手电被系统占用等：停闪烁，不崩
                        }
                    }
                    try { fcm.setTorchMode(fid, false); } catch (Exception ignored) {}
                    torchRunning = false;
                }
            });
            torchThread.start();
        } catch (Exception ignored) {}
    }
}
