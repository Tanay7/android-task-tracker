package io.github.tanay7.tasks.ui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.app.Dialog;
import android.content.Context;
import android.os.Looper;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityNodeInfo;

import java.time.Duration;
import java.time.LocalDate;
import java.util.Collections;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowDialog;

import io.github.tanay7.tasks.R;
import io.github.tanay7.tasks.data.Model;
import io.github.tanay7.tasks.data.Prefs;
import io.github.tanay7.tasks.data.Repo;

/** Swiping a task, with real touches on the window. */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-port-xhdpi")
public class SwipeTest {

    private Context c;
    private Repo repo;
    private long id;

    @Before
    public void setUp() {
        Repo.reset();
        ShadowDialog.reset();
        c = RuntimeEnvironment.getApplication();
        repo = Repo.get(c);
        new Prefs(c).raw().edit().clear().commit();
        Model.Task t = new Model.Task();
        t.title = "Water the plants";
        t.statusId = repo.todoStatus();
        t.due = LocalDate.now().toEpochDay();
        repo.save(t, Collections.emptyList());
        id = t.id;
    }

    @After
    public void tearDown() {
        Repo.reset();
    }

    private MainActivity open() {
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        shadowOf(Looper.getMainLooper()).idle();
        return a;
    }

    private static SwipeRow row(View v) {
        if (v instanceof SwipeRow) return (SwipeRow) v;
        if (v instanceof ViewGroup) {
            for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) {
                SwipeRow r = row(((ViewGroup) v).getChildAt(i));
                if (r != null) return r;
            }
        }
        return null;
    }

    /** One finger from the middle of the row by dx, dy (dp), over about 200 ms. */
    private static void drag(MainActivity a, View row, float dxDp, float dyDp) {
        float dp = a.getResources().getDisplayMetrics().density, dx = dxDp * dp, dy = dyDp * dp;
        int[] at = new int[2];
        row.getLocationInWindow(at);
        float x = at[0] + row.getWidth() / 2f, y = at[1] + row.getHeight() / 2f;
        View root = a.getWindow().getDecorView();
        long down = SystemClock.uptimeMillis();
        send(root, down, MotionEvent.ACTION_DOWN, x, y);
        for (int i = 1; i <= 10; i++) {
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(20));
            send(root, down, MotionEvent.ACTION_MOVE, x + dx * i / 10, y + dy * i / 10);
        }
        // held still before letting go: no fling
        for (int i = 0; i < 10; i++) {
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(20));
            send(root, down, MotionEvent.ACTION_MOVE, x + dx, y + dy);
        }
        if (dxDp > 100) ScreensTest.shot(a, "phone-swipe-done");
        if (dxDp < -100) ScreensTest.shot(a, "phone-swipe-day");
        send(root, down, MotionEvent.ACTION_UP, x + dx, y + dy);
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1));
    }

    private static void send(View root, long down, int action, float x, float y) {
        MotionEvent e = MotionEvent.obtain(down, SystemClock.uptimeMillis(), action, x, y, 0);
        root.dispatchTouchEvent(e);
        e.recycle();
    }

    private boolean done() {
        return Model.isClosed(repo.kind(repo.task(id).statusId));
    }

    @Test
    public void rightFinishesTheTask() {
        MainActivity a = open();
        drag(a, row(a.currentPage().view()), 180, 5);
        assertTrue(done());
        assertNull("and it isn't opened", shadowOf(a).getNextStartedActivity());
    }

    @Test
    public void leftAsksForAnotherDay() {
        MainActivity a = open();
        drag(a, row(a.currentPage().view()), -180, 5);
        assertFalse(done());
        Dialog d = ShadowDialog.getLatestDialog();
        assertNotNull(d);
        assertTrue(d.isShowing());
    }

    @Test
    public void aShortSwipeOrAScrollDoesNothing() {
        MainActivity a = open();
        SwipeRow row = row(a.currentPage().view());
        drag(a, row, 50, 0);
        assertFalse(done());
        assertEquals("back in place", 0f, row.getChildAt(0).getTranslationX(), 0.01f);
        drag(a, row, 100, -200);
        assertFalse(done());
        assertNull(ShadowDialog.getLatestDialog());
    }

    @Test
    public void aTapStillOpensTheTask() {
        MainActivity a = open();
        drag(a, row(a.currentPage().view()), 0, 0);
        assertNotNull(shadowOf(a).getNextStartedActivity());
    }

    @Test
    public void canBeTurnedOff() {
        new Prefs(c).swipe(false);
        assertNull(row(open().currentPage().view()));
    }

    @Test
    public void talkBackHasTheOtherDayAction() {
        MainActivity a = open();
        View row = row(a.currentPage().view()).getChildAt(0);
        AccessibilityNodeInfo info = AccessibilityNodeInfo.obtain();
        row.onInitializeAccessibilityNodeInfo(info);
        boolean found = false;
        for (AccessibilityNodeInfo.AccessibilityAction x : info.getActionList()) found |= x.getId() == R.id.action_reschedule;
        assertTrue(found);
        row.performAccessibilityAction(R.id.action_reschedule, null);
        assertTrue(ShadowDialog.getLatestDialog().isShowing());
    }
}
