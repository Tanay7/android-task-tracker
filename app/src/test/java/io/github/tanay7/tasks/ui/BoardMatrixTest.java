package io.github.tanay7.tasks.ui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.content.Context;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

import io.github.tanay7.tasks.R;
import io.github.tanay7.tasks.data.Model;
import io.github.tanay7.tasks.data.Prefs;
import io.github.tanay7.tasks.data.Repo;

/** The Board's priority matrix: urgent (due by tomorrow) and important (high or urgent priority). */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class BoardMatrixTest {

    private Context c;

    @Before
    public void setUp() {
        Repo.reset();
        c = RuntimeEnvironment.getApplication();
        new Prefs(c).raw().edit().clear().putBoolean("seen_welcome", true).commit();
    }

    @After
    public void tearDown() {
        Repo.reset();
    }

    private static Model.Task task(int priority, long due) {
        Model.Task t = new Model.Task();
        t.priority = priority;
        t.due = due;
        return t;
    }

    @Test
    public void quadrants() {
        long today = 20_000;
        assertEquals(0, BoardPage.quadrant(task(Model.P_URGENT, today - 3), today));
        assertEquals(0, BoardPage.quadrant(task(Model.P_HIGH, today + 1), today));
        assertEquals(1, BoardPage.quadrant(task(Model.P_HIGH, today + 2), today));
        assertEquals(1, BoardPage.quadrant(task(Model.P_URGENT, Model.NO_DATE), today));
        assertEquals(2, BoardPage.quadrant(task(Model.P_MEDIUM, today), today));
        assertEquals(3, BoardPage.quadrant(task(Model.P_NONE, Model.NO_DATE), today));
        assertEquals(3, BoardPage.quadrant(task(Model.P_LOW, today + 9), today));
    }

    private static View described(View v, String start) {
        if (v.getContentDescription() != null && v.getContentDescription().toString().startsWith(start)) return v;
        if (v instanceof ViewGroup) {
            for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) {
                View f = described(((ViewGroup) v).getChildAt(i), start);
                if (f != null) return f;
            }
        }
        return null;
    }

    @Test
    @Config(qualifiers = "w1280dp-h800dp-land-mdpi")
    public void theBoardShowsTheMatrix() {
        Repo.get(c).addSamples();
        new Prefs(c).boardMatrix(true);
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        a.show(Prefs.TAB_BOARD);
        shadowOf(Looper.getMainLooper()).idle();
        ScreensTest.shot(a, "tablet-matrix");
        for (int t : new int[]{R.string.matrix_do, R.string.matrix_plan, R.string.matrix_soon, R.string.matrix_later}) {
            assertNotNull(a.getString(t), described(a.getWindow().getDecorView(), a.getString(t) + ","));
        }
        assertTrue(new Prefs(c).boardMatrix());
    }
}
