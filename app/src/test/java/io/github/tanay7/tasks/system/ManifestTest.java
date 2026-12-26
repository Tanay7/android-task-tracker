package io.github.tanay7.tasks.system;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.List;

import android.content.ComponentName;
import android.content.Context;
import android.content.pm.PackageManager;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;

/** What the manifest promises: no internet, the permissions the features need, and nothing other apps can press. */
@RunWith(RobolectricTestRunner.class)
public class ManifestTest {

    @Test
    public void onlyTheSystemReceiverIsExported() throws Exception {
        Context c = RuntimeEnvironment.getApplication();
        PackageManager pm = c.getPackageManager();
        assertFalse(pm.getReceiverInfo(new ComponentName(c, AlarmReceiver.class), 0).exported);
        assertTrue(pm.getReceiverInfo(new ComponentName(c, SystemReceiver.class), 0).exported);
        List<String> open = new java.util.ArrayList<>();
        for (android.content.pm.ActivityInfo a : pm.getPackageInfo(c.getPackageName(), PackageManager.GET_ACTIVITIES).activities) {
            if (a.exported) open.add(a.name.substring(a.name.lastIndexOf('.') + 1));
        }
        open.sort(null);
        assertEquals(Arrays.asList("AddActivity", "MainActivity", "SaveNoteActivity"), open);
        // only Android itself can use the tiles
        for (Class<?> tile : new Class<?>[]{AddTile.class, ThoughtTile.class}) {
            assertEquals("android.permission.BIND_QUICK_SETTINGS_TILE", pm.getServiceInfo(new ComponentName(c, tile), 0).permission);
        }
    }

    @Test
    public void permissions() throws Exception {
        Context c = RuntimeEnvironment.getApplication();
        List<String> asked = Arrays.asList(c.getPackageManager()
                .getPackageInfo(c.getPackageName(), PackageManager.GET_PERMISSIONS).requestedPermissions);
        // the app lock's fingerprint and face unlock: without it, asking whether they can be used throws
        assertTrue(asked.contains(android.Manifest.permission.USE_BIOMETRIC));
        assertFalse(asked.contains(android.Manifest.permission.INTERNET));
        assertFalse(asked.contains(android.Manifest.permission.CAMERA));
        assertFalse(asked.contains(android.Manifest.permission.READ_EXTERNAL_STORAGE));
        // the phone's calendar is only read
        List<String> names = new java.util.ArrayList<>();
        for (String p : asked) names.add(p.substring(p.lastIndexOf('.') + 1));
        names.sort(null);
        assertEquals(Arrays.asList("POST_NOTIFICATIONS", "READ_CALENDAR", "RECEIVE_BOOT_COMPLETED", "SCHEDULE_EXACT_ALARM",
                "USE_BIOMETRIC", "USE_FULL_SCREEN_INTENT", "VIBRATE"), names);
    }
}
