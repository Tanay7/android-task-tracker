package io.github.tanay7.tasks.data;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

/** Overlapping blocks of the day planner side by side. */
public class SlotsTest {

    private static String layout(int... t) {
        List<int[]> in = new ArrayList<>();
        for (int i = 0; i < t.length; i += 2) in.add(new int[]{t[i], t[i + 1]});
        StringBuilder b = new StringBuilder();
        for (int[] s : Slots.layout(in)) b.append(s[0]).append('/').append(s[1]).append(' ');
        return b.toString().trim();
    }

    @Test
    public void sideBySideOnlyWhereTheyOverlap() {
        assertEquals("", layout());
        assertEquals("0/1 0/1", layout(60, 90, 90, 120));
        assertEquals("0/2 1/2 0/1", layout(60, 120, 90, 120, 120, 150));
        // the third fits under the first, next to the second
        assertEquals("0/2 1/2 0/2", layout(60, 90, 60, 180, 90, 120));
        assertEquals("0/3 1/3 2/3", layout(60, 90, 60, 90, 60, 90));
    }
}
