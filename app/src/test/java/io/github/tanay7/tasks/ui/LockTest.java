package io.github.tanay7.tasks.ui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowSystemClock;

import io.github.tanay7.tasks.R;
import io.github.tanay7.tasks.data.Backup;
import io.github.tanay7.tasks.data.Prefs;
import io.github.tanay7.tasks.data.Repo;
import io.github.tanay7.tasks.system.Lock;

/** The app lock: PIN pad, wrong PINs, how soon it asks again, and hiding the app in Recent apps. */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-port-xxhdpi")
public class LockTest {

    private Context c;
    private Prefs prefs;

    @Before
    public void setUp() {
        Repo.reset();
        Lock.reset();
        c = RuntimeEnvironment.getApplication();
        prefs = new Prefs(c);
        prefs.raw().edit().clear().commit();
    }

    @After
    public void tearDown() {
        Lock.reset();
        Repo.reset();
    }

    private static void idle() {
        shadowOf(Looper.getMainLooper()).idle();
    }

    private static View described(View v, String d) {
        if (v.getContentDescription() != null && d.contentEquals(v.getContentDescription())) return v;
        if (v instanceof ViewGroup) {
            for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) {
                View f = described(((ViewGroup) v).getChildAt(i), d);
                if (f != null) return f;
            }
        }
        return null;
    }

    private static void type(Activity a, String keys) {
        for (char k : keys.toCharArray()) {
            String d = k == '<' ? a.getString(R.string.delete_digit) : k == '=' ? a.getString(R.string.confirm) : String.valueOf(k);
            View key = described(a.getWindow().getDecorView(), d);
            assertNotNull(d, key);
            key.performClick();
            idle();
        }
    }

    @Test
    public void thePinIsKeptOnlyAsASlowHash() throws Exception {
        Lock.setPin(prefs, "2580");
        assertTrue(prefs.lockEnabled());
        assertTrue(prefs.pinHash().startsWith("p1:120000:"));
        assertFalse(prefs.pinHash().contains("2580"));
        assertTrue(Lock.check(prefs, "2580"));
        assertFalse(Lock.check(prefs, "2581"));
        assertFalse(Lock.check(prefs, ""));
        // not in the readable backup
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Backup.write(Repo.get(c), prefs, out);
        String json = new String(out.toByteArray(), StandardCharsets.UTF_8);
        assertFalse(json.contains("pin_hash"));
        assertFalse(json.contains(prefs.pinHash()));
    }

    @Test
    public void choosingAPinAsksTwice() {
        LockActivity a = Robolectric.buildActivity(LockActivity.class, LockActivity.setPin(c)).setup().get();
        idle();
        ScreensTest.shot(a, "phone-lock-set");
        type(a, "12=");
        assertFalse("too short", prefs.lockEnabled());
        type(a, "1234=");
        type(a, "1235=");
        assertFalse("they didn't match", prefs.lockEnabled());
        type(a, "1234=1234=");
        assertTrue(prefs.lockEnabled());
        assertTrue(a.isFinishing());
        assertTrue(Lock.check(prefs, "1234"));
    }

    @Test
    public void theAppAsksAndUnlocks() {
        Lock.setPin(prefs, "4321");
        Lock.reset(); // as after a restart
        MainActivity main = Robolectric.buildActivity(MainActivity.class).setup().get();
        idle();
        Intent asked = shadowOf(main).getNextStartedActivity();
        assertNotNull(asked);
        assertEquals(LockActivity.class.getName(), asked.getComponent().getClassName());

        LockActivity lock = Robolectric.buildActivity(LockActivity.class, asked).setup().get();
        idle();
        ScreensTest.shot(lock, "phone-lock");
        type(lock, "4329<1=");
        assertTrue(lock.isFinishing());
        assertFalse(Lock.needsUnlock(prefs));
    }

    @Test
    public void tooManyWrongPinsWait() {
        Lock.setPin(prefs, "4321");
        Lock.reset();
        LockActivity lock = Robolectric.buildActivity(LockActivity.class).setup().get();
        for (int i = 0; i < LockActivity.TRIES; i++) type(lock, "0000=");
        assertTrue(prefs.pinBlockedUntil() > System.currentTimeMillis());
        type(lock, "4321=");
        assertFalse("still waiting", lock.isFinishing());
        assertTrue(Lock.needsUnlock(prefs));
        prefs.setPinFailures(0, 0);
        type(lock, "<<<<4321=");
        assertTrue(lock.isFinishing());
    }

    @Test
    public void asksAgainAfterTheChosenTimeAway() {
        Lock.setPin(prefs, "4321");
        assertFalse(Lock.needsUnlock(prefs));

        // every time
        Lock.onLeave(false);
        Lock.onReturn(prefs);
        assertTrue(Lock.needsUnlock(prefs));
        Lock.unlock();

        // after 5 minutes away
        prefs.lockDelay(300);
        Lock.onLeave(false);
        ShadowSystemClock.advanceBy(Duration.ofMinutes(4));
        Lock.onReturn(prefs);
        assertFalse(Lock.needsUnlock(prefs));
        Lock.onLeave(false);
        ShadowSystemClock.advanceBy(Duration.ofMinutes(6));
        Lock.onReturn(prefs);
        assertTrue(Lock.needsUnlock(prefs));
        Lock.unlock();

        // taking a photo for a task isn't leaving, for a few minutes
        prefs.lockDelay(0);
        Lock.onLeave(true);
        ShadowSystemClock.advanceBy(Duration.ofMinutes(2));
        Lock.onReturn(prefs);
        assertFalse(Lock.needsUnlock(prefs));
        Lock.onLeave(true);
        ShadowSystemClock.advanceBy(Duration.ofMinutes(30));
        Lock.onReturn(prefs);
        assertTrue(Lock.needsUnlock(prefs));
    }

    @Test
    public void turningTheLockOffNeedsThePin() {
        Lock.setPin(prefs, "1111");
        LockActivity check = Robolectric.buildActivity(LockActivity.class, LockActivity.checkPin(c)).setup().get();
        type(check, "2222=");
        assertFalse(check.isFinishing());
        type(check, "1111=");
        assertTrue(check.isFinishing());
        assertEquals(Activity.RESULT_OK, shadowOf(check).getResultCode());
    }

    @Test
    public void hiddenInRecentApps() {
        SettingsActivity s = Robolectric.buildActivity(SettingsActivity.class).setup().get();
        idle();
        assertEquals(0, s.getWindow().getAttributes().flags & WindowManager.LayoutParams.FLAG_SECURE);
        prefs.secureScreen(true);
        MainActivity main = Robolectric.buildActivity(MainActivity.class).setup().get();
        idle();
        assertTrue((main.getWindow().getAttributes().flags & WindowManager.LayoutParams.FLAG_SECURE) != 0);
        assertNull("no lock without a PIN", shadowOf(main).getNextStartedActivity());
    }
}
