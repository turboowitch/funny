package com.pulse.monitor.overlay;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ServiceInfo;
import android.content.res.Configuration;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.os.Build;
import android.os.IBinder;
import android.provider.Settings;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.WindowManager;

import androidx.annotation.Nullable;
import androidx.core.app.NotificationCompat;
import androidx.core.app.ServiceCompat;

import com.pulse.monitor.MainActivity;
import com.pulse.monitor.R;
import com.pulse.monitor.monitor.MonitorEngine;
import com.pulse.monitor.monitor.MonitorSnapshot;

import java.util.List;

/**
 * Foreground service that hosts the draggable system overlay and feeds it live monitor data.
 */
public class FloatingWindowService extends Service implements MonitorEngine.Listener,
        FloatingMonitorView.Listener {

    public static final String ACTION_START = "com.pulse.monitor.action.START_OVERLAY";
    public static final String ACTION_STOP = "com.pulse.monitor.action.STOP_OVERLAY";
    public static final String ACTION_STATE_CHANGED = "com.pulse.monitor.action.OVERLAY_STATE";
    public static final String EXTRA_RUNNING = "running";

    private static final String CHANNEL_ID = "pulse_overlay_channel";
    private static final int NOTIFICATION_ID = 2001;
    private static final String PREFS_NAME = "overlay_state";
    private static final String KEY_X = "x";
    private static final String KEY_Y = "y";
    private static final String KEY_EXPANDED = "expanded";

    private static final int FALLBACK_COLLAPSED_W_DP = 286;
    private static final int FALLBACK_COLLAPSED_H_DP = 56;

    private static volatile boolean running;

    private WindowManager windowManager;
    private FloatingMonitorView overlayView;
    private WindowManager.LayoutParams params;
    private SharedPreferences prefs;
    private MonitorEngine engine;

    private boolean attached;
    private boolean dragging;
    private int dragBaseX;
    private int dragBaseY;
    private int screenW;
    private int screenH;
    private int ticks;

    public static boolean isRunning() {
        return running;
    }

    @Override
    public void onCreate() {
        super.onCreate();
        createChannel();
        startForegroundCompat();

        if (!Settings.canDrawOverlays(this)) {
            stopSelf();
            return;
        }
        attachOverlay();
    }

    private void createChannel() {
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (nm == null) return;
        NotificationChannel channel = new NotificationChannel(CHANNEL_ID,
                getString(R.string.channel_name), NotificationManager.IMPORTANCE_LOW);
        channel.setDescription(getString(R.string.channel_desc));
        channel.setShowBadge(false);
        channel.enableLights(false);
        channel.enableVibration(false);
        channel.setSound(null, null);
        nm.createNotificationChannel(channel);
    }

    private void startForegroundCompat() {
        Intent open = new Intent(this, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent contentIntent = PendingIntent.getActivity(this, 0, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        Intent stop = new Intent(this, FloatingWindowService.class).setAction(ACTION_STOP);
        PendingIntent stopIntent = PendingIntent.getService(this, 1, stop,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        Notification notification = new NotificationCompat.Builder(this, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_monitor)
                .setContentTitle(getString(R.string.notification_title))
                .setContentText(getString(R.string.notification_text))
                .setContentIntent(contentIntent)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setSilent(true)
                .setShowWhen(false)
                .setCategory(NotificationCompat.CATEGORY_SERVICE)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setColor(0xFF35E3B0)
                .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
                .addAction(R.drawable.ic_stat_monitor, getString(R.string.notification_stop), stopIntent)
                .build();

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            // Older releases do not know the specialUse bit; run without a declared type there.
            startForeground(NOTIFICATION_ID, notification, 0);
        } else {
            startForeground(NOTIFICATION_ID, notification);
        }
    }

    private void attachOverlay() {
        windowManager = (WindowManager) getSystemService(WINDOW_SERVICE);
        if (windowManager == null) {
            stopSelf();
            return;
        }
        prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        refreshScreenBounds();

        overlayView = new FloatingMonitorView(this);
        overlayView.setListener(this);
        overlayView.setExpanded(prefs.getBoolean(KEY_EXPANDED, false));

        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.START;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            lp.setFitInsetsTypes(0);
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            lp.layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
        }

        int savedX = prefs.getInt(KEY_X, Integer.MIN_VALUE);
        int savedY = prefs.getInt(KEY_Y, Integer.MIN_VALUE);
        if (savedX == Integer.MIN_VALUE || savedY == Integer.MIN_VALUE) {
            lp.x = Math.max(0, screenW - dp(FALLBACK_COLLAPSED_W_DP) - dp(12));
            lp.y = dp(96);
        } else {
            lp.x = savedX;
            lp.y = savedY;
        }
        lp.x = clamp(lp.x, 0, Math.max(0, screenW - dp(FALLBACK_COLLAPSED_W_DP)));
        lp.y = clamp(lp.y, 0, Math.max(0, screenH - dp(FALLBACK_COLLAPSED_H_DP)));
        params = lp;

        try {
            windowManager.addView(overlayView, params);
        } catch (Exception e) {
            overlayView = null;
            android.widget.Toast.makeText(getApplicationContext(),
                    "无法显示悬浮窗，请检查系统的悬浮窗权限设置", android.widget.Toast.LENGTH_LONG).show();
            stopSelf();
            return;
        }

        attached = true;
        running = true;
        broadcastState();
        engine = MonitorEngine.get(this);
        engine.addListener(this);

        // If the first layout already happened during addView(), clamp once explicitly.
        final int w = overlayView.getWidth();
        final int h = overlayView.getHeight();
        if (w > 0 && h > 0) {
            clampPosition(w, h);
        } else {
            overlayView.post(() -> {
                if (attached && overlayView != null && overlayView.getWidth() > 0) {
                    clampPosition(overlayView.getWidth(), overlayView.getHeight());
                }
            });
        }
    }

    private void refreshScreenBounds() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                Rect bounds = windowManager.getMaximumWindowMetrics().getBounds();
                screenW = bounds.width();
                screenH = bounds.height();
            } else {
                DisplayMetrics dm = new DisplayMetrics();
                windowManager.getDefaultDisplay().getRealMetrics(dm);
                screenW = dm.widthPixels;
                screenH = dm.heightPixels;
            }
        } catch (Exception e) {
            DisplayMetrics dm = getResources().getDisplayMetrics();
            screenW = dm.widthPixels;
            screenH = dm.heightPixels;
        }
    }

    private void clampPosition(int viewWidth, int viewHeight) {
        if (!attached || overlayView == null || params == null) return;
        int maxX = Math.max(0, screenW - viewWidth);
        int maxY = Math.max(0, screenH - viewHeight);
        int nx = clamp(params.x, 0, maxX);
        int ny = clamp(params.y, 0, maxY);
        if (nx != params.x || ny != params.y) {
            params.x = nx;
            params.y = ny;
            try {
                windowManager.updateViewLayout(overlayView, params);
            } catch (Exception ignored) {
            }
        }
        savePosition(nx, ny);
    }

    private void savePosition(int x, int y) {
        if (prefs == null) return;
        prefs.edit().putInt(KEY_X, x).putInt(KEY_Y, y).apply();
    }

    private void broadcastState() {
        Intent intent = new Intent(ACTION_STATE_CHANGED)
                .setPackage(getPackageName())
                .putExtra(EXTRA_RUNNING, running);
        sendBroadcast(intent);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && ACTION_STOP.equals(intent.getAction())) {
            stopSelf();
            return START_NOT_STICKY;
        }
        if (overlayView == null) {
            stopSelf();
        }
        return START_NOT_STICKY;
    }

    @Nullable
    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        if (!attached || overlayView == null) return;
        refreshScreenBounds();
        if (overlayView.getWidth() > 0 && overlayView.getHeight() > 0) {
            clampPosition(overlayView.getWidth(), overlayView.getHeight());
        } else {
            overlayView.post(() -> {
                if (attached && overlayView != null && overlayView.getWidth() > 0) {
                    clampPosition(overlayView.getWidth(), overlayView.getHeight());
                }
            });
        }
    }

    @Override
    public void onDestroy() {
        attached = false;
        running = false;
        if (engine != null) {
            engine.removeListener(this);
            engine = null;
        }
        if (overlayView != null && windowManager != null) {
            try {
                windowManager.removeView(overlayView);
            } catch (Exception ignored) {
            }
        }
        overlayView = null;
        broadcastState();
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE);
        super.onDestroy();
    }

    // ---------------------------------------------------------------------------------------------
    // MonitorEngine.Listener
    // ---------------------------------------------------------------------------------------------

    @Override
    public void onSnapshot(MonitorSnapshot snapshot, List<Float> cpuHistory) {
        if (overlayView != null) {
            overlayView.setSnapshot(snapshot);
        }
        ticks++;
        if (ticks % 10 == 0 && !Settings.canDrawOverlays(this)) {
            stopSelf();
        }
    }

    // ---------------------------------------------------------------------------------------------
    // FloatingMonitorView.Listener
    // ---------------------------------------------------------------------------------------------

    @Override
    public void onClose() {
        stopSelf();
    }

    @Override
    public void onExpandedChanged(boolean expanded) {
        if (prefs != null) {
            prefs.edit().putBoolean(KEY_EXPANDED, expanded).apply();
        }
    }

    @Override
    public void onDragStart() {
        if (!attached || params == null) return;
        dragging = true;
        dragBaseX = params.x;
        dragBaseY = params.y;
    }

    @Override
    public void onDrag(int dx, int dy) {
        if (!attached || overlayView == null || params == null) return;
        int w = overlayView.getWidth() > 0 ? overlayView.getWidth() : dp(FALLBACK_COLLAPSED_W_DP);
        int h = overlayView.getHeight() > 0 ? overlayView.getHeight() : dp(FALLBACK_COLLAPSED_H_DP);
        int nx = clamp(dragBaseX + dx, 0, Math.max(0, screenW - w));
        int ny = clamp(dragBaseY + dy, 0, Math.max(0, screenH - h));
        if (nx == params.x && ny == params.y) return;
        params.x = nx;
        params.y = ny;
        try {
            windowManager.updateViewLayout(overlayView, params);
        } catch (Exception ignored) {
        }
    }

    @Override
    public void onDragEnd() {
        dragging = false;
        if (params != null) savePosition(params.x, params.y);
    }

    @Override
    public void onOverlaySizeChanged(int width, int height) {
        if (dragging) return;
        clampPosition(width, height);
    }

    private int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
