package com.pulse.monitor;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.Manifest;
import android.app.Application;
import android.content.DialogInterface;
import android.content.Intent;
import android.provider.Settings;

import androidx.appcompat.app.AlertDialog;

import com.google.android.material.button.MaterialButton;
import com.pulse.monitor.overlay.FloatingWindowService;

import org.junit.After;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowActivity;
import org.robolectric.shadows.ShadowApplication;
import org.robolectric.shadows.ShadowDialog;
import org.robolectric.shadows.ShadowLooper;
import org.robolectric.shadows.ShadowSettings;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, qualifiers = "w360dp-h800dp-xhdpi")
public class MainActivityFlowTest {

    @After
    public void tearDown() {
        ShadowSettings.setCanDrawOverlays(false);
    }

    @Test
    public void overlayButtonRequestsPermissionWhenMissing() {
        ShadowSettings.setCanDrawOverlays(false);
        ActivityController<MainActivity> controller =
                Robolectric.buildActivity(MainActivity.class).setup();
        MainActivity activity = controller.get();

        MaterialButton button = activity.findViewById(R.id.btnOverlay);
        button.performClick();

        AlertDialog dialog = (AlertDialog) ShadowDialog.getLatestDialog();
        assertNotNull(dialog);
        dialog.getButton(DialogInterface.BUTTON_POSITIVE).performClick();
        ShadowLooper.idleMainLooper();

        ShadowActivity shadowActivity = Shadows.shadowOf(activity);
        ShadowActivity.IntentForResult started = shadowActivity.getNextStartedActivityForResult();
        assertNotNull(started);
        assertEquals(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, started.intent.getAction());
        assertNull(shadowActivity.getNextStartedService());

        controller.pause().stop().destroy();
    }

    @Test
    public void overlayButtonStartsServiceWhenPermissionsGranted() {
        ShadowSettings.setCanDrawOverlays(true);
        Application app = RuntimeEnvironment.getApplication();
        ShadowApplication shadowApp = Shadows.shadowOf(app);
        shadowApp.grantPermissions(Manifest.permission.POST_NOTIFICATIONS);

        ActivityController<MainActivity> controller =
                Robolectric.buildActivity(MainActivity.class).setup();
        MainActivity activity = controller.get();

        MaterialButton button = activity.findViewById(R.id.btnOverlay);
        button.performClick();

        Intent started = Shadows.shadowOf(activity).getNextStartedService();
        assertNotNull(started);
        assertEquals(FloatingWindowService.ACTION_START, started.getAction());
        assertEquals(FloatingWindowService.class.getName(), started.getComponent().getClassName());

        controller.pause().stop().destroy();
    }

    @Test
    public void detailButtonOpensDialogAndUsageButtonOpensSettings() {
        ActivityController<MainActivity> controller =
                Robolectric.buildActivity(MainActivity.class).setup();
        MainActivity activity = controller.get();

        activity.findViewById(R.id.btnCpuDetail).performClick();
        AlertDialog dialog = (AlertDialog) ShadowDialog.getLatestDialog();
        assertNotNull(dialog);
        assertTrue(dialog.isShowing());
        dialog.dismiss();
        ShadowLooper.idleMainLooper();

        activity.findViewById(R.id.btnUsageAccess).performClick();
        Intent started = Shadows.shadowOf(activity).getNextStartedActivity();
        assertNotNull(started);
        assertEquals(Settings.ACTION_USAGE_ACCESS_SETTINGS, started.getAction());

        controller.pause().stop().destroy();
    }

    @Test
    public void overlayButtonRequestsNotificationPermissionFirst() {
        ShadowSettings.setCanDrawOverlays(true);
        ActivityController<MainActivity> controller =
                Robolectric.buildActivity(MainActivity.class).setup();
        MainActivity activity = controller.get();

        activity.findViewById(R.id.btnOverlay).performClick();

        String[] requested = Shadows.shadowOf(activity).getLastRequestedPermission().requestedPermissions;
        assertNotNull(requested);
        assertEquals(1, requested.length);
        assertEquals(Manifest.permission.POST_NOTIFICATIONS, requested[0]);
        assertNull(Shadows.shadowOf(activity).getNextStartedService());

        controller.pause().stop().destroy();
    }
}
