package com.pulse.monitor.monitor;

import android.content.Context;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.os.SystemClock;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Process-wide 1 Hz sampler shared by the dashboard and the floating window.
 * Sampling happens on a background thread; listeners are always called on the main thread.
 */
public final class MonitorEngine {

    public interface Listener {
        void onSnapshot(MonitorSnapshot snapshot, List<Float> cpuHistory);
    }

    public static final int HISTORY_SIZE = 60;
    private static final long INTERVAL_MS = 1000L;
    // The first CPU delta must span a full second; a shorter window is visibly noisy.
    private static final long FIRST_DELAY_MS = 1000L;

    private static volatile MonitorEngine instance;

    private final Context appContext;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final CopyOnWriteArrayList<Listener> listeners = new CopyOnWriteArrayList<>();
    private final ArrayDeque<Float> history = new ArrayDeque<>(HISTORY_SIZE);
    private final ArrayDeque<Float> netHistory = new ArrayDeque<>(HISTORY_SIZE);
    private final ArrayDeque<Float> ioHistory = new ArrayDeque<>(HISTORY_SIZE);
    private final ArrayDeque<Float> powerHistory = new ArrayDeque<>(HISTORY_SIZE);
    private final ArrayDeque<Float> storageHistory = new ArrayDeque<>(HISTORY_SIZE);

    private HandlerThread thread;
    private Handler worker;
    private SystemMonitor monitor;
    private MonitorSnapshot lastSnapshot;
    private long lastDeliveryAt;
    private int generation;

    private final Runnable sampleTask = new Runnable() {
        @Override
        public void run() {
            sampleOnWorker();
        }
    };

    private MonitorEngine(Context context) {
        appContext = context.getApplicationContext();
    }

    public static MonitorEngine get(Context context) {
        MonitorEngine local = instance;
        if (local == null) {
            synchronized (MonitorEngine.class) {
                local = instance;
                if (local == null) {
                    local = new MonitorEngine(context);
                    instance = local;
                }
            }
        }
        return local;
    }

    public void addListener(final Listener listener) {
        if (listener == null) return;
        if (!listeners.contains(listener)) listeners.add(listener);
        if (listeners.size() == 1) {
            startLoop();
        }
        final MonitorSnapshot cached = lastSnapshot;
        if (cached != null && SystemClock.elapsedRealtime() - lastDeliveryAt < 2500L) {
            final int gen = generation;
            final List<Float> hist = copyHistory();
            mainHandler.post(new Runnable() {
                @Override
                public void run() {
                    if (gen == generation && listeners.contains(listener)) {
                        listener.onSnapshot(cached, hist);
                    }
                }
            });
        }
    }

    public void removeListener(Listener listener) {
        if (listener == null) return;
        listeners.remove(listener);
        if (listeners.isEmpty()) {
            stopLoop();
        }
    }

    private void startLoop() {
        stopLoop();
        generation++;
        thread = new HandlerThread("pulse-monitor");
        thread.start();
        worker = new Handler(thread.getLooper());
        monitor = new SystemMonitor(appContext);
        worker.postDelayed(sampleTask, FIRST_DELAY_MS);
    }

    private void stopLoop() {
        generation++;
        if (worker != null) {
            worker.removeCallbacksAndMessages(null);
            worker = null;
        }
        if (thread != null) {
            thread.quitSafely();
            thread = null;
        }
        monitor = null;
        lastSnapshot = null;
        lastDeliveryAt = 0L;
        history.clear();
        netHistory.clear();
        ioHistory.clear();
        powerHistory.clear();
        storageHistory.clear();
    }

    private void sampleOnWorker() {
        final int gen = generation;
        final SystemMonitor currentMonitor = monitor;
        if (currentMonitor == null || gen != generation) return;
        long started = SystemClock.elapsedRealtime();
        MonitorSnapshot result = null;
        try {
            result = currentMonitor.sample();
        } catch (Throwable ignored) {
            // Keep polling: a single failed read must not freeze the dashboard.
        }
        long elapsed = SystemClock.elapsedRealtime() - started;

        if (result != null) {
            final MonitorSnapshot snapshot = result;
            mainHandler.post(new Runnable() {
                @Override
                public void run() {
                    if (gen != generation || listeners.isEmpty()) return;
                    lastSnapshot = snapshot;
                    lastDeliveryAt = SystemClock.elapsedRealtime();
                    history.addLast(snapshot.cpuUsage);
                    trim(history);
                    float netKbps = snapshot.netAvailable
                            ? (snapshot.netRxBps + snapshot.netTxBps) / 1024f : 0f;
                    netHistory.addLast(netKbps);
                    trim(netHistory);
                    float ioMbps = snapshot.storageIoAvailable
                            ? (snapshot.storageReadBps + snapshot.storageWriteBps) / 1048576f : 0f;
                    ioHistory.addLast(ioMbps);
                    trim(ioHistory);
                    powerHistory.addLast(snapshot.hasBatteryPower() ? snapshot.batteryPowerW : 0f);
                    trim(powerHistory);
                    storageHistory.addLast(snapshot.storageTotal > 0L
                            ? snapshot.storageUsedPercent : 0f);
                    trim(storageHistory);
                    snapshot.netHistory = copyHistory(netHistory);
                    snapshot.ioHistory = copyHistory(ioHistory);
                    snapshot.powerHistory = copyHistory(powerHistory);
                    snapshot.storageHistory = copyHistory(storageHistory);
                    List<Float> hist = copyHistory();
                    ThermalAlert.maybeNotify(appContext, snapshot);
                    for (Listener l : listeners) {
                        l.onSnapshot(snapshot, hist);
                    }
                }
            });
        }

        Handler w = worker;
        if (w != null && gen == generation) {
            w.postDelayed(sampleTask, Math.max(150L, INTERVAL_MS - elapsed));
        }
    }

    private List<Float> copyHistory() {
        return copyHistory(history);
    }

    private static void trim(ArrayDeque<Float> deque) {
        while (deque.size() > HISTORY_SIZE) deque.removeFirst();
    }

    private static List<Float> copyHistory(ArrayDeque<Float> deque) {
        return new ArrayList<>(deque);
    }
}
