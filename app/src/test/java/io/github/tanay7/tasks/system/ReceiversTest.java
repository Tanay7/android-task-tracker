package io.github.tanay7.tasks.system;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.content.ComponentName;
import android.content.Context;
import android.content.pm.PackageManager;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;

/** Other apps can't press the notification buttons (mark done, stop a timer): only the system's broadcasts get in. */
@RunWith(RobolectricTestRunner.class)
public class ReceiversTest {

    @Test
    public void onlyTheSystemReceiverIsExported() throws Exception {
        Context c = RuntimeEnvironment.getApplication();
        PackageManager pm = c.getPackageManager();
        assertFalse(pm.getReceiverInfo(new ComponentName(c, AlarmReceiver.class), 0).exported);
        assertTrue(pm.getReceiverInfo(new ComponentName(c, SystemReceiver.class), 0).exported);
    }
}
