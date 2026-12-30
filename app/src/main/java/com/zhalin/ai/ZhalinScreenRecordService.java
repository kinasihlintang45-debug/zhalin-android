package com.zhalin.ai;

import android.app.Service;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.ContentValues;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.media.MediaRecorder;
import android.media.projection.MediaProjection;
import android.media.projection.MediaProjectionManager;
import android.net.Uri;
import android.os.Build;
import android.os.IBinder;
import android.os.Handler;
import android.os.Looper;
import android.os.ParcelFileDescriptor;
import android.provider.MediaStore;
import android.util.DisplayMetrics;
import android.view.WindowManager;
import java.io.FileDescriptor;
import java.io.IOException;

/** Records the live Godot 3D preview as silent MP4; narration is intentionally left for user dubbing. */
public final class ZhalinScreenRecordService extends Service {
    public static final String ACTION_START = "com.zhalin.ai.RECORD_START";
    public static final String ACTION_STOP = "com.zhalin.ai.RECORD_STOP";
    public static final String EXTRA_RESULT_CODE = "result_code";
    public static final String EXTRA_RESULT_DATA = "result_data";
    private static final String CHANNEL = "zhalin_recording";
    private MediaProjection projection;
    private VirtualDisplay display;
    private MediaRecorder recorder;
    private Uri outputUri;
    private ParcelFileDescriptor outputDescriptor;
    private boolean recordingStarted;
    private boolean stopping;

    @Override public IBinder onBind(Intent intent) { return null; }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && ACTION_STOP.equals(intent.getAction())) {
            stopRecording();
            return START_NOT_STICKY;
        }
        if (recordingStarted) return START_NOT_STICKY;
        if (intent == null) { stopSelf(); return START_NOT_STICKY; }
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                startForeground(41, notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION);
            } else {
                startForeground(41, notification());
            }
            int resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, 0);
            Intent resultData = getResultData(intent);
            MediaProjectionManager manager = (MediaProjectionManager) getSystemService(MEDIA_PROJECTION_SERVICE);
            projection = manager.getMediaProjection(resultCode, resultData);
            if (projection == null) throw new IOException("Izin perekaman layar tidak tersedia.");
            projection.registerCallback(new MediaProjection.Callback() {
                @Override public void onStop() { stopRecording(); }
            }, new Handler(Looper.getMainLooper()));
            startRecorder();
            recordingStarted = true;
        } catch (Exception error) {
            stopRecording();
            android.util.Log.e("ZhalinRecorder", "Cannot start screen recording", error);
        }
        return START_NOT_STICKY;
    }

    private Intent getResultData(Intent intent) {
        if (Build.VERSION.SDK_INT >= 33) return intent.getParcelableExtra(EXTRA_RESULT_DATA, Intent.class);
        return intent.getParcelableExtra(EXTRA_RESULT_DATA);
    }

    private Notification notification() {
        NotificationManager manager = getSystemService(NotificationManager.class);
        if (Build.VERSION.SDK_INT >= 26) {
            manager.createNotificationChannel(new NotificationChannel(CHANNEL, "Perekaman ZHALIN", NotificationManager.IMPORTANCE_LOW));
            return new Notification.Builder(this, CHANNEL).setContentTitle("ZHALIN sedang merekam")
                    .setContentText("Adegan 3D direkam tanpa audio untuk dubbing sendiri.")
                    .setSmallIcon(android.R.drawable.presence_video_online).build();
        }
        return new Notification.Builder(this).setContentTitle("ZHALIN sedang merekam")
                .setSmallIcon(android.R.drawable.presence_video_online).build();
    }

    private void startRecorder() throws Exception {
        DisplayMetrics metrics = new DisplayMetrics();
        WindowManager wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        wm.getDefaultDisplay().getRealMetrics(metrics);
        float scale = Math.min(1.0f, Math.min(1920.0f / metrics.widthPixels, 1080.0f / metrics.heightPixels));
        int width = Math.max(2, ((int) (metrics.widthPixels * scale)) & ~1);
        int height = Math.max(2, ((int) (metrics.heightPixels * scale)) & ~1);
        int density = metrics.densityDpi;

        ContentValues values = new ContentValues();
        values.put(MediaStore.Video.Media.DISPLAY_NAME, "ZHALIN-3D-" + System.currentTimeMillis() + ".mp4");
        values.put(MediaStore.Video.Media.MIME_TYPE, "video/mp4");
        if (Build.VERSION.SDK_INT >= 29) {
            values.put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/ZHALIN");
            values.put(MediaStore.Video.Media.IS_PENDING, 1);
        }
        outputUri = getContentResolver().insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values);
        if (outputUri == null) throw new IOException("Tidak dapat membuat file MP4.");
        outputDescriptor = getContentResolver().openFileDescriptor(outputUri, "w");
        if (outputDescriptor == null) throw new IOException("Tidak dapat membuka file MP4.");
        FileDescriptor fd = outputDescriptor.getFileDescriptor();

        recorder = Build.VERSION.SDK_INT >= 31 ? new MediaRecorder(this) : new MediaRecorder();
        recorder.setVideoSource(MediaRecorder.VideoSource.SURFACE);
        recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
        recorder.setVideoEncoder(MediaRecorder.VideoEncoder.H264);
        recorder.setVideoSize(width, height);
        recorder.setVideoFrameRate(30);
        recorder.setVideoEncodingBitRate(6_000_000);
        recorder.setOutputFile(fd);
        recorder.prepare();
        display = projection.createVirtualDisplay("ZHALIN-3D-MP4", width, height, density,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, recorder.getSurface(), null, null);
        recorder.start();
        recordingStarted = true;
    }

    private void stopRecording() {
        if (stopping) return;
        stopping = true;
        if (display != null) { display.release(); display = null; }
        if (recorder != null) {
            try { recorder.stop(); } catch (RuntimeException ignored) { }
            try { recorder.reset(); recorder.release(); } catch (Exception ignored) { }
            recorder = null;
        }
        if (projection != null) { MediaProjection old = projection; projection = null; try { old.stop(); } catch (Exception ignored) { } }
        if (outputDescriptor != null) { try { outputDescriptor.close(); } catch (IOException ignored) { } outputDescriptor = null; }
        if (outputUri != null) {
            if (recordingStarted) {
                ContentValues values = new ContentValues();
                if (Build.VERSION.SDK_INT >= 29) values.put(MediaStore.Video.Media.IS_PENDING, 0);
                getContentResolver().update(outputUri, values, null, null);
            } else {
                getContentResolver().delete(outputUri, null, null);
            }
            outputUri = null;
        }
        recordingStarted = false;
        stopForeground(STOP_FOREGROUND_REMOVE);
        stopSelf();
        stopping = false;
    }

    @Override public void onDestroy() { stopRecording(); super.onDestroy(); }
}