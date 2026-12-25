package io.github.tanay7.tasks.data;

import java.util.ArrayList;
import java.util.List;

/** Puts things that overlap in time side by side, for the day planner. */
public final class Slots {

    private Slots() {}

    /**
     * For {start, end} pairs sorted by start: {column, columns} of each, where {@code columns} is the
     * same for all that overlap, directly or through others.
     */
    public static List<int[]> layout(List<int[]> times) {
        List<int[]> out = new ArrayList<>();
        List<Integer> ends = new ArrayList<>();
        int groupStart = 0, groupEnd = Integer.MIN_VALUE;
        for (int i = 0; i < times.size(); i++) {
            int from = times.get(i)[0], to = times.get(i)[1];
            if (from >= groupEnd) {
                close(out, groupStart, ends.size());
                groupStart = i;
                ends.clear();
            }
            int col = 0;
            while (col < ends.size() && ends.get(col) > from) col++;
            if (col == ends.size()) ends.add(to);
            else ends.set(col, to);
            out.add(new int[]{col, 1});
            groupEnd = Math.max(groupEnd, to);
        }
        close(out, groupStart, ends.size());
        return out;
    }

    private static void close(List<int[]> out, int from, int columns) {
        for (int i = from; i < out.size(); i++) out.get(i)[1] = columns;
    }
}
