package com.pulse.monitor;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Application;
import android.content.Context;
import android.content.Intent;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;

import com.pulse.monitor.overlay.FloatingMonitorView;
import com.pulse.monitor.overlay.FloatingWindowService;

import org.junit.After;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.android.controller.ServiceController;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowService;
import org.robolectric.shadows.ShadowSettings;
import org.robolectric.shadows.ShadowWindowManagerImpl;

import java.util.List;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, qualifiers = "w400dp-h800dp-xhdpi")
public class OverlayServiceTest {

    @After
    public void tearDown() {
        ShadowSettings.setCanDrawOverlays(false);
    }

    @Test
    public void overlayAttachesRespondsToGesturesAndCloses() {
        ShadowSettings.setCanDrawOverlays(true);
        Application app = RuntimeEnvironment.getApplication();
        Intent intent = new Intent(app, FloatingWindowService.class)
                .setAction(FloatingWindowService.ACTION_START);

        ServiceController<FloatingWindowService> controller =
                Robolectric.buildService(FloatingWindowService.class, intent);
        FloatingWindowService service = controller.create().startCommand(0, 1).get();

        ShadowService shadowService = Shadows.shadowOf(service);
        assertNotNull(shadowService.getLastForegroundNotification());
        assertTrue(FloatingWindowService.isRunning());

        WindowManager wm = (WindowManager) app.getSystemService(Context.WINDOW_SERVICE);
        ShadowWindowManagerImpl shadowWm = (ShadowWindowManagerImpl) Shadows.shadowOf(wm);
        List<View> views = shadowWm.getViews();
        assertFalse(views.isEmpty());
        View overlay = views.get(views.size() - 1);
        assertTrue(overlay instanceof FloatingMonitorView);
        FloatingMonitorView monitorView = (FloatingMonitorView) overlay;

        float density = app.getResources().getDisplayMetrics().density;
        int collapsedW = Math.round(286 * density);
        int collapsedH = Math.round(56 * density);
        monitorView.measure(View.MeasureSpec.makeMeasureSpec(collapsedW, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(collapsedH, View.MeasureSpec.EXACTLY));
        monitorView.layout(0, 0, collapsedW, collapsedH);

        WindowManager.LayoutParams lp = (WindowManager.LayoutParams) monitorView.getLayoutParams();
        assertNotNull(lp);
        assertTrue(lp.x >= 0 && lp.x <= Math.round(400 * density));

        // Tap in the middle: expands the widget.
        tap(monitorView, collapsedW / 2f, collapsedH / 2f);
        assertTrue(monitorView.isExpanded());

        int expandedW = Math.round(304 * density);
        int expandedH = Math.round(342 * density);
        monitorView.measure(View.MeasureSpec.makeMeasureSpec(expandedW, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(expandedH, View.MeasureSpec.EXACTLY));
        monitorView.layout(0, 0, expandedW, expandedH);

        // The larger panel is clamped inside the screen; capture the settled position.
        int startX = lp.x;
        int startY = lp.y;
        assertTrue(startX >= 0 && startX + expandedW <= Math.round(400 * density));
        assertTrue(startY >= 0 && startY + expandedH <= Math.round(800 * density));

        // Drag left and down; window position must follow (and stay clamped on screen).
        int dx = Math.round(-30 * density);
        int dy = Math.round(50 * density);
        drag(monitorView, expandedW / 2f, expandedH / 2f, dx, dy);
        assertEquals(startX + dx, lp.x);
        assertEquals(startY + dy, lp.y);

        // Tap the close button.
        tap(monitorView, expandedW - 28f * density, 28f * density);
        assertTrue(shadowService.isStoppedBySelf());

        controller.destroy();
        assertFalse(FloatingWindowService.isRunning());
    }

    @Test
    public void serviceStopsWithoutOverlayPermission() {
        ShadowSettings.setCanDrawOverlays(false);
        Application app = RuntimeEnvironment.getApplication();
        Intent intent = new Intent(app, FloatingWindowService.class)
                .setAction(FloatingWindowService.ACTION_START);
        ServiceController<FloatingWindowService> controller =
                Robolectric.buildService(FloatingWindowService.class, intent);
        FloatingWindowService service = controller.create().startCommand(0, 1).get();

        assertTrue(Shadows.shadowOf(service).isStoppedBySelf());
        assertFalse(FloatingWindowService.isRunning());

        WindowManager wm = (WindowManager) app.getSystemService(Context.WINDOW_SERVICE);
        ShadowWindowManagerImpl shadowWm = (ShadowWindowManagerImpl) Shadows.shadowOf(wm);
        assertTrue(shadowWm.getViews().isEmpty());
        controller.destroy();
    }

    private static void tap(View view, float x, float y) {
        long now = SystemClock.uptimeMillis();
        MotionEvent down = MotionEvent.obtain(now, now, MotionEvent.ACTION_DOWN, x, y, 0);
        MotionEvent up = MotionEvent.obtain(now, now + 40, MotionEvent.ACTION_UP, x, y, 0);
        view.dispatchTouchEvent(down);
        view.dispatchTouchEvent(up);
        down.recycle();
        up.recycle();
    }

    private static void drag(View view, float x, float y, int dx, int dy) {
        long now = SystemClock.uptimeMillis();
        MotionEvent down = MotionEvent.obtain(now, now, MotionEvent.ACTION_DOWN, x, y, 0);
        MotionEvent move = MotionEvent.obtain(now, now + 40, MotionEvent.ACTION_MOVE,
                x + dx, y + dy, 0);
        MotionEvent up = MotionEvent.obtain(now, now + 80, MotionEvent.ACTION_UP,
                x + dx, y + dy, 0);
        view.dispatchTouchEvent(down);
        view.dispatchTouchEvent(move);
        view.dispatchTouchEvent(up);
        down.recycle();
        move.recycle();
        up.recycle();
    }
}
