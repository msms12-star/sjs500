package com.sjs500.meet;

import android.app.Activity;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.graphics.Bitmap;
import android.graphics.PixelFormat;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.media.Image;
import android.media.ImageReader;
import android.media.projection.MediaProjection;
import android.media.projection.MediaProjectionManager;
import android.os.Build;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.IBinder;
import android.util.Base64;
import android.util.DisplayMetrics;
import android.view.WindowManager;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;

public class ScreenShareService extends Service {
    public interface FrameListener {
        void onFrame(String base64Jpeg, int width, int height);
    }

    public static final String EXTRA_RESULT_CODE = "resultCode";
    public static final String EXTRA_DATA = "data";
    private static final String CHANNEL_ID = "sjs500_screenshare_channel";
    private static final int NOTIF_ID = 5001;

    private static volatile FrameListener frameListener;
    public static void setFrameListener(FrameListener listener) {
        frameListener = listener;
    }

    private MediaProjection mediaProjection;
    private VirtualDisplay virtualDisplay;
    private ImageReader imageReader;
    private HandlerThread handlerThread;
    private Handler bgHandler;
    private int capWidth = 720;
    private int capHeight = 1280;
    private long lastFrameMs = 0;

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        createNotificationChannel();
        Notification.Builder nb = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
            ? new Notification.Builder(this, CHANNEL_ID)
            : new Notification.Builder(this);
        Notification notif = nb
            .setContentTitle("SJS 500 MEET")
            .setContentText("Sharing your phone screen")
            .setSmallIcon(android.R.drawable.ic_menu_share)
            .setOngoing(true)
            .build();

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIF_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION);
        } else {
            startForeground(NOTIF_ID, notif);
        }

        if (intent != null) {
            int resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED);
            Intent data = intent.getParcelableExtra(EXTRA_DATA);
            if (resultCode == Activity.RESULT_OK && data != null) {
                startProjection(resultCode, data);
            }
        }
        return START_NOT_STICKY;
    }

    private void startProjection(int resultCode, Intent data) {
        stopProjection();

        DisplayMetrics metrics = new DisplayMetrics();
        WindowManager wm = (WindowManager) getSystemService(Context.WINDOW_SERVICE);
        if (wm != null && wm.getDefaultDisplay() != null) {
            wm.getDefaultDisplay().getRealMetrics(metrics);
        } else {
            metrics = getResources().getDisplayMetrics();
        }
        int density = metrics.densityDpi > 0 ? metrics.densityDpi : 320;
        int rawW = metrics.widthPixels > 0 ? metrics.widthPixels : 720;
        int rawH = metrics.heightPixels > 0 ? metrics.heightPixels : 1280;
        float scale = Math.min(1.0f, 720.0f / Math.max(1, Math.min(rawW, rawH)));
        capWidth = Math.max(360, Math.round(rawW * scale));
        capHeight = Math.max(360, Math.round(rawH * scale));

        handlerThread = new HandlerThread("SjsScreenCapture");
        handlerThread.start();
        bgHandler = new Handler(handlerThread.getLooper());

        MediaProjectionManager mpm = (MediaProjectionManager) getSystemService(Context.MEDIA_PROJECTION_SERVICE);
        mediaProjection = mpm.getMediaProjection(resultCode, data);
        if (mediaProjection == null) return;

        imageReader = ImageReader.newInstance(capWidth, capHeight, PixelFormat.RGBA_8888, 2);
        imageReader.setOnImageAvailableListener(reader -> {
            Image img = null;
            try {
                img = reader.acquireLatestImage();
                if (img == null) return;
                long now = System.currentTimeMillis();
                if (now - lastFrameMs < 85) return;
                lastFrameMs = now;

                Image.Plane[] planes = img.getPlanes();
                if (planes == null || planes.length == 0) return;
                ByteBuffer buffer = planes[0].getBuffer();
                int pixelStride = planes[0].getPixelStride();
                int rowStride = planes[0].getRowStride();
                int rowPadding = rowStride - pixelStride * capWidth;

                Bitmap fullBmp = Bitmap.createBitmap(
                    capWidth + rowPadding / pixelStride,
                    capHeight,
                    Bitmap.Config.ARGB_8888
                );
                fullBmp.copyPixelsFromBuffer(buffer);
                Bitmap cropped = rowPadding > 0
                    ? Bitmap.createBitmap(fullBmp, 0, 0, capWidth, capHeight)
                    : fullBmp;

                ByteArrayOutputStream baos = new ByteArrayOutputStream();
                cropped.compress(Bitmap.CompressFormat.JPEG, 55, baos);
                String b64 = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP);

                if (cropped != fullBmp) cropped.recycle();
                fullBmp.recycle();

                FrameListener listener = frameListener;
                if (listener != null) {
                    listener.onFrame(b64, capWidth, capHeight);
                }
            } catch (Throwable ignored) {
            } finally {
                if (img != null) {
                    try { img.close(); } catch (Throwable ignored) {}
                }
            }
        }, bgHandler);

        virtualDisplay = mediaProjection.createVirtualDisplay(
            "SJS500Screen",
            capWidth,
            capHeight,
            density,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            imageReader.getSurface(),
            null,
            bgHandler
        );
    }

    private void stopProjection() {
        try { if (virtualDisplay != null) virtualDisplay.release(); } catch (Throwable ignored) {}
        virtualDisplay = null;
        try { if (imageReader != null) imageReader.close(); } catch (Throwable ignored) {}
        imageReader = null;
        try { if (mediaProjection != null) mediaProjection.stop(); } catch (Throwable ignored) {}
        mediaProjection = null;
        try { if (handlerThread != null) handlerThread.quitSafely(); } catch (Throwable ignored) {}
        handlerThread = null;
        bgHandler = null;
    }

    @Override
    public void onDestroy() {
        stopProjection();
        super.onDestroy();
    }

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel ch = new NotificationChannel(
                CHANNEL_ID,
                "SJS 500 MEET Screen Share",
                NotificationManager.IMPORTANCE_LOW
            );
            NotificationManager nm = getSystemService(NotificationManager.class);
            if (nm != null) nm.createNotificationChannel(ch);
        }
    }
}
